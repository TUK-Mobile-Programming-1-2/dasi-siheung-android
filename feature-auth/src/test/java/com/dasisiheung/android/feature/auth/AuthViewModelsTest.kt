package com.dasisiheung.android.feature.auth

import androidx.lifecycle.SavedStateHandle
import com.dasisiheung.android.core.data.AuthRepository
import com.dasisiheung.android.core.data.AuthResult
import com.dasisiheung.android.core.data.RoleStore
import com.dasisiheung.android.core.data.UserRole
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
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

@OptIn(ExperimentalCoroutinesApi::class)
class AuthViewModelsTest {
    private val dispatcher = StandardTestDispatcher()
    private val bootSession = OtpBootSession(1)

    // Countdown clock = virtual time + a manual jump, so runTest's final drain also expires the tickers (no endless loop).
    private var clock = 0L
    private val originalNow = OtpCountdown.now

    @Before fun setUp() { Dispatchers.setMain(dispatcher); OtpCountdown.now = { dispatcher.scheduler.currentTime + clock } }
    @After fun tearDown() { Dispatchers.resetMain(); OtpCountdown.now = originalNow }

    private fun TestScope.elapse(ms: Long) { advanceTimeBy(ms); runCurrent() }

    /** Counts calls; [gate] holds a call in flight, [error] makes the next call throw. */
    private class FakeAuth : AuthRepository {
        var otpCalls = 0; var otpLoginCalls = 0; var idLoginCalls = 0
        var gate: CompletableDeferred<Unit>? = null
        var error: Exception? = null
        var lastPassword: String? = null
        private suspend fun hit() { gate?.await(); error?.let { error = null; throw it } }
        override suspend fun requestOtp(phone: String): AuthResult { otpCalls++; hit(); return AuthResult.CodeSent }
        override suspend fun loginWithOtp(phone: String, code: String): AuthResult { otpLoginCalls++; hit(); return AuthResult.Unavailable }
        override suspend fun loginWithId(id: String, password: String): AuthResult { idLoginCalls++; lastPassword = password; hit(); return AuthResult.Unavailable }
        override suspend fun signup(role: UserRole, phone: String, id: String, password: String): AuthResult = AuthResult.Unavailable
    }

    private fun phoneVm(auth: FakeAuth, handle: SavedStateHandle = SavedStateHandle()) =
        PhoneLoginViewModel(auth, handle, bootSession).apply { onPhone("010-1234-5678") }

    // ---- PhoneLoginViewModel ----

    @Test fun repeatedSendWhileInFlightRequestsOnce() = runTest(dispatcher) {
        val auth = FakeAuth().apply { gate = CompletableDeferred() }
        val vm = phoneVm(auth)
        vm.sendCode(); vm.sendCode(); runCurrent(); vm.sendCode()
        auth.gate!!.complete(Unit); runCurrent()
        assertEquals(1, auth.otpCalls)
        assertEquals("01012345678", vm.state.value.challengePhone)
        assertEquals(OTP_SECONDS, vm.state.value.remainingSec)
    }

    @Test fun sendFailureResetsAndShowsGenericError() = runTest(dispatcher) {
        val auth = FakeAuth().apply { error = java.io.IOException("socket detail must not leak") }
        val vm = phoneVm(auth)
        vm.sendCode(); runCurrent()
        val s = vm.state.value
        assertFalse(s.sending)
        assertFalse(s.codeSent)
        assertEquals(GENERIC_ERROR, s.message)
        vm.sendCode(); runCurrent() // retry allowed
        assertEquals(2, auth.otpCalls)
        assertTrue(vm.state.value.codeSent)
    }

    @Test fun sendCancellationResetsWithoutErrorMessage() = runTest(dispatcher) {
        val auth = FakeAuth().apply { error = CancellationException("scope gone") }
        val vm = phoneVm(auth)
        vm.sendCode(); runCurrent()
        assertFalse(vm.state.value.sending)
        assertNull(vm.state.value.message)
    }

