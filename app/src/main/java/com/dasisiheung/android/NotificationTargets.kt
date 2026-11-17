package com.dasisiheung.android

internal data class NotificationTargets(val conversation: String? = null, val application: String? = null)

/** Drain extras when queued, so consuming Compose state cannot leave an old target on the stored Activity intent. */
internal fun takeNotificationTargets(read: (String) -> String?, remove: (String) -> Unit): NotificationTargets {
    fun take(key: String): String? {
        val value = read(key)
        remove(key)
        return value?.toLongOrNull()?.takeIf { it > 0 }?.toString()
    }
    return NotificationTargets(take(ChatNotifier.EXTRA_CONVERSATION_ID), take(ChatNotifier.EXTRA_APPLICATION_ID))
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
