package com.dasisiheung.android

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import com.dasisiheung.android.core.data.common.AuthenticatedSession
import com.dasisiheung.android.core.data.common.SessionSnapshot
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 채팅 알림을 카톡처럼 그린다: 대화방마다 알림 하나에 지금까지 온(안 읽은) 메시지를 쌓아 보여 주고,
 * 알림에서 바로 "읽음" 처리와 "답장"을 할 수 있다(처리는 [ChatActionReceiver]).
 * 폴링([ChatNotifier])과 푸시([DasiMessagingService])가 같은 알림(tag `conversation-N`, 번호 0)을 이 클래스로 갱신한다.
 */
@Singleton
class ChatNotificationCenter @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val session: AuthenticatedSession,
) {
    data class Line(val id: Long, val sender: String, val text: String, val mine: Boolean = false)

    private class Thread(val identity: SessionSnapshot, var title: String, var subText: String?, val lines: MutableList<Line> = mutableListOf())

    private val threads = HashMap<String, Thread>()

    /** 서버에서 받은 안 읽은 메시지 목록으로 통째로 바꾼다(폴링). */
    @Synchronized
    fun replace(conversationId: String, title: String, subText: String?, lines: List<Line>, expected: SessionSnapshot = session.snapshot.value) {
        if (!current(expected)) return
        threads[conversationId] = Thread(expected, title, subText, lines.takeLast(MAX_LINES).toMutableList())
        post(conversationId)
    }

    /** 새 메시지 하나를 이어 붙인다(푸시, 내가 보낸 답장). 같은 메시지 번호는 한 번만. */
    @Synchronized
    fun append(conversationId: String, title: String, subText: String?, line: Line, expected: SessionSnapshot = session.snapshot.value) {
        if (!current(expected)) return
        if (threads[conversationId]?.identity != expected) threads.remove(conversationId)
        val t = threads.getOrPut(conversationId) { Thread(expected, title, subText) }
        if (line.id != 0L && t.lines.any { it.id == line.id }) return
        t.lines += line
        while (t.lines.size > MAX_LINES) t.lines.removeAt(0)
        post(conversationId)
    }

    /** 알림만 다시 그린다(읽음 처리 실패 시 기존 알림 복구). */
    @Synchronized
    fun refresh(conversationId: String) = post(conversationId)

    /**
     * 답장 전송이 실패했을 때 시스템 알림의 "보내는 중" 상태를 지운다.
     * 프로세스 재시작 등으로 메모리에 기존 메시지가 없더라도, 같은 계정 세션이면 다시 시도 안내 알림으로 교체하고
     * 세션이 만료·전환되었으면 다른 계정의 활성 알림이 없을 때만 기존 알림을 취소한다.
     */
    @Synchronized
    internal fun notifyReplyFailed(conversationId: String, tap: NotificationTap) {
        val currentIdentity = session.snapshot.value
        val activeForCurrent = threads[conversationId]?.takeIf { current(it.identity) }
        val action = decideReplyFailureAction(
            hasInMemoryThreadForCurrentSession = activeForCurrent != null,
            hasPostableLines = activeForCurrent?.lines?.isNotEmpty() == true,
            tapOwnedByCurrentSession = currentIdentity.role != null && tap.ownedBy(currentIdentity),
            canPost = canPost(),
        )
        when (action) {
            ReplyFailureAction.RESTORE_THREAD -> post(conversationId)
            ReplyFailureAction.POST_RETRY_NOTIFICATION -> postReplyFailedFallback(conversationId, currentIdentity)
            ReplyFailureAction.CANCEL_STALE_NOTIFICATION -> {
                threads.remove(conversationId)
                NotificationManagerCompat.from(context).cancel(ChatNotifier.conversationTag(conversationId), 0)
            }
            ReplyFailureAction.NO_OP -> Unit
        }
    }

    /** 빈 답장 또는 소유 계정이 아닌 알림에서 답장을 보낸 경우 "보내는 중" 상태를 정리한다. */
    @Synchronized
    internal fun clearReplySpinner(conversationId: String, tap: NotificationTap) {
        val currentIdentity = session.snapshot.value
        val activeForCurrent = threads[conversationId]?.takeIf { current(it.identity) }
        val action = decideReplyFailureAction(
            hasInMemoryThreadForCurrentSession = activeForCurrent != null,
            hasPostableLines = activeForCurrent?.lines?.isNotEmpty() == true,
            tapOwnedByCurrentSession = currentIdentity.role != null && tap.ownedBy(currentIdentity),
            canPost = canPost(),
            postRetryOnEmpty = false,
        )
        when (action) {
            ReplyFailureAction.RESTORE_THREAD -> post(conversationId)
            ReplyFailureAction.CANCEL_STALE_NOTIFICATION -> {
                threads.remove(conversationId)
                NotificationManagerCompat.from(context).cancel(ChatNotifier.conversationTag(conversationId), 0)
            }
            ReplyFailureAction.POST_RETRY_NOTIFICATION, ReplyFailureAction.NO_OP -> Unit
        }
    }

    /** 이 대화의 알림에 쌓아 둔 메시지가 있는지(앱 프로세스가 죽었다 살아나면 비어 있다). */
    @Synchronized
    fun has(conversationId: String): Boolean = threads[conversationId]?.let { current(it.identity) && it.lines.isNotEmpty() } == true

    @Synchronized
    fun lastMessageId(conversationId: String): Long? =
        threads[conversationId]?.takeIf { current(it.identity) }?.lines?.lastOrNull { !it.mine && it.id != 0L }?.id

    @Synchronized
    fun clear(conversationId: String) {
        threads.remove(conversationId)
        NotificationManagerCompat.from(context).cancel(ChatNotifier.conversationTag(conversationId), 0)
    }

    @Synchronized
    fun clearAll() {
        threads.clear()
        NotificationManagerCompat.from(context).cancelAll()
    }

    private fun current(expected: SessionSnapshot) = expected.role != null && session.snapshot.value == expected

    private fun canPost() =
        Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun post(conversationId: String) {
        val t = threads[conversationId] ?: return
        if (!current(t.identity) || !canPost()) return
        val me = Person.Builder().setName("나").build()
        val style = NotificationCompat.MessagingStyle(me)
        val base = System.currentTimeMillis() - t.lines.size * 1000L
        t.lines.forEachIndexed { i, l ->
            style.addMessage(l.text, base + i * 1000L, if (l.mine) me else Person.Builder().setName(l.sender).build())
        }
        // The conversation and the posting account travel as data: unique per conversation and account, and fixed even in
        // the mutable reply intent. Without a full posting identity nothing is posted.
        val tap = NotificationTap.of(NotificationDestination.CHAT, conversationId, t.identity) ?: return
        val data = tap.uri().toUri()
        val contentIntent = NotificationTapActivity.pendingIntent(context, tap)

        val readIntent = Intent(context, ChatActionReceiver::class.java).setAction(ChatActionReceiver.ACTION_READ).setData(data)
        val readAction = NotificationCompat.Action.Builder(
            com.dasisiheung.android.core.ui.R.drawable.ic_check, "읽음",
            PendingIntent.getBroadcast(context, 0, readIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE),
        ).setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_MARK_AS_READ).setShowsUserInterface(false).build()

        val replyIntent = Intent(context, ChatActionReceiver::class.java).setAction(ChatActionReceiver.ACTION_REPLY).setData(data)
        // 답장 입력은 시스템이 결과를 채워 넣어야 해서 31 이상은 변경 가능(MUTABLE)이어야 한다.
        val mutable = if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
        val replyAction = NotificationCompat.Action.Builder(
            com.dasisiheung.android.core.ui.R.drawable.ic_send, "답장",
            PendingIntent.getBroadcast(context, 0, replyIntent, PendingIntent.FLAG_UPDATE_CURRENT or mutable),
        ).addRemoteInput(RemoteInput.Builder(ChatActionReceiver.KEY_REPLY).setLabel("답장").build())
            .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_REPLY).setShowsUserInterface(false)
            .setAllowGeneratedReplies(true).build()

        val n = NotificationCompat.Builder(context, ChatNotifier.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(ContextCompat.getColor(context, R.color.notification_accent))
            .setLargeIcon(ChatNotifier.largeIcon(context))
            .setStyle(style)
            .setSubText(t.subText)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
            .addAction(replyAction)
            .addAction(readAction)
            .build()
        try {
            if (!current(t.identity)) return
            NotificationManagerCompat.from(context).notify(ChatNotifier.conversationTag(conversationId), 0, n)
            // Identity may change during the platform call, before AccountStateCleaner observes it.
            if (!current(t.identity)) clear(conversationId)
        } catch (_: SecurityException) {
        } catch (_: RuntimeException) {
        }
    }

    private fun postReplyFailedFallback(conversationId: String, expected: SessionSnapshot) {
        if (!current(expected) || !canPost()) return
        val tap = NotificationTap.of(NotificationDestination.CHAT, conversationId, expected) ?: return
        val contentIntent = NotificationTapActivity.pendingIntent(context, tap)
        val n = NotificationCompat.Builder(context, ChatNotifier.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(ContextCompat.getColor(context, R.color.notification_accent))
            .setLargeIcon(ChatNotifier.largeIcon(context))
            .setContentTitle("답장을 보내지 못했어요")
            .setContentText("눌러서 대화방에서 다시 보내 주세요.")
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
            .build()
        try {
            if (!current(expected)) return
            NotificationManagerCompat.from(context).notify(ChatNotifier.conversationTag(conversationId), 0, n)
            if (!current(expected)) NotificationManagerCompat.from(context).cancel(ChatNotifier.conversationTag(conversationId), 0)
        } catch (_: SecurityException) {
        } catch (_: RuntimeException) {
        }
    }

    private companion object {
        const val MAX_LINES = 8
    }
}

internal enum class ReplyFailureAction {
    RESTORE_THREAD,
    POST_RETRY_NOTIFICATION,
    CANCEL_STALE_NOTIFICATION,
    NO_OP,
}

internal fun decideReplyFailureAction(
    hasInMemoryThreadForCurrentSession: Boolean,
    hasPostableLines: Boolean,
    tapOwnedByCurrentSession: Boolean,
    canPost: Boolean,
    postRetryOnEmpty: Boolean = true,
): ReplyFailureAction = when {
    !tapOwnedByCurrentSession && hasInMemoryThreadForCurrentSession -> ReplyFailureAction.NO_OP
    !tapOwnedByCurrentSession -> ReplyFailureAction.CANCEL_STALE_NOTIFICATION
    hasInMemoryThreadForCurrentSession && hasPostableLines -> ReplyFailureAction.RESTORE_THREAD
    postRetryOnEmpty && canPost -> ReplyFailureAction.POST_RETRY_NOTIFICATION
    else -> ReplyFailureAction.CANCEL_STALE_NOTIFICATION
}
