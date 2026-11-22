package com.dasisiheung.android.core.data.remote

import com.dasisiheung.android.core.data.explore.InboxItem
import com.dasisiheung.android.core.data.explore.InboxRepository

/** 알림함(GET/POST `/api/v1/notifications`). */
class RemoteInboxRepository(private val api: DasiApi) : InboxRepository {
    /** 알림을 끝까지 받는다(첫 100건에서 잘리지 않게). */
    override suspend fun items(): List<InboxItem> =
        fetchAllPages({ it.id }) { page -> ApiCall.call { api.notifications(page = page, size = SERVER_PAGE_MAX) } }.map { it.toInboxItem() }

    override suspend fun unreadCount(): Int =
        ApiCall.call { api.unreadNotificationCount() }.count.toInt()

    override suspend fun markRead(id: String) {
        val notificationId = id.toLongOrNull()?.takeIf { it > 0 } ?: return
        ApiCall.call { api.markNotificationRead(notificationId) }
    }

    override suspend fun markAllRead() {
        ApiCall.call { api.markAllNotificationsRead() }
    }
}
