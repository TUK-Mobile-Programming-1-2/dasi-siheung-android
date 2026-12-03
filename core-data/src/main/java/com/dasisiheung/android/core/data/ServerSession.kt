package com.dasisiheung.android.core.data

import android.content.Context
import com.dasisiheung.android.core.data.common.AccountRole
import com.dasisiheung.android.core.data.common.AuthenticatedSession
import com.dasisiheung.android.core.data.common.SessionSnapshot
import com.dasisiheung.android.core.data.common.SignOutOutcome
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import retrofit2.create
import java.io.File

/**
 * Authenticated calls for one identity. A call for an [origin] that is no longer current is not sent and answers 401,
 * so old work can never run as, or land on, the next account.
 */
interface AuthorizedCalls {
    val snapshot: StateFlow<SessionSnapshot>
    /** [call] must be read-only: a 401 refreshes the token and replays it once. */
    suspend fun <T> read(origin: SessionSnapshot, call: suspend (String) -> ApiResult<T>): ApiResult<T>
    /**
     * [call] is sent at most once. On a 401 only the token is renewed (or the dead session cleared) and the 401 is
     * returned: repeating the mutation stays a decision of the user.
     */
    suspend fun <T> mutateOnce(origin: SessionSnapshot, call: suspend (String) -> ApiResult<T>): ApiResult<T>
}

/**
 * The real auth binding: login/signup against the server, and the identity the guards read. Every store write passes
 * through [observed], inside [SessionRepository]'s lock, so login, refresh, logout and server-side expiry all publish
 * the same way. The role only ever comes from the server; the COM-00 choice is a UI preference and is not consulted.
 */
