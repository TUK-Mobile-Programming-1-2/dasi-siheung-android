package com.dasisiheung.android.feature.provider

import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

/** State tests over local fixtures; not live API/device acceptance. */
@OptIn(ExperimentalCoroutinesApi::class)
class ProviderReviewsStateTest {
    private val dispatcher = StandardTestDispatcher()
    private class Repo(val fake: FakeProviderRepository = FakeProviderRepository(0)) : ProviderRepository by fake {
        var reads = 0
        var sends = 0
        var failure: Exception? = null
        var readFailure: Exception? = null
        var readGate: CompletableDeferred<Unit>? = null
        var sendGate: CompletableDeferred<Unit>? = null
        val ended = MutableSharedFlow<Unit>()
        override val sessionEnded = ended
        override val serverBacked = true
        override suspend fun reviews(): List<ReceivedReview> {
            reads++
            readGate?.await()
            readFailure?.let { throw it }
            return fake.reviews()
        }
        override suspend fun replyToReview(reviewId: String, content: String): ReviewReply {
            sends++
            sendGate?.await()
            failure?.let { throw it }
            return fake.replyToReview(reviewId, content)
        }
    }
    @Before fun setup() = Dispatchers.setMain(dispatcher)
    @After fun teardown() = Dispatchers.resetMain()

    @Test fun missingConversationNeverFallsBackToRequestIdAndDetailCanSupplyIt() = runTest(dispatcher) {
        val fake = FakeProviderRepository(0)
        fake.requests = fake.requests.map { it.copy(conversationId = null, plan = null) }
        val gate = CompletableDeferred<Unit>()
        val repo = object : ProviderRepository by fake {
            override suspend fun request(id: String): SpaceRequest { gate.await(); return fake.request(id).copy(conversationId = "9007199254740993", plan = "상세 계획") }
            // An older server without backend #46.
            override suspend fun openConversation(id: String): String = throw ProviderFeatureUnavailableException("채팅 연결은 아직 준비되지 않았어요")
        }
        val vm = ProviderViewModel(repo); advanceUntilIdle()
        vm.openRequest("r1"); runCurrent()
        val sent = mutableListOf<String>()
        vm.openChat("r1", sent::add); runCurrent()
        assertTrue(sent.isEmpty()); assertNull(vm.state.value.pendingChat); assertEquals("채팅 연결은 아직 준비되지 않았어요", vm.state.value.toast)
        gate.complete(Unit); advanceUntilIdle()
        vm.openChat("r1", sent::add)
        assertEquals(listOf("9007199254740993"), sent)
    }

    /**
     * Backend #46: with no chat yet the provider opens one; a second tap on the same request waits for the first, later
     * taps reuse the id, and the id goes to the host the screen has when the answer arrives, never the one from the tap.
     */
    @Test fun missingConversationIsOpenedOnceAndHandedToTheCurrentHost() = runTest(dispatcher) {
        val fake = FakeProviderRepository(0)
        fake.requests = fake.requests.map { it.copy(conversationId = null) }
        val opened = mutableListOf<String>()
        val gate = CompletableDeferred<Unit>()
        val repo = object : ProviderRepository by fake {
            override suspend fun openConversation(id: String): String { opened += id; gate.await(); return "77" }
        }
        val vm = ProviderViewModel(repo); advanceUntilIdle()
        vm.openRequest("r1"); advanceUntilIdle()
        val stale = mutableListOf<String>()
        vm.openChat("r1", stale::add); runCurrent()
        assertEquals("r1", vm.state.value.chatOpening)
        vm.openChat("r1", stale::add); runCurrent() // a second tap waits for the first
        assertEquals(listOf("r1"), opened)
        gate.complete(Unit); advanceUntilIdle()
        assertTrue(stale.isEmpty()); assertNull(vm.state.value.chatOpening); assertEquals("77", vm.state.value.pendingChat)
        val current = mutableListOf<String>()
        vm.chatOpened(current::add); vm.chatOpened(current::add) // consumed once
        assertEquals(listOf("77"), current); assertNull(vm.state.value.pendingChat)
        assertEquals("77", vm.state.value.requests.first { it.id == "r1" }.conversationId)
        vm.openChat("r1", current::add); advanceUntilIdle()
        assertEquals(listOf("r1"), opened); assertEquals(listOf("77", "77"), current)
    }

