package com.dasisiheung.android.feature.auth

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.dasisiheung.android.core.data.AuthRepository
import com.dasisiheung.android.core.data.AuthResult
import com.dasisiheung.android.core.data.AuthValidation
import com.dasisiheung.android.core.data.UserRole
import com.dasisiheung.android.core.ui.Ds
import com.dasisiheung.android.core.ui.DsFakeDataBanner
import com.dasisiheung.android.core.ui.DsPrimaryButton
import com.dasisiheung.android.core.ui.DsRadius
import com.dasisiheung.android.core.ui.DsTextField
import com.dasisiheung.android.core.ui.DsType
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

// ---- COM-01-C~F 회원가입 (Figma 802:12830~12838, -Host variants share the layout) ----

/** v3/AgreeTerms rows (842:92246). [viewable] rows show a 보기 link. */
enum class Term(val label: String, val required: Boolean, val viewable: Boolean) {
    Service("[필수] 서비스 이용약관", true, true),
    Privacy("[필수] 개인정보 수집 및 이용", true, true),
    Age14("[필수] 만 14세 이상이에요", true, false),
    Location("[필수] 위치기반서비스 이용약관", true, true),
    Marketing("[선택] 혜택 및 공간 이벤트 알림", false, false),
}

enum class SignupStep(val label: String) { Terms("약관 동의"), Phone("휴대폰 인증"), Account("로그인 계정 설정"), Done("") }

data class SignupState(
    val step: SignupStep = SignupStep.Terms,
    val agreed: Set<Term> = emptySet(),
    val viewing: Term? = null,
    /** Digits only. */
    val phone: String = "",
    val code: String = "",
    val phoneError: String? = null,
    val sending: Boolean = false,
    /** Phone the current code was requested for; null = no challenge (see PhoneLoginViewModel). */
    val challengePhone: String? = null,
    /** DEMO-ONLY countdown (OTP_SECONDS); the server owns the real lifetime. */
    val remainingSec: Int = 0,
    val verifiedPhone: String? = null,
    val id: String = "",
    val password: String = "",
    val confirm: String = "",
    val submitting: Boolean = false,
    val message: String? = null,
) {
    val termsOk get() = Term.entries.filter { it.required }.all { it in agreed }
    val allAgreed get() = agreed.size == Term.entries.size
    val codeSent get() = challengePhone != null
    val canVerify get() = challengePhone != null && challengePhone == phone && remainingSec > 0 && AuthValidation.isOtp(code)
    val passwordCheck get() = AuthValidation.checkPassword(password, id)
    val confirmMatches get() = confirm.isNotEmpty() && confirm == password
    val canSubmit get() = id.isNotBlank() && passwordCheck.ok && confirmMatches
}

