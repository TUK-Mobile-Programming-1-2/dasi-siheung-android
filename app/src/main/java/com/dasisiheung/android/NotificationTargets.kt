package com.dasisiheung.android

import com.dasisiheung.android.core.data.common.AccountRole
import com.dasisiheung.android.core.data.common.SessionSnapshot

/** Where a tap on a notification this app posted leads. */
internal enum class NotificationDestination(val path: String) { CHAT("chat"), APPLICATION("application") }

/**
 * A tap target tied to the account that posted the notification. It travels as Intent data, never extras: PendingIntent
 * identity compares data (so a chat and an application with the same number never share one), and a mutable reply
 * PendingIntent's sender can fill extras but not data that is already set.
 */
internal data class NotificationTap(val destination: NotificationDestination, val id: String, val memberId: Long, val role: AccountRole) {
    fun uri() = "$SCHEME://${destination.path}/$id?member=$memberId&role=${role.name}"

    /** Only the posting account may follow it; nobody signed in counts as a mismatch. */
    fun ownedBy(identity: SessionSnapshot) = identity.memberId == memberId && identity.role == role

    companion object {
        const val SCHEME = "dasi-notification"
        private val FORMAT = Regex("$SCHEME://(chat|application)/([1-9][0-9]{0,18})\\?member=([1-9][0-9]{0,18})&role=(CREATOR|PROVIDER)")

        /** Null without a posting identity: the tap then only opens the app. */
        fun of(destination: NotificationDestination, id: String, identity: SessionSnapshot): NotificationTap? {
            val target = id.toLongOrNull()?.takeIf { it > 0 } ?: return null
            return NotificationTap(destination, target.toString(), identity.memberId?.takeIf { it > 0 } ?: return null, identity.role ?: return null)
        }

        fun parse(uri: String?): NotificationTap? {
            val (path, id, member, role) = FORMAT.matchEntire(uri ?: return null)?.destructured ?: return null
            id.toLongOrNull() ?: return null // 19 digits can still overflow
            return NotificationTap(NotificationDestination.entries.first { it.path == path }, id, member.toLongOrNull() ?: return null, AccountRole.valueOf(role))
        }
    }
}

/** Saveable graph identity survives process recreation; request scope continues to fence in-flight work. */
internal fun signedInGraphKey(identity: com.dasisiheung.android.core.data.common.SessionSnapshot): String {
    val member = requireNotNull(identity.memberId)
    val role = requireNotNull(identity.role)
    return "signed-in:$member:${role.name}"
}

/** A target stays queued until the provider root exists, then is handed off exactly once. */
internal fun deliverProviderApplication(target: String?, open: ((String) -> Boolean)?, consumed: () -> Unit) {
    if (target == null || open == null) return
    if (open(target)) consumed()
}

/** Durable generation survives process restore but changes when a live account scope is replaced. */
internal fun nextProviderGeneration(generation: Long, previousScope: Long, currentScope: Long): Long =
    if (previousScope == currentScope) generation else generation + 1

/** Ready, authoritative lists can reject stale/deleted targets once instead of retaining them forever. */
internal fun deliverReadyProviderTarget(
    id: String,
    state: com.dasisiheung.android.feature.provider.ProviderUiState,
    open: (String) -> Boolean,
): Boolean {
    if (!state.showsTabBar || state.submitting || state.detailLoading || state.loading || state.error != null || state.requestsStale) return false
    val pending = state.requests.any { it.id == id && it.status == com.dasisiheung.android.feature.provider.RequestStatus.Pending }
    val opened = open(id)
    return opened || !pending
}

internal fun providerModelKey(generation: Long): String = "provider:$generation"

internal object SignedInProcessEpoch { val id: String = java.util.UUID.randomUUID().toString() }
internal data class ProviderGenerationState(val generation: Long, val scope: Long, val process: String)
internal fun advanceProviderGeneration(previous: ProviderGenerationState, scope: Long, process: String): ProviderGenerationState =
    if (previous.process != process) previous.copy(scope = scope, process = process)
    else previous.copy(generation = nextProviderGeneration(previous.generation, previous.scope, scope), scope = scope)
