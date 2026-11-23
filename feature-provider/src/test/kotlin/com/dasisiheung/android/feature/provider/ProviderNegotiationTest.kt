package com.dasisiheung.android.feature.provider

import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** A provider's turn in a price negotiation, over local fixtures; these never contact the deployed backend. */
@OptIn(ExperimentalCoroutinesApi::class)
class ProviderNegotiationTest {
    private val dispatcher = StandardTestDispatcher()
    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private val d = LocalDate.of(2026, 12, 1)
    private fun row(negotiation: Negotiation, pending: Int? = 90_000) = SpaceRequest("n1", "s1", "신청자", "전시", d, d.plusDays(1), 100_000, "계획",
        negotiation = negotiation, pendingOfferAmount = pending, listTotalPrice = 100_000)

    /** Like the server: a list row has no offer amount, only the detail does. */
    private class Repo(val inner: FakeProviderRepository) : ProviderRepository by inner {
        var accepts = 0; var rejects = 0; var counters = 0; var sent: Pair<Int, String?>? = null; var sentRejectMessage: String? = null
        var failure: Exception? = null; var detailFailure: Exception? = null; var gate: CompletableDeferred<Unit>? = null
        var listReads = 0
        override suspend fun requests(): List<SpaceRequest> { listReads++; return inner.requests().map { it.copy(plan = null, pendingOfferAmount = null, listTotalPrice = null) } }
        var detailGate: CompletableDeferred<Unit>? = null
        override suspend fun request(id: String): SpaceRequest {
            val read = inner.request(id)
            detailGate?.await() // released late, it answers with what it read before
            detailFailure?.let { throw it }
            return read
        }
        override suspend fun acceptOffer(id: String): SpaceRequest {
            accepts++; gate?.await(); failure?.let { throw it }; return inner.acceptOffer(id)
        }
        override suspend fun rejectOffer(id: String, message: String?): SpaceRequest {
            rejects++; sentRejectMessage = message; gate?.await(); failure?.let { throw it }; return inner.rejectOffer(id, message)
        }
        override suspend fun counterOffer(id: String, amount: Int, message: String?): SpaceRequest {
            counters++; sent = amount to message; gate?.await(); failure?.let { throw it }; return inner.counterOffer(id, amount, message)
        }
    }

    private fun repo(negotiation: Negotiation) = Repo(FakeProviderRepository(0).apply { requests = listOf(row(negotiation)) })

    private fun kotlinx.coroutines.test.TestScope.opened(repo: Repo): ProviderViewModel {
        val vm = ProviderViewModel(repo); advanceUntilIdle()
        vm.open(ProviderScreen.Review("n1")); advanceUntilIdle()
        return vm
    }
    private val ProviderViewModel.confirm get() = (state.value.screen as ProviderScreen.Review).confirm
    private val ProviderViewModel.request get() = state.value.requests.single { it.id == "n1" }

    @Test fun theProvidersTurnShowsTheOfferAndKeepsApprovalClosed() = runTest(dispatcher) {
        val vm = opened(repo(Negotiation.WaitingForProvider))
        assertEquals(ReviewOffer(Negotiation.WaitingForProvider, 90_000, 100_000), vm.state.value.offerToAnswer)
        vm.askApprove()
        assertNull(vm.confirm)
    }

    @Test fun acceptingAgreesOnTheAmountThenApprovalOpens() = runTest(dispatcher) {
        val repo = repo(Negotiation.WaitingForProvider); val vm = opened(repo)
        vm.askAcceptOffer(); assertEquals(ReviewConfirm.AcceptOffer, vm.confirm)
        assertEquals(0, repo.accepts) // asking is not sending
        vm.confirmAcceptOffer(); vm.confirmAcceptOffer(); advanceUntilIdle()
        assertEquals(1, repo.accepts)
        assertEquals(ProviderScreen.Review("n1"), vm.state.value.screen) // still pending: the review stays
        assertEquals(Negotiation.Settled, vm.request.negotiation)
        assertEquals(90_000, vm.request.agreedPrice)
        assertEquals("90,000원으로 합의했어요. 이제 승인할 수 있어요", vm.state.value.toast) // what was agreed, from the answer
        assertEquals(RequestStatus.Pending, vm.request.status) // agreeing is not approving
        vm.askApprove()
        assertEquals(ReviewConfirm.Approve, vm.confirm)
    }

