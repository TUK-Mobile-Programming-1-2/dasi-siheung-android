package com.dasisiheung.android

import android.content.Context
import android.util.Log
import androidx.core.content.edit
import com.dasisiheung.android.core.data.remote.ApiException
import com.dasisiheung.android.core.data.auth.SessionState
import com.dasisiheung.android.core.data.auth.TokenStore
import com.dasisiheung.android.core.data.common.AuthenticatedSession
import com.dasisiheung.android.core.data.remote.ApiCall
import com.dasisiheung.android.core.data.remote.DasiApi
import com.dasisiheung.android.core.data.remote.PushTokenRequest
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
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
 * - 로그아웃 버튼은 세션을 지우기 전에(아직 인증된 상태로) 서버에서 해제한다([unregisterNow]).
 * - 탈퇴·로그인 정보 만료처럼 인증 없이 끝났거나 해제가 실패했으면, 서버에 물을 수 없으므로 기기의 FCM 토큰을 폐기한다.
 *   FCM이 그 토큰으로의 발송을 거절하고, 다음 로그인 때 새 토큰을 등록한다. 상세는 [PushTokenSync].
 * - `google-services.json`이 없는 빌드(Firebase 미설정)에서는 아무것도 하지 않는다.
 */
@Singleton
class PushTokenRegistrar @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val tokens: TokenStore,
    // Provider: DasiApi·세션 → ServerSession → PushTokenRegistrar(로그아웃 직전 해제) 순환을 끊기 위해 처음 쓸 때 꺼낸다.
    private val apiProvider: Provider<DasiApi>,
    private val session: Provider<AuthenticatedSession>,
) {
    private val api: DasiApi get() = apiProvider.get()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val prefs by lazy { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }
    private companion object {
        const val TAG = "PushToken"
        const val PREFS = "push_token"
        const val KEY_BOUND = "bound"
    }

    private val sync = PushTokenSync(
        signedIn = { tokens.state.value is SessionState.LoggedIn },
        fcmToken = ::currentFcmToken,
        invalidate = ::deleteFcmToken,
        put = { ApiCall.callUnit { api.registerPushToken(PushTokenRequest(it)) }; Log.i(TAG, "푸시 토큰 등록 성공 (200)") },
        delete = { ApiCall.callUnit { api.unregisterPushToken(it) } },
        loadBound = { prefs.getBoolean(KEY_BOUND, false) },
        saveBound = { prefs.edit { putBoolean(KEY_BOUND, it) } },
        // PUT /members/me/push-tokens는 멱등이지만 mutateOnce를 타므로, 만료 토큰으로 시작해 401→리프레시가 일어났다면 세션이 유지된 경우 1회 재시도한다.
        retryPut = { e -> e is ApiException && e.httpStatus == 401 },
        // 네트워크·재시도 후 401 등: 등록은 다음 앱 시작이나 로그인 때 다시 한다. 원인 확인용으로 응답 코드를 남긴다.
        warn = { what, e -> Log.w(TAG, "푸시 토큰 $what 실패: ${describe(e)}") },
    )

    fun start() {
        scope.launch {
            tokens.state.collectLatest { state ->
                when (state) {
                    is SessionState.LoggedIn -> sync.register()
                    SessionState.LoggedOut -> sync.signedOut()
                    // Nobody signed in stays Unknown: once the stored session is loaded, a binding left by an earlier run is retried.
                    SessionState.Unknown -> { session.get().restore(); sync.signedOut() }
                }
            }
        }
    }

    /** `FirebaseMessagingService.onNewToken`에서 부른다. 등록은 그때그때 Firebase의 현재 토큰을 다시 읽어 한다. */
    fun onNewToken(@Suppress("UNUSED_PARAMETER") token: String) {
        scope.launch { sync.register() }
    }

    /** 로그아웃 버튼에서, 서버 로그아웃 요청 전에(아직 로그인 상태일 때) 부른다. 네트워크가 느려도 로그아웃을 오래 막지 않게 5초로 제한한다. */
    suspend fun unregisterNow() {
        withTimeoutOrNull(5_000) { sync.unregister() }
    }

    private fun describe(e: Exception) = when (e) {
        is ApiException -> "HTTP ${e.httpStatus} ${e.code.orEmpty()} ${e.message}"
        else -> e.toString()
    }

    private suspend fun currentFcmToken(): String? {
        if (FirebaseApp.getApps(context).isEmpty()) return null // google-services.json 없음
        return withTimeoutOrNull(FIREBASE_TIMEOUT_MS) {
            suspendCancellableCoroutine { cont ->
                try {
                    FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->
                        if (cont.isActive) cont.resume(if (task.isSuccessful) task.result else null)
                    }
                } catch (_: Exception) {
                    if (cont.isActive) cont.resume(null)
                }
            }
        }
    }

    /** True once Firebase confirmed the deletion, or when no token was ever issued (Firebase not configured). */
    private suspend fun deleteFcmToken(): Boolean {
        if (FirebaseApp.getApps(context).isEmpty()) return true
        val deleted = withTimeoutOrNull(FIREBASE_TIMEOUT_MS) {
            suspendCancellableCoroutine { cont ->
                try {
                    FirebaseMessaging.getInstance().deleteToken().addOnCompleteListener { task ->
                        if (cont.isActive) cont.resume(task.isSuccessful)
                    }
                } catch (_: Exception) {
                    if (cont.isActive) cont.resume(false)
                }
            }
        } == true
        if (!deleted) Log.w(TAG, "푸시 토큰 폐기 실패: 다음 앱 시작 때 다시 시도")
        return deleted
    }
}

