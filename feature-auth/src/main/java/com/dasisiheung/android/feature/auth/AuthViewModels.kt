package com.dasisiheung.android.feature.auth

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dasisiheung.android.core.data.AuthFailure
import com.dasisiheung.android.core.data.AuthRepository
import com.dasisiheung.android.core.data.AuthResult
import com.dasisiheung.android.core.data.AuthValidation
import com.dasisiheung.android.core.data.RoleStore
import com.dasisiheung.android.core.data.UserRole
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class RoleViewModel @Inject constructor(private val roles: RoleStore) : ViewModel() {
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()
    private val _confirmed = MutableStateFlow<UserRole?>(null)
    /** Set once the role is saved. The route navigates from this state, so no UI lambda (or stale NavController) lives here. */
    val confirmed: StateFlow<UserRole?> = _confirmed.asStateFlow()
    private var inFlight = false

    /** Saves once; repeated taps while saving (or after success) are ignored. */
    fun confirm(role: UserRole) {
        if (inFlight || _confirmed.value != null) return
        inFlight = true
        _error.value = null
        viewModelScope.launch {
            try {
                roles.setRole(role)
                _confirmed.value = role
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _error.value = "선택을 저장하지 못했어요. 다시 시도해 주세요"
            } finally {
                inFlight = false // success is guarded by [confirmed], so a failure or cancellation never leaves the screen stuck
            }
        }
    }

    /** Called once the host has navigated, so returning to COM-00 with back shows the chooser instead of bouncing to login. */
    fun consumed() { _confirmed.value = null }
}

/** What the app host knows about the stored COM-00 role at startup. */
sealed interface StartupRole {
    /** No successful read yet; the host shows its loading frame. */
    data object Loading : StartupRole
    /** Reading failed for too long; the host shows an error with a retry. Never "no role". */
    data object Unavailable : StartupRole
    /** A read succeeded. [role] null = nothing saved (or an unrecognized value): go to COM-00. */
    data class Known(val role: UserRole?) : StartupRole
}

/**
 * Host-side startup state for the stored role (audit S1). Emits [StartupRole.Known] for every successful read and
 * [StartupRole.Unavailable] if no read has succeeded within [timeoutMs]; the host shows [StartupRole.Loading] before
 * either. A later successful read still arrives. One instance per attempt: "다시 시도" creates a new one, which
 * re-subscribes [role]; a lifecycle restart re-collects the same instance. Once a read succeeded it never times out,
 * and a read whose delivery was cancelled is replayed to the next collection, so the host cannot stay on Loading.
 */
class StartupRoleState(private val role: Flow<UserRole?>, private val timeoutMs: Long = 3_000) {
    /** Last successful read. Remembered even if its collection was cancelled before the host received it (audit T1). */
    private var last: StartupRole.Known? = null
    /** Last value that reached the collector (set in the collector's own coroutine, right before the host sees it). */
    private var delivered: StartupRole.Known? = null
    val events: Flow<StartupRole> = channelFlow {
        last?.takeIf { it != delivered }?.let { send(it) } // replay a read the host never received
        val timeout = if (last != null) null else launch { delay(timeoutMs); send(StartupRole.Unavailable) }
        role.collect { StartupRole.Known(it).let { k -> last = k; timeout?.cancel(); send(k) } }
    }.onEach { if (it is StartupRole.Known) delivered = it }
}

/** DEMO-ONLY countdown. The real OTP lifetime/resend policy is a server contract that does not exist yet. */
const val OTP_SECONDS = 180

const val UNAVAILABLE_MESSAGE = "인증 서버가 아직 연결되지 않았어요. 개발용 화면이라 실제 로그인은 되지 않아요."
const val GENERIC_ERROR = "요청을 처리하지 못했어요. 잠시 후 다시 시도해 주세요"
const val SESSION_EXPIRED_MESSAGE = "로그인이 만료되었어요. 다시 로그인해 주세요"
const val ACCOUNT_WITHDRAWN_MESSAGE = "탈퇴가 완료됐어요. 개인정보는 삭제되었고 이 계정으로는 다시 로그인할 수 없어요"