class ServerSession(
    store: SessionStore,
    private val authApi: RemoteAuthApi,
    private val memberApi: RemoteMemberApi,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    private val onTokensChanged: ((SessionTokens?) -> Unit)? = null,
    /** 로그아웃 요청(토큰 폐기) 전에 한 번 부른다. 아직 로그인 상태라 인증이 필요한 정리(푸시 토큰 해제 등)를 여기서 한다. 실패해도 로그아웃은 계속된다. */
    private val beforeSignOut: (suspend () -> Unit)? = null,
) : AuthRepository, AuthenticatedSession, AuthorizedCalls {
    private val state = MutableStateFlow(SessionSnapshot(null, 0L))
    override val snapshot: StateFlow<SessionSnapshot> = state.asStateFlow()

    @Volatile private var memberId: Long? = null
    @Volatile private var signingOut = false
    @Volatile private var withdrawing = false
    private val restoreLock = Mutex()
    private var restored = false
    internal var verification: Job? = null

    private val observed = object : SessionStore {
        // signingOut lives only inside the clear's lock: every way out of it consumes the flag before the lock is released.
        override suspend fun read() = try { store.read() } catch (e: Exception) { signingOut = false; throw e }
        override suspend fun replace(tokens: SessionTokens?) {
            try {
                store.replace(tokens)
            } catch (e: Exception) {
                // A user's sign-out reports Unavailable and keeps the role, so they can retry. Otherwise the server ended
                // this session: fail closed for this run. The file stays, so the next start verifies it again.
                if (tokens == null) { if (signingOut) signingOut = false else publish(null) }
                throw e
            }
            publish(tokens)
        }
    }
    private val sessions = SessionRepository(observed, authApi)

    /** A refresh for the same member is not a new identity: [SessionSnapshot.scope] advances only when the identity changes. */
    private fun publish(tokens: SessionTokens?) {
        val role = tokens?.role?.toAccountRole()
        val sameMember = tokens?.memberId != null && tokens.memberId == memberId
        val withdrawn = withdrawing
        val expired = !signingOut && !withdrawn
        if (tokens == null) { signingOut = false; withdrawing = false } // consumed inside the clear's lock: the revocation that follows runs outside it
        state.update { current ->
            when {
                tokens == null -> if (current.role == null) current else SessionSnapshot(null, current.scope + 1, expired = expired, withdrawn = withdrawn)
                sameMember && role == current.role -> current
                else -> SessionSnapshot(role, current.scope + 1, memberId = tokens.memberId)
            }
        }
        memberId = tokens?.memberId
        onTokensChanged?.invoke(tokens)
    }

    override suspend fun login(email: String, password: String): AuthResult {
        val ticket = sessions.beginLogin()
        val response = when (val result = apiCall { authApi.login(LoginRequest(email, password)) }) {
            is ApiResult.Failure -> return result.toAuthResult()
            is ApiResult.Success -> result.data ?: return AuthResult.Failed(AuthFailure.UNKNOWN)
        }
        if (response.member.role.toAccountRole() == null) { // ADMIN has no mobile host
            revoke(response.refreshToken)
            return AuthResult.Failed(AuthFailure.UNSUPPORTED_ACCOUNT)
        }
        val installed = try {
            sessions.replaceAfterLogin(ticket, response)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false // the Keystore or the disk refused: not signed in, so the tokens must not stay valid
        }
        if (installed) return AuthResult.Success
        revoke(response.refreshToken) // also a newer login or a logout that overtook this one
        return AuthResult.Failed(AuthFailure.UNKNOWN)
    }

    override suspend fun sendPhoneCode(phone: String): AuthResult =
        when (val result = apiCall { authApi.sendPhoneOtp(PhoneOtpRequest(phone)) }) {
            is ApiResult.Failure -> result.toAuthResult()
            is ApiResult.Success -> AuthResult.Success
        }

    override suspend fun verifyPhoneCode(phone: String, code: String): AuthResult =
        when (val result = apiCall { authApi.verifyPhoneOtp(PhoneOtpVerifyRequest(phone, code)) }) {
            is ApiResult.Failure -> result.toAuthResult()
            is ApiResult.Success -> result.data?.let { AuthResult.Verified(it.phoneVerificationToken) } ?: AuthResult.Failed(AuthFailure.UNKNOWN)
        }

    override suspend fun signup(role: UserRole, email: String, password: String, name: String, phone: String, phoneVerificationToken: String): AuthResult =
        when (val result = apiCall { authApi.signup(SignupRequest(email, password, name, phone, phoneVerificationToken, role.toSignupRole())) }) {
            is ApiResult.Failure -> result.toAuthResult()
            is ApiResult.Success -> if (result.data == null) AuthResult.Failed(AuthFailure.UNKNOWN) else AuthResult.Success
        }

    /** The stored role opens the app immediately, also offline; the server then confirms it in the background. */
    override suspend fun restore() {
        restoreLock.withLock {
            if (restored) return
            val tokens = try {
                sessions.current()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null // unreadable right now: log in again for this run, the file is left alone
            }
            restored = true
            if (tokens != null) {
                publish(tokens)
                val identity = state.value
                verification = scope.launch { verify(tokens, identity) }
            }
        }
    }

    /** A network failure keeps the session (offline restore); a dead refresh token is cleared by [SessionRepository]. */
    private suspend fun verify(tokens: SessionTokens, identity: SessionSnapshot) {
        try {
            val me = sessions.readWithRefresh { apiCall { memberApi.me(it) } }
            val profile = (me as? ApiResult.Success)?.data
            // A withdrawn member's access token stays valid until it expires, but the server no longer knows the member.
            val gone = (me as? ApiResult.Failure)?.error?.code == MEMBER_NOT_FOUND
            if (identity.role == null || gone || (profile != null && (profile.status != "ACTIVE" || profile.id != tokens.memberId || profile.role != tokens.role))) {
                sessions.logout { state.value == identity }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // The store failed; [observed] has already failed closed if this was a clear.
        }
    }

    private val staleIdentity = ApiResult.Failure(ApiResult.Kind.HTTP, 401)

    override suspend fun <T> read(origin: SessionSnapshot, call: suspend (String) -> ApiResult<T>): ApiResult<T> {
        val result = sessions.readWithRefresh({ state.value == origin }, call)
        return if (state.value == origin) result else staleIdentity
    }

    override suspend fun <T> mutateOnce(origin: SessionSnapshot, call: suspend (String) -> ApiResult<T>): ApiResult<T> {
        val result = sessions.mutateOnce({ state.value == origin }, call)
        if (state.value != origin) return staleIdentity // like read(): a reply for an old identity is not handed to the new one
        if (result is ApiResult.Failure && result.status == 401) {
            try {
                sessions.readWithRefresh({ state.value == origin }) { apiCall { memberApi.me(it) } }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // The store failed; [observed] has already failed closed if this was a clear.
            }
        }
        return result
    }

    override suspend fun signOut(expected: SessionSnapshot): SignOutOutcome {
        var cleared = false
        return try {
            if (expected.role != null && state.value == expected) {
                try { beforeSignOut?.invoke() } catch (e: CancellationException) { throw e } catch (_: Exception) { }
            }
            sessions.logout {
                cleared = expected.role != null && state.value == expected
                signingOut = cleared
                cleared
            }
            if (cleared) SignOutOutcome.Done else SignOutOutcome.Stale
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            SignOutOutcome.Unavailable("secure session store failed")
        }
    }

    override suspend fun endAfterWithdrawal(expected: SessionSnapshot): SignOutOutcome {
        var matched = false
        return try {
            sessions.logoutAfterWithdrawal(onClearFailure = { publish(null) }) {
                matched = expected.role != null && state.value == expected
                signingOut = matched
                withdrawing = matched
                matched
            }
            if (matched) SignOutOutcome.Done else SignOutOutcome.Stale
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            SignOutOutcome.Unavailable("secure session store failed after withdrawal")
        }
    }

    private suspend fun revoke(refreshToken: String) {
        withContext(NonCancellable) { apiCall { authApi.logout(RefreshTokenRequest(refreshToken)) } }
    }
}

/** Only meaningful for the signed-in member's own calls: elsewhere the server uses this code for other members. */
internal const val MEMBER_NOT_FOUND = "MEMBER_NOT_FOUND"

/** API boundary: the server's USER is the app's CREATOR. ADMIN and unknown values get no role. */
internal fun String.toAccountRole(): AccountRole? = when (this) {
    "USER" -> AccountRole.CREATOR
    "PROVIDER" -> AccountRole.PROVIDER
    else -> null
}

private fun ApiResult.Failure.toAuthResult(): AuthResult.Failed = when {
    kind == ApiResult.Kind.NETWORK -> AuthResult.Failed(AuthFailure.NETWORK)
    error?.code == "INVALID_CREDENTIALS" -> AuthResult.Failed(AuthFailure.INVALID_CREDENTIALS)
    error?.code == "DUPLICATE_EMAIL" -> AuthResult.Failed(AuthFailure.DUPLICATE_EMAIL)
    error?.code == "ACCOUNT_SUSPENDED" -> AuthResult.Failed(AuthFailure.SUSPENDED)
    error?.code == "INVALID_OTP_CODE" -> AuthResult.Failed(AuthFailure.INVALID_OTP)
    error?.code == "INVALID_PHONE_VERIFICATION" || error?.code == "PHONE_VERIFICATION_MISMATCH" -> AuthResult.Failed(AuthFailure.PHONE_NOT_VERIFIED)
    error?.code == "INVALID_INPUT" -> AuthResult.Failed(AuthFailure.INVALID_INPUT, error.fieldErrors?.firstOrNull()?.reason)
    else -> AuthResult.Failed(AuthFailure.UNKNOWN)
}

fun serverSession(
    context: Context,
    baseUrl: String = BuildConfig.API_BASE_URL,
    onTokensChanged: ((SessionTokens?) -> Unit)? = null,
    beforeSignOut: (suspend () -> Unit)? = null,
): ServerSession {
    val retrofit = backendRetrofit(baseUrl, http)
    val store = EncryptedFileSessionStore(File(context.noBackupFilesDir, "session.bin")) { keystoreSessionKey() }
    return ServerSession(store, retrofit.create(), retrofit.create(), onTokensChanged = onTokensChanged, beforeSignOut = beforeSignOut)
}
