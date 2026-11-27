package com.dasisiheung.android.feature.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dasisiheung.android.core.data.UserRole
import com.dasisiheung.android.core.ui.DasiTheme
import com.dasisiheung.android.core.ui.Ds
import com.dasisiheung.android.core.ui.DsAppIcon
import com.dasisiheung.android.core.ui.DsFakeDataBanner
import com.dasisiheung.android.core.ui.DsOutlineButton
import com.dasisiheung.android.core.ui.DsPrimaryButton
import com.dasisiheung.android.core.ui.DsRadius
import com.dasisiheung.android.core.ui.DsSegmented
import com.dasisiheung.android.core.ui.DsTextField
import com.dasisiheung.android.core.ui.DsType
import com.dasisiheung.android.core.data.AuthValidation
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation

/** Scrolling body + pinned bottom area, per Figma annotation (fixed 780 height is mock-only). */
@Composable
private fun AuthScaffold(topPadding: Int = 48, bottom: @Composable ColumnScope.() -> Unit, body: @Composable ColumnScope.() -> Unit) {
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    Column(
        Modifier.fillMaxSize().background(Ds.colors.bg).safeDrawingPadding().imePadding()
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                focusManager.clearFocus()
                keyboard?.hide()
            },
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = topPadding.dp),
        ) {
            DsAppIcon()
            body()
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
            content = bottom,
        )
    }
}

@Composable
private fun Headline(title: String, sub: String) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = DsType.display, color = Ds.colors.text)
        Text(sub, style = DsType.body, color = Ds.colors.textSub)
    }
}

/** Visible on login screens while auth is the local debug fake (no server, no session). */
const val DEMO_AUTH_NOTICE = "개발용 화면이에요 · 실제 인증 서버와 연결되어 있지 않아요"

// ---- COM-00 첫 실행 · 이용 유형 선택 (802:12876 / provider selected 812:2488) ----

/** Startup error when the stored role could not be read (audit S1). Retry re-subscribes the read. */
@Composable
fun StartupErrorScreen(onRetry: () -> Unit) {
    AuthScaffold(bottom = { DsPrimaryButton("다시 시도", onClick = onRetry) }) {
        Headline("저장된 정보를 불러오지 못했어요", "잠시 후 다시 시도해 주세요")
    }
}

/** Role handed to signup: the COM-00 confirmation from this session wins over the stored role, which may lag
 * behind a slow or failed read. null = unknown; the host returns to COM-00 rather than defaulting (audit R1). */
fun signupRole(confirmed: UserRole?, saved: UserRole?): UserRole? = confirmed ?: saved

@Composable
fun RoleSelectionRoute(
    onConfirmed: (UserRole) -> Unit, vm: RoleViewModel = hiltViewModel(),
    onBack: (() -> Unit)? = null, initialRole: UserRole? = null,
) {
    val error by vm.error.collectAsStateWithLifecycle()
    val confirmed by vm.confirmed.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val lifecycleState by lifecycle.currentStateAsState()
    val latestConfirmed by rememberUpdatedState(onConfirmed)
    // Results arriving during a transition wait until this entry is fully resumed.
    LaunchedEffect(confirmed, lifecycleState) {
        if (lifecycle.currentState == Lifecycle.State.RESUMED) {
            confirmed?.let { latestConfirmed(it); vm.consumed() }
        }
    }
    val active = lifecycleState == Lifecycle.State.RESUMED
    RoleSelectionScreen(error = error, onStart = {
        if (lifecycle.currentState == Lifecycle.State.RESUMED) vm.confirm(it)
    }, onBack = onBack?.let { back -> { if (lifecycle.currentState == Lifecycle.State.RESUMED) back() } },
        initialRole = initialRole, backEnabled = active)
}

@Composable
fun RoleSelectionScreen(
    error: String? = null, onStart: (UserRole) -> Unit,
    onBack: (() -> Unit)? = null, initialRole: UserRole? = null, backEnabled: Boolean = true,
) {
    var role by rememberSaveable { mutableStateOf(initialRole ?: UserRole.CREATOR) }
    androidx.activity.compose.BackHandler(enabled = onBack != null && backEnabled) { onBack?.invoke() }
    AuthScaffold(
        topPadding = 40,
        bottom = {
            DsPrimaryButton(if (role == UserRole.CREATOR) "창작자로 시작하기" else "공간 제공자로 시작하기", onClick = { onStart(role) })
            Text("설정 > 계정 전환에서 언제든 바꿀 수 있어요", style = DsType.caption, color = Ds.colors.textSub, textAlign = TextAlign.Center)
        },
    ) {
        onBack?.let { back -> androidx.compose.material3.TextButton(onClick = back) { Text("뒤로 가기") } }
        Headline("어떻게 이용하실 건가요?", "고른 유형에 맞는 화면으로 시작해요.\n나중에 설정에서 바꿀 수 있어요.")
        Spacer(Modifier.size(8.dp))
        RoleOption("창작자", "빈 공간을 찾아 전시·팝업·모임을 열어요", "공간 둘러보기 · 이용 신청 · 동네생활", role == UserRole.CREATOR) { role = UserRole.CREATOR }
        RoleOption("공간 제공자", "내 빈 상가를 창작자에게 단기로 빌려줘요", "공간 등록 · 받은 신청 관리 · 예약 확정", role == UserRole.PROVIDER) { role = UserRole.PROVIDER }
        error?.let { Text(it, style = DsType.caption, color = Ds.colors.danger) }
    }
}

