package com.dasisiheung.android.core.data.remote

import com.dasisiheung.android.core.data.ApiResult
import com.dasisiheung.android.core.data.AuthorizedCalls
import com.dasisiheung.android.core.data.common.SessionSnapshot
import kotlinx.coroutines.flow.MutableStateFlow
import com.dasisiheung.android.core.data.Envelope
import com.dasisiheung.android.core.data.PageQuery
import com.dasisiheung.android.core.data.apiCall
import com.dasisiheung.android.core.data.backendRetrofit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import mockwebserver3.SocketEffect
import okhttp3.Dns
import okhttp3.Headers
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import retrofit2.create
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream
import java.net.InetAddress
import java.time.LocalDate
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Local MockWebServer with synthetic values only: this proves the client against the frozen spec, not the live server. */
class MobileContractsTest {
    private val auth = "Bearer fixture-token"
    private val server = MockWebServer().apply { start() }
    private val retrofit = backendRetrofit(server.url("/").toString(), OkHttpClient())
    private val spaces = RemoteSpaces(retrofit.create())
    private val applications = RemoteApplications(retrofit.create(), retrofit.create())
    private val reviews = RemoteReviews(retrofit.create())
    private val conversations = RemoteConversations(retrofit.create())
    private val community = RemoteCommunity(retrofit.create())
    private val reports = RemoteReports(retrofit.create())
    @After fun tearDown() = server.close()

    private fun respond(code: Int = 200, body: String = """{"success":true}""") = server.enqueue(MockResponse.Builder().code(code).body(body).build())
    private fun next(): RecordedRequest = requireNotNull(server.takeRequest(5, TimeUnit.SECONDS)) { "no request reached the server" }
    private fun page(items: String = "") = """{"success":true,"data":{"content":[$items],"page":0,"size":20,"totalElements":0,"totalPages":0,"hasNext":false}}"""

    /** Runs [call], then checks exactly what reached the server. A null [token] means the header must be absent. */
    private fun <T> exchange(method: String, target: String, token: String?, body: String?, response: String, status: Int = 200, call: suspend () -> ApiResult<T>): T? {
        respond(status, response)
        val result = runBlocking { call() }
        assertTrue("$method $target: $result", result is ApiResult.Success)
        assertEquals(status, (result as ApiResult.Success).status)
        val request = next()
        assertEquals(method, request.method); assertEquals(target, request.target)
        assertEquals(token, request.headers["Authorization"])
        if (body != null) {
            assertEquals(Json.parseToJsonElement(body), Json.parseToJsonElement(request.body!!.utf8()))
            assertTrue(request.headers["Content-Type"]!!.startsWith("application/json"))
        }
        return result.data
    }

    // ---- every assigned operation: method, path, query, header, body, status ----

