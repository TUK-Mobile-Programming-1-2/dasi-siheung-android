package com.dasisiheung.android

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput
import com.dasisiheung.android.core.data.common.AuthenticatedSession
import com.dasisiheung.android.core.data.common.ChatRepository
import com.dasisiheung.android.core.data.common.SessionSnapshot
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import javax.inject.Inject

/** Android BroadcastReceiver.goAsync() 10초 ANR 한도 전에 안전하게 종료하기 위한 상한. */
internal const val CHAT_ACTION_TIMEOUT_MS = 8_000L

/** 채팅 알림 액션 처리가 [ChatNotificationCenter]에 요청하는 최소 계약(단위 테스트 격리용). */
internal interface ChatNotificationActions {
    fun lastMessageId(conversationId: String): Long?
    fun clear(conversationId: String)
    fun append(conversationId: String, title: String, subText: String?, line: ChatNotificationCenter.Line, expected: SessionSnapshot)
    fun refresh(conversationId: String)
    fun notifyReplyFailed(conversationId: String, tap: NotificationTap)
    fun clearReplySpinner(conversationId: String, tap: NotificationTap)
}

private fun ChatNotificationCenter.asActions(): ChatNotificationActions = object : ChatNotificationActions {
    override fun lastMessageId(conversationId: String) = this@asActions.lastMessageId(conversationId)
    override fun clear(conversationId: String) = this@asActions.clear(conversationId)
    override fun append(conversationId: String, title: String, subText: String?, line: ChatNotificationCenter.Line, expected: SessionSnapshot) =
        this@asActions.append(conversationId, title, subText, line, expected)
    override fun refresh(conversationId: String) = this@asActions.refresh(conversationId)
    override fun notifyReplyFailed(conversationId: String, tap: NotificationTap) = this@asActions.notifyReplyFailed(conversationId, tap)
    override fun clearReplySpinner(conversationId: String, tap: NotificationTap) = this@asActions.clearReplySpinner(conversationId, tap)
}

/** 채팅 알림의 "읽음"·"답장" 버튼을 처리한다. 읽음은 `POST /conversations/{id}/read`, 답장은 메시지 전송 API를 쓴다. */
@AndroidEntryPoint
class ChatActionReceiver : BroadcastReceiver() {
    @Inject lateinit var chat: ChatRepository
    @Inject lateinit var center: ChatNotificationCenter
    @Inject lateinit var session: AuthenticatedSession

    override fun onReceive(context: Context, intent: Intent) {
        // Data, not extras: the mutable reply intent's sender can fill extras but not data that is already set.
        val tap = NotificationTap.parse(intent.dataString)?.takeIf { it.destination == NotificationDestination.CHAT } ?: return
        val reply = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(KEY_REPLY)?.toString()?.trim()
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            executeChatAction(
                action = intent.action,
                tap = tap,
                reply = reply,
                chat = chat,
                notifications = center.asActions(),
                session = session,
                onFinish = { pending.finish() },
            )
        }
    }

    companion object {
        const val ACTION_READ = "com.dasisiheung.android.CHAT_READ"
        const val ACTION_REPLY = "com.dasisiheung.android.CHAT_REPLY"
        const val KEY_REPLY = "reply"
    }
}

/**
 * [ChatActionReceiver.goAsync] 내부 네트워크 작업을 [timeoutMs](기본 8초)로 제한하고,
 * 타임아웃·예외·취소와 무관하게 `finally`에서 항상 [onFinish](`PendingResult.finish()`)를 호출한다.
 */
internal suspend fun executeChatAction(
    action: String?,
    tap: NotificationTap,
    reply: String?,
    chat: ChatRepository,
    notifications: ChatNotificationActions,
    session: AuthenticatedSession,
    onFinish: () -> Unit,
    timeoutMs: Long = CHAT_ACTION_TIMEOUT_MS,
) {
    val conversationId = tap.id
    var origin: SessionSnapshot? = null
    var replyConfirmed = false
    try {
        withTimeout(timeoutMs) {
            session.restore()
            val restored = session.snapshot.value
            origin = restored
            // Only the account that posted the notification may act on it, never a later or absent one.
            if (!tap.ownedBy(restored)) {
                if (action == ChatActionReceiver.ACTION_REPLY) notifications.clearReplySpinner(conversationId, tap)
                return@withTimeout
            }
            when (action) {
                ChatActionReceiver.ACTION_READ -> {
                    // 앱이 죽었다 살아나 쌓인 메시지를 모르면 서버의 가장 최근 메시지까지 읽은 것으로 한다.
                    val last = notifications.lastMessageId(conversationId)
                        ?: chat.messages(conversationId, size = 1).lastOrNull()?.id?.toLongOrNull()
                    // 알림을 띄운 계정(restored)으로만 읽음 처리한다. 그 사이 계정이 바뀌면 다른 계정으로 보내지 않는다.
                    last?.let { chat.markRead(conversationId, it, restored) }
                    notifications.clear(conversationId)
                }
                ChatActionReceiver.ACTION_REPLY -> {
                    if (reply.isNullOrEmpty()) {
                        notifications.clearReplySpinner(conversationId, tap)
                        return@withTimeout
                    }
                    val sent = chat.sendMessage(conversationId, reply)
                    replyConfirmed = true
                    val sentId = sent.id.toLongOrNull()
                    val readThrough = notifications.lastMessageId(conversationId) ?: sentId
                    notifications.append(conversationId, "", null, ChatNotificationCenter.Line(sentId ?: 0, "나", reply, mine = true), restored)
                    if (readThrough != null && readThrough > 0) {
                        markNotificationReplyRead(chat, conversationId, readThrough, restored) { session.snapshot.value }
                    }
                }
            }
        }
    } catch (_: TimeoutCancellationException) {
        // TimeoutCancellationException은 CancellationException 하위 타입이므로 일반 취소보다 먼저 처리해 알림 스피너를 정리한다.
        handleChatActionFailure(action, conversationId, tap, origin, replyConfirmed, notifications)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        handleChatActionFailure(action, conversationId, tap, origin, replyConfirmed, notifications)
    } finally {
        onFinish()
    }
}

private fun handleChatActionFailure(
    action: String?,
    conversationId: String,
    tap: NotificationTap,
    origin: SessionSnapshot?,
    replyConfirmed: Boolean,
    notifications: ChatNotificationActions,
) {
    // 실패하거나 제한 시간을 넘기면 "보내는 중" 표시를 지운다. 프로세스가 재시작돼 기존 알림 목록이 비어도 대체 알림·취소로 정리한다.
    if (action == ChatActionReceiver.ACTION_REPLY) {
        // 답장은 이미 보냈는데 알림 갱신·읽음 처리가 실패했으면 실패로 알리지 않고 "보내는 중"만 지운다.
        if (!replyConfirmed) notifications.notifyReplyFailed(conversationId, tap)
        else runCatching { notifications.clearReplySpinner(conversationId, tap) }
    } else if (origin?.let(tap::ownedBy) == true) {
        notifications.refresh(conversationId)
    }
}
