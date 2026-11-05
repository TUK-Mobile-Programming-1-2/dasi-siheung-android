package com.dasisiheung.android.core.data.remote

import com.dasisiheung.android.core.data.activity.MyReview
import com.dasisiheung.android.core.data.activity.ReviewDraft
import com.dasisiheung.android.core.data.activity.ReviewRepository
import com.dasisiheung.android.core.data.auth.AuthRepository
import com.dasisiheung.android.core.data.auth.SessionState
import com.dasisiheung.android.core.data.community.Comment
import com.dasisiheung.android.core.data.community.CommunityRepository
import com.dasisiheung.android.core.data.community.FeedFilter
import com.dasisiheung.android.core.data.community.Post
import com.dasisiheung.android.core.data.community.PostCategory
import com.dasisiheung.android.core.data.community.PostDetail
import com.dasisiheung.android.core.data.community.PostDraft
import com.dasisiheung.android.core.data.community.PostPage
import com.dasisiheung.android.core.data.explore.Application
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

/*
 * 05 내 활동(후기)·04 커뮤니티 — 서버 연결 저장소.
 * 신청 내역과 찜한 공간은 03의 저장소를 같이 쓴다.
 */

// ───── 05 후기 ─────

class RemoteReviewRepository(
    private val api: DasiApi,
    private val auth: AuthRepository,
) : ReviewRepository {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val reviews = MutableStateFlow<List<MyReview>>(emptyList())
    override val myReviews: StateFlow<List<MyReview>> = reviews.asStateFlow()

    init {
        scope.launch {
            auth.session.collectLatest { s ->
                if (s is SessionState.LoggedIn) {
                    runCatching { reviews.value = ApiCall.call { api.myReviews(size = 100) }.content.map { it.toMyReview() } }
                } else {
                    reviews.value = emptyList()
                }
            }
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
        val review = dto.toMyReview(application)
        reviews.update { list -> listOf(review) + list.filterNot { it.id == review.id } }
        return review
    }

    override suspend fun delete(reviewId: String) {
        ApiCall.callUnit { api.deleteReview(reviewId.toLong()) }
        reviews.update { list -> list.filterNot { it.id == reviewId } }
    }

    /** 이용 전·후 활동 사진(서버: GET /applications/{id}/activity-photos)의 주소. */
    override suspend fun recordedPhotos(applicationId: String): List<String> =
        ApiCall.call { api.activityPhotos(applicationId.toLong()) }.map { it.url }
}

private fun ReviewDto.toMyReview(app: Application? = null): MyReview = MyReview(
    id = id.toString(),
    applicationId = applicationId.takeIf { it != 0L }?.toString() ?: app?.id.orEmpty(),
    spaceId = spaceId.takeIf { it != 0L }?.toString() ?: app?.spaceId.orEmpty(),
    spaceName = spaceTitle.ifBlank { app?.spaceName.orEmpty() },
    activity = activityType.toActivityType()?.label ?: app?.activitySummary?.substringBefore(" · ").orEmpty(),
    usedAt = startDate.toDate() ?: app?.start ?: LocalDate.now(),
    usedDays = if (startDate != null && endDate != null) durationDays() else app?.days ?: 1,
    rating = rating,
    text = content,
    photos = emptyList(),
    writtenAt = createdAt.toDateTime()?.toLocalDate() ?: LocalDate.now(),
)

// ───── 04 커뮤니티 ─────

/**
 * 앱의 동네생활 분류(거래·대여 / 네트워킹·공동 기획 / 상권 정보 / 견적 요청)와
 * 서버의 분류(공지 / 시흥 지역 소식 / 공간 활용 이야기 / 팀·협업 모집 / 질문)는 서로 다르다.
 * 팀이 한쪽으로 맞추기 전까지 가장 가까운 것끼리 이어 둔다. **이 표 하나만 바꾸면 된다.**
 */
internal object CommunityCategoryMap {
    private val toServer = mapOf(
        PostCategory.TRADE to "SPACE_STORY",
        PostCategory.NETWORKING to "RECRUIT",
        PostCategory.LOCAL_INFO to "LOCAL_NEWS",
        PostCategory.QUOTE to "QUESTION",
    )
    private val serverLabels = mapOf(
        "NOTICE" to "공지",
        "LOCAL_NEWS" to "시흥 지역 소식",
        "SPACE_STORY" to "공간 활용 이야기",
        "RECRUIT" to "팀·협업 모집",
        "QUESTION" to "질문",
    )

    fun toServer(category: PostCategory): String = toServer.getValue(category)

    /** 서버 분류 → 앱 분류. 공지는 앱에 대응하는 분류가 없어 '상권 정보'에 모은다. */
    fun fromServer(code: String): PostCategory = toServer.entries.firstOrNull { it.value == code }?.key ?: PostCategory.LOCAL_INFO

    /** 목록·상세에서 앱 분류 이름 대신 서버가 부르는 이름을 꼬리표로 보인다. */
    fun label(code: String): String? = serverLabels[code]
}

class RemoteCommunityRepository(
    private val api: DasiApi,
    private val auth: AuthRepository,
) : CommunityRepository {
    override val neighborhood = "시흥"

    private val _revision = MutableStateFlow(0)
    override val revision: StateFlow<Int> = _revision.asStateFlow()

    private val myId: Long? get() = (auth.session.value as? SessionState.LoggedIn)?.memberId

    /** 서버 글 목록은 분류와 검색어만 받는다. 동네·거래 방식 조건은 서버에 보내지 않는다. */
    override suspend fun feed(filter: FeedFilter, page: Int, pageSize: Int): PostPage {
        val res = ApiCall.call { api.posts(category = filter.category?.let(CommunityCategoryMap::toServer), page = page, size = pageSize) }
        return PostPage(res.content.map { it.toPost(myId) }, hasMore = res.hasNext)
    }

    override suspend fun post(id: String): PostDetail? {
        val detail = try {
            ApiCall.call { api.post(id.toLong()) }
        } catch (e: ApiException) {
            if (e.httpStatus == 404) return null else throw e
        }
        val comments = ApiCall.call { api.comments(id.toLong(), size = 100) }.content
        return PostDetail(detail.toPost(), comments.map { it.toComment(detail.author?.id, myId) })
    }

    override suspend fun addComment(postId: String, text: String): Comment {
        val dto = ApiCall.call { api.writeComment(postId.toLong(), CommentRequest(text.trim())) }
        _revision.update { it + 1 }
        val post = runCatching { ApiCall.call { api.post(postId.toLong()) } }.getOrNull()
        return dto.toComment(post?.author?.id, myId)
    }

    /** 서버 글은 분류·제목·내용만 담는다. 거래 방식·가격·사진·동네는 보내지 않는다. */
    override suspend fun submit(draft: PostDraft): Post {
        val category = checkNotNull(draft.category) { "category" }
        val body = PostRequest(CommunityCategoryMap.toServer(category), draft.title.trim(), draft.body.trim())
        val dto = draft.editingId?.let { id -> ApiCall.call { api.editPost(id.toLong(), body) } }
            ?: ApiCall.call { api.writePost(body) }
        _revision.update { it + 1 }
        return dto.toPost()
    }

    override suspend fun delete(postId: String) {
        ApiCall.callUnit { api.deletePost(postId.toLong()) }
        _revision.update { it + 1 }
    }
}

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
    tag = CommunityCategoryMap.label(category),
    mine = myId != null && author?.id == myId,
)

private fun PostDetailDto.toPost(): Post = Post(
    id = id.toString(),
    category = CommunityCategoryMap.fromServer(category),
    region = null,
    title = title,
    summary = content.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty(),
    body = content,
    author = author?.name.orEmpty(),
    postedAgo = createdAt.agoLabel(),
    commentCount = commentCount,
    tag = CommunityCategoryMap.label(category),
    mine = mine,
)

private fun CommentDto.toComment(postAuthorId: Long?, myId: Long?): Comment = Comment(
    id = id.toString(),
    author = author?.name.orEmpty(),
    text = content,
    byPostAuthor = postAuthorId != null && author?.id == postAuthorId,
    mine = myId != null && author?.id == myId,
)
