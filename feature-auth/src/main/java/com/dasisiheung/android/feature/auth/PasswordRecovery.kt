package com.dasisiheung.android.feature.auth

// Deferred: OTP is post-MVP (decision 2026-10-28)

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dasisiheung.android.core.ui.*

/** Figma AUTH recovery/reset/completion, 802:12844–12846; no bottom tab bar. */
@Composable
fun PasswordRecoveryRoute(onExit: () -> Unit, vm: PasswordRecoveryViewModel = hiltViewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val back = { if (!vm.back()) onExit() }
    BackHandler(onBack = back)
    PasswordRecoveryScreen(s, back, onExit, vm::onPhone, vm::onCode, vm::sendCode,
        vm::verify, vm::onPassword, vm::onConfirm, vm::save)
}

@Composable
fun PasswordRecoveryScreen(
    s: RecoveryState, onBack: () -> Unit, onExit: () -> Unit,
    onPhone: (String) -> Unit, onCode: (String) -> Unit, sendCode: () -> Unit,
    verify: () -> Unit, onPassword: (String) -> Unit, onConfirm: (String) -> Unit, save: () -> Unit,
) {
    val c = Ds.colors
    Column(Modifier.fillMaxSize().background(c.bg).safeDrawingPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack, modifier = Modifier.size(48.dp), enabled = !s.busy,
                contentPadding = PaddingValues(12.dp)) {
                Image(painterResource(R.drawable.signup_ic_back), "뒤로", Modifier.size(24.dp), colorFilter = ColorFilter.tint(c.text))
            }
            Text(if (s.step == RecoveryStep.Phone) "비밀번호 찾기" else "비밀번호 재설정",
                style = DsType.heading, color = c.text, modifier = Modifier.semantics { heading() })
        }
        DsFakeDataBanner("개발용 모의 화면 · 실제 문자 발송이나 비밀번호 변경은 되지 않아요")
        if (s.step == RecoveryStep.Done) {
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Box(Modifier.size(80.dp).clip(CircleShape).background(c.pointTint), Alignment.Center) {
                    Image(painterResource(R.drawable.recovery_ic_check), null, Modifier.size(36.dp), colorFilter = ColorFilter.tint(c.point))
                }
                Spacer(Modifier.height(16.dp))
                Text("비밀번호 재설정 화면을 체험했어요", style = DsType.title, color = c.text, textAlign = TextAlign.Center)
                Spacer(Modifier.height(8.dp))
                Text("실제 비밀번호는 바뀌지 않았어요.\n로그인 화면으로 돌아가 주세요.", style = DsType.body, color = c.textSub, textAlign = TextAlign.Center)
            }
        } else {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp, 24.dp, 16.dp, 0.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(if (s.step == RecoveryStep.Phone) "가입한 휴대폰으로\n본인 확인을 해 주세요" else "새 비밀번호를\n설정해 주세요",
                        style = DsType.display, color = c.text, modifier = Modifier.semantics { heading() })
                    Text(if (s.step == RecoveryStep.Phone) "인증을 마치면 비밀번호를 새로 설정할 수 있어요." else "가입할 때와 같은 비밀번호 규칙을 적용해요.",
                        style = DsType.body, color = c.textSub)
                }
                if (s.step == RecoveryStep.Phone) {
                    DsTextField("휴대폰 번호", s.phone, onPhone, enabled = !s.busy,
                        placeholder = "01012345678", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(if (s.challengePhone != null) "남은 시간 ${s.remainingSec / 60}:${(s.remainingSec % 60).toString().padStart(2, '0')}" else "",
                            Modifier.weight(1f), style = DsType.caption, color = c.textSub)
                        TextButton(onClick = sendCode, enabled = !s.busy && s.phone.length == 11, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text(if (s.challengePhone == null) "인증번호 요청" else "재전송", style = DsType.label, color = c.pointText)
                        }
                    }
                    DsTextField("인증번호", s.code, onCode, enabled = !s.busy && s.challengePhone != null,
                        placeholder = "6자리 입력", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword))
                    Text(s.demoCode?.let { "문자는 발송되지 않아요. 모의 인증번호 $it 를 입력해 주세요. 유효시간·입력 횟수는 개발용 기준이에요." }
                        ?: "문자는 발송되지 않아요. 인증번호를 요청하면 모의 인증번호가 여기에 표시돼요.",
                        style = DsType.caption, color = c.textSub)
                } else {
                    DsTextField("새 비밀번호", s.password, onPassword, enabled = !s.busy,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false), visualTransformation = PasswordVisualTransformation())
                    Text("${if (s.passwordCheck.lengthAndMix) "✓" else "·"} 영문과 숫자를 포함해 8~64자",
                        style = DsType.caption, color = c.text)
                    DsTextField("비밀번호 확인", s.confirm, onConfirm, enabled = !s.busy,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false), visualTransformation = PasswordVisualTransformation(),
                        error = if (s.confirm.isNotEmpty() && s.confirm != s.password) "비밀번호가 일치하지 않아요" else null)
                    Text("모의 계정: $RECOVERY_DEMO_ID · 실제 계정 확인과 비밀번호 검증은 서버 연결 후 제공돼요.", style = DsType.caption, color = c.textSub)
                }
                s.error?.let { Text(it, style = DsType.caption, color = c.danger) }
            }
        }
        Column(Modifier.padding(16.dp, 12.dp, 16.dp, 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when (s.step) {
                RecoveryStep.Phone -> {
                    DsPrimaryButton("다음", verify, enabled = s.canVerify, loading = s.busy)
                    TextButton(onClick = onExit, enabled = !s.busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                        Text("로그인으로 돌아가기", style = DsType.heading, color = c.text)
                    }
                }
                RecoveryStep.Password -> DsPrimaryButton("비밀번호 저장", save, enabled = s.canSave, loading = s.busy)
                RecoveryStep.Done -> DsPrimaryButton("로그인", onExit)
            }
        }
    }
}
