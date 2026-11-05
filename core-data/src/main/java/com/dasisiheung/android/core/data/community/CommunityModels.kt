package com.dasisiheung.android.core.data.community

import com.dasisiheung.android.core.data.explore.Region

/*
 * 04 커뮤니티(동네생활) 데이터 모델. 정의서 「계정·정책 규칙」의 확정 값을 그대로 쓴다.
 * - 동네생활 분류: 거래·대여(양도·대여·구함), 네트워킹·공동 기획, 상권 정보, 견적 요청
 * - 생활권 4곳: 정왕·거북섬·배곧·오이도(03 탐색과 같은 [Region])
 */

/** 동네생활 분류 4개. 피드 칩·글쓰기 분류에 같이 쓴다. */
enum class PostCategory(val label: String) {
    TRADE("거래·대여"),
    NETWORKING("네트워킹·공동 기획"),
    LOCAL_INFO("상권 정보"),
    QUOTE("견적 요청"),
}

/** 거래·대여 글의 거래 방식. */
enum class TradeType(val label: String) { GIVE("양도"), RENT("대여"), WANT("구함") }

/**
 * 게시글 하나.
 * - [tradeType]은 거래·대여 글에만 있다.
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
    val tradeType: TradeType? = null,
    val tag: String? = null,
    val price: Int? = null,
    val photoCount: Int = 0,
    val emoji: String? = null,
    val placeholder: Pair<Long, Long>? = null,
    /** 내가 쓴 글이면 ⋯ 메뉴가 신고 대신 수정·삭제(POST 내 게시글 메뉴)다. */
    val mine: Boolean = false,
) {
    /** 분류 피드·상세의 두 번째 꼬리표: 거래 방식 → 꼬리표 → 분류 이름 순. */
    val subLabel: String get() = tradeType?.label ?: tag ?: category.label
}

/** 댓글 하나. [byPostAuthor]면 이름 옆에 '작성자' 꼬리표, [mine]이면 방금 단 내 댓글(주황 면 강조). */
data class Comment(
    val id: String,
    val author: String,
    val text: String,
    val byPostAuthor: Boolean = false,
    val mine: Boolean = false,
)

/** 글 상세(COMM-02): 글 + 댓글. */
data class PostDetail(val post: Post, val comments: List<Comment>)

/** 피드 한 페이지. 정의서 로딩 정책: 20개씩, 끝에서 3개 남으면 다음 페이지. */
data class PostPage(val items: List<Post>, val hasMore: Boolean)

/** 피드 조건. [category]가 null이면 '전체', [tradeType]은 거래·대여 안의 하위 필터. */
data class FeedFilter(
    val category: PostCategory? = null,
    val tradeType: TradeType? = null,
    val region: Region? = null,
)

/** 글쓰기(COMM-03) 입력값. 수정할 때는 [editingId]에 원래 글 번호가 있다. */
data class PostDraft(
    val category: PostCategory? = PostCategory.TRADE,
    val title: String = "",
    val body: String = "",
    val tradeType: TradeType = TradeType.GIVE,
    /** 숫자만. 비워 두면 '직접 협의'. */
    val price: String = "",
    val photos: List<String> = emptyList(),
    val editingId: String? = null,
) {
    /** 필수 항목: 분류, 제목 2자 이상, 내용. */
    val isComplete: Boolean get() = category != null && title.trim().length >= TITLE_MIN && body.isNotBlank()
    val isEmpty: Boolean get() = title.isBlank() && body.isBlank() && price.isBlank() && photos.isEmpty()

    companion object {
        const val TITLE_MIN = 2
        const val TITLE_MAX = 50
        const val BODY_MAX = 2_000
        const val PHOTO_MAX = 5
    }
}