internal fun AuthResult.Failed.userMessage(): String = when (failure) {
    AuthFailure.INVALID_CREDENTIALS -> "이메일 또는 비밀번호를 확인해 주세요"
    AuthFailure.DUPLICATE_EMAIL -> "이미 가입된 이메일이에요"
    AuthFailure.SUSPENDED -> "이용이 정지된 계정이에요"
    AuthFailure.INVALID_INPUT -> detail ?: "입력한 내용을 확인해 주세요"
    AuthFailure.UNSUPPORTED_ACCOUNT -> "이 앱에서 사용할 수 없는 계정이에요"
    AuthFailure.INVALID_OTP -> "인증번호가 일치하지 않아요"
    AuthFailure.PHONE_NOT_VERIFIED -> "휴대폰 인증이 만료됐거나 번호가 달라요. 인증번호를 다시 받아 주세요"
    AuthFailure.NETWORK -> "네트워크 연결을 확인하고 다시 시도해 주세요"
    AuthFailure.UNKNOWN -> GENERIC_ERROR
}

// Deferred: OTP is post-MVP (decision 2026-10-28)
private suspend fun deferredOtpResult(): AuthResult { delay(600); return AuthResult.Unavailable }

// Deferred: OTP is post-MVP (decision 2026-10-28)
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
    override fun toString() = "PhoneLoginState(sending=$sending, submitting=$submitting)" // never print the code (audit F2)
}

