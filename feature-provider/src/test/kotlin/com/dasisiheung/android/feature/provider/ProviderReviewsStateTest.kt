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
        }
        val vm = ProviderViewModel(repo); advanceUntilIdle()
        vm.openRequest("r1"); runCurrent()
        val sent = mutableListOf<String>()
        // The fixture cannot open a chat on the server, so the request id is still never handed over.
        vm.openChat("r1", sent::add); runCurrent()
        assertTrue(sent.isEmpty()); assertEquals("채팅 연결은 아직 준비되지 않았어요", vm.state.value.toast)
        gate.complete(Unit); advanceUntilIdle()
        vm.openChat("r1", sent::add)
        assertEquals(listOf("9007199254740993"), sent)
    }

    /** Backend #46: with no chat yet the provider opens one, once per tap, and later taps reuse it without a call. */
    @Test fun missingConversationIsOpenedOnTheServerOnceAndRemembered() = runTest(dispatcher) {
        val fake = FakeProviderRepository(0)
        fake.requests = fake.requests.map { it.copy(conversationId = null) }
        val opened = mutableListOf<String>()
        val gate = CompletableDeferred<Unit>()
        val repo = object : ProviderRepository by fake {
            override suspend fun openConversation(id: String): String { opened += id; gate.await(); return "77" }
        }
        val vm = ProviderViewModel(repo); advanceUntilIdle()
        vm.openRequest("r1"); advanceUntilIdle()
        val sent = mutableListOf<String>()
        vm.openChat("r1", sent::add); runCurrent()
        vm.openChat("r1", sent::add); runCurrent() // a second tap waits for the first
        assertEquals(listOf("r1"), opened); assertTrue(sent.isEmpty())
        gate.complete(Unit); advanceUntilIdle()
        assertEquals(listOf("77"), sent)
        assertEquals("77", vm.state.value.requests.first { it.id == "r1" }.conversationId)
        vm.openChat("r1", sent::add); advanceUntilIdle()
        assertEquals(listOf("r1"), opened); assertEquals(listOf("77", "77"), sent)
    }

    @Test fun failedChatOpenSaysSoAndNoHostSkipsTheCall() = runTest(dispatcher) {
        val fake = FakeProviderRepository(0)
        fake.requests = fake.requests.map { it.copy(conversationId = null) }
        var calls = 0
        val repo = object : ProviderRepository by fake {
            override suspend fun openConversation(id: String): String { calls++; throw java.io.IOException("offline") }
        }
        val vm = ProviderViewModel(repo); advanceUntilIdle()
        vm.openRequest("r1"); advanceUntilIdle()
        vm.openChat("r1", null); advanceUntilIdle()
        assertEquals(0, calls); assertEquals("채팅 화면은 아직 연결되지 않았어요", vm.state.value.toast)
        vm.toastShown()
        val sent = mutableListOf<String>()
        vm.openChat("r1", sent::add); advanceUntilIdle()
        assertEquals(1, calls); assertTrue(sent.isEmpty()); assertEquals("채팅을 열지 못했어요. 다시 시도해 주세요", vm.state.value.toast)
    }

    @Test fun homeBadgeCountsUnrepliedReviewsAndFollowsReplies() = runTest(dispatcher) {
        val fake = FakeProviderRepository(0)
        val repo = object : ProviderRepository by fake {
            override suspend fun unrepliedReviewCount() = 3
        }
        val vm = ProviderViewModel(repo); advanceUntilIdle()
        assertEquals(3, vm.state.value.unrepliedReviews)
        vm.openReviews(); advanceUntilIdle()
        assertEquals(vm.state.value.reviews.count { it.reply == null }, vm.state.value.unrepliedReviews)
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
        val vm = ProviderViewModel(repo, saved); advanceUntilIdle(); vm.openReviews(); advanceUntilIdle(); vm.openReply("1")
        vm.editReply("private reply"); vm.sendReply(); runCurrent()
        repo.ended.emit(Unit); runCurrent(); repo.sendGate!!.complete(Unit); advanceUntilIdle()
        assertEquals(ProviderScreen.Home, vm.state.value.screen); assertTrue(vm.state.value.reviews.isEmpty())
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
        repo.readFailure = ProviderAccessException("denied"); vm.loadReviews(); advanceUntilIdle()
        assertEquals(ProviderScreen.Home, vm.state.value.screen)
        assertTrue(vm.state.value.reviews.isEmpty()); assertEquals("denied", vm.state.value.error)
        vm.openReply("1"); assertEquals(ProviderScreen.Home, vm.state.value.screen)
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
