package com.dasisiheung.android.feature.auth

import androidx.lifecycle.SavedStateHandle
import com.dasisiheung.android.core.data.AuthRepository
import com.dasisiheung.android.core.data.AuthResult
import com.dasisiheung.android.core.data.AuthValidation
import com.dasisiheung.android.core.data.UserRole
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test

/** Audit 2026-11-01: F2 (secrets in toString) and F5 (unbounded input reaching SavedStateHandle). */
@OptIn(ExperimentalCoroutinesApi::class)
class InputSafetyTest {
    private val dispatcher = StandardTestDispatcher()
    @Before fun setUp() { Dispatchers.setMain(dispatcher) }
    @After fun tearDown() { Dispatchers.resetMain() }
    private object NoAuth : AuthRepository {
        override suspend fun login(email: String, password: String) = AuthResult.Unavailable
        override suspend fun sendPhoneCode(phone: String) = AuthResult.Unavailable
        override suspend fun verifyPhoneCode(phone: String, code: String) = AuthResult.Unavailable
        override suspend fun signup(role: UserRole, email: String, password: String, name: String, phone: String, phoneVerificationToken: String) = AuthResult.Unavailable
    }

    @Test fun stateToStringNeverContainsSecrets() {
        val printed = listOf(
            EmailLoginState(password = "pw-secret-1"),
            SignupState(password = "pw-secret-2", confirm = "pw-secret-3"),
            RecoveryState(code = "111111", demoCode = "222222", password = "pw-secret-4", confirm = "pw-secret-5"),
            PhoneLoginState(code = "333333"),
        ).joinToString { it.toString() }
        for (secret in listOf("pw-secret-1", "pw-secret-2", "pw-secret-3", "111111", "222222", "pw-secret-4", "pw-secret-5", "333333")) {
            assertFalse(secret, printed.contains(secret))
        }
    }

    /** Login caps only the saved email; its password stays verbatim (audit R2, see AuthViewModelsTest). */
    @Test fun loginCapsEmailSoSavedStateStaysBounded() {
        val handle = SavedStateHandle(); val vm = EmailLoginViewModel(NoAuth, handle)
        vm.onEmail(" " + "a".repeat(100_000) + " ")
        assertEquals(254, vm.state.value.email.length); assertEquals(254, handle.get<String>("email")!!.length)
    }

    @Test fun signupCapsKeepOneOverLimitSoValidationErrorsStillShow() {
        val handle = SavedStateHandle(); val vm = SignupViewModel(NoAuth, handle)
        vm.onEmail("a".repeat(100_000)); vm.onName("이".repeat(100_000)); vm.onPhone("0101234567899999")
        vm.onPassword("a1".repeat(50_000)); vm.onConfirm("a1".repeat(50_000))
        val s = vm.state.value
        assertEquals(254, s.email.length); assertEquals(31, s.name.length); assertFalse(AuthValidation.isName(s.name))
        assertEquals("01012345678", s.phone)
        assertEquals(65, s.password.length); assertFalse(s.passwordCheck.ok); assertEquals(65, s.confirm.length)
        assertEquals(254, handle.get<String>("signup_email")!!.length)
        assertEquals(31, handle.get<String>("signup_name")!!.length)
        assertEquals("01012345678", handle.get<String>("signup_phone"))
    }

    @Test fun signupPhoneKeepsDigitsOnlyAndStillValidates() {
        val vm = SignupViewModel(NoAuth, SavedStateHandle())
        vm.onPhone("010-1234-5678")
        assertEquals("01012345678", vm.state.value.phone)
        assertEquals("01012345678", AuthValidation.normalizePhone(vm.state.value.phone))
    }

    @Test fun recoveryPasswordIsCapped() {
        val previous = OtpCountdown.now
        OtpCountdown.now = { 0L }
        try {
            val vm = PasswordRecoveryViewModel()
            vm.onPhone("01012345678"); vm.sendCode()
            dispatcher.scheduler.advanceTimeBy(500); dispatcher.scheduler.runCurrent()
            vm.onCode(vm.state.value.demoCode!!); vm.verify()
            assertEquals(RecoveryStep.Password, vm.state.value.step)
            vm.onPassword("a1".repeat(50_000)); vm.onConfirm("a1".repeat(50_000))
            assertEquals(65, vm.state.value.password.length); assertEquals(65, vm.state.value.confirm.length)
        } finally {
            OtpCountdown.now = previous
        }
    }
}
