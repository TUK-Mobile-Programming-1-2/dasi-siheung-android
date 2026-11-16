package com.dasisiheung.android

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.dasisiheung.android.core.data.common.ChatRepository
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.runBlocking

/**
 * 서버가 FCM으로 보낸 푸시를 받는다(채팅 새 메시지, 공간 제공자에게 이용 신청 도착 등).
 *
 * 앱이 백그라운드·종료 상태이고 메시지에 `notification`(title·body)이 있으면 시스템이 알림을 직접 띄운다.
 * 이 서비스는 앱이 화면에 떠 있을 때의 `notification` 메시지와 `data`만 있는 메시지를 알림으로 만든다.
 * 서버(백엔드 PR #56) 채팅 푸시: notification{title=보낸 사람, body=앞 100자}, data{type=CHAT_MESSAGE, conversationId, messageId},
 * android{channel_id=chat, tag=conversation-N}. 백그라운드에서는 시스템이 "chat" 채널로 띄우고, 탭하면 data가 인텐트 extra로 MainActivity에 전달된다.
 * 서버가 `notification` 블록을 빼고 data만 보내면(senderName·content·createdAt) [handleChatData]가 알림을 만든다.
 * 수신 여부·방해금지 시간은 서버가 설정(`/members/me/notification-settings`)을 보고 지킨다.
 */
@AndroidEntryPoint
class DasiMessagingService : FirebaseMessagingService() {
    @Inject lateinit var registrar: PushTokenRegistrar
    @Inject lateinit var chatNotifier: ChatNotifier
    @Inject lateinit var center: ChatNotificationCenter
    @Inject lateinit var chat: ChatRepository

    override fun onNewToken(token: String) = registrar.onNewToken(token)

    override fun onMessageReceived(message: RemoteMessage) {
        if (handleChatData(message)) return
        val title = message.notification?.title ?: message.data["title"] ?: return
        val body = message.notification?.body ?: message.data["body"].orEmpty()
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val conversationId = message.data[ChatNotifier.EXTRA_CONVERSATION_ID]
        // 채팅 푸시(type=CHAT_MESSAGE)는 앱이 화면에 있으면 목록·대화방이 바로 갱신되므로 알림을 띄우지 않는다.
        val isChat = message.data["type"] == "CHAT_MESSAGE" || conversationId != null
        if (isChat && chatNotifier.foreground) return
        createChannel()
        val open = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        if (conversationId != null) open.putExtra(ChatNotifier.EXTRA_CONVERSATION_ID, conversationId)
        // 신청 알림(역제안 도착 등): 누르면 그 신청 상세로 간다.
        message.data[ChatNotifier.EXTRA_APPLICATION_ID]?.let { open.putExtra(ChatNotifier.EXTRA_APPLICATION_ID, it) }
        val id = if (isChat) 0 else message.messageId.hashCode()
        val pending = PendingIntent.getActivity(this, conversationId?.hashCode() ?: message.data[ChatNotifier.EXTRA_APPLICATION_ID]?.hashCode() ?: id, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(this, if (isChat) ChatNotifier.CHANNEL_ID else CHANNEL_ID)
            // 채팅은 채팅 아이콘, 그 밖의 서비스 알림은 common이 추가한 상태바용 종 아이콘
            .setSmallIcon(if (isChat) com.dasisiheung.android.core.ui.R.drawable.ic_nav_chat else R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()
        try {
            // 채팅은 ChatNotifier와 같은 태그·번호를 써서 폴링 알림과 겹치지 않고 교체된다.
            NotificationManagerCompat.from(this).notify(if (conversationId != null) ChatNotifier.conversationTag(conversationId) else TAG, id, notification)
        } catch (_: SecurityException) {
        }
    }

    /**
     * 채팅 푸시가 `notification` 없이 `data`만 올 때(senderName·content·createdAt) 알림을 직접 만든다.
     * 카톡처럼 대화방 알림 하나에 안 읽은 메시지를 쌓아 보여 주고, 알림에서 "읽음"·"답장"을 할 수 있다([ChatNotificationCenter]).
     * 알림이 이미 쌓여 있지 않으면(앱이 죽어 있었다면) 서버에서 안 읽은 메시지를 불러와 함께 보여 준다.
     * @return 이 메시지를 처리했으면 true.
     */
    private fun handleChatData(message: RemoteMessage): Boolean {
        val data = message.data
        val conversationId = data[ChatNotifier.EXTRA_CONVERSATION_ID] ?: return false
        val content = data["content"] ?: return false
        if (message.notification != null) return false // 시스템이 직접 띄우는 옛 방식은 아래 기존 흐름이 맡는다
        if (chatNotifier.foreground) return true // 앱이 화면에 있으면 목록·대화방이 바로 갱신된다
        val sender = data["senderName"]?.takeIf { it.isNotBlank() } ?: "새 메시지"
        val newLine = ChatNotificationCenter.Line(data["messageId"]?.toLongOrNull() ?: 0L, sender, content)
        if (center.has(conversationId)) {
            center.append(conversationId, sender, null, newLine)
            return true
        }
        val conversation = runCatching { runBlocking { chat.conversation(conversationId) } }.getOrNull()
        val unread = runBlocking { runCatching { chat.messages(conversationId, size = (conversation?.unread ?: 1).coerceIn(1, 10)) }.getOrNull() }
            .orEmpty().filter { !it.mine }
            .map { ChatNotificationCenter.Line(it.id.toLongOrNull() ?: 0L, it.senderName?.takeIf { n -> n.isNotBlank() } ?: sender, it.content) }
        val lines = if (unread.any { it.id == newLine.id && newLine.id != 0L }) unread else unread + newLine
        center.replace(conversationId, conversation?.title ?: sender, conversation?.context, lines)
        return true
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT < 26) return
        val channel = NotificationChannel(CHANNEL_ID, "알림", NotificationManager.IMPORTANCE_HIGH)
            .apply { description = "이용 신청 도착·승인 등 서비스 알림" }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private companion object {
        const val CHANNEL_ID = "general"
        const val TAG = "push"
    }
}
