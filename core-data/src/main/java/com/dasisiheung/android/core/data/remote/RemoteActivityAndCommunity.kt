package com.dasisiheung.android.core.data.remote

import com.dasisiheung.android.core.data.activity.MyReview
import com.dasisiheung.android.core.data.activity.ReviewDraft
import com.dasisiheung.android.core.data.activity.ReviewRepository
import com.dasisiheung.android.core.data.auth.AuthRepository
import com.dasisiheung.android.core.data.auth.SessionState
import com.dasisiheung.android.core.data.community.Comment
import com.dasisiheung.android.core.data.community.CommentPage
import com.dasisiheung.android.core.data.community.CommunityRepository
import com.dasisiheung.android.core.data.community.FeedFilter
import com.dasisiheung.android.core.data.community.Post
import com.dasisiheung.android.core.data.community.PostCategory
import com.dasisiheung.android.core.data.community.PostDetail
import com.dasisiheung.android.core.data.community.PostDraft
import com.dasisiheung.android.core.data.community.PostPage
import com.dasisiheung.android.core.data.community.SavedPostWrite
import com.dasisiheung.android.core.data.community.PostPhotosIncomplete
import com.dasisiheung.android.core.data.community.PostCreationUnconfirmed
import com.dasisiheung.android.core.data.community.PostAttachment
import com.dasisiheung.android.core.data.explore.Application
import com.dasisiheung.android.core.data.tryOrNull
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import android.content.ContentResolver
import kotlinx.coroutines.withContext
import okhttp3.MultipartBody
import java.time.LocalDate

/*
 * 05 내 활동(후기)·04 커뮤니티 — 서버 연결 저장소.
 * 신청 내역과 찜한 공간은 03의 저장소를 같이 쓴다.
 */

// ───── 05 후기 ─────

class RemoteReviewRepository(
    private val api: DasiApi,
    private val auth: AuthRepository,
    private val imageUrls: ImageUrlResolver,
    private val today: () -> LocalDate = { LocalDate.now(seoul) },
) : ReviewRepository {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val reviews = MutableStateFlow<List<MyReview>>(emptyList())
    override val myReviews: StateFlow<List<MyReview>> = reviews.asStateFlow()
    private val loadFailed = MutableStateFlow(false)
    override val myReviewsLoadFailed: StateFlow<Boolean> = loadFailed.asStateFlow()

    init {
        scope.launch {
            var listedFor: Long? = null
            auth.session.collectLatest { s ->
                if (s is SessionState.LoggedIn) {
                    // 다른 계정으로 바로 바뀌면(로그아웃 없이) 받기 전에 이전 계정의 후기를 비운다.
                    // 받기가 실패해도 이전 목록을 남기는 것은 같은 계정일 때만이다.
                    if (listedFor != s.memberId) { reviews.value = emptyList(); loadFailed.value = false }
                    listedFor = s.memberId
                    // 실패는 조용히 삼키지 않고 실패 상태로 남긴다(화면이 '다시 불러오기'를 보여 준다).
                    try {
                        reloadMyReviews()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                    }
                } else {
                    // 로그인 상태가 아니면(로그아웃·만료·복원 전) 이전 계정의 후기를 남기지 않는다.
                    listedFor = null
                    reviews.value = emptyList()
                    loadFailed.value = false
                }
            }
        }
    }

    private fun signedInMember(): Long? = (auth.session.value as? SessionState.LoggedIn)?.memberId

    /**
     * 후기는 100건을 넘을 수 있어 끝까지 받는다. 실패하면 이전 목록을 남기고 실패 상태로 둔다.
     * 화면의 '다시 불러오기'는 세션과 묶이지 않아 계정이 바뀐 뒤 끝날 수 있다. 시작한 계정과 다르면 결과를 버린다.
     */
    override suspend fun reloadMyReviews() {
        val owner = signedInMember() ?: return
        try {
            val all = fetchAllPages({ it.id }) { page -> ApiCall.call { api.myReviews(page = page, size = SERVER_PAGE_MAX) } }
            if (signedInMember() != owner) return
            val currentDay = today()
            reviews.value = all.map { it.toMyReview(today = currentDay) }
            loadFailed.value = false
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (signedInMember() == owner) loadFailed.value = true
            throw e
        }
    }

    /** 서버 후기는 별점과 글만 받는다. 후기 사진은 보내지 않는다. */
    override suspend fun submit(application: Application, draft: ReviewDraft): MyReview {
        require(draft.canSubmit) { "invalid draft" }
        val body = ReviewRequest(draft.rating, draft.text.trim())
        val dto = if (draft.reviewId != null) {
            ApiCall.call { api.editReview(draft.reviewId.toLong(), body) }
        } else {
            ApiCall.call { api.writeReview(application.id.toLong(), body) }
        }
        val review = dto.toMyReview(application, today())
        reviews.update { list -> listOf(review) + list.filterNot { it.id == review.id } }
        return review
    }

    override suspend fun delete(reviewId: String) {
        ApiCall.callUnit { api.deleteReview(reviewId.toLong()) }
        reviews.update { list -> list.filterNot { it.id == reviewId } }
    }

    /** 이용 전·후 활동 사진(서버: GET /applications/{id}/activity-photos)의 주소. */
    override suspend fun recordedPhotos(applicationId: String): List<String> =
        ApiCall.call { api.activityPhotos(applicationId.toLong()) }.mapNotNull { imageUrls.resolve(it.url) }
}

