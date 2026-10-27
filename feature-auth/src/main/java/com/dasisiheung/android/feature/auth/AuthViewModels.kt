package com.dasisiheung.android.feature.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dasisiheung.android.core.data.AuthRepository
import com.dasisiheung.android.core.data.AuthResult
import com.dasisiheung.android.core.data.AuthValidation
import com.dasisiheung.android.core.data.RoleStore
import com.dasisiheung.android.core.data.UserRole
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class RoleViewModel @Inject constructor(private val roles: RoleStore) : ViewModel() {
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()
    private var inFlight = false

    /** Saves once and calls [then] once; repeated taps while saving (or after success) are ignored. */
    fun confirm(role: UserRole, then: () -> Unit) {
        if (inFlight) return
        inFlight = true
        _error.value = null
        viewModelScope.launch {
            try {
                roles.setRole(role)
            } catch (e: CancellationException) {
                inFlight = false
                throw e
            } catch (e: Exception) {
                inFlight = false
                _error.value = "선택을 저장하지 못했어요. 다시 시도해 주세요"
                return@launch
            }
            then() // inFlight stays true: this screen is done
        }
    }
}

/** DEMO-ONLY countdown. The real OTP lifetime/resend policy is a server contract that does not exist yet. */
const val OTP_SECONDS = 180

const val UNAVAILABLE_MESSAGE = "인증 서버가 아직 연결되지 않았어요. 개발용 화면이라 실제 로그인은 되지 않아요."
const val GENERIC_ERROR = "요청을 처리하지 못했어요. 잠시 후 다시 시도해 주세요"

data class PhoneLoginState(
    /** Digits only; hyphens are display formatting. */
    val phone: String = "",
    val code: String = "",
    val phoneError: String? = null,
    val codeError: String? = null,
    val sending: Boolean = false,
    /** Phone digits the current code was requested for; null = no valid challenge. */
    val challengePhone: String? = null,
    /** Demo countdown only (see [OTP_SECONDS]). 0 with a challenge = expired on this client. */
    val remainingSec: Int = 0,
    val submitting: Boolean = false,
    val message: String? = null,
) {
    val codeSent get() = challengePhone != null
}

@HiltViewModel
class PhoneLoginViewModel @Inject constructor(private val auth: AuthRepository) : ViewModel() {
    private val _state = MutableStateFlow(PhoneLoginState())
    val state: StateFlow<PhoneLoginState> = _state.asStateFlow()
    private var countdown: Job? = null

    fun onPhone(v: String) {
        val digits = v.filter(Char::isDigit).take(11)
        val invalidate = _state.value.challengePhone.let { it != null && it != digits }
        if (invalidate) countdown?.cancel()
        _state.update {
            if (invalidate) it.copy(phone = digits, challengePhone = null, code = "", remainingSec = 0, codeError = null, phoneError = null, message = null)
            else it.copy(phone = digits, phoneError = null, message = null)
        }
    }

    fun onCode(v: String) = _state.update { it.copy(code = v.filter(Char::isDigit).take(6), codeError = null, message = null) }

    fun sendCode() {
        val s = _state.value
        if (s.sending || s.submitting) return
        val phone = AuthValidation.normalizePhone(s.phone)
            ?: return _state.update { it.copy(phoneError = "010으로 시작하는 휴대폰 번호 11자리를 입력해 주세요") }
        _state.update { it.copy(sending = true, message = null) }
        viewModelScope.launch {
            val result = try {
                auth.requestOtp(phone)
            } catch (e: CancellationException) {
                _state.update { it.copy(sending = false) }
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(sending = false, message = GENERIC_ERROR) }
                return@launch
            }
            // The number may have been edited while the request was in flight; a code for the old number is not a challenge for the new one.
            if (result is AuthResult.CodeSent && _state.value.phone == phone) {
                _state.update { it.copy(sending = false, challengePhone = phone, code = "", codeError = null) }
                startCountdown()
            } else {
                _state.update { it.copy(sending = false, message = if (result is AuthResult.Unavailable) UNAVAILABLE_MESSAGE else null) }
            }
        }
    }

    private fun startCountdown() {
        countdown?.cancel()
        countdown = viewModelScope.launch {
            for (t in OTP_SECONDS downTo 0) { _state.update { it.copy(remainingSec = t) }; if (t > 0) delay(1000) }
        }
    }

    fun submit() {
        val s = _state.value
        if (s.submitting || s.sending) return
        val phone = AuthValidation.normalizePhone(s.phone)
        if (phone == null || !AuthValidation.isOtp(s.code)) {
            return _state.update {
                it.copy(
                    phoneError = if (phone == null) "휴대폰 번호를 확인해 주세요" else null,
                    codeError = if (!AuthValidation.isOtp(s.code)) "인증번호 6자리를 입력해 주세요" else null,
                )
            }
        }
        // Client-side checks only; the server must still verify the code, its lifetime and attempt limits.
        if (s.challengePhone != phone) return _state.update { it.copy(codeError = "인증번호를 먼저 요청해 주세요") }
        if (s.remainingSec == 0) return _state.update { it.copy(codeError = "인증번호 입력 시간이 지났어요. 다시 요청해 주세요") }
        _state.update { it.copy(submitting = true, message = null) }
        viewModelScope.launch {
            val message = try {
                if (auth.loginWithOtp(phone, s.code) is AuthResult.Unavailable) UNAVAILABLE_MESSAGE else GENERIC_ERROR
            } catch (e: CancellationException) {
                _state.update { it.copy(submitting = false) }
                throw e
            } catch (e: Exception) {
                GENERIC_ERROR
            }
            _state.update { it.copy(submitting = false, message = message) }
        }
    }
}

data class IdLoginState(
    val id: String = "",
    val password: String = "",
    val idError: String? = null,
    val passwordError: String? = null,
    val submitting: Boolean = false,
    val message: String? = null,
)

@HiltViewModel
class IdLoginViewModel @Inject constructor(private val auth: AuthRepository) : ViewModel() {
    private val _state = MutableStateFlow(IdLoginState())
    val state: StateFlow<IdLoginState> = _state.asStateFlow()

    fun onId(v: String) = _state.update { it.copy(id = v.trim(), idError = null, message = null) }
    // Passwords are kept exactly as typed: no trimming or truncation.
    fun onPassword(v: String) = _state.update { it.copy(password = v, passwordError = null, message = null) }

    fun submit() {
        val s = _state.value
        if (s.submitting) return
        // Login preserves the supplied credential. Signup policy (8–20, letters/digits/special, different from ID)
        // is confirmed in Google Docs and belongs to signup validation; the server verifies login credentials.
        if (s.id.isEmpty() || s.password.isEmpty()) {
            return _state.update {
                it.copy(
                    idError = if (s.id.isEmpty()) "아이디를 입력해 주세요" else null,
                    passwordError = if (s.password.isEmpty()) "비밀번호를 입력해 주세요" else null,
                )
            }
        }
        _state.update { it.copy(submitting = true, message = null) }
        viewModelScope.launch {
            val message = try {
                if (auth.loginWithId(s.id, s.password) is AuthResult.Unavailable) UNAVAILABLE_MESSAGE else GENERIC_ERROR
            } catch (e: CancellationException) {
                _state.update { it.copy(submitting = false) }
                throw e
            } catch (e: Exception) {
                GENERIC_ERROR
            }
            _state.update { it.copy(submitting = false, message = message) }
        }
    }
}