@Composable
private fun RoleOption(title: String, desc: String, tags: String, selected: Boolean, onClick: () -> Unit) {
    val c = Ds.colors
    val shape = RoundedCornerShape(DsRadius.card)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (selected) c.pointTint else c.surfaceRaised)
            .border(if (selected) 2.dp else 1.dp, if (selected) c.point else c.line, shape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(18.dp),
    ) {
        Box(Modifier.size(22.dp).border(if (selected) 7.dp else 2.dp, if (selected) c.point else c.lineStrong, CircleShape))
        Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.weight(1f)) {
            Text(title, style = DsType.title, color = c.text)
            Text(desc, style = DsType.body, color = c.textSub)
            Text(tags, style = DsType.caption, color = c.textSub)
        }
    }
}

// ---- COM-01-A 휴대폰 로그인 (802:12824) / COM-01-B 아이디 로그인 (802:12828) ----

private val LOGIN_TABS = listOf("휴대폰 번호", "아이디")

@Composable
internal fun LegalFooterLinks(
    onOpenPrivacy: (() -> Unit)? = null,
    onOpenTerms: (() -> Unit)? = null,
) {
    val c = Ds.colors
    if (onOpenPrivacy == null && onOpenTerms == null) {
        Text("개인정보 처리방침 · 서비스 이용약관", style = DsType.caption, color = c.textSub, textAlign = TextAlign.Center)
        return
    }
    Row(
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onOpenPrivacy != null) {
            Box(
                Modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onOpenPrivacy).padding(horizontal = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("개인정보 처리방침", style = DsType.caption.copy(textDecoration = TextDecoration.Underline), color = c.textSub)
            }
        } else {
            Text("개인정보 처리방침", style = DsType.caption, color = c.textSub, modifier = Modifier.padding(horizontal = 6.dp))
        }
        Text("·", style = DsType.caption, color = c.textSub)
        if (onOpenTerms != null) {
            Box(
                Modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onOpenTerms).padding(horizontal = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("서비스 이용약관", style = DsType.caption.copy(textDecoration = TextDecoration.Underline), color = c.textSub)
            }
        } else {
            Text("서비스 이용약관", style = DsType.caption, color = c.textSub, modifier = Modifier.padding(horizontal = 6.dp))
        }
    }
}

@Composable
private fun LoginBottom(
    submitting: Boolean,
    onSubmit: () -> Unit,
    onOpenPrivacy: (() -> Unit)? = null,
    onOpenTerms: (() -> Unit)? = null,
) {
    DsPrimaryButton("로그인", onClick = onSubmit, loading = submitting)
    LegalFooterLinks(onOpenPrivacy = onOpenPrivacy, onOpenTerms = onOpenTerms)
}

@Composable
private fun SignupLink(onSignup: () -> Unit) {
    val c = Ds.colors
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("아직 회원이 아니신가요?", style = DsType.label, color = c.textSub)
        Box(
            Modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onSignup).padding(horizontal = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text("회원가입", style = DsType.label.copy(fontWeight = FontWeight.Bold), color = c.pointText)
        }
    }
}

// Deferred: OTP is post-MVP (decision 2026-10-28)
@Composable
fun PhoneLoginRoute(
    onSwitchToId: () -> Unit,
    onSignup: () -> Unit,
    onOpenPrivacy: (() -> Unit)? = null,
    onOpenTerms: (() -> Unit)? = null,
    vm: PhoneLoginViewModel = hiltViewModel(),
) {
    val s by vm.state.collectAsStateWithLifecycle()
    PhoneLoginScreen(s, vm::onPhone, vm::onCode, vm::sendCode, vm::submit, onSwitchToId, onSignup, onOpenPrivacy, onOpenTerms)
}

