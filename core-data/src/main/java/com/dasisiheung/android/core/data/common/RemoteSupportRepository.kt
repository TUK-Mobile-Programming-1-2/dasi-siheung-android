package com.dasisiheung.android.core.data.common

import android.content.ContentResolver
import com.dasisiheung.android.core.data.ApiResult
import com.dasisiheung.android.core.data.AuthorizedCalls
import com.dasisiheung.android.core.data.remote.ACTIVITY_PHOTO_TYPES
import com.dasisiheung.android.core.data.remote.INQUIRY_PHOTO_BYTES
import com.dasisiheung.android.core.data.remote.INQUIRY_PHOTO_LIMIT
import com.dasisiheung.android.core.data.remote.InquiryRequest
import com.dasisiheung.android.core.data.remote.InquiryResponse
import com.dasisiheung.android.core.data.remote.MyReportResponse
import com.dasisiheung.android.core.data.remote.PostCategory
import com.dasisiheung.android.core.data.remote.RemoteCommunity
import com.dasisiheung.android.core.data.remote.RemoteFaqs
import com.dasisiheung.android.core.data.remote.RemoteInquiries
import com.dasisiheung.android.core.data.remote.RemoteReports
import com.dasisiheung.android.core.data.remote.ReportReasonCode
import com.dasisiheung.android.core.data.remote.ReportRequest
import com.dasisiheung.android.core.data.remote.ReportTargetType
import com.dasisiheung.android.core.data.remote.ServerBlockList
import com.dasisiheung.android.core.data.remote.UploadRejectedException
import com.dasisiheung.android.core.data.remote.contentUriBody
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.RequestBody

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
    private val blocks: ServerBlockList? = null,
    private val inquiries: RemoteInquiries? = null,
    private val inquiryPhotoBody: (String) -> RequestBody = { throw PendingBackendException() },
) : SupportRepository by PendingSupportRepository() {
    constructor(calls: AuthorizedCalls, reports: RemoteReports, community: RemoteCommunity, faqApi: RemoteFaqs?,
        blocks: ServerBlockList?,
        inquiries: RemoteInquiries, resolver: ContentResolver) :
        this(calls, reports, community, faqApi, blocks, inquiries, { uri ->
            contentUriBody(resolver, uri, ACTIVITY_PHOTO_TYPES, INQUIRY_PHOTO_BYTES)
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
        val result = calls.mutateOnce(origin) { auth -> api.create(auth, InquiryRequest(category, content.trim())) }.dataOrThrow()
        val id = result.id?.takeIf { it > 0 } ?: throw RemoteCallException(ApiResult.Failure(ApiResult.Kind.PROTOCOL, 201))
        return InquiryReceipt(id, origin.scope, owner)
    }

    private fun validateInquiryPhotos(uris: List<String>) {
        if (uris.size > INQUIRY_PHOTO_LIMIT || uris.distinct().size != uris.size) {
            throw UploadRejectedException("invalid inquiry photo count")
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

    override suspend fun myInquiries(): List<InquiryResponse> {
        val api = inquiries ?: throw PendingBackendException()
        val origin = calls.identity()
        return completeList { page -> calls.read(origin) { auth -> api.mine(auth, page.page, page.size) } }
    }

    override suspend fun inquiry(id: Long): InquiryResponse? {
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
        .distinctBy { it.id }.map { Notice(it.id.toString(), NOTICE_TAG, it.title.orEmpty(), it.createdAt?.apiDateText().orEmpty(), emptyList()) }

    override suspend fun notice(id: String): Notice? {
        val postId = id.toLongOrNull() ?: return null
        val result = community.post(postId)
        if (result is ApiResult.Failure && result.status == 404) return null
        val post = result.dataOrThrow()
        if (post.category != PostCategory.NOTICE.name) return null // the route id must not open another category's post as a notice
        return Notice(id, NOTICE_TAG, post.title.orEmpty(), post.createdAt?.apiDateText().orEmpty(), post.content.orEmpty().split('\n').filter(String::isNotBlank))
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
            id = id.toString(), date = createdAt?.apiDateText().orEmpty(), title = "$kind · ${targetSummary ?: "삭제된 대상"}",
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
