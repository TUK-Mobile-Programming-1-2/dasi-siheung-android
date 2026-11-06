package com.dasisiheung.android

import android.util.Log
import androidx.activity.compose.BackHandler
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
import androidx.compose.runtime.remember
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
    // 칸별 오류(칸 이름 → 이유). 서버가 알려 준 것과 앱이 먼저 확인한 것을 같이 담는다.
    var fieldErrors by remember { mutableStateOf<Map<String, String>>(emptyMap()) }

    // 회원가입 중 뒤로가기는 앱을 닫지 않고 로그인 화면으로 돌아간다(가입 요청 중에는 막는다).
    BackHandler(enabled = signup) {
        if (!busy) {
            signup = false
            error = null
            fieldErrors = emptyMap()
        }
    }

    val serverRole = if (role == AccountRole.PROVIDER) "PROVIDER" else "USER"
    val canSubmit = !busy && email.isNotBlank() && password.isNotEmpty() && (!signup || (name.isNotBlank() && phone.isNotBlank()))

    fun submit() {
        if (signup) {
            // 서버와 같은 규칙으로 먼저 확인해서, 안 되는 이유를 칸 아래에 바로 보여 준다.
            val local = signupErrors(email, password, name, phone)
            if (local.isNotEmpty()) {
                fieldErrors = local
                return
            }
        }
        busy = true
        error = null
        fieldErrors = emptyMap()
        scope.launch {
            try {
                if (signup) auth.signup(email, password, name, phone, serverRole) else auth.login(email, password)
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                Log.w("Auth", "${if (signup) "signup" else "login"} 실패: HTTP ${e.httpStatus} ${e.code} ${e.message} ${e.fieldErrors}")
                // 서버 칸 이름(email·password·name·phone)을 그대로 칸 아래에 보인다.
                val byField = e.fieldErrors.mapNotNull { f -> f.field?.let { it to friendly(it, f.reason) } }.toMap()
                // 이미 가입된 이메일(DUPLICATE_EMAIL)은 이메일 칸 아래에 보인다.
                fieldErrors = if (e.code == "DUPLICATE_EMAIL") byField + ("email" to "이미 가입된 이메일이에요. 로그인해 주세요.") else byField
                error = if (fieldErrors.isEmpty()) e.message else null
            } catch (e: Exception) {
                Log.w("Auth", "${if (signup) "signup" else "login"} 연결 실패", e)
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
                email, { email = it.take(254); error = null; fieldErrors = fieldErrors - "email" }, label = "이메일", placeholder = "example@email.com",
                helper = fieldErrors["email"], isError = "email" in fieldErrors,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), enabled = !busy,
            )
            DsTextField(
                password, { password = it; error = null; fieldErrors = fieldErrors - "password" }, label = "비밀번호",
                placeholder = if (signup) "영문과 숫자를 포함해 8자 이상" else "비밀번호",
                helper = fieldErrors["password"] ?: if (signup) "영문과 숫자를 포함해 8~64자" else null,
                isError = "password" in fieldErrors,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), enabled = !busy,
            )
            if (signup) {
                DsTextField(
                    name, { name = it.take(30); error = null; fieldErrors = fieldErrors - "name" }, label = "이름", placeholder = "이름",
                    helper = fieldErrors["name"], isError = "name" in fieldErrors, enabled = !busy,
                )
                DsTextField(
                    phone, { phone = it.filter(Char::isDigit).take(11); error = null; fieldErrors = fieldErrors - "phone" },
                    label = "휴대폰 번호", placeholder = "01012345678",
                    helper = fieldErrors["phone"], isError = "phone" in fieldErrors,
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
                onClick = { signup = !signup; error = null; fieldErrors = emptyMap() },
                style = DsButtonStyle.Ghost, enabled = !busy,
            )
        }
    }
}

private val passwordRule = Regex("^(?=.*[A-Za-z])(?=.*\\d).{8,64}$")

/** 회원가입 입력을 서버와 같은 규칙으로 확인한다. 비어 있으면 통과. */
private fun signupErrors(email: String, password: String, name: String, phone: String): Map<String, String> = buildMap {
    if (!email.trim().matches(Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$"))) put("email", "이메일 형식을 확인해 주세요")
    if (!passwordRule.matches(password)) put("password", "영문과 숫자를 포함해 8~64자로 입력해 주세요")
    if (name.isBlank()) put("name", "이름을 입력해 주세요")
    if (phone.length !in 10..11) put("phone", "휴대폰 번호를 숫자만 10~11자리로 입력해 주세요")
}

/** 서버가 영어로 주는 이유는 알아보기 쉬운 말로 바꾼다. */
private fun friendly(field: String, reason: String?): String = when {
    reason == null -> "입력을 확인해 주세요"
    reason.contains("well-formed email") -> "이메일 형식을 확인해 주세요"
    reason.contains("must not be blank") -> when (field) {
        "email" -> "이메일을 입력해 주세요"
        "password" -> "비밀번호를 입력해 주세요"
        "name" -> "이름을 입력해 주세요"
        "phone" -> "휴대폰 번호를 입력해 주세요"
        else -> "입력해 주세요"
    }
    else -> reason
}