    @Test fun changingThePhoneInvalidatesTheChallenge() = runTest(dispatcher) {
        val auth = FakeAuth()
        val vm = phoneVm(auth)
        vm.sendCode(); runCurrent()
        vm.onCode("123456")
        vm.onPhone("01099998888")
        val s = vm.state.value
        assertNull(s.challengePhone)
        assertEquals("", s.code)
        assertEquals(0, s.remainingSec)
        elapse(5_000)
        assertEquals(0, vm.state.value.remainingSec) // old countdown is cancelled, not still ticking
    }

    @Test fun codeForAnOldNumberIsNotAChallengeForTheNewOne() = runTest(dispatcher) {
        val auth = FakeAuth().apply { gate = CompletableDeferred() }
        val vm = phoneVm(auth)
        vm.sendCode(); runCurrent()
        vm.onPhone("01099998888") // edited while the request is in flight
        auth.gate!!.complete(Unit); runCurrent()
        assertNull(vm.state.value.challengePhone)
        assertFalse(vm.state.value.sending)
    }

    @Test fun submitRequiresAChallengeForThisPhone() = runTest(dispatcher) {
        val auth = FakeAuth()
        val vm = phoneVm(auth)
        vm.onCode("123456"); vm.submit(); runCurrent()
        assertEquals("인증번호를 먼저 요청해 주세요", vm.state.value.codeError)
        assertEquals(0, auth.otpLoginCalls)
    }

    @Test fun submitAfterTheDemoCountdownExpiresIsRejectedOnTheClient() = runTest(dispatcher) {
        val auth = FakeAuth()
        val vm = phoneVm(auth)
        vm.sendCode(); runCurrent()
        elapse(OTP_SECONDS * 1000L + 1)
        assertEquals(0, vm.state.value.remainingSec)
        vm.onCode("123456"); vm.submit(); runCurrent()
        assertNotNull(vm.state.value.codeError)
        assertEquals(0, auth.otpLoginCalls)
    }

    @Test fun repeatedSubmitLogsInOnceAndReportsUnavailable() = runTest(dispatcher) {
        val auth = FakeAuth()
        val vm = phoneVm(auth)
        vm.sendCode(); runCurrent()
        auth.gate = CompletableDeferred()
        vm.onCode("123456"); vm.submit(); vm.submit(); runCurrent(); vm.submit()
        auth.gate!!.complete(Unit); runCurrent()
        assertEquals(1, auth.otpLoginCalls)
        assertFalse(vm.state.value.submitting)
        assertEquals(UNAVAILABLE_MESSAGE, vm.state.value.message)
    }

    @Test fun submitFailureResetsAndShowsGenericError() = runTest(dispatcher) {
        val auth = FakeAuth()
        val vm = phoneVm(auth)
        vm.sendCode(); runCurrent()
        auth.error = IllegalStateException("HTTP 500 body")
        vm.onCode("123456"); vm.submit(); runCurrent()
        assertFalse(vm.state.value.submitting)
        assertEquals(GENERIC_ERROR, vm.state.value.message)
    }

    @Test fun submitCancellationResetsWithoutErrorMessage() = runTest(dispatcher) {
        val auth = FakeAuth()
        val vm = phoneVm(auth)
        vm.sendCode(); runCurrent()
        auth.error = CancellationException("scope gone")
        vm.onCode("123456"); vm.submit(); runCurrent()
        assertFalse(vm.state.value.submitting)
        assertNull(vm.state.value.message)
    }

    @Test fun countdownIsDerivedFromTheDeadlineNotCountedTicks() = runTest(dispatcher) {
        val vm = phoneVm(FakeAuth())
        vm.sendCode(); runCurrent()
        elapse(30_000)
        assertEquals(OTP_SECONDS - 30, vm.state.value.remainingSec)
        // The clock jumps (backgrounded / Doze) while the UI ticker has not run: submit must trust the deadline, not the stale state.
        clock += OTP_SECONDS * 1000L
        assertEquals(OTP_SECONDS - 30, vm.state.value.remainingSec)
        vm.onCode("123456"); vm.submit(); runCurrent()
        assertNotNull(vm.state.value.codeError)
        elapse(1_000) // next tick catches the UI up
        assertEquals(0, vm.state.value.remainingSec)
    }

