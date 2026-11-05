package com.dasisiheung.android.feature.common

import com.dasisiheung.android.core.ui.DsStatusScreen
import com.dasisiheung.android.core.ui.DsStatusTone
import com.dasisiheung.android.core.ui.DsSubScreen
import com.dasisiheung.android.core.ui.DsSubmittingOverlay
import com.dasisiheung.android.core.ui.LightDarkPreview
import com.dasisiheung.android.core.ui.PreviewTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dasisiheung.android.core.data.common.MyProfile
import com.dasisiheung.android.core.data.common.NotificationSettings
import com.dasisiheung.android.core.ui.Ds
import com.dasisiheung.android.core.ui.DsAvatar
import com.dasisiheung.android.core.ui.DsBottomSheet
import com.dasisiheung.android.core.ui.DsButton
import com.dasisiheung.android.core.ui.DsButtonStyle
import com.dasisiheung.android.core.ui.DsDialog
import com.dasisiheung.android.core.ui.DsInfoBox
import com.dasisiheung.android.core.ui.DsListRow
import com.dasisiheung.android.core.ui.DsRadius
import com.dasisiheung.android.core.ui.DsSectionLabel
import com.dasisiheung.android.core.ui.DsSheetOption
import com.dasisiheung.android.core.ui.DsSwitch
import com.dasisiheung.android.core.ui.DsTextField
import com.dasisiheung.android.core.ui.DsType
import com.dasisiheung.android.core.ui.dsClickable
import com.dasisiheung.android.core.ui.rememberDsToastState
import com.dasisiheung.android.core.ui.R as UiR

/**
 * COM-02 보안 및 계정 관리(계정 정보) + 비밀번호 변경 완료, 회원 탈퇴 확인·불가·접수.
 * 로그인 기기 목록은 두지 않는다(1기기 로그인 정책).
 */
@Composable
fun AccountInfoScreen(
    onBack: () -> Unit,
    onWithdrawn: () -> Unit,
    openWithdrawOnStart: Boolean = false,
    viewModel: AccountViewModel = hiltViewModel(),
) {
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val pwError by viewModel.passwordError.collectAsStateWithLifecycle()
    val event by viewModel.event.collectAsStateWithLifecycle()
    AccountInfoContent(
        profile = profile,
        busy = busy,
        pwError = pwError,
        event = event,
        openWithdrawOnStart = openWithdrawOnStart,
        onBack = onBack,
        onWithdrawn = onWithdrawn,
        onChangePassword = { current, new -> viewModel.changePassword(current, new) },
        onClearPasswordError = viewModel::clearPasswordError,
        onWithdraw = { password -> viewModel.withdraw(password) },
        onConsumeEvent = viewModel::consumeEvent,
    )
}

