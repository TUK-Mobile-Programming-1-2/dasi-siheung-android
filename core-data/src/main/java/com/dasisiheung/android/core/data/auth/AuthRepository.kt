package com.dasisiheung.android.core.data.auth

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/*
 * 화면이 보는 로그인 상태. 토큰은 여기에 두지 않는다: 토큰은 암호화된 세션 파일을 가진 ServerSession 한 곳에만 있고,
 * 이 저장소는 그 결과(누구로 로그인했는지)만 메모리에 비춘다. 앱을 다시 켜면 ServerSession.restore가 다시 채운다.
 */

/** 로그인한 사람의 정보(토큰 없음). */
data class StoredSession(
    val memberId: Long,
    val name: String,
    val email: String,
    /** 서버 역할: USER · PROVIDER · ADMIN. */
    val role: String,
)

sealed interface SessionState {
    /** 아직 로그인 정보가 알려지지 않음(앱 시작 직후). */
    data object Unknown : SessionState
    data object LoggedOut : SessionState
    data class LoggedIn(val memberId: Long, val name: String, val email: String, val role: String) : SessionState
}

/** 누구로 로그인했는지를 메모리에만 둔다. 값은 ServerSession이 알려 준다(로그인·복원·갱신·로그아웃). */
class TokenStore {
    private val _state = MutableStateFlow<SessionState>(SessionState.Unknown)
    val state: StateFlow<SessionState> = _state.asStateFlow()

    fun save(session: StoredSession) {
        _state.value = SessionState.LoggedIn(session.memberId, session.name, session.email, session.role)
    }

    fun clear() {
        _state.value = SessionState.LoggedOut
    }
}

/** 탐색·커뮤니티 저장소가 보는 로그인 상태. */
class AuthRepository(private val tokens: TokenStore) {
    val session: StateFlow<SessionState> = tokens.state
}
