package com.dasisiheung.android.feature.auth

import androidx.lifecycle.SavedStateHandle
import com.dasisiheung.android.core.data.AuthRepository
import com.dasisiheung.android.core.data.AuthValidation
import com.dasisiheung.android.core.data.AuthResult
import com.dasisiheung.android.core.data.UserRole
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SignupViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val bootSession = OtpBootSession(1)

    private val realNow = OtpCountdown.now

    @Before fun setUp() {
        Dispatchers.setMain(dispatcher)
        OtpCountdown.now = { dispatcher.scheduler.currentTime } // virtual time stands in for elapsedRealtime
    }

    @After fun tearDown() {
        Dispatchers.resetMain()
        OtpCountdown.now = realNow
    }

    private class FakeAuth : AuthRepository {
        var signupCalls = 0; var lastSignup: List<Any>? = null
        var gate: CompletableDeferred<Unit>? = null; var error: Exception? = null
        var otpGate: CompletableDeferred<Unit>? = null
        override suspend fun requestOtp(phone: String): AuthResult { otpGate?.await(); return AuthResult.CodeSent }
        override suspend fun loginWithOtp(phone: String, code: String) = AuthResult.Unavailable
        override suspend fun loginWithId(id: String, password: String) = AuthResult.Unavailable
        override suspend fun signup(role: UserRole, phone: String, id: String, password: String): AuthResult {
            signupCalls++; lastSignup = listOf(role, phone, id, password); gate?.await(); error?.let { error = null; throw it }
            return AuthResult.Unavailable
        }
    }

    private fun SignupViewModel.toAccount() {
        toggleAll(); next()
        onPhone("01087654321"); sendCode()
    }

    @Test fun termsNeedEveryRequiredItemButNotTheOptionalOne() = runTest(dispatcher) {
        val vm = SignupViewModel(FakeAuth(), SavedStateHandle(), bootSession)
        vm.next(); assertEquals(SignupStep.Terms, vm.state.value.step)
        Term.entries.filter { it.required }.forEach(vm::toggle)
        assertTrue(vm.state.value.termsOk); assertFalse(vm.state.value.allAgreed)
        vm.toggleAll(); assertTrue(vm.state.value.allAgreed)
        vm.toggleAll(); assertTrue(vm.state.value.agreed.isEmpty()) // all on -> all off
        vm.toggleAll(); vm.next()
        assertEquals(SignupStep.Phone, vm.state.value.step)
    }

    @Test fun phoneStepNeedsAChallengeForThisNumberAndAnUnexpiredCode() = runTest(dispatcher) {
        val vm = SignupViewModel(FakeAuth(), SavedStateHandle(), bootSession)
        vm.toAccount(); runCurrent()
        vm.onCode("123456")
        vm.onPhone("01011112222") // changing the number drops the challenge
        assertNull(vm.state.value.challengePhone); assertFalse(vm.state.value.canVerify)
        vm.onPhone("01087654321"); vm.sendCode(); runCurrent(); vm.onCode("582914")
        advanceTimeBy(OTP_SECONDS * 1000L + 1); runCurrent()
        vm.verify(); assertEquals(SignupStep.Phone, vm.state.value.step) // expired
        vm.sendCode(); runCurrent(); vm.onCode("582914"); vm.verify()
        assertEquals(SignupStep.Account, vm.state.value.step)
        assertEquals("01087654321", vm.state.value.verifiedPhone)
    }

    @Test fun accountRulesGateSubmitAndPasswordIsKeptVerbatim() = runTest(dispatcher) {
        val auth = FakeAuth().apply { gate = CompletableDeferred() }
        val vm = SignupViewModel(auth, SavedStateHandle(), bootSession)
        vm.toAccount(); runCurrent(); vm.onCode("582914"); vm.verify()
        vm.onId(" creator_shg ")
        assertEquals("creator_shg", vm.state.value.id)
        vm.onPassword("creator_shg"); vm.onConfirm("creator_shg")
        assertFalse(vm.state.value.canSubmit) // no digit/symbol mix and equals ID
        val pw = " siheung2026! "
        vm.onPassword(pw); vm.onConfirm("different1!")
        assertFalse(vm.state.value.canSubmit) // mismatch
        vm.onConfirm(pw); assertTrue(vm.state.value.canSubmit)
        vm.submit(UserRole.PROVIDER); vm.submit(UserRole.PROVIDER); runCurrent(); vm.submit(UserRole.PROVIDER)
        auth.gate!!.complete(Unit); runCurrent()
        assertEquals(1, auth.signupCalls)
        assertEquals(listOf(UserRole.PROVIDER, "01087654321", "creator_shg", pw), auth.lastSignup)
        assertEquals(SignupStep.Done, vm.state.value.step) // labelled demo completion
    }

    @Test fun submitFailureStaysOnAccountWithAGenericError() = runTest(dispatcher) {
        val auth = FakeAuth().apply { error = java.io.IOException("socket detail") }
        val vm = SignupViewModel(auth, SavedStateHandle(), bootSession)
        vm.toAccount(); runCurrent(); vm.onCode("582914"); vm.verify()
        vm.onId("creator"); vm.onPassword("siheung2026!"); vm.onConfirm("siheung2026!")
        vm.submit(UserRole.CREATOR); runCurrent()
        val s = vm.state.value
        assertEquals(SignupStep.Account, s.step); assertFalse(s.submitting); assertEquals(GENERIC_ERROR, s.message)
    }

    @Test fun backWalksStepsAndExitsFromTheFirst() = runTest(dispatcher) {
        val vm = SignupViewModel(FakeAuth(), SavedStateHandle(), bootSession)
        vm.toAccount(); runCurrent(); vm.onCode("582914"); vm.verify()
        assertTrue(vm.back()); assertEquals(SignupStep.Phone, vm.state.value.step)
        assertTrue(vm.back()); assertEquals(SignupStep.Terms, vm.state.value.step)
        assertFalse(vm.back())
    }

    // ---- code-review.md regressions ----

    private fun SignupViewModel.readyToSubmit() {
        toAccount(); dispatcher.scheduler.runCurrent(); onCode("582914"); verify()
        onId("creator_shg"); onPassword("siheung2026!"); onConfirm("siheung2026!")
    }

    @Test fun submitAfterDoneIsRejected() = runTest(dispatcher) {
        val auth = FakeAuth()
        val vm = SignupViewModel(auth, SavedStateHandle(), bootSession)
        vm.readyToSubmit(); vm.submit(UserRole.CREATOR); runCurrent()
        assertEquals(SignupStep.Done, vm.state.value.step)
        vm.submit(UserRole.CREATOR); runCurrent()
        assertEquals(1, auth.signupCalls)
    }

    @Test fun changedPhoneDropsVerificationAndBlocksSubmit() = runTest(dispatcher) {
        val auth = FakeAuth()
        val vm = SignupViewModel(auth, SavedStateHandle(), bootSession)
        vm.readyToSubmit()
        vm.onPhone("01011112222")
        assertNull(vm.state.value.verifiedPhone)
        vm.onPhone("01087654321") // typing the old number back does not restore the verification
        assertNull(vm.state.value.verifiedPhone)
        vm.submit(UserRole.CREATOR); runCurrent()
        assertEquals(0, auth.signupCalls)
        assertEquals(SignupStep.Account, vm.state.value.step)
    }

    @Test fun revokedRequiredTermBlocksSubmit() = runTest(dispatcher) {
        val auth = FakeAuth()
        val vm = SignupViewModel(auth, SavedStateHandle(), bootSession)
        vm.readyToSubmit()
        vm.toggle(Term.Privacy)
        vm.submit(UserRole.CREATOR); runCurrent()
        assertEquals(0, auth.signupCalls)
        vm.toggle(Term.Marketing) // optional terms never gate submission
        vm.toggle(Term.Privacy); vm.submit(UserRole.CREATOR); runCurrent()
        assertEquals(1, auth.signupCalls)
    }

    @Test fun backToPhoneRequiresReverification() = runTest(dispatcher) {
        val vm = SignupViewModel(FakeAuth(), SavedStateHandle(), bootSession)
        vm.readyToSubmit()
        assertTrue(vm.back())
        val s = vm.state.value
        assertEquals(SignupStep.Phone, s.step)
        assertNull(s.challengePhone); assertNull(s.verifiedPhone)
        assertEquals("", s.code); assertEquals(0, s.remainingSec); assertFalse(s.canVerify)
        vm.onCode("582914"); vm.verify()
        assertEquals(SignupStep.Phone, vm.state.value.step) // no challenge, no verification
        vm.sendCode(); runCurrent(); vm.onCode("582914"); vm.verify()
        assertEquals(SignupStep.Account, vm.state.value.step)
        assertEquals("01087654321", vm.state.value.verifiedPhone)
    }

    @Test fun inFlightIdentityEditsAreIgnoredAndDoneClearsCredentials() = runTest(dispatcher) {
        val auth = FakeAuth().apply { gate = CompletableDeferred() }
        val vm = SignupViewModel(auth, SavedStateHandle(), bootSession)
        vm.readyToSubmit()
        vm.submit(UserRole.CREATOR); runCurrent()
        vm.onId("someone_else"); vm.onPassword("changed9!"); vm.onConfirm("changed9!")
        assertEquals("creator_shg", vm.state.value.id)
        assertEquals("siheung2026!", vm.state.value.password)
        auth.gate!!.complete(Unit); runCurrent()
        val s = vm.state.value
        assertEquals(SignupStep.Done, s.step)
        assertEquals("creator_shg", s.id)
        assertEquals("", s.password); assertEquals("", s.confirm)
        assertEquals(listOf(UserRole.CREATOR, "01087654321", "creator_shg", "siheung2026!"), auth.lastSignup)
    }

    // ---- auth-logic-review #5 / #6 / #8 / #9 ----

    @Test fun backFromPhoneToTermsClearsTheChallenge() = runTest(dispatcher) {
        val vm = SignupViewModel(FakeAuth(), SavedStateHandle(), bootSession)
        vm.toAccount(); runCurrent()
        assertEquals(OTP_SECONDS, vm.state.value.remainingSec)
        assertTrue(vm.back())
        val s = vm.state.value
        assertEquals(SignupStep.Terms, s.step)
        assertNull(s.challengePhone); assertEquals("", s.code); assertEquals(0, s.remainingSec)
        advanceTimeBy(5000); runCurrent()
        assertEquals(0, vm.state.value.remainingSec) // the countdown stopped with the challenge
    }

    @Test fun otpResultArrivingAfterLeavingPhoneIsIgnored() = runTest(dispatcher) {
        val auth = FakeAuth().apply { otpGate = CompletableDeferred() }
        val vm = SignupViewModel(auth, SavedStateHandle(), bootSession)
        vm.toAccount(); runCurrent()
        assertTrue(vm.back())
        auth.otpGate!!.complete(Unit); runCurrent()
        assertNull(vm.state.value.challengePhone); assertFalse(vm.state.value.sending)
        assertEquals(0, vm.state.value.remainingSec)
    }

    @Test fun countdownIsDerivedFromTheDeadlineNotCountedTicks() = runTest(dispatcher) {
        var clock = 0L
        OtpCountdown.now = { clock }
        val vm = SignupViewModel(FakeAuth(), SavedStateHandle(), bootSession)
        vm.toAccount(); runCurrent()
        assertEquals(180, vm.state.value.remainingSec)
        clock = 100_000L // 100 s passed while ticks were stalled (background / Doze)
        advanceTimeBy(1000); runCurrent()
        assertEquals(80, vm.state.value.remainingSec)
        clock = 181_000L
        advanceTimeBy(1000); runCurrent()
        assertEquals(0, vm.state.value.remainingSec)
        vm.onCode("582914"); assertFalse(vm.state.value.canVerify)
    }

    @Test fun restoreKeepsTheChallengeDeadlineOnThePhoneStep() = runTest(dispatcher) {
        val handle = SavedStateHandle()
        val first = SignupViewModel(FakeAuth(), handle, bootSession)
        first.toAccount(); runCurrent()
        advanceTimeBy(10_000); runCurrent()
        val restored = SignupViewModel(FakeAuth(), handle, bootSession) // new VM, same saved state
        val s = restored.state.value
        assertEquals(SignupStep.Phone, s.step)
        assertTrue(s.allAgreed); assertEquals("01087654321", s.phone)
        assertEquals("01087654321", s.challengePhone); assertEquals(170, s.remainingSec)
        restored.onCode("582914"); assertTrue(restored.state.value.canVerify)
    }

    @Test fun restorePastPhoneFallsBackToPhoneAndNeverPersistsSecrets() = runTest(dispatcher) {
        val handle = SavedStateHandle()
        val first = SignupViewModel(FakeAuth(), handle, bootSession)
        first.readyToSubmit()
        assertEquals(SignupStep.Account, first.state.value.step)
        val restored = SignupViewModel(FakeAuth(), handle, bootSession).state.value
        assertEquals(SignupStep.Phone, restored.step) // verification is not persisted
        assertEquals("creator_shg", restored.id); assertEquals("01087654321", restored.phone)
        assertNull(restored.verifiedPhone); assertNull(restored.challengePhone)
        assertEquals("", restored.password); assertEquals("", restored.confirm); assertEquals("", restored.code)
        val saved = handle.keys().map { handle.get<Any>(it) }
        assertTrue(saved.none { it == "siheung2026!" || it == "582914" })
        // Re-verifying is required before submit.
        val vm = SignupViewModel(FakeAuth(), handle, bootSession)
        vm.submit(UserRole.CREATOR); runCurrent()
        assertEquals(SignupStep.Phone, vm.state.value.step)
    }

    @Test fun backOnDoneIsLeftToTheCaller() = runTest(dispatcher) {
        val vm = SignupViewModel(FakeAuth(), SavedStateHandle(), bootSession)
        vm.readyToSubmit(); vm.submit(UserRole.CREATOR); runCurrent()
        assertEquals(SignupStep.Done, vm.state.value.step)
        assertFalse(vm.back()) // SignupRoute maps this to onFinished() on Done
    }

    @Test fun verifyChecksTheDeadlineEvenWhenTheTickerIsStalled() = runTest(dispatcher) {
        var clock = 0L
        OtpCountdown.now = { clock }
        val vm = SignupViewModel(FakeAuth(), SavedStateHandle(), bootSession)
        vm.toAccount(); runCurrent(); vm.onCode("582914")
        clock = 181_000L // real time passed, no tick ran yet
        assertTrue(vm.state.value.canVerify) // stale displayed value
        vm.verify()
        assertEquals(SignupStep.Phone, vm.state.value.step); assertEquals(0, vm.state.value.remainingSec)
    }

    @Test fun restoreDropsADeadlineFromBeforeAReboot() = runTest(dispatcher) {
        val handle = SavedStateHandle(mapOf("signup_step" to "Phone", "signup_phone" to "01087654321",
            "signup_challenge_deadline" to OtpCountdown.now() + (OTP_SECONDS + 60) * 1000L,
            "signup_challenge_boot" to bootSession.id))
        val s = SignupViewModel(FakeAuth(), handle, bootSession).state.value
        assertNull(s.challengePhone); assertEquals(0, s.remainingSec)
        assertNull(handle.get<Long>("signup_challenge_deadline"))
    }

    @Test fun rebootDropsExpiredChallengeEvenWhenUptimesOverlap() = runTest(dispatcher) {
        OtpCountdown.now = { dispatcher.scheduler.currentTime + 100_000L }
        val handle = SavedStateHandle(mapOf("signup_step" to "Phone", "signup_phone" to "01087654321",
            "signup_challenge_deadline" to 200_000L, "signup_challenge_boot" to 1))
        val vm = SignupViewModel(FakeAuth(), handle, OtpBootSession(2))
        assertNull(vm.state.value.challengePhone); assertEquals(0, vm.state.value.remainingSec)
        assertFalse(handle.contains("signup_challenge_deadline")); assertFalse(handle.contains("signup_challenge_boot"))
        vm.onCode("123456"); vm.verify()
        assertEquals(SignupStep.Phone, vm.state.value.step); assertNull(vm.state.value.verifiedPhone)
    }

    @Test fun missingOrUnavailableBootIdentityDropsRestoredChallenge() = runTest(dispatcher) {
        for ((savedBoot, currentBoot) in listOf(null to 1, 1 to null)) {
            val handle = SavedStateHandle(mapOf("signup_step" to "Phone", "signup_phone" to "01087654321",
                "signup_challenge_deadline" to 180_000L, "signup_challenge_boot" to savedBoot))
            val vm = SignupViewModel(FakeAuth(), handle, OtpBootSession(currentBoot))
            assertEquals(SignupStep.Phone, vm.state.value.step); assertEquals("01087654321", vm.state.value.phone)
            assertNull(vm.state.value.challengePhone); assertFalse(handle.contains("signup_challenge_deadline"))
        }
    }

    @Test fun leavingAccountClearsTypedPasswordsAndIdIsCapped() = runTest(dispatcher) {
        val vm = SignupViewModel(FakeAuth(), SavedStateHandle(), bootSession)
        vm.toAccount(); runCurrent(); vm.onCode("582914"); vm.verify()
        vm.onId("x".repeat(500)); vm.onPassword("siheung2026!"); vm.onConfirm("siheung2026!")
        assertEquals(AuthValidation.MAX_ID_INPUT, vm.state.value.id.length)
        assertTrue(vm.back())
        assertEquals("", vm.state.value.password); assertEquals("", vm.state.value.confirm)
    }
}
