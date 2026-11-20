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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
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

enum class SignupStep(val label: String) { Terms("약관 동의"), Account("계정 정보"), Done("") }

internal enum class SignupBackAction { Ignore, PreviousStep, ConfirmExit, Finish }

data class SignupState(
    val step: SignupStep = SignupStep.Terms,
    val agreed: Set<Term> = emptySet(),
    val viewing: Term? = null,
    val email: String = "",
    val name: String = "",
    val phone: String = "",
    val password: String = "",
    val confirm: String = "",
    val submitting: Boolean = false,
    val message: String? = null,
    /** The bound repository is the labelled debug fake: nothing is really created. */
    val demo: Boolean = false,
) {
    val termsOk get() = Term.entries.filter { it.required }.all { it in agreed }
    val allAgreed get() = agreed.size == Term.entries.size
    val passwordCheck get() = AuthValidation.checkPassword(password)
    val confirmMatches get() = confirm.isNotEmpty() && confirm == password
    val canSubmit get() = AuthValidation.isEmail(email) && AuthValidation.isName(name) &&
        AuthValidation.normalizePhone(phone) != null && passwordCheck.ok && confirmMatches
    override fun toString() = "SignupState(step=$step, submitting=$submitting)" // never print passwords (audit F2)
}

@HiltViewModel
class SignupViewModel @Inject constructor(private val auth: AuthRepository, private val handle: SavedStateHandle) : ViewModel() {
    private val _state = MutableStateFlow(restore())
    val state: StateFlow<SignupState> = _state.asStateFlow()

    private fun restore(): SignupState {
        // Old OTP challenges never participate in the MVP signup flow.
        handle.remove<String>("signup_id")
        handle.remove<Long>("signup_challenge_deadline")
        handle.remove<Int>("signup_challenge_boot")
        val savedStep = handle.get<String>(KEY_STEP)
        return SignupState(
            step = if (savedStep in setOf("Phone", "Account", "Done")) SignupStep.Account else SignupStep.Terms,
            agreed = handle.get<ArrayList<String>>(KEY_AGREED).orEmpty().mapNotNull { n -> Term.entries.firstOrNull { it.name == n } }.toSet(),
            email = handle.get<String>(KEY_EMAIL).orEmpty(),
            name = handle.get<String>(KEY_NAME).orEmpty(),
            phone = handle.get<String>(KEY_PHONE).orEmpty(),
            demo = auth.isDemo,
        )
    }
    private fun edit(f: (SignupState) -> SignupState) {
        _state.update(f)
        _state.value.let {
            handle[KEY_STEP] = it.step.name
            handle[KEY_AGREED] = ArrayList(it.agreed.map(Term::name))
            handle[KEY_EMAIL] = it.email; handle[KEY_NAME] = it.name; handle[KEY_PHONE] = it.phone
        }
    }
    fun toggleAll() { if (!_state.value.submitting) edit { it.copy(agreed = if (it.allAgreed) emptySet() else Term.entries.toSet()) } }
    fun toggle(term: Term) { if (!_state.value.submitting) edit { it.copy(agreed = if (term in it.agreed) it.agreed - term else it.agreed + term) } }
    fun view(term: Term?) = edit { it.copy(viewing = term) }
    fun next() { if (_state.value.step == SignupStep.Terms && _state.value.termsOk) edit { it.copy(step = SignupStep.Account) } }
    fun back(): Boolean {
        if (_state.value.submitting) return true
        if (_state.value.step != SignupStep.Account) return false
        edit { it.copy(step = SignupStep.Terms, password = "", confirm = "", message = null) }
        return true
    }
    /** Back from a covered/transitioning entry cannot mutate the draft or request exit. */
    internal fun requestBack(active: Boolean): SignupBackAction {
        if (!active || _state.value.submitting) return SignupBackAction.Ignore
        return when (_state.value.step) {
            SignupStep.Account -> { back(); SignupBackAction.PreviousStep }
            SignupStep.Terms -> SignupBackAction.ConfirmExit
            SignupStep.Done -> SignupBackAction.Finish
        }
    }
    // Input caps keep SavedStateHandle bounded (audit F5). Name and password allow max+1 so their errors still show.
    fun onEmail(v: String) { if (!_state.value.submitting) edit { it.copy(email = v.trim().take(254), message = null) } }
    fun onName(v: String) { if (!_state.value.submitting) edit { it.copy(name = v.take(31), message = null) } }
    fun onPhone(v: String) { if (!_state.value.submitting) edit { it.copy(phone = v.filter(Char::isDigit).take(11), message = null) } }
    fun onPassword(v: String) { if (!_state.value.submitting) edit { it.copy(password = v.take(65), message = null) } }
    fun onConfirm(v: String) { if (!_state.value.submitting) edit { it.copy(confirm = v.take(65), message = null) } }