    @Test fun anAmountNotOnScreenCannotBeAccepted() = runTest(dispatcher) {
        val repo = repo(Negotiation.WaitingForProvider).apply { detailFailure = IOException("offline") }
        val vm = opened(repo)
        assertTrue(vm.state.value.reviewPlanFailed)
        vm.askAcceptOffer(); assertNull(vm.confirm)
        vm.confirmAcceptOffer(); advanceUntilIdle(); assertEquals(0, repo.accepts)
        repo.detailFailure = null; vm.retryReviewPlan(); advanceUntilIdle()
        vm.askAcceptOffer(); assertEquals(ReviewConfirm.AcceptOffer, vm.confirm)
    }

    @Test fun negotiationDetailMissingAmountsMarksReviewPlanFailed() = runTest(dispatcher) {
        val missingPending = row(Negotiation.WaitingForProvider, pending = null)
        val repoPending = Repo(FakeProviderRepository(0).apply { requests = listOf(missingPending) })
        val vmPending = opened(repoPending)
        assertTrue(vmPending.state.value.reviewPlanFailed)

        val missingTotal = row(Negotiation.WaitingForProvider).copy(listTotalPrice = null)
        val repoTotal = Repo(FakeProviderRepository(0).apply { requests = listOf(missingTotal) })
        val vmTotal = opened(repoTotal)
        assertTrue(vmTotal.state.value.reviewPlanFailed)
    }

    @Test fun aCounterOfferIsValidatedBeforeItIsSent() = runTest(dispatcher) {
        val repo = repo(Negotiation.WaitingForProvider); val vm = opened(repo)
        vm.askCounterOffer()
        for (bad in listOf("", "0", "100001", "99999999999")) {
            vm.editOfferAmount(bad); vm.confirmCounterOffer()
            assertNotNull(bad, vm.state.value.offerError)
            assertEquals(bad, ReviewConfirm.CounterOffer, vm.confirm)
        }
        assertEquals(0, repo.counters)
        vm.editOfferAmount("1"); vm.confirmCounterOffer(); advanceUntilIdle()
        assertEquals(1 to null, repo.sent) // a blank message is left out
    }

    @Test fun aCounterOfferHandsTheTurnToTheApplicant() = runTest(dispatcher) {
        val repo = repo(Negotiation.WaitingForProvider); val vm = opened(repo)
        vm.askCounterOffer(); vm.editOfferAmount("100000"); vm.editOfferMessage("  조금 조정해 주세요  ")
        vm.confirmCounterOffer(); advanceUntilIdle()
        assertEquals(100_000 to "조금 조정해 주세요", repo.sent)
        assertEquals(Negotiation.WaitingForApplicant, vm.request.negotiation)
        assertEquals("", vm.state.value.offerAmount); assertEquals("", vm.state.value.offerMessage)
        vm.askCounterOffer(); vm.askAcceptOffer(); vm.askApprove()
        assertNull(vm.confirm) // nothing to do until the applicant answers
    }

    @Test fun aMessageOverTheLimitIsRefused() = runTest(dispatcher) {
        val vm = opened(repo(Negotiation.WaitingForProvider))
        vm.askCounterOffer()
        vm.editOfferMessage("가".repeat(MAX_OFFER_MESSAGE)); assertNull(vm.state.value.offerError)
        vm.editOfferMessage("가".repeat(MAX_OFFER_MESSAGE + 1))
        assertEquals(MAX_OFFER_MESSAGE, vm.state.value.offerMessage.length)
        assertNotNull(vm.state.value.offerMessageError); assertNull(vm.state.value.offerError) // the error belongs to the message field
        vm.editOfferMessage(" ".repeat(MAX_OFFER_MESSAGE * 2 + 1)) // padding cannot grow without end either
        assertEquals(MAX_OFFER_MESSAGE, vm.state.value.offerMessage.length)
    }

