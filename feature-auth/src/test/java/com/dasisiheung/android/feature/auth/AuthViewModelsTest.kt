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
    @Before fun setUp() { Dispatchers.setMain(dispatcher) }
    @After fun tearDown() { Dispatchers.resetMain() }
    private class FakeAuth : AuthRepository {
        var calls = 0; var gate: CompletableDeferred<Unit>? = null; var error: Exception? = null
        var lastEmail: String? = null; var lastPassword: String? = null
        override suspend fun login(email: String, password: String): AuthResult {
            calls++; lastEmail = email; lastPassword = password; gate?.await(); error?.let { error = null; throw it }
            return AuthResult.Unavailable
        }
        override suspend fun signup(role: UserRole, email: String, password: String, name: String, phone: String) = AuthResult.Unavailable
    }
    @Test fun loginSubmitsOnceTrimsEmailAndKeepsPasswordVerbatim() = runTest(dispatcher) {
        val auth = FakeAuth().apply { gate = CompletableDeferred() }; val vm = EmailLoginViewModel(auth, SavedStateHandle())
        val password = "  pw " + "x".repeat(100)
        val email = "long-email-for-login@example.com"
        vm.onEmail(" $email \n"); vm.onPassword(password); vm.submit(); vm.submit(); runCurrent()
        vm.onEmail("other@example.com"); vm.onPassword("changed")
        auth.gate!!.complete(Unit); runCurrent()
        assertEquals(1, auth.calls); assertEquals(email, auth.lastEmail); assertEquals(password, auth.lastPassword)
        assertEquals(email, vm.state.value.email); assertEquals(UNAVAILABLE_MESSAGE, vm.state.value.message)
    }
    /** R2: login never truncates; the exact password reaches the repository at and above the signup limit (64). */
    @Test fun loginSubmitsPasswordVerbatimAtAndAboveTheSignupLimit() = runTest(dispatcher) {
        for (length in listOf(64, 65, 66, 105, 10_000)) {
            val auth = FakeAuth(); val vm = EmailLoginViewModel(auth, SavedStateHandle())
            val password = "p".repeat(length)
            vm.onEmail("x@example.com"); vm.onPassword(password); vm.submit(); runCurrent()
            assertEquals("length $length", password, auth.lastPassword)
        }
    }
    @Test fun loginOnlyRequiresNonblankLikeBackendLoginRequest() = runTest(dispatcher) {
        val auth = FakeAuth(); val vm = EmailLoginViewModel(auth, SavedStateHandle())
        vm.onEmail(" "); vm.onPassword(" "); vm.submit(); runCurrent()
        assertEquals(0, auth.calls); assertNotNull(vm.state.value.emailError); assertNotNull(vm.state.value.passwordError)
        vm.onEmail("server-validates-login"); vm.onPassword("x"); vm.submit(); runCurrent()
        assertEquals(1, auth.calls)
    }
    @Test fun loginFailureAndCancellationAllowRetry() = runTest(dispatcher) {
        val auth = FakeAuth().apply { error = java.io.IOException("private") }; val vm = EmailLoginViewModel(auth, SavedStateHandle())
        vm.onEmail("x@example.com"); vm.onPassword("p"); vm.submit(); runCurrent()
        assertFalse(vm.state.value.submitting); assertEquals(GENERIC_ERROR, vm.state.value.message)
        auth.error = CancellationException(); vm.submit(); runCurrent()
        assertFalse(vm.state.value.submitting); assertNull(vm.state.value.message)
        vm.submit(); runCurrent(); assertEquals(3, auth.calls); assertEquals(UNAVAILABLE_MESSAGE, vm.state.value.message)
    }
    @Test fun emailRestoresButPasswordNeverDoes() = runTest(dispatcher) {
        val handle = SavedStateHandle(); val vm = EmailLoginViewModel(FakeAuth(), handle)
        val email = "over-twelve-characters@example.com"; vm.onEmail(email); vm.onPassword("secret123")
        val restored = EmailLoginViewModel(FakeAuth(), handle)
        assertEquals(email, restored.state.value.email); assertEquals("", restored.state.value.password)
        assertTrue(handle.keys().none { handle.get<Any>(it) == "secret123" })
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
