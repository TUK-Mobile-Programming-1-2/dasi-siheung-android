package com.dasisiheung.android.core.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Implementations must atomically replace the pair using private encrypted storage backed by Android Keystore.
 * No production implementation is supplied until device storage behavior is verified. Never persist passwords or OTPs. */
interface SessionStore {
    suspend fun read(): SessionTokens?
    suspend fun replace(tokens: SessionTokens?)
}
class SessionTokens(val tokenType: String, val accessToken: String, val refreshToken: String) {
    override fun toString(): String = "SessionTokens(redacted)"
}

/** Only a read operation may be replayed, once, after an HTTP 401. Mutations are never retried here. */
class SessionRepository(private val store: SessionStore, private val auth: RemoteAuthApi) {
    private val mutex = Mutex()
    private var generation = 0L

    /** Capture before starting login; logout or a newer login invalidates older responses. */
    suspend fun beginLogin(): Long = mutex.withLock { ++generation }
    suspend fun replaceAfterLogin(ticket: Long, response: TokenResponse): Boolean = mutex.withLock {
        if (ticket != generation) false else { store.replace(response.tokens()); true }
    }

    suspend fun logout(): ApiResult<kotlinx.serialization.json.JsonElement>? = mutex.withLock {
        generation++
        val previous = store.read()
        store.replace(null)
        previous?.let { apiCall { auth.logout(RefreshTokenRequest(it.refreshToken)) } }
    }

    suspend fun <T> readWithRefresh(call: suspend (String) -> ApiResult<T>): ApiResult<T> {
        val snapshot = mutex.withLock { store.read()?.let { generation to it } }
            ?: return ApiResult.Failure(ApiResult.Kind.HTTP, 401)
        val first = call(snapshot.second.authorization())
        if (first !is ApiResult.Failure || first.status != 401) return first
        val refreshed = mutex.withLock {
            if (generation != snapshot.first) return@withLock ApiResult.Failure(ApiResult.Kind.HTTP, 401)
            val current = store.read() ?: return@withLock ApiResult.Failure(ApiResult.Kind.HTTP, 401)
            if (current.refreshToken != snapshot.second.refreshToken) return@withLock ApiResult.Success(current, 200)
            val result = try {
                apiCall { auth.refresh(RefreshTokenRequest(current.refreshToken)) }
            } catch (e: CancellationException) {
                // The server may have rotated the token before cancellation; do not reuse it.
                withContext(NonCancellable) { generation++; store.replace(null) }
                throw e
            }
            when (result) {
                is ApiResult.Success -> {
                    val tokens = result.data?.tokens()
                    if (tokens == null) { generation++; store.replace(null); ApiResult.Failure(ApiResult.Kind.PROTOCOL, result.status) }
                    else { store.replace(tokens); ApiResult.Success(tokens, result.status) }
                }
                is ApiResult.Failure -> {
                    // Any ambiguous refresh outcome may have consumed the previous token.
                    generation++; store.replace(null); result
                }
            }
        }
        if (refreshed is ApiResult.Failure) return refreshed
        val refreshedTokens = (refreshed as ApiResult.Success).data ?: return ApiResult.Failure(ApiResult.Kind.PROTOCOL)
        // A concurrent logout must invalidate the replay before it begins.
        return mutex.withLock {
            if (generation != snapshot.first || store.read()?.refreshToken != refreshedTokens.refreshToken) ApiResult.Failure(ApiResult.Kind.HTTP, 401)
            else call(refreshedTokens.authorization())
        }
    }
}
private fun TokenResponse.tokens() = SessionTokens(tokenType, accessToken, refreshToken)
private fun SessionTokens.authorization() = "$tokenType $accessToken"
