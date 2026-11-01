package com.dasisiheung.android.feature.auth

// Deferred: OTP is post-MVP (decision 2026-10-28)

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dasisiheung.android.core.data.AuthValidation
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.random.Random

// Local fixture only. Not a server policy or authentication credential.
const val RECOVERY_DEMO_ID = "demo_siheung"
private const val DEMO_ATTEMPTS = 5

enum class RecoveryStep { Phone, Password, Done }

data class RecoveryState(
    val step: RecoveryStep = RecoveryStep.Phone,
    val phone: String = "",
    val code: String = "",
    val challengePhone: String? = null,
    /** Shown on screen instead of an SMS; generated per request so no fixed code ships in the app. */
    val demoCode: String? = null,
    val verifiedPhone: String? = null,
    val remainingSec: Int = 0,
    val attempts: Int = 0,
    val password: String = "",
    val confirm: String = "",
    val busy: Boolean = false,
    val error: String? = null,
) {
    val canVerify get() = !busy && challengePhone == phone && remainingSec > 0 &&
        attempts < DEMO_ATTEMPTS && AuthValidation.isOtp(code)
    val passwordCheck get() = AuthValidation.checkPassword(password)
    val canSave get() = step == RecoveryStep.Password && !busy && verifiedPhone == phone &&
        verifiedPhone != null && remainingSec > 0 && passwordCheck.ok && password == confirm
    override fun toString() = "RecoveryState(step=$step, busy=$busy)" // never print codes or passwords (audit F2)
}

/** UI-only demo; no network, real account lookup or persisted password. */
@HiltViewModel
class PasswordRecoveryViewModel @Inject constructor() : ViewModel() {
    private val mutable = MutableStateFlow(RecoveryState())
    val state = mutable.asStateFlow()
    private var timer: Job? = null
    /** Monotonic deadline (see [OtpCountdown]); remainingSec is only its last displayed value. */
    private var deadline: Long? = null

    private fun clearChallenge() { timer?.cancel(); deadline = null }

    fun onPhone(value: String) {
        val s = mutable.value
        if (s.busy || s.step != RecoveryStep.Phone) return
        val phone = value.filter { it in '0'..'9' }.take(11)
        if (phone == s.phone) return
        clearChallenge()
        mutable.value = RecoveryState(phone = phone)
    }

    fun onCode(value: String) {
        if (mutable.value.busy || mutable.value.step != RecoveryStep.Phone) return
        mutable.update { it.copy(code = value.filter { c -> c in '0'..'9' }.take(6), error = null) }
    }

    fun sendCode() {
        val s = mutable.value
        if (s.busy || s.step != RecoveryStep.Phone) return
        val phone = AuthValidation.normalizePhone(s.phone)
            ?: return mutable.update { it.copy(error = "010으로 시작하는 휴대폰 번호 11자리를 입력해 주세요") }
        clearChallenge()
        mutable.value = s.copy(busy = true, error = null, code = "", challengePhone = null, demoCode = null, remainingSec = 0)
        viewModelScope.launch {
            try {
                delay(400) // Demo delivery latency; no SMS is sent.
                val end = OtpCountdown.deadline()
                deadline = end
                mutable.value = RecoveryState(phone = phone, challengePhone = phone, remainingSec = OtpCountdown.remainingSec(end),
                    demoCode = Random.nextInt(1_000_000).toString().padStart(6, '0'))
                startTimer(end)
            } finally {
                mutable.update { it.copy(busy = false) }
            }
        }
    }

    private fun startTimer(end: Long) {
        timer = viewModelScope.launch {
            while (true) {
                val left = OtpCountdown.remainingSec(end)
                mutable.update { it.copy(remainingSec = left) }
                if (left == 0) break
                delay(1000)
            }
            expire()
        }
    }

    private fun expired() = deadline.let { it == null || OtpCountdown.remainingSec(it) == 0 }

    private fun expire() {
        clearChallenge()
        mutable.update {
            it.copy(step = RecoveryStep.Phone, remainingSec = 0, verifiedPhone = null, password = "", confirm = "",
                error = "인증 시간이 지났어요. 인증번호를 다시 요청해 주세요")
        }
    }

    fun verify() {
        val s = mutable.value
        if (s.busy || s.step != RecoveryStep.Phone) return
        if (!s.canVerify) return mutable.update { it.copy(error = "인증번호를 요청하고 유효한 번호 6자리를 입력해 주세요") }
        if (expired()) return expire() // the ticker may be stalled; the deadline decides
        if (s.code != s.demoCode) {
            val attempts = s.attempts + 1
            mutable.update { it.copy(attempts = attempts, error = if (attempts >= DEMO_ATTEMPTS)
                "입력 횟수를 초과했어요. 인증번호를 다시 요청해 주세요" else "인증번호가 일치하지 않아요") }
            return
        }
        mutable.update { it.copy(step = RecoveryStep.Password, verifiedPhone = s.phone, code = "", error = null) }
    }

    fun onPassword(value: String) {
        if (!mutable.value.busy && mutable.value.step == RecoveryStep.Password)
            mutable.update { it.copy(password = value.take(65), error = null) } // max+1 (audit F5)
    }
    fun onConfirm(value: String) {
        if (!mutable.value.busy && mutable.value.step == RecoveryStep.Password)
            mutable.update { it.copy(confirm = value.take(65), error = null) }
    }

    fun save() {
        if (!mutable.value.canSave) return
        if (expired()) return expire()
        // No server call: preserve truthful demo status even on the completion screen.
        clearChallenge()
        mutable.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            try {
                delay(400)
                mutable.value = RecoveryState(step = RecoveryStep.Done)
            } finally {
                mutable.update { it.copy(busy = false) }
            }
        }
    }

    /** Returning to phone verification invalidates the previous grant and sensitive form. */
    fun back(): Boolean {
        if (mutable.value.busy) return true
        if (mutable.value.step != RecoveryStep.Password) return false
        clearChallenge()
        mutable.value = RecoveryState(phone = mutable.value.phone)
        return true
    }
}
