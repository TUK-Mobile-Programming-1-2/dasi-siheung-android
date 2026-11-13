package com.dasisiheung.android.core.data.auth

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.dasisiheung.android.core.data.remote.ApiCall
import com.dasisiheung.android.core.data.remote.ApiException
import com.dasisiheung.android.core.data.remote.DasiApi
import com.dasisiheung.android.core.data.remote.LoginRequest
import com.dasisiheung.android.core.data.remote.RefreshTokenRequest
import com.dasisiheung.android.core.data.remote.SignupRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/*
 * 로그인 상태. 액세스 토큰(30분)·리프레시 토큰(14일)을 기기(DataStore)에 저장한다.
 * 화면은 [AuthRepository.session]만 본다: 아직 읽는 중(Unknown) → 로그인 안 됨 / 됨.
 */

/** 저장되는 로그인 정보. */
data class StoredSession(
    val accessToken: String,
    val refreshToken: String,
    val memberId: Long,
    val name: String,
    val email: String,
    /** 서버 역할: USER · PROVIDER · ADMIN. */
    val role: String,
)

sealed interface SessionState {
    /** 저장된 로그인 정보를 아직 읽는 중. */
    data object Unknown : SessionState
    data object LoggedOut : SessionState
    data class LoggedIn(val memberId: Long, val name: String, val email: String, val role: String) : SessionState
}

private val Context.sessionStore by preferencesDataStore(name = "session")

/** 토큰을 메모리(즉시 읽기)와 DataStore(앱을 껐다 켜도 유지)에 같이 둔다. */
class TokenStore(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val access = stringPreferencesKey("access")
    private val refresh = stringPreferencesKey("refresh")
    private val id = longPreferencesKey("member_id")
    private val name = stringPreferencesKey("name")
    private val email = stringPreferencesKey("email")
    private val role = stringPreferencesKey("role")

    private val _state = MutableStateFlow<SessionState>(SessionState.Unknown)
    val state: StateFlow<SessionState> = _state.asStateFlow()

    @Volatile
    var current: StoredSession? = null
        private set

    init {
        scope.launch {
            val prefs = context.sessionStore.data.first()
            val a = prefs[access]
            val r = prefs[refresh]
            // 로드가 끝나기 전에 로그인·로그아웃이 일어났다면 그 값을 덮어쓰지 않는다.
            if (_state.value != SessionState.Unknown) return@launch
            if (a != null && r != null) {
                publish(StoredSession(a, r, prefs[id] ?: 0, prefs[name].orEmpty(), prefs[email].orEmpty(), prefs[role] ?: "USER"))
            } else {
                publish(null)
            }
        }
    }

    fun save(session: StoredSession) {
        publish(session)
        scope.launch {
            context.sessionStore.edit {
                it[access] = session.accessToken
                it[refresh] = session.refreshToken
                it[id] = session.memberId
                it[name] = session.name
                it[email] = session.email
                it[role] = session.role
            }
        }
    }

    fun clear() {
        publish(null)
        scope.launch { context.sessionStore.edit { it.clear() } }
    }

    private fun publish(session: StoredSession?) {
        current = session
        _state.value = session?.let { SessionState.LoggedIn(it.memberId, it.name, it.email, it.role) } ?: SessionState.LoggedOut
    }
}

class AuthRepository(private val api: DasiApi, private val tokens: TokenStore) {
    val session: StateFlow<SessionState> = tokens.state

    /** 실패하면 [ApiException](잘못된 이메일·비밀번호 등) 또는 네트워크 예외를 던진다. */
    suspend fun login(email: String, password: String) {
        val token = ApiCall.call { api.login(LoginRequest(email.trim(), password)) }
        val member = token.member
        tokens.save(
            StoredSession(
                accessToken = token.accessToken,
                refreshToken = token.refreshToken,
                memberId = member?.id ?: 0,
                name = member?.name.orEmpty(),
                email = member?.email ?: email.trim(),
                role = member?.role ?: "USER",
            ),
        )
    }

    /** 가입 직후 같은 정보로 로그인까지 한다. [role]은 USER(이용자) 또는 PROVIDER(공간 제공자). */
    suspend fun signup(email: String, password: String, name: String, phone: String, role: String = "USER") {
        ApiCall.call { api.signup(SignupRequest(email.trim(), password, name.trim(), phone.trim(), role)) }
        login(email, password)
    }

    /** 서버에 로그아웃을 알리되, 실패해도 이 기기의 로그인 정보는 지운다. */
    suspend fun logout() {
        val refresh = tokens.current?.refreshToken
        if (refresh != null) {
            try {
                ApiCall.callUnit { api.logout(RefreshTokenRequest(refresh)) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // 서버에 닿지 않아도 기기에서는 로그아웃한다.
            }
        }
        tokens.clear()
    }

    /** 탈퇴 등으로 서버 쪽 계정이 사라졌을 때 기기의 로그인 정보만 지운다. */
    fun clearLocal() = tokens.clear()
}