    @Test fun waitingForTheApplicantOrAnUnknownStateOffersNothing() = runTest(dispatcher) {
        for (negotiation in listOf(Negotiation.WaitingForApplicant, Negotiation.Unknown)) {
            val repo = repo(negotiation); val vm = opened(repo)
            vm.askAcceptOffer(); vm.askCounterOffer(); vm.askApprove()
            assertNull(negotiation.name, vm.confirm)
            vm.confirmAcceptOffer(); vm.confirmCounterOffer(); advanceUntilIdle()
            assertEquals(0, repo.accepts); assertEquals(0, repo.counters)
        }
    }

    @Test fun aRefusalIsShownAndReReadByItselfAndNotResent() = runTest(dispatcher) {
        val repo = repo(Negotiation.WaitingForProvider).apply { failure = ApprovalBlockedException("수락할 가격 제안이 없습니다") }
        val vm = opened(repo)
        repo.inner.requests = listOf(row(Negotiation.WaitingForProvider, 70_000)) // what the server holds by now
        val reads = repo.listReads
        vm.askAcceptOffer(); vm.confirmAcceptOffer(); advanceUntilIdle()
        assertEquals(reads + 1, repo.listReads)
        assertEquals("수락할 가격 제안이 없습니다", vm.state.value.toast)
        assertEquals(1, repo.accepts); assertFalse(vm.state.value.submitting)
        assertEquals(70_000, vm.state.value.offerToAnswer?.pendingAmount) // read again, with no retry from the user
    }

    @Test fun aLostAnswerReadsWhatTheServerHoldsByItselfAndIsNotResent() = runTest(dispatcher) {
        val repo = repo(Negotiation.WaitingForProvider).apply { failure = DecisionOutcomeUnknownException("처리 결과를 확인하지 못했어요") }
        val vm = opened(repo)
        // The server did apply it behind the lost answer.
        repo.inner.requests = listOf(row(Negotiation.WaitingForApplicant, 95_000))
        vm.askCounterOffer(); vm.editOfferAmount("95000"); vm.confirmCounterOffer(); advanceUntilIdle()
        assertEquals(1, repo.counters)
        assertEquals(Negotiation.WaitingForApplicant, vm.request.negotiation)
        vm.askCounterOffer(); assertNull(vm.confirm)
    }

    @Test fun aSuccessReadsTheListAgainForTheRequestsItChanged() = runTest(dispatcher) {
        val repo = repo(Negotiation.WaitingForProvider); val vm = opened(repo)
        val before = repo.listReads
        vm.askAcceptOffer(); vm.confirmAcceptOffer(); advanceUntilIdle()
        assertEquals(before + 1, repo.listReads)
    }

    /** Argon F-1: the provider's own amount, left over from a counter-offer, must never read as the applicant's. */
    @Test fun theProvidersOwnAmountNeverBecomesTheOfferToAccept() = runTest(dispatcher) {
        val repo = repo(Negotiation.WaitingForProvider); val vm = opened(repo)
        vm.askCounterOffer(); vm.editOfferAmount("95000"); vm.confirmCounterOffer(); advanceUntilIdle()
        assertNull(vm.state.value.offerToAnswer)
        // The applicant answers with another amount; only the list has noticed, and it has no amount.
        repo.inner.requests = listOf(row(Negotiation.WaitingForProvider, 80_000))
        repo.detailGate = CompletableDeferred()
        vm.retryRequests(); runCurrent()
        assertEquals(Negotiation.WaitingForProvider, vm.request.negotiation)
        assertNull(vm.state.value.offerToAnswer) // 95,000 is not offered while the detail is on its way
        vm.askAcceptOffer(); assertNull(vm.confirm)
        repo.detailGate!!.complete(Unit); repo.detailGate = null; advanceUntilIdle()
        assertEquals(80_000, vm.state.value.offerToAnswer?.pendingAmount)
    }

