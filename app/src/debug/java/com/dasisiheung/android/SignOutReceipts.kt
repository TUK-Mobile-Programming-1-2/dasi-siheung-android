package com.dasisiheung.android

import com.dasisiheung.android.core.data.common.AuthenticatedSession
import com.dasisiheung.android.core.data.common.SessionSnapshot
import com.dasisiheung.android.core.data.common.SignOutOutcome

/**
 * DEBUG PREVIEW ONLY. Evidence that a sign-out really completed: "[signedOut] was cleared and left [result]".
 * Common calls the host's `toLogin` only AFTER `signOut(expected)` returned Done, i.e. after the session already moved
 * to a signed-out snapshot, so a provider-origin callback can no longer prove itself by comparing with its own
 * (now replaced) snapshot. It is accepted only with the receipt of exactly its own sign-out, and only while the session
 * is still the very snapshot that sign-out produced: a newer identity (or any other change) invalidates it.
 */
class SignOutReceipts {
    @Volatile private var last: Pair<SessionSnapshot, SessionSnapshot>? = null

    fun record(signedOut: SessionSnapshot, result: SessionSnapshot) { last = signedOut to result }

    fun confirms(origin: SessionSnapshot, current: SessionSnapshot) = last == (origin to current)
}

/**
 * Debug binding of [AuthenticatedSession]: delegates everything and records a receipt for every successful
 * compare-and-clear. A Stale or Unavailable outcome records nothing. Single-threaded use (main) is assumed for the read
 * of the resulting snapshot, as for the fixture itself.
 */
class ReceiptingSession(private val delegate: AuthenticatedSession, private val receipts: SignOutReceipts) : AuthenticatedSession {
    override val snapshot get() = delegate.snapshot
    override suspend fun signOut(expected: SessionSnapshot): SignOutOutcome =
        delegate.signOut(expected).also { if (it is SignOutOutcome.Done) receipts.record(expected, delegate.snapshot.value) }
}