    @Test fun anOpenedChatWithNoHostLeftSaysSo() = runTest(dispatcher) {
        val fake = FakeProviderRepository(0)
        fake.requests = fake.requests.map { it.copy(conversationId = null) }
        val vm = ProviderViewModel(fake); advanceUntilIdle()
        vm.openRequest("r2"); advanceUntilIdle()
        vm.openChat("r2") { }; advanceUntilIdle()
        assertNotNull(vm.state.value.pendingChat) // the debug fixture opens one like the server
        vm.chatOpened(null)
        assertNull(vm.state.value.pendingChat); assertEquals("채팅 화면은 아직 연결되지 않았어요", vm.state.value.toast)
    }

    /** The busy guard is per request: another request's tap replaces the slow one, and leaving the review hands nothing over. */
    @Test fun chatOpeningIsPerRequestAndALeftReviewGetsNothing() = runTest(dispatcher) {
        val fake = FakeProviderRepository(0)
        fake.requests = fake.requests.map { it.copy(conversationId = null) }
        val opened = mutableListOf<String>()
        val gates = HashMap<String, CompletableDeferred<Unit>>()
        val repo = object : ProviderRepository by fake {
            override suspend fun openConversation(id: String): String { opened += id; gates.getOrPut(id) { CompletableDeferred() }.await(); return "c-$id" }
        }
        val vm = ProviderViewModel(repo); advanceUntilIdle()
        vm.openRequest("r1"); advanceUntilIdle()
        vm.openChat("r1") { }; runCurrent()
        vm.back(); vm.openRequest("r2"); advanceUntilIdle()
        vm.openChat("r2") { }; runCurrent()
        assertEquals(listOf("r1", "r2"), opened); assertEquals("r2", vm.state.value.chatOpening)
        gates.getValue("r1").complete(Unit); advanceUntilIdle() // the replaced call was cancelled
        assertNull(vm.state.value.requests.first { it.id == "r1" }.conversationId)
        vm.back() // leave r2's review before its answer
        gates.getValue("r2").complete(Unit); advanceUntilIdle()
        assertNull(vm.state.value.pendingChat); assertNull(vm.state.value.chatOpening)
        assertEquals("c-r2", vm.state.value.requests.first { it.id == "r2" }.conversationId) // remembered for the next tap
    }

    @Test fun failedChatOpenSaysWhyKeepsTheScreenAndNoHostSkipsTheCall() = runTest(dispatcher) {
        val fake = FakeProviderRepository(0)
        fake.requests = fake.requests.map { it.copy(conversationId = null) }
        var calls = 0
        var failure: Exception = java.io.IOException("offline")
        val repo = object : ProviderRepository by fake {
            override suspend fun openConversation(id: String): String { calls++; throw failure }
        }
        val vm = ProviderViewModel(repo); advanceUntilIdle()
        vm.openRequest("r1"); advanceUntilIdle()
        vm.openChat("r1", null); advanceUntilIdle()
        assertEquals(0, calls); assertEquals("채팅 화면은 아직 연결되지 않았어요", vm.state.value.toast)
        vm.toastShown()
        vm.openChat("r1") { }; advanceUntilIdle()
        assertEquals(1, calls); assertNull(vm.state.value.pendingChat); assertNull(vm.state.value.chatOpening)
        assertEquals("채팅을 열지 못했어요. 다시 시도해 주세요", vm.state.value.toast)
        vm.toastShown()
        // A refusal for this one request shows the server's reason; the account's data and screen stay.
        failure = ProviderAccessException("이 신청의 참여자가 아니에요")
        vm.openChat("r1") { }; advanceUntilIdle()
        assertEquals("이 신청의 참여자가 아니에요", vm.state.value.toast)
        assertNull(vm.state.value.error); assertEquals(ProviderScreen.Review("r1"), vm.state.value.screen); assertTrue(vm.state.value.requests.isNotEmpty())
    }

    @Test fun homeBadgeFollowsASentReply() = runTest(dispatcher) {
        val repo = Repo()
        val vm = ProviderViewModel(repo); advanceUntilIdle()
        assertEquals(1, vm.state.value.unrepliedReviews) // the fixture's one review has no reply
        vm.openReviews(); advanceUntilIdle()
        vm.openReply("1"); vm.editReply("감사합니다"); vm.sendReply(); advanceUntilIdle()
        assertEquals("감사합니다", vm.state.value.reviews.single().reply)
        assertEquals(0, vm.state.value.unrepliedReviews)
    }