@HiltViewModel
class SignupViewModel @Inject constructor(
    private val auth: AuthRepository,
    private val handle: SavedStateHandle,
    private val bootSession: OtpBootSession,
) : ViewModel() {
    private val _state = MutableStateFlow(restore())
    val state: StateFlow<SignupState> = _state.asStateFlow()
    private var countdown: Job? = null

    init {
        handle.get<Long>(KEY_DEADLINE)?.let(::startCountdown)
    }

    /**
     * Process-death restore. Only step, agreed terms, phone, ID and the challenge deadline survive;
     * password, confirm, code and the verified phone are never persisted, so a step past Phone falls back to Phone.
     */
    private fun restore(): SignupState {
        val step = SignupStep.entries.firstOrNull { it.name == handle.get<String>(KEY_STEP) } ?: SignupStep.Terms
        val phone = handle.get<String>(KEY_PHONE).orEmpty()
        // A deadline can look valid after reboot, so require a matching boot as well as a plausible lifetime.
        val sameBoot = bootSession.id != null && handle.get<Int>(KEY_BOOT) == bootSession.id
        val deadline = handle.get<Long>(KEY_DEADLINE)?.takeIf { sameBoot && OtpCountdown.remainingSec(it) <= OTP_SECONDS }
        if (deadline == null) {
            handle.remove<Long>(KEY_DEADLINE) // init then starts no countdown
            handle.remove<Int>(KEY_BOOT)
        }
        return SignupState(
            step = if (step > SignupStep.Phone) SignupStep.Phone else step,
            agreed = handle.get<ArrayList<String>>(KEY_AGREED).orEmpty().mapNotNull { n -> Term.entries.firstOrNull { it.name == n } }.toSet(),
            phone = phone,
            id = handle.get<String>(KEY_ID).orEmpty(),
            challengePhone = phone.takeIf { deadline != null && it.isNotEmpty() },
            remainingSec = deadline?.let(OtpCountdown::remainingSec) ?: 0,
        )
    }

    private fun edit(f: (SignupState) -> SignupState) {
        _state.update(f)
        _state.value.let {
            handle[KEY_STEP] = it.step.name
            handle[KEY_AGREED] = ArrayList(it.agreed.map(Term::name))
            handle[KEY_PHONE] = it.phone
            handle[KEY_ID] = it.id
        }
    }

    /** The UI countdown is derived from [deadline] each tick, so delays or background time never add seconds. */
    private fun startCountdown(deadline: Long) {
        handle[KEY_BOOT] = bootSession.id
        handle[KEY_DEADLINE] = deadline
        countdown?.cancel()
        countdown = viewModelScope.launch {
            while (true) {
                val left = OtpCountdown.remainingSec(deadline)
                _state.update { it.copy(remainingSec = left) }
                if (left == 0) break
                delay(1000)
            }
        }
    }

    private fun stopCountdown() {
        countdown?.cancel()
        handle.remove<Long>(KEY_DEADLINE)
        handle.remove<Int>(KEY_BOOT)
    }

    // Terms
    fun toggleAll() = edit { it.copy(agreed = if (it.allAgreed) emptySet() else Term.entries.toSet()) }
    fun toggle(term: Term) = edit { it.copy(agreed = if (term in it.agreed) it.agreed - term else it.agreed + term) }
    fun view(term: Term?) = edit { it.copy(viewing = term) }

    fun next() {
        val s = _state.value
        if (s.step == SignupStep.Terms && s.termsOk) edit { it.copy(step = SignupStep.Phone) }
    }

    /** Returns false at the first step so the caller can leave signup. */
    fun back(): Boolean {
        val s = _state.value
        if (s.submitting) return true
        when (s.step) {
            SignupStep.Terms -> return false
            SignupStep.Phone -> {
                // Same as Account -> Phone: leaving the step drops the challenge, so a late requestOtp cannot attach one to Terms.
                stopCountdown()
                edit { it.copy(step = SignupStep.Terms, challengePhone = null, code = "", remainingSec = 0) }
            }
            SignupStep.Account -> {
                // Re-verification required: drop the frozen challenge, code, timer, the verified phone and typed passwords.
                stopCountdown()
                edit { it.copy(step = SignupStep.Phone, challengePhone = null, code = "", remainingSec = 0, verifiedPhone = null, password = "", confirm = "") }
            }
            SignupStep.Done -> return false
        }
        return true
    }

    // Phone (same client rules as PhoneLoginViewModel; the server must still verify the code)
    fun onPhone(v: String) {
        val digits = v.filter(Char::isDigit).take(11)
        val s0 = _state.value
        val invalidate = s0.challengePhone.let { it != null && it != digits }
        if (invalidate) stopCountdown()
        edit {
            val base = if (invalidate) it.copy(phone = digits, challengePhone = null, code = "", remainingSec = 0, phoneError = null, message = null)
                else it.copy(phone = digits, phoneError = null, message = null)
            // A verification only ever covers the exact number it was made for.
            if (base.verifiedPhone != null && base.verifiedPhone != digits) base.copy(verifiedPhone = null) else base
        }
    }

    fun onCode(v: String) = edit { it.copy(code = v.filter(Char::isDigit).take(6), message = null) }

    fun sendCode() {
        val s = _state.value
        if (s.step != SignupStep.Phone || s.sending) return
        val phone = AuthValidation.normalizePhone(s.phone)
            ?: return edit { it.copy(phoneError = "010으로 시작하는 휴대폰 번호 11자리를 입력해 주세요") }
        edit { it.copy(sending = true, message = null) }
        viewModelScope.launch {
            val result = try {
                auth.requestOtp(phone)
            } catch (e: CancellationException) {
                edit { it.copy(sending = false) }
                throw e
            } catch (e: Exception) {
                edit { it.copy(sending = false, message = GENERIC_ERROR) }
                return@launch
            }
            if (result is AuthResult.CodeSent && _state.value.phone == phone && _state.value.step == SignupStep.Phone) {
                edit { it.copy(sending = false, challengePhone = phone, code = "") }
                startCountdown(OtpCountdown.deadline())
            } else {
                edit { it.copy(sending = false, message = if (result is AuthResult.Unavailable) UNAVAILABLE_MESSAGE else null) }
            }
        }
    }

    /** DEMO: client-side check only (challenge for this phone, 6 digits, not expired). No server verification exists yet. */
    fun verify() {
        val s = _state.value
        if (s.step != SignupStep.Phone || s.sending || !s.canVerify) return
        // remainingSec is only the last tick; a stalled ticker must not let an expired challenge through.
        if (handle.get<Long>(KEY_DEADLINE).let { it == null || OtpCountdown.remainingSec(it) == 0 }) return _state.update { it.copy(remainingSec = 0) }
        stopCountdown()
        edit { it.copy(verifiedPhone = s.phone, step = SignupStep.Account) }
    }

    // Account
    // Edits are ignored while submitting: the submitted identity is final for this attempt.
    fun onId(v: String) { if (!_state.value.submitting) edit { it.copy(id = v.trim().take(AuthValidation.MAX_ID_INPUT), message = null) } }
    // Passwords are kept exactly as typed: no trimming or truncation.
    fun onPassword(v: String) { if (!_state.value.submitting) edit { it.copy(password = v, message = null) } }
    fun onConfirm(v: String) { if (!_state.value.submitting) edit { it.copy(confirm = v, message = null) } }

    fun submit(role: UserRole) {
        val s = _state.value
        val phone = s.verifiedPhone
        // The VM owns the invariants, not the UI: account step, required terms, verification of the current number, valid fields, one attempt.
        if (s.step != SignupStep.Account || s.submitting || !s.termsOk || !s.canSubmit) return
        if (phone == null || phone != AuthValidation.normalizePhone(s.phone)) return
        val submittedId = s.id
        edit { it.copy(submitting = true, message = null) }
        viewModelScope.launch {
            val result = try {
                auth.signup(role, phone, submittedId, s.password)
            } catch (e: CancellationException) {
                edit { it.copy(submitting = false) }
                throw e
            } catch (e: Exception) {
                edit { it.copy(submitting = false, message = GENERIC_ERROR) }
                return@launch
            }
            // No signup API yet: the fake answers Unavailable and the completion screen is shown as a labelled demo.
            edit {
                // Done shows the submitted identity and keeps no credentials in memory.
                if (result is AuthResult.Unavailable) it.copy(submitting = false, step = SignupStep.Done, id = submittedId, password = "", confirm = "")
                else it.copy(submitting = false, message = GENERIC_ERROR)
            }
        }
    }
}