    fun submit(role: UserRole) {
        val s = _state.value
        if (s.step != SignupStep.Account || s.submitting || !s.termsOk || !s.canSubmit) return
        val phone = AuthValidation.normalizePhone(s.phone) ?: return
        edit { it.copy(submitting = true, message = null) }
        viewModelScope.launch {
            val result = try { auth.signup(role, s.email, s.password, s.name, phone) }
            catch (e: CancellationException) { edit { it.copy(submitting = false) }; throw e }
            catch (e: Exception) { edit { it.copy(submitting = false, message = GENERIC_ERROR) }; return@launch }
            edit {
                when (result) {
                    // Unavailable is the labelled debug preview, never a successful signup. Neither case signs in.
                    AuthResult.Success, AuthResult.Unavailable -> it.copy(step = SignupStep.Done, submitting = false, password = "", confirm = "")
                    is AuthResult.Failed -> it.copy(submitting = false, message = result.userMessage())
                    else -> it.copy(submitting = false, message = GENERIC_ERROR)
                }
            }
        }
    }
}
private const val KEY_STEP = "signup_step"
private const val KEY_AGREED = "signup_agreed"
private const val KEY_EMAIL = "signup_email"
private const val KEY_NAME = "signup_name"
private const val KEY_PHONE = "signup_phone"