    @Test fun challengeAndDeadlineSurviveProcessDeathButNeverTheCode() = runTest(dispatcher) {
        val handle = SavedStateHandle()
        val vm = phoneVm(FakeAuth(), handle)
        vm.sendCode(); runCurrent()
        vm.onCode("123456")
        elapse(40_000)

        val restored = PhoneLoginViewModel(FakeAuth(), handle, bootSession) // new VM, same saved state
        val s = restored.state.value
        assertEquals("01012345678", s.phone)
        assertEquals("01012345678", s.challengePhone)
        assertEquals(OTP_SECONDS - 40, s.remainingSec)
        assertEquals("", s.code)
        assertTrue(handle.keys().none { handle.get<Any>(it) == "123456" })
        elapse(1_000) // restored ticker keeps the UI fresh
        assertEquals(OTP_SECONDS - 41, restored.state.value.remainingSec)
    }

    @Test fun restoredButExpiredChallengeStaysExpiredAndChangingThePhoneClearsIt() = runTest(dispatcher) {
        val handle = SavedStateHandle()
        phoneVm(FakeAuth(), handle).sendCode(); runCurrent()
        elapse(OTP_SECONDS * 1000L + 5_000)
        val restored = PhoneLoginViewModel(FakeAuth(), handle, bootSession)
        assertEquals("01012345678", restored.state.value.challengePhone)
        assertEquals(0, restored.state.value.remainingSec)
        restored.onPhone("01099998888")
        assertNull(restored.state.value.challengePhone)
        assertFalse(handle.contains("challengePhone"))
        assertFalse(handle.contains("deadline"))
    }

    @Test fun deadlineFromBeforeARebootIsDropped() = runTest(dispatcher) {
        val handle = SavedStateHandle(mapOf("phone" to "01012345678", "challengePhone" to "01012345678", "deadline" to 10_000_000L, "otp_boot" to bootSession.id))
        val vm = PhoneLoginViewModel(FakeAuth(), handle, bootSession) // monotonic clock restarted: deadline is far beyond any OTP lifetime
        assertNull(vm.state.value.challengePhone)
        assertEquals(0, vm.state.value.remainingSec)
        assertFalse(handle.contains("deadline"))
    }

    @Test fun rebootDropsExpiredChallengeEvenWhenUptimesOverlap() = runTest(dispatcher) {
        // Expired at uptime 300s in boot 1; the old deadline looks 100s away at uptime 100s in boot 2.
        clock = 100_000L
        val handle = SavedStateHandle(mapOf("phone" to "01012345678", "challengePhone" to "01012345678",
            "deadline" to 200_000L, "otp_boot" to 1))
        val auth = FakeAuth()
        val vm = PhoneLoginViewModel(auth, handle, OtpBootSession(2))
        assertNull(vm.state.value.challengePhone); assertEquals(0, vm.state.value.remainingSec)
        assertFalse(handle.contains("deadline")); assertFalse(handle.contains("otp_boot"))
        vm.onCode("123456"); vm.submit(); runCurrent()
        assertEquals(0, auth.otpLoginCalls)
    }

    @Test fun missingOrUnavailableBootIdentityDropsRestoredChallenge() = runTest(dispatcher) {
        for ((savedBoot, currentBoot) in listOf(null to 1, 1 to null)) {
            val handle = SavedStateHandle(mapOf("phone" to "01012345678", "challengePhone" to "01012345678",
                "deadline" to 180_000L, "otp_boot" to savedBoot))
            val vm = PhoneLoginViewModel(FakeAuth(), handle, OtpBootSession(currentBoot))
            assertEquals("01012345678", vm.state.value.phone)
            assertNull(vm.state.value.challengePhone); assertFalse(handle.contains("deadline"))
        }
    }

    // ---- IdLoginViewModel ----