private const val KEY_STEP = "signup_step"
private const val KEY_AGREED = "signup_agreed"
private const val KEY_PHONE = "signup_phone"
private const val KEY_ID = "signup_id"
private const val KEY_DEADLINE = "signup_challenge_deadline"
private const val KEY_BOOT = "signup_challenge_boot"

@Composable
fun SignupRoute(role: UserRole, onChangeRole: () -> Unit, onExit: () -> Unit, onFinished: () -> Unit, vm: SignupViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    // Back on Done leaves the same way as the CTA instead of returning to the screen below signup.
    val back = { if (!vm.back()) { if (s.step == SignupStep.Done) onFinished() else onExit() } }
    androidx.activity.compose.BackHandler(onBack = back)
    when (s.step) {
        SignupStep.Terms -> TermsStep(s, role, back, vm::toggleAll, vm::toggle, vm::view, onChangeRole, vm::next)
        SignupStep.Phone -> PhoneStep(s, back, vm::onPhone, vm::onCode, vm::sendCode, vm::verify)
        SignupStep.Account -> AccountStep(s, back, vm::onId, vm::onPassword, vm::onConfirm) { vm.submit(role) }
        SignupStep.Done -> DoneStep(s, role, onFinished)
    }
}

// ---- shared pieces ----

@Composable
private fun Icon(@DrawableRes id: Int, size: Int, tint: Color, modifier: Modifier = Modifier, contentDescription: String? = null) =
    Image(painterResource(id), contentDescription, modifier.size(size.dp), colorFilter = ColorFilter.tint(tint))

