package com.dasisiheung.android

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.dasisiheung.android.core.data.auth.AuthRepository
import com.dasisiheung.android.core.data.common.AccountRole
import com.dasisiheung.android.core.data.remote.ApiException
import com.dasisiheung.android.core.ui.Ds
import com.dasisiheung.android.core.ui.DsButton
import com.dasisiheung.android.core.ui.DsButtonStyle
import com.dasisiheung.android.core.ui.DsSpace
import com.dasisiheung.android.core.ui.DsTextField
import com.dasisiheung.android.core.ui.DsType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * 로그인·회원가입. 서버(POST /api/v1/auth/login · signup)에 바로 연결돼 있다.
 * 01 인증·온보딩 화면이 들어오면 그 화면이 같은 [AuthRepository]를 쓰도록 바꾸면 된다.
 * 성공하면 [AuthRepository.session]이 바뀌고, 화면 이동은 앱 루트가 맡는다.
 */
@Composable
internal fun AuthScreen(auth: AuthRepository, role: AccountRole?) {
    val c = Ds.colors
    val scope = rememberCoroutineScope()
    var signup by rememberSaveable { mutableStateOf(false) }
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    var phone by rememberSaveable { mutableStateOf("") }
    var busy by rememberSaveable { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }

    val serverRole = if (role == AccountRole.PROVIDER) "PROVIDER" else "USER"
    val canSubmit = !busy && email.isNotBlank() && password.isNotEmpty() && (!signup || (name.isNotBlank() && phone.isNotBlank()))

    fun submit() {
        busy = true
        error = null
        scope.launch {
            try {
                if (signup) auth.signup(email, password, name, phone, serverRole) else auth.login(email, password)
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                error = e.fieldErrors.firstOrNull()?.let { "${it.reason}" } ?: e.message
            } catch (e: Exception) {
                error = "서버에 연결하지 못했어요. 네트워크를 확인하고 다시 시도해 주세요."
            } finally {
                busy = false
            }
        }
    }

    Box(Modifier.fillMaxSize().background(c.bg)) {
        Column(
            Modifier.statusBarsPadding().imePadding().verticalScroll(rememberScrollState())
                .padding(horizontal = DsSpace.gutter).padding(top = 64.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(DsSpace.md),
        ) {
            Text(if (signup) "회원가입" else "로그인", style = DsType.display, color = c.text)
            Text(
                if (signup) "다시, 시흥에서 빈 상가를 새로운 공간으로 만나 보세요." else "이메일과 비밀번호로 로그인해 주세요.",
                style = DsType.body, color = c.textSub,
            )
            Spacer(Modifier.height(DsSpace.sm))
            DsTextField(
                email, { email = it; error = null }, label = "이메일", placeholder = "example@email.com",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), enabled = !busy,
            )
            DsTextField(
                password, { password = it; error = null }, label = "비밀번호",
                placeholder = if (signup) "8자 이상" else "비밀번호",
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), enabled = !busy,
            )
            if (signup) {
                DsTextField(name, { name = it.take(20); error = null }, label = "이름", placeholder = "이름", enabled = !busy)
                DsTextField(
                    phone, { phone = it.filter(Char::isDigit).take(11); error = null }, label = "휴대폰 번호", placeholder = "01012345678",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), enabled = !busy,
                )
                Text(
                    if (serverRole == "PROVIDER") "공간 제공자 계정으로 가입해요." else "이용자 계정으로 가입해요.",
                    style = DsType.caption, color = c.textSub,
                )
            }
            error?.let { Text(it, style = DsType.caption, color = c.danger) }
            Spacer(Modifier.height(DsSpace.sm))
            DsButton(if (busy) "잠시만요…" else if (signup) "가입하고 시작하기" else "로그인", onClick = ::submit, enabled = canSubmit)
            DsButton(
                if (signup) "이미 계정이 있어요" else "처음이에요, 회원가입",
                onClick = { signup = !signup; error = null },
                style = DsButtonStyle.Ghost, enabled = !busy,
            )
        }
    }
}
