package com.dasisiheung.android.feature.auth

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.Assert.*

@OptIn(ExperimentalCoroutinesApi::class)
class PasswordRecoveryViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    @Before fun setup() = Dispatchers.setMain(dispatcher)
    @After fun teardown() = Dispatchers.resetMain()

    private fun TestScope.challenge(vm: PasswordRecoveryViewModel) {
        vm.onPhone("01012345678"); vm.sendCode(); runCurrent(); advanceTimeBy(401); runCurrent()
    }
    private fun TestScope.verified(vm: PasswordRecoveryViewModel) {
        challenge(vm); vm.onCode(RECOVERY_DEMO_CODE); vm.verify()
    }

    @Test fun noChallengeOrWrongCodeCannotReachReset() = runTest(dispatcher) {
        val vm = PasswordRecoveryViewModel()
        vm.onPhone("01012345678"); vm.onCode(RECOVERY_DEMO_CODE); vm.verify(); vm.save()
        assertEquals(RecoveryStep.Phone, vm.state.value.step)
        challenge(vm); vm.onCode("111111"); vm.verify()
        assertEquals(RecoveryStep.Phone, vm.state.value.step)
        assertNotNull(vm.state.value.error)
        vm.onCode(RECOVERY_DEMO_CODE); vm.verify()
        assertEquals(RecoveryStep.Password, vm.state.value.step)
    }
    @Test fun editingPhoneInvalidatesChallengeEvenIfEditedBack() = runTest(dispatcher) {
        val vm = PasswordRecoveryViewModel(); challenge(vm)
        vm.onPhone("01011112222"); vm.onPhone("01012345678"); vm.onCode(RECOVERY_DEMO_CODE); vm.verify()
        assertNull(vm.state.value.challengePhone)
        assertFalse(vm.state.value.canVerify)
        assertEquals(RecoveryStep.Phone, vm.state.value.step)
    }
    @Test fun attemptLimitRequiresFreshChallenge() = runTest(dispatcher) {
        val vm = PasswordRecoveryViewModel(); challenge(vm)
        repeat(5) { vm.onCode("111111"); vm.verify() }
        vm.onCode(RECOVERY_DEMO_CODE); vm.verify()
        assertEquals(RecoveryStep.Phone, vm.state.value.step)
        challenge(vm); vm.onCode(RECOVERY_DEMO_CODE); vm.verify()
        assertEquals(RecoveryStep.Password, vm.state.value.step)
    }
    @Test fun expiryClearsVerifiedGrantAndPasswords() = runTest(dispatcher) {
        val vm = PasswordRecoveryViewModel(); verified(vm)
        vm.onPassword("Different2026!"); vm.onConfirm("Different2026!")
        advanceTimeBy(OTP_SECONDS * 1000L + 1); runCurrent(); vm.save()
        assertEquals(RecoveryStep.Phone, vm.state.value.step)
        assertNull(vm.state.value.verifiedPhone)
        assertEquals("", vm.state.value.password)
        assertEquals("", vm.state.value.confirm)
    }
    @Test fun passwordPolicyMismatchAndRepeatedSaveAreGuarded() = runTest(dispatcher) {
        val vm = PasswordRecoveryViewModel(); verified(vm)
        vm.onPassword("bad"); vm.onConfirm("bad"); vm.save()
        assertFalse(vm.state.value.canSave)
        vm.onPassword("Different2026!"); vm.onConfirm("other"); vm.save()
        assertEquals(RecoveryStep.Password, vm.state.value.step)
        vm.onConfirm("Different2026!"); assertTrue(vm.state.value.canSave)
        vm.save(); vm.save(); vm.onPassword("overwrite1!"); vm.onPhone("01099998888")
        assertTrue(vm.state.value.busy)
        assertEquals("Different2026!", vm.state.value.password)
        runCurrent(); advanceTimeBy(401); runCurrent()
        assertEquals(RecoveryStep.Done, vm.state.value.step)
        assertEquals("", vm.state.value.password); assertEquals("", vm.state.value.confirm)
        assertEquals("", vm.state.value.phone); assertNull(vm.state.value.verifiedPhone)
        vm.save(); vm.verify(); vm.sendCode()
        assertEquals(RecoveryStep.Done, vm.state.value.step)
    }
    @Test fun backFromResetRequiresNewVerificationAndSendBlocksEdits() = runTest(dispatcher) {
        val vm = PasswordRecoveryViewModel()
        vm.onPhone("01012345678"); vm.sendCode(); vm.sendCode(); vm.onPhone("01099998888")
        assertEquals("01012345678", vm.state.value.phone)
        runCurrent(); advanceTimeBy(401); runCurrent()
        vm.onCode(RECOVERY_DEMO_CODE); vm.verify(); vm.onPassword("Different2026!")
        assertTrue(vm.back()); assertEquals("", vm.state.value.password)
        assertNull(vm.state.value.verifiedPhone); assertNull(vm.state.value.challengePhone)
        assertFalse(vm.back())
    }
}