    /** The badge never shows a number it cannot vouch for: a failure, a denial or an outdated answer leaves no count. */
    @Test fun homeBadgeHidesOnFailureAndDenialAndDropsOutdatedAnswers() = runTest(dispatcher) {
        val fake = FakeProviderRepository(0)
        var count: suspend () -> Int = { 2 }
        var spacesFailure: Exception? = null
        val repo = object : ProviderRepository by fake {
            override suspend fun unrepliedReviewCount(): Int = count()
            override suspend fun spaces(): List<Space> { spacesFailure?.let { throw it }; return fake.spaces() }
        }
        val vm = ProviderViewModel(repo); advanceUntilIdle()
        assertEquals(2, vm.state.value.unrepliedReviews)
        count = { throw java.io.IOException("offline") }
        vm.load(); advanceUntilIdle()
        assertNull(vm.state.value.unrepliedReviews)

        // A slower earlier read is cancelled by a newer one, so its stale 9 never lands.
        val slow = CompletableDeferred<Unit>()
        count = { slow.await(); 9 }
        vm.load(); advanceUntilIdle()
        count = { 4 }
        vm.load(); advanceUntilIdle()
        slow.complete(Unit); advanceUntilIdle()
        assertEquals(4, vm.state.value.unrepliedReviews)

        // Opening the inbox outdates a pending badge read: the list's own count stays.
        val pending = CompletableDeferred<Unit>()
        count = { pending.await(); 7 }
        vm.load(); advanceUntilIdle()
        vm.openReviews(); advanceUntilIdle()
        pending.complete(Unit); advanceUntilIdle()
        assertEquals(1, vm.state.value.unrepliedReviews)

        vm.back(); count = { 2 }; vm.load(); advanceUntilIdle()
        assertEquals(2, vm.state.value.unrepliedReviews)
        spacesFailure = ProviderAccessException("denied")
        vm.load(); advanceUntilIdle()
        assertNull(vm.state.value.unrepliedReviews)
    }

    @Test fun wrongRequestDetailCannotInjectAnotherConversation() = runTest(dispatcher) {
        val fake = FakeProviderRepository(0)
        fake.requests = fake.requests.map { it.copy(plan = null, conversationId = null) }
        val repo = object : ProviderRepository by fake {
            override suspend fun request(id: String) = fake.request("r2").copy(conversationId = "999")
        }
        val vm = ProviderViewModel(repo); advanceUntilIdle(); vm.openRequest("r1"); advanceUntilIdle()
        vm.openChat("r1") { fail("wrong conversation") }
        assertTrue(vm.state.value.reviewPlanFailed)
    }

    @Test fun inboxHasLoadingErrorRetryAndTrueEmptyStates() = runTest(dispatcher) {
        val repo = Repo().apply { readGate = CompletableDeferred(); readFailure = ProviderFeatureUnavailableException("미연결") }
        val vm = ProviderViewModel(repo); advanceUntilIdle()
        assertTrue(vm.openReviews()); runCurrent(); assertTrue(vm.state.value.reviewsLoading)
        repo.readGate!!.complete(Unit); advanceUntilIdle()
        assertEquals("미연결", vm.state.value.reviewsError)
        assertEquals(ProviderScreen.Reviews, vm.state.value.screen)
        vm.openReply("1"); assertEquals(ProviderScreen.Reviews, vm.state.value.screen)
        repo.readFailure = null; repo.fake.receivedReviews = emptyList()
        vm.loadReviews(); advanceUntilIdle()
        assertNull(vm.state.value.reviewsError); assertFalse(vm.state.value.reviewsLoading); assertTrue(vm.state.value.reviews.isEmpty())
        assertEquals(2, repo.reads)
    }

    @Test fun replyIsValidatedPreservedOnRefusalAndSentOnceWhileBusy() = runTest(dispatcher) {
        val repo = Repo()
        val vm = ProviderViewModel(repo); advanceUntilIdle(); vm.openReviews(); advanceUntilIdle(); vm.openReply("1")
        vm.sendReply(); assertEquals(0, repo.sends); assertNotNull(vm.state.value.replyError)
        vm.editReply("x".repeat(MAX_REVIEW_REPLY + 1)); vm.sendReply(); assertEquals(0, repo.sends)
        vm.editReply("  감사합니다  ")
        repo.failure = SpaceRefusedException("수정 필요")
        vm.sendReply(); advanceUntilIdle()
        assertEquals("  감사합니다  ", vm.state.value.replyText); assertEquals("수정 필요", vm.state.value.replyError)
        assertFalse(vm.state.value.replyOutcomeUnknown)
        repo.failure = null; repo.sendGate = CompletableDeferred()
        vm.sendReply(); vm.sendReply(); runCurrent()
        assertEquals(2, repo.sends); assertTrue(vm.state.value.submitting)
        vm.editReply("changed"); vm.back(); vm.openReviews()
        assertEquals(ProviderScreen.Reply("1"), vm.state.value.screen)
        repo.sendGate!!.complete(Unit); advanceUntilIdle()
        assertEquals(ProviderScreen.Reviews, vm.state.value.screen)
        assertEquals("감사합니다", vm.state.value.reviews.single().reply)
        assertEquals("", vm.state.value.replyText)
        assertEquals("답글을 저장했어요", vm.state.value.toast)
    }

