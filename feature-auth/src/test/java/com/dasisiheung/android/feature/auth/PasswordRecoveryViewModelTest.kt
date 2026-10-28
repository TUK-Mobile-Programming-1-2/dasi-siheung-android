package com.dasisiheung.android.feature.auth

import com.dasisiheung.android.core.data.AuthValidation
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
    private val realNow = OtpCountdown.now
    private var clockJump = 0L
    @Before fun setup() { Dispatchers.setMain(dispatcher); OtpCountdown.now = { dispatcher.scheduler.currentTime + clockJump } }
    @After fun teardown() { Dispatchers.resetMain(); OtpCountdown.now = realNow }
    /** The code shown on screen for the current challenge (or a wrong one when there is none). */
    private val PasswordRecoveryViewModel.code get() = state.value.demoCode ?: "000000"
    private val PasswordRecoveryViewModel.wrongCode get() = if (code == "111111") "222222" else "111111"

    private fun TestScope.challenge(vm: PasswordRecoveryViewModel) {
        vm.onPhone("01012345678"); vm.sendCode(); runCurrent(); advanceTimeBy(401); runCurrent()
    }
    private fun TestScope.verified(vm: PasswordRecoveryViewModel) {
        challenge(vm); vm.onCode(vm.code); vm.verify()
    }

    @Test fun noChallengeOrWrongCodeCannotReachReset() = runTest(dispatcher) {
        val vm = PasswordRecoveryViewModel()
        vm.onPhone("01012345678"); vm.onCode(vm.code); vm.verify(); vm.save()
        assertEquals(RecoveryStep.Phone, vm.state.value.step)
        challenge(vm); vm.onCode(vm.wrongCode); vm.verify()
        assertEquals(RecoveryStep.Phone, vm.state.value.step)
        assertNotNull(vm.state.value.error)
        vm.onCode(vm.code); vm.verify()
        assertEquals(RecoveryStep.Password, vm.state.value.step)
    }
    @Test fun editingPhoneInvalidatesChallengeEvenIfEditedBack() = runTest(dispatcher) {
        val vm = PasswordRecoveryViewModel(); challenge(vm)
        vm.onPhone("01011112222"); vm.onPhone("01012345678"); vm.onCode(vm.code); vm.verify()
        assertNull(vm.state.value.challengePhone)
        assertFalse(vm.state.value.canVerify)
        assertEquals(RecoveryStep.Phone, vm.state.value.step)
    }
    @Test fun attemptLimitRequiresFreshChallenge() = runTest(dispatcher) {
        val vm = PasswordRecoveryViewModel(); challenge(vm)
        repeat(5) { vm.onCode(vm.wrongCode); vm.verify() }
        vm.onCode(vm.code); vm.verify()
        assertEquals(RecoveryStep.Phone, vm.state.value.step)
        challenge(vm); vm.onCode(vm.code); vm.verify()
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
    @Test fun stalledTickerCannotStretchTheDeadline() = runTest(dispatcher) {
        val vm = PasswordRecoveryViewModel(); challenge(vm)
        vm.onCode(vm.code)
        clockJump = OTP_SECONDS * 1000L // device slept: real time passed, no tick ran
        assertTrue(vm.state.value.canVerify) // only the stale displayed value says time is left
        vm.verify()
        assertEquals(RecoveryStep.Phone, vm.state.value.step)
        assertEquals(0, vm.state.value.remainingSec); assertFalse(vm.state.value.canVerify); assertNotNull(vm.state.value.error)
    }
    @Test fun demoCodeExistsOnlyPerChallenge() = runTest(dispatcher) {
        val vm = PasswordRecoveryViewModel()
        assertNull(vm.state.value.demoCode)
        challenge(vm)
        assertTrue(AuthValidation.isOtp(vm.state.value.demoCode!!))
        vm.onPhone("01011112222")
        assertNull(vm.state.value.demoCode)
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
        vm.onCode(vm.code); vm.verify(); vm.onPassword("Different2026!")
        assertTrue(vm.back()); assertEquals("", vm.state.value.password)
        assertNull(vm.state.value.verifiedPhone); assertNull(vm.state.value.challengePhone)
        assertFalse(vm.back())
    }
}