private fun ReviewDto.toMyReview(app: Application? = null, today: LocalDate = LocalDate.now(seoul)): MyReview = MyReview(
    id = id.toString(),
    applicationId = applicationId.takeIf { it != 0L }?.toString() ?: app?.id.orEmpty(),
    spaceId = spaceId.takeIf { it != 0L }?.toString() ?: app?.spaceId.orEmpty(),
    spaceName = spaceTitle.ifBlank { app?.spaceName.orEmpty() },
    activity = activityType.toActivityType()?.label ?: app?.activitySummary?.substringBefore(" · ").orEmpty(),
    usedAt = startDate.toDate() ?: app?.start ?: today,
    usedDays = if (startDate != null && endDate != null) durationDays() else app?.days ?: 1,
    rating = rating,
    text = content,
    photos = emptyList(),
    writtenAt = createdAt.toDateTime()?.toLocalDate() ?: today,
)

// ───── 04 커뮤니티 ─────

/** 앱의 동네생활 분류는 서버 분류와 이름이 같다. 모르는 새 분류가 오면 '시흥 지역 소식'으로 본다. */
internal object CommunityCategoryMap {
    fun toServer(category: PostCategory): String = category.name
    fun fromServer(code: String): PostCategory = PostCategory.entries.firstOrNull { it.name == code } ?: PostCategory.LOCAL_NEWS
}

