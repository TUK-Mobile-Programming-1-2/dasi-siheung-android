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
