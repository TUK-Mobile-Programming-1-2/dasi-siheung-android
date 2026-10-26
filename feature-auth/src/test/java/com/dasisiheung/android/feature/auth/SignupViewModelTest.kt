package com.dasisiheung.android.feature.auth

import com.dasisiheung.android.core.data.AuthRepository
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

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private class FakeAuth : AuthRepository {
        var signupCalls = 0; var lastSignup: List<Any>? = null
        var gate: CompletableDeferred<Unit>? = null; var error: Exception? = null
        override suspend fun requestOtp(phone: String) = AuthResult.CodeSent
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
        val vm = SignupViewModel(FakeAuth())
        vm.next(); assertEquals(SignupStep.Terms, vm.state.value.step)
        Term.entries.filter { it.required }.forEach(vm::toggle)
        assertTrue(vm.state.value.termsOk); assertFalse(vm.state.value.allAgreed)
        vm.toggleAll(); assertTrue(vm.state.value.allAgreed)
        vm.toggleAll(); assertTrue(vm.state.value.agreed.isEmpty()) // all on -> all off
        vm.toggleAll(); vm.next()
        assertEquals(SignupStep.Phone, vm.state.value.step)
    }

    @Test fun phoneStepNeedsAChallengeForThisNumberAndAnUnexpiredCode() = runTest(dispatcher) {
        val vm = SignupViewModel(FakeAuth())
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
        val vm = SignupViewModel(auth)
        vm.toAccount(); runCurrent(); vm.onCode("582914"); vm.verify()
        vm.onId(" creator_siheung ")
        assertEquals("creator_siheung", vm.state.value.id)
        vm.onPassword("creator_siheung"); vm.onConfirm("creator_siheung")
        assertFalse(vm.state.value.canSubmit) // no digit/symbol mix and equals ID
        val pw = " siheung2026! "
        vm.onPassword(pw); vm.onConfirm("different1!")
        assertFalse(vm.state.value.canSubmit) // mismatch
        vm.onConfirm(pw); assertTrue(vm.state.value.canSubmit)
        vm.submit(UserRole.PROVIDER); vm.submit(UserRole.PROVIDER); runCurrent(); vm.submit(UserRole.PROVIDER)
        auth.gate!!.complete(Unit); runCurrent()
        assertEquals(1, auth.signupCalls)
        assertEquals(listOf(UserRole.PROVIDER, "01087654321", "creator_siheung", pw), auth.lastSignup)
        assertEquals(SignupStep.Done, vm.state.value.step) // labelled demo completion
    }

    @Test fun submitFailureStaysOnAccountWithAGenericError() = runTest(dispatcher) {
        val auth = FakeAuth().apply { error = java.io.IOException("socket detail") }
        val vm = SignupViewModel(auth)
        vm.toAccount(); runCurrent(); vm.onCode("582914"); vm.verify()
        vm.onId("creator"); vm.onPassword("siheung2026!"); vm.onConfirm("siheung2026!")
        vm.submit(UserRole.CREATOR); runCurrent()
        val s = vm.state.value
        assertEquals(SignupStep.Account, s.step); assertFalse(s.submitting); assertEquals(GENERIC_ERROR, s.message)
    }

    @Test fun backWalksStepsAndExitsFromTheFirst() = runTest(dispatcher) {
        val vm = SignupViewModel(FakeAuth())
        vm.toAccount(); runCurrent(); vm.onCode("582914"); vm.verify()
        assertTrue(vm.back()); assertEquals(SignupStep.Phone, vm.state.value.step)
        assertTrue(vm.back()); assertEquals(SignupStep.Terms, vm.state.value.step)
        assertFalse(vm.back())
    }

    // ---- code-review.md regressions ----

    private fun SignupViewModel.readyToSubmit() {
        toAccount(); dispatcher.scheduler.runCurrent(); onCode("582914"); verify()
        onId("creator_siheung"); onPassword("siheung2026!"); onConfirm("siheung2026!")
    }

    @Test fun submitAfterDoneIsRejected() = runTest(dispatcher) {
        val auth = FakeAuth()
        val vm = SignupViewModel(auth)
        vm.readyToSubmit(); vm.submit(UserRole.CREATOR); runCurrent()
        assertEquals(SignupStep.Done, vm.state.value.step)
        vm.submit(UserRole.CREATOR); runCurrent()
        assertEquals(1, auth.signupCalls)
    }

    @Test fun changedPhoneDropsVerificationAndBlocksSubmit() = runTest(dispatcher) {
        val auth = FakeAuth()
        val vm = SignupViewModel(auth)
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
        val vm = SignupViewModel(auth)
        vm.readyToSubmit()
        vm.toggle(Term.Privacy)
        vm.submit(UserRole.CREATOR); runCurrent()
        assertEquals(0, auth.signupCalls)
        vm.toggle(Term.Marketing) // optional terms never gate submission
        vm.toggle(Term.Privacy); vm.submit(UserRole.CREATOR); runCurrent()
        assertEquals(1, auth.signupCalls)
    }

    @Test fun backToPhoneRequiresReverification() = runTest(dispatcher) {
        val vm = SignupViewModel(FakeAuth())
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
        val vm = SignupViewModel(auth)
        vm.readyToSubmit()
        vm.submit(UserRole.CREATOR); runCurrent()
        vm.onId("someone_else"); vm.onPassword("changed9!"); vm.onConfirm("changed9!")
        assertEquals("creator_siheung", vm.state.value.id)
        assertEquals("siheung2026!", vm.state.value.password)
        auth.gate!!.complete(Unit); runCurrent()
        val s = vm.state.value
        assertEquals(SignupStep.Done, s.step)
        assertEquals("creator_siheung", s.id)
        assertEquals("", s.password); assertEquals("", s.confirm)
        assertEquals(listOf(UserRole.CREATOR, "01087654321", "creator_siheung", "siheung2026!"), auth.lastSignup)
    }
}
