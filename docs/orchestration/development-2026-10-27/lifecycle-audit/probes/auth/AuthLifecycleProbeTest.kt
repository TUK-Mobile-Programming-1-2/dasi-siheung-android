package com.dasisiheung.android.feature.auth

import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewModelScope
import com.dasisiheung.android.core.data.*
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.junit.*
import org.junit.Assert.*

/** Audit probes: passing means the described behavior was observed, not that a defect was fixed. */
@OptIn(ExperimentalCoroutinesApi::class)
class AuthLifecycleProbeTest {
    private val dispatcher = StandardTestDispatcher()
    @Before fun before() = Dispatchers.setMain(dispatcher)
    @After fun after() = Dispatchers.resetMain()
    private class DemoAuth : AuthRepository {
        override suspend fun requestOtp(phone: String) = AuthResult.CodeSent
        override suspend fun loginWithOtp(phone: String, code: String) = AuthResult.Unavailable
        override suspend fun loginWithId(id: String, password: String) = AuthResult.Unavailable
        override suspend fun signup(role: UserRole, phone: String, id: String, password: String) = AuthResult.Unavailable
    }
    @Test fun pendingRoleSaveDeliversOnlyToOldConsumer() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        val roles = object : RoleStore { override suspend fun setRole(role: UserRole) { gate.await() } }
        val vm = RoleViewModel(roles)
        val owner = ViewModelStore().apply { put("role",vm) }
        var oldCalls = 0; var currentCalls = 0
        vm.confirm(UserRole.CREATOR) { oldCalls++ }; runCurrent()
        // Retained VM, replaced UI consumer: this is a callback probe, NOT ActivityScenario rotation.
        vm.confirm(UserRole.CREATOR) { currentCalls++ }
        gate.complete(Unit); runCurrent()
        assertEquals(1,oldCalls); assertEquals(0,currentCalls)
        vm.confirm(UserRole.CREATOR) { currentCalls++ }; runCurrent()
        assertEquals(0,currentCalls) // inFlight stays true after old callback delivery
        owner.clear()
    }
    @Test fun clearingRoleOwnerCancelsPendingSaveAndCallback() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>(); var cancelled=false; var called=false
        val roles = object : RoleStore { override suspend fun setRole(role: UserRole) {
            try { gate.await() } finally { cancelled=true }
        } }
        val vm=RoleViewModel(roles); val owner=ViewModelStore().apply { put("role",vm) }
        vm.confirm(UserRole.PROVIDER) { called=true }; runCurrent(); owner.clear(); runCurrent()
        assertTrue(cancelled); assertFalse(called); assertFalse(vm.viewModelScope.isActive)
    }
    @Test fun clearingPhoneOwnerStopsCountdownUpdates() = runTest(dispatcher) {
        val vm=PhoneLoginViewModel(DemoAuth()); val owner=ViewModelStore().apply { put("phone",vm) }
        vm.onPhone("01012345678"); vm.sendCode(); runCurrent()
        advanceTimeBy(2100); runCurrent(); val remaining=vm.state.value.remainingSec
        owner.clear(); runCurrent(); advanceTimeBy(20000); runCurrent()
        assertEquals(remaining,vm.state.value.remainingSec); assertFalse(vm.viewModelScope.isActive)
    }
    @Test fun clearingSignupOwnerStopsCountdownUpdates() = runTest(dispatcher) {
        val vm=SignupViewModel(DemoAuth()); val owner=ViewModelStore().apply { put("signup",vm) }
        vm.toggleAll(); vm.next(); vm.onPhone("01012345678"); vm.sendCode(); runCurrent()
        advanceTimeBy(2100); runCurrent(); val remaining=vm.state.value.remainingSec
        owner.clear(); runCurrent(); advanceTimeBy(20000); runCurrent()
        assertEquals(remaining,vm.state.value.remainingSec); assertFalse(vm.viewModelScope.isActive)
    }
    @Test fun clearingRecoveryOwnerStopsCountdownUpdates() = runTest(dispatcher) {
        val vm=PasswordRecoveryViewModel(); val owner=ViewModelStore().apply { put("recovery",vm) }
        vm.onPhone("01012345678"); vm.sendCode(); runCurrent(); advanceTimeBy(401); runCurrent()
        val remaining=vm.state.value.remainingSec
        owner.clear(); runCurrent(); advanceTimeBy(20000); runCurrent()
        assertEquals(remaining,vm.state.value.remainingSec); assertFalse(vm.viewModelScope.isActive)
    }
}