    @Test fun anUnknownReplyOutcomeRequiresAReadBeforeAnotherSend() = runTest(dispatcher) {
        val repo = Repo().apply { failure = DecisionOutcomeUnknownException("lost") }
        val vm = ProviderViewModel(repo); advanceUntilIdle(); vm.openReviews(); advanceUntilIdle(); vm.openReply("1")
        vm.editReply("감사합니다"); vm.sendReply(); advanceUntilIdle()
        assertTrue(vm.state.value.replyOutcomeUnknown)
        vm.sendReply(); vm.editReply("new"); advanceUntilIdle()
        assertEquals(1, repo.sends); assertEquals("감사합니다", vm.state.value.replyText)
        repo.fake.receivedReviews = repo.fake.receivedReviews.map { it.copy(reply = "감사합니다") }
        vm.refreshReviewsAfterReply(); advanceUntilIdle()
        assertEquals(2, repo.reads); assertEquals(ProviderScreen.Reviews, vm.state.value.screen)
        vm.openReply("1"); assertEquals("감사합니다", vm.state.value.replyText)
    }

    @Test fun navigationCancelsAnInboxReadAndProtectsAnOpenDraft() = runTest(dispatcher) {
        val repo = Repo().apply { readGate = CompletableDeferred() }
        val vm = ProviderViewModel(repo); advanceUntilIdle(); vm.openReviews(); runCurrent()
        vm.back(); repo.readGate!!.complete(Unit); advanceUntilIdle()
        assertEquals(ProviderScreen.Home, vm.state.value.screen); assertTrue(vm.state.value.reviews.isEmpty())
        vm.open(ProviderScreen.Register()); vm.editDraft { it.copy(name = "unsaved") }
        assertFalse(vm.openReviews()); assertEquals("unsaved", vm.state.value.draft.name)
    }

    @Test fun sessionEndClearsPrivateReviewsDraftAndSavedStateAndCancelsReply() = runTest(dispatcher) {
        val repo = Repo().apply { sendGate = CompletableDeferred() }
        val saved = SavedStateHandle()
        val vm = ProviderViewModel(repo, saved); advanceUntilIdle(); vm.openReviews(); advanceUntilIdle()
        vm.filterReviews(ReviewsFilter(unrepliedOnly = true)); vm.openReply("1")
        vm.editReply("private reply"); vm.sendReply(); runCurrent()
        repo.ended.emit(Unit); runCurrent(); repo.sendGate!!.complete(Unit); advanceUntilIdle()
        assertEquals(ProviderScreen.Home, vm.state.value.screen); assertTrue(vm.state.value.reviews.isEmpty())
        assertEquals(ReviewsFilter(), vm.state.value.reviewsFilter)
        assertEquals("", vm.state.value.replyText); assertTrue(saved.keys().isEmpty())
        vm.openReviews(); advanceUntilIdle(); assertEquals(1, repo.reads)
    }

    @Test fun commonExitOpensProviderInboxAndReplyBackKeepsExistingReply() = runTest(dispatcher) {
        val repo = Repo()
        repo.fake.receivedReviews = repo.fake.receivedReviews.map { it.copy(reply = "previous") }
        val vm = ProviderViewModel(repo); advanceUntilIdle()
        var exits = 0
        vm.commonExits { exits++ }.openReviews!!.invoke(); advanceUntilIdle()
        assertEquals(1, exits); assertEquals(ProviderScreen.Reviews, vm.state.value.screen)
        vm.openReply("1"); assertEquals("previous", vm.state.value.replyText)
        vm.editReply("not saved"); vm.back(); advanceUntilIdle(); vm.openReply("1")
        assertEquals("previous", vm.state.value.replyText)
    }

    @Test fun deniedReviewsDoNotRetainPrivateRowsOrAllowReply() = runTest(dispatcher) {
        val repo = Repo()
        val vm = ProviderViewModel(repo); advanceUntilIdle(); vm.openReviews(); advanceUntilIdle()
        vm.filterReviews(ReviewsFilter(unrepliedOnly = true))
        repo.readFailure = ProviderAccessException("denied"); vm.loadReviews(); advanceUntilIdle()
        assertEquals(ProviderScreen.Home, vm.state.value.screen)
        assertTrue(vm.state.value.reviews.isEmpty()); assertEquals("denied", vm.state.value.error)
        assertEquals(ReviewsFilter(), vm.state.value.reviewsFilter)
        vm.openReply("1"); assertEquals(ProviderScreen.Home, vm.state.value.screen)
    }