/** v3/TopBar + progress (743:2989 / 743:2997) above a scrollable body and a pinned bottom CTA. */
@Composable
private fun SignupScaffold(
    step: SignupStep,
    onBack: () -> Unit,
    bottom: @Composable ColumnScope.() -> Unit,
    body: @Composable ColumnScope.() -> Unit,
) {
    val c = Ds.colors
    Column(Modifier.fillMaxSize().background(c.bg).safeDrawingPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(Modifier.size(48.dp).clickable(role = Role.Button, onClick = onBack), Alignment.Center) {
                Icon(R.drawable.signup_ic_back, 24, c.text, contentDescription = "뒤로 가기")
            }
            Text("회원가입", style = DsType.heading, color = c.text, modifier = Modifier.weight(1f).semantics { heading() })
        }
        Column(Modifier.padding(16.dp, 4.dp, 16.dp, 0.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val index = step.ordinal + 1
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                Text(step.label, style = DsType.captionMedium, color = c.textSub)
                Text("$index/4", style = DsType.captionMedium, color = c.pointText)
            }
            Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(c.surface)) {
                Box(Modifier.fillMaxWidth(index / 4f).fillMaxHeight().clip(RoundedCornerShape(2.dp)).background(c.point))
            }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp, 24.dp, 16.dp, 0.dp), content = body)
        Column(Modifier.padding(16.dp, 12.dp, 16.dp, 24.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp), content = bottom)
    }
}

/** Single-line hint under a field: ✓ in text colour, ✗ in danger, or a neutral rule in text-sub. */
@Composable
private fun Hint(text: String, ok: Boolean?) {
    val c = Ds.colors
    val (prefix, color) = when (ok) { true -> "✓ " to c.text; false -> "✗ " to c.danger; null -> "" to c.textSub }
    Text(prefix + text, style = DsType.caption, color = color, modifier = Modifier.fillMaxWidth())
}

@Composable
private fun Note(title: String, body: String) {
    val c = Ds.colors
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(DsRadius.sm)).background(c.surface).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = DsType.captionMedium, color = c.text)
        Text(body, style = DsType.caption, color = c.textSub)
    }
}

/** v3/Checkbox (840:90654 / 840:90656). */
@Composable
private fun Checkbox(checked: Boolean) {
    val c = Ds.colors
    if (checked) Box(Modifier.size(24.dp).clip(CircleShape).background(c.point), Alignment.Center) { Icon(R.drawable.signup_ic_check, 16, c.onPoint) }
    else Box(Modifier.size(24.dp).clip(RoundedCornerShape(7.dp)).background(c.surfaceRaised).border(1.5.dp, c.lineStrong, RoundedCornerShape(7.dp)))
}

// ---- COM-01-C 약관 동의 (1/4) ----

@Composable
private fun TermsStep(
    s: SignupState, role: UserRole, onBack: () -> Unit, onAll: () -> Unit, onToggle: (Term) -> Unit,
    onView: (Term?) -> Unit, onChangeRole: () -> Unit, onNext: () -> Unit,
) {
    val c = Ds.colors
    SignupScaffold(SignupStep.Terms, onBack, bottom = { DsPrimaryButton("다음", onNext, enabled = s.termsOk) }) {
        Text("약관에 동의해 주세요", style = DsType.title, color = c.text)
        Spacer(Modifier.height(12.dp))
        Column {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(DsRadius.sm)).background(c.surface)
                .toggleable(s.allAgreed, role = Role.Checkbox) { onAll() }.padding(16.dp, 14.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Checkbox(s.allAgreed)
                Text("전체 약관에 모두 동의합니다", style = DsType.bodyMedium, color = c.text, modifier = Modifier.weight(1f))
            }
            Spacer(Modifier.height(4.dp))
            Term.entries.forEach { t ->
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f).heightIn(min = 48.dp).toggleable(t in s.agreed, role = Role.Checkbox) { onToggle(t) }.padding(start = 16.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Checkbox(t in s.agreed)
                        Text(t.label, style = DsType.body, color = c.text)
                    }
                    if (t.viewable) Box(Modifier.size(48.dp).clickable(role = Role.Button, onClickLabel = "${t.label} 보기") { onView(t) }, Alignment.Center) {
                        Text("보기", style = DsType.caption, color = c.textSub)
                    }
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        Text("가입 유형", style = DsType.heading, color = c.text)
        Spacer(Modifier.height(4.dp))
        // Decision 2026-10-26: unified wording "나중에 바꿀 수 있다" (Figma said 가입 후에는 바꿀 수 없어요).
        Text("처음 화면에서 고른 유형으로 가입해요. 나중에 설정 > 계정 전환에서 바꿀 수 있어요.", style = DsType.caption, color = c.textSub)
        Spacer(Modifier.height(8.dp))
        val provider = role == UserRole.PROVIDER
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(DsRadius.sm)).background(c.surface).padding(start = 16.dp, end = 8.dp, top = 14.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(if (provider) "공간 제공자로 가입해요" else "창작자로 가입해요", style = DsType.heading, color = c.text)
                Text(if (provider) "내 공간을 창작자에게 단기 대관해요" else "빈 공간에서 전시·팝업·모임을 열어요", style = DsType.caption, color = c.textSub)
            }
            Box(Modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onChangeRole).padding(horizontal = 8.dp), Alignment.Center) {
                Text("유형 바꾸기", style = DsType.label, color = c.pointText)
            }
        }
    }
    s.viewing?.let { t ->
        // Terms bodies come from operations documents (Docs: 약관 본문은 예시 문구); none are available yet.
        AlertDialog(
            onDismissRequest = { onView(null) },
            title = { Text(t.label.removePrefix("[필수] ").removePrefix("[선택] ")) },
            text = { Text("약관 본문은 운영 문서가 확정되면 이곳에 보여 드려요.") },
            confirmButton = { TextButton({ onView(null) }) { Text("닫기", color = c.text) } },
        )
    }
}