/** [AccountInfoScreen]의 UI. ViewModel 없이 상태만 받으므로 Preview에서 바로 그릴 수 있다. */
@Composable
internal fun AccountInfoContent(
    profile: MyProfile,
    busy: Boolean,
    pwError: String?,
    event: AccountUiEvent?,
    openWithdrawOnStart: Boolean,
    onBack: () -> Unit,
    onWithdrawn: () -> Unit,
    onChangePassword: (current: String, new: String) -> Unit,
    onClearPasswordError: () -> Unit,
    onWithdraw: (password: String) -> Unit,
    onConsumeEvent: () -> Unit,
) {
    var current by rememberSaveable { mutableStateOf("") }
    var new by rememberSaveable { mutableStateOf("") }
    var confirmWithdraw by rememberSaveable { mutableStateOf(openWithdrawOnStart) }

    when (event) {
        AccountUiEvent.PasswordChanged -> {
            DsStatusScreen(
                topTitle = "비밀번호 변경",
                icon = UiR.drawable.ic_check,
                tone = DsStatusTone.Positive,
                title = "비밀번호를 바꿨어요",
                message = "다음 로그인부터 새 비밀번호를 써 주세요.",
                primaryLabel = "계정 정보로",
                onPrimary = { current = ""; new = ""; onConsumeEvent() },
                onBack = { current = ""; new = ""; onConsumeEvent() },
            )
            return
        }
        AccountUiEvent.Withdrawn -> {
            DsStatusScreen(
                topTitle = "회원 탈퇴",
                icon = UiR.drawable.ic_check,
                tone = DsStatusTone.Positive,
                title = "탈퇴가 완료됐어요",
                message = "이메일·이름·연락처는 바로 지워졌어요.\n그동안 이용해 주셔서 고마워요.",
                primaryLabel = "시작 화면으로",
                onPrimary = onWithdrawn,
                onBack = onWithdrawn,
            )
            return
        }
        else -> Unit
    }

    DsSubScreen(title = "계정 정보", onBack = onBack) {
        Spacer(Modifier.height(16.dp))
        DsInfoBox {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("현재 로그인 계정", style = DsType.caption, color = Ds.colors.textSub)
                    Text(profile.loginId, style = DsType.titleL, color = Ds.colors.text)
                }
                Text(profile.role.label, style = DsType.labelBold, color = Ds.colors.text)
            }
            Spacer(Modifier.height(8.dp))
            Text("가입 번호 ${profile.maskedPhone}", style = DsType.caption, color = Ds.colors.textSub)
        }
        Spacer(Modifier.height(24.dp))
        DsSectionLabel("비밀번호 변경")
        DsTextField(
            value = current,
            onValueChange = { current = it; onClearPasswordError() },
            label = "현재 비밀번호",
            placeholder = "현재 비밀번호",
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        )
        Spacer(Modifier.height(16.dp))
        // 비밀번호 규칙(영문·숫자 포함 8~64자)은 서버가 검사하고 결과(fieldErrors)를 그대로 보여 준다.
        DsTextField(
            value = new,
            onValueChange = { new = it.take(64); onClearPasswordError() },
            label = "새 비밀번호",
            placeholder = "영문·숫자 포함 8~64자",
            helper = pwError ?: "아이디와 다른 비밀번호를 써 주세요",
            isError = pwError != null,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        )
        Spacer(Modifier.height(12.dp))
        DsButton(
            "비밀번호 변경",
            onClick = { onChangePassword(current, new) },
            style = DsButtonStyle.Secondary,
            enabled = current.isNotEmpty() && new.isNotEmpty() && !busy,
        )
        Spacer(Modifier.height(32.dp))
        DsListRow(
            "회원 탈퇴",
            subtitle = "개인정보는 바로 지워지고 되돌릴 수 없어요",
            titleColor = Ds.colors.danger,
            divider = false,
            onClick = { confirmWithdraw = true },
        )
    }

    if (confirmWithdraw) {
        DsDialog(
            title = "탈퇴를 신청할까요?",
            message = "이메일·이름·연락처가 바로 지워지고 같은 계정으로 다시 로그인할 수 없어요. 탈퇴하려면 위 '현재 비밀번호'를 입력해 주세요. 확정된 예약이 있으면 탈퇴할 수 없어요.",
            confirmLabel = "탈퇴 신청",
            destructive = true,
            onConfirm = { confirmWithdraw = false; onWithdraw(current) },
            onDismiss = { confirmWithdraw = false },
        )
    }
    if (event == AccountUiEvent.WithdrawBlocked) {
        DsDialog(
            title = "확정된 예약이 있어 탈퇴할 수 없어요",
            message = "예약을 이용하거나 취소한 뒤 다시 신청해 주세요.",
            confirmLabel = "확인",
            dismissLabel = null,
            onConfirm = onConsumeEvent,
            onDismiss = onConsumeEvent,
        )
    }
    DsSubmittingOverlay(busy)
}

/** SET-01 프로필 관리. 닉네임은 30일에 한 번 바꿀 수 있다. */
@Composable
fun ProfileScreen(onBack: () -> Unit, viewModel: ProfileViewModel = hiltViewModel()) {
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    var photoFailed by rememberSaveable { mutableStateOf(false) }
    // 시스템 사진 선택기를 쓰므로 저장소 권한이 필요 없다.
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) viewModel.setPhoto(uri.toString()) { ok -> photoFailed = !ok }
    }
    ProfileContent(
        profile = profile,
        busy = busy,
        onBack = onBack,
        onPickPhoto = { photoFailed = false; picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        photoFailed = photoFailed,
        onSave = { nickname, intro, onSaved -> viewModel.save(nickname, intro, onSaved) },
    )
}

