package com.dasisiheung.android.feature.auth

import com.dasisiheung.android.core.data.AuthRepository
import com.dasisiheung.android.core.data.AuthResult
import com.dasisiheung.android.core.data.RoleStore
import com.dasisiheung.android.core.data.UserRole
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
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

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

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

    private fun phoneVm(auth: FakeAuth) = PhoneLoginViewModel(auth).apply { onPhone("010-1234-5678") }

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
        advanceTimeBy(5_000); runCurrent()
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
        advanceTimeBy(OTP_SECONDS * 1000L + 1); runCurrent()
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

    // ---- IdLoginViewModel ----

    @Test fun idLoginRunsOnceKeepsPasswordVerbatimAndRecoversFromFailure() = runTest(dispatcher) {
        val auth = FakeAuth().apply { gate = CompletableDeferred() }
        val vm = IdLoginViewModel(auth)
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
        val vm = IdLoginViewModel(auth)
        vm.onId("baegot"); vm.onPassword("pw"); vm.submit(); runCurrent()
        assertFalse(vm.state.value.submitting)
        assertNull(vm.state.value.message)
    }

    // ---- RoleViewModel ----

    private class FakeRoles : RoleStore {
        var calls = 0; var gate: CompletableDeferred<Unit>? = null; var error: Exception? = null
        override suspend fun setRole(role: UserRole) { calls++; gate?.await(); error?.let { error = null; throw it } }
    }

    @Test fun roleConfirmSavesAndNavigatesOnce() = runTest(dispatcher) {
        val roles = FakeRoles().apply { gate = CompletableDeferred() }
        val vm = RoleViewModel(roles)
        var navigations = 0
        vm.confirm(UserRole.PROVIDER) { navigations++ }; vm.confirm(UserRole.PROVIDER) { navigations++ }
        runCurrent(); roles.gate!!.complete(Unit); runCurrent()
        vm.confirm(UserRole.PROVIDER) { navigations++ }; advanceUntilIdle() // after success, too
        assertEquals(1, roles.calls)
        assertEquals(1, navigations)
    }

    @Test fun roleSaveFailureShowsErrorAndAllowsRetry() = runTest(dispatcher) {
        val roles = FakeRoles().apply { error = java.io.IOException("disk") }
        val vm = RoleViewModel(roles)
        var navigations = 0
        vm.confirm(UserRole.CREATOR) { navigations++ }; runCurrent()
        assertEquals(0, navigations)
        assertNotNull(vm.error.value)
        vm.confirm(UserRole.CREATOR) { navigations++ }; runCurrent()
        assertEquals(1, navigations)
        assertNull(vm.error.value)
    }
}
