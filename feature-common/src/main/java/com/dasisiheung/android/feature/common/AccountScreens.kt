package com.dasisiheung.android.feature.common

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
    var current by rememberSaveable { mutableStateOf("") }
    var new by rememberSaveable { mutableStateOf("") }
    var confirmWithdraw by rememberSaveable { mutableStateOf(openWithdrawOnStart) }

    when (event) {
        AccountUiEvent.PasswordChanged -> {
            StatusScreen(
                topTitle = "비밀번호 변경",
                icon = UiR.drawable.ic_check,
                tone = StatusTone.Positive,
                title = "비밀번호를 바꿨어요",
                message = "다음 로그인부터 새 비밀번호를 써 주세요.",
                primaryLabel = "계정 정보로",
                onPrimary = { current = ""; new = ""; viewModel.consumeEvent() },
                onBack = { current = ""; new = ""; viewModel.consumeEvent() },
            )
            return
        }
        AccountUiEvent.Withdrawn -> {
            StatusScreen(
                topTitle = "회원 탈퇴",
                icon = UiR.drawable.ic_check,
                tone = StatusTone.Positive,
                title = "탈퇴 신청을 받았어요",
                message = "계정 정보는 개인정보 처리방침에 따라\n30일 보관 후 파기돼요.",
                primaryLabel = "시작 화면으로",
                onPrimary = onWithdrawn,
                onBack = onWithdrawn,
            )
            return
        }
        else -> Unit
    }

    SubScreen(title = "계정 정보", onBack = onBack) {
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
            onValueChange = { current = it; viewModel.clearPasswordError() },
            label = "현재 비밀번호",
            placeholder = "현재 비밀번호",
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        )
        Spacer(Modifier.height(16.dp))
        // 비밀번호 규칙(8~20자 영문·숫자·특수문자)은 서버가 검사하고 결과(fieldErrors)를 그대로 보여 준다.
        DsTextField(
            value = new,
            onValueChange = { new = it.take(20); viewModel.clearPasswordError() },
            label = "새 비밀번호",
            placeholder = "8~20자 영문·숫자·특수문자",
            helper = pwError ?: "아이디와 다른 비밀번호를 써 주세요",
            isError = pwError != null,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        )
        Spacer(Modifier.height(12.dp))
        DsButton(
            "비밀번호 변경",
            onClick = { viewModel.changePassword(current, new) },
            style = DsButtonStyle.Secondary,
            enabled = current.isNotEmpty() && new.isNotEmpty() && !busy,
        )
        Spacer(Modifier.height(32.dp))
        DsListRow(
            "회원 탈퇴",
            subtitle = "계정 정보는 30일 보관 후 파기돼요",
            titleColor = Ds.colors.danger,
            divider = false,
            onClick = { confirmWithdraw = true },
        )
    }

    if (confirmWithdraw) {
        DsDialog(
            title = "탈퇴를 신청할까요?",
            message = "계정 정보는 30일 동안 보관한 뒤 파기돼요. 확정된 예약이 있으면 탈퇴할 수 없어요.",
            confirmLabel = "탈퇴 신청",
            destructive = true,
            onConfirm = { confirmWithdraw = false; viewModel.withdraw() },
            onDismiss = { confirmWithdraw = false },
        )
    }
    if (event == AccountUiEvent.WithdrawBlocked) {
        DsDialog(
            title = "확정된 예약이 있어 탈퇴할 수 없어요",
            message = "예약을 이용하거나 취소한 뒤 다시 신청해 주세요.",
            confirmLabel = "확인",
            dismissLabel = null,
            onConfirm = viewModel::consumeEvent,
            onDismiss = viewModel::consumeEvent,
        )
    }
    SubmittingOverlay(busy)
}

/** SET-01 프로필 관리. 닉네임은 30일에 한 번 바꿀 수 있다. */
@Composable
fun ProfileScreen(onBack: () -> Unit, onPickPhoto: () -> Unit, viewModel: ProfileViewModel = hiltViewModel()) {
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    var nickname by rememberSaveable(profile.nickname) { mutableStateOf(profile.nickname) }
    var intro by rememberSaveable(profile.intro) { mutableStateOf(profile.intro) }
    val toast = rememberDsToastState()

    SubScreen(
        title = "프로필 관리",
        onBack = onBack,
        toast = toast,
        bottomBar = {
            DsButton("저장", enabled = nickname.isNotBlank() && !busy, onClick = { viewModel.save(nickname, intro) { toast.show("프로필을 저장했어요") } })
        },
    ) {
        Column(Modifier.fillMaxWidth().padding(vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            DsAvatar(profile.name.take(1), size = 96.dp, gradient = false)
            Text(
                "사진 변경",
                style = DsType.labelBold,
                color = Ds.colors.pointText,
                modifier = Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(8.dp)).dsClickable(onClick = onPickPhoto)
                    .padding(horizontal = 12.dp, vertical = 15.dp),
            )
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
    val toast = rememberDsToastState()

    SubScreen(
        title = "휴대폰 번호 변경",
        onBack = onBack,
        toast = toast,
        bottomBar = { DsButton("변경하기", enabled = s.canSubmit, onClick = { viewModel.submit(onChanged) }) },
    ) {
        Spacer(Modifier.height(16.dp))
        DsInfoBox {
            Text("현재 번호", style = DsType.caption, color = Ds.colors.textSub)
            Text(profile.maskedPhone, style = DsType.headingL, color = Ds.colors.text)
        }
        Spacer(Modifier.height(16.dp))
        DsTextField(
            s.phone, viewModel::onPhone,
            label = "새 휴대폰 번호",
            placeholder = "숫자만 입력",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
        )
        Spacer(Modifier.height(8.dp))
        DsButton(
            if (s.codeSent) "인증번호 다시 받기" else "인증번호 받기",
            style = DsButtonStyle.Secondary,
            enabled = s.phone.length >= 10 && !s.busy,
            onClick = { viewModel.requestCode { resend -> toast.show(if (resend) "인증번호를 다시 보냈어요" else "인증번호를 보냈어요") } },
        )
        Spacer(Modifier.height(16.dp))
        DsTextField(
            s.code, viewModel::onCode,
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
    var picking by rememberSaveable { mutableStateOf<String?>(null) }

    SubScreen(title = "방해금지 시간", onBack = onBack) {
        Spacer(Modifier.height(8.dp))
        DsListRow(
            "방해금지 사용",
            subtitle = "켜 두면 아래 시간엔 알림이 울리지 않아요",
            trailing = { DsSwitch(s.dndEnabled, { v -> viewModel.update { it.copy(dndEnabled = v) } }) },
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
                viewModel.update { if (start) it.copy(dndStartHour = selected) else it.copy(dndEndHour = selected) }
                picking = null
            })
        }
    }
}