// Deferred: OTP is post-MVP (decision 2026-10-28)
@Composable
fun PhoneLoginScreen(
    s: PhoneLoginState,
    onPhone: (String) -> Unit,
    onCode: (String) -> Unit,
    onSend: () -> Unit,
    onSubmit: () -> Unit,
    onSwitchToId: () -> Unit,
    onSignup: () -> Unit,
    onOpenPrivacy: (() -> Unit)? = null,
    onOpenTerms: (() -> Unit)? = null,
) {
    AuthScaffold(topPadding = 64, bottom = { LoginBottom(s.submitting, onSubmit, onOpenPrivacy, onOpenTerms) }) {
        Headline("휴대폰 번호로 로그인", "문자로 받은 인증번호로 간편하게 로그인해요")
        DsSegmented(LOGIN_TABS, 0, onSelect = { if (it == 1) onSwitchToId() })
        DsTextField(
            "휴대폰 번호", s.phone, onPhone,
            placeholder = "010-1234-5678",
            error = s.phoneError,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            visualTransformation = PhoneHyphens,
            trailing = { DsOutlineButton(if (s.codeSent) "재전송" else "인증요청", onSend, enabled = !s.sending) },
        )
        DsTextField(
            "인증번호 6자리", s.code, onCode,
            placeholder = "000000",
            error = s.codeError,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            trailing = if (s.codeSent) {
                { Text("%02d:%02d".format(s.remainingSec / 60, s.remainingSec % 60), style = DsType.caption.copy(fontWeight = FontWeight.Bold), color = Ds.colors.pointText, modifier = Modifier.padding(end = 8.dp)) }
            } else null,
            // Truthful demo copy: no SMS is sent and nothing is auto-filled until a real OTP API exists.
            helper = if (s.codeSent) "인증번호를 요청했어요 · 개발용이라 실제 문자는 발송되지 않아요" else null,
        )
        s.message?.let { DsFakeDataBanner(it) }
        Spacer(Modifier.weight(1f))
        DsFakeDataBanner(DEMO_AUTH_NOTICE)
        SignupLink(onSignup)
    }
}

@Composable
fun EmailLoginRoute(
    onSignup: () -> Unit,
    sessionExpired: Boolean = false,
    accountWithdrawn: Boolean = false,
    onOpenPrivacy: (() -> Unit)? = null,
    onOpenTerms: (() -> Unit)? = null,
    vm: EmailLoginViewModel = hiltViewModel(),
) {
    val s by vm.state.collectAsStateWithLifecycle()
    EmailLoginScreen(s, vm::onEmail, vm::onPassword, vm::submit, onSignup, sessionExpired, accountWithdrawn, onOpenPrivacy, onOpenTerms)
}

@Composable
fun EmailLoginScreen(
    s: EmailLoginState,
    onEmail: (String) -> Unit,
    onPassword: (String) -> Unit,
    onSubmit: () -> Unit,
    onSignup: () -> Unit,
    sessionExpired: Boolean = false,
    accountWithdrawn: Boolean = false,
    onOpenPrivacy: (() -> Unit)? = null,
    onOpenTerms: (() -> Unit)? = null,
) {
    AuthScaffold(topPadding = 64, bottom = { LoginBottom(s.submitting, onSubmit, onOpenPrivacy, onOpenTerms) }) {
        Headline("이메일로 로그인", "이메일과 비밀번호를 입력해 주세요")
        DemoAccountSelector(s.email, s.submitting, onEmail, onPassword)
        DsTextField("이메일", s.email, onEmail, error = s.emailError, enabled = !s.submitting,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, autoCorrectEnabled = false))
        DsTextField("비밀번호", s.password, onPassword, error = s.passwordError, enabled = !s.submitting,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false), visualTransformation = PasswordVisualTransformation())
        DemoAccountSummary(s.email)
        (s.message ?: ACCOUNT_WITHDRAWN_MESSAGE.takeIf { accountWithdrawn } ?: SESSION_EXPIRED_MESSAGE.takeIf { sessionExpired })?.let { DsFakeDataBanner(it) }
        Spacer(Modifier.weight(1f))
        if (s.demo) DsFakeDataBanner(DEMO_AUTH_NOTICE)
        SignupLink(onSignup)
    }
}

// ---- 가입 1단계 (COM-01-C / COM-01-C-Host) — Figma node not yet read; entry point only ----


@Preview(widthDp = 360, heightDp = 780)
@Composable
private fun RolePreview() = DasiTheme { RoleSelectionScreen(onStart = {}) }

@Preview(widthDp = 360, heightDp = 780)
@Composable
private fun PhonePreview() = DasiTheme { PhoneLoginScreen(PhoneLoginState(phone = "01012345678", challengePhone = "01012345678", remainingSec = 165), {}, {}, {}, {}, {}, {}) }

@Preview(widthDp = 360, heightDp = 780)
@Composable
private fun EmailPreview() = DasiTheme { EmailLoginScreen(EmailLoginState(email = "creator@example.com"), {}, {}, {}, {}) }

/** State holds digits only; hyphens are display-only so the cursor never lands behind an inserted "-". */
internal val PhoneHyphens = VisualTransformation { text ->
    val out = AuthValidation.formatPhone(text.text)
    fun transformedOffset(i: Int): Int {
        if (i == 0) return 0
        var digits = 0
        out.forEachIndexed { index, char ->
            if (char != '-') digits++
            if (digits == i) return index + 1
        }
        return out.length
    }
    TransformedText(AnnotatedString(out), object : OffsetMapping {
        override fun originalToTransformed(offset: Int) = transformedOffset(offset)
        override fun transformedToOriginal(offset: Int) = out.take(offset).count { it != '-' }.coerceAtMost(text.length)
    })
}