    @Test fun spaces() {
        exchange("GET", "/api/v1/spaces?page=0&size=20", null, null, page()) { spaces.search() }
        exchange(
            "GET", "/api/v1/spaces?region=BAEGOT&activityType=CLASS&purpose=SALES&startDate=2026-12-01&endDate=2026-12-03&minPrice=1&maxPrice=9&facilities=WIFI&facilities=SINK&keyword=%EC%B9%B4%ED%8E%98&sort=RATING&page=2&size=100",
            null, null, page(),
        ) {
            spaces.search(SpaceSearch(Region.BAEGOT, ActivityType.CLASS, UsePurpose.SALES, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 3), 1, 9, listOf(Facility.WIFI, Facility.SINK), "카페", SpaceSort.RATING), PageQuery(2, 100))
        }
        exchange(
            "GET", "/api/v1/spaces?headcount=10&negotiableOnly=true&page=0&size=20",
            null, null, page(),
        ) {
            spaces.search(SpaceSearch(headcount = 10, negotiableOnly = true))
        }
        exchange("GET", "/api/v1/spaces/5", null, null, """{"success":true,"data":{"id":5}}""") { spaces.detail(5) }
        exchange("GET", "/api/v1/spaces/5", auth, null, """{"success":true,"data":{"id":5,"favorited":true}}""") { spaces.detail(5, auth) }
        exchange("GET", "/api/v1/spaces/map?swLat=37.3&swLng=126.7&neLat=37.4&neLng=126.8", null, null, """{"success":true,"data":{"markers":[],"truncated":false}}""") { spaces.markers(37.3, 126.7, 37.4, 126.8) }
        exchange("GET", "/api/v1/spaces/recommendations?purpose=SALES&limit=3", null, null, """{"success":true,"data":[]}""") { spaces.recommendations(UsePurpose.SALES, limit = 3) }
        exchange("PUT", "/api/v1/spaces/5/favorite", auth, null, """{"success":true,"data":{"spaceId":5,"favorited":true,"favoriteCount":2}}""") { spaces.addFavorite(auth, 5) }
        exchange("DELETE", "/api/v1/spaces/5/favorite", auth, null, """{"success":true,"data":{"spaceId":5,"favorited":false,"favoriteCount":1}}""") { spaces.removeFavorite(auth, 5) }
        exchange("GET", "/api/v1/members/me/favorites?page=1&size=5", auth, null, page()) { spaces.myFavorites(auth, PageQuery(1, 5)) }
    }

    @Test fun applications() {
        val detail = """{"success":true,"data":{"id":3,"status":"PENDING"}}"""
        exchange("GET", "/api/v1/applications?page=0&size=20", auth, null, page()) { applications.mine(auth) }
        exchange("GET", "/api/v1/applications?status=APPROVED&page=0&size=20", auth, null, page()) { applications.mine(auth, ApplicationStatus.APPROVED) }
        exchange(
            "POST", "/api/v1/applications", auth,
            """{"spaceId":5,"activityType":"POPUP_STORE","activityTitle":"t","plan":"p","headcount":2,"startDate":"2026-12-01","endDate":"2026-12-02"}""", detail, 201,
        ) { applications.submit(auth, ApplicationRequest(5, ActivityType.POPUP_STORE, "t", "p", 2, "2026-12-01", "2026-12-02")) }
        exchange("GET", "/api/v1/applications/3", auth, null, detail) { applications.detail(auth, 3) }
        exchange("POST", "/api/v1/applications/3/cancel", auth, """{"reason":"r"}""", detail) { applications.cancel(auth, 3, "r") }
        exchange("POST", "/api/v1/applications/3/cancel", auth, "{}", detail) { applications.cancel(auth, 3) }
        exchange("POST", "/api/v1/applications/3/offers", auth, """{"amount":1000,"message":"m"}""", detail) { applications.offer(auth, 3, PriceOfferRequest(1000, "m")) }
        exchange("POST", "/api/v1/applications/3/offers/accept", auth, null, detail) { applications.acceptOffer(auth, 3) }
        exchange("POST", "/api/v1/applications/3/offers/reject", auth, """{"message":"예산 초과"}""", detail) { applications.rejectOffer(auth, 3, "예산 초과") }
        exchange("POST", "/api/v1/applications/3/offers/reject", auth, "{}", detail) { applications.rejectOffer(auth, 3) }
        exchange("GET", "/api/v1/applications/3/activity-photos", auth, null, """{"success":true,"data":[]}""") { applications.photos(auth, 3) }
        exchange("DELETE", "/api/v1/applications/3/activity-photos/8", auth, null, """{"success":true}""") { applications.deletePhoto(auth, 3, 8) }
    }

    @Test fun reviews() {
        val review = """{"success":true,"data":{"id":4,"rating":5}}"""
        exchange("POST", "/api/v1/applications/3/review", auth, """{"rating":5,"content":"c"}""", review, 201) { reviews.write(auth, 3, ReviewRequest(5, "c")) }
        exchange("PUT", "/api/v1/reviews/4", auth, """{"rating":4,"content":"d"}""", review) { reviews.edit(auth, 4, ReviewRequest(4, "d")) }
        exchange("DELETE", "/api/v1/reviews/4", auth, null, """{"success":true}""") { reviews.delete(auth, 4) }
        exchange("GET", "/api/v1/spaces/5/reviews?page=0&size=20", null, null, page()) { reviews.forSpace(5) }
        exchange("GET", "/api/v1/members/me/reviews?page=0&size=20", auth, null, page()) { reviews.mine(auth) }
        exchange("GET", "/api/v1/provider/reviews?page=0&size=20", auth, null, page()) { reviews.received(auth) }
        exchange("GET", "/api/v1/provider/reviews?spaceId=5&page=0&size=20", auth, null, page()) { reviews.received(auth, spaceId = 5) }
        exchange("GET", "/api/v1/provider/reviews?spaceId=5&replied=false&page=0&size=20", auth, null, page()) { reviews.received(auth, spaceId = 5, replied = false) }
    }

    @Test fun conversations() {
        val conversation = """{"success":true,"data":{"id":6}}"""
        exchange("POST", "/api/v1/spaces/5/conversations", auth, null, conversation) { conversations.open(auth, 5) }
        exchange("GET", "/api/v1/conversations?page=0&size=20", auth, null, page()) { conversations.mine(auth) }
        assertEquals(7L, exchange("GET", "/api/v1/conversations/unread-count", auth, null, """{"success":true,"data":{"count":7}}""") { conversations.unreadCount(auth) }?.count)
        exchange("GET", "/api/v1/conversations/6/messages", auth, null, """{"success":true,"data":[]}""") { conversations.messages(auth, 6) }
        exchange("GET", "/api/v1/conversations/6/messages?after=10&size=50", auth, null, """{"success":true,"data":[]}""") { conversations.messages(auth, 6, after = 10, size = 50) }
        exchange("GET", "/api/v1/conversations/6/messages?before=10", auth, null, """{"success":true,"data":[]}""") { conversations.messages(auth, 6, before = 10) }
        exchange("POST", "/api/v1/conversations/6/messages", auth, """{"content":"안녕"}""", """{"success":true,"data":{"id":11,"mine":true}}""", 201) { conversations.send(auth, 6, "안녕") }
        exchange("POST", "/api/v1/conversations/6/read", auth, """{"lastMessageId":11}""", conversation) { conversations.markRead(auth, 6, 11) }
    }

    @Test fun communityAndReports() {
        val post = """{"success":true,"data":{"id":2,"category":"QUESTION"}}"""
        exchange("GET", "/api/v1/community/posts?page=0&size=20", null, null, page()) { community.posts() }
        exchange("GET", "/api/v1/community/posts?category=NOTICE&keyword=k&page=0&size=20", null, null, page()) { community.posts(PostCategory.NOTICE, "k") }
        for (cat in listOf(PostCategory.TRADE, PostCategory.NETWORKING, PostCategory.LOCAL_INFO, PostCategory.QUOTE)) {
            exchange("GET", "/api/v1/community/posts?category=${cat.name}&page=0&size=20", null, null, page()) { community.posts(cat) }
        }
        exchange("GET", "/api/v1/community/posts/2", null, null, post) { community.post(2) }
        exchange("GET", "/api/v1/community/posts/2", auth, null, post) { community.post(2, auth) }
        exchange("POST", "/api/v1/community/posts", auth, """{"category":"QUESTION","title":"t","content":"c"}""", post, 201) { community.write(auth, PostRequest(PostCategory.QUESTION, "t", "c")) }
        exchange("PUT", "/api/v1/community/posts/2", auth, """{"category":"QUESTION","title":"u","content":"c"}""", post) { community.edit(auth, 2, PostRequest(PostCategory.QUESTION, "u", "c")) }
        exchange("DELETE", "/api/v1/community/posts/2", auth, null, """{"success":true}""") { community.delete(auth, 2) }
        exchange("GET", "/api/v1/community/posts/2/comments?page=0&size=20", null, null, page()) { community.comments(2) }
        exchange("POST", "/api/v1/community/posts/2/comments", auth, """{"content":"c"}""", """{"success":true,"data":{"id":9}}""", 201) { community.writeComment(auth, 2, "c") }
        exchange("DELETE", "/api/v1/community/comments/9", auth, null, """{"success":true}""") { community.deleteComment(auth, 9) }
    }

    // Live schema of 2026-11-05 13:32 (sha256 bb877fbf...): reports moved from JSON to multipart, with optional evidence photos.
    @Test fun reportIsMultipartTextPartsWithoutPhotosByDefault() {
        respond(201, """{"success":true,"data":{"id":1,"status":"PENDING","photos":[]}}""")
        val result = runBlocking { reports.report(auth, ReportRequest(ReportTargetType.MEMBER, 5, ReportReasonCode.SPAM, "d")) }
        assertEquals(201, (result as ApiResult.Success).status); assertEquals(emptyList<ReportPhotoResponse>(), result.data?.photos)
        val recorded = next()
        assertEquals("POST", recorded.method); assertEquals("/api/v1/reports", recorded.target); assertEquals(auth, recorded.headers["Authorization"])
        assertTrue(recorded.headers["Content-Type"]!!.startsWith("multipart/form-data"))
        val text = recorded.body!!.utf8()
        for ((name, value) in listOf("targetType" to "MEMBER", "targetId" to "5", "reason" to "SPAM", "detail" to "d")) {
            assertTrue(name, Regex("""name="$name"\r\n(?:[^\r\n]+\r\n)*\r\n$value\r\n""").containsMatchIn(text))
        }
        assertFalse(text.contains("""name="photos""""))
    }

    @Test fun reportOmitsABlankDetailAndAttachesPhotosUnderOneName() {
        respond(201, """{"success":true,"data":{"id":1,"photos":[{"id":7,"url":"https://signed"}]}}""")
        val photo = "abc".toRequestBody("image/png".toMediaType())
        val result = runBlocking { reports.report(auth, ReportRequest(ReportTargetType.SPACE, 1, ReportReasonCode.OTHER), listOf(photo, photo)) } as ApiResult.Success
        val text = next().body!!.utf8()
        assertFalse(text.contains("""name="detail""""))
        assertEquals(2, Regex("""name="photos"; filename="photo-\d"""").findAll(text).count())
        assertEquals(7L, result.data?.photos?.single()?.id)
        assertFalse(result.data.toString().contains("signed")); assertFalse(result.data?.photos.toString().contains("signed"))
    }

    @Test fun reportRefusesTooManyPhotosBeforeSending() {
        val photo = "a".toRequestBody("image/png".toMediaType())
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { reports.report(auth, ReportRequest(ReportTargetType.SPACE, 1, ReportReasonCode.OTHER), List(REPORT_PHOTO_MAX_COUNT + 1) { photo }) }
        }
        assertEquals(0, server.requestCount)
    }

    // ---- decoding against the spec's schemas ----

    /** Backend #48 sends equipment as an array; an empty one, or none from an older server, is an empty list. */
    @Test fun spaceDetailEquipmentIsAnArrayEvenWhenEmpty() {
        val empty = exchange("GET", "/api/v1/spaces/5", null, null, """{"success":true,"data":{"id":5,"equipment":[],"priceNegotiable":true}}""") { spaces.detail(5) }!!
        assertEquals(emptyList<EquipmentItem>(), empty.equipment)
        val absent = exchange("GET", "/api/v1/spaces/5", null, null, """{"success":true,"data":{"id":5}}""") { spaces.detail(5) }!!
        assertEquals(emptyList<EquipmentItem>(), absent.equipment)
    }

    @Test fun fullResponsesKeepNullsUnknownCodesRawNumbersAndTimes() {
        val detail = exchange("GET", "/api/v1/spaces/5", null, null, """{"success":true,"data":{"id":9007199254740993,"region":"FUTURE_REGION","title":"공간","areaSqm":33.060,"capacity":20,"negotiable":true,"equipment":[{"name":"접이식 테이블","quantity":4},{"name":"의자","quantity":12}],"buildingUse":"FUTURE","dailyPrice":50000,
            "facilities":["WIFI","FUTURE"],"activityTypes":["CLASS"],"availableDates":["2026-12-01"],"photos":[{"id":1,"url":"u","sortOrder":0}],"provider":{"id":2,"name":"n"},"favoriteCount":1,"reviewCount":0,"ratingAverage":null,"favorited":false,"brandNew":1}}""") { spaces.detail(5) }!!
        assertEquals(9007199254740993L, detail.id); assertEquals("FUTURE_REGION", detail.region); assertEquals("33.060", detail.areaSqm)
        assertEquals(20, detail.maxCapacity); assertEquals(true, detail.priceNegotiable)
        assertEquals(listOf(EquipmentItem("접이식 테이블", 4), EquipmentItem("의자", 12)), detail.equipment) // the provider's order is kept
        assertNull(detail.ratingAverage); assertEquals(listOf("WIFI", "FUTURE"), detail.facilities); assertNull(detail.description)

        val application = exchange("GET", "/api/v1/applications/3", auth, null, """{"success":true,"data":{"id":3,"status":"FUTURE","space":{"id":5,"thumbnailUrl":null},"applicant":{"id":6,"name":"n"},
            "negotiationStatus":"OFFER_REJECTED","pendingOfferAmount":null,"respondingSide":null,"offerableSides":["APPLICANT","PROVIDER"],
            "offers":[{"id":1,"proposerSide":"APPLICANT","amount":10,"acceptedAt":null,"rejectedAt":"2026-11-20T01:00:00","rejectionMessage":"예산 부족","createdAt":"2026-11-05T10:00:00"}],"conversationId":12,"decidedAt":null}}""") { applications.detail(auth, 3) }!!
        assertEquals("FUTURE", application.status); assertEquals(1, application.offers.size); assertEquals(12L, application.conversationId)
        assertEquals("OFFER_REJECTED", application.negotiationStatus)
        assertNull(application.respondingSide)
        assertEquals(listOf("APPLICANT", "PROVIDER"), application.offerableSides)
        assertEquals("2026-11-20T01:00:00", application.offers.single().rejectedAt)
        assertEquals("예산 부족", application.offers.single().rejectionMessage)
        assertEquals("2026-11-05T10:00:00", application.offers.single().createdAt); assertNull(application.decidedAt)

        val summaryPage = exchange("GET", "/api/v1/applications?page=0&size=20", auth, null, page("""{"id":9,"status":"PENDING","conversationId":15}""")) { applications.mine(auth) }!!
        assertEquals(15L, summaryPage.content.single().conversationId)

        val map = exchange("GET", "/api/v1/spaces/map?swLat=1.0&swLng=2.0&neLat=3.0&neLng=4.0", null, null, """{"success":true,"data":{"markers":[{"id":1,"latitude":37.5,"longitude":126.7}],"truncated":true}}""") { spaces.markers(1.0, 2.0, 3.0, 4.0) }!!
        assertEquals(true, map.truncated); assertEquals(37.5, map.markers.single().latitude!!, 0.0)
    }

    @Test fun pagesCarryBoundariesAndEmptySuccessHasNoData() {
        val response = """{"success":true,"data":{"content":[{"id":1},{"id":2}],"page":3,"size":2,"totalElements":3000000000,"totalPages":4,"hasNext":false}}"""
        val page = exchange("GET", "/api/v1/community/posts?page=3&size=2", null, null, response) { community.posts(query = PageQuery(3, 2)) }!!
        assertEquals(listOf(1L, 2L), page.content.map { it.id }); assertFalse(page.hasNext); assertEquals(3000000000L, page.totalElements)
        assertNull(exchange("DELETE", "/api/v1/reviews/4", auth, null, """{"success":true}""") { reviews.delete(auth, 4) })
    }

    @Test fun toStringsPrintNoPersonalTextOrSignedLinks() {
        val printed = listOf(
            ActivityPhotoResponse(1, url = "https://signed", uploaderName = "홍길동"), MessageResponse(1, content = "비밀", senderName = "홍길동"),
            ConversationResponse(1, lastMessagePreview = "비밀", counterpart = Counterpart(2, "홍길동")), ReviewResponse(1, content = "비밀", reviewerName = "홍길동"),
            SpaceDetailResponse(1, address = "주소", latitude = 37.5, equipment = listOf(EquipmentItem("비품비밀", 1))), ApplicationResponse(1, plan = "비밀", applicant = ApplicantInfo(2, "홍길동")),
            PostDetailResponse(1, content = "비밀", author = AuthorInfo(2, "홍길동")), ReportResponse(1, detail = "비밀"),
            com.dasisiheung.android.core.data.MemberSummary(1, "secret@example.com", "홍길동", "USER"),
            com.dasisiheung.android.core.data.MyProfile(1, "secret@example.com", "홍길동", "01012345678", "USER", "ACTIVE", "2026-01-01"),
        ).joinToString()
        listOf("signed", "홍길동", "비밀", "주소", "37.5", "비품비밀", "포함비밀", "secret@example.com", "01012345678").forEach { assertFalse(it, printed.contains(it)) }
    }

    // ---- failures ----

    @Test fun errorsKeepStatusCodeAndFields() {
        fun failure(status: Int, body: String): ApiResult.Failure {
            respond(status, body)
            return runBlocking { applications.cancel(auth, 3) } as ApiResult.Failure
        }
        failure(401, """{"success":false,"error":{"code":"EXPIRED_TOKEN","message":"m"}}""").let { assertEquals(401, it.status); assertEquals("EXPIRED_TOKEN", it.error?.code) }
        failure(403, """{"success":false,"error":{"code":"NOT_APPLICATION_PARTICIPANT","message":"m"}}""").let { assertEquals(403, it.status); assertEquals(ApiResult.Kind.SERVER, it.kind) }
        failure(400, """{"success":false,"error":{"code":"INVALID_INPUT","message":"m","fieldErrors":[{"field":"reason","reason":"too long"}]}}""").let { assertEquals("reason", it.error?.fieldErrors?.single()?.field) }
        failure(409, """{"success":false,"error":{"code":"FUTURE_CONFLICT"}}""").let { assertEquals("FUTURE_CONFLICT", it.error?.code) }
        failure(502, "<html>bad gateway</html>").let { assertEquals(ApiResult.Kind.HTTP, it.kind); assertNull(it.error) }
        respond(200, "{not json")
        assertEquals(ApiResult.Kind.PROTOCOL, (runBlocking { applications.cancel(auth, 3) } as ApiResult.Failure).kind)
    }

    // ---- a mutation reaches the server once, whatever the transport sees ----

    /** Two routes to the same server: without protection OkHttp moves on to the second one and sends the POST again. */
    private val twoRoutes = OkHttpClient.Builder().dns(object : Dns {
        override fun lookup(hostname: String) = InetAddress.getByName(hostname).let { listOf(it, it) }
    }).build()
    private fun twoRouteReports() = RemoteReports(backendRetrofit(server.url("/").toString(), twoRoutes).create())
    private fun twoRouteReviews() = RemoteReviews(backendRetrofit(server.url("/").toString(), twoRoutes).create())
    private val request = ReportRequest(ReportTargetType.SPACE, 1, ReportReasonCode.OTHER)
    private fun dropAfterRequest() = MockResponse.Builder().onResponseStart(SocketEffect.CloseSocket()).build()

    @Test fun droppedConnectionDoesNotResendAMutationButMayRepeatARead() {
        server.enqueue(dropAfterRequest()); respond()
        val result = runBlocking { twoRouteReports().report(auth, request) }
        assertEquals(ApiResult.Kind.NETWORK, (result as ApiResult.Failure).kind)
        assertEquals(1, server.requestCount)
        // Control: the same failure on a GET is retried, so the count above is the protection and not the test setup.
        // Use another server so the mutation's unused fallback response cannot satisfy this GET.
        MockWebServer().use { reads ->
            reads.start()
            reads.enqueue(dropAfterRequest())
            reads.enqueue(MockResponse.Builder().body(page()).build())
            val reader = RemoteReviews(backendRetrofit(reads.url("/").toString(), twoRoutes).create())
            assertTrue(runBlocking { reader.forSpace(5) } is ApiResult.Success)
            assertEquals(2, reads.requestCount)
        }
    }

    @Test fun retryAfterZeroDoesNotResendAMutationButIsVisibleOnARead() {
        server.enqueue(MockResponse.Builder().code(503).setHeader("Retry-After", "0").body("busy").build()); respond()
        val failed = runBlocking { reports.report(auth, request) } as ApiResult.Failure
        assertEquals(503, failed.status); assertEquals(1, server.requestCount)
        MockWebServer().use { reads ->
            reads.start()
            reads.enqueue(MockResponse.Builder().code(503).setHeader("Retry-After", "0").body("busy").build())
            reads.enqueue(MockResponse.Builder().body(page()).build())
            val reader = RemoteReviews(backendRetrofit(reads.url("/").toString(), twoRoutes).create())
            assertTrue(runBlocking { reader.forSpace(5) } is ApiResult.Success)
            assertEquals(2, reads.requestCount)
        }
    }

    @Test fun communityCreateDoesNotReplayOnRetryAfterZero() {
        val calls = object : AuthorizedCalls {
            override val snapshot = MutableStateFlow(SessionSnapshot(null, 0L))
            override suspend fun <T> read(origin: SessionSnapshot, call: suspend (String) -> ApiResult<T>) = call(auth)
            override suspend fun <T> mutateOnce(origin: SessionSnapshot, call: suspend (String) -> ApiResult<T>) = call(auth)
        }
        val api = ApiClient.create(server.url("/").toString().trimEnd('/'), calls)
        server.enqueue(MockResponse.Builder().code(503).setHeader("Retry-After", "0").body("busy").build())
        server.enqueue(MockResponse.Builder().code(201).body("""{"success":true,"data":{"id":42}}""").build())
        val result = runBlocking {
            runCatching { ApiCall.call { api.writePost(PostRequest(PostCategory.LOCAL_NEWS, "글 제목", "본문")) } }
        }
        assertEquals(503, (result.exceptionOrNull() as ApiException).httpStatus)
        assertEquals(1, server.requestCount)
        assertEquals("/api/v1/community/posts", next().target)
    }

    @Test fun redirectsAndTimeoutsDoNotResendAMutation() {
        for ((code, location) in listOf(307 to "/moved", 308 to "/moved", 302 to "/moved", 408 to null)) {
            val before = server.requestCount
            server.enqueue(MockResponse.Builder().code(code).apply { if (location != null) setHeader("Location", location) }.body("x").build())
            val failed = runBlocking { reports.report(auth, request) } as ApiResult.Failure
            assertEquals(code, failed.status); assertEquals("HTTP $code", before + 1, server.requestCount)
            next()
        }
    }

    @Test fun aGetRedirectToAnotherHostDropsTheToken() {
        val other = MockWebServer().apply { start() }
        try {
            other.enqueue(MockResponse.Builder().body("""{"success":true,"data":{"count":1}}""").build())
            server.enqueue(MockResponse.Builder().code(302).setHeader("Location", other.url("/elsewhere").toString()).build())
            assertTrue(runBlocking { conversations.unreadCount(auth) } is ApiResult.Success)
            assertEquals(auth, next().headers["Authorization"])
            assertNull(other.takeRequest(5, TimeUnit.SECONDS)!!.headers["Authorization"])
        } finally { other.close() }
    }

    // ---- uploads ----

    private val jpeg = "image/jpeg".toMediaType()
    private fun photoResponse() = respond(201, """{"success":true,"data":[{"id":1,"phase":"BEFORE","url":"https://signed"}]}""")

    @Test fun uploadSendsMultipartFilesAndQueryPhaseWithoutTheFileName() {
        photoResponse()
        val body = StreamBody(jpeg, 3, 10) { ByteArrayInputStream(byteArrayOf(1, 2, 3)) }
        val result = runBlocking { applications.uploadPhotos(auth, 3, ActivityPhotoPhase.BEFORE, listOf(body, "abc".toRequestBody(jpeg))) }
        assertEquals(201, (result as ApiResult.Success).status); assertEquals(1, result.data?.size)
        val recorded = next()
        assertEquals("POST", recorded.method); assertEquals("/api/v1/applications/3/activity-photos?phase=BEFORE", recorded.target)
        assertEquals(auth, recorded.headers["Authorization"])
        assertTrue(recorded.headers["Content-Type"]!!.startsWith("multipart/form-data"))
        val text = recorded.body!!.utf8()
        assertEquals(2, Regex("""name="files"""").findAll(text).count())
        assertTrue(text.contains("""filename="photo-0"""")); assertTrue(text.contains("Content-Type: image/jpeg"))
    }

    @Test fun uploadRefusesAnEmptyOrOversizedBatchBeforeSending() {
        fun batch(n: Int) = List(n) { "a".toRequestBody(jpeg) }
        assertThrows(IllegalArgumentException::class.java) { runBlocking { applications.uploadPhotos(auth, 3, ActivityPhotoPhase.AFTER, batch(0)) } }
        assertThrows(IllegalArgumentException::class.java) { runBlocking { applications.uploadPhotos(auth, 3, ActivityPhotoPhase.AFTER, batch(ACTIVITY_PHOTO_MAX_COUNT + 1)) } }
        assertEquals(0, server.requestCount)
    }

    @Test fun declaredLimitsAreChecked() {
        checkUpload("image/webp", ACTIVITY_PHOTO_MAX_BYTES, ACTIVITY_PHOTO_TYPES, ACTIVITY_PHOTO_MAX_BYTES)
        checkUpload("image/png", null, ACTIVITY_PHOTO_TYPES, ACTIVITY_PHOTO_MAX_BYTES) // unknown size: the stream enforces it
        assertThrows(UploadRejectedException::class.java) { checkUpload("image/gif", 1, ACTIVITY_PHOTO_TYPES, ACTIVITY_PHOTO_MAX_BYTES) }
        assertThrows(UploadRejectedException::class.java) { checkUpload(null, 1, ACTIVITY_PHOTO_TYPES, ACTIVITY_PHOTO_MAX_BYTES) }
        assertThrows(UploadRejectedException::class.java) { checkUpload("image/jpeg", ACTIVITY_PHOTO_MAX_BYTES + 1, ACTIVITY_PHOTO_TYPES, ACTIVITY_PHOTO_MAX_BYTES) }
        assertThrows(UploadRejectedException::class.java) { checkUpload("image/jpeg", -1, ACTIVITY_PHOTO_TYPES, ACTIVITY_PHOTO_MAX_BYTES) }
    }

    @Test fun unreadableOrLyingFilesFailAsNetworkWithoutKillingTheCallbackThread() {
        val uncaught = java.util.concurrent.atomic.AtomicReference<Throwable?>()
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { _, e -> uncaught.set(e) }
        try {
            val bodies = listOf(
                StreamBody(jpeg, -1, 10) { throw SecurityException("grant lost for content://secret") },
                StreamBody(jpeg, -1, 10) { null },
                StreamBody(jpeg, -1, 2) { ByteArrayInputStream(byteArrayOf(1, 2, 3)) }, // size was unknown, the file is over the limit
            )
            val client = OkHttpClient()
            val uploads = RemoteApplications(retrofit.create(), backendRetrofit(server.url("/").toString(), client).create())
            val codes = bodies.map { body ->
                val result = runBlocking { uploads.uploadPhotos(auth, 3, ActivityPhotoPhase.BEFORE, listOf(body)) }
                assertEquals(ApiResult.Kind.NETWORK, (result as ApiResult.Failure).kind)
                result.error?.code
            }
            assertEquals(listOf(null, null, "FILE_TOO_LARGE"), codes) // only the oversized file is told apart, as a size limit
            // Waits for the dispatcher's threads to end, so an exception escaping one of them cannot be missed.
            client.dispatcher.executorService.shutdown()
            assertTrue(client.dispatcher.executorService.awaitTermination(5, TimeUnit.SECONDS))
            assertNull(uncaught.get())
        } finally { Thread.setDefaultUncaughtExceptionHandler(previous) }
    }

    @Test fun cancellingAnUploadClosesTheFile() = runBlocking {
        val started = CountDownLatch(1); val closed = CountDownLatch(1)
        val endless = object : InputStream() {
            override fun read() = 0
            override fun read(b: ByteArray, off: Int, len: Int): Int { started.countDown(); Thread.sleep(5); return len }
            override fun close() = closed.countDown()
        }
        val job = launch(Dispatchers.IO) { applications.uploadPhotos(auth, 3, ActivityPhotoPhase.BEFORE, listOf(StreamBody(jpeg, -1, Long.MAX_VALUE) { endless })) }
        withContext(Dispatchers.IO) { assertTrue(started.await(5, TimeUnit.SECONDS)) }
        job.cancelAndJoin()
        assertTrue(closed.await(5, TimeUnit.SECONDS))
    }

    @Test fun notificationsAndRedaction() {
        val dasi = retrofit.create<DasiApi>()
        val inbox = RemoteInboxRepository(dasi)
        respond(200, """{"success":true,"data":{"content":[{"id":12,"type":"PRICE_OFFER_RECEIVED","title":"공간 제공자의 역제안","body":"비밀 내용","applicationId":31,"read":false,"createdAt":"2026-11-20T01:00:00"}],"page":0,"size":100,"totalElements":1,"totalPages":1,"hasNext":false}}""")
        val items = runBlocking { inbox.items() }
        assertEquals("GET", next().method)
        assertEquals(1, items.size)
        assertEquals(com.dasisiheung.android.core.data.explore.InboxKind.PRICE_OFFER, items.single().kind)
        assertEquals("31", items.single().targetId)
        assertTrue(items.single().unread)

        respond(200, """{"success":true,"data":{"count":4}}""")
        assertEquals(4, runBlocking { inbox.unreadCount() })
        assertEquals("/api/v1/notifications/unread-count", next().target)

        respond(200, """{"success":true,"data":{"id":12,"type":"PRICE_OFFER_RECEIVED","title":"제목","body":"본문","applicationId":31,"read":true}}""")
        runBlocking { inbox.markRead("12") }
        val readReq = next()
        assertEquals("POST", readReq.method); assertEquals("/api/v1/notifications/12/read", readReq.target)

        respond(200, """{"success":true,"data":{"count":3}}""")
        runBlocking { inbox.markAllRead() }
        val readAllReq = next()
        assertEquals("POST", readAllReq.method); assertEquals("/api/v1/notifications/read-all", readAllReq.target)

        val printed = listOf(
            NotificationDto(1, "PRICE_OFFER_RECEIVED", "비공개 제목", "비공개 본문"),
            RejectOfferRequest("사유비밀"),
        ).joinToString()
        listOf("비공개 제목", "비공개 본문", "사유비밀").forEach { assertFalse(it, printed.contains(it)) }
    }

    @Test fun anOptionalTokenIsOmittedNotSentAsNull() {
        respond(body = """{"success":true,"data":{"id":5}}""")
        runBlocking { apiCall { retrofit.create<RemoteSpacesApi>().detail(null, 5) } }
        val headers: Headers = next().headers
        assertNull(headers["Authorization"])
    }
}
