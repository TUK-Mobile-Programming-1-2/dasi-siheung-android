package com.dasisiheung.android

import android.content.Context
import android.util.Log
import com.dasisiheung.android.core.data.remote.ApiException
import com.dasisiheung.android.core.data.auth.SessionState
import com.dasisiheung.android.core.data.auth.TokenStore
import com.dasisiheung.android.core.data.remote.ApiCall
import com.dasisiheung.android.core.data.remote.DasiApi
import com.dasisiheung.android.core.data.remote.PushTokenRequest
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton
import kotlin.coroutines.resume

/**
 * FCM 기기 토큰을 서버(`PUT/DELETE /members/me/push-tokens`)에 등록·해제한다. 푸시 발송은 서버가 한다.
 *
 * - 앱 시작·로그인 직후·`onNewToken` 때 등록(같은 토큰을 반복해도 되고, 마지막 로그인 계정으로 옮겨진다).
 * - 로그아웃(또는 로그인 정보 만료)으로 바뀌면 직전 액세스 토큰으로 해제한다.
 * - `google-services.json`이 없는 빌드(Firebase 미설정)에서는 아무것도 하지 않는다.
 */
@Singleton
class PushTokenRegistrar @Inject constructor(
    @ApplicationContext private val context: Context,
    private val tokens: TokenStore,
    // Provider: DasiApi → ServerSession → PushTokenRegistrar(로그아웃 직전 해제) 순환을 끊기 위해 처음 쓸 때 꺼낸다.
    private val apiProvider: Provider<DasiApi>,
) {
    private val api: DasiApi get() = apiProvider.get()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()
    private companion object { const val TAG = "PushToken" }

    /** 서버에 마지막으로 등록한 푸시 토큰. */
    private var registered: String? = null

    fun start() {
        scope.launch {
            tokens.state.collectLatest { state ->
                if (state is SessionState.LoggedIn) registerCurrent() else unregister()
            }
        }
    }

    /** `FirebaseMessagingService.onNewToken`에서 부른다. */
    fun onNewToken(token: String) {
        scope.launch { if (tokens.state.value is SessionState.LoggedIn) register(token) }
    }

    private suspend fun registerCurrent() {
        val token = currentFcmToken() ?: return
        register(token)
    }

    private suspend fun register(token: String) = lock.withLock {
        if (token.isBlank() || token.length > 512) return@withLock
        if (tokens.state.value !is SessionState.LoggedIn) return@withLock
        try {
            ApiCall.callUnit { api.registerPushToken(PushTokenRequest(token)) }
            Log.i(TAG, "푸시 토큰 등록 성공 (200)")
            registered = token
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // 네트워크·401 등: 다음 앱 시작이나 로그인 때 다시 등록한다. 원인 확인용으로 응답 코드를 남긴다.
            Log.w(TAG, "푸시 토큰 등록 실패: ${describe(e)}")
        }
    }

    /** 로그아웃 버튼에서, 서버 로그아웃 요청 전에(아직 로그인 상태일 때) 부른다. 네트워크가 느려도 로그아웃을 오래 막지 않게 5초로 제한한다. */
    suspend fun unregisterNow() {
        withTimeoutOrNull(5_000) { unregister() }
    }

    private suspend fun unregister() = lock.withLock {
        val token = registered ?: return@withLock
        registered = null
        try {
            // 로그인 상태(로그아웃 직전)면 세션 토큰이 자동으로 붙는다. 이미 로그아웃됐다면 서버가 거절하고, 다음 로그인 때 토큰이 새 계정으로 옮겨진다.
            ApiCall.callUnit { api.unregisterPushToken(token) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // 해제하지 못해도 서버가 다음 로그인 때 토큰을 새 계정으로 옮긴다.
            Log.w(TAG, "푸시 토큰 해제 실패: ${describe(e)}")
        }
    }

    private fun describe(e: Exception) = when (e) {
        is ApiException -> "HTTP ${e.httpStatus} ${e.code.orEmpty()} ${e.message}"
        else -> e.toString()
    }

    private suspend fun currentFcmToken(): String? {
        if (FirebaseApp.getApps(context).isEmpty()) return null // google-services.json 없음
        return suspendCancellableCoroutine { cont ->
            try {
                FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->
                    if (cont.isActive) cont.resume(task.result.takeIf { task.isSuccessful })
                }
            } catch (_: Exception) {
                if (cont.isActive) cont.resume(null)
            }
        }
    }
}