    @Test fun aTurnThatChangesUnderAnOpenDialogClosesIt() = runTest(dispatcher) {
        val repo = repo(Negotiation.WaitingForProvider); val vm = opened(repo)
        vm.askAcceptOffer(); assertEquals(ReviewConfirm.AcceptOffer, vm.confirm)
        repo.inner.requests = listOf(row(Negotiation.WaitingForApplicant, 95_000))
        vm.retryRequests(); advanceUntilIdle()
        assertNull(vm.confirm)
        vm.confirmAcceptOffer(); advanceUntilIdle()
        assertEquals(0, repo.accepts)
    }

    @Test fun rereadingTheOfferClosesADialogBuiltOnTheOldOne() = runTest(dispatcher) {
        val repo = repo(Negotiation.WaitingForProvider); val vm = opened(repo)
        vm.askAcceptOffer(); vm.retryReviewPlan()
        assertNull(vm.confirm) // never a dialog titled with a missing amount
        vm.confirmAcceptOffer(); advanceUntilIdle()
        assertEquals(0, repo.accepts)
    }

    /** Argon F-2: an approval refused because an offer arrived must not leave the amount loading forever. */
    @Test fun anApprovalRefusedByANewOfferLoadsThatOffer() = runTest(dispatcher) {
        val inner = FakeProviderRepository(0).apply { requests = listOf(row(Negotiation.Settled, null)) }
        val repo = object : ProviderRepository by Repo(inner) {
            override suspend fun approve(id: String): SpaceRequest {
                inner.requests = listOf(row(Negotiation.WaitingForProvider, 90_000)) // the applicant was faster
                throw ApprovalBlockedException("가격 협의가 끝나지 않았습니다")
            }
        }
        val vm = ProviderViewModel(repo); advanceUntilIdle()
        vm.open(ProviderScreen.Review("n1")); advanceUntilIdle()
        vm.askApprove(); vm.confirmApprove(); advanceUntilIdle()
        assertEquals(Negotiation.WaitingForProvider, vm.request.negotiation)
        assertEquals(90_000, vm.state.value.offerToAnswer?.pendingAmount)
    }

    @Test fun nothingCanBeSentUntilTheDetailIsIn() = runTest(dispatcher) {
        val repo = repo(Negotiation.WaitingForProvider).apply { detailGate = CompletableDeferred() }
        val vm = ProviderViewModel(repo); advanceUntilIdle()
        vm.open(ProviderScreen.Review("n1")); runCurrent()
        vm.askCounterOffer(); vm.askAcceptOffer()
        assertNull(vm.confirm)
        vm.confirmCounterOffer(); vm.confirmAcceptOffer(); advanceUntilIdle()
        assertEquals(0, repo.accepts); assertEquals(0, repo.counters)
        repo.detailGate!!.complete(Unit); advanceUntilIdle()
        vm.askCounterOffer(); assertEquals(ReviewConfirm.CounterOffer, vm.confirm)
    }

    @Test fun aFailedDetailCannotBeCounterOfferedWithoutItsCeiling() = runTest(dispatcher) {
        val repo = repo(Negotiation.WaitingForProvider).apply { detailFailure = IOException("offline") }
        val vm = opened(repo)
        vm.askCounterOffer(); assertNull(vm.confirm)
        vm.confirmCounterOffer(); advanceUntilIdle(); assertEquals(0, repo.counters)
    }

    @Test fun aRefreshKeepsTheConversationLinkOnlyTheDetailKnew() = runTest(dispatcher) {
        val repo = repo(Negotiation.WaitingForProvider); repo.inner.requests = listOf(row(Negotiation.WaitingForProvider).copy(conversationId = "c9"))
        val inner = repo
        val noLinkInList = object : ProviderRepository by inner {
            override suspend fun requests() = inner.requests().map { it.copy(conversationId = null) }
        }
        val vm = ProviderViewModel(noLinkInList); advanceUntilIdle()
        vm.open(ProviderScreen.Review("n1")); advanceUntilIdle()
        assertEquals("c9", vm.request.conversationId)
        vm.retryRequests(); advanceUntilIdle()
        assertEquals("c9", vm.request.conversationId)
    }