// ---- COM-01-D 휴대폰 인증 (2/4) ----

@Composable
private fun PhoneStep(s: SignupState, onBack: () -> Unit, onPhone: (String) -> Unit, onCode: (String) -> Unit, onSend: () -> Unit, onVerify: () -> Unit) {
    val c = Ds.colors
    SignupScaffold(SignupStep.Phone, onBack, bottom = {
        Text("휴대폰 번호는 본인 확인과 신청 결과 알림에만 사용해요. 시범 운영이 끝나면 파기돼요.", style = DsType.caption, color = c.textSub,
            modifier = Modifier.fillMaxWidth())
        DsPrimaryButton("인증 완료", onVerify, enabled = s.canVerify)
    }) {
        Text("휴대폰 번호로\n인증번호를 받아 주세요", style = DsType.display, color = c.text)
        Spacer(Modifier.height(16.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            DsTextField("휴대폰 번호", s.phone, onPhone, placeholder = "010-1234-5678", error = s.phoneError,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), visualTransformation = PhoneHyphens)
            Row(Modifier.fillMaxWidth(), Arrangement.End) {
                Box(Modifier.heightIn(min = 48.dp).clickable(enabled = !s.sending, role = Role.Button, onClick = onSend).padding(start = 8.dp), Alignment.CenterEnd) {
                    Text(if (s.codeSent) "재전송" else "인증요청", style = DsType.label, color = if (s.sending) c.textSub else c.pointText)
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            DsTextField("인증번호 6자리", s.code, onCode, placeholder = "000000", enabled = s.codeSent,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword))
            if (s.codeSent) Row(Modifier.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    if (s.remainingSec > 0) Hint("인증번호를 요청했어요", true) else Hint("입력 시간이 지났어요. 재전송해 주세요", false)
                }
                Text("남은 시간 %d:%02d".format(s.remainingSec / 60, s.remainingSec % 60), style = DsType.label, color = c.pointText)
            }
        }
        Spacer(Modifier.height(16.dp))
        // Truthful demo copy: no SMS is sent and no resend interval is promised until the OTP API defines one.
        Note("문자가 오지 않나요?", "스팸 문자함을 먼저 확인해 주세요. 개발용 화면이라 지금은 실제 문자가 발송되지 않아요.")
        s.message?.let { Spacer(Modifier.height(12.dp)); DsFakeDataBanner(it) }
    }
}

// ---- COM-01-E 로그인 계정 설정 (3/4), incl. 비밀번호 규칙 미충족 ----

