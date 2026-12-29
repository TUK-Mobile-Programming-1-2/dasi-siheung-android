package com.dasisiheung.android.core.data.remote

import com.dasisiheung.android.core.data.explore.AccountScoped
import com.dasisiheung.android.core.data.explore.ChatMessage
import com.dasisiheung.android.core.data.explore.ChatRoom
import com.dasisiheung.android.core.data.explore.ChatRoomRepository
import com.dasisiheung.android.core.data.explore.PriceAgreement
import com.dasisiheung.android.core.data.tryOrNull
import kotlinx.coroutines.CancellationException
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/**
 * 1:1 대화방. 대화방 번호는 대화를 열어야 알 수 있어서, 공간 상세·신청에서는 "space-공간번호"로 가리키고
 * 여기서 처음 열 때 서버에 대화를 만든다(이미 있으면 그 대화). 대화 목록에서는 실제 번호가 온다.
 */
class RemoteChatRoomRepository(
    private val api: DasiApi,
    private val badge: UnreadBadge,
    private val imageUrls: ImageUrlResolver,
    private val blocks: ServerBlockList? = null,
    private val today: () -> LocalDate = { LocalDate.now(seoul) },
) : ChatRoomRepository, AccountScoped {
    private val conversations = ConcurrentHashMap<String, ConversationDto>()
    private val applicationIds = ConcurrentHashMap<Long, Long>()
    private val accountEpoch = AtomicLong(0L)

    override fun clearAccountState() {
        accountEpoch.incrementAndGet()
        conversations.clear()
        applicationIds.clear()
    }

    private suspend fun resolve(ref: String): ConversationDto {
        conversations[ref]?.let { return it }
        val epoch = accountEpoch.get()
        val conv = when {
            ref.startsWith("space-") -> {
                val spaceId = ref.removePrefix("space-").toLongOrNull()?.takeIf { it > 0 }
                    ?: throw ApiException(404, null, "대화를 찾지 못했어요.")
                ApiCall.call { api.openConversation(spaceId) }
            }
            ref.startsWith("application-") -> {
                // 신청에 아직 대화가 없으면 신청에서 바로 연다(이미 있으면 그 대화).
                val applicationId = ref.removePrefix("application-").toLongOrNull()?.takeIf { it > 0 }
                    ?: throw ApiException(404, null, "대화를 찾지 못했어요.")
                ApiCall.call { api.openApplicationConversation(applicationId) }
            }
            else -> {
                val conversationId = ref.toLongOrNull()?.takeIf { it > 0 }
                    ?: throw ApiException(404, null, "대화를 찾지 못했어요.")
                ApiCall.call { api.conversation(conversationId) }
            }
        }
        if (accountEpoch.get() == epoch) conversations[ref] = conv
        return conv
    }

    override suspend fun room(id: String): ChatRoom {
        val epoch = accountEpoch.get()
        // 캐시에 이미 있는 방에 다시 들어올 때만 차단·읽음 위치를 단건 조회로 새로 받는다(첫 진입은 resolve가 최신 단건을 받는다).
        val conv = resolveForRoom(id, epoch)
        val messages = ApiCall.call { api.messages(conv.id) }
        val app = findApplication(conv.spaceId)
        if (app != null && accountEpoch.get() == epoch) applicationIds[conv.id] = app.id
        val agreement = app?.takeIf { it.negotiationStatus == "WAITING_APPLICANT" }?.let {
            val amount = it.pendingOfferAmount ?: return@let null
            val last = it.offers.lastOrNull { o -> o.proposerSide == "PROVIDER" }
            PriceAgreement(amount, last?.message?.takeIf { m -> m.isNotBlank() } ?: "제공자가 가격을 제안했어요.", last?.message.orEmpty())
        }
        val negotiable = tryOrNull { ApiCall.call { api.space(conv.spaceId) }.priceNegotiable } ?: true
        return ChatRoom(
            id = id,
            title = conv.counterpart?.name?.takeIf { it.isNotBlank() } ?: conv.spaceTitle,
            date = messages.firstOrNull()?.createdAt.dotDate().ifEmpty { today().toString().replace('-', '.') },
            applicationId = app?.id?.toString(),
            agreement = agreement,
            messages = messages.map { it.toChatMessage() },
            negotiable = negotiable,
            spaceId = conv.spaceId.takeIf { it != 0L }?.toString(),
            spaceTitle = conv.spaceTitle,
            spaceThumbnailUrl = imageUrls.resolve(conv.spaceThumbnailUrl),
            counterpartLastReadMessageId = conv.counterpartLastReadMessageId,
            counterpartId = conv.counterpart?.id?.toString(),
            counterpartName = conv.counterpart?.name.orEmpty(),
            blocked = conv.blockedByMe,
        )
    }

    private suspend fun resolveForRoom(ref: String, epoch: Long): ConversationDto {
        val cached = conversations[ref] ?: return resolve(ref)
        return refreshed(cached, ref, epoch)
    }

    private suspend fun refreshed(conv: ConversationDto, ref: String, epoch: Long): ConversationDto =
        tryOrNull { ApiCall.call { api.conversation(conv.id) } }
            ?.also { if (accountEpoch.get() == epoch) conversations[ref] = it }
            ?: conv

    /** 이 공간에 내가 보낸 신청 중 아직 살아 있는 것(검토 중 우선, 그다음 확정). */
    private suspend fun findApplication(spaceId: Long): ApplicationDto? {
        val mine = try {
            fetchAllPages({ it.id }) { page -> ApiCall.call { api.myApplications(page = page, size = SERVER_PAGE_MAX) } }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }.filter { it.spaceId == spaceId }
        val pick = mine.firstOrNull { it.status == "PENDING" } ?: mine.firstOrNull { it.status == "APPROVED" } ?: return null
        return try {
            ApiCall.call { api.application(pick.id) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    override suspend fun send(roomId: String, text: String): ChatMessage {
        val conv = resolve(roomId)
        return ApiCall.call { api.sendMessage(conv.id, MessageRequest(text.trim())) }.toChatMessage()
    }

    override suspend fun newMessages(roomId: String, afterMessageId: String?): List<ChatMessage> {
        val conv = resolve(roomId)
        val list = ApiCall.call { api.messages(conv.id, after = afterMessageId?.toLongOrNull()) }
        return list.map { it.toChatMessage() }
    }

    override suspend fun markRead(roomId: String, lastMessageId: Long) {
        if (lastMessageId <= 0L) return
        val conv = resolve(roomId)
        ApiCall.call { api.markRead(conv.id, ReadRequest(lastMessageId)) }
        badge.refresh()
    }

    /** 대화 한 건(`GET /conversations/{id}`)에서 상대의 읽음 위치를 꺼낸다(대화방 폴링 때 함께 부른다). 읽은 적 없으면 0. */
    override suspend fun counterpartLastRead(roomId: String): Long? {
        val conv = resolve(roomId)
        return ApiCall.call { api.conversation(conv.id) }.counterpartLastReadMessageId
    }

    override suspend fun proposePrice(roomId: String, price: Int, note: String) {
        val conv = resolve(roomId)
        val appId = applicationIds[conv.id] ?: findApplication(conv.spaceId)?.id
            ?: throw ApiException(400, null, "가격을 제안할 신청이 없어요. 먼저 이용 신청을 해 주세요.")
        ApiCall.call { api.offer(appId, PriceOfferRequest(price, note.trim().ifEmpty { null })) }
    }

    /** 서버에 차단을 건다(`PUT /members/me/blocks/{memberId}`). 설정 > 차단한 사용자에 나타난다. */
    override suspend fun block(roomId: String) {
        val epoch = accountEpoch.get()
        val conv = resolve(roomId)
        val counterpart = conv.counterpart ?: throw ApiException(400, null, "차단할 상대를 찾지 못했어요.")
        (blocks ?: throw ApiException(400, null, "차단하지 못했어요.")).block(counterpart.id)
        if (accountEpoch.get() == epoch) conversations[roomId] = conv.copy(blockedByMe = true)
    }
}

private fun MessageDto.toChatMessage(): ChatMessage {
    val t = createdAt.toDateTime()
    return ChatMessage(id.toString(), mine, content, t?.let { "%02d:%02d".format(it.hour, it.minute) }.orEmpty(), createdAt.dotDate())
}
