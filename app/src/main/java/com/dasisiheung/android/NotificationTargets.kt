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
