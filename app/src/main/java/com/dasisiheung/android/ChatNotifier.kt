package com.dasisiheung.android

import android.Manifest
import android.app.Activity
import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.os.Bundle
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.dasisiheung.android.core.data.auth.AuthRepository
import com.dasisiheung.android.core.data.auth.SessionState
import com.dasisiheung.android.core.data.common.ChatRepository
import com.dasisiheung.android.core.data.common.Conversation
import com.dasisiheung.android.core.data.common.NotificationSettings
import com.dasisiheung.android.core.data.common.NotificationSettingsRepository
import com.dasisiheung.android.core.data.remote.UnreadBadge
import com.dasisiheung.android.core.data.tryOrNull
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.LocalTime
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 새 채팅 메시지를 휴대폰 알림으로 알려 준다.
 *
 * 기본은 서버가 보내는 FCM 푸시([DasiMessagingService])다. 여기서는 푸시가 오지 않는 경우를 위한 보조로,
 * 앱이 **백그라운드이고** 채팅 알림이 켜져 있고 알림 권한이 있을 때만 [POLL_MS]마다 대화 목록을 불러
 * 안읽은 메시지가 늘었는지 본다. 앱이 화면에 떠 있을 때는 목록·대화방이 바로 바뀌므로 부르지 않는다.
 */
@Singleton
class ChatNotifier @Inject constructor(
    @ApplicationContext private val context: Context,
    private val auth: AuthRepository,
    private val chat: ChatRepository,
    private val settings: NotificationSettingsRepository,
    private val badge: UnreadBadge,
    private val center: ChatNotificationCenter,
    private val identity: com.dasisiheung.android.core.data.common.AuthenticatedSession,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** 대화 번호 → 마지막으로 확인한 (안읽은 수, 마지막 메시지). 알림을 중복으로 띄우지 않으려고 비교한다. */
    private val seen = HashMap<String, Pair<Int, String>>()

    @Volatile private var startedActivities = 0
    val foreground get() = startedActivities > 0

    fun start(app: Application) {
        createChannel()
        app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) {
                // 앱을 열면 쌓여 있던 채팅 알림은 지운다(목록·대화방에서 바로 보이므로).
                if (startedActivities++ == 0) {
                    center.clearAll()
                    scope.launch { badge.refresh() } // 앱으로 돌아오면 배지부터 바로 맞춘다.
                }
            }
            override fun onActivityStopped(activity: Activity) { startedActivities-- }
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityResumed(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
        scope.launch {
            auth.session.collectLatest { session ->
                seen.clear()
                if (session is SessionState.LoggedIn) pollWhileLoggedIn() else badge.clear()
            }
        }
        // 하단 탭 '채팅' 숫자 배지: 앱이 화면에 있는 동안 서버의 탭 배지용 API로 짧은 간격마다 맞춘다.
        scope.launch {
            auth.session.collectLatest { session ->
                while (session is SessionState.LoggedIn && scope.isActive) {
                    if (foreground) badge.refresh()
                    delay(BADGE_POLL_MS)
                }
            }
        }
    }

    /** 알림을 띄울 수 있는 상태일 때만 대화 목록을 부른다. */
    private fun shouldPoll() = !foreground && chatAllowed(settings.settings.value) && canPost()

    private suspend fun pollWhileLoggedIn() {
        var baseline = true
        while (scope.isActive) {
            if (shouldPoll()) {
                val origin = identity.snapshot.value
                val list = tryOrNull { chat.conversations() }
                if (list != null) {
                    // 처음 한 번은 지금 상태를 기억만 한다(이미 있던 안읽음으로 알림이 쏟아지지 않게).
                    if (!baseline && identity.snapshot.value == origin) notifyNew(list, origin)
                    remember(list)
                    baseline = false
                }
            } else {
                // 앱이 화면에 있거나 알림을 못 띄우는 동안은 부르지 않는다. 다시 시작할 때 지금 상태를 새로 기억한다.
                baseline = true
            }
            delay(POLL_MS)
        }
    }

    private fun remember(list: List<Conversation>) {
        seen.clear()
        list.forEach { seen[it.id] = it.unread to it.lastMessage }
    }

    private suspend fun notifyNew(list: List<Conversation>, origin: com.dasisiheung.android.core.data.common.SessionSnapshot) {
        val s = settings.settings.value
        if (foreground || !chatAllowed(s) || !canPost()) return
        list.filter { c ->
            val before = seen[c.id]
            // 안읽은 수가 늘었거나, 읽은 뒤 새 메시지가 와서 마지막 메시지가 바뀐 경우.
            c.unread > 0 && (before == null || c.unread > before.first || c.lastMessage != before.second)
        }.forEach { post(it, origin) }
    }

    /** 설정 > 알림에서 푸시·채팅 알림이 켜져 있고, 방해금지 시간이 아닐 때만. */
    private fun chatAllowed(s: NotificationSettings): Boolean {
        if (!s.push || !s.chat) return false
        if (!s.dndEnabled) return true
        val hour = LocalTime.now().hour
        val inDnd = if (s.dndStartHour <= s.dndEndHour) hour in s.dndStartHour until s.dndEndHour
        else hour >= s.dndStartHour || hour < s.dndEndHour
        return !inDnd
    }

    private fun canPost(): Boolean =
        Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** 안 읽은 메시지를 서버에서 불러 알림 하나에 쌓아 보여 준다(못 불러오면 마지막 메시지만). */
    private suspend fun post(c: Conversation, origin: com.dasisiheung.android.core.data.common.SessionSnapshot) {
        if (origin.role == null) return
        val lines = tryOrNull { chat.messages(c.id, size = c.unread.toInt().coerceIn(1, 10)) }.orEmpty()
            .filter { !it.mine }
            .map { ChatNotificationCenter.Line(it.id.toLongOrNull() ?: 0, it.senderName?.takeIf { n -> n.isNotBlank() } ?: c.title, it.content) }
            .takeLast(c.unread.coerceAtLeast(1))
            .ifEmpty { listOf(ChatNotificationCenter.Line(0, c.title, c.lastMessage)) }
        center.replace(c.id, c.title, c.context, lines, origin)
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT < 26) return
        val channel = NotificationChannel(CHANNEL_ID, "채팅 알림", NotificationManager.IMPORTANCE_HIGH)
            .apply { description = "공간 제공자와 주고받는 새 메시지" }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    companion object {
        const val EXTRA_CONVERSATION_ID = "conversationId"
        /** 서버 푸시 data의 신청 번호 키(역제안 도착 등). 알림을 누르면 그 신청 상세를 연다. */
        const val EXTRA_APPLICATION_ID = "applicationId"
        /** 서버가 채팅 푸시의 `channel_id`로 보내는 값과 같아야 한다. */
        const val CHANNEL_ID = "chat"
        /** 서버 푸시의 `android.notification.tag`("conversation-5")와 같은 규칙. */
        fun conversationTag(conversationId: String) = "conversation-$conversationId"
        /** 알림 오른쪽의 컬러 로고. 작은 아이콘은 단색 실루엣만 되므로 컬러는 여기서 보여 준다. 어댑티브 아이콘(mipmap)은 비트맵으로 못 읽어 PNG를 따로 둔다. */
        fun largeIcon(context: Context): Bitmap? = BitmapFactory.decodeResource(context.resources, R.drawable.ic_notification_logo)
        private const val POLL_MS = 60_000L
        private const val BADGE_POLL_MS = 10_000L
    }
}
