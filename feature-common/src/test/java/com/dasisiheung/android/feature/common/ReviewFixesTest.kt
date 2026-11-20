package com.dasisiheung.android.feature.common

import androidx.lifecycle.SavedStateHandle
import com.dasisiheung.android.core.data.common.FixtureAuthenticatedSession
import com.dasisiheung.android.core.data.common.AccountRole
import com.dasisiheung.android.core.data.common.AccountRepository
import com.dasisiheung.android.core.data.common.FakeNotificationSettingsRepository
import com.dasisiheung.android.core.data.common.NotificationSettings
import com.dasisiheung.android.core.data.common.PendingAccountRepository
import com.dasisiheung.android.core.data.common.PendingAuthenticatedSession
import com.dasisiheung.android.core.data.common.PendingNotificationSettingsRepository
import com.dasisiheung.android.core.data.common.PendingSupportRepository
import com.dasisiheung.android.core.data.common.ReportReason
import com.dasisiheung.android.core.data.common.ReportTarget
import com.dasisiheung.android.core.data.common.SupportRepository
import kotlinx.coroutines.CancellationException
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

/** Codex review of the common integration: F1 (legal text), F2 (notification writes), F3 (phone code) and observations. */
@OptIn(ExperimentalCoroutinesApi::class)
class ReviewFixesTest {
    private val dispatcher = StandardTestDispatcher()
    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private val pendingAccount = PendingAccountRepository(PendingAuthenticatedSession())

    // ── F1 ──────────────────────────────────────────────────────────────────────────────────────
    @Test fun legalDocumentsCarryApprovedSectionsAndMakeNoArbitraryDayRetentionPromise() {
        val dayPromise = Regex("[0-9]+\\s*일")
        for (doc in CommonDoc.entries) {
            assertTrue("${doc.title} should have in-app sections", doc.sections.isNotEmpty())
            for ((heading, body) in doc.sections) {
                assertTrue(heading.isNotBlank())
                assertTrue(body.isNotBlank())
                assertFalse("${doc.title} $heading must not promise arbitrary day count", dayPromise.containsMatchIn(body))
            }
        }
        assertTrue(DOCUMENT_UNAVAILABLE_NOTICE.contains("승인"))
        assertFalse(DOCUMENT_UNAVAILABLE_NOTICE.contains("시행일"))
    }

    @Test fun withdrawalCopyMakesNoRetentionPromise() {
        val promise = Regex("[0-9]+\\s*일")
        assertFalse(WITHDRAW_ROW_SUBTITLE, promise.containsMatchIn(WITHDRAW_ROW_SUBTITLE))
        assertFalse(WITHDRAW_CONFIRM_MESSAGE, promise.containsMatchIn(WITHDRAW_CONFIRM_MESSAGE))
        assertTrue(WITHDRAW_CONFIRM_MESSAGE.contains("확정된 예약")) // the real rule stays
    }

    // ── F2 ──────────────────────────────────────────────────────────────────────────────────────
    @Test fun pendingNotificationWriteKeepsTheOldValueAndReportsAnError() = runTest(dispatcher) {
        val repo = PendingNotificationSettingsRepository()
        val message = applyNotificationUpdate(repo) { it.copy(push = false) }
        assertEquals(NOTIFICATION_SAVE_FAILED, message)
        assertEquals(NotificationSettings(), repo.settings.value)
    }

    @Test fun successfulNotificationWriteHasNoError() = runTest(dispatcher) {
        val repo = FakeNotificationSettingsRepository()
        assertNull(applyNotificationUpdate(repo) { it.copy(push = false) })
        assertFalse(repo.settings.value.push)
    }

    @Test fun notificationWriteCancellationIsNotAnError() = runTest(dispatcher) {
        val cancelling = object : com.dasisiheung.android.core.data.common.NotificationSettingsRepository {
            override val settings = PendingNotificationSettingsRepository().settings
            override suspend fun update(settings: NotificationSettings) = throw CancellationException("cancelled")
        }
        try { applyNotificationUpdate(cancelling) { it }; org.junit.Assert.fail("must rethrow") } catch (_: CancellationException) { }
    }

    @Test fun dndViewModelShowsTheErrorThenClearsItAndKeepsTheValue() = runTest(dispatcher) {
        val repo = PendingNotificationSettingsRepository()
        val vm = DndViewModel(repo)
        vm.update { it.copy(dndEnabled = false) }
        advanceUntilIdle()
        assertEquals(NOTIFICATION_SAVE_FAILED, vm.message.value)
        assertTrue(vm.settings.value.dndEnabled)
        vm.consumeMessage()
        assertNull(vm.message.value)
    }

    // ── F3 ──────────────────────────────────────────────────────────────────────────────────────
    private fun phoneVm(repo: AccountRepository = pendingAccount) = PhoneChangeViewModel(repo).also { it.onPhone("01012345678") }

    @Test fun pendingPhoneCodeRequestIsNeverReportedAsSent() = runTest(dispatcher) {
        val vm = phoneVm()
        var sent = 0
        vm.requestCode { sent++ }
        advanceUntilIdle()
        assertEquals(0, sent)
        assertFalse(vm.state.value.codeSent); assertFalse(vm.state.value.busy)
        assertNotNull(vm.state.value.error)
        assertFalse(vm.state.value.canSubmit)
    }