@Composable
fun SignupRoute(
    role: UserRole, onChangeRole: () -> Unit, onExit: () -> Unit, onFinished: () -> Unit,
    /** Host-provided viewer for a term's real document; null keeps the built-in "not available yet" dialog. */
    onViewTerm: ((Term) -> Unit)? = null,
    onOpenPrivacy: (() -> Unit)? = null,
    onOpenTerms: (() -> Unit)? = null,
    vm: SignupViewModel = hiltViewModel(),
    canInteract: () -> Boolean = { true },
) {
    val s by vm.state.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val lifecycleState by lifecycle.currentStateAsState()
    var confirmingExit by rememberSaveable { mutableStateOf(false) }
    val active = { canInteract() && lifecycle.currentState == Lifecycle.State.RESUMED }
    val back = {
        when (vm.requestBack(active())) {
            SignupBackAction.ConfirmExit -> confirmingExit = true
            SignupBackAction.Finish -> onFinished()
            SignupBackAction.Ignore, SignupBackAction.PreviousStep -> Unit
        }
    }
    // Read the observable lifecycle first. If canInteract() short-circuits this read while STARTED,
    // Compose never observes ON_RESUME and the NavHost can pop signup instead of invoking this handler.
    val resumed = lifecycleState == Lifecycle.State.RESUMED
    androidx.activity.compose.BackHandler(enabled = resumed && canInteract(), onBack = back)
    if (confirmingExit) {
        AlertDialog(
            onDismissRequest = { confirmingExit = false },
            title = { Text("회원가입을 종료할까요?") },
            text = { Text("종료하면 작성 중인 가입 정보가 사라져요.") },
            confirmButton = { TextButton(onClick = {
                if (active()) { confirmingExit = false; onExit() }
            }) { Text("가입 종료") } },
            dismissButton = { TextButton(onClick = { confirmingExit = false }) { Text("계속 가입하기") } },
        )
    }
    when (s.step) {
        SignupStep.Terms -> TermsStep(s, role, back, vm::toggleAll, vm::toggle, { t -> if (t != null && onViewTerm != null) onViewTerm(t) else vm.view(t) }, { if (active()) onChangeRole() }, vm::next)
        SignupStep.Account -> AccountStep(s, back, vm::onEmail, vm::onPassword, vm::onConfirm, vm::onName, vm::onPhone) { vm.submit(role) }
        SignupStep.Done -> DoneStep(s, role, onFinished, onOpenPrivacy, onOpenTerms)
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
                Text("$index/3", style = DsType.captionMedium, color = c.pointText)
            }
            Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(c.surface)) {
                Box(Modifier.fillMaxWidth(index / 3f).fillMaxHeight().clip(RoundedCornerShape(2.dp)).background(c.point))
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

// ---- MVP account fields ----

@Composable
private fun AccountStep(s: SignupState, onBack: () -> Unit, onEmail: (String) -> Unit, onPassword: (String) -> Unit, onConfirm: (String) -> Unit, onName: (String) -> Unit, onPhone: (String) -> Unit, onSubmit: () -> Unit) {
    val c = Ds.colors
    SignupScaffold(SignupStep.Account, onBack, bottom = {
        if (s.demo) DsFakeDataBanner(DEMO_AUTH_NOTICE)
        DsPrimaryButton(if (s.demo) "가입 정보 확인" else "가입하기", onSubmit, enabled = s.canSubmit, loading = s.submitting)
    }) {
        Text("계정 정보를\n입력해 주세요", style = DsType.display, color = c.text)
        Spacer(Modifier.height(16.dp))
        // The email error waits until the field is left once, so it never flashes on the first typed character.
        // (Submit is disabled while invalid, so leaving the field is the only path to a visible error.)
        var emailLeft by rememberSaveable { mutableStateOf(false) }
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            DsTextField("이메일", s.email, onEmail, enabled = !s.submitting,
                modifier = Modifier.onFocusChanged { if (!it.hasFocus && s.email.isNotEmpty()) emailLeft = true },
                error = if (emailLeft && !AuthValidation.isEmail(s.email)) "올바른 이메일을 254자 이내로 입력해 주세요" else null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                DsTextField("비밀번호", s.password, onPassword, enabled = !s.submitting, errorBorder = s.password.isNotEmpty() && !s.passwordCheck.ok,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), visualTransformation = PasswordVisualTransformation())
                Hint("영문과 숫자를 포함해 8~64자", s.passwordCheck.ok.takeIf { s.password.isNotEmpty() })
            }
            DsTextField("비밀번호 확인", s.confirm, onConfirm, enabled = !s.submitting,
                error = if (s.confirm.isNotEmpty() && !s.confirmMatches) "비밀번호가 일치하지 않아요" else null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), visualTransformation = PasswordVisualTransformation())
            DsTextField("이름", s.name, onName, enabled = !s.submitting,
                error = if (s.name.isNotEmpty() && !AuthValidation.isName(s.name)) "이름을 30자 이내로 입력해 주세요" else null)
            DsTextField("휴대폰 번호", s.phone, { onPhone(it.filter { ch -> ch in '0'..'9' }) }, enabled = !s.submitting,
                error = if (s.phone.isNotEmpty() && AuthValidation.normalizePhone(s.phone) == null) "휴대폰 번호 형식을 확인해 주세요" else null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), visualTransformation = PhoneHyphens)
        }
        s.message?.let { Spacer(Modifier.height(12.dp)); DsFakeDataBanner(it) }
    }
}

// ---- COM-01-F 가입 완료 ----

@Composable
private fun DoneStep(
    s: SignupState,
    role: UserRole,
    onFinished: () -> Unit,
    onOpenPrivacy: (() -> Unit)? = null,
    onOpenTerms: (() -> Unit)? = null,
) {
    val c = Ds.colors
    val provider = role == UserRole.PROVIDER
    Column(Modifier.fillMaxSize().background(c.bg).safeDrawingPadding()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp, 60.dp, 16.dp, 0.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)) {
            Box(Modifier.size(80.dp).clip(CircleShape).background(c.pointTint), Alignment.Center) { Icon(R.drawable.signup_ic_party, 36, c.point) }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (s.demo) "가입 정보 확인" else "가입이 완료되었어요", style = DsType.display, color = c.text, modifier = Modifier.semantics { heading() })
                Text(if (s.demo) "실제 가입은 서버 연결 후 가능해요." else "가입한 이메일로 로그인해 주세요.", style = DsType.body, color = c.textSub)
            }
            if (s.demo) DsFakeDataBanner("개발용 화면이에요 · 서버 연결 전이라 실제 계정은 만들어지지 않았어요")
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(DsRadius.card)).background(c.surface).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SummaryRow("이메일", s.email)
                SummaryRow("이름", s.name)
                SummaryRow("휴대폰 번호", AuthValidation.formatPhone(s.phone))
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
            DsPrimaryButton("로그인 화면으로", onFinished)
            LegalFooterLinks(onOpenPrivacy = onOpenPrivacy, onOpenTerms = onOpenTerms)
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