/** [ProfileScreen]의 UI. [onSave]는 저장이 끝나면 세 번째 인자(onSaved)를 호출한다. */
@Composable
internal fun ProfileContent(
    profile: MyProfile,
    busy: Boolean,
    onBack: () -> Unit,
    onPickPhoto: () -> Unit,
    onSave: (nickname: String, intro: String, onSaved: () -> Unit) -> Unit,
    photoFailed: Boolean = false,
) {
    var nickname by rememberSaveable(profile.nickname) { mutableStateOf(profile.nickname) }
    var intro by rememberSaveable(profile.intro) { mutableStateOf(profile.intro) }
    val toast = rememberDsToastState()

    DsSubScreen(
        title = "프로필 관리",
        onBack = onBack,
        toast = toast,
        bottomBar = {
            DsButton("저장", enabled = nickname.isNotBlank() && !busy, onClick = { onSave(nickname, intro) { toast.show("프로필을 저장했어요") } })
        },
    ) {
        Column(Modifier.fillMaxWidth().padding(vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            DsAvatar(profile.name.take(1), size = 96.dp, gradient = false, photoUrl = profile.photoUrl)
            Text(
                "사진 변경",
                style = DsType.labelBold,
                color = Ds.colors.pointText,
                modifier = Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(8.dp)).dsClickable(onClick = onPickPhoto)
                    .padding(horizontal = 12.dp, vertical = 15.dp),
            )
            if (photoFailed) Text("사진을 저장하지 못했어요. 다른 사진으로 다시 시도해 주세요.", style = DsType.caption, color = Ds.colors.danger)
        }
        DsTextField(nickname, { nickname = it.take(20) }, label = "닉네임", helper = "닉네임은 30일에 한 번 바꿀 수 있어요")
        Spacer(Modifier.height(16.dp))
        DsTextField(intro, { intro = it.take(40) }, label = "한 줄 소개", placeholder = "나를 한 줄로 소개해 주세요")
    }
}

/** SET-02 휴대폰 번호 변경. 새 번호로 인증번호(OTP) 확인을 마쳐야 바뀐다. */
@Composable
fun PhoneChangeScreen(onBack: () -> Unit, onChanged: () -> Unit, viewModel: PhoneChangeViewModel = hiltViewModel()) {
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val s by viewModel.state.collectAsStateWithLifecycle()
    PhoneChangeContent(
        profile = profile,
        s = s,
        onBack = onBack,
        onPhone = viewModel::onPhone,
        onCode = viewModel::onCode,
        onRequestCode = { onSent -> viewModel.requestCode(onSent) },
        onSubmit = { viewModel.submit(onChanged) },
    )
}

/** [PhoneChangeScreen]의 UI. */
@Composable
internal fun PhoneChangeContent(
    profile: MyProfile,
    s: PhoneChangeState,
    onBack: () -> Unit,
    onPhone: (String) -> Unit,
    onCode: (String) -> Unit,
    onRequestCode: (onSent: (resend: Boolean) -> Unit) -> Unit,
    onSubmit: () -> Unit,
    initialToast: String? = null,
) {
    val toast = rememberDsToastState(initialToast)

    DsSubScreen(
        title = "휴대폰 번호 변경",
        onBack = onBack,
        toast = toast,
        bottomBar = { DsButton("변경하기", enabled = s.canSubmit, onClick = onSubmit) },
    ) {
        Spacer(Modifier.height(16.dp))
        DsInfoBox {
            Text("현재 번호", style = DsType.caption, color = Ds.colors.textSub)
            Text(profile.maskedPhone, style = DsType.headingL, color = Ds.colors.text)
        }
        Spacer(Modifier.height(16.dp))
        DsTextField(
            s.phone, onPhone,
            label = "새 휴대폰 번호",
            placeholder = "숫자만 입력",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
        )
        Spacer(Modifier.height(8.dp))
        DsButton(
            if (s.codeSent) "인증번호 다시 받기" else "인증번호 받기",
            style = DsButtonStyle.Secondary,
            enabled = s.phone.length >= 10 && !s.busy,
            onClick = { onRequestCode { resend -> toast.show(if (resend) "인증번호를 다시 보냈어요" else "인증번호를 보냈어요") } },
        )
        Spacer(Modifier.height(16.dp))
        DsTextField(
            s.code, onCode,
            label = "인증번호 6자리",
            placeholder = "인증번호 입력",
            enabled = s.codeSent,
            isError = s.error != null,
            helper = s.error,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        )
        Spacer(Modifier.height(12.dp))
        Text("번호를 바꾸면 이 기기를 뺀 다른 로그인은 모두 해제돼요.", style = DsType.caption, color = Ds.colors.textSub)
    }
}

