package com.dasisiheung.android.core.data.common

import com.dasisiheung.android.core.data.ApiResult
import com.dasisiheung.android.core.data.AuthorizedCalls
import com.dasisiheung.android.core.data.remote.ConversationResponse
import com.dasisiheung.android.core.data.remote.MessageResponse
import com.dasisiheung.android.core.data.remote.RemoteConversations
import com.dasisiheung.android.core.data.toAccountRole
import java.time.LocalDate
import java.time.ZoneId
import com.dasisiheung.android.core.data.remote.ServerBlockList
import com.dasisiheung.android.core.data.remote.UnreadBadge

class RemoteChatRepository(
    private val calls: AuthorizedCalls,
    private val conversations: RemoteConversations,
    private val badge: UnreadBadge? = null,
    private val today: () -> LocalDate = { LocalDate.now(SEOUL) },
    private val blocks: ServerBlockList? = null,
) : ChatRepository {
    override suspend fun conversations(): List<Conversation> {
        val origin = calls.identity()
        // A new message can move a conversation between page reads, and the list screen keys its rows by id.
        val list = completeList { query -> calls.read(origin) { auth -> conversations.mine(auth, query) } }
        return list.distinctBy { it.id }.map { it.toConversation(today()) }
            .also { rows -> badge?.set(rows.sumOf { it.unread }) }
    }

    override suspend fun block(conversation: Conversation) {
        val id = conversation.counterpartId ?: throw PendingBackendException("no counterpart")
        (blocks ?: throw PendingBackendException()).block(id.toLongOrNull() ?: throw PendingBackendException("no counterpart"))
    }

    /** One conversation (`GET /conversations/{id}`), not the whole list. Not a member or gone (403/404): null. */
    override suspend fun conversation(id: String): Conversation? {
        val cid = id.toLongOrNull() ?: return null
        val origin = calls.identity()
        val result = calls.read(origin) { auth -> conversations.one(auth, cid) }
        if (result is ApiResult.Failure && result.status in setOf(403, 404)) return null
        return result.dataOrThrow().toConversation(today())
    }

    override suspend fun messages(conversationId: String, after: Long?, before: Long?, size: Int?): List<ChatMessage> {
        val id = conversationId.toLongOrNull() ?: throw PendingBackendException("invalid conversation id: $conversationId")
        val origin = calls.identity()
        val list = calls.read(origin) { auth -> conversations.messages(auth, id, after, before, size) }.dataOrThrow()
        return list.map { it.toChatMessage(today()) }
    }

    override suspend fun sendMessage(conversationId: String, content: String): ChatMessage {
        val id = conversationId.toLongOrNull() ?: throw PendingBackendException("invalid conversation id: $conversationId")
        val origin = calls.identity()
        val msg = calls.mutateOnce(origin) { auth -> conversations.send(auth, id, content) }.dataOrThrow()
        return msg.toChatMessage(today())
    }

    override suspend fun markRead(conversationId: String, lastMessageId: Long) {
        markRead(conversationId, lastMessageId, calls.snapshot.value)
    }

    override suspend fun markRead(conversationId: String, lastMessageId: Long, origin: SessionSnapshot) {
        val id = conversationId.toLongOrNull() ?: throw PendingBackendException("invalid conversation id: $conversationId")
        if (origin.role == null) throw StaleSessionException()
        calls.mutateOnce(origin) { auth -> conversations.markRead(auth, id, lastMessageId) }.throwIfFailed()
        if (calls.snapshot.value == origin) badge?.refresh()
    }

    override suspend fun openForApplication(applicationId: String): Conversation {
        val origin = calls.identity()
        val res = calls.mutateOnce(origin) { auth -> conversations.openForApplication(auth, applicationId) }.dataOrThrow()
        return res.toConversation(today())
    }

    override suspend fun openForSpace(spaceId: Long): Conversation {
        val origin = calls.identity()
        val res = calls.mutateOnce(origin) { auth -> conversations.open(auth, spaceId) }.dataOrThrow()
        return res.toConversation(today())
    }

}

internal fun MessageResponse.toChatMessage(today: LocalDate) = ChatMessage(
    id = id.toString(),
    conversationId = (conversationId ?: 0L).toString(),
    senderId = senderId,
    senderName = senderName,
    mine = mine ?: false,
    content = content.orEmpty(),
    // 말풍선 옆에는 날짜와 상관없이 항상 시각을 보인다. 날짜는 대화방의 날짜 구분선이 맡는다.
    time = createdAt?.let { clockTime(it) }.orEmpty(),
    date = createdAt?.let { dayLabel(it) }.orEmpty(),
)

/** 서울 벽시계 그대로의 "10:35"(변환 없음). 형식이 안 맞으면 빈 문자열. */
internal fun clockTime(raw: String): String = raw.drop(11).take(5).takeIf { it.length == 5 && it[2] == ':' }.orEmpty()

/** 서울 벽시계 그대로의 "2026.11.16"(변환 없음). 형식이 안 맞으면 빈 문자열. */
internal fun dayLabel(raw: String): String = raw.take(10).takeIf { it.length == 10 && it[4] == '-' && it[7] == '-' }?.replace('-', '.').orEmpty()

private val SEOUL = ZoneId.of("Asia/Seoul")

internal fun ConversationResponse.toConversation(today: LocalDate) = Conversation(
    id = id.toString(),
    title = counterpart?.name ?: spaceTitle.orEmpty(),
    counterpartPhotoUrl = webImageUrl(counterpart?.profileImageUrl),
    lastMessage = lastMessagePreview.orEmpty(),
    time = lastMessageAt?.let { shortTime(it, today) }.orEmpty(),
    unread = (unreadCount ?: 0L).coerceIn(0L, Int.MAX_VALUE.toLong()).toInt(),
    counterpartRole = counterpart?.role?.toAccountRole(),
    context = spaceTitle.orEmpty(),
    emoji = "💬",
    placeholder = 0xFFE5E7EB to 0xFFC9CDD3,
    counterpartId = counterpart?.id?.toString(),
    blocked = blockedByMe == true,
    counterpartLastReadMessageId = counterpartLastReadMessageId ?: 0L,
    spaceId = spaceId?.takeIf { it != 0L }?.toString(),
    spaceThumbnailUrl = webImageUrl(spaceThumbnailUrl),
)

/** The server's Seoul wall clock as text, with or without an offset: "10:35" today, otherwise "10.10". Nothing is converted. */
internal fun shortTime(raw: String, today: LocalDate): String =
    if (raw.startsWith(today.toString())) raw.drop(11).take(5) else raw.drop(5).take(5).replace('-', '.')