    @Test fun anOrdinaryFailureKeepsThePreviousRequestState() = runTest(dispatcher) {
        var fail = false
        val flaky = object : AccountRepository by pendingAccount {
            override suspend fun requestPhoneCode(phone: String) { if (fail) throw java.io.IOException("down") }
        }
        val vm = phoneVm(flaky)
        val results = mutableListOf<Boolean>()
        vm.requestCode { results += it }; advanceUntilIdle()
        assertEquals(listOf(false), results); assertTrue(vm.state.value.codeSent)
        fail = true
        vm.requestCode { results += it }; advanceUntilIdle()
        assertEquals(listOf(false), results) // the failed resend is not announced
        assertTrue(vm.state.value.codeSent) // the earlier code is still the valid one
        assertNotNull(vm.state.value.error); assertFalse(vm.state.value.busy)
    }

    @Test fun cancellationDuringTheRequestClearsBusyAndNeverCallsOnSent() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        val slow = object : AccountRepository by pendingAccount {
            override suspend fun requestPhoneCode(phone: String) = gate.await()
        }
        val vm = phoneVm(slow)
        var sent = 0
        val job = vm.requestCode { sent++ }
        runCurrent()
        assertTrue(vm.state.value.busy)
        job.cancel(); advanceUntilIdle()
        assertEquals(0, sent); assertFalse(vm.state.value.busy); assertFalse(vm.state.value.codeSent)
    }

    @Test fun successThenResendReportsEachOnceAndMarksResend() = runTest(dispatcher) {
        var calls = 0
        val ok = object : AccountRepository by pendingAccount {
            override suspend fun requestPhoneCode(phone: String) { calls++ }
        }
        val vm = phoneVm(ok)
        val results = mutableListOf<Boolean>()
        vm.requestCode { results += it }; advanceUntilIdle()
        vm.requestCode { results += it }; advanceUntilIdle()
        assertEquals(listOf(false, true), results); assertEquals(2, calls)
        assertTrue(vm.state.value.codeSent); assertNull(vm.state.value.error)
    }

    // ── observations: profile write, empty report reasons, cancellation ─────────────────────────
    @Test fun profileSaveFailureCallsOnFailedAndNotOnSaved() = runTest(dispatcher) {
        val vm = ProfileViewModel(pendingAccount)
        var saved = 0; var failed = 0
        vm.save("닉", "소개", { saved++ }, { failed++ }); advanceUntilIdle()
        assertEquals(0, saved); assertEquals(1, failed); assertFalse(vm.busy.value)
    }

    @Test fun profileSaveCancellationReportsNothingAndClearsBusy() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        val slow = object : AccountRepository by pendingAccount {
            override suspend fun updateProfile(nickname: String, intro: String) = gate.await()
        }
        val vm = ProfileViewModel(slow)
        var saved = 0; var failed = 0
        val job = vm.save("닉", "소개", { saved++ }, { failed++ }); runCurrent()
        job!!.cancel(); advanceUntilIdle()
        assertEquals(0, saved); assertEquals(0, failed); assertFalse(vm.busy.value)
    }

    @Test fun reportWithoutAnyReasonIsRejectedBeforeTheRepositoryIsCalled() = runTest(dispatcher) {
        var reported = 0
        val support = object : SupportRepository by PendingSupportRepository() {
            override suspend fun report(target: ReportTarget, reason: String, detail: String) { reported++ }
        }
        val vm = ReportViewModel(support, SavedStateHandle())
        vm.onDetail("내용")
        assertFalse(vm.state.value.canSubmit)
        vm.submit(); advanceUntilIdle()
        assertEquals(0, reported); assertEquals(ReportPhase.Failed, vm.state.value.phase)
    }

    @Test fun reportUsesTheSelectedReasonNotIndexZero() = runTest(dispatcher) {
        val sent = mutableListOf<String>()
        val support = object : SupportRepository by PendingSupportRepository() {
            override fun reportReasons(kind: String) = listOf(ReportReason("a", ""), ReportReason("b", ""))
            override suspend fun report(target: ReportTarget, reason: String, detail: String) { sent += reason }
        }
        val vm = ReportViewModel(support, SavedStateHandle())
        vm.selectReason(1); vm.onDetail("내용")
        assertTrue(vm.state.value.canSubmit)
        vm.submit(); advanceUntilIdle()
        assertEquals(listOf("b"), sent); assertEquals(ReportPhase.Done, vm.state.value.phase)
    }

    @Test fun inquiryCancellationDoesNotReportFailure() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        val slow = object : SupportRepository by PendingSupportRepository() {
            override suspend fun createInquiry(type: String, content: String, photoUris: List<String>): com.dasisiheung.android.core.data.common.InquiryReceipt {
                gate.await()
                return com.dasisiheung.android.core.data.common.InquiryReceipt(12, 1, 1)
            }
        }
        val vm = InquiryViewModel(slow, SavedStateHandle(), FixtureAuthenticatedSession(AccountRole.CREATOR))
        var ok = 0; var bad = 0
        val job = vm.send("계정", "내용", emptyList(), { ok++ }, { bad++ }); runCurrent()
        job.cancel(); advanceUntilIdle()
        assertEquals(0, ok); assertEquals(0, bad); assertFalse(vm.busy.value)
    }

    @Test fun inquiryWithoutServerApiSaysNotReadyInsteadOfRetry() = runTest(dispatcher) {
        val vm = InquiryViewModel(PendingSupportRepository(), SavedStateHandle(), FixtureAuthenticatedSession(AccountRole.CREATOR))
        var message: String? = null; var ok = 0
        vm.send("계정", "내용", emptyList(), { ok++ }, { message = it }); advanceUntilIdle()
        assertEquals(0, ok)
        assertEquals("1:1 문의는 아직 준비 중이라 보낼 수 없어요. 자주 묻는 질문을 먼저 확인해 주세요", message)
    }
}
