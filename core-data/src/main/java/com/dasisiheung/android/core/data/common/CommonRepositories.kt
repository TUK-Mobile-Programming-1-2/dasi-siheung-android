package com.dasisiheung.android.core.data.common

import com.dasisiheung.android.core.data.remote.ActivityPhotoPhase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private val NO_PROFILE_LOAD_FAILURE = MutableStateFlow(false).asStateFlow()

/** 마이·계정 정보·프로필·휴대폰 번호(02 공통). 서버: GET·PATCH /api/v1/members/me 등. */
interface AccountRepository {
    val profile: StateFlow<MyProfile>
    /** True when fetching the signed-in member profile failed while no cached profile is shown yet. */
    val profileLoadFailed: StateFlow<Boolean> get() = NO_PROFILE_LOAD_FAILURE
    /** True only when the backing account repository supports OTP phone number change. */
    val supportsPhoneChange: Boolean get() = false
    /** Fetches the profile again if it comes from a server; screens call this on opening, so an offline start recovers. */
    suspend fun refresh() {}
    suspend fun updateProfile(nickname: String, intro: String)
    /** [uri] is a picked content URI. Breaking the type/size limits throws UploadRejectedException before anything is sent. */
    suspend fun changeProfilePhoto(uri: String)
    /** Back to the default image; succeeds also when there was no photo. */
    suspend fun removeProfilePhoto()
    suspend fun requestPhoneCode(phone: String)
    suspend fun changePhone(phone: String, code: String)
    /** 서버 검증 실패는 [FieldErrorException]으로 던진다. */
    suspend fun changePassword(current: String, new: String)
    /** [password] is the current one: the server asks for it to confirm. Never stored. */
    suspend fun withdraw(password: String): WithdrawResult
    /** [SignOutOutcome.Done] only when the credentials were really cleared; otherwise [SignOutOutcome.Unavailable]. */
    suspend fun logout(): SignOutOutcome
}

interface NotificationSettingsRepository {
    val settings: StateFlow<NotificationSettings>
    suspend fun update(settings: NotificationSettings)
    /** Reads the saved values again; a settings screen calls it when it opens. */
    suspend fun refresh() {}
}

interface ChatRepository {
    /** 1:1 대화 목록(COM-06). */
    suspend fun conversations(): List<Conversation>
    suspend fun conversation(id: String): Conversation? = conversations().firstOrNull { it.id == id }
    /** 대화 메시지 목록. */
    suspend fun messages(conversationId: String, after: Long? = null, before: Long? = null, size: Int? = null): List<ChatMessage>
    /** 메시지 전송. */
    suspend fun sendMessage(conversationId: String, content: String): ChatMessage
    /** 읽음 처리. */
    suspend fun markRead(conversationId: String, lastMessageId: Long)
    /** Updates the read position using only the captured session. Implementations must reject a stale [origin]. */
    suspend fun markRead(conversationId: String, lastMessageId: Long, origin: SessionSnapshot): Unit =
        throw PendingBackendException("session-bound chat read is not supported")
    /** 신청에 묶인 대화방 열기 또는 반환. */
    suspend fun openForApplication(applicationId: String): Conversation
    /** 공간에 묶인 대화방 열기 또는 반환. */
    suspend fun openForSpace(spaceId: Long): Conversation
    /** 대화 상대 차단. 서버에 차단을 건다(PUT /members/me/blocks/{id}). */
    suspend fun block(conversation: Conversation): Unit = throw PendingBackendException()
}

/** 공지·FAQ·1:1 문의·신고·차단(설정 하위 화면과 통합 신고 센터). */
interface SupportRepository {
    suspend fun notices(): List<Notice>
    /** One notice with its body, or null if it does not exist. */
    suspend fun notice(id: String): Notice? = notices().firstOrNull { it.id == id }
    suspend fun faqs(): List<Faq>
    /** Validate attachments before creating. The receipt is retained if the separate photo upload fails. */
    suspend fun createInquiry(type: String, content: String, photoUris: List<String>): InquiryReceipt
    suspend fun uploadInquiryPhotos(receipt: InquiryReceipt, photoUris: List<String>)
    suspend fun myInquiries(): List<com.dasisiheung.android.core.data.remote.InquiryResponse> = throw PendingBackendException()
    /** Fetch afresh on each open; private photo URLs expire after ten minutes. */
    suspend fun inquiry(id: Long): com.dasisiheung.android.core.data.remote.InquiryResponse? = throw PendingBackendException()
    fun reportReasons(kind: String): List<ReportReason>
    /** [reason] is [ReportReason.code]. */
    suspend fun report(target: ReportTarget, reason: String, detail: String)
    suspend fun myReports(): List<MyReport>
    suspend fun blockedUsers(): List<BlockedUser>
    suspend fun unblock(userId: String)
}

/** 전후 사진 기록(COM-04). */
interface PhotoRecordRepository {
    /** Uploads one phase in one request; [uris] are picked content URIs. It either all arrives or the call fails. */
    suspend fun upload(applicationId: String, phase: ActivityPhotoPhase, uris: List<String>)
    /** Lists uploaded before/after photos for [applicationId] with fresh short-lived signed URLs. */
    suspend fun list(applicationId: String): List<RecordedPhoto> = emptyList()
    /** Deletes a photo uploaded by the current member. */
    suspend fun delete(applicationId: String, photoId: Long) { throw PendingBackendException() }
}
