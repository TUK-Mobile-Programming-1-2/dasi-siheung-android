package com.dasisiheung.android.core.data.community

import com.dasisiheung.android.core.data.explore.Region

/*
 * 04 커뮤니티(동네생활) 데이터 모델. 분류는 서버(GET /api/v1/options > postCategories)가 정한 5개를 그대로 쓴다.
 */

/** 동네생활 분류 5개(서버 코드와 이름이 같다). 피드 칩·글쓰기 분류에 같이 쓴다. */
enum class PostCategory(val label: String) {
    NOTICE("공지"),
    LOCAL_NEWS("시흥 지역 소식"),
    SPACE_STORY("공간 활용 이야기"),
    RECRUIT("팀·협업 모집"),
    QUESTION("질문"),
}

/**
 * 게시글 하나.
 * - [tag]는 분류 밖의 짧은 꼬리표(예: '공간 구함')다. 없으면 분류 이름을 쓴다.
 * - [summary]는 목록에 한 줄로 보이는 요약, [body]는 상세 본문이다.
 * - [emoji]·[placeholder]는 사진이 없을 때 쓰는 자리 그림·색이다(실제 앱은 첨부 사진을 Coil로 불러온다).
 */
data class Post(
    val id: String,
    val category: PostCategory,
    /** 서버에는 글의 동네 정보가 없어 null일 수 있다. */
    val region: Region?,
    val title: String,
    val summary: String,
    val body: String,
    val author: String,
    val postedAgo: String,
    val commentCount: Int,
    val tag: String? = null,
    val photoCount: Int = 0,
    /** 서버에 올라간 사진 주소(상세에서만 채워진다). */
    val photoUrls: List<String> = emptyList(),
    val emoji: String? = null,
    val placeholder: Pair<Long, Long>? = null,
    /** 내가 쓴 글이면 ⋯ 메뉴가 신고 대신 수정·삭제(POST 내 게시글 메뉴)다. */
    val mine: Boolean = false,
    /** 글쓴이 회원 번호. 차단한 사용자의 글을 걸러 낼 때 쓴다(서버가 안 주면 null). */
    val authorId: Long? = null,
    val photoAttachments: List<PostAttachment> = emptyList(),
) {
    /** 분류 피드·상세의 두 번째 꼬리표: 꼬리표 → 분류 이름 순. */
    val subLabel: String get() = tag ?: category.label
}

/** 댓글 하나. [byPostAuthor]면 이름 옆에 '작성자' 꼬리표, [mine]이면 방금 단 내 댓글(주황 면 강조). */
data class Comment(
    val id: String,
    val author: String,
    val text: String,
    val byPostAuthor: Boolean = false,
    val mine: Boolean = false,
    /** 댓글 쓴 회원 번호(차단 거르기·신고 대상). */
    val authorId: Long? = null,
    /** 고친 적이 있으면 "(수정됨)"을 붙인다. */
    val edited: Boolean = false,
)

/** 글 상세(COMM-02): 글 + 첫 댓글 페이지. */
data class PostDetail(val post: Post, val comments: List<Comment>, val hasMoreComments: Boolean = false)

/** 댓글 한 페이지. [hasMore]는 차단한 댓글을 제외하기 전 서버 페이지 기준이다. */
data class CommentPage(val items: List<Comment>, val hasMore: Boolean)

/** 피드 한 페이지. 정의서 로딩 정책: 20개씩, 끝에서 3개 남으면 다음 페이지. */
data class PostPage(val items: List<Post>, val hasMore: Boolean)

/** 피드 조건. [category]가 null이면 '전체'. */
data class FeedFilter(
    val category: PostCategory? = null,
    val region: Region? = null,
    /** 제목·본문 검색어(서버 기준 최대 50자). 비어 있으면 검색하지 않는다. */
    val keyword: String = "",
)

data class PostAttachment(val id: Long, val url: String?)

data class SavedPostWrite(
    val post: Post,
    val photoIdsBeforeUpload: Set<Long>? = null,
)

class PostCreationUnconfirmed : Exception()
class PostPhotosIncomplete(val draft: PostDraft, val needsReview: Boolean = false) : Exception()

/** 글쓰기(COMM-03) 입력값. 수정할 때는 [editingId]에 원래 글 번호가 있다. */
data class PostDraft(
    val category: PostCategory? = PostCategory.LOCAL_NEWS,
    val title: String = "",
    val body: String = "",
    val photos: List<String> = emptyList(),
    val editingId: String? = null,
    val existingPhotos: List<PostAttachment> = emptyList(),
    val removedPhotoIds: Set<Long> = emptySet(),
    val savedWrite: SavedPostWrite? = null,
) {
    val photoCount: Int get() = existingPhotos.size + photos.size
    /** 필수 항목: 분류, 제목 2자 이상, 내용. */
    val isComplete: Boolean get() = category != null && title.trim().length >= TITLE_MIN && body.isNotBlank()
    val isEmpty: Boolean get() = title.isBlank() && body.isBlank() && photoCount == 0 && removedPhotoIds.isEmpty()

    companion object {
        const val TITLE_MIN = 2
        /** 서버 기준(openapi3.yaml): 제목 최대 100자, 본문 최대 5000자. */
        const val TITLE_MAX = 100
        const val BODY_MAX = 5_000
        const val PHOTO_MAX = 5
    }
}