private const val FIREBASE_TIMEOUT_MS = 10_000L

/**
 * The device token's server binding across account changes. One lock orders every step and each step reads Firebase's
 * current token under it, so a late step can neither register a token that an invalidation is deleting nor remove the
 * binding of a newer sign-in.
 */
internal class PushTokenSync(
    private val signedIn: () -> Boolean,
    private val fcmToken: suspend () -> String?,
    /** Deletes Firebase's local token; true once confirmed. */
    private val invalidate: suspend () -> Boolean,
    private val put: suspend (String) -> Unit,
    private val delete: suspend (String) -> Unit,
    private val loadBound: () -> Boolean,
    private val saveBound: (Boolean) -> Unit,
    private val retryPut: (Exception) -> Boolean = { false },
    private val warn: (String, Exception) -> Unit = { _, _ -> },
) {
    private val lock = Mutex()
    private var cachedBound: Boolean? = null

    /**
     * The server may map this device's token to an account: from any sign-in until a confirmed DELETE or invalidation.
     * Persisted, so an invalidation that could not finish (offline, process ended) is retried by a later run.
     */
    private var bound: Boolean
        get() = cachedBound ?: loadBound().also { cachedBound = it }
        set(value) {
            if (bound != value) saveBound(value)
            cachedBound = value
        }

    suspend fun register() = lock.withLock {
        if (!signedIn()) return@withLock
        bound = true // also when this attempt fails: an earlier run may have registered the token
        val token = fcmToken()?.takeIf { it.isNotBlank() && it.length <= 512 } ?: return@withLock
        try {
            put(token)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (retryPut(e) && signedIn()) {
                try {
                    put(token)
                    return@withLock
                } catch (e2: CancellationException) {
                    throw e2
                } catch (e2: Exception) {
                    warn("등록", e2)
                    return@withLock
                }
            }
            warn("등록", e)
        }
    }

    /** Normal sign-out, before the session is cleared: the bearer still belongs to the account that registered. */
    suspend fun unregister() = lock.withLock {
        if (!bound || !signedIn()) return@withLock
        val token = fcmToken() ?: return@withLock
        try {
            delete(token)
            bound = false
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            warn("해제", e) // stays bound: the signed-out step invalidates the local token instead
        }
    }

    /**
     * Signed out with the binding unconfirmed: withdrawal, expiry, a failed or timed-out sign-out DELETE, or an earlier
     * run. No bearer is left to ask the server, and none is ever put in a notification intent, so Firebase's local token is
     * invalidated instead. A newer sign-in neither cancels this nor gets its token deleted: it waits for the lock, and an
     * already signed-in state skips the invalidation.
     */
    suspend fun signedOut() = withContext(NonCancellable) {
        lock.withLock {
            if (signedIn() || !bound) return@withLock
            if (invalidate()) bound = false
        }
    }
}