class RemoteCommunityRepository(
    private val api: DasiApi,
    private val auth: AuthRepository,
    private val imageUrls: ImageUrlResolver,
    private val resolver: ContentResolver? = null,
    /** 있으면 차단한 사용자의 글·댓글을 걸러 낸다(서버는 걸러 주지 않는다). */
    private val blocks: ServerBlockList? = null,
) : CommunityRepository {
    override val neighborhood = "시흥"

    private val _revision = MutableStateFlow(0)
    override val revision: StateFlow<Int> = _revision.asStateFlow()

    private val myId: Long? get() = (auth.session.value as? SessionState.LoggedIn)?.memberId

    /** 서버 글 목록은 분류와 검색어만 받는다. 동네·거래 방식 조건은 서버에 보내지 않는다. */
    override suspend fun feed(filter: FeedFilter, page: Int, pageSize: Int): PostPage {
        val res = ApiCall.call {
            api.posts(
                category = filter.category?.let(CommunityCategoryMap::toServer),
                keyword = filter.keyword.trim().take(50).ifEmpty { null },
                page = page, size = pageSize,
            )
        }
        val blocked = blocks?.refreshIds().orEmpty()
        return PostPage(res.content.filterNot { it.author?.id?.toString() in blocked }.map { it.toPost(myId) }, hasMore = res.hasNext)
    }

    override suspend fun post(id: String): PostDetail? {
        val post = postContent(id) ?: return null
        val first = comments(post, page = 0)
        return PostDetail(post, first.items, hasMoreComments = first.hasMore)
    }

    override suspend fun postContent(id: String): Post? {
        val numericId = id.toLongOrNull() ?: return null
        return try {
            ApiCall.call { api.post(numericId) }.toPost(imageUrls)
        } catch (e: ApiException) {
            if (e.httpStatus == 404) null else throw e
        }
    }

    override suspend fun comments(post: Post, page: Int): CommentPage {
        val result = ApiCall.call {
            api.comments(post.id.toLong(), page = page, size = CommunityRepository.COMMENT_PAGE_SIZE)
        }
        val blocked = blocks?.refreshIds().orEmpty()
        return CommentPage(
            items = result.content.filterNot { it.author?.id?.toString() in blocked }.map { it.toComment(post.authorId, myId) },
            hasMore = result.hasNext,
        )
    }

    override suspend fun addComment(postId: String, text: String): Comment {
        val dto = ApiCall.call { api.writeComment(postId.toLong(), CommentRequest(text.trim())) }
        _revision.update { it + 1 }
        val post = tryOrNull { ApiCall.call { api.post(postId.toLong()) } }
        return dto.toComment(post?.author?.id, myId)
    }

    override suspend fun editComment(commentId: String, text: String): Comment =
        ApiCall.call { api.editComment(commentId.toLong(), CommentRequest(text.trim())) }.toComment(null, myId)

    /** 글(분류·제목·내용)을 먼저 올린 뒤 새로 고른 사진(content://)을 글 번호로 올린다. 이미 올라간 사진(existing://)은 다시 올리지 않는다. */
    override suspend fun submit(draft: PostDraft): Post {
        // Validate local photos before sending a write that may succeed independently of the upload.
        val parts = withContext(Dispatchers.IO) {
            draft.photos.filter { it.startsWith("content://") }.take(PostDraft.PHOTO_MAX).mapIndexed { index, uri ->
                val source = checkNotNull(resolver) { "photo upload needs a resolver" }
                val file = contentUriBody(source, uri, POST_PHOTO_TYPES, POST_PHOTO_MAX_BYTES)
                MultipartBody.Part.createFormData("files", "photo-$index", file)
            }
        }
        return submitPrepared(draft, parts)
    }

    internal suspend fun submitPrepared(draft: PostDraft, parts: List<MultipartBody.Part>): Post {
        val category = checkNotNull(draft.category) { "category" }
        val body = PostRequest(com.dasisiheung.android.core.data.remote.PostCategory.valueOf(CommunityCategoryMap.toServer(category)), draft.title.trim(), draft.body.trim())
        val owner = myId
        val saved = draft.savedWrite
        val id = draft.editingId?.toLong()
        val sameBody = saved?.post?.let {
            it.category == category && it.title == draft.title.trim() && it.body == draft.body.trim()
        } == true
        val current = if (id != null && saved != null) ApiCall.call { api.post(id) } else null
        val beforeUpload = saved?.photoIdsBeforeUpload
        if (parts.isNotEmpty() && beforeUpload != null && current?.photos?.any { it.id !in beforeUpload } == true) {
            throw PostPhotosIncomplete(draft, needsReview = true)
        }

        fun requireSameAccount() {
            check(myId == owner) { "account changed during post save" }
        }
        currentCoroutineContext().ensureActive()
        requireSameAccount()
        val dto = when {
            current != null && sameBody -> current
            id != null -> ApiCall.call { api.editPost(id, body) }.also { _revision.update { it + 1 } }
            else -> try {
                ApiCall.call { api.writePost(body) }.also {
                    if (it.id <= 0) throw PostCreationUnconfirmed()
                    _revision.update { n -> n + 1 }
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (e is ApiException && e.httpStatus in 400..499 && e.httpStatus != 408 && myId == owner) throw e
                _revision.update { it + 1 }
                throw PostCreationUnconfirmed()
            }
        }

        val available = (current ?: dto).photos.mapTo(HashSet()) { it.id }
        var pending = draft.copy(
            editingId = dto.id.toString(),
            savedWrite = SavedPostWrite(dto.toPost(imageUrls), beforeUpload),
            removedPhotoIds = if (current == null) draft.removedPhotoIds else draft.removedPhotoIds intersect available,
        )
        val attachments = dto.photos.toMutableList()
        try {
            for (photoId in pending.removedPhotoIds) {
                requireSameAccount()
                ApiCall.callUnit { api.deletePostPhoto(dto.id, photoId) }
                pending = pending.copy(removedPhotoIds = pending.removedPhotoIds - photoId)
                attachments.removeAll { it.id == photoId }
                _revision.update { it + 1 }
            }
            if (parts.isNotEmpty()) {
                requireSameAccount()
                pending = pending.copy(savedWrite = SavedPostWrite(dto.toPost(imageUrls), attachments.map { it.id }.toSet()))
                attachments += ApiCall.call { api.addPostPhotos(dto.id, parts) }
                _revision.update { it + 1 }
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            throw PostPhotosIncomplete(pending)
        }
        return dto.copy(photos = attachments).toPost(imageUrls)
    }

    override suspend fun delete(postId: String) {
        ApiCall.callUnit { api.deletePost(postId.toLong()) }
        _revision.update { it + 1 }
    }
}

private val POST_PHOTO_TYPES = setOf("image/jpeg", "image/png", "image/webp")
private const val POST_PHOTO_MAX_BYTES = 10L * 1024 * 1024

private fun PostSummaryDto.toPost(myId: Long?): Post = Post(
    id = id.toString(),
    category = CommunityCategoryMap.fromServer(category),
    region = null,
    title = title,
    summary = "",
    body = "",
    author = author?.name.orEmpty(),
    postedAgo = createdAt.agoLabel(),
    commentCount = commentCount,
    photoCount = if (thumbnailUrl.isNullOrBlank()) 0 else 1,
    mine = myId != null && author?.id == myId,
    authorId = author?.id,
)

private fun PostDetailDto.toPost(imageUrls: ImageUrlResolver): Post = Post(
    id = id.toString(),
    category = CommunityCategoryMap.fromServer(category),
    region = null,
    title = title,
    summary = content.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty(),
    body = content,
    author = author?.name.orEmpty(),
    postedAgo = createdAt.agoLabel(),
    commentCount = commentCount,
    photoCount = photos.size,
    photoUrls = photos.mapNotNull { imageUrls.resolve(it.url) },
    photoAttachments = photos.filter { it.id > 0 }.map { PostAttachment(it.id, imageUrls.resolve(it.url)) },
    mine = mine,
    authorId = author?.id,
)

private fun CommentDto.toComment(postAuthorId: Long?, myId: Long?): Comment = Comment(
    id = id.toString(),
    author = author?.name.orEmpty(),
    text = content,
    byPostAuthor = postAuthorId != null && author?.id == postAuthorId,
    mine = myId != null && author?.id == myId,
    authorId = author?.id,
    edited = editedAt != null,
)