    @Test fun idLoginRunsOnceKeepsPasswordVerbatimAndRecoversFromFailure() = runTest(dispatcher) {
        val auth = FakeAuth().apply { gate = CompletableDeferred() }
        val vm = IdLoginViewModel(auth, SavedStateHandle())
        val password = "  pässwörd with spaces and a long tail ${"x".repeat(200)}  "
        vm.onId("baegot"); vm.onPassword(password)
        vm.submit(); vm.submit(); runCurrent(); vm.submit()
        auth.gate!!.complete(Unit); runCurrent()
        assertEquals(1, auth.idLoginCalls)
        assertEquals(password, auth.lastPassword) // no trimming or truncation
        assertEquals(UNAVAILABLE_MESSAGE, vm.state.value.message)

        auth.gate = null; auth.error = java.io.IOException("x")
        vm.submit(); runCurrent()
        assertFalse(vm.state.value.submitting)
        assertEquals(GENERIC_ERROR, vm.state.value.message)
    }

    @Test fun idLoginCancellationResets() = runTest(dispatcher) {
        val auth = FakeAuth().apply { error = CancellationException("scope gone") }
        val vm = IdLoginViewModel(auth, SavedStateHandle())
        vm.onId("baegot"); vm.onPassword("pw"); vm.submit(); runCurrent()
        assertFalse(vm.state.value.submitting)
        assertNull(vm.state.value.message)
    }

    @Test fun idSurvivesProcessDeathButThePasswordNeverIs() = runTest(dispatcher) {
        val handle = SavedStateHandle()
        val vm = IdLoginViewModel(FakeAuth(), handle)
        vm.onId(" baegot "); vm.onPassword("s3cret!pw")
        val restored = IdLoginViewModel(FakeAuth(), handle)
        assertEquals("baegot", restored.state.value.id)
        assertEquals("", restored.state.value.password)
        assertTrue(handle.keys().none { handle.get<Any>(it) == "s3cret!pw" })
    }

    // ---- RoleViewModel ----

    private class FakeRoles : RoleStore {
        var calls = 0; var gate: CompletableDeferred<Unit>? = null; var error: Exception? = null
        override suspend fun setRole(role: UserRole) { calls++; gate?.await(); error?.let { error = null; throw it } }
    }

    @Test fun roleConfirmSavesOnceAndPublishesTheConfirmedRole() = runTest(dispatcher) {
        val roles = FakeRoles().apply { gate = CompletableDeferred() }
        val vm = RoleViewModel(roles)
        vm.confirm(UserRole.PROVIDER); vm.confirm(UserRole.PROVIDER)
        runCurrent()
        assertNull(vm.confirmed.value) // nothing to navigate to until the save finishes
        roles.gate!!.complete(Unit); runCurrent()
        vm.confirm(UserRole.CREATOR); advanceUntilIdle() // ignored after success, even for another role
        assertEquals(1, roles.calls)
        assertEquals(UserRole.PROVIDER, vm.confirmed.value)
    }

    @Test fun roleSaveFailureShowsErrorAndAllowsRetry() = runTest(dispatcher) {
        val roles = FakeRoles().apply { error = java.io.IOException("disk") }
        val vm = RoleViewModel(roles)
        vm.confirm(UserRole.CREATOR); runCurrent()
        assertNull(vm.confirmed.value)
        assertNotNull(vm.error.value)
        vm.confirm(UserRole.CREATOR); runCurrent()
        assertEquals(UserRole.CREATOR, vm.confirmed.value)
        assertNull(vm.error.value)
    }

    @Test fun roleCancellationDoesNotLeaveTheScreenStuck() = runTest(dispatcher) {
        val roles = FakeRoles().apply { error = CancellationException("scope gone") }
        val vm = RoleViewModel(roles)
        vm.confirm(UserRole.CREATOR); runCurrent()
        assertNull(vm.confirmed.value)
        assertNull(vm.error.value) // cancellation is not a user-facing failure
        vm.confirm(UserRole.CREATOR); runCurrent() // a later tap is accepted, not ignored
        assertEquals(2, roles.calls)
        assertEquals(UserRole.CREATOR, vm.confirmed.value)
    }
}
