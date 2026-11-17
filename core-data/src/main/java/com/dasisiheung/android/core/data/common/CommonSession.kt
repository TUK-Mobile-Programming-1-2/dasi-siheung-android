package com.dasisiheung.android.core.data.common

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Result of asking the session layer to drop the credentials. */
sealed interface SignOutOutcome {
    /** Credentials were cleared by the secure session abstraction. */
    data object Done : SignOutOutcome
    /** The identity that asked is no longer the current one (or nobody is signed in): nothing was cleared. */
    data object Stale : SignOutOutcome
    /** No secure bridge is available; nothing was cleared and the caller must not navigate as if it had. */
    data class Unavailable(val reason: String) : SignOutOutcome
}

/**
 * One coherent view of "who is signed in": the [role] and the [scope] of the identity always change together, in a
 * single emission. [scope] advances for EVERY identity replacement (sign-in, sign-out, withdraw, account switch),
 * also between two accounts of the same role, so state and in-flight work can be tied to exactly one identity.
 */
data class SessionSnapshot(
    val role: AccountRole?,
    val scope: Long,
    /** Signed out by the server (refresh token dead, account no longer usable), not by the user: the login screen says so. */
    val expired: Boolean = false,
    /** Signed out because the server confirmed the account's withdrawal: the login screen says so. */
    val withdrawn: Boolean = false,
    /** Stable server member ID; published atomically with the in-process scope. */
    val memberId: Long? = null,
) {
    override fun toString() = "SessionSnapshot(role=$role, scope=$scope, expired=$expired, withdrawn=$withdrawn)"
}

/**
 * Seam between the 02 common screens and the authentication/session layer owned by the auth host.
 * The host binds an implementation that reads the real authenticated identity and clears credentials through the
 * existing secure session abstraction ([com.dasisiheung.android.core.data.SessionRepository]) once that store exists.
 */
interface AuthenticatedSession {
    val snapshot: StateFlow<SessionSnapshot>

    /** Loads a stored identity into [snapshot]; the host waits for it before choosing login or signed-in. Idempotent. */
    suspend fun restore() {}

    /** Role of the signed-in account, or null when nobody is authenticated (derived from [snapshot]). */
    val role: StateFlow<AccountRole?> get() = mapState(snapshot) { it.role }

    /**
     * Signs out only if [expected] is still the current snapshot, as ONE atomic compare-and-clear. A caller that
     * started its work as another identity gets [SignOutOutcome.Stale] and the newer identity is left untouched.
     */
    suspend fun signOut(expected: SessionSnapshot): SignOutOutcome

    /** Server-confirmed account removal: also close the in-memory identity if local credential deletion fails. */
    suspend fun endAfterWithdrawal(expected: SessionSnapshot): SignOutOutcome = signOut(expected)

    /** Signs out the identity that is current right now. Long operations must capture [snapshot] up front instead. */
    suspend fun signOut(): SignOutOutcome = signOut(snapshot.value)
}

/** Default binding until the secure session store is wired: no identity, and sign-out is refused instead of faked. */
class PendingAuthenticatedSession : AuthenticatedSession {
    override val snapshot: StateFlow<SessionSnapshot> = MutableStateFlow(SessionSnapshot(null, 0L)).asStateFlow()
    override suspend fun signOut(expected: SessionSnapshot) =
        SignOutOutcome.Unavailable("secure session store is not wired to the common screens yet")
}