// Deferred: OTP is post-MVP (decision 2026-10-28)
@HiltViewModel
class PhoneLoginViewModel @Inject constructor(
    private val auth: AuthRepository,
    private val saved: SavedStateHandle,
    private val bootSession: OtpBootSession,
) : ViewModel() {
    // Survives process death: phone digits, the phone a code was requested for, and the monotonic deadline. Never the code.
    private var deadline: Long? = null
    private val _state = MutableStateFlow(restore())
    val state: StateFlow<PhoneLoginState> = _state.asStateFlow()
    private var ticker: Job? = null

    init { if (deadline != null && _state.value.remainingSec > 0) startTicker() }

    private fun restore(): PhoneLoginState {
        val phone = saved.get<String>(KEY_PHONE).orEmpty()
        val challenge = saved.get<String>(KEY_CHALLENGE)
        val saveDeadline = saved.get<Long>(KEY_DEADLINE)
        val left = saveDeadline?.let(OtpCountdown::remainingSec) ?: 0
        // elapsedRealtime values are comparable only within the same boot, even when the remaining time looks valid.
        if (bootSession.id == null || saved.get<Int>(KEY_BOOT) != bootSession.id ||
            challenge == null || saveDeadline == null || left > OTP_SECONDS) {
            saved.remove<String>(KEY_CHALLENGE); saved.remove<Long>(KEY_DEADLINE); saved.remove<Int>(KEY_BOOT)
            return PhoneLoginState(phone = phone)
        }
        deadline = saveDeadline
        return PhoneLoginState(phone = phone, challengePhone = challenge, remainingSec = left)
    }

    fun onPhone(v: String) {
        val digits = v.filter(Char::isDigit).take(11)
        saved[KEY_PHONE] = digits
        val invalidate = _state.value.challengePhone.let { it != null && it != digits }
        if (invalidate) clearChallenge()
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
                deferredOtpResult()
            } catch (e: CancellationException) {
                _state.update { it.copy(sending = false) }
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(sending = false, message = GENERIC_ERROR) }
                return@launch
            }
            // The number may have been edited while the request was in flight; a code for the old number is not a challenge for the new one.
            if (result is AuthResult.CodeSent && _state.value.phone == phone) {
                val end = OtpCountdown.deadline()
                deadline = end
                saved[KEY_BOOT] = bootSession.id
                saved[KEY_CHALLENGE] = phone; saved[KEY_DEADLINE] = end
                _state.update { it.copy(sending = false, challengePhone = phone, code = "", codeError = null, remainingSec = OtpCountdown.remainingSec(end)) }
                startTicker()
            } else {
                _state.update { it.copy(sending = false, message = if (result is AuthResult.Unavailable) UNAVAILABLE_MESSAGE else null) }
            }
        }
    }

    private fun clearChallenge() {
        ticker?.cancel()
        deadline = null
        saved.remove<String>(KEY_CHALLENGE); saved.remove<Long>(KEY_DEADLINE)
        saved.remove<Int>(KEY_BOOT)
    }

    /** Only refreshes the UI; the remaining time is always derived from [deadline], so a late tick cannot show extra time. */
    private fun startTicker() {
        ticker?.cancel()
        val end = deadline ?: return
        ticker = viewModelScope.launch {
            while (true) {
                val left = OtpCountdown.remainingSec(end)
                _state.update { it.copy(remainingSec = left) }
                if (left == 0) break
                delay(1000)
            }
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
        if (deadline.let { it == null || OtpCountdown.remainingSec(it) == 0 }) return _state.update { it.copy(codeError = "인증번호 입력 시간이 지났어요. 다시 요청해 주세요") }
        _state.update { it.copy(submitting = true, message = null) }
        viewModelScope.launch {
            val message = try {
                if (deferredOtpResult() is AuthResult.Unavailable) UNAVAILABLE_MESSAGE else GENERIC_ERROR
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

data class EmailLoginState(
    val email: String = "",
    val password: String = "",
    val emailError: String? = null,
    val passwordError: String? = null,
    val submitting: Boolean = false,
    val message: String? = null,
    /** The bound repository is the labelled debug fake. */
    val demo: Boolean = false,
) {
    override fun toString() = "EmailLoginState(submitting=$submitting)" // never print the password (audit F2)
}

private const val KEY_PHONE = "phone"
private const val KEY_CHALLENGE = "challengePhone"
private const val KEY_DEADLINE = "deadline"
private const val KEY_BOOT = "otp_boot"
private const val KEY_EMAIL = "email"

@HiltViewModel
class EmailLoginViewModel @Inject constructor(private val auth: AuthRepository, private val saved: SavedStateHandle) : ViewModel() {
    // Only email survives process death; passwords remain in memory only.
    private val _state = MutableStateFlow(EmailLoginState(email = saved.get<String>(KEY_EMAIL).orEmpty(), demo = auth.isDemo))
    val state: StateFlow<EmailLoginState> = _state.asStateFlow()

    fun onEmail(v: String) {
        if (_state.value.submitting) return
        // Keyboard-added spaces are never part of an address. The cap keeps SavedStateHandle bounded (audit F5).
        // The password is neither trimmed nor capped: it is never saved and is submitted verbatim (audit R2).
        val email = v.trim().take(254)
        saved[KEY_EMAIL] = email
        _state.update { it.copy(email = email, emailError = null, message = null) }
    }
    fun onPassword(v: String) {
        if (!_state.value.submitting) _state.update { it.copy(password = v, passwordError = null, message = null) }
    }

    fun submit() {
        val s = _state.value
        if (s.submitting) return
        // LoginRequest only requires non-blank values; signup format rules are not login restrictions.
        if (s.email.isBlank() || s.password.isBlank()) {
            return _state.update { it.copy(
                emailError = if (s.email.isBlank()) "이메일을 입력해 주세요" else null,
                passwordError = if (s.password.isBlank()) "비밀번호를 입력해 주세요" else null,
            ) }
        }
        _state.update { it.copy(submitting = true, message = null) }
        viewModelScope.launch {
            val result = try {
                auth.login(s.email, s.password)
            } catch (e: CancellationException) {
                _state.update { it.copy(submitting = false) }
                throw e
            } catch (e: Exception) { null }
            // The host leaves this screen by watching the session; only the password has to go now.
            if (result is AuthResult.Success) return@launch _state.update { it.copy(submitting = false, password = "") }
            val message = when (result) {
                is AuthResult.Failed -> result.userMessage()
                AuthResult.Unavailable -> UNAVAILABLE_MESSAGE
                else -> GENERIC_ERROR
            }
            _state.update { it.copy(submitting = false, message = message) }
        }
    }
}
