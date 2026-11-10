package com.dasisiheung.android.core.data

import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable

/** Implementations must atomically replace the pair using private encrypted storage backed by Android Keystore
 * ([EncryptedFileSessionStore] in production). Never persist passwords or OTPs. */
interface SessionStore {
    suspend fun read(): SessionTokens?
    suspend fun replace(tokens: SessionTokens?)
}
/** [memberId] and [role] are the server's answer at login/refresh, kept so a restart restores the identity offline. */
@Serializable
class SessionTokens(
    val tokenType: String,
    val accessToken: String,
    val refreshToken: String,
    val memberId: Long? = null,
    val role: String? = null,
    val name: String? = null,
    val email: String? = null,
) {
    override fun toString(): String = "SessionTokens(redacted)"
}

/** One instance must own each store. The Retrofit client must use a bounded callTimeout because
 * refresh and its commit run noncancellably. The supplied closure must be read-only: it may be
 * replayed once after a 401. Mutations must never be passed to this helper. */
class SessionRepository(private val store: SessionStore, private val auth: RemoteAuthApi) {
    private val mutex = Mutex()
    private val refreshMutex = Mutex()
    private var generation = 0L

    /** Capture before starting login; logout or a newer login invalidates older responses. */
    suspend fun beginLogin(): Long = mutex.withLock { ++generation }
    suspend fun replaceAfterLogin(ticket: Long, response: TokenResponse): Boolean = withContext(NonCancellable) {
        mutex.withLock {
            if (ticket != generation) false else { generation++; store.replace(response.tokens()); true }
        }
    }

    suspend fun current(): SessionTokens? = mutex.withLock { store.read() }

    /** Clears only if [precondition] holds, checked atomically with the clear. Returns null when nothing was revoked.
     * The revocation also survives the caller's cancellation: the screen that asked is torn down as soon as the
     * session clears, and an unrevoked refresh token would stay valid on the server. */
    suspend fun logout(precondition: () -> Boolean = { true }): ApiResult<kotlinx.serialization.json.JsonElement>? =
        clearAndRevoke(precondition, {})

    /** Server-confirmed removal differs from a retryable user sign-out when local storage fails. */
    internal suspend fun logoutAfterWithdrawal(onClearFailure: () -> Unit, precondition: () -> Boolean): ApiResult<kotlinx.serialization.json.JsonElement>? =
        clearAndRevoke(precondition, onClearFailure)

    private suspend fun clearAndRevoke(precondition: () -> Boolean, onClearFailure: () -> Unit): ApiResult<kotlinx.serialization.json.JsonElement>? = withContext(NonCancellable) {
        val previous = mutex.withLock {
            if (precondition()) {
                generation++
                try { store.read().also { store.replace(null) } } catch (e: Exception) {
                    // Runs under this same lock: a failed old clear must never close a newer login.
                    onClearFailure()
                    throw e
                }
            } else null
        }
        previous?.let { apiCall { auth.logout(RefreshTokenRequest(it.refreshToken)) } }
    }

    /** One attempt with the current token, only if [precondition] holds when it is read. Never refreshes and never replays. */
    suspend fun <T> mutateOnce(precondition: () -> Boolean, call: suspend (String) -> ApiResult<T>): ApiResult<T> {
        val tokens = mutex.withLock { if (precondition()) store.read() else null } ?: return ApiResult.Failure(ApiResult.Kind.HTTP, 401)
        return call(tokens.authorization())
    }

    /** Reads the token only if [precondition] holds, checked atomically with the read. */
    suspend fun <T> readWithRefresh(precondition: () -> Boolean = { true }, call: suspend (String) -> ApiResult<T>): ApiResult<T> {
        val snapshot = mutex.withLock { if (precondition()) store.read()?.let { generation to it } else null }
            ?: return ApiResult.Failure(ApiResult.Kind.HTTP, 401)
        val first = call(snapshot.second.authorization())
        if (first !is ApiResult.Failure || first.status != 401) return first

        val refreshed = refreshMutex.withLock {
            val current = mutex.withLock {
                if (generation == snapshot.first) store.read() else null
            } ?: return@withLock ApiResult.Failure(ApiResult.Kind.HTTP, 401)
            if (current.refreshToken != snapshot.second.refreshToken) return@withLock ApiResult.Success(current, 200)

            val result = withContext(NonCancellable) {
                val response = apiCall { auth.refresh(RefreshTokenRequest(current.refreshToken)) }
                val normalized = if (response is ApiResult.Success && response.data == null)
                    ApiResult.Failure(ApiResult.Kind.PROTOCOL, response.status) else response
                var revoke: SessionTokens? = null
                val committed: Result<ApiResult<SessionTokens>> = runCatching { mutex.withLock {
                    if (generation != snapshot.first) {
                        if (normalized is ApiResult.Success) revoke = normalized.data?.tokens()
                        ApiResult.Failure(ApiResult.Kind.HTTP, 401)
                    } else when (normalized) {
                        is ApiResult.Success -> {
                            val tokens = requireNotNull(normalized.data).tokens()
                            if (tokens.answersFor(current)) {
                                store.replace(tokens)
                                ApiResult.Success(tokens, normalized.status)
                            } else {
                                revoke = tokens
                                generation++; store.replace(null)
                                ApiResult.Failure(ApiResult.Kind.HTTP, 401)
                            }
                        }
                        is ApiResult.Failure -> {
                            if (normalized.status == 401 || normalized.status == 403 || normalized.kind == ApiResult.Kind.PROTOCOL) {
                                generation++; store.replace(null)
                            }
                            normalized
                        }
                    }
                } }
                revoke?.let { apiCall { auth.logout(RefreshTokenRequest(it.refreshToken)) } } // also when the store refused: nobody holds this token
                committed.getOrThrow()
            }
            currentCoroutineContext().ensureActive()
            result
        }
        if (refreshed is ApiResult.Failure) return refreshed
        val tokens = (refreshed as ApiResult.Success).data ?: return ApiResult.Failure(ApiResult.Kind.PROTOCOL)
        val valid = mutex.withLock { generation == snapshot.first && store.read()?.refreshToken == tokens.refreshToken }
        return if (valid) call(tokens.authorization()) else ApiResult.Failure(ApiResult.Kind.HTTP, 401)
    }
}
private fun TokenResponse.tokens() = SessionTokens(tokenType, accessToken, refreshToken, member.id, member.role, member.name, member.email)
private fun SessionTokens.authorization() = "$tokenType $accessToken"
/** A refresh never changes who is signed in, and stored tokens without an identity cannot gain one this way. */
private fun SessionTokens.answersFor(stored: SessionTokens) = memberId == stored.memberId && role == stored.role && role?.toAccountRole() != null
