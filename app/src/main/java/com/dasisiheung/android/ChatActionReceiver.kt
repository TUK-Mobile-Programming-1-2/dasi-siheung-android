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
import kotlinx.coroutines.launch
import javax.inject.Inject

/** 채팅 알림의 "읽음"·"답장" 버튼을 처리한다. 읽음은 `POST /conversations/{id}/read`, 답장은 메시지 전송 API를 쓴다. */
@AndroidEntryPoint
class ChatActionReceiver : BroadcastReceiver() {
    @Inject lateinit var chat: ChatRepository
    @Inject lateinit var center: ChatNotificationCenter
    @Inject lateinit var session: AuthenticatedSession

    override fun onReceive(context: Context, intent: Intent) {
        // Data, not extras: the mutable reply intent's sender can fill extras but not data that is already set.
        val tap = NotificationTap.parse(intent.dataString)?.takeIf { it.destination == NotificationDestination.CHAT } ?: return
        val conversationId = tap.id
        val reply = RemoteInput.getResultsFromIntent(intent)?.getCharSequence(KEY_REPLY)?.toString()?.trim()
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            var origin: SessionSnapshot? = null
            var replyConfirmed = false
            try {
                session.restore()
                val restored = session.snapshot.value
                origin = restored
                // Only the account that posted the notification may act on it, never a later or absent one.
                if (!tap.ownedBy(restored)) {
                    if (intent.action == ACTION_REPLY) center.clearReplySpinner(conversationId, tap)
                    return@launch
                }
                when (intent.action) {
                    ACTION_READ -> {
                        // 앱이 죽었다 살아나 쌓인 메시지를 모르면 서버의 가장 최근 메시지까지 읽은 것으로 한다.
                        val last = center.lastMessageId(conversationId)
                            ?: chat.messages(conversationId, size = 1).lastOrNull()?.id?.toLongOrNull()
                        // 알림을 띄운 계정(restored)으로만 읽음 처리한다. 그 사이 계정이 바뀌면 다른 계정으로 보내지 않는다.
                        last?.let { chat.markRead(conversationId, it, restored) }
                        center.clear(conversationId)
                    }
                    ACTION_REPLY -> {
                        if (reply.isNullOrEmpty()) {
                            center.clearReplySpinner(conversationId, tap)
                            return@launch
                        }
                        val sent = chat.sendMessage(conversationId, reply)
                        replyConfirmed = true
                        val sentId = sent.id.toLongOrNull()
                        val readThrough = center.lastMessageId(conversationId) ?: sentId
                        center.append(conversationId, "", null, ChatNotificationCenter.Line(sentId ?: 0, "나", reply, mine = true), restored)
                        if (readThrough != null && readThrough > 0) {
                            markNotificationReplyRead(chat, conversationId, readThrough, restored) { session.snapshot.value }
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // 실패하면 "보내는 중" 표시를 지운다. 프로세스가 재시작돼 기존 알림 목록이 비어도 대체 알림·취소로 정리한다.
                if (intent.action == ACTION_REPLY) {
                    // 답장은 이미 보냈는데 알림 갱신이 실패했으면 실패로 알리지 않고 "보내는 중"만 지운다.
                    if (!replyConfirmed) center.notifyReplyFailed(conversationId, tap)
                    else runCatching { center.clearReplySpinner(conversationId, tap) }
                } else if (origin?.let(tap::ownedBy) == true) {
                    center.refresh(conversationId)
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_READ = "com.dasisiheung.android.CHAT_READ"
        const val ACTION_REPLY = "com.dasisiheung.android.CHAT_REPLY"
        const val KEY_REPLY = "reply"
    }
}
