package com.dasisiheung.android.feature.provider

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.dasisiheung.android.core.data.ServerSession
import com.dasisiheung.android.core.data.SessionStore
import com.dasisiheung.android.core.data.SessionTokens
import com.dasisiheung.android.core.data.backendRetrofit
import com.dasisiheung.android.core.data.providerRemote
import java.io.IOException
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import com.dasisiheung.android.core.data.remote.ImageUrlResolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExecutorCoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.create

/** Real ServerSession and repository against a local MockWebServer with synthetic values: client behaviour, not the live server. */
@OptIn(ExperimentalCoroutinesApi::class)
class RemoteProviderRepositoryTest {
    private class MemoryStore : SessionStore {
        @Volatile var value: SessionTokens? = null
        override suspend fun read() = value
        override suspend fun replace(tokens: SessionTokens?) { value = tokens }
    }
    private class Seen(val key: String, val auth: String?, val body: String?, val target: String = "")

    private val scripts = ConcurrentHashMap<String, ConcurrentLinkedQueue<MockResponse>>()
    private val holds = ConcurrentHashMap<String, CountDownLatch>()
    private val seen = CopyOnWriteArrayList<Seen>()
    private val server = MockWebServer().apply {
        dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val key = "${request.method} ${request.url.encodedPath}"
                seen += Seen(key, request.headers["Authorization"], request.body?.utf8(), request.target)
                holds[key]?.await(10, TimeUnit.SECONDS)
                return scripts[key]?.poll() ?: MockResponse.Builder().code(599).build()
            }
        }
        start()
    }
    private val store = MemoryStore()
    private val retrofit = backendRetrofit(server.url("/").toString(), OkHttpClient())
    private val session = ServerSession(store, retrofit.create(), retrofit.create())
    private val remote = providerRemote(server.url("/").toString())
    private val main: ExecutorCoroutineDispatcher = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
    private val viewModels = ArrayList<ProviderViewModel>()

    private fun script(key: String, code: Int, body: String) {
        scripts.getOrPut(key) { ConcurrentLinkedQueue() } += MockResponse.Builder().code(code).body(body).build()
    }
    private fun ok(data: String) = """{"success":true,"data":$data}"""
    private fun refused(code: String, message: String) = """{"success":false,"error":{"code":"$code","message":"$message"}}"""
    private fun page(items: String, hasNext: Boolean = false, pageIndex: Int = 0) = ok("""{"content":[$items],"page":$pageIndex,"size":100,"totalElements":1,"totalPages":1,"hasNext":$hasNext}""")
    private fun tokens(access: String, refresh: String) =
        ok("""{"tokenType":"Bearer","accessToken":"$access","accessTokenExpiresIn":1800,"refreshToken":"$refresh","refreshTokenExpiresIn":1209600,"member":{"id":7,"email":"x@example.com","name":"n","role":"PROVIDER"}}""")
    private val profile = ok("""{"id":7,"email":"x@example.com","name":"n","phone":"01012345678","role":"PROVIDER","status":"ACTIVE","createdAt":"2026-10-20T21:00:00"}""")
    private fun spaceJson(id: Long, status: String = "PUBLISHED", comment: String? = null) =
        """{"id":$id,"title":"공간$id","status":"$status","reviewComment":${comment?.let { "\"$it\"" }},"dailyPrice":50000,"photoCount":3,"proofCount":1,"availableDateCount":14}"""
    private val fixedToday = LocalDate.of(2026, 11, 20)
    private val requestStart = fixedToday.plusDays(11)
    private val requestEnd = requestStart.plusDays(2)
    private fun summaryJson(id: Long, status: String = "PENDING", negotiation: String = "NONE") =
        """{"id":$id,"status":"$status","spaceId":1,"applicantName":"신청자$id","activityTitle":"활동$id","startDate":"$requestStart","endDate":"$requestEnd","totalPrice":100000,"negotiationStatus":"$negotiation"}"""
    private fun detailJson(id: Long, status: String = "PENDING") =
        """{"id":$id,"status":"$status","statusReason":null,"space":{"id":1},"applicant":{"name":"신청자$id"},"activityTitle":"활동$id","plan":"계획$id","startDate":"$requestStart","endDate":"$requestEnd","totalPrice":100000,"negotiationStatus":"NONE"}"""

    private val spacesKey = "GET /api/v1/provider/spaces"
    private val requestsKey = "GET /api/v1/provider/applications"
    private val approve5 = "POST /api/v1/provider/applications/5/approve"
    private val refreshKey = "POST /api/v1/auth/refresh"
    private val meKey = "GET /api/v1/members/me"
    private fun count(key: String) = seen.count { it.key == key }

    private lateinit var repo: RemoteProviderRepository

    @Before fun setUp() {
        Dispatchers.setMain(main)
        script("POST /api/v1/auth/login", 200, tokens("a1", "r1"))
        runBlocking { session.login("x@example.com", "p") }
        seen.clear()
        repo = RemoteProviderRepository(session.snapshot.value, session, remote, ImageUrlResolver(server.url("/").toString()))
    }
    @After fun tearDown() {
        holds.values.forEach { it.countDown() }
        // A real executor can still deliver a read or collect session state after an assertion.
        // Finish those scopes before replacing Dispatchers.Main for the next test.
        runBlocking(main) {
            val jobs = viewModels.mapNotNull { it.viewModelScope.coroutineContext[Job] }
            jobs.forEach { it.cancel() }
            jobs.joinAll()
        }
        Dispatchers.resetMain(); main.close(); server.close()
    }

    private fun load(spaces: String = page(spaceJson(1)), requests: String = page(summaryJson(5))) {
        script(spacesKey, 200, spaces); script(requestsKey, 200, requests)
    }
    private fun vm(today: () -> LocalDate = { fixedToday }) =
        ProviderViewModel(repo, SavedStateHandle(), today = today).also { viewModels += it }
    private fun ProviderViewModel.await(condition: (ProviderUiState) -> Boolean) =
        runBlocking { withTimeout(5_000) { state.first(condition) } }
    private fun ProviderViewModel.loaded() = await { !it.loading && it.error == null }
    private fun await(condition: () -> Boolean) = runBlocking {
        withTimeout(5_000) { while (!condition()) kotlinx.coroutines.delay(5) }
    }

    // ---- reads ----

    @Test fun spacesMapEveryPageWithTheBearerToken() = runBlocking {
        script(spacesKey, 200, page(spaceJson(1, "REVISION_REQUESTED", "사유") + "," + spaceJson(2, "PUBLISHED", "지난 사유"), hasNext = true))
        script(spacesKey, 200, page(spaceJson(3, "FUTURE_STATUS"), pageIndex = 1))
        val spaces = repo.spaces()
        assertEquals(listOf("1", "2", "3"), spaces.map { it.id })
        assertEquals(listOf(SpaceStatus.RevisionRequested, SpaceStatus.Published, null), spaces.map { it.status })
        assertEquals(listOf("사유", null, null), spaces.map { it.fixReason })
        assertEquals("공간1", spaces[0].name); assertEquals("50,000원 / 일 · 사진 3장 · 증빙 1건", spaces[0].summary)
        assertEquals(listOf("Bearer a1", "Bearer a1"), seen.map { it.auth })
    }

    @Test fun requestsMapAndAnUnknownStatusHasNoRow() = runBlocking {
        script(requestsKey, 200, page(summaryJson(5, negotiation = "WAITING_PROVIDER") + "," + summaryJson(6, "FUTURE_STATUS")))
        val request = repo.requests().single()
        assertEquals("5", request.id); assertEquals("1", request.spaceId); assertEquals("신청자5", request.applicant)
        assertEquals(requestEnd, request.end); assertEquals(100_000, request.agreedPrice)
        assertNull(request.plan); assertTrue(request.negotiating)
    }

    @Test fun aReadRefreshesAndReplaysOnceAfterA401() = runBlocking {
        script(spacesKey, 401, refused("EXPIRED_TOKEN", "m")); script(refreshKey, 200, tokens("a2", "r2")); load()
        assertEquals("1", repo.spaces().single().id)
        assertEquals(listOf(spacesKey, refreshKey, spacesKey), seen.map { it.key })
        assertEquals("Bearer a2", seen.last().auth)
    }

    @Test fun readFailuresAreTyped() {
        script(spacesKey, 403, refused("FORBIDDEN", "m"))
        assertThrows(ProviderAccessException::class.java) { runBlocking { repo.spaces() } }
        assertEquals("a 403 is not an expired token", 0, count(refreshKey))
        script(spacesKey, 500, refused("INTERNAL_SERVER_ERROR", "m"))
        assertThrows(IOException::class.java) { runBlocking { repo.spaces() } }
        script(spacesKey, 200, """{"success":true}""")
        assertThrows(IOException::class.java) { runBlocking { repo.spaces() } }
    }

    // ---- decisions ----

    @Test fun aDecisionIsSentOnceOn401AndTheNextTapCarriesTheRenewedToken() {
        script(approve5, 401, refused("EXPIRED_TOKEN", "m"))
        script(meKey, 401, refused("EXPIRED_TOKEN", "m")); script(refreshKey, 200, tokens("a2", "r2")); script(meKey, 200, profile)
        assertThrows(ProviderAccessException::class.java) { runBlocking { repo.approve("5") } }
        assertEquals(1, count(approve5)); assertEquals("a2", store.value?.accessToken)

        script(approve5, 200, ok(detailJson(5, "APPROVED")))
        val decided = runBlocking { repo.approve("5") }
        assertEquals(RequestStatus.Approved, decided.status); assertEquals("계획5", decided.plan)
        assertEquals(2, count(approve5)); assertEquals("Bearer a2", seen.last { it.key == approve5 }.auth)
    }

    @Test fun aDecisionWithADeadSessionEndsItWithoutReplay() {
        script(approve5, 401, refused("EXPIRED_TOKEN", "m"))
        script(meKey, 401, refused("EXPIRED_TOKEN", "m")); script(refreshKey, 401, refused("INVALID_REFRESH_TOKEN", "m"))
        assertThrows(ProviderAccessException::class.java) { runBlocking { repo.approve("5") } }
        assertEquals(1, count(approve5)); assertNull(store.value); assertTrue(session.snapshot.value.expired)
    }

    @Test fun decisionFailuresAreTypedAndUseTheServerMessage() {
        script(approve5, 409, refused("PRICE_NEGOTIATION_IN_PROGRESS", "가격 협의가 끝나지 않았습니다."))
        assertEquals("가격 협의가 끝나지 않았습니다.", assertThrows(ApprovalBlockedException::class.java) { runBlocking { repo.approve("5") } }.message)
        script(approve5, 403, refused("NOT_APPLICATION_PARTICIPANT", "본인이 받은 신청만 다룰 수 있습니다."))
        assertEquals("본인이 받은 신청만 다룰 수 있습니다.", assertThrows(ProviderAccessException::class.java) { runBlocking { repo.approve("5") } }.message)
        script(approve5, 500, refused("INTERNAL_SERVER_ERROR", "m"))
        assertThrows(DecisionOutcomeUnknownException::class.java) { runBlocking { repo.approve("5") } }
        script(approve5, 200, """{"success":true}""")
        assertThrows(DecisionOutcomeUnknownException::class.java) { runBlocking { repo.approve("5") } }
        assertEquals(4, count(approve5))
    }

    @Test fun anUnreachableServerLeavesTheOutcomeUnknown() {
        server.close()
        assertThrows(DecisionOutcomeUnknownException::class.java) { runBlocking { repo.approve("5") } }
    }

    @Test fun rejectSendsTheReason() = runBlocking {
        script("POST /api/v1/provider/applications/5/reject", 200, ok(detailJson(5, "REJECTED").replace(""""statusReason":null""", """"statusReason":"공사"""")))
        val decided = repo.reject("5", "공사")
        assertEquals(RequestStatus.Rejected, decided.status); assertEquals("공사", decided.statusReason)
        assertEquals("""{"reason":"공사"}""", seen.single().body)
    }

    // ---- through the screens' state ----

    @Test fun loadingThenAnEmptyAccount() {
        holds[spacesKey] = CountDownLatch(1)
        load(page(""), page(""))
        val vm = vm()
        assertTrue(vm.state.value.loading)
        holds.getValue(spacesKey).countDown()
        val s = vm.loaded()
        assertTrue(s.spaces.isEmpty()); assertTrue(s.requests.isEmpty()); assertNull(s.error)
    }

    @Test fun aFailedLoadShowsAnErrorAndRetryRecovers() {
        script(spacesKey, 500, refused("INTERNAL_SERVER_ERROR", "m"))
        val vm = vm()
        assertEquals("내 공간을 불러오지 못했어요", vm.await { it.error != null }.error)
        load()
        vm.load()
        assertEquals(1, vm.loaded().spaces.size)
    }

    @Test fun a403OnAReadDropsWhatWasShownAndSaysWhy() {
        load()
        val vm = vm()
        vm.await { !it.loading && it.requests.isNotEmpty() }
        script(spacesKey, 403, refused("FORBIDDEN", "m"))
        vm.load()
        val s = vm.await { !it.loading && it.error != null }
        assertEquals("이 계정으로는 제공자 정보를 볼 수 없어요", s.error)
        assertTrue(s.spaces.isEmpty()); assertTrue(s.requests.isEmpty())
        assertEquals("the session stays: a 403 is not a logout", 7L, store.value?.memberId)
    }

    @Test fun anExpiredPendingRequestCannotBeApprovedUnderInjectedClock() {
        load()
        val vm = vm(today = { requestStart.plusDays(1) })
        vm.await { !it.loading && it.requests.isNotEmpty() }
        assertEquals(0, vm.state.value.pendingCount)
        script("GET /api/v1/applications/5", 200, ok(detailJson(5)))
        vm.open(ProviderScreen.Review("5"))
        vm.await { it.reviewPlan != null }
        vm.askApprove(); vm.confirmApprove()
        assertNull((vm.state.value.screen as? ProviderScreen.Review)?.confirm)
        assertEquals(0, count(approve5))
    }

    @Test fun aDoubleConfirmSendsOneDecision() {
        load()
        val vm = vm()
        vm.await { it.requests.isNotEmpty() }
        script("GET /api/v1/applications/5", 200, ok(detailJson(5)))
        vm.open(ProviderScreen.Review("5"))
        assertEquals("계획5", vm.await { it.reviewPlan != null }.reviewPlan)
        holds[approve5] = CountDownLatch(1)
        script(approve5, 200, ok(detailJson(5, "APPROVED"))); script(requestsKey, 200, page(summaryJson(5, "APPROVED")))
        vm.askApprove(); vm.confirmApprove(); vm.confirmApprove()
        vm.askApprove(); vm.confirmApprove()
        await { count(approve5) == 1 }
        assertTrue(vm.state.value.submitting)
        holds.getValue(approve5).countDown()
        val s = vm.await { !it.submitting && it.requests.single().status == RequestStatus.Approved }
        assertEquals(1, count(approve5)); assertFalse(s.screen is ProviderScreen.Review)
    }

    @Test fun aLostDecisionAnswerReReadsTheListAndIsNotResent() {
        load()
        val vm = vm()
        vm.await { it.requests.isNotEmpty() }
        script("GET /api/v1/applications/5", 200, ok(detailJson(5)))
        vm.open(ProviderScreen.Review("5")); vm.await { it.reviewPlan != null }
        script(approve5, 500, refused("INTERNAL_SERVER_ERROR", "m")); script(requestsKey, 200, page(summaryJson(5, "APPROVED")))
        vm.askApprove(); vm.confirmApprove()
        val s = vm.await { !it.submitting && it.requests.single().status == RequestStatus.Approved }
        assertEquals(1, count(approve5))
        assertFalse("the review of a decided request closes", s.screen is ProviderScreen.Review)
    }

    @Test fun aFailedPlanLoadCanBeRetriedAndDoesNotHideTheReview() {
        load()
        val vm = vm()
        vm.await { it.requests.isNotEmpty() }
        script("GET /api/v1/applications/5", 500, refused("INTERNAL_SERVER_ERROR", "m"))
        vm.open(ProviderScreen.Review("5"))
        assertTrue(vm.await { it.reviewPlanFailed }.screen is ProviderScreen.Review)
        script("GET /api/v1/applications/5", 200, ok(detailJson(5)))
        vm.retryReviewPlan()
        assertEquals("계획5", vm.await { it.reviewPlan != null }.reviewPlan)
    }

    @Test fun signingOutDuringARequestDropsTheOldAccountsData() {
        load()
        val vm = vm()
        vm.await { it.requests.isNotEmpty() }
        holds[spacesKey] = CountDownLatch(1)
        script(spacesKey, 200, page(spaceJson(9)))
        vm.load()
        await { count(spacesKey) == 2 }
        script("POST /api/v1/auth/logout", 200, """{"success":true}""")
        runBlocking { session.signOut() }
        val s = vm.await { it.spaces.isEmpty() && it.requests.isEmpty() && !it.loading }
        assertNull(s.error)
        holds.getValue(spacesKey).countDown()
        vm.load() // inert: this VM belongs to the identity that ended
        assertEquals(emptyList<Space>(), vm.state.value.spaces)
        assertEquals(2, count(spacesKey))
    }

    @Test fun aRepositoryOfAnOlderIdentitySendsNothing() {
        script("POST /api/v1/auth/logout", 200, """{"success":true}""")
        runBlocking { session.signOut() }
        script("POST /api/v1/auth/login", 200, tokens("b1", "s1"))
        runBlocking { session.login("x@example.com", "p") }
        seen.clear()
        assertThrows(ProviderAccessException::class.java) { runBlocking { repo.approve("5") } }
        assertThrows(ProviderAccessException::class.java) { runBlocking { repo.spaces() } }
        assertTrue(seen.isEmpty())
    }

    private val editableSpace = """{"id":1,"status":"PUBLISHED","title":"기존 공간","description":"소개","address":"시흥시","latitude":0,"longitude":-180,
        "areaSqm":33.060,"buildingUse":"SALES","commercialTheme":null,"dailyPrice":0,"rules":"수칙","buildingName":"건물","unitNumber":"101",
        "facilities":["WIFI"],"activityTypes":["POPUP_STORE"],"availableDates":["2026-11-06","2026-11-08"],"photos":[{"id":10,"sortOrder":0}],
        "proofs":[{"id":20,"fileSize":3,"originalName":"계약서.pdf","proofType":"LEASE_CONTRACT","url":"https://private.invalid/?token=SECRET"}]}"""

    private fun contractDraft() = SpaceDraft(name = "새 공간", description = "공간 소개", address = "시흥시", latitude = "0", longitude = "-180",
        area = "33.06", pricePerDay = "0", buildingUseCode = "SALES", facilityCodes = setOf("WIFI"), activityCodes = setOf("POPUP_STORE"),
        capacity = "10", equipment = listOf(EquipmentRow(" 접이식 테이블 ", "4"), EquipmentRow("빔프로젝터", "1")), negotiable = false, availableDates = listOf("2026-11-06", "2026-11-08"))

    @Test fun detailRetainsEditableFieldsAndIrregularDatesWithoutProofLinks() = runBlocking {
        script("GET /api/v1/provider/spaces/1", 200, ok(editableSpace))
        val detail = repo.space("1")
        assertEquals("33.06", detail.draft.area); assertEquals("0", detail.draft.latitude); assertEquals("-180", detail.draft.longitude)
        assertEquals(listOf("2026-11-06", "2026-11-08"), detail.draft.availableDates)
        assertEquals("101", detail.draft.unitNumber); assertEquals("계약서.pdf", detail.proofs.single().name)
        assertFalse("signed links never enter state", "$detail ${detail.draft} ${detail.proofs}".contains("SECRET"))
    }

    @Test fun createSendsCapacityEquipmentAndNegotiationAsTheServerNamesThem() = runBlocking {
        script("POST /api/v1/provider/spaces", 201, ok(editableSpace))
        assertEquals("1", repo.submit(contractDraft()))
        val body = seen.last().body!!
        for (field in listOf("title", "description", "latitude", "longitude", "areaSqm", "buildingUse", "activityTypes", "availableDates")) assertTrue(field, body.contains("\"$field\""))
        assertTrue(body, body.contains("\"maxCapacity\":10"))
        // Trimmed names, typed order kept, quantities as numbers.
        assertTrue(body, body.contains("\"equipment\":[{\"name\":\"접이식 테이블\",\"quantity\":4},{\"name\":\"빔프로젝터\",\"quantity\":1}]"))
        assertTrue(body, body.contains("\"priceNegotiable\":false"))
        for (absent in listOf("capacity", "negotiable", "region", "period")) assertFalse(absent, body.contains("\"$absent\""))
        assertTrue(body, body.contains("\"areaSqm\":33.06"))
        assertEquals("Bearer a1", seen.last().auth)
    }

    /** PUT replaces the space: a cleared capacity is left out (no limit), and equipment and negotiation are always sent. */
    @Test fun updateWithClearedOptionalsStillSendsEquipmentAndNegotiation() = runBlocking {
        script("PUT /api/v1/provider/spaces/1", 200, ok(editableSpace))
        repo.update("1", contractDraft().copy(capacity = "", equipment = emptyList(), negotiable = true), sendDates = false)
        val body = seen.last().body!!
        assertFalse(body, body.contains("maxCapacity"))
        assertTrue(body, body.contains("\"equipment\":[]")); assertTrue(body, body.contains("\"priceNegotiable\":true"))
    }

    /** Editing must not wipe what the server holds: the three fields read back into the draft and go out unchanged. */
    @Test fun editRoundTripKeepsCapacityEquipmentAndNegotiation() = runBlocking {
        val held = editableSpace.replace("\"rules\":\"수칙\",", "\"rules\":\"수칙\",\"maxCapacity\":12,\"priceNegotiable\":false," +
            "\"equipment\":[{\"name\":\"의자\",\"quantity\":10},{\"name\":\"Table\",\"quantity\":2}],")
        script("GET /api/v1/provider/spaces/1", 200, ok(held))
        val draft = repo.space("1").draft
        assertEquals("12", draft.capacity); assertFalse(draft.negotiable)
        assertEquals(listOf("의자" to "10", "Table" to "2"), draft.equipment.map { it.name to it.quantity })
        assertNull(draft.stepError(0)); assertNull(draft.stepError(1))
        script("PUT /api/v1/provider/spaces/1", 200, ok(held))
        repo.update("1", draft, sendDates = false)
        val body = seen.last().body!!
        assertTrue(body, body.contains("\"maxCapacity\":12") && body.contains("\"priceNegotiable\":false") &&
            body.contains("\"equipment\":[{\"name\":\"의자\",\"quantity\":10},{\"name\":\"Table\",\"quantity\":2}]"))
        // An older server without the fields reads as no limit, no equipment, negotiable.
        script("GET /api/v1/provider/spaces/1", 200, ok(editableSpace))
        repo.space("1").draft.let { assertEquals("", it.capacity); assertTrue(it.equipment.isEmpty()); assertTrue(it.negotiable) }
    }

    @Test fun equipmentRefusalsNameTheRowAndField() {
        val key = "POST /api/v1/provider/spaces"
        fun refusal(field: String) = """{"success":false,"error":{"code":"INVALID_INPUT","fieldErrors":[{"field":"$field","reason":"확인해 주세요"}]}}"""
        listOf("equipment[1].quantity" to "2번째 비품 수량", "equipment[0].name" to "1번째 비품 이름", "equipmentNamesUnique" to "비품",
            "maxCapacity" to "최대 수용 인원", "priceNegotiable" to "가격 협의", "equipment[99999].name" to "입력값").forEach { (field, label) ->
            script(key, 400, refusal(field))
            assertEquals("$label: 확인해 주세요", assertThrows(SpaceRefusedException::class.java) { runBlocking { repo.submit(contractDraft()) } }.message)
        }
    }

    @Test fun conversationIsOpenedFromTheApplicationAndBadgeReadsOneUnrepliedPage() = runBlocking {
        script("POST /api/v1/applications/5/conversation", 200, ok("""{"id":9007199254740993,"unreadCount":0}"""))
        assertEquals("9007199254740993", repo.openConversation("5"))
        script("POST /api/v1/applications/5/conversation", 200, ok("""{"id":0}"""))
        assertThrows(IOException::class.java) { runBlocking { repo.openConversation("5") } }
        script("POST /api/v1/applications/5/conversation", 403, refused("NOT_APPLICATION_PARTICIPANT", "참여자가 아니에요"))
        assertEquals("참여자가 아니에요", assertThrows(ProviderAccessException::class.java) { runBlocking { repo.openConversation("5") } }.message)
        script("POST /api/v1/applications/5/conversation", 404, refused("NOT_FOUND", "no route"))
        assertThrows(ProviderFeatureUnavailableException::class.java) { runBlocking { repo.openConversation("5") } }
        script("GET /api/v1/provider/reviews", 200, ok("""{"content":[],"page":0,"size":1,"totalElements":4,"totalPages":4,"hasNext":true}"""))
        assertEquals(4, repo.unrepliedReviewCount())
        assertEquals("/api/v1/provider/reviews?replied=false&page=0&size=1", seen.last().target)
    }

    @Test fun createValidationRefusalNamesTheFieldButAnEmptySuccessIsUnknown() {
        val key = "POST /api/v1/provider/spaces"
        script(key, 400, """{"success":false,"error":{"code":"INVALID_INPUT","fieldErrors":[{"field":"address","reason":"확인해 주세요"}]}}""")
        assertEquals("도로명 주소: 확인해 주세요", assertThrows(SpaceRefusedException::class.java) { runBlocking { repo.submit(contractDraft()) } }.message)
        script(key, 201, """{"success":true}""")
        assertThrows(DecisionOutcomeUnknownException::class.java) { runBlocking { repo.submit(contractDraft()) } }
        script("PUT /api/v1/provider/spaces/1", 200, """{"success":true}""")
        assertThrows(DecisionOutcomeUnknownException::class.java) { runBlocking { repo.update("1", contractDraft(), false) } }
    }

    @Test fun createOn401RefreshesWithoutReplayingTheMutation() {
        val key = "POST /api/v1/provider/spaces"
        script(key, 401, refused("EXPIRED_TOKEN", "m"))
        script(meKey, 401, refused("EXPIRED_TOKEN", "m")); script(refreshKey, 200, tokens("a2", "r2")); script(meKey, 200, profile)
        assertThrows(ProviderAccessException::class.java) { runBlocking { repo.submit(contractDraft()) } }
        assertEquals(1, count(key)); assertEquals("a2", store.value?.accessToken)
        script(key, 201, ok(editableSpace))
        assertEquals("1", runBlocking { repo.submit(contractDraft()) })
        assertEquals(2, count(key)); assertEquals("Bearer a2", seen.last { it.key == key }.auth)
    }

    @Test fun missingUploadDataIsUnknownWhileDeleteMayLegitimatelyHaveNoData() = runBlocking {
        script("POST /api/v1/provider/spaces/1/photos", 201, """{"success":true}""")
        assertThrows(DecisionOutcomeUnknownException::class.java) {
            runBlocking { repo.addPhotos("1", listOf(attachmentFixture(AttachmentKind.Photo))) { java.io.ByteArrayInputStream(ByteArray(1024)) } }
        }
        script("DELETE /api/v1/provider/spaces/1/photos/10", 200, """{"success":true}""")
        repo.deletePhoto("1", "10")
    }

    @Test fun anUnexpectedDecisionStatusIsNotDisplayedAsAnApprovalSuccess() {
        script(approve5, 200, ok(detailJson(5, "PENDING")))
        assertThrows(DecisionOutcomeUnknownException::class.java) { runBlocking { repo.approve("5") } }
    }

    @Test fun reviewReplyValidatesBeforeSendingThenMapsTheConfirmedReply() = runBlocking {
        assertThrows(SpaceRefusedException::class.java) { runBlocking { repo.replyToReview("8", " ") } }
        val key = "POST /api/v1/reviews/8/reply"
        assertEquals(0, count(key))
        script(key, 200, ok("""{"id":8,"reply":"감사해요"}"""))
        assertEquals("감사해요", repo.replyToReview("8", "  감사해요  ").reply)
        assertEquals("""{"content":"감사해요"}""", seen.last().body)
    }

    @Test fun conversationLinksMapFromBothListAndDetailWithoutInventingAnId() = runBlocking {
        for (link in listOf("null", "0", "-1", "9007199254740993")) {
            val expected = link.takeIf { it == "9007199254740993" }
            script(requestsKey, 200, page(summaryJson(5).dropLast(1) + ",\"conversationId\":$link}"))
            assertEquals(expected, repo.requests().single().conversationId)
            script("GET /api/v1/applications/5", 200, ok(detailJson(5).dropLast(1) + ",\"conversationId\":$link}"))
            assertEquals(expected, repo.request("5").conversationId)
        }
        script(requestsKey, 200, page(summaryJson(5)))
        assertNull(repo.requests().single().conversationId)
    }

    @Test fun scopedReadsSendTheSpaceFilterOnEveryPage() = runBlocking {
        script(requestsKey, 200, page(summaryJson(5), hasNext = true))
        script(requestsKey, 200, page(summaryJson(6), pageIndex = 1))
        assertEquals(listOf("5", "6"), repo.requestsOf("1").map { it.id })
        assertEquals(listOf("/api/v1/provider/applications?spaceId=1&page=0&size=100", "/api/v1/provider/applications?spaceId=1&page=1&size=100"), seen.map { it.target })
        // A row of another space in the answer is dropped rather than shown under this space.
        script(requestsKey, 200, page(summaryJson(7)))
        assertTrue(repo.requestsOf("2").isEmpty())
        assertThrows(IOException::class.java) { runBlocking { repo.requestsOf("not-a-number") } }

        seen.clear()
        val key = "GET /api/v1/provider/reviews"
        script(key, 200, ok("""{"content":[{"id":8,"spaceId":3}],"page":0,"size":100,"totalElements":2,"totalPages":2,"hasNext":true}"""))
        script(key, 200, ok("""{"content":[{"id":9,"spaceId":3},{"id":10,"spaceId":4}],"page":1,"size":100,"totalElements":2,"totalPages":2,"hasNext":false}"""))
        assertEquals(listOf("8", "9"), repo.reviewsOf("3").map { it.id })
        assertEquals(listOf("/api/v1/provider/reviews?spaceId=3&page=0&size=100", "/api/v1/provider/reviews?spaceId=3&page=1&size=100"), seen.map { it.target })
    }

    @Test fun scopedApplicationAndReviewResultsPastFiftyPagesAreComplete() = runBlocking {
        val reviewsKey = "GET /api/v1/provider/reviews"
        for (page in 0..50) {
            script(requestsKey, 200, page(summaryJson(page + 1L), hasNext = page < 50, pageIndex = page))
            script(reviewsKey, 200, page("""{"id":${page + 1},"spaceId":1}""", hasNext = page < 50, pageIndex = page))
        }
        assertEquals((1..51).map(Int::toString), repo.requestsOf("1").map { it.id })
        assertEquals((1..51).map(Int::toString), repo.reviewsOf("1").map { it.id })
        assertEquals(51, count(requestsKey)); assertEquals(51, count(reviewsKey))
        assertTrue(seen.all { "spaceId=1" in it.target && "size=100" in it.target })
        assertTrue(seen.any { "page=50" in it.target })
        seen.clear()
        for (id in listOf("0", "-1", "invalid")) {
            assertThrows(IOException::class.java) { runBlocking { repo.requestsOf(id) } }
            assertThrows(IOException::class.java) { runBlocking { repo.reviewsOf(id) } }
        }
        assertTrue(seen.isEmpty())
    }

    @Test fun receivedReviewsReadAllPagesAndKeepUnavailabilityAndAuthorizationFailures() = runBlocking {
        val key = "GET /api/v1/provider/reviews"
        val review = """{"id":8,"spaceId":3,"spaceTitle":"fixture","reviewerName":"fixture author","rating":5,"content":"fixture content","reply":null}"""
        script(key, 200, ok("""{"content":[$review],"page":0,"size":100,"totalElements":3,"totalPages":2,"hasNext":true}"""))
        script(key, 200, ok("""{"content":[{"id":9,"spaceId":0,"reply":"existing"},{"id":10,"spaceId":-1}],"page":1,"size":100,"totalElements":3,"totalPages":2,"hasNext":false}"""))
        val rows = repo.reviews()
        assertEquals(listOf("8", "9", "10"), rows.map { it.id }); assertEquals("existing", rows[1].reply)
        assertEquals(listOf("3", null, null), rows.map { it.spaceId })
        assertFalse(rows.toString().contains("fixture")); assertEquals(2, count(key))
        script(key, 404, refused("NOT_FOUND", "unavailable"))
        assertThrows(ProviderFeatureUnavailableException::class.java) { runBlocking { repo.reviews() } }
        script(key, 403, refused("FORBIDDEN", "no access"))
        assertThrows(ProviderAccessException::class.java) { runBlocking { repo.reviews() } }
        script(key, 200, page(review, pageIndex = 2))
        assertThrows(IOException::class.java) { runBlocking { repo.reviews() } }
        script(key, 200, page("$review,$review"))
        assertThrows(IOException::class.java) { runBlocking { repo.reviews() } }
        script(key, 200, page(""))
        assertTrue(repo.reviews().isEmpty())
    }

    @Test fun invalidPageAndDuplicateIdsFailWithoutShowingAPartialList() {
        script(spacesKey, 200, page(spaceJson(1), pageIndex = 2))
        assertThrows(IOException::class.java) { runBlocking { repo.spaces() } }
        script(spacesKey, 200, page(spaceJson(1) + "," + spaceJson(1)))
        assertThrows(IOException::class.java) { runBlocking { repo.spaces() } }
        script(spacesKey, 200, page("", hasNext = true))
        assertThrows(IOException::class.java) { runBlocking { repo.spaces() } }
    }

    @Test fun pagedConversionKeepsWholeListFailurePrecedence() {
        val badDate = summaryJson(5).replace(requestStart.toString(), "not-a-date")
        // A bad row or duplicate on an earlier page still yields to a later page's failure.
        script(requestsKey, 200, page(badDate, hasNext = true)); script(requestsKey, 403, refused("FORBIDDEN", "m"))
        assertThrows(ProviderAccessException::class.java) { runBlocking { repo.requests() } }
        script(requestsKey, 200, page(summaryJson(5) + "," + summaryJson(5), hasNext = true)); script(requestsKey, 200, page("", hasNext = true, pageIndex = 1))
        assertThrows(IOException::class.java) { runBlocking { repo.requests() } }
        // A bad row beats a duplicate, wherever each appears; the duplicate alone is the generic IOException.
        script(requestsKey, 200, page(summaryJson(5), hasNext = true)); script(requestsKey, 200, page(summaryJson(5) + "," + badDate, pageIndex = 1))
        assertThrows(java.time.format.DateTimeParseException::class.java) { runBlocking { repo.requests() } }
        script(requestsKey, 200, page(summaryJson(5), hasNext = true)); script(requestsKey, 200, page(summaryJson(5), pageIndex = 1))
        val duplicate = assertThrows(IOException::class.java) { runBlocking { repo.requests() } }
        assertEquals("duplicate provider rows", duplicate.message)
        // Rows without a known status are dropped before the ID check, so they never count as duplicates.
        script(requestsKey, 200, page(summaryJson(5) + "," + summaryJson(6, "FUTURE_STATUS"), hasNext = true))
        script(requestsKey, 200, page(summaryJson(6, "FUTURE_STATUS") + "," + summaryJson(7), pageIndex = 1))
        assertEquals(listOf("5", "7"), runBlocking { repo.requests() }.map { it.id })
    }

    @Test fun registrationIsAvailableOnlyThroughTheRemoteContract() {
        load()
        val vm = vm(); vm.loaded()
        assertTrue(vm.state.value.registrationAvailable)
        assertTrue(vm.state.value.serverBacked)
        vm.open(ProviderScreen.Register())
        assertTrue(vm.state.value.screen is ProviderScreen.Register)
        // No mutation is sent by opening the form; invalid required fields still block submission.
        vm.nextStep()
        assertEquals("공간명을 입력해 주세요", vm.state.value.draftError)
        assertEquals(0, count("POST /api/v1/provider/spaces"))
    }

    // ---- space writes over the real session ----

    /** PUT replaces every field: one the form does not hold back would be wiped on the server. */
    @Test fun anUntouchedDetailGoesBackThroughPutWithEveryFieldIntact() = runBlocking {
        script("GET /api/v1/provider/spaces/1", 200, ok(editableSpace.replace("\"commercialTheme\":null", "\"commercialTheme\":\"CAFE_STREET\"")))
        val detail = repo.space("1")
        script("PUT /api/v1/provider/spaces/1", 200, ok(editableSpace))
        repo.update("1", detail.draft, sendDates = false)
        val body = seen.last().body!!
        for (kept in listOf("\"rules\":\"수칙\"", "\"buildingName\":\"건물\"", "\"unitNumber\":\"101\"", "\"commercialTheme\":\"CAFE_STREET\"", "\"facilities\":[\"WIFI\"]",
            "\"activityTypes\":[\"POPUP_STORE\"]", "\"latitude\":0.0", "\"longitude\":-180.0", "\"areaSqm\":33.06", "\"dailyPrice\":0", "\"buildingUse\":\"SALES\"")) {
            assertTrue(kept, body.contains(kept))
        }
        assertFalse("calendar kept by leaving it out", body.contains("availableDates"))
    }

    @Test fun invalidCoordinatesCanNeverReachTheWire() {
        for ((lat, lng) in listOf("" to "126.7", "37.3" to "", "NaN" to "126.7", "37.3" to "Infinity", "37,3" to "126.7", "90.0001" to "126.7", "37.3" to "-180.5", "1e1" to "126.7")) {
            val draft = contractDraft().copy(latitude = lat, longitude = lng, proof = attachmentFixture(AttachmentKind.Proof))
            assertNotNull("$lat/$lng", draft.stepError(0))
            assertThrows(IllegalStateException::class.java) { draft.toWrite(sendDates = true) }
        }
        for ((lat, lng) in listOf("0" to "0", "-90" to "-180", "90" to "180", "0.0" to "-0.0", "37.3517" to "126.7428")) {
            val write = contractDraft().copy(latitude = lat, longitude = lng).toWrite(sendDates = true)
            assertEquals(lat.toDouble(), write.latitude, 0.0); assertEquals(lng.toDouble(), write.longitude, 0.0)
        }
        assertFalse(contractDraft().toWrite(sendDates = true).toString().contains("시흥"))
    }

    private val reader = object : ProviderAttachmentReader {
        override suspend fun inspect(uri: String, kind: AttachmentKind) = attachmentFixture(kind, uri)
        override fun openForUpload(uri: String) = java.io.ByteArrayInputStream("BYTES-$uri".padEnd(1024).toByteArray()) // the size inspect reported
    }

    @Test fun aWholeRegistrationReachesTheServerInOrderAndOnlyThenSaysSo() {
        load()
        val vm = ProviderViewModel(repo, SavedStateHandle(), reader, today = { fixedToday }).also { viewModels += it }; vm.loaded()
        script("POST /api/v1/provider/spaces", 201, ok(editableSpace))
        script("POST /api/v1/provider/spaces/1/proofs", 201, ok("""{"id":20,"fileSize":3}"""))
        script("POST /api/v1/provider/spaces/1/photos", 201, ok("""[{"id":10,"sortOrder":0}]"""))
        load(page(spaceJson(1) + "," + spaceJson(2)))
        seen.clear()
        vm.open(ProviderScreen.Register(4))
        vm.editDraft { contractDraft().copy(proof = attachmentFixture(AttachmentKind.Proof), proofTypeCode = "LEASE_CONTRACT", photos = listOf(attachmentFixture(AttachmentKind.Photo))) }
        vm.nextStep()
        vm.await { it.screen == ProviderScreen.Home && it.spaces.size == 2 && !it.submitting } // the home list is what the server now says
        assertEquals(listOf("POST /api/v1/provider/spaces", "POST /api/v1/provider/spaces/1/proofs", "POST /api/v1/provider/spaces/1/photos"), seen.map { it.key }.filter { it.startsWith("POST") })
        val proof = seen.first { it.key.endsWith("/proofs") }
        assertTrue(proof.body!!.contains("name=\"file\"")); assertTrue(proof.body.contains("BYTES-content://fixture/Proof"))
        assertTrue(seen.first { it.key.endsWith("/photos") }.body!!.contains("name=\"files\""))
        assertEquals(SpaceDraft(), vm.state.value.draft)
    }

    @Test fun aLostRegistrationAnswerLeavesTheFormAskingAndSendsNothingElse() {
        load()
        val vm = ProviderViewModel(repo, SavedStateHandle(), reader, today = { fixedToday }).also { viewModels += it }; vm.loaded()
        val key = "POST /api/v1/provider/spaces"
        script(key, 502, "<html>bad gateway</html>")
        load()
        vm.open(ProviderScreen.Register(4))
        vm.editDraft { contractDraft().copy(proof = attachmentFixture(AttachmentKind.Proof), proofTypeCode = "LEASE_CONTRACT") }
        vm.nextStep()
        vm.await { it.draft.outcomeUnknown && !it.submitting }
        vm.nextStep()
        assertEquals(1, count(key)); assertEquals(0, count("POST /api/v1/provider/spaces/1/proofs"))
        assertTrue(vm.state.value.draftError!!.isNotEmpty())
    }

    @Test fun anUploadOn401IsNotReplayedAndTheFileIsOpenedOnce() {
        val key = "POST /api/v1/provider/spaces/1/proofs"
        var opens = 0
        script(key, 401, refused("EXPIRED_TOKEN", "m"))
        script(meKey, 401, refused("EXPIRED_TOKEN", "m")); script(refreshKey, 200, tokens("a2", "r2")); script(meKey, 200, profile)
        assertThrows(ProviderAccessException::class.java) {
            runBlocking { repo.addProof("1", "LEASE_CONTRACT", attachmentFixture(AttachmentKind.Proof)) { opens++; java.io.ByteArrayInputStream(ByteArray(1024)) } }
        }
        assertEquals(1, count(key)); assertEquals(1, opens)
    }

    @Test fun spaceCommandFailuresAreTyped() {
        val key = "POST /api/v1/provider/spaces/1/pause"
        script(key, 409, refused("INVALID_SPACE_STATUS", "공개 중인 공간만 일시 중단할 수 있습니다."))
        assertEquals("공개 중인 공간만 일시 중단할 수 있습니다.", assertThrows(SpaceRefusedException::class.java) { runBlocking { repo.pause("1") } }.message)
        script(key, 403, refused("NOT_SPACE_OWNER", "본인이 등록한 공간만 관리할 수 있습니다."))
        assertThrows(ProviderAccessException::class.java) { runBlocking { repo.pause("1") } }
        script(key, 500, refused("INTERNAL_SERVER_ERROR", "m"))
        assertThrows(DecisionOutcomeUnknownException::class.java) { runBlocking { repo.pause("1") } }
        assertEquals(3, count(key))
    }

    @Test fun savedFileRowsFollowTheServersOrderAndGetProofsReadsTheList() = runBlocking {
        script("PUT /api/v1/provider/spaces/1/photos/order", 200, ok("""[{"id":11,"sortOrder":1},{"id":10,"sortOrder":0}]"""))
        assertEquals(listOf("10", "11"), repo.reorderPhotos("1", listOf("10", "11")).map { it.id })
        assertEquals("""{"photoIds":[10,11]}""", seen.last().body)
        script("GET /api/v1/provider/spaces/1/proofs", 200, ok("""[{"id":20,"fileSize":3,"proofType":"FUTURE","url":"https://private.invalid/?token=SECRET"}]"""))
        val proof = repo.proofs("1").single()
        assertEquals("FUTURE", proof.typeCode); assertFalse(proof.toString().contains("SECRET"))
    }

    // ---- price negotiation over the real session ----

    private fun offerJson(negotiation: String, total: Int = 100000, pending: Int? = null) =
        """{"id":5,"status":"PENDING","space":{"id":1},"applicant":{"name":"신청자"},"activityTitle":"활동","plan":"계획","startDate":"$requestStart","endDate":"$requestEnd",
            "listTotalPrice":120000,"totalPrice":$total,"negotiationStatus":"$negotiation","pendingOfferAmount":$pending}"""
    private val acceptKey = "POST /api/v1/applications/5/offers/accept"
    private val offerKey = "POST /api/v1/applications/5/offers"

    @Test fun negotiationCodesMapOnlyKnownTurnsAndAnUnknownOneStaysClosed() {
        script(requestsKey, 200, page(listOf("NONE", "AGREED", "WAITING_PROVIDER", "WAITING_APPLICANT", "FUTURE_CODE").mapIndexed { i, n -> summaryJson(i + 1L, negotiation = n) }.joinToString(",")))
        assertEquals(
            listOf(Negotiation.Settled, Negotiation.Settled, Negotiation.WaitingForProvider, Negotiation.WaitingForApplicant, Negotiation.Unknown),
            runBlocking { repo.requests() }.map { it.negotiation },
        )
    }

    @Test fun theDetailCarriesTheWaitingOfferAndTheCeiling() = runBlocking {
        script("GET /api/v1/applications/5", 200, ok(offerJson("WAITING_PROVIDER", pending = 90000)))
        val detail = repo.request("5")
        assertEquals(90000, detail.pendingOfferAmount); assertEquals(120000, detail.listTotalPrice)
        assertEquals(Negotiation.WaitingForProvider, detail.negotiation)
    }

    @Test fun acceptPostsNoFieldsAndMapsTheAgreement() = runBlocking {
        script(acceptKey, 200, ok(offerJson("AGREED", total = 90000)))
        val agreed = repo.acceptOffer("5")
        assertEquals(90000, agreed.agreedPrice); assertEquals(Negotiation.Settled, agreed.negotiation); assertNull(agreed.pendingOfferAmount)
        assertEquals(acceptKey, seen.last().key); assertEquals("Bearer a1", seen.last().auth)
    }

    @Test fun aCounterOfferPostsTheAmountAndOmitsAnAbsentMessage() = runBlocking {
        script(offerKey, 200, ok(offerJson("WAITING_APPLICANT", pending = 95000)))
        assertEquals(95000, repo.counterOffer("5", 95000, null).pendingOfferAmount)
        assertEquals(offerKey, seen.last().key); assertEquals("""{"amount":95000}""", seen.last().body)
        script(offerKey, 200, ok(offerJson("WAITING_APPLICANT", pending = 95000)))
        repo.counterOffer("5", 95000, "조정 부탁드려요")
        assertEquals("""{"amount":95000,"message":"조정 부탁드려요"}""", seen.last().body)
    }

    @Test fun offerFailuresAreTypedAndAMissingOrWrongAnswerIsUnknown() {
        fun accept() = runBlocking { repo.acceptOffer("5") }
        script(acceptKey, 409, refused("NO_PENDING_OFFER", "수락할 가격 제안이 없습니다."))
        assertEquals("수락할 가격 제안이 없습니다.", assertThrows(ApprovalBlockedException::class.java) { accept() }.message)
        script(acceptKey, 403, refused("NOT_APPLICATION_PARTICIPANT", "본인이 보내거나 받은 신청만 다룰 수 있습니다."))
        assertThrows(ProviderAccessException::class.java) { accept() }
        script(acceptKey, 502, "<html>bad gateway</html>")
        assertThrows(DecisionOutcomeUnknownException::class.java) { accept() }
        script(acceptKey, 200, """{"success":true}""")
        assertThrows(DecisionOutcomeUnknownException::class.java) { accept() }
        script(acceptKey, 200, ok(offerJson("WAITING_PROVIDER", pending = 90000))) // answered, but nothing was agreed
        assertThrows(DecisionOutcomeUnknownException::class.java) { accept() }
        script(acceptKey, 200, ok(offerJson("AGREED", total = 90000).replace(""""space":{"id":1},""", ""))) // no space to file it under
        assertThrows(DecisionOutcomeUnknownException::class.java) { accept() }
        script(acceptKey, 200, ok(offerJson("AGREED", total = 90000, pending = 90000))) // agreed, yet still pending an offer
        assertThrows(DecisionOutcomeUnknownException::class.java) { accept() }
        script(offerKey, 200, ok(offerJson("WAITING_APPLICANT", pending = 1))) // not the amount that was sent
        assertThrows(DecisionOutcomeUnknownException::class.java) { runBlocking { repo.counterOffer("5", 95000, null) } }
        script(offerKey, 400, refused("INVALID_OFFER_PRICE", "제안 금액은 1원 이상, 정가 합계 이하로 입력해 주세요."))
        assertThrows(ApprovalBlockedException::class.java) { runBlocking { repo.counterOffer("5", 200000, null) } }
    }

    @Test fun anOfferOn401RefreshesWithoutReplayingIt() {
        script(offerKey, 401, refused("EXPIRED_TOKEN", "m"))
        script(meKey, 401, refused("EXPIRED_TOKEN", "m")); script(refreshKey, 200, tokens("a2", "r2")); script(meKey, 200, profile)
        assertThrows(ProviderAccessException::class.java) { runBlocking { repo.counterOffer("5", 95000, null) } }
        assertEquals(1, count(offerKey)); assertEquals("a2", store.value?.accessToken)
    }

    @Test fun aRepositoryOfAnOlderIdentitySendsNoOffer() {
        script("POST /api/v1/auth/login", 200, tokens("b1", "b2"))
        runBlocking { session.signOut(); session.login("x@example.com", "p") }
        seen.clear()
        assertThrows(ProviderAccessException::class.java) { runBlocking { repo.acceptOffer("5") } }
        assertThrows(ProviderAccessException::class.java) { runBlocking { repo.counterOffer("5", 1, null) } }
        assertTrue(seen.isEmpty())
    }

    @Test fun buildingUseEtcRoundTripsThroughDescriptionPrefix() = runBlocking {
        val etcSpaceJson = editableSpace
            .replace("\"buildingUse\":\"SALES\"", "\"buildingUse\":\"ETC\"")
            .replace("\"description\":\"소개\"", "\"description\":\"[건축물 용도(기타): 복합 문화 공간]\\n소개\"")
        script("POST /api/v1/provider/spaces", 201, ok(etcSpaceJson))
        script("GET /api/v1/provider/spaces/1", 200, ok(etcSpaceJson))

        val draft = contractDraft().copy(
            buildingUseCode = BUILDING_USE_ETC,
            buildingUseEtc = "  복합 문화 공간  ",
            description = "  소개  ",
        )
        assertEquals("1", repo.submit(draft))
        val body = seen.last().body!!
        assertTrue(body, body.contains("\"buildingUse\":\"ETC\""))
        assertTrue(body, body.contains("\"buildingUseEtc\":\"복합 문화 공간\""))
        assertTrue(body, body.contains("\"description\":\"[건축물 용도(기타): 복합 문화 공간]\\n소개\""))

        val readBack = repo.space("1").draft
        assertEquals(BUILDING_USE_ETC, readBack.buildingUseCode)
        assertEquals("복합 문화 공간", readBack.buildingUseEtc)
        assertEquals("소개", readBack.description)
    }

    @Test fun buildingUseEtcPrefersDedicatedServerFieldAndOmitsForNonEtcAndMapsServerErrorLabel() = runBlocking {
        val cleanServerJson = editableSpace
            .replace("\"buildingUse\":\"SALES\"", "\"buildingUse\":\"ETC\",\"buildingUseEtc\":\"복합 문화 공간\"")
        val mixedServerJson = editableSpace
            .replace("\"buildingUse\":\"SALES\"", "\"buildingUse\":\"ETC\",\"buildingUseEtc\":\"새 전용 용도\"")
            .replace("\"description\":\"소개\"", "\"description\":\"[건축물 용도(기타): 구 접두사 용도]\\n소개\"")

        script("GET /api/v1/provider/spaces/1", 200, ok(cleanServerJson))
        val cleanRead = repo.space("1").draft
        assertEquals(BUILDING_USE_ETC, cleanRead.buildingUseCode)
        assertEquals("복합 문화 공간", cleanRead.buildingUseEtc)
        assertEquals("소개", cleanRead.description)

        script("GET /api/v1/provider/spaces/1", 200, ok(mixedServerJson))
        val mixedRead = repo.space("1").draft
        assertEquals("새 전용 용도", mixedRead.buildingUseEtc)
        assertEquals("소개", mixedRead.description)

        script("POST /api/v1/provider/spaces", 201, ok(editableSpace))
        assertEquals("1", repo.submit(contractDraft().copy(buildingUseCode = "SALES", buildingUseEtc = "무시됨")))
        assertFalse(seen.last().body!!.contains("buildingUseEtc"))

        script(
            "POST /api/v1/provider/spaces",
            400,
            """{"success":false,"error":{"code":"INVALID_INPUT","message":"m","fieldErrors":[{"field":"buildingUseEtc","reason":"공백일 수 없습니다"}]}}""",
        )
        val refused = assertThrows(SpaceRefusedException::class.java) {
            runBlocking { repo.submit(contractDraft().copy(buildingUseCode = BUILDING_USE_ETC, buildingUseEtc = "공방")) }
        }
        assertEquals("기타 건축물 용도: 공백일 수 없습니다", refused.message)
    }

    @Test fun rejectOfferDecodesOfferRejectedFieldsAndUsesNonRetryingDecisionsClient() = runBlocking {
        val rejectOfferKey = "POST /api/v1/applications/5/offers/reject"
        val rejectedJson = detailJson(5).replace("\"negotiationStatus\":\"NONE\"",
            "\"negotiationStatus\":\"OFFER_REJECTED\",\"respondingSide\":null,\"offerableSides\":[\"APPLICANT\",\"PROVIDER\"],\"offers\":[{\"id\":1,\"proposerSide\":\"APPLICANT\",\"amount\":80000,\"rejectedAt\":\"2026-11-20T02:00:00\",\"rejectionMessage\":\"어렵습니다\"}]")
        script(rejectOfferKey, 200, ok(rejectedJson))
        val updated = repo.rejectOffer("5", "  어렵습니다  ")
        assertEquals(Negotiation.OfferRejected, updated.negotiation)
        assertTrue(updated.approvable)
        assertFalse(updated.negotiating)
        assertEquals(setOf("APPLICANT", "PROVIDER"), updated.offerableSides)
        assertEquals("어렵습니다", updated.offers.single().rejectionMessage)
        assertEquals("""{"message":"어렵습니다"}""", seen.last().body)

        script(rejectOfferKey, 409, refused("NO_PENDING_OFFER", "거절할 제안이 없습니다"))
        val blocked = assertThrows(ApprovalBlockedException::class.java) { runBlocking { repo.rejectOffer("5") } }
        assertEquals("거절할 제안이 없습니다", blocked.message)
    }
}
