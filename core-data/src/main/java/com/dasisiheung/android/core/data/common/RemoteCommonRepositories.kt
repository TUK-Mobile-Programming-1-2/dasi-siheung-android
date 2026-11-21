package com.dasisiheung.android.core.data.common

import android.content.ContentResolver
import com.dasisiheung.android.core.data.ApiResult
import com.dasisiheung.android.core.data.AuthorizedCalls
import com.dasisiheung.android.core.data.ChangePasswordRequest
import com.dasisiheung.android.core.data.MEMBER_NOT_FOUND
import com.dasisiheung.android.core.data.MyProfile as MyProfileResponse
import com.dasisiheung.android.core.data.NotificationSettingsBody
import com.dasisiheung.android.core.data.PageQuery
import com.dasisiheung.android.core.data.PROFILE_IMAGE_MAX_BYTES
import com.dasisiheung.android.core.data.PageResponse
import com.dasisiheung.android.core.data.ProfileImageUploadApi
import com.dasisiheung.android.core.data.RemoteMemberApi
import com.dasisiheung.android.core.data.WithdrawRequest
import com.dasisiheung.android.core.data.apiCall
import com.dasisiheung.android.core.data.remote.ACTIVITY_PHOTO_MAX_BYTES
import com.dasisiheung.android.core.data.remote.ACTIVITY_PHOTO_TYPES
import com.dasisiheung.android.core.data.remote.ActivityPhotoPhase
import com.dasisiheung.android.core.data.remote.ConversationResponse
import com.dasisiheung.android.core.data.remote.FaqCategory
import com.dasisiheung.android.core.data.remote.MessageResponse
import com.dasisiheung.android.core.data.remote.PostCategory
import com.dasisiheung.android.core.data.remote.RemoteApplications
import com.dasisiheung.android.core.data.remote.RemoteCommunity
import com.dasisiheung.android.core.data.remote.RemoteFaqs
import com.dasisiheung.android.core.data.remote.RemoteConversations
import com.dasisiheung.android.core.data.remote.MyReportResponse
import com.dasisiheung.android.core.data.remote.RemoteReports
import com.dasisiheung.android.core.data.remote.ReportReasonCode
import com.dasisiheung.android.core.data.remote.ReportRequest
import com.dasisiheung.android.core.data.remote.ReportTargetType
import com.dasisiheung.android.core.data.remote.activityPhotoUriBody
import com.dasisiheung.android.core.data.remote.contentUriBody
import com.dasisiheung.android.core.data.toAccountRole
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.MultipartBody
import okhttp3.RequestBody
import java.time.LocalDate
import java.time.ZoneId

/*
 * Release bindings of the 02 common repositories. What the server has no endpoint for stays pending and refuses,
 * exactly like Pending*Repository: nothing is faked and nothing is claimed as saved.
 */

/** A server call failed. Holds no body or personal text; a screen shows its own message. */
class RemoteCallException(val failure: ApiResult.Failure) : Exception("remote call failed: ${failure.kind} ${failure.status}")

private fun <T> ApiResult<T>.dataOrThrow(): T = when (this) {
    is ApiResult.Failure -> throw RemoteCallException(this)
    is ApiResult.Success -> data ?: throw RemoteCallException(ApiResult.Failure(ApiResult.Kind.PROTOCOL, status))
}

private fun ApiResult<*>.throwIfFailed() { if (this is ApiResult.Failure) throw RemoteCallException(this) }

private fun AuthorizedCalls.identity(): SessionSnapshot = snapshot.value.also { if (it.role == null) throw StaleSessionException() }

/** Existing lists have no paging controls. Read every page, or fail visibly instead of silently truncating it. */
internal suspend fun <T> completeList(maxPages: Int = 50, fetch: suspend (PageQuery) -> ApiResult<PageResponse<T>>): List<T> {
    val items = mutableListOf<T>()
    for (page in 0 until maxPages) {
        val result = fetch(PageQuery(page, 100)).dataOrThrow()
        if (result.page != page) throw RemoteCallException(ApiResult.Failure(ApiResult.Kind.PROTOCOL, 200))
        items += result.content
        if (!result.hasNext) return items
    }
    throw RemoteCallException(ApiResult.Failure(ApiResult.Kind.PROTOCOL, 200))
}