    /** Argon F-4: 403 on a read leaves nothing of the old review behind. */
    @Test fun aDeniedReadClearsTheOfferAndTheForms() = runTest(dispatcher) {
        val inner = repo(Negotiation.WaitingForProvider)
        var deny = false
        val repo = object : ProviderRepository by inner {
            override suspend fun requests() = if (deny) throw ProviderAccessException("이 계정으로는 볼 수 없어요") else inner.requests()
        }
        val vm = ProviderViewModel(repo); advanceUntilIdle()
        vm.open(ProviderScreen.Review("n1")); advanceUntilIdle()
        vm.askCounterOffer(); vm.editOfferAmount("85000"); vm.editOfferMessage("할인 제안")
        deny = true; vm.retryRequests(); advanceUntilIdle()
        val s = vm.state.value
        assertNull(s.reviewOffer); assertEquals("", s.offerAmount); assertEquals("", s.offerMessage); assertEquals("", s.rejectReason)
        assertEquals(1, s.stack.size)
    }

    /** Argon F-5: the fixtures keep the server's rules, so a flow cannot pass here that the server would refuse. */
    @Test fun theFakeFollowsTheServersOfferRules() = runTest(dispatcher) {
        val fake = FakeProviderRepository(0).apply { requests = listOf(row(Negotiation.WaitingForProvider)) }
        assertTrue(runCatching { fake.approve("n1") }.exceptionOrNull() is ApprovalBlockedException) // still negotiating
        assertTrue(runCatching { fake.counterOffer("n1", 0, null) }.exceptionOrNull() is ApprovalBlockedException)
        assertTrue(runCatching { fake.counterOffer("n1", 100_001, null) }.exceptionOrNull() is ApprovalBlockedException)
        assertTrue(runCatching { fake.counterOffer("n1", 1, "가".repeat(MAX_OFFER_MESSAGE + 1)) }.exceptionOrNull() is ApprovalBlockedException)
        val rejected = fake.reject("n1", "사유")
        assertEquals(Negotiation.Settled, rejected.negotiation); assertNull(rejected.pendingOfferAmount)
        assertTrue(runCatching { fake.acceptOffer("n1") }.exceptionOrNull() is ApprovalBlockedException)
        assertTrue(runCatching { fake.counterOffer("n1", 1, null) }.exceptionOrNull() is ApprovalBlockedException)
    }

    @Test fun oneSendAtATimeAcrossEveryDecision() = runTest(dispatcher) {
        val repo = repo(Negotiation.WaitingForProvider).apply { gate = CompletableDeferred() }
        val vm = opened(repo)
        vm.askAcceptOffer(); vm.confirmAcceptOffer(); runCurrent()
        assertTrue(vm.state.value.submitting)
        vm.askCounterOffer(); vm.askReject(); vm.confirmCounterOffer(); vm.confirmReject(); runCurrent()
        assertNull(vm.confirm); assertEquals(0, repo.counters)
        assertTrue(vm.back()); assertEquals(ProviderScreen.Review("n1"), vm.state.value.screen)
        repo.gate!!.complete(Unit); advanceUntilIdle()
        assertEquals(1, repo.accepts)
    }

    @Test fun anotherReviewStartsWithAnEmptyOfferForm() = runTest(dispatcher) {
        val vm = opened(repo(Negotiation.WaitingForProvider))
        vm.askCounterOffer(); vm.editOfferAmount("5"); vm.cancelConfirm(); vm.back(); advanceUntilIdle()
        vm.open(ProviderScreen.Review("n1")); advanceUntilIdle()
        assertEquals("", vm.state.value.offerAmount)
    }

