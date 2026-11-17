package com.dasisiheung.android

import com.dasisiheung.android.core.data.common.AuthenticatedSession
import com.dasisiheung.android.core.data.common.ChatMessage
import com.dasisiheung.android.core.data.common.ChatRepository
import com.dasisiheung.android.core.data.common.Conversation
import com.dasisiheung.android.core.data.common.SessionSnapshot
import kotlinx.coroutines.CancellationException
import javax.inject.Inject

/** Push data is a wake-up hint; only this identity's authorized server data may become notification text. */
class ChatPushLoader @Inject constructor(
    private val session: AuthenticatedSession,
    private val chat: ChatRepository,
) {
    data class Loaded(val identity: SessionSnapshot, val conversation: Conversation, val messages: List<ChatMessage>)

    suspend fun load(id: String): Loaded? {
        if (id.toLongOrNull()?.let { it > 0 } != true) return null
        return try {
            session.restore()
            val origin = session.snapshot.value
            if (origin.role == null) return null
            val conversation = chat.conversation(id) ?: return null
            if (conversation.id != id || conversation.unread <= 0 || session.snapshot.value != origin) return null
            val messages = chat.messages(id, size = conversation.unread.coerceIn(1, 10))
                .filter { !it.mine && it.conversationId == id }
                .takeLast(conversation.unread.coerceAtMost(10))
            if (messages.isEmpty() || session.snapshot.value != origin) null else Loaded(origin, conversation, messages)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null // no cached-thread bypass or sensitive payload fallback after failed authorization
        }
    }
}