private fun String.date() = take(10).replace('-', '.')

/** "010-****-4321", the shape the screens show. Only the last four digits ever reach the UI. */
/** Only an absolute http(s) address reaches the image loader: a bare path, file: or content: could make it read a local resource. */
internal fun webImageUrl(raw: String?): String? =
    raw?.trim()?.takeIf { it.startsWith("https://", ignoreCase = true) || it.startsWith("http://", ignoreCase = true) }

internal fun maskPhone(phone: String?): String = if (phone == null || phone.length < 8) "" else "${phone.take(3)}-****-${phone.takeLast(4)}"

class RemoteAccountRepository internal constructor(
    private val session: AuthenticatedSession,
    private val calls: AuthorizedCalls,
    private val members: RemoteMemberApi,
    private val photos: ProfileImageUploadApi,
    private val photoBody: (String) -> RequestBody,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) : AccountRepository {
    constructor(session: AuthenticatedSession, calls: AuthorizedCalls, members: RemoteMemberApi, photos: ProfileImageUploadApi, resolver: ContentResolver) :
        this(session, calls, members, photos, { contentUriBody(resolver, it, ACTIVITY_PHOTO_TYPES, PROFILE_IMAGE_MAX_BYTES) })

    private class Loaded(val scope: Long, val profile: MyProfile)
    private val loaded = MutableStateFlow<Loaded?>(null)
    private val failedScope = MutableStateFlow<Long?>(null)
    /** Bumped by every applied write, guarded by `this`: a read that started before a write landed may carry the old photo. */
    private var writes = 0L

    // A profile only shows for the identity it was fetched for, also in the instant before a reload starts.
    override val profile: StateFlow<MyProfile> = combineState(session.snapshot, loaded) { snap, l ->
        if (l?.scope == snap.scope) l.profile else blankProfile(snap.role)
    }

    override val profileLoadFailed: StateFlow<Boolean> = combineState(
        session.snapshot,
        combineState(loaded, failedScope, ::Pair),
    ) { snap, (l, failed) ->
        snap.role != null && l?.scope != snap.scope && failed == snap.scope
    }

    init { scope.launch { session.snapshot.collectLatest { load(it) } } }

    override suspend fun refresh() = load(session.snapshot.value)

    private suspend fun load(origin: SessionSnapshot) {
        if (origin.role == null) {
            failedScope.value = null
            return
        }
        val readAt = synchronized(this) { writes }
        val result = try {
            calls.read(origin) { auth -> apiCall { members.me(auth) } }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        val me = (result as? ApiResult.Success)?.data
        if (me != null) {
            show(origin, me, readAt)
        } else if (session.snapshot.value == origin && loaded.value?.scope != origin.scope) {
            failedScope.value = origin.scope
        }
    }

    /** [readAt] is the write count when a read started (null for a write's own reply); a write in between makes the read stale. */
    private fun show(origin: SessionSnapshot, me: MyProfileResponse, readAt: Long? = null) {
        synchronized(this) {
            val role = origin.role ?: return
            if (session.snapshot.value != origin) return
            if (readAt == null) writes++ else if (readAt != writes) return
            if (failedScope.value == origin.scope) failedScope.value = null
            // ponytail: the server has one name, no nickname, intro or region. The name stands in for the nickname until a contract exists.
            loaded.value = Loaded(origin.scope, MyProfile(
                name = me.name, nickname = me.name, intro = "", role = role, loginId = me.email, region = "",
                joinedAt = me.createdAt?.date().orEmpty(), maskedPhone = maskPhone(me.phone), hasConfirmedReservation = false, photoUrl = webImageUrl(me.profileImageUrl),
            ))
        }
    }

    /** One-shot body: [AuthorizedCalls.mutateOnce] never replays it. The reply carries the new profile, shown right away. */
    override suspend fun changeProfilePhoto(uri: String) {
        val origin = calls.identity() // before anything suspends: the lookup may outlast this identity
        val body = withContext(Dispatchers.IO) { photoBody(uri) } // resolver queries: callers are on the main thread
        // The picked file's own name stays on the device, as for activity photos.
        show(origin, calls.mutateOnce(origin) { auth -> apiCall { photos.upload(auth, MultipartBody.Part.createFormData("image", "profile", body)) } }.dataOrThrow())
    }

    override suspend fun removeProfilePhoto() {
        val origin = calls.identity()
        show(origin, calls.mutateOnce(origin) { auth -> apiCall { members.deleteProfileImage(auth) } }.dataOrThrow())
    }

    /** SET-01 edits nickname and intro; the server only has name and phone. */
    override suspend fun updateProfile(nickname: String, intro: String) = throw PendingBackendException()
    /** SET-02 is built around an OTP; the server has no OTP endpoint. */
    override suspend fun requestPhoneCode(phone: String) = throw PendingBackendException()
    override suspend fun changePhone(phone: String, code: String) = throw PendingBackendException()

    /** The server then revokes every refresh token, this device's too: the session ends as "expired" when the access token does. */
    override suspend fun changePassword(current: String, new: String) {
        val result = calls.mutateOnce(calls.identity()) { auth -> apiCall { members.password(auth, ChangePasswordRequest(current, new)) } }
        if (result !is ApiResult.Failure) return
        val message = result.error?.message
        throw when (result.error?.code) {
            "PASSWORD_MISMATCH" -> FieldErrorException("currentPassword", message ?: "현재 비밀번호가 일치하지 않아요")
            "SAME_AS_CURRENT_PASSWORD" -> FieldErrorException("newPassword", message ?: "현재 비밀번호와 다른 비밀번호를 써 주세요")
            "INVALID_INPUT" -> result.error.fieldErrors?.firstOrNull()?.let { FieldErrorException(it.field.orEmpty(), it.reason.orEmpty()) } ?: RemoteCallException(result)
            else -> RemoteCallException(result)
        }
    }

    /** Survives the screen leaving: once the server has the request, only this code can end the session. The call timeout bounds it. */
    override suspend fun withdraw(password: String): WithdrawResult = withContext(NonCancellable) {
        val origin = calls.identity()
        val result = calls.mutateOnce(origin) { auth -> apiCall { members.withdraw(auth, WithdrawRequest(password)) } }
        if (result is ApiResult.Failure) when (result.error?.code) {
            "PASSWORD_MISMATCH" -> return@withContext WithdrawResult.WrongPassword
            "WITHDRAWAL_BLOCKED_BY_APPLICATION" -> return@withContext WithdrawResult.BlockedByReservation
            MEMBER_NOT_FOUND -> Unit // an earlier attempt whose reply was lost already removed the account
            else -> return@withContext WithdrawResult.Unavailable
        }
        // Server confirmation is final. End the local identity even if disk deletion fails; never touch a replacement account.
        if (session.endAfterWithdrawal(origin) == SignOutOutcome.Stale) throw StaleSessionException()
        WithdrawResult.Accepted
    }

    override suspend fun logout(): SignOutOutcome = session.signOut()
}

/**
 * Backend #53: the member's notification settings, kept on the server. They show only for the identity they were read
 * for, and are read again whenever a settings screen opens ([refresh]): a PUT replaces all eight, so it must never carry
 * values another device has since changed (a withdrawn marketing consent above all).
 * A change shows at once, goes as a full replace, and then the saved reply shows. A 4xx refusal puts the old values back;
 * any other failure (no reply, 5xx, cancelled) may have been saved, so the old values stay on screen marked stale and are
 * read again; a stale or never-read value refuses changes (and starts a read) instead of sending a guess.
 * Writes go one at a time, so a quick second switch builds on the first. Every finished write is counted, and a read that
 * began before the last one finished is dropped: it may predate it. So is a read older than one that already landed; a later
 * read that failed voids nothing, so the freshest value actually read is what a full replace builds on.
 * ponytail: until the first read lands the screen shows the defaults; add a loading state to the interface if that shows.
 */
class RemoteNotificationSettingsRepository(
    private val calls: AuthorizedCalls,
    private val members: RemoteMemberApi,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) : NotificationSettingsRepository {
    private class Loaded(val scope: Long, val settings: NotificationSettings, val fresh: Boolean = true)
    private val loaded = MutableStateFlow<Loaded?>(null)
    private val writes = Mutex()
    /** Finished writes, changed under [writes]. */
    @Volatile private var written = 0L
    /** Started reads, numbered. */
    private val reads = java.util.concurrent.atomic.AtomicLong()
    /** The newest read that landed, changed under [writes]. */
    private var landed = 0L

    override val settings: StateFlow<NotificationSettings> = combineState(calls.snapshot, loaded) { snap, l ->
        if (l?.scope == snap.scope) l.settings else NotificationSettings()
    }

    init { scope.launch { calls.snapshot.collectLatest { load(it) } } }

    override suspend fun refresh() = load(calls.snapshot.value)

    private suspend fun load(origin: SessionSnapshot) {
        if (origin.role == null) return
        val readAt = written
        val read = reads.incrementAndGet()
        val body = try {
            (calls.read(origin) { auth -> apiCall { members.notificationSettings(auth) } } as? ApiResult.Success)?.data
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null // what is shown stays, and a change is refused until a read lands
        } ?: return
        writes.withLock {
            if (calls.snapshot.value == origin && readAt == written && read > landed) {
                landed = read
                loaded.value = Loaded(origin.scope, body.toSettings())
            }
        }
    }

    override suspend fun update(settings: NotificationSettings) = writes.withLock {
        val origin = calls.identity()
        val previous = loaded.value?.takeIf { it.scope == origin.scope && it.fresh }
            ?: run { scope.launch { load(origin) }; throw PendingBackendException("notification settings not read yet") }
        loaded.value = Loaded(origin.scope, settings)
        val saved = try {
            calls.mutateOnce(origin) { auth -> apiCall { members.updateNotificationSettings(auth, settings.toBody()) } }.dataOrThrow()
        } catch (e: Throwable) { // any way out of an unconfirmed write is counted and marked
            written++
            val refused = (e as? RemoteCallException)?.failure?.status?.let { it in 400..499 } == true
            if (loaded.value?.scope == origin.scope) loaded.value = if (refused) previous else Loaded(origin.scope, previous.settings, fresh = false)
            if (!refused) scope.launch { load(origin) }
            throw e
        }
        written++
        if (loaded.value?.scope == origin.scope) loaded.value = Loaded(origin.scope, saved.toSettings())
    }

    private fun NotificationSettingsBody.toSettings() =
        NotificationSettings(push, chat, activity, favoriteSpace, marketing, dndEnabled, dndStartHour, dndEndHour)

    private fun NotificationSettings.toBody() =
        NotificationSettingsBody(push, chat, activity, favoriteSpace, marketing, dndEnabled, dndStartHour, dndEndHour)
}

class RemoteChatRepository(
    private val calls: AuthorizedCalls,
    private val conversations: RemoteConversations,
    private val badge: com.dasisiheung.android.core.data.remote.UnreadBadge? = null,
    private val today: () -> LocalDate = { LocalDate.now(SEOUL) },
    private val blocks: com.dasisiheung.android.core.data.remote.ServerBlockList? = null,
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

private val BUILT_IN_FAQS = listOf(
    Faq("신청은 언제 확정되나요?", "제공자가 신청을 승인하면 확정돼요. 같은 기간에 겹치는 다른 신청은 자동으로 마감 처리돼요."),
    Faq("신청을 취소할 수 있나요?", "내 활동 > 신청 내역에서 신청을 취소할 수 있어요. 취소 사유를 함께 남겨 주세요."),
    Faq("가격 협의는 어떻게 하나요?", "공간 상세에서 제공자에게 채팅으로 문의하면 대화방에서 가격을 제안하고 주고받을 수 있어요."),
    Faq("후기는 어디서 쓰나요?", "이용이 끝난 신청은 내 활동 > 신청 내역에서 별점과 후기를 남길 수 있어요."),
    Faq("사진 신고는 어떻게 하나요?", "공간·게시글·댓글·회원 화면의 ⋯ 메뉴에서 신고하면 증거 사진을 최대 5장까지 함께 보낼 수 있어요."),
)

/** Common support calls use the checked-in OpenAPI; photo creation/upload remain separate one-shot mutations. */
class RemoteSupportRepository(
    private val calls: AuthorizedCalls,
    private val reports: RemoteReports,
    private val community: RemoteCommunity,
    private val faqApi: RemoteFaqs? = null,
    private val blocks: com.dasisiheung.android.core.data.remote.ServerBlockList? = null,
    private val inquiries: com.dasisiheung.android.core.data.remote.RemoteInquiries? = null,
    private val inquiryPhotoBody: (String) -> RequestBody = { throw PendingBackendException() },
) : SupportRepository by PendingSupportRepository() {
    constructor(calls: AuthorizedCalls, reports: RemoteReports, community: RemoteCommunity, faqApi: RemoteFaqs?,
        blocks: com.dasisiheung.android.core.data.remote.ServerBlockList?,
        inquiries: com.dasisiheung.android.core.data.remote.RemoteInquiries, resolver: ContentResolver) :
        this(calls, reports, community, faqApi, blocks, inquiries, { uri ->
            contentUriBody(resolver, uri, ACTIVITY_PHOTO_TYPES, com.dasisiheung.android.core.data.remote.INQUIRY_PHOTO_BYTES)
        })

    override suspend fun createInquiry(type: String, content: String, photoUris: List<String>): InquiryReceipt {
        val api = inquiries ?: throw PendingBackendException()
        val origin = calls.identity()
        val owner = origin.memberId ?: throw StaleSessionException()
        val category = inquiryCategory(type)
        require(content.isNotBlank() && content.length <= 1000)
        validateInquiryPhotos(photoUris)
        // Resolve MIME/known size before creating anything. Streaming enforces the same byte cap during upload.
        withContext(Dispatchers.IO) { photoUris.forEach { inquiryPhotoBody(it) } }
        val result = calls.mutateOnce(origin) { auth -> api.create(auth, com.dasisiheung.android.core.data.remote.InquiryRequest(category, content.trim())) }.dataOrThrow()
        val id = result.id?.takeIf { it > 0 } ?: throw RemoteCallException(ApiResult.Failure(ApiResult.Kind.PROTOCOL, 201))
        return InquiryReceipt(id, origin.scope, owner)
    }

    private fun validateInquiryPhotos(uris: List<String>) {
        if (uris.size > com.dasisiheung.android.core.data.remote.INQUIRY_PHOTO_LIMIT || uris.distinct().size != uris.size) {
            throw com.dasisiheung.android.core.data.remote.UploadRejectedException("invalid inquiry photo count")
        }
    }

    override suspend fun uploadInquiryPhotos(receipt: InquiryReceipt, photoUris: List<String>) {
        val api = inquiries ?: throw PendingBackendException()
        val origin = calls.identity()
        if (receipt.ownerId == null || receipt.ownerId != origin.memberId || receipt.id <= 0) throw StaleSessionException()
        validateInquiryPhotos(photoUris)
        if (photoUris.isEmpty()) return
        // Reconcile an ambiguous previous upload before resending a one-shot request (no duplicate photos).
        val current = calls.read(origin) { auth -> api.detail(auth, receipt.id) }.dataOrThrow()
        if (current.id != receipt.id) throw RemoteCallException(ApiResult.Failure(ApiResult.Kind.PROTOCOL, 200))
        if (current.photoCount == photoUris.size) return
        if (current.photoCount != 0) throw RemoteCallException(ApiResult.Failure(ApiResult.Kind.PROTOCOL, 200))
        val bodies = withContext(Dispatchers.IO) { photoUris.map(inquiryPhotoBody) }
        val uploaded = calls.mutateOnce(origin) { auth -> api.photos(auth, receipt.id, bodies) }.dataOrThrow()
        if (uploaded.id != receipt.id || uploaded.photoCount != photoUris.size) {
            throw RemoteCallException(ApiResult.Failure(ApiResult.Kind.PROTOCOL, 200))
        }
    }

    override suspend fun myInquiries(): List<com.dasisiheung.android.core.data.remote.InquiryResponse> {
        val api = inquiries ?: throw PendingBackendException()
        val origin = calls.identity()
        return completeList { page -> calls.read(origin) { auth -> api.mine(auth, page.page, page.size) } }
    }

    override suspend fun inquiry(id: Long): com.dasisiheung.android.core.data.remote.InquiryResponse? {
        val api = inquiries ?: throw PendingBackendException()
        if (id <= 0) return null
        val result = calls.read(calls.identity()) { auth -> api.detail(auth, id) }
        if (result is ApiResult.Failure && result.status == 404) return null
        return result.dataOrThrow().also {
            if (it.id != id) throw RemoteCallException(ApiResult.Failure(ApiResult.Kind.PROTOCOL, 200))
        }
    }

    // Bodies come from notice(id), which raises the view count once per open.
    override suspend fun notices(): List<Notice> = completeList { query -> community.posts(PostCategory.NOTICE, query = query) }
        .distinctBy { it.id }.map { Notice(it.id.toString(), NOTICE_TAG, it.title.orEmpty(), it.createdAt?.date().orEmpty(), emptyList()) }

    override suspend fun notice(id: String): Notice? {
        val postId = id.toLongOrNull() ?: return null
        val result = community.post(postId)
        if (result is ApiResult.Failure && result.status == 404) return null
        val post = result.dataOrThrow()
        if (post.category != PostCategory.NOTICE.name) return null // the route id must not open another category's post as a notice
        return Notice(id, NOTICE_TAG, post.title.orEmpty(), post.createdAt?.date().orEmpty(), post.content.orEmpty().split('\n').filter(String::isNotBlank))
    }

    // Public endpoint, admin order. A failure surfaces as an error instead of a made-up list; no client without the API keeps the built-in list.
    override suspend fun faqs(): List<Faq> {
        val api = faqApi ?: return BUILT_IN_FAQS
        return api.list().dataOrThrow().mapNotNull { f ->
            val q = f.question?.takeIf(String::isNotBlank) ?: return@mapNotNull null
            Faq(q, f.answer.orEmpty(), f.id, f.category)
        }
    }
    /** 서버의 차단 목록(`GET /members/me/blocks`). */
    override suspend fun blockedUsers(): List<BlockedUser> = blocks?.all() ?: throw PendingBackendException()

    override suspend fun unblock(userId: String) { (blocks ?: throw PendingBackendException()).unblock(userId.toLongOrNull() ?: throw PendingBackendException()) }

    /**
     * The caller's own reports, newest first, read from the server only: nothing is cached or kept locally. A failed page
     * fails the whole list, because a shortened list would claim "you reported nothing more". An empty list is a real answer.
     */
    override suspend fun myReports(): List<MyReport> {
        val origin = calls.identity()
        val rows = completeList { query -> calls.read(origin) { auth -> reports.mine(auth, query) } }
        if (calls.snapshot.value != origin) throw StaleSessionException() // the identity changed while the pages were loading
        return rows.distinctBy { it.id }.map { it.toMyReport() }
    }

    /** The server tells the status only, never the action taken, so the line below the title says no more than that. */
    private fun MyReportResponse.toMyReport(): MyReport {
        val kind = when (targetType) { "SPACE" -> "공간"; "POST" -> "게시글"; "COMMENT" -> "댓글"; "MEMBER" -> "사용자"; else -> "대상" }
        val reasonLabel = REPORT_REASONS.firstOrNull { it.code == reason }?.title
        val (shown, statusText) = when (status) {
            "PENDING" -> ReportStatus.REVIEWING to "처리를 기다리고 있어요"
            "RESOLVED" -> ReportStatus.DONE to "조치가 완료됐어요"
            "DISMISSED" -> ReportStatus.DISMISSED to "검토 결과 기각됐어요"
            else -> ReportStatus.UNKNOWN to null
        }
        return MyReport(
            id = id.toString(), date = createdAt?.date().orEmpty(), title = "$kind · ${targetSummary ?: "삭제된 대상"}",
            result = listOfNotNull(reasonLabel, statusText).joinToString(" · "), status = shown,
            targetKind = kind, targetTitle = targetSummary ?: "삭제된 대상", reason = reasonLabel.orEmpty(), detail = detail.orEmpty(),
            reportedAt = createdAt?.let { it.take(16).replace('-', '.').replace('T', ' ') }.orEmpty(),
        )
    }

    /** Chat has no target type on the server: with no reasons the screen cannot submit. */
    override fun reportReasons(kind: String): List<ReportReason> = if (kind.toTargetType() == null) emptyList() else REPORT_REASONS

    override suspend fun report(target: ReportTarget, reason: String, detail: String) {
        val request = ReportRequest(
            targetType = target.kind.toTargetType() ?: throw PendingBackendException(),
            targetId = target.id.toLongOrNull() ?: throw PendingBackendException(),
            reason = ReportReasonCode.valueOf(reason),
            detail = detail.ifBlank { null },
        )
        calls.mutateOnce(calls.identity()) { auth -> reports.report(auth, request) }.throwIfFailed()
    }

    private fun String.toTargetType() = when (this) {
        "space" -> ReportTargetType.SPACE
        "post" -> ReportTargetType.POST
        "comment" -> ReportTargetType.COMMENT
        "user" -> ReportTargetType.MEMBER
        else -> null
    }

    private companion object {
        const val NOTICE_TAG = "공지"
        /** Labels from GET /api/v1/options (reportReasons, read 2026-11-05). reportReasons() is synchronous, so they are not fetched. */
        val REPORT_REASONS = listOf(
            ReportReason("사기 · 권한 없는 공간", "", ReportReasonCode.FRAUD.name),
            ReportReason("허위 정보", "", ReportReasonCode.FALSE_INFORMATION.name),
            ReportReason("욕설 · 비방", "", ReportReasonCode.ABUSIVE.name),
            ReportReason("광고 · 도배", "", ReportReasonCode.SPAM.name),
            ReportReason("부적절한 내용", "", ReportReasonCode.INAPPROPRIATE.name),
            ReportReason("기타", "", ReportReasonCode.OTHER.name),
        )
    }
}

class RemotePhotoRecordRepository internal constructor(
    private val calls: AuthorizedCalls,
    private val applications: RemoteApplications,
    private val body: (String) -> RequestBody,
) : PhotoRecordRepository {
    constructor(calls: AuthorizedCalls, applications: RemoteApplications, resolver: ContentResolver) :
        this(calls, applications, { activityPhotoUriBody(resolver, it, ACTIVITY_PHOTO_MAX_BYTES) })

    override suspend fun upload(applicationId: String, phase: ActivityPhotoPhase, uris: List<String>) {
        val id = applicationId.toLongOrNull() ?: throw PendingBackendException()
        val origin = calls.identity() // before anything suspends: the lookup may outlast this identity
        val files = withContext(Dispatchers.IO) { uris.map(body) } // resolver queries: callers are on the main thread
        calls.mutateOnce(origin) { auth -> applications.uploadPhotos(auth, id, phase, files) }.throwIfFailed()
    }

    override suspend fun list(applicationId: String): List<RecordedPhoto> {
        val id = applicationId.toLongOrNull() ?: return emptyList()
        val origin = calls.identity()
        return calls.read(origin) { auth -> applications.photos(auth, id) }.dataOrThrow().mapNotNull { dto ->
            val phase = ActivityPhotoPhase.entries.firstOrNull { it.name == dto.phase } ?: return@mapNotNull null
            val url = webImageUrl(dto.url) ?: return@mapNotNull null
            RecordedPhoto(
                id = dto.id,
                phase = phase,
                url = url,
                uploaderName = dto.uploaderName.orEmpty(),
                createdAt = dto.createdAt?.date().orEmpty(),
            )
        }
    }

    override suspend fun delete(applicationId: String, photoId: Long) {
        val id = applicationId.toLongOrNull() ?: throw PendingBackendException()
        val origin = calls.identity()
        calls.mutateOnce(origin) { auth -> applications.deletePhoto(auth, id, photoId) }.throwIfFailed()
    }
}