    @Test fun anOfferIsOnlyToAnswerWhenDetailAndListBothSaySo() {
        val offer = ReviewOffer(Negotiation.WaitingForProvider, 90_000, 100_000)
        fun state(offer: ReviewOffer?, list: Negotiation) = ProviderUiState(reviewOffer = offer, requests = listOf(row(list)),
            stack = listOf(ProviderScreen.Requests(), ProviderScreen.Review("n1")))
        assertEquals(offer, state(offer, Negotiation.WaitingForProvider).offerToAnswer)
        assertNull(state(offer, Negotiation.WaitingForApplicant).offerToAnswer)
        assertNull(state(offer.copy(negotiation = Negotiation.WaitingForApplicant), Negotiation.WaitingForProvider).offerToAnswer)
        assertNull(state(null, Negotiation.WaitingForProvider).offerToAnswer)
        assertNull(state(offer, Negotiation.WaitingForProvider).copy(stack = listOf(ProviderScreen.Home)).offerToAnswer)
    }

    @Test fun anOfferAmountIsOneWonToTheListTotal() {
        assertNull(offerAmountError("1", 100)); assertNull(offerAmountError("100", 100)); assertNull(offerAmountError("100", null))
        for (bad in listOf("", "0", "-1", "101", "1.5", "99999999999")) assertNotNull(bad, offerAmountError(bad, 100))
        // 10 digits that overflow Int are "too large", not "not a number".
        for (big in listOf("2147483648", "9999999999")) assertEquals(big, "제안 금액은 정가 합계 이하로 입력해 주세요", offerAmountError(big, 100))
    }

    @Test fun sentOfferAmountDropsOldAmountOnTurnChangeAndWaitsForDetail() = runTest(dispatcher) {
        val repo = repo(Negotiation.WaitingForProvider)
        val vm = opened(repo)
        assertEquals(90_000, vm.state.value.offerToAnswer?.pendingAmount)
        assertNull(vm.state.value.sentOfferAmount)
        // Another device sends a counter-offer; list refresh sees WAITING_APPLICANT with no amount yet.
        repo.inner.requests = listOf(row(Negotiation.WaitingForApplicant, 95_000))
        repo.detailGate = CompletableDeferred()
        vm.retryRequests(); runCurrent()
        assertEquals(Negotiation.WaitingForApplicant, vm.request.negotiation)
        assertNull(vm.request.pendingOfferAmount)
        assertNull(vm.state.value.sentOfferAmount)
        repo.detailGate!!.complete(Unit); repo.detailGate = null; advanceUntilIdle()
        assertEquals(95_000, vm.state.value.sentOfferAmount)
    }

    @Test fun rejectingAnOfferMovesToOfferRejectedAndAllowsApproveOrReoffer() = runTest(dispatcher) {
        val repo = repo(Negotiation.WaitingForProvider); val vm = opened(repo)
        vm.askRejectOffer(); assertEquals(ReviewConfirm.RejectOffer, vm.confirm)
        vm.editOfferRejectMessage("가".repeat(MAX_OFFER_MESSAGE + 1))
        assertEquals(0, vm.state.value.offerRejectMessage.length)
        assertNotNull(vm.state.value.offerRejectMessageError)
        vm.editOfferRejectMessage("  정가로 진행하고 싶어요  ")
        vm.confirmRejectOffer(); advanceUntilIdle()
        assertEquals(1, repo.rejects)
        assertEquals("정가로 진행하고 싶어요", repo.sentRejectMessage)
        assertEquals(Negotiation.OfferRejected, vm.request.negotiation)
        assertEquals(RequestStatus.Pending, vm.request.status)
        assertEquals("", vm.state.value.offerRejectMessage)

        vm.askApprove(); assertEquals(ReviewConfirm.Approve, vm.confirm)
        vm.cancelConfirm()
        vm.askCounterOffer(); assertEquals(ReviewConfirm.CounterOffer, vm.confirm)

        val rows = listOf(
            OfferEntry("1", "APPLICANT", "창작자", 90_000, "부탁해요", "2026-11-20T01:00:00", rejectedAt = "2026-11-20T02:00:00", rejectionMessage = "정가로 진행하고 싶어요"),
        ).historyRows()
        assertTrue(rows.single().rejected)
        assertEquals("정가로 진행하고 싶어요", rows.single().rejectionMessage)
    }
}