@Composable
private fun AccountStep(s: SignupState, onBack: () -> Unit, onId: (String) -> Unit, onPassword: (String) -> Unit, onConfirm: (String) -> Unit, onSubmit: () -> Unit) {
    val c = Ds.colors
    SignupScaffold(SignupStep.Account, onBack, bottom = {
        Note("가입 후 로그인 방법", "휴대폰 인증번호 또는 지금 만든 아이디·비밀번호로 로그인할 수 있어요.")
        Spacer(Modifier.height(4.dp))
        DsPrimaryButton("회원가입 완료", onSubmit, enabled = s.canSubmit, loading = s.submitting)
    }) {
        Text("아이디와 비밀번호를\n만들어 주세요", style = DsType.display, color = c.text)
        Spacer(Modifier.height(16.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            DsTextField("아이디", s.id, onId)
            // Availability needs the server; never claim "사용 가능한 아이디예요" from a fake.
            if (s.id.isNotBlank()) Hint("아이디 중복 확인은 서버 연결 후에 할 수 있어요", null)
        }
        Spacer(Modifier.height(16.dp))
        val pw = s.passwordCheck
        val typed = s.password.isNotEmpty()
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            DsTextField("비밀번호", s.password, onPassword, errorBorder = typed && !pw.ok,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), visualTransformation = PasswordVisualTransformation())
            Hint("8~20자 영문·숫자·특수문자 조합", if (typed) pw.lengthAndMix else null)
            if (typed && !pw.differsFromId) Hint("아이디와 다른 비밀번호를 사용해 주세요", false)
            else Hint("아이디와 다른 비밀번호", if (typed) pw.differsFromId else null)
        }
        Spacer(Modifier.height(16.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val typedConfirm = s.confirm.isNotEmpty()
            DsTextField("비밀번호 확인", s.confirm, onConfirm, errorBorder = typedConfirm && !s.confirmMatches,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), visualTransformation = PasswordVisualTransformation())
            if (typedConfirm) Hint(if (s.confirmMatches) "비밀번호가 일치해요" else "비밀번호가 일치하지 않아요", s.confirmMatches)
        }
        s.message?.let { Spacer(Modifier.height(12.dp)); DsFakeDataBanner(it) }
    }
}

// ---- COM-01-F 가입 완료 ----

@Composable
private fun DoneStep(s: SignupState, role: UserRole, onFinished: () -> Unit) {
    val c = Ds.colors
    val provider = role == UserRole.PROVIDER
    Column(Modifier.fillMaxSize().background(c.bg).safeDrawingPadding()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp, 60.dp, 16.dp, 0.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)) {
            Box(Modifier.size(80.dp).clip(CircleShape).background(c.pointTint), Alignment.Center) { Icon(R.drawable.signup_ic_party, 36, c.point) }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("가입을 축하해요!", style = DsType.display, color = c.text, modifier = Modifier.semantics { heading() })
                Text(if (provider) "다시, 시흥의 제공자로 함께해요." else "다시, 시흥의 창작자로 함께해요.", style = DsType.body, color = c.textSub)
            }
            DsFakeDataBanner("개발용 화면이에요 · 서버 연결 전이라 실제 계정은 만들어지지 않았어요")
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(DsRadius.card)).background(c.surface).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SummaryRow("아이디", s.id)
                SummaryRow("휴대폰 번호", AuthValidation.formatPhone(s.verifiedPhone.orEmpty()))
                SummaryRow("회원 유형", if (provider) "제공자" else "창작자")
            }
            Text("이렇게 시작해 보세요", style = DsType.heading, color = c.text)
            Column {
                val steps = if (provider) listOf(
                    "첫 공간 등록하기" to "빈 상가 정보와 권한 증빙을 올려요",
                    "검수 결과 받기" to "영업일 1~2일 안에 알림으로 알려 드려요",
                    "신청 받고 승인하기" to "창작자 신청을 검토하고 대화로 조건을 맞춰요",
                ) else listOf(
                    "공간 둘러보기" to "정왕·거북섬·배곧의 빈 상가를 지도에서 찾아요",
                    "관심 공간 찜하기" to "마음에 드는 공간을 저장하고 비교해요",
                    "커뮤니티 둘러보기" to "비품 대여·공동 기획 글을 확인해요",
                )
                // ponytail: display-only rows; their destinations (USR-01, REG, NOTI) are not in this graph yet.
                steps.forEach { (title, sub) ->
                    Row(Modifier.fillMaxWidth().padding(end = 8.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(title, style = DsType.bodyMedium, color = c.text)
                            Text(sub, style = DsType.caption, color = c.textSub)
                        }
                        Box(Modifier.size(48.dp), Alignment.Center) { Icon(R.drawable.signup_ic_chevron, 24, c.textSub) }
                    }
                }
            }
        }
        Column(Modifier.padding(16.dp, 12.dp, 16.dp, 24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            DsPrimaryButton(if (provider) "내 공간 관리 시작하기" else "서비스 시작하기", onFinished)
            Text("개인정보 처리방침 · 서비스 이용약관", style = DsType.caption, color = c.textSub, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun SummaryRow(label: String, value: String) {
    val c = Ds.colors
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Text(label, style = DsType.caption, color = c.textSub)
        Text(value, style = DsType.bodyMedium, color = c.text)
    }
}
