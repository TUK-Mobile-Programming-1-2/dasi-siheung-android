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
        override suspend fun approve(id: String): List<SpaceRequest> { approveCalls++; gate?.await(); return inner.approve(id) }
        override suspend fun reject(id: String): List<SpaceRequest> { rejectCalls++; gate?.await(); return inner.reject(id) }
        override suspend fun submit(draft: SpaceDraft): List<Space> {
            submitCalls++; gate?.await(); submitError?.let { throw it }; return inner.submit(draft)
        }
    }

    private fun validDraft() = SpaceDraft("정왕 팝업", "시흥시 정왕동 1", "40", "10", mapOf(Equip.Included to "Wi-Fi"), "30000", "2026.11.01 ~ 11.30", true, attachmentFixture(AttachmentKind.Proof), listOf(attachmentFixture(AttachmentKind.Photo)))

    @Test fun overlapClassificationMatchesFigmaFixture() {
        val repo = FakeProviderRepository()
        val conflicts = conflictsOf(repo.requests.first { it.id == "r1" }, repo.requests).toMap().mapKeys { it.key.id }
        assertEquals(mapOf("r2" to Overlap.Partial, "r3" to Overlap.Full), conflicts)
    }

    @Test fun approveConfirmsTargetAndAutoCancelsOverlappingPendingOnly() {
        val all = listOf(r("a", "s1", 0, 2), r("b", "s1", 2, 4), r("c", "s1", 3, 5), r("d", "s2", 0, 2))
        val status = approve("a", all).associate { it.id to it.status }
        assertEquals(RequestStatus.Confirmed, status["a"])
        assertEquals(RequestStatus.AutoCancelled, status["b"]) // touches on the end day
        assertEquals(RequestStatus.Pending, status["c"])
        assertEquals(RequestStatus.Pending, status["d"]) // other space
    }

    @Test fun approveIsBlockedByExistingConfirmedOverlapAndChangesNothing() {
        val all = listOf(r("a", "s1", 0, 2), r("b", "s1", 1, 1, RequestStatus.Confirmed), r("c", "s1", 2, 3))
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
        vm.confirmReject(); advanceUntilIdle()
        assertEquals(1, spy.rejectCalls)
        assertTrue(vm.state.value.requests.none { it.id == "r2" })
    }

    @Test fun blockedApprovalSurfacesMessageAndKeepsData() = runTest(dispatcher) {
        val fake = FakeProviderRepository(0).apply { requests = requests + r("x", "s1", 2, 2, RequestStatus.Confirmed) }
        val vm = ProviderViewModel(fake); advanceUntilIdle()
        vm.open(ProviderScreen.Review("r1")); vm.askApprove(); vm.confirmApprove(); advanceUntilIdle()
        val s = vm.state.value
        assertFalse(s.submitting)
        assertTrue(s.toast!!.contains("확정 예약"))
        assertEquals(3, s.pendingCount)
        assertEquals(ProviderScreen.Review("r1"), s.screen)
    }

    @Test fun registrationValidatesEachStepAndSubmitsSnapshotOnce() = runTest(dispatcher) {
        val spy = Spy().apply { gate = CompletableDeferred() }
        val vm = ProviderViewModel(spy, attachmentReader = fixtureAttachmentReader); advanceUntilIdle()
        vm.open(ProviderScreen.Register())
        vm.nextStep(); assertEquals("공간명을 입력해 주세요", vm.state.value.draftError)
        vm.editDraft { it.copy(name = "정왕 팝업", address = "시흥시 정왕동 1", area = "40", capacity = "10") }; vm.nextStep()
        vm.nextStep(); assertNotNull(vm.state.value.draftError) // equipment empty
        vm.editDraft { it.copy(equipment = mapOf(Equip.Included to "Wi-Fi")) }; vm.nextStep()
        vm.editDraft { it.copy(pricePerDay = "30000") }; vm.nextStep(); assertNotNull(vm.state.value.draftError) // period empty
        vm.editDraft { it.copy(period = "2026.11.01 ~ 11.30") }; vm.nextStep()
        vm.nextStep(); assertNotNull(vm.state.value.draftError) // proof missing
        vm.editDraft { it.copy(proof = attachmentFixture(AttachmentKind.Proof)) }; vm.nextStep()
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
        vm.askReject(); vm.confirmReject(); advanceUntilIdle()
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
        vm.selectTab(ProviderTab.Requests); vm.selectRequestTab(RequestStatus.Confirmed)
        vm.selectTab(ProviderTab.MySpace)
        vm.showPendingRequests()
        assertEquals(ProviderScreen.Requests(RequestStatus.Pending), vm.state.value.screen)
    }

    @Test fun pendingShortcutSwitchesTheVisibleFilterOnRequestsRootAndIsRefusedOffRoot() = runTest(dispatcher) {
        val vm = ProviderViewModel(Spy()); advanceUntilIdle()
        vm.selectTab(ProviderTab.Requests); vm.selectRequestTab(RequestStatus.Confirmed)
        vm.showPendingRequests()
        assertEquals(listOf(ProviderScreen.Requests(RequestStatus.Pending)), vm.state.value.stack)

        // Off-root: neither the screen nor the remembered filter changes.
        vm.selectRequestTab(RequestStatus.Confirmed); vm.open(ProviderScreen.Review("r1"))
        vm.showPendingRequests()
        assertEquals(ProviderScreen.Review("r1"), vm.state.value.screen)
        vm.back(); vm.selectTab(ProviderTab.MySpace); vm.selectTab(ProviderTab.Requests)
        assertEquals(ProviderScreen.Requests(RequestStatus.Confirmed), vm.state.value.screen)
    }

    @Test fun validationErrorStaysWithItsStepWhenNavigating() = runTest(dispatcher) {
        val vm = ProviderViewModel(Spy()); advanceUntilIdle()
        vm.open(ProviderScreen.Register())
        vm.editDraft { it.copy(name = "정왕 팝업", address = "시흥시 정왕동 1", area = "40", capacity = "10") }; vm.nextStep()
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
        vm.editDraft { validDraft().copy(equipment = emptyMap(), proof = null) } // steps 1 and 3 invalid
        vm.goToStep(ProviderViewModel.LAST_STEP) // jump past the per-step checks
        vm.nextStep(); advanceUntilIdle()
        assertEquals(0, spy.submitCalls)
        assertEquals(ProviderScreen.Register(1), vm.state.value.screen)
        assertEquals("비품을 한 항목 이상 입력해 주세요", vm.state.value.draftError)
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
        assertEquals(RequestStatus.Confirmed, vm.state.value.requests.first { it.id == "r1" }.status)
        repo.loadGate!!.complete(Unit); advanceUntilIdle()
        assertEquals(RequestStatus.Confirmed, vm.state.value.requests.first { it.id == "r1" }.status)
        assertFalse(vm.state.value.loading)
    }

    @Test fun registrationDraftAndStepSurviveRecreation() = runTest(dispatcher) {
        val handle = androidx.lifecycle.SavedStateHandle()
        val vm = ProviderViewModel(FakeProviderRepository(0), handle); advanceUntilIdle()
        vm.open(ProviderScreen.Register())
        vm.editDraft { it.copy(name = "배곧 창고", equipment = mapOf(Equip.Included to "의자")) }
        vm.goToStep(2); advanceUntilIdle()
        val restored = ProviderViewModel(FakeProviderRepository(0), handle).state.value // process death: same saved state
        assertEquals("배곧 창고", restored.draft.name); assertEquals("의자", restored.draft.equipment[Equip.Included])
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
        repo.requests = repo.requests.map { if (it.id == "r1") it.copy(status = RequestStatus.Confirmed) else it } // decided elsewhere
        vm.askReject(); vm.confirmReject(); advanceUntilIdle()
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
            { it.copy(address = huge) }, { it.copy(name = huge) }, { it.copy(period = huge) },
            { it.copy(equipment = mapOf(Equip.Included to huge)) },
        ).forEach { edit ->
            vm.editDraft(edit)
            assertEquals("시흥시 정왕동", vm.state.value.draft.address)
            assertTrue(vm.state.value.draft.let { d -> d.name.isEmpty() && d.period.isEmpty() && d.equipment.isEmpty() })
            assertNotNull(vm.state.value.draftError)
        }
        val ok = "가".repeat(ProviderViewModel.MAX_TEXT)
        vm.editDraft { it.copy(address = ok) }
        assertEquals(ok, vm.state.value.draft.address)
        assertNull(vm.state.value.draftError)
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
            name = "정왕 팝업", address = "a".repeat(1001), period = "b".repeat(1001), area = "1234567890123", capacity = "12",
            pricePerDay = "3".repeat(30_000), equipment = mapOf(Equip.Included to "의자", Equip.Extra to "c".repeat(5000)),
        ), "provider_register_step" to 2))
        val vm = restoredVm(SpaceDraft(), saved)
        val d = vm.state.value.draft
        assertEquals("a".repeat(1000), d.address); assertEquals("b".repeat(1000), d.period)
        assertEquals("c".repeat(1000), d.equipment[Equip.Extra]); assertEquals("의자", d.equipment[Equip.Included])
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
        val legacy = SpaceDraft(address = "a".repeat(1001), period = "b".repeat(1001))
        listOf(listOf("address", "period"), listOf("period", "address")).forEach { order ->
            val vm = restoredVm(legacy)
            order.forEach { f -> vm.editDraft { if (f == "address") it.copy(address = "시흥시") else it.copy(period = "2026.11") } }
            assertEquals("시흥시", vm.state.value.draft.address); assertEquals("2026.11", vm.state.value.draft.period)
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
        vm.editDraft { it.copy(pricePerDay = "9999999999", period = "2026.11") }
        assertEquals("9999999999", vm.state.value.draft.pricePerDay)
        vm.nextStep()
        assertEquals(ProviderScreen.Register(2), vm.state.value.screen)
        assertEquals("기본 요금을 숫자로 입력해 주세요", vm.state.value.draftError)
        vm.goToStep(4); vm.nextStep(); advanceUntilIdle()
        assertEquals(0, spy.submitCalls)
        assertTrue((vm.state.value.screen as ProviderScreen.Register).step < 4)
    }
}
