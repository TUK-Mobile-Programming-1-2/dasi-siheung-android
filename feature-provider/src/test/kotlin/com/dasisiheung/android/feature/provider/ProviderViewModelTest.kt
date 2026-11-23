package com.dasisiheung.android.feature.provider

import androidx.lifecycle.viewModelScope
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import androidx.lifecycle.SavedStateHandle
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ProviderViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val d = LocalDate.of(2026, 11, 1)
    private fun r(id: String, space: String, from: Long, to: Long, status: RequestStatus = RequestStatus.Pending) =
        SpaceRequest(id, space, id, "", d.plusDays(from), d.plusDays(to), 1, "", status)

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    /** Counts calls; [gate] can hold or fail submit/approve to observe in-flight and failure states. */
    private class Spy(val inner: FakeProviderRepository = FakeProviderRepository(0)) : ProviderRepository by inner {
        var approveCalls = 0; var rejectCalls = 0; var submitCalls = 0
        var gate: CompletableDeferred<Unit>? = null
        var submitError: Exception? = null
        var rejectError: Exception? = null
        override suspend fun approve(id: String): SpaceRequest { approveCalls++; gate?.await(); return inner.approve(id) }
        var lastRejectReason: String? = null; var requestReads = 0
        override suspend fun requests(): List<SpaceRequest> { requestReads++; return inner.requests() }
        override suspend fun reject(id: String, reason: String): SpaceRequest {
            rejectCalls++; lastRejectReason = reason; gate?.await(); rejectError?.let { throw it }; return inner.reject(id, reason)
        }
        override suspend fun submit(draft: SpaceDraft): String {
            submitCalls++; gate?.await(); submitError?.let { throw it }; return inner.submit(draft)
        }
    }

    private fun validDraft() = SpaceDraft("정왕 팝업", "시흥시 정왕동 1", "40", "10", listOf(EquipmentRow("Wi-Fi", "1")), "30000", true, attachmentFixture(AttachmentKind.Proof), listOf(attachmentFixture(AttachmentKind.Photo)),
        description = "소개", latitude = "37.3", longitude = "126.7", buildingUseCode = "SALES", activityCodes = setOf("POPUP_STORE"), proofTypeCode = "LEASE_CONTRACT", availableDates = listOf("2026-11-06"))

    @Test fun overlapClassificationMatchesFigmaFixture() {
        val repo = FakeProviderRepository()
        val conflicts = conflictsOf(repo.requests.first { it.id == "r1" }, repo.requests).toMap().mapKeys { it.key.id }
        assertEquals(mapOf("r2" to Overlap.Partial, "r3" to Overlap.Full), conflicts)
    }

    @Test fun approveConfirmsTargetAndAutoCancelsOverlappingPendingOnly() {
        val all = listOf(r("a", "s1", 0, 2), r("b", "s1", 2, 4), r("c", "s1", 3, 5), r("d", "s2", 0, 2))
        val status = approve("a", all).associate { it.id to it.status }
        assertEquals(RequestStatus.Approved, status["a"])
        assertEquals(RequestStatus.Closed, status["b"]) // touches on the end day
        assertEquals(RequestStatus.Pending, status["c"])
        assertEquals(RequestStatus.Pending, status["d"]) // other space
    }

    @Test fun approveIsBlockedByExistingConfirmedOverlapAndChangesNothing() {
        val all = listOf(r("a", "s1", 0, 2), r("b", "s1", 1, 1, RequestStatus.Approved), r("c", "s1", 2, 3))
        assertThrows(ApprovalBlockedException::class.java) { approve("a", all) }
        assertThrows(ApprovalBlockedException::class.java) { approve("b", all) } // not pending
    }

    @Test fun loadErrorThenRetry() = runTest(dispatcher) {
        val repo = FakeProviderRepository(latencyMs = 0).apply { failNext = true }
        val vm = ProviderViewModel(repo)
        advanceUntilIdle()
        assertNotNull(vm.state.value.error)
        vm.load(); advanceUntilIdle()
        assertNull(vm.state.value.error)
        assertEquals(3, vm.state.value.pendingCount)
    }

    @Test fun confirmWithoutActiveConfirmationOrAfterCancelDoesNothing() = runTest(dispatcher) {
        val spy = Spy(); val vm = ProviderViewModel(spy); advanceUntilIdle()
        vm.open(ProviderScreen.Review("r1"))
        vm.confirmApprove(); vm.confirmReject() // nothing asked yet
        vm.askApprove(); vm.confirmReject() // wrong kind
        vm.cancelConfirm(); vm.confirmApprove() // cancelled
        vm.askReject(); assertTrue(vm.back()); vm.confirmReject() // dismissed via back
        advanceUntilIdle()
        assertEquals(0, spy.approveCalls + spy.rejectCalls)
        assertEquals(ProviderScreen.Review("r1"), vm.state.value.screen)
        assertEquals(3, vm.state.value.pendingCount)
    }

    @Test fun approveRunsOnceEvenWithRepeatedTaps() = runTest(dispatcher) {
        val spy = Spy().apply { gate = CompletableDeferred() }
        val vm = ProviderViewModel(spy); advanceUntilIdle()
        vm.open(ProviderScreen.Requests()); vm.open(ProviderScreen.Review("r1"))
        vm.askApprove(); vm.confirmApprove(); vm.confirmApprove()
        vm.askApprove(); vm.askReject(); vm.confirmReject() // ignored while submitting
        advanceUntilIdle()
        assertTrue(vm.state.value.submitting)
        spy.gate!!.complete(Unit); advanceUntilIdle()
        assertEquals(1, spy.approveCalls); assertEquals(0, spy.rejectCalls)
        val s = vm.state.value
        assertFalse(s.submitting)
        assertEquals(ProviderScreen.Requests(), s.screen)
        assertEquals(0, s.pendingCount)
    }

    @Test fun rejectNeedsConfirmation() = runTest(dispatcher) {
        val spy = Spy(); val vm = ProviderViewModel(spy); advanceUntilIdle()
        vm.open(ProviderScreen.Review("r2"))
        vm.askReject()
        assertEquals(ReviewConfirm.Reject, (vm.state.value.screen as ProviderScreen.Review).confirm)
        val readsBefore = spy.requestReads
        vm.editRejectReason("  일정이 맞지 않아요  "); vm.confirmReject(); advanceUntilIdle()
        assertEquals(1, spy.rejectCalls)
        assertEquals("일정이 맞지 않아요", spy.lastRejectReason) // the VM trims; the fake trimming again cannot hide a regression
        assertEquals(readsBefore + 1, spy.requestReads) // the list is read again after the decision
        // Kept as REJECTED with the trimmed reason and available in its tab.
        val r2 = vm.state.value.requests.single { it.id == "r2" }
        assertEquals(RequestStatus.Rejected, r2.status); assertEquals("일정이 맞지 않아요", r2.statusReason)
        vm.selectTab(ProviderTab.Requests); vm.selectRequestTab(RequestStatus.Rejected)
        assertEquals(RequestStatus.Rejected, (vm.state.value.screen as ProviderScreen.Requests).tab)
        assertTrue(RequestStatus.Cancelled in RequestStatus.tabs)
        assertEquals("", vm.state.value.rejectReason)
    }

    @Test fun blockedApprovalSurfacesMessageAndKeepsData() = runTest(dispatcher) {
        val fake = FakeProviderRepository(0).apply { requests = requests + r("x", "s1", 2, 2, RequestStatus.Approved) }
        val vm = ProviderViewModel(fake); advanceUntilIdle()
        vm.open(ProviderScreen.Review("r1")); vm.askApprove(); vm.confirmApprove(); advanceUntilIdle()
        val s = vm.state.value
        assertFalse(s.submitting)
        assertTrue(s.toast!!.contains("확정 예약"))
        assertEquals(3, s.pendingCount)
        assertEquals(ProviderScreen.Review("r1"), s.screen)
    }

    /** Bounds of backend SpaceRequest (pinned source 57ebad8a): title ≤60, areaSqm ≥1.00 with 6+2 digits, dailyPrice 0..10,000,000. */
    @Test fun nameAreaAndPriceFollowTheServerSpaceRequestBounds() {
        val ok = validDraft()
        assertNull(ok.copy(name = "가".repeat(60)).stepError(0))
        assertEquals("공간명은 60자까지 쓸 수 있어요", ok.copy(name = "가".repeat(61)).stepError(0))
        listOf("33.06", "1", "1.00", "40.5", "999999.99").forEach { assertNull(it, ok.copy(area = it).stepError(0)) }
        assertEquals("전용 면적을 숫자로 입력해 주세요", ok.copy(area = "").stepError(0))
        listOf("0.99", "0", "1000000", "33.061", "1.2.3", ".").forEach {
            assertEquals(it, "전용 면적은 1~999,999.99㎡, 소수 둘째 자리까지 입력할 수 있어요", ok.copy(area = it).stepError(0))
        }
        listOf("0", "10000000").forEach { assertNull(it, ok.copy(pricePerDay = it).stepError(2)) }
        assertEquals("기본 요금을 숫자로 입력해 주세요", ok.copy(pricePerDay = "").stepError(2))
        assertEquals("기본 요금은 1일 10,000,000원까지 입력할 수 있어요", ok.copy(pricePerDay = "10000001").stepError(2))
        // 10 digits are accepted as typed but overflow Int: that is "too large", not "not a number".
        listOf("2147483648", "9999999999").forEach {
            assertEquals(it, "기본 요금은 1일 10,000,000원까지 입력할 수 있어요", ok.copy(pricePerDay = it).stepError(2))
        }
    }

    @Test fun registrationValidatesEachStepAndSubmitsSnapshotOnce() = runTest(dispatcher) {
        val spy = Spy().apply { gate = CompletableDeferred() }
        val vm = ProviderViewModel(spy, attachmentReader = fixtureAttachmentReader); advanceUntilIdle()
        vm.open(ProviderScreen.Register())
        vm.nextStep(); assertEquals("공간명을 입력해 주세요", vm.state.value.draftError)
        vm.editDraft { it.copy(name = "정왕 팝업", address = "시흥시 정왕동 1", area = "40", capacity = "10", description = "소개", latitude = "37.3", longitude = "126.7", buildingUseCode = "SALES") }; vm.nextStep()
        vm.nextStep(); assertNotNull(vm.state.value.draftError) // equipment empty
        vm.editDraft { it.copy(activityCodes = setOf("POPUP_STORE")) }; vm.nextStep()
        vm.nextStep(); assertNotNull(vm.state.value.draftError) // price missing
        vm.editDraft { it.copy(pricePerDay = "30000", availableDates = listOf("2026-11-06")) }; vm.nextStep()
        vm.nextStep(); assertNotNull(vm.state.value.draftError) // proof missing
        vm.editDraft { it.copy(proof = attachmentFixture(AttachmentKind.Proof), proofTypeCode = "LEASE_CONTRACT") }; vm.nextStep()
        assertEquals(ProviderScreen.Register(4), vm.state.value.screen)
        vm.nextStep(); vm.nextStep(); advanceUntilIdle()
        vm.editDraft { it.copy(name = "changed during submit") }
        assertTrue(vm.back()) // blocked while submitting
        spy.gate!!.complete(Unit); advanceUntilIdle()
        assertEquals(1, spy.submitCalls)
        val s = vm.state.value
        assertEquals(ProviderScreen.Home, s.screen)
        assertEquals("정왕 팝업", s.spaces.last().name) // snapshot, not the mid-flight edit
        assertFalse(vm.back())
    }

    @Test fun submitFailureKeepsDraftAndAllowsRetry() = runTest(dispatcher) {
        val spy = Spy().apply { submitError = IllegalStateException("boom") }
        val vm = ProviderViewModel(spy, attachmentReader = fixtureAttachmentReader); advanceUntilIdle()
        vm.open(ProviderScreen.Register(4)); vm.editDraft { validDraft() }
        vm.nextStep(); advanceUntilIdle()
        val s = vm.state.value
        assertFalse(s.submitting)
        assertEquals(validDraft(), s.draft)
        assertEquals(ProviderScreen.Register(4), s.screen)
        assertNotNull(s.toast)
        spy.submitError = null; vm.nextStep(); advanceUntilIdle()
        assertEquals(2, spy.submitCalls)
        assertEquals(ProviderScreen.Home, vm.state.value.screen)
    }

    @Test fun submitCancellationIsNotReportedAsFailure() = runTest(dispatcher) {
        val spy = Spy().apply { submitError = CancellationException("scope gone") }
        val vm = ProviderViewModel(spy, attachmentReader = fixtureAttachmentReader); advanceUntilIdle()
        vm.open(ProviderScreen.Register(4)); vm.editDraft { validDraft() }
        val before = vm.viewModelScope.coroutineContext[Job]!!.children.toSet()
        vm.nextStep()
        val submitJob = vm.viewModelScope.coroutineContext[Job]!!.children.single { it !in before }
        advanceUntilIdle()
        val s = vm.state.value
        assertFalse(s.submitting)
        assertNull(s.toast) // rethrown, no error toast
        assertEquals(validDraft(), s.draft)
        assertTrue(submitJob.isCancelled) // fails if the catch swallows CancellationException instead of rethrowing
    }

    @Test fun doubleTappingARequestOpensOneReviewAndRejectingReturnsToTheList() = runTest(dispatcher) {
        val vm = ProviderViewModel(Spy()); advanceUntilIdle()
        vm.selectTab(ProviderTab.Requests)
        vm.open(ProviderScreen.Review("r1")); vm.open(ProviderScreen.Review("r1"))
        assertEquals(listOf(ProviderScreen.Requests(), ProviderScreen.Review("r1")), vm.state.value.stack)
        vm.askReject(); vm.editRejectReason("일정이 맞지 않아요"); vm.confirmReject(); advanceUntilIdle()
        assertEquals(listOf(ProviderScreen.Requests()), vm.state.value.stack)
    }

    @Test fun aSlowInitialLoadStillFillsTheDatasetASubmitDidNotTouch() = runTest(dispatcher) {
        class SlowInitial(val inner: FakeProviderRepository = FakeProviderRepository(0)) : ProviderRepository by inner {
            val gate = CompletableDeferred<Unit>()
            override suspend fun requests(): List<SpaceRequest> { val snap = inner.requests; gate.await(); return snap }
        }
        val repo = SlowInitial()
        val vm = ProviderViewModel(repo, attachmentReader = fixtureAttachmentReader)
        vm.open(ProviderScreen.Register(4)); vm.editDraft { validDraft() }
        vm.nextStep(); runCurrent() // submit finishes while the initial load is still waiting on requests()
        assertEquals("정왕 팝업", vm.state.value.spaces.last().name)
        repo.gate.complete(Unit); advanceUntilIdle()
        assertEquals(3, vm.state.value.pendingCount) // loaded requests were not discarded
        assertEquals("정왕 팝업", vm.state.value.spaces.last().name) // submit's spaces were not overwritten
        assertFalse(vm.state.value.loading)
    }

    @Test fun homeShortcutOpensPendingEvenAfterAnotherFilterWasUsed() = runTest(dispatcher) {
        val vm = ProviderViewModel(Spy()); advanceUntilIdle()
        vm.selectTab(ProviderTab.Requests); vm.selectRequestTab(RequestStatus.Approved)
        vm.selectTab(ProviderTab.MySpace)
        vm.showPendingRequests()
        assertEquals(ProviderScreen.Requests(RequestStatus.Pending), vm.state.value.screen)
    }

    @Test fun pendingShortcutSwitchesTheVisibleFilterOnRequestsRootAndIsRefusedOffRoot() = runTest(dispatcher) {
        val vm = ProviderViewModel(Spy()); advanceUntilIdle()
        vm.selectTab(ProviderTab.Requests); vm.selectRequestTab(RequestStatus.Approved)
        vm.showPendingRequests()
        assertEquals(listOf(ProviderScreen.Requests(RequestStatus.Pending)), vm.state.value.stack)

        // Off-root: neither the screen nor the remembered filter changes.
        vm.selectRequestTab(RequestStatus.Approved); vm.open(ProviderScreen.Review("r1"))
        vm.showPendingRequests()
        assertEquals(ProviderScreen.Review("r1"), vm.state.value.screen)
        vm.back(); vm.selectTab(ProviderTab.MySpace); vm.selectTab(ProviderTab.Requests)
        assertEquals(ProviderScreen.Requests(RequestStatus.Approved), vm.state.value.screen)
    }

    @Test fun validationErrorStaysWithItsStepWhenNavigating() = runTest(dispatcher) {
        val vm = ProviderViewModel(Spy()); advanceUntilIdle()
        vm.open(ProviderScreen.Register())
        vm.editDraft { it.copy(name = "정왕 팝업", address = "시흥시 정왕동 1", area = "40", capacity = "10", description = "소개", latitude = "37.3", longitude = "126.7", buildingUseCode = "SALES") }; vm.nextStep()
        vm.nextStep(); assertNotNull(vm.state.value.draftError) // equipment missing
        assertTrue(vm.back())
        assertEquals(ProviderScreen.Register(0), vm.state.value.screen)
        assertNull(vm.state.value.draftError)
        vm.nextStep(); vm.nextStep(); assertNotNull(vm.state.value.draftError)
        vm.goToStep(2)
        assertNull(vm.state.value.draftError)
    }

    @Test fun goToStepIsClampedToTheWizard() = runTest(dispatcher) {
        val vm = ProviderViewModel(Spy()); advanceUntilIdle()
        vm.open(ProviderScreen.Register())
        vm.goToStep(99); assertEquals(ProviderScreen.Register(ProviderViewModel.LAST_STEP), vm.state.value.screen)
        vm.goToStep(-3); assertEquals(ProviderScreen.Register(0), vm.state.value.screen)
    }

    @Test fun finalSubmitRevalidatesAllStepsAndReturnsToTheFirstInvalidOne() = runTest(dispatcher) {
        val spy = Spy()
        val vm = ProviderViewModel(spy, attachmentReader = fixtureAttachmentReader); advanceUntilIdle()
        vm.open(ProviderScreen.Register())
        vm.editDraft { validDraft().copy(activityCodes = emptySet(), proof = null) } // steps 1 and 3 invalid
        vm.goToStep(ProviderViewModel.LAST_STEP) // jump past the per-step checks
        vm.nextStep(); advanceUntilIdle()
        assertEquals(0, spy.submitCalls)
        assertEquals(ProviderScreen.Register(1), vm.state.value.screen)
        assertEquals("허용 활동을 한 개 이상 선택해 주세요", vm.state.value.draftError)
    }

    @Test fun draftCannotBeEditedWhileSubmitting() = runTest(dispatcher) {
        val spy = Spy().apply { gate = CompletableDeferred(); submitError = IllegalStateException("fail") }
        val vm = ProviderViewModel(spy, attachmentReader = fixtureAttachmentReader); advanceUntilIdle()
        vm.open(ProviderScreen.Register(ProviderViewModel.LAST_STEP)); vm.editDraft { validDraft() }
        vm.nextStep(); runCurrent()
        vm.editDraft { it.copy(name = "edited mid-flight") }
        spy.gate!!.complete(Unit); advanceUntilIdle()
        assertEquals(validDraft(), vm.state.value.draft) // failure keeps the draft, and the mid-flight edit was refused
    }

    @Test fun aLoadThatStartedBeforeAnApprovalCannotOverwriteIt() = runTest(dispatcher) {
        // requests() captures the list first and only returns after loadGate, like a slow network response.
        class SlowLoad(val inner: FakeProviderRepository = FakeProviderRepository(0)) : ProviderRepository by inner {
            var loadGate: CompletableDeferred<Unit>? = null
            override suspend fun spaces() = inner.spaces()
            override suspend fun requests(): List<SpaceRequest> { val snap = inner.requests; loadGate?.await(); return snap }
            override suspend fun approve(id: String) = inner.approve(id)
        }
        val repo = SlowLoad()
        val vm = ProviderViewModel(repo); advanceUntilIdle()
        repo.loadGate = CompletableDeferred()
        vm.load(); runCurrent() // in flight with the pre-approval snapshot
        vm.open(ProviderScreen.Review("r1")); vm.askApprove(); vm.confirmApprove(); advanceUntilIdle()
        assertEquals(RequestStatus.Approved, vm.state.value.requests.first { it.id == "r1" }.status)
        repo.loadGate!!.complete(Unit); advanceUntilIdle()
        assertEquals(RequestStatus.Approved, vm.state.value.requests.first { it.id == "r1" }.status)
        assertFalse(vm.state.value.loading)
    }

    @Test fun registrationDraftAndStepSurviveRecreation() = runTest(dispatcher) {
        val handle = androidx.lifecycle.SavedStateHandle()
        val vm = ProviderViewModel(FakeProviderRepository(0), handle); advanceUntilIdle()
        vm.open(ProviderScreen.Register())
        vm.editDraft { it.copy(name = "배곧 창고", equipment = listOf(EquipmentRow("의자", "1"))) }
        vm.goToStep(2); advanceUntilIdle()
        val restored = ProviderViewModel(FakeProviderRepository(0), handle).state.value // process death: same saved state
        assertEquals("배곧 창고", restored.draft.name); assertEquals("의자", restored.draft.equipment.single().name)
        assertEquals(ProviderScreen.Register(2), restored.screen)
    }

    @Test fun leavingRegistrationIsNotRestoredAsRegistration() = runTest(dispatcher) {
        val handle = androidx.lifecycle.SavedStateHandle()
        val vm = ProviderViewModel(FakeProviderRepository(0), handle); advanceUntilIdle()
        vm.open(ProviderScreen.Register()); vm.editDraft { it.copy(name = "배곧 창고") }
        vm.saveDraftAndExit(); advanceUntilIdle()
        val restored = ProviderViewModel(FakeProviderRepository(0), handle).state.value
        assertEquals(ProviderScreen.Home, restored.screen); assertEquals("배곧 창고", restored.draft.name)
    }

    @Test fun wronglyTypedSavedStateFallsBackToHomeAndEmptyDraft() = runTest(dispatcher) {
        val handle = androidx.lifecycle.SavedStateHandle(mapOf("provider_draft" to "x", "provider_register_step" to "3"))
        val restored = ProviderViewModel(FakeProviderRepository(0), handle).state.value
        assertEquals(ProviderScreen.Home, restored.screen); assertEquals(SpaceDraft(), restored.draft)
    }

    @Test fun rejectOfAlreadyProcessedRequestSaysSoInsteadOfRetry() = runTest(dispatcher) {
        val repo = FakeProviderRepository(0)
        val vm = ProviderViewModel(repo); advanceUntilIdle()
        vm.selectTab(ProviderTab.Requests); vm.open(ProviderScreen.Review("r1"))
        repo.requests = repo.requests.map { if (it.id == "r1") it.copy(status = RequestStatus.Approved) else it } // decided elsewhere
        vm.askReject(); vm.editRejectReason("일정이 맞지 않아요"); vm.confirmReject(); advanceUntilIdle()
        assertEquals("이미 처리된 신청이에요", vm.state.value.toast)
        assertFalse(vm.state.value.submitting)
    }

    @Test fun reloadWithoutOpenReviewRequestPopsReview() = runTest(dispatcher) {
        val inner = FakeProviderRepository(0)
        var calls = 0
        val repo = object : ProviderRepository by inner {
            override suspend fun requests() = inner.requests().let { if (++calls > 1) it.filterNot { r -> r.id == "r1" } else it }
        }
        val vm = ProviderViewModel(repo); advanceUntilIdle()
        vm.selectTab(ProviderTab.Requests); vm.open(ProviderScreen.Review("r1"))
        vm.load(); advanceUntilIdle()
        assertEquals(listOf(ProviderScreen.Requests()), vm.state.value.stack)
        assertEquals("신청을 찾을 수 없어요", vm.state.value.toast)
    }

    @Test fun openingAReviewForAMissingRequestSaysSoWithoutPushing() = runTest(dispatcher) {
        val inner = FakeProviderRepository(0)
        var calls = 0
        val repo = object : ProviderRepository by inner {
            override suspend fun requests() = inner.requests().let { if (++calls > 1) it.filterNot { r -> r.id == "r1" } else it }
        }
        val vm = ProviderViewModel(repo); advanceUntilIdle()
        vm.selectTab(ProviderTab.Requests); vm.load(); advanceUntilIdle()
        vm.open(ProviderScreen.Review("r1")) // stale row callback after the refresh
        assertEquals(listOf(ProviderScreen.Requests()), vm.state.value.stack)
        assertEquals("신청을 찾을 수 없어요", vm.state.value.toast)
        vm.toastShown(); vm.open(ProviderScreen.Review("r2"))
        assertEquals(ProviderScreen.Review("r2"), vm.state.value.screen)
    }

    @Test fun hugePastesAreRejectedWithAnErrorAndNeverReachTheDraft() = runTest(dispatcher) {
        val vm = ProviderViewModel(FakeProviderRepository(0)); advanceUntilIdle()
        vm.open(ProviderScreen.Register())
        val huge = "가".repeat(100_000)
        vm.editDraft { it.copy(address = "시흥시 정왕동") }
        listOf<(SpaceDraft) -> SpaceDraft>(
            { it.copy(address = huge) }, { it.copy(name = huge) }, { it.copy(rules = huge) },
            { it.copy(equipment = listOf(EquipmentRow(huge, "1"))) },
        ).forEach { edit ->
            vm.editDraft(edit)
            assertEquals("시흥시 정왕동", vm.state.value.draft.address)
            assertTrue(vm.state.value.draft.let { d -> d.name.isEmpty() && d.rules.isEmpty() && d.equipment.isEmpty() })
            assertNotNull(vm.state.value.draftError)
        }
        val ok = "가".repeat(MAX_SPACE_ADDRESS)
        vm.editDraft { it.copy(address = ok) }
        assertEquals(ok, vm.state.value.draft.address)
        assertNull(vm.state.value.draftError)
    }

    /** Review Medium-1: "1520" typed into "120" must stay "120" with a visible error, never become a different valid 152. */
    @Test fun countsTypedPastTheirRangeAreRefusedVisiblyNeverCut() = runTest(dispatcher) {
        val vm = ProviderViewModel(FakeProviderRepository(0)); advanceUntilIdle()
        vm.open(ProviderScreen.Register())
        vm.editDraft { it.copy(capacity = "120", equipment = listOf(EquipmentRow("의자", "120"))) }
        assertNull(vm.state.value.draftError)
        vm.editDraft { it.copy(capacity = "1520") }
        assertEquals("120", vm.state.value.draft.capacity); assertEquals("최대 수용 인원은 1~500명, 숫자로 입력해 주세요", vm.state.value.draftError)
        vm.editDraft { it.copy(capacity = "12명") }
        assertEquals("120", vm.state.value.draft.capacity); assertNotNull(vm.state.value.draftError)
        val row = vm.state.value.draft.equipment.single()
        listOf("1520", "1000", "1.5", "-1").forEach { typed ->
            vm.editDraft { d -> d.copy(equipment = d.equipment.map { it.copy(quantity = typed) }) }
            assertEquals(typed, "120", vm.state.value.draft.equipment.single().quantity)
            assertEquals(typed, "비품 수량은 1~999개, 숫자로 입력해 주세요", vm.state.value.draftError)
        }
        vm.editDraft { d -> d.copy(equipment = d.equipment.map { it.copy(name = "가".repeat(MAX_EQUIPMENT_NAME + 1)) }) }
        assertEquals("의자", vm.state.value.draft.equipment.single().name); assertNotNull(vm.state.value.draftError)
        // In range is accepted as typed; the range itself (0, 501) is judged by the step.
        vm.editDraft { d -> d.copy(capacity = "501", equipment = d.equipment.map { it.copy(quantity = "999") }) }
        assertNull(vm.state.value.draftError); assertEquals("501", vm.state.value.draft.capacity)
        assertEquals(row.id, vm.state.value.draft.equipment.single().id)
    }

    /** Rows are judged and edited by their local id, so removing one leaves its neighbours (and their ids) as they were. */
    @Test fun removingAnEquipmentRowKeepsTheOthersIdentity() = runTest(dispatcher) {
        val vm = ProviderViewModel(FakeProviderRepository(0)); advanceUntilIdle()
        vm.open(ProviderScreen.Register())
        vm.editDraft { it.copy(equipment = listOf(EquipmentRow("의자", "1"), EquipmentRow("책상", "2"), EquipmentRow("빔", "3"))) }
        val (first, _, third) = vm.state.value.draft.equipment
        vm.editDraft { d -> d.copy(equipment = d.equipment.filterNot { it.name == "책상" }) }
        assertEquals(listOf(first.id, third.id), vm.state.value.draft.equipment.map { it.id })
        // Only the edited row is judged against its own previous text: a long name moved up a slot is not "grown".
        vm.editDraft { d -> d.copy(equipment = d.equipment.map { if (it.id == third.id) it.copy(quantity = "30") else it }) }
        assertNull(vm.state.value.draftError); assertEquals("30", vm.state.value.draft.equipment[1].quantity)
        assertEquals(3, setOf(EquipmentRow().id, EquipmentRow().id, EquipmentRow().id).size)
        assertEquals("same rows, same draft", EquipmentRow("의자", "1"), EquipmentRow("의자", "1"))
    }

    @Test fun overlongPriceDigitsAreRejectedNotTruncatedOrReformatted() = runTest(dispatcher) {
        val vm = ProviderViewModel(FakeProviderRepository(0)); advanceUntilIdle()
        vm.open(ProviderScreen.Register())
        vm.editDraft { it.copy(pricePerDay = "30000") }
        val maxDigits = Int.MAX_VALUE.toString().length
        listOf("9".repeat(maxDigits + 1), "1".repeat(30_000)).forEach { pasted ->
            vm.editDraft { it.copy(pricePerDay = pasted, area = pasted, capacity = pasted) }
            assertEquals("30000", vm.state.value.draft.pricePerDay)
            assertEquals("", vm.state.value.draft.area)
            assertEquals("숫자는 ${maxDigits}자리까지 입력할 수 있어요", vm.state.value.draftError)
        }
        vm.editDraft { it.copy(pricePerDay = "9".repeat(maxDigits)) }
        assertEquals("9".repeat(maxDigits), vm.state.value.draft.pricePerDay)
    }

    private fun restoredVm(draft: SpaceDraft, saved: SavedStateHandle = SavedStateHandle(mapOf("provider_draft" to draft, "provider_register_step" to 2))) =
        ProviderViewModel(FakeProviderRepository(0), saved)

    @Test fun overLimitRestoredDraftIsCutOnceKeepingValidFields() = runTest(dispatcher) {
        val saved = SavedStateHandle(mapOf("provider_draft" to SpaceDraft(
            name = "정왕 팝업", address = "a".repeat(1001), rules = "b".repeat(MAX_SPACE_RULES + 1), area = "1234567890123", capacity = "12",
            pricePerDay = "3".repeat(30_000), equipment = listOf(EquipmentRow("의자", "2"), EquipmentRow("c".repeat(5000), "1")),
        ), "provider_register_step" to 2))
        val vm = restoredVm(SpaceDraft(), saved)
        val d = vm.state.value.draft
        assertEquals("a".repeat(MAX_SPACE_ADDRESS), d.address); assertEquals("b".repeat(MAX_SPACE_RULES), d.rules)
        assertEquals("c".repeat(MAX_EQUIPMENT_NAME), d.equipment[1].name); assertEquals("의자", d.equipment[0].name)
        assertEquals("1234567890", d.area) // cut stays a valid positive Int
        assertEquals("", d.pricePerDay) // 3333333333 overflows Int, so it is cleared rather than kept wrong
        assertEquals("정왕 팝업", d.name); assertEquals("12", d.capacity)
        assertEquals("일부 입력이 너무 길어 줄였어요", vm.state.value.toast)
        advanceUntilIdle()
        assertEquals("written back bounded", d, saved.get<SpaceDraft>("provider_draft"))
        vm.toastShown()
        val again = ProviderViewModel(FakeProviderRepository(0), SavedStateHandle(saved.keys().associateWith { saved.get<Any?>(it) }))
        assertNull("toast shown once", again.state.value.toast)
        assertEquals(d, again.state.value.draft)
    }

    @Test fun twoRestoredLongFieldsCanBeRepairedInEitherOrder() = runTest(dispatcher) {
        val legacy = SpaceDraft(address = "a".repeat(1001), rules = "b".repeat(MAX_SPACE_RULES + 1))
        listOf(listOf("address", "rules"), listOf("rules", "address")).forEach { order ->
            val vm = restoredVm(legacy)
            order.forEach { f -> vm.editDraft { if (f == "address") it.copy(address = "시흥시") else it.copy(rules = "수칙") } }
            assertEquals("시흥시", vm.state.value.draft.address); assertEquals("수칙", vm.state.value.draft.rules)
            assertNull(vm.state.value.draftError)
        }
    }

    @Test fun eachNumericFieldIsGatedIndependently() = runTest(dispatcher) {
        val vm = ProviderViewModel(FakeProviderRepository(0)); advanceUntilIdle()
        vm.open(ProviderScreen.Register())
        vm.editDraft { it.copy(area = "40", capacity = "10", pricePerDay = "30000") }
        val long = "9".repeat(11)
        listOf<(SpaceDraft) -> SpaceDraft>({ it.copy(pricePerDay = long) }, { it.copy(area = long) }, { it.copy(capacity = long) }).forEach { edit ->
            vm.editDraft(edit)
            val d = vm.state.value.draft
            assertEquals(listOf("40", "10", "30000"), listOf(d.area, d.capacity, d.pricePerDay))
            assertEquals("숫자는 10자리까지 입력할 수 있어요", vm.state.value.draftError)
        }
    }

    @Test fun tenDigitOverflowIsStoppedByNextAndFinalSubmit() = runTest(dispatcher) {
        val spy = Spy()
        val vm = ProviderViewModel(spy); advanceUntilIdle()
        vm.open(ProviderScreen.Register(2))
        vm.editDraft { it.copy(pricePerDay = "9999999999", availableDates = listOf("2026-11-06")) }
        assertEquals("9999999999", vm.state.value.draft.pricePerDay)
        vm.nextStep()
        assertEquals(ProviderScreen.Register(2), vm.state.value.screen)
        assertEquals("기본 요금은 1일 10,000,000원까지 입력할 수 있어요", vm.state.value.draftError)
        vm.goToStep(4); vm.nextStep(); advanceUntilIdle()
        assertEquals(0, spy.submitCalls)
        assertTrue((vm.state.value.screen as ProviderScreen.Register).step < 4)
    }

    // region backend alignment (backend main e2d387c6): statuses, reject reason, decision refetch

    @Test fun statusesMapOneToOneToServerCodesAndUnknownCodesAreNotGuessed() {
        assertEquals(listOf("PENDING_REVIEW", "REVISION_REQUESTED", "ON_HOLD", "PUBLISHED", "PAUSED", "HIDDEN"), SpaceStatus.entries.map { it.serverCode })
        assertEquals(listOf("PENDING", "APPROVED", "REJECTED", "CANCELLED", "CLOSED"), RequestStatus.entries.map { it.serverCode })
        SpaceStatus.entries.forEach { assertEquals(it, SpaceStatus.fromServer(it.serverCode)) }
        RequestStatus.entries.forEach { assertEquals(it, RequestStatus.fromServer(it.serverCode)) }
        assertNull(SpaceStatus.fromServer("ARCHIVED")); assertNull(RequestStatus.fromServer("pending"))
        assertEquals(setOf(SpaceStatus.PendingReview, SpaceStatus.RevisionRequested, SpaceStatus.OnHold), SpaceStatus.entries.filter { it.inReview }.toSet())
    }

    @Test fun overlappingPendingRequestsAreClosedNotCancelled() {
        val all = listOf(r("a", "s1", 0, 2), r("b", "s1", 1, 3))
        assertEquals(RequestStatus.Closed, approve("a", all).single { it.id == "b" }.status)
    }

    @Test fun rejectReasonRuleMatchesTheServer() {
        assertEquals("거절 사유를 입력해 주세요", rejectReasonError("   "))
        assertNull(rejectReasonError("  " + "가".repeat(MAX_REJECT_REASON) + "  ")) // trimmed text is what counts
        assertEquals("거절 사유는 500자까지 쓸 수 있어요", rejectReasonError("가".repeat(MAX_REJECT_REASON + 1)))
    }

    @Test fun rejectWithoutAValidReasonKeepsTheDialogAndNeverCallsTheServer() = runTest(dispatcher) {
        val spy = Spy(); val vm = ProviderViewModel(spy); advanceUntilIdle()
        vm.open(ProviderScreen.Review("r2")); vm.askReject()
        vm.confirmReject()
        assertEquals("거절 사유를 입력해 주세요", vm.state.value.rejectError)
        vm.editRejectReason("가".repeat(MAX_REJECT_REASON))
        vm.editRejectReason("가".repeat(MAX_REJECT_REASON + 1)) // growth past the limit is refused
        assertEquals(MAX_REJECT_REASON, vm.state.value.rejectReason.length)
        assertEquals("거절 사유는 500자까지 쓸 수 있어요", vm.state.value.rejectError)
        vm.editRejectReason("   "); vm.confirmReject(); advanceUntilIdle()
        assertEquals(0, spy.rejectCalls)
        assertEquals(ProviderScreen.Review("r2", ReviewConfirm.Reject), vm.state.value.screen)
    }

    @Test fun reasonEditsAreIgnoredOutsideTheRejectDialog() = runTest(dispatcher) {
        val vm = ProviderViewModel(Spy()); advanceUntilIdle()
        vm.open(ProviderScreen.Review("r2")); vm.editRejectReason("x")
        vm.askApprove(); vm.editRejectReason("y")
        assertEquals("", vm.state.value.rejectReason)
    }

    @Test fun aFailedRejectKeepsTheReasonForTheRetry() = runTest(dispatcher) {
        val spy = Spy().apply { rejectError = IllegalStateException("network") }
        val vm = ProviderViewModel(spy); advanceUntilIdle()
        vm.open(ProviderScreen.Review("r2")); vm.askReject(); vm.editRejectReason("일정이 맞지 않아요"); vm.confirmReject(); advanceUntilIdle()
        assertEquals("처리하지 못했어요. 다시 시도해 주세요", vm.state.value.toast)
        assertEquals(RequestStatus.Pending, vm.state.value.requests.single { it.id == "r2" }.status)
        vm.askReject()
        assertEquals("일정이 맞지 않아요", vm.state.value.rejectReason)
        spy.rejectError = null; vm.confirmReject(); advanceUntilIdle()
        assertEquals(RequestStatus.Rejected, vm.state.value.requests.single { it.id == "r2" }.status)
    }

    @Test fun anotherReviewStartsWithAnEmptyReason() = runTest(dispatcher) {
        val spy = Spy().apply { rejectError = IllegalStateException("network") }
        val vm = ProviderViewModel(spy); advanceUntilIdle()
        vm.selectTab(ProviderTab.Requests)
        vm.open(ProviderScreen.Review("r2")); vm.askReject(); vm.editRejectReason("r2 사유"); vm.confirmReject(); advanceUntilIdle()
        vm.back(); vm.open(ProviderScreen.Review("r3")); vm.askReject()
        assertEquals("", vm.state.value.rejectReason)
    }

    @Test fun approvalRefetchesSoClosedSiblingsAndCountsComeFromTheServerList() = runTest(dispatcher) {
        val spy = Spy(); val vm = ProviderViewModel(spy); advanceUntilIdle()
        vm.selectTab(ProviderTab.Requests); vm.open(ProviderScreen.Review("r1")); vm.askApprove(); vm.confirmApprove(); advanceUntilIdle()
        val s = vm.state.value
        assertEquals(RequestStatus.Approved, s.requests.single { it.id == "r1" }.status)
        assertEquals(setOf(RequestStatus.Closed), s.requests.filter { it.id != "r1" }.map { it.status }.toSet())
        assertEquals(0, s.pendingCount)
        assertEquals("승인했어요. 겹치는 신청은 자동 마감됐어요", s.toast)
    }

    @Test fun whenTheRefetchFailsTheDecisionIsStillShownAndTheToastSaysTheListIsStale() = runTest(dispatcher) {
        val inner = FakeProviderRepository(0)
        var fail = false; var approves = 0
        val repo = object : ProviderRepository by inner {
            override suspend fun requests() = if (fail) error("offline") else inner.requests()
            override suspend fun approve(id: String) = inner.approve(id).also { approves++; fail = true }
        }
        val vm = ProviderViewModel(repo); advanceUntilIdle()
        vm.selectTab(ProviderTab.Requests); vm.open(ProviderScreen.Review("r1")); vm.askApprove(); vm.confirmApprove(); advanceUntilIdle()
        val s = vm.state.value
        assertFalse(s.submitting)
        assertEquals(RequestStatus.Approved, s.requests.single { it.id == "r1" }.status)
        assertEquals("목록을 새로 불러오지 못했어요", s.toast)
        assertEquals(listOf(ProviderScreen.Requests()), s.stack)
        // Recoverable: the list is marked stale (the UI shows a retry) instead of silently keeping closed rows pending.
        assertTrue(s.requestsStale)
        assertEquals(RequestStatus.Pending, s.requests.single { it.id == "r2" }.status) // closed on the server, not known here yet
        vm.toastShown(); vm.open(ProviderScreen.Review("r2")) // a stale sibling can still be opened...
        fail = false; vm.retryRequests(); advanceUntilIdle() // ...the retry only reads, fixes the list and drops that review
        val t = vm.state.value
        assertFalse(t.requestsStale)
        assertEquals(setOf(RequestStatus.Closed), t.requests.filter { it.id != "r1" }.map { it.status }.toSet())
        assertEquals(0, t.pendingCount)
        assertEquals(listOf(ProviderScreen.Requests()), t.stack)
        assertEquals("이미 처리된 신청이에요", t.toast)
        assertEquals(1, approves) // the decision itself is never sent again
    }

    @Test fun aCancelledRefreshOfOneDecisionCannotUnlockALaterDecision() = runTest(dispatcher) {
        val inner = FakeProviderRepository(0).apply { requests = requests + r("x", "s2", 0, 0) }
        val refreshGate = CompletableDeferred<Unit>(); val rejectGate = CompletableDeferred<Unit>()
        var cancelNextRead = false; var rejects = 0
        val repo = object : ProviderRepository by inner {
            override suspend fun requests(): List<SpaceRequest> {
                if (cancelNextRead) { cancelNextRead = false; refreshGate.await(); throw CancellationException("refresh timed out") }
                return inner.requests()
            }
            override suspend fun reject(id: String, reason: String): SpaceRequest { rejects++; rejectGate.await(); return inner.reject(id, reason) }
        }
        val vm = ProviderViewModel(repo); advanceUntilIdle()
        vm.selectTab(ProviderTab.Requests)
        cancelNextRead = true
        vm.open(ProviderScreen.Review("r1")); vm.askApprove(); vm.confirmApprove(); advanceUntilIdle() // A decided; its refresh waits
        vm.open(ProviderScreen.Review("x")); vm.askReject(); vm.editRejectReason("일정이 맞지 않아요"); vm.confirmReject(); advanceUntilIdle()
        assertTrue(vm.state.value.submitting) // B in flight
        refreshGate.complete(Unit); advanceUntilIdle() // A's refresh is cancelled while B still runs
        assertTrue(vm.state.value.submitting)
        vm.askReject(); vm.confirmReject(); assertTrue(vm.back()) // all refused while B holds the lock
        assertEquals(ProviderScreen.Review("x"), vm.state.value.screen)
        rejectGate.complete(Unit); advanceUntilIdle()
        assertEquals(1, rejects)
        assertFalse(vm.state.value.submitting)
        assertEquals(RequestStatus.Rejected, vm.state.value.requests.single { it.id == "x" }.status)
    }

    /** requests() captures the list at call time; only the first call after [gate] is set waits, like one slow response. */
    private class GatedReads(val inner: FakeProviderRepository) : ProviderRepository by inner {
        var gate: CompletableDeferred<Unit>? = null
        var failAfterGate = false
        override suspend fun requests(): List<SpaceRequest> {
            val snap = inner.requests
            gate?.let { g -> gate = null; g.await(); if (failAfterGate) error("offline") }
            return snap
        }
    }

    private fun GatedReads.decideXElsewhere() { inner.requests = inner.requests.map { if (it.id == "x") it.copy(status = RequestStatus.Approved) else it } }

    @Test fun anOlderDecisionRefreshCannotOverwriteANewerLoad() = runTest(dispatcher) {
        val repo = GatedReads(FakeProviderRepository(0).apply { requests = requests + r("x", "s2", 0, 0) })
        val vm = ProviderViewModel(repo); advanceUntilIdle()
        val slow = CompletableDeferred<Unit>().also { repo.gate = it }
        vm.selectTab(ProviderTab.Requests); vm.open(ProviderScreen.Review("r1")); vm.askApprove(); vm.confirmApprove(); advanceUntilIdle()
        repo.decideXElsewhere() // no local mutation in between
        vm.load(); advanceUntilIdle()
        assertEquals(RequestStatus.Approved, vm.state.value.requests.single { it.id == "x" }.status)
        slow.complete(Unit); advanceUntilIdle() // the refresh that captured x as pending lands last
        assertEquals(RequestStatus.Approved, vm.state.value.requests.single { it.id == "x" }.status)
        assertEquals(0, vm.state.value.pendingCount)
    }

    @Test fun anOlderLoadCannotOverwriteANewerRetry() = runTest(dispatcher) {
        val repo = GatedReads(FakeProviderRepository(0).apply { requests = requests + r("x", "s2", 0, 0) })
        val vm = ProviderViewModel(repo); advanceUntilIdle()
        val slow = CompletableDeferred<Unit>().also { repo.gate = it }
        vm.load(); runCurrent() // holds the list with x pending
        repo.decideXElsewhere()
        vm.retryRequests(); advanceUntilIdle()
        assertEquals(RequestStatus.Approved, vm.state.value.requests.single { it.id == "x" }.status)
        slow.complete(Unit); advanceUntilIdle()
        assertEquals(RequestStatus.Approved, vm.state.value.requests.single { it.id == "x" }.status)
        assertFalse(vm.state.value.loading)
    }

    @Test fun anOutdatedRefreshFailureDoesNotMarkANewerListStale() = runTest(dispatcher) {
        val repo = GatedReads(FakeProviderRepository(0)).apply { failAfterGate = true }
        val vm = ProviderViewModel(repo); advanceUntilIdle()
        val slow = CompletableDeferred<Unit>().also { repo.gate = it }
        vm.selectTab(ProviderTab.Requests); vm.open(ProviderScreen.Review("r1")); vm.askApprove(); vm.confirmApprove(); advanceUntilIdle()
        vm.load(); advanceUntilIdle(); vm.toastShown()
        slow.complete(Unit); advanceUntilIdle() // the older refresh fails after the newer load succeeded
        assertFalse(vm.state.value.requestsStale)
        assertNull(vm.state.value.toast)
    }

    @Test fun anOlderLoadFailureCannotHideANewerSuccessfulRead() = runTest(dispatcher) {
        val repo = GatedReads(FakeProviderRepository(0).apply { requests = requests + r("x", "s2", 0, 0) }).apply { failAfterGate = true }
        val vm = ProviderViewModel(repo); advanceUntilIdle()
        val slow = CompletableDeferred<Unit>().also { repo.gate = it }
        vm.load(); runCurrent() // spaces read, requests read held
        repo.decideXElsewhere()
        vm.retryRequests(); advanceUntilIdle()
        slow.complete(Unit); advanceUntilIdle() // the older request read fails after the newer one was applied
        val s = vm.state.value
        assertNull(s.error)
        assertFalse(s.loading)
        assertEquals(RequestStatus.Approved, s.requests.single { it.id == "x" }.status)
    }

    @Test fun aCurrentLoadFailureStillShowsTheError() = runTest(dispatcher) {
        val repo = GatedReads(FakeProviderRepository(0)).apply { failAfterGate = true }
        val vm = ProviderViewModel(repo); advanceUntilIdle()
        repo.gate = CompletableDeferred<Unit>().apply { complete(Unit) }
        vm.load(); advanceUntilIdle()
        assertEquals("내 공간을 불러오지 못했어요", vm.state.value.error)
    }

    @Test fun aCancelledRefreshWithNoLaterDecisionStillOffersTheRetry() = runTest(dispatcher) {
        val inner = FakeProviderRepository(0)
        var cancelNextRead = false; var approves = 0
        val repo = object : ProviderRepository by inner {
            override suspend fun requests(): List<SpaceRequest> {
                if (cancelNextRead) { cancelNextRead = false; throw CancellationException("refresh timed out") }
                return inner.requests()
            }
            override suspend fun approve(id: String) = inner.approve(id).also { approves++ }
        }
        val vm = ProviderViewModel(repo); advanceUntilIdle()
        vm.selectTab(ProviderTab.Requests); cancelNextRead = true
        vm.open(ProviderScreen.Review("r1")); vm.askApprove(); vm.confirmApprove(); advanceUntilIdle()
        val s = vm.state.value
        assertTrue(s.requestsStale) // r2/r3 are closed on the server but still pending here
        assertEquals("승인했어요. 겹치는 신청은 자동 마감됐어요", s.toast) // a cancellation is not reported as a failure
        assertFalse(s.submitting)
        vm.retryRequests(); advanceUntilIdle()
        assertFalse(vm.state.value.requestsStale)
        assertEquals(0, vm.state.value.pendingCount)
        assertEquals(1, approves)
    }

    @Test fun replacingPaddingWithTextCannotGrowPastTheTrimmedLimit() = runTest(dispatcher) {
        val vm = ProviderViewModel(Spy()); advanceUntilIdle()
        vm.open(ProviderScreen.Review("r2")); vm.askReject()
        val padded = " " + "가".repeat(MAX_REJECT_REASON) + " "
        vm.editRejectReason(padded)
        vm.editRejectReason("가" + "가".repeat(MAX_REJECT_REASON) + " ") // same raw length, 501 trimmed
        assertEquals(padded, vm.state.value.rejectReason)
        assertEquals("거절 사유는 500자까지 쓸 수 있어요", vm.state.value.rejectError)
    }

    @Test fun aRefusedDecisionReadsTheListAgain() = runTest(dispatcher) {
        val repo = FakeProviderRepository(0)
        val vm = ProviderViewModel(repo); advanceUntilIdle()
        vm.selectTab(ProviderTab.Requests); vm.open(ProviderScreen.Review("r1"))
        repo.requests = repo.requests.map { if (it.id == "r1") it.copy(status = RequestStatus.Closed) else it } // closed elsewhere
        vm.askApprove(); vm.confirmApprove(); advanceUntilIdle()
        assertEquals("이미 처리된 신청이에요", vm.state.value.toast)
        assertEquals(RequestStatus.Closed, vm.state.value.requests.single { it.id == "r1" }.status)
        assertEquals(listOf(ProviderScreen.Requests()), vm.state.value.stack)
    }

    @Test fun aReasonWithSurroundingSpacesIsAcceptedUpToTheTrimmedLimit() = runTest(dispatcher) {
        val spy = Spy(); val vm = ProviderViewModel(spy); advanceUntilIdle()
        vm.open(ProviderScreen.Review("r2")); vm.askReject()
        val padded = "  " + "가".repeat(MAX_REJECT_REASON) + "  "
        vm.editRejectReason(padded)
        assertEquals(padded, vm.state.value.rejectReason); assertNull(vm.state.value.rejectError)
        vm.confirmReject(); advanceUntilIdle()
        assertEquals("가".repeat(MAX_REJECT_REASON), spy.lastRejectReason)
    }

    @Test fun aSlowRefreshAfterOneDecisionCannotOverwriteALaterDecision() = runTest(dispatcher) {
        val inner = FakeProviderRepository(0).apply { requests = requests + r("x", "s2", 0, 0) } // other space: not closed by r1
        var gate: CompletableDeferred<Unit>? = null
        val repo = object : ProviderRepository by inner {
            // Captures the list at call time; only the first gated call waits, like a slow response.
            override suspend fun requests(): List<SpaceRequest> { val snap = inner.requests; gate?.let { g -> gate = null; g.await() }; return snap }
        }
        val vm = ProviderViewModel(repo); advanceUntilIdle()
        val first = CompletableDeferred<Unit>().also { gate = it }
        vm.selectTab(ProviderTab.Requests); vm.open(ProviderScreen.Review("r1")); vm.askApprove(); vm.confirmApprove(); advanceUntilIdle()
        vm.open(ProviderScreen.Review("x")); vm.askReject(); vm.editRejectReason("일정이 맞지 않아요"); vm.confirmReject(); advanceUntilIdle()
        first.complete(Unit); advanceUntilIdle() // the stale refresh (x still pending) lands last
        assertEquals(RequestStatus.Rejected, vm.state.value.requests.single { it.id == "x" }.status)
        assertEquals(RequestStatus.Approved, vm.state.value.requests.single { it.id == "r1" }.status)
    }

    @Test fun aReviewOfARequestDecidedElsewhereIsDroppedOnReload() = runTest(dispatcher) {
        val repo = FakeProviderRepository(0)
        val vm = ProviderViewModel(repo); advanceUntilIdle()
        vm.selectTab(ProviderTab.Requests); vm.open(ProviderScreen.Review("r1"))
        repo.requests = repo.requests.map { if (it.id == "r1") it.copy(status = RequestStatus.Approved) else it }
        vm.load(); advanceUntilIdle()
        assertEquals(listOf(ProviderScreen.Requests()), vm.state.value.stack)
        assertEquals("이미 처리된 신청이에요", vm.state.value.toast)
    }

    @Test fun aFilterSavedByAnOlderBuildFallsBackToPending() = runTest(dispatcher) {
        val handle = SavedStateHandle(mapOf("provider_root_tab" to ProviderTab.Requests.name, "provider_requests_filter" to "AutoCancelled"))
        assertEquals(ProviderScreen.Requests(RequestStatus.Pending), ProviderViewModel(FakeProviderRepository(0), handle).state.value.screen)
    }

    @Test fun rejectedAndCancelledTabsCanBeSelected() = runTest(dispatcher) {
        val vm = ProviderViewModel(Spy()); advanceUntilIdle()
        vm.selectTab(ProviderTab.Requests); vm.selectRequestTab(RequestStatus.Rejected)
        assertEquals(ProviderScreen.Requests(RequestStatus.Rejected), vm.state.value.screen)
        vm.selectRequestTab(RequestStatus.Cancelled)
        assertEquals(ProviderScreen.Requests(RequestStatus.Cancelled), vm.state.value.screen)
    }

    @Test fun approvedAndClosedRequestsCanBeOpenedAndStayOpenOnReload() = runTest(dispatcher) {
        val inner = FakeProviderRepository(0).apply {
            requests = listOf(
                r("a1", "s1", 0, 1).copy(status = RequestStatus.Approved, plan = null),
                r("c1", "s1", 2, 3).copy(status = RequestStatus.Closed, plan = null),
            )
        }
        val repo = object : ProviderRepository by inner {
            override suspend fun request(id: String): SpaceRequest = inner.request(id).copy(
                plan = "상세 계획 $id",
                headcount = 12,
                activityType = "WORKSHOP",
                listDailyPrice = 50_000,
                listTotalPrice = 100_000,
            )
        }
        val vm = ProviderViewModel(repo); advanceUntilIdle()
        vm.selectTab(ProviderTab.Requests)
        vm.selectRequestTab(RequestStatus.Approved)
        vm.open(ProviderScreen.Review("a1")); advanceUntilIdle()
        assertEquals(ProviderScreen.Review("a1"), vm.state.value.screen)
        val approved = vm.state.value.requests.single { it.id == "a1" }
        assertEquals("상세 계획 a1", approved.plan)
        assertEquals(12, approved.headcount)
        assertEquals("WORKSHOP", approved.activityType)
        assertEquals(50_000, approved.listDailyPrice)
        vm.load(); advanceUntilIdle()
        assertEquals(ProviderScreen.Review("a1"), vm.state.value.screen)
        vm.back()
        vm.selectRequestTab(RequestStatus.Closed)
        vm.open(ProviderScreen.Review("c1")); advanceUntilIdle()
        assertEquals(ProviderScreen.Review("c1"), vm.state.value.screen)
        assertEquals("상세 계획 c1", vm.state.value.reviewPlan)
    }

    // endregion
}