    /** The filter narrows what was read, survives a reply round trip, and starts over when the inbox is opened again. */
    @Test fun inboxFiltersBySpaceAndWaitingReplyAndResetsOnReopen() = runTest(dispatcher) {
        val repo = Repo()
        repo.fake.receivedReviews = listOf(
            ReceivedReview("1", "A", "w", 5, "c", null, spaceId = "10"),
            ReceivedReview("2", "B", "w", 4, "c", "done", spaceId = "20"),
            ReceivedReview("3", "A", "w", 3, "c", "done", spaceId = "10"),
            ReceivedReview("4", "?", "w", 3, "c", null),
        )
        val vm = ProviderViewModel(repo); advanceUntilIdle(); vm.openReviews(); advanceUntilIdle()
        val rows = vm.state.value.reviews
        assertEquals(listOf("10" to "A", "20" to "B"), rows.reviewSpaces())
        assertEquals(listOf("1", "3"), rows.filteredBy(ReviewsFilter(spaceId = "10")).map { it.id })
        assertEquals(listOf("1", "4"), rows.filteredBy(ReviewsFilter(unrepliedOnly = true)).map { it.id })
        assertEquals(listOf("1"), rows.filteredBy(ReviewsFilter("10", true)).map { it.id })
        assertTrue("a missing selected space stays empty until explicit reset", rows.filteredBy(ReviewsFilter(spaceId = "99")).isEmpty())
        val twins = listOf(ReceivedReview("5", "카페", "w", 5, "c", null, spaceId = "30"),
            ReceivedReview("6", "카페", "w", 5, "c", null, spaceId = "4"), ReceivedReview("7", "B", "w", 5, "c", null, spaceId = "20"))
        assertEquals("same titles are numbered by id, not by list order", listOf("30" to "카페 (2)", "4" to "카페 (1)", "20" to "B"), twins.reviewSpaces())
        val oneSpaceLeft = rows.filter { it.spaceId != "20" }
        assertEquals("a scoped response must retain its explicit scope", 2, oneSpaceLeft.filteredBy(ReviewsFilter(spaceId = "10")).size)

        vm.filterReviews(ReviewsFilter("10", true)); advanceUntilIdle(); vm.openReply("1"); vm.editReply("thanks"); vm.sendReply(); advanceUntilIdle()
        assertEquals(ReviewsFilter("10", true), vm.state.value.reviewsFilter)
        assertTrue("a replied review leaves the waiting list", vm.state.value.reviews.filteredBy(vm.state.value.reviewsFilter).isEmpty())
        vm.back(); vm.filterReviews(ReviewsFilter(unrepliedOnly = true))
        assertEquals("only the inbox changes the filter", ReviewsFilter("10", true), vm.state.value.reviewsFilter)
        vm.openReviews(); advanceUntilIdle()
        assertEquals(ReviewsFilter(), vm.state.value.reviewsFilter)
    }

    @Test fun aConcurrentAccessDenialCancelsReplyWithoutResurrectingItsScreenOrRows() = runTest(dispatcher) {
        val fake = FakeProviderRepository(0)
        val loadGate = CompletableDeferred<Unit>()
        val sendGate = CompletableDeferred<Unit>()
        val repo = object : ProviderRepository by fake {
            override suspend fun spaces(): List<Space> { loadGate.await(); throw ProviderAccessException("denied") }
            override suspend fun replyToReview(reviewId: String, content: String): ReviewReply {
                sendGate.await(); return ReviewReply(reviewId, content)
            }
        }
        val vm = ProviderViewModel(repo); runCurrent()
        vm.openReviews(); advanceUntilIdle(); vm.openReply("1"); vm.editReply("private"); vm.sendReply(); runCurrent()
        assertTrue(vm.state.value.submitting)
        loadGate.complete(Unit); runCurrent(); sendGate.complete(Unit); advanceUntilIdle()
        assertEquals(listOf(ProviderScreen.Home), vm.state.value.stack)
        assertFalse(vm.state.value.submitting); assertTrue(vm.state.value.reviews.isEmpty())
        assertEquals("", vm.state.value.replyText); assertEquals("denied", vm.state.value.error)
    }
}