/** SET-03 방해금지 시간 (+ 시작·종료 시간 선택 시트). 기본 켜짐 22:00~08:00. */
@Composable
fun DndScreen(onBack: () -> Unit, viewModel: DndViewModel = hiltViewModel()) {
    val s by viewModel.settings.collectAsStateWithLifecycle()
    DndContent(s = s, onBack = onBack, onUpdate = { transform -> viewModel.update(transform) })
}

/** [DndScreen]의 UI. [onUpdate]는 현재 설정을 바꾸는 변환 함수를 받는다. */
@Composable
internal fun DndContent(
    s: NotificationSettings,
    onBack: () -> Unit,
    onUpdate: ((NotificationSettings) -> NotificationSettings) -> Unit,
    initialPicking: String? = null,
) {
    // "start"(시작 시간) 또는 "end"(종료 시간) 선택 시트를 연다.
    var picking by rememberSaveable { mutableStateOf(initialPicking) }

    DsSubScreen(title = "방해금지 시간", onBack = onBack) {
        Spacer(Modifier.height(8.dp))
        DsListRow(
            "방해금지 사용",
            subtitle = "켜 두면 아래 시간엔 알림이 울리지 않아요",
            trailing = { DsSwitch(s.dndEnabled, { v -> onUpdate { it.copy(dndEnabled = v) } }) },
        )
        DsListRow("시작 시간", value = "%02d:00".format(s.dndStartHour), onClick = { picking = "start" }.takeIf { s.dndEnabled })
        DsListRow("종료 시간", value = "%02d:00".format(s.dndEndHour), divider = false, onClick = { picking = "end" }.takeIf { s.dndEnabled })
        Spacer(Modifier.height(24.dp))
        DsInfoBox(shape = RoundedCornerShape(DsRadius.card)) {
            Text("방해금지 시간에 온 채팅·활동 알림은 조용히 쌓였다가 종료 시간에 한 번에 보여 드려요.", style = DsType.caption, color = Ds.colors.textSub)
        }
    }

    picking?.let { which ->
        val start = which == "start"
        var selected by rememberSaveable(which) { mutableIntStateOf(if (start) s.dndStartHour else s.dndEndHour) }
        DsBottomSheet(onDismiss = { picking = null }, title = if (start) "시작 시간" else "종료 시간") {
            val listState = rememberLazyListState(initialFirstVisibleItemIndex = (selected - 2).coerceAtLeast(0))
            LazyColumn(Modifier.heightIn(max = 280.dp), state = listState) {
                items(24) { h -> DsSheetOption("%02d:00".format(h), selected == h, onClick = { selected = h }) }
            }
            Spacer(Modifier.height(16.dp))
            DsButton("확인", onClick = {
                onUpdate { if (start) it.copy(dndStartHour = selected) else it.copy(dndEndHour = selected) }
                picking = null
            })
        }
    }
}

// ── Preview ─────────────────────────────────────────────────
// Android Studio 에디터 오른쪽 Split/Design 탭에서 본다. 함수마다 Light·Dark 두 장이 나온다.
// 예시 데이터는 CommonPreviewData.kt에 있다. 이름 옆 [ ]는 피그마 화면 이름이다.

@Composable
private fun AccountInfoPreview(
    pwError: String? = null,
    event: AccountUiEvent? = null,
    openWithdrawOnStart: Boolean = false,
) = PreviewTheme {
    AccountInfoContent(
        profile = previewProfile,
        busy = false,
        pwError = pwError,
        event = event,
        openWithdrawOnStart = openWithdrawOnStart,
        onBack = {},
        onWithdrawn = {},
        onChangePassword = { _, _ -> },
        onClearPasswordError = {},
        onWithdraw = {},
        onConsumeEvent = {},
    )
}

/** [COM-02 보안 및 계정 관리] */
@LightDarkPreview
@Composable
private fun AccountInfoContentPreview() = AccountInfoPreview()

/** 계정 정보 - 비밀번호 오류 (피그마에 없음, 오류 문구 확인용) */
@LightDarkPreview
@Composable
private fun AccountInfoErrorPreview() = AccountInfoPreview(pwError = "8~20자 영문·숫자·특수문자를 모두 써 주세요")

/** [ACCOUNT 회원 탈퇴 확인] 팝업 */
@LightDarkPreview
@Composable
private fun WithdrawConfirmPreview() = AccountInfoPreview(openWithdrawOnStart = true)

/** [ACCOUNT 탈퇴 불가] 팝업 */
@LightDarkPreview
@Composable
private fun WithdrawBlockedPreview() = AccountInfoPreview(event = AccountUiEvent.WithdrawBlocked)

/** [ACCOUNT 비밀번호 변경 완료] */
@LightDarkPreview
@Composable
private fun PasswordChangedPreview() = AccountInfoPreview(event = AccountUiEvent.PasswordChanged)

/** [ACCOUNT 회원 탈퇴 접수] */
@LightDarkPreview
@Composable
private fun WithdrawnPreview() = AccountInfoPreview(event = AccountUiEvent.Withdrawn)

/** [SET-01 프로필 관리] */
@LightDarkPreview
@Composable
private fun ProfileContentPreview() = PreviewTheme {
    ProfileContent(profile = previewProfile, busy = false, onBack = {}, onPickPhoto = {}, onSave = { _, _, _ -> })
}

@Composable
private fun PhoneChangePreview(s: PhoneChangeState, initialToast: String? = null) = PreviewTheme {
    PhoneChangeContent(
        profile = previewProfile,
        s = s,
        onBack = {}, onPhone = {}, onCode = {}, onRequestCode = {}, onSubmit = {},
        initialToast = initialToast,
    )
}

/** [SET-02 휴대폰 번호 변경] */
@LightDarkPreview
@Composable
private fun PhoneChangeEmptyPreview() = PhoneChangePreview(PhoneChangeState())

/** 휴대폰 번호 변경 - 인증번호 오류 (피그마에 없음, 오류 문구 확인용) */
@LightDarkPreview
@Composable
private fun PhoneChangeErrorPreview() = PhoneChangePreview(
    PhoneChangeState(phone = "01012345678", code = "123456", codeSent = true, error = "인증번호가 맞지 않아요"),
)

/** [TOAST 인증번호 재전송] */
@LightDarkPreview
@Composable
private fun PhoneCodeResentToastPreview() = PhoneChangePreview(
    PhoneChangeState(phone = "01012345678", codeSent = true),
    initialToast = "인증번호를 다시 보냈어요",
)

/** [SET-03 방해금지 시간] */
@LightDarkPreview
@Composable
private fun DndOnPreview() = PreviewTheme { DndContent(NotificationSettings(), onBack = {}, onUpdate = {}) }

/** 방해금지 시간 - 꺼짐 (피그마에 없음) */
@LightDarkPreview
@Composable
private fun DndOffPreview() = PreviewTheme { DndContent(NotificationSettings(dndEnabled = false), onBack = {}, onUpdate = {}) }

/** [SET-03 시작 시간 선택] 하단 시트 */
@LightDarkPreview
@Composable
private fun DndStartSheetPreview() = PreviewTheme {
    DndContent(NotificationSettings(), onBack = {}, onUpdate = {}, initialPicking = "start")
}

/** [SET-03 종료 시간 선택] 하단 시트 */
@LightDarkPreview
@Composable
private fun DndEndSheetPreview() = PreviewTheme {
    DndContent(NotificationSettings(), onBack = {}, onUpdate = {}, initialPicking = "end")
}
