package com.dasisiheung.android.core.data.community

import com.dasisiheung.android.core.data.explore.Region
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/*
 * FAKE: 04 커뮤니티 모의 저장소. 문구와 데이터는 Figma 시안 예시다.
 * 서버 계약이 확정되면 같은 인터페이스의 실제 구현으로 바꾼다(DI 바인딩만 교체).
 */

private const val FAKE_LATENCY = 400L

/** 지금 로그인한 창작자 이름(02 공통 FakeAccountRepository와 같은 값). */
const val FAKE_MY_NICKNAME = "시흥 창작자 홍길동"

/** Figma 시안(COMM-01·02)에 나온 게시글. */
val FakePosts: List<Post> = listOf(
    Post(
        id = "p1", category = PostCategory.LOCAL_NEWS, region = Region.BAEGOT,
        title = "이번 주말 아브뉴프랑에서 도예 마켓 열려요!",
        summary = "시흥 청년 창작자 6팀이 모여 수공예 그릇과 소품을 전시해요.",
        body = "빈 상가를 빌려 3일간 팝업 전시·판매를 열어요. 도예와 목공 소품을 구경하고 토요일 오후엔 물레 시연도 볼 수 있어요.",
        author = "도예가", postedAgo = "2시간 전", commentCount = 2, photoCount = 1,
        emoji = "🏺", placeholder = 0xFFF7D9C2 to 0xFFE7A47C,
    ),
    Post(
        id = "p2", category = PostCategory.QUESTION, region = Region.JEONGWANG, tag = "공간 구함",
        title = "원데이 가죽공예 클래스 할 10평 공간 구해요",
        summary = "토요일 오후 4시간 정도 테이블 있는 빈 상가를 찾고 있어요.",
        body = "토요일 오후 4시간 정도 테이블 있는 빈 상가를 찾고 있어요. 8명 정도 앉을 수 있으면 좋겠어요.",
        author = "레더빌", postedAgo = "어제", commentCount = 0,
    ),
    Post(
        id = "p3", category = PostCategory.SPACE_STORY, region = Region.JEONGWANG,
        title = "3단 원목 진열 매대 양도해요",
        summary = "35,000원 · 직접 협의 · 카페를 정리하면서 내놓아요.",
        body = "카페를 정리하면서 진열 매대를 내놓아요. 직접 가져가실 분을 찾아요. 35,000원이고 가격은 협의할 수 있어요.",
        author = "카페지기", postedAgo = "3시간 전", commentCount = 3, photoCount = 1,
        emoji = "📦", placeholder = 0xFFF3E3B5 to 0xFFD6B25C,
    ),
    Post(
        id = "p4", category = PostCategory.SPACE_STORY, region = Region.BAEGOT,
        title = "LED 레일등 세트(6구) 주말 대여해요",
        summary = "1일 20,000원 또는 직접 협의 · 직접 수령",
        body = "전시용 LED 레일등 6구 세트를 주말에 빌려 드려요. 1일 20,000원이고 직접 협의도 할 수 있어요. 직접 가지러 오셔야 해요.",
        author = "조명공방", postedAgo = "5시간 전", commentCount = 1, photoCount = 1,
        emoji = "💡", placeholder = 0xFFE6DAF3 to 0xFFAE93D6,
    ),
    Post(
        id = "p5", category = PostCategory.QUESTION, region = Region.GEOBUKSEOM,
        title = "팝업 행사용 접이식 테이블 빌려요",
        summary = "가격 직접 협의 · 2일 정도 필요해요.",
        body = "팝업 행사에 쓸 접이식 테이블 2개를 빌리고 싶어요. 2일 정도 필요하고 가격은 직접 협의해요.",
        author = "오이도마켓", postedAgo = "어제", commentCount = 0,
    ),
    Post(
        id = "p6", category = PostCategory.QUESTION, region = Region.BAEGOT,
        title = "10평 매장 간판·조명 시공 견적 받아요",
        summary = "11월 첫째 주까지 설치 가능한 업체를 찾아요.",
        body = "10평 매장의 간판과 조명 시공 견적을 받아요. 11월 첫째 주까지 설치 가능한 업체를 찾아요.",
        author = "디저트랩", postedAgo = "1일 전", commentCount = 4,
    ),
    Post(
        id = "p7", category = PostCategory.NOTICE, region = Region.BAEGOT,
        title = "다시, 시흥 이용 안내",
        summary = "빈 상가를 단기로 빌려 쓰는 방법을 안내해요.",
        body = "신청 → 제공자 승인 → 이용 → 후기 순서로 진행돼요. 가격은 채팅에서 협의할 수 있어요.",
        author = "운영팀", postedAgo = "3일 전", commentCount = 0,
    ),
    Post(
        id = "p8", category = PostCategory.RECRUIT, region = Region.JEONGWANG,
        title = "연말 공동 팝업 같이 하실 분 모집해요",
        summary = "공예·디저트 셀러 3팀을 찾고 있어요.",
        body = "12월 둘째 주 공동 팝업을 준비하고 있어요. 공예·디저트 셀러 3팀을 찾고 있어요.",
        author = "팝업러", postedAgo = "2일 전", commentCount = 1,
    ),
)

/** p1 글의 댓글(COMM-02 커뮤니티 글 상세). */
val FakeComments: Map<String, List<Comment>> = mapOf(
    "p1" to listOf(
        Comment("c1", "시흥주민", "주말에 들러볼게요. 응원해요!"),
        Comment("c2", "도예가", "감사해요! 토요일 오후에 오시면 시연도 볼 수 있어요.", byPostAuthor = true),
    ),
)

class FakeCommunityRepository(
    /** 피드 지연 로딩을 보여 주려고 시안 글을 반복해 이만큼 늘린다. */
    total: Int = 26,
) : CommunityRepository {
    override val neighborhood = "배곧동"

    private val _revision = MutableStateFlow(0)
    override val revision: StateFlow<Int> = _revision.asStateFlow()

    private val posts = MutableStateFlow(
        (0 until total).map { i ->
            val seed = FakePosts[i % FakePosts.size]
            if (i < FakePosts.size) seed else seed.copy(id = "${seed.id}-$i")
        },
    )
    private val comments = MutableStateFlow(FakeComments)
    private var seq = 1

    /** 다음 [submit]을 실패시킨다(POST 게시글 등록 실패 화면 확인용). */
    var failNextSubmit = false

    override suspend fun feed(filter: FeedFilter, page: Int, pageSize: Int): PostPage {
        delay(FAKE_LATENCY)
        val matched = posts.value.filter { p ->
            (filter.category == null || p.category == filter.category) &&
                (filter.region == null || p.region == filter.region) &&
                (filter.keyword.isBlank() || p.title.contains(filter.keyword.trim(), ignoreCase = true) || p.body.contains(filter.keyword.trim(), ignoreCase = true))
        }
        val from = page * pageSize
        return PostPage(matched.drop(from).take(pageSize), hasMore = matched.size > from + pageSize)
    }

    override suspend fun post(id: String): PostDetail? {
        delay(FAKE_LATENCY)
        val p = posts.value.firstOrNull { it.id == id } ?: return null
        val first = commentPage(id, 0)
        return PostDetail(p, first.items, hasMoreComments = first.hasMore)
    }

    override suspend fun comments(post: Post, page: Int): CommentPage {
        delay(FAKE_LATENCY)
        return commentPage(post.id, page)
    }

    private fun commentPage(postId: String, page: Int): CommentPage {
        val rows = comments.value[baseId(postId)].orEmpty()
        val from = page * CommunityRepository.COMMENT_PAGE_SIZE
        val items = rows.drop(from).take(CommunityRepository.COMMENT_PAGE_SIZE)
        return CommentPage(items, hasMore = from + items.size < rows.size)
    }

    override suspend fun addComment(postId: String, text: String): Comment {
        delay(FAKE_LATENCY)
        val c = Comment("new${seq++}", FAKE_MY_NICKNAME, text, byPostAuthor = posts.value.firstOrNull { it.id == postId }?.mine == true, mine = true)
        comments.update { it + (baseId(postId) to it[baseId(postId)].orEmpty() + c) }
        posts.update { list -> list.map { if (it.id == postId) it.copy(commentCount = it.commentCount + 1) else it } }
        _revision.update { it + 1 }
        return c
    }

    override suspend fun submit(draft: PostDraft): Post {
        delay(FAKE_LATENCY * 3)
        if (failNextSubmit) {
            failNextSubmit = false
            error("network")
        }
        val category = checkNotNull(draft.category) { "category" }
        val old = draft.editingId?.let { id -> posts.value.firstOrNull { it.id == id } }
        val post = Post(
            id = old?.id ?: "mine${seq++}",
            category = category,
            region = old?.region ?: Region.BAEGOT,
            title = draft.title.trim(),
            summary = draft.body.trim().lineSequence().first(),
            body = draft.body.trim(),
            author = FAKE_MY_NICKNAME,
            postedAgo = old?.postedAgo ?: "방금",
            commentCount = old?.commentCount ?: 0,
            photoCount = draft.photoCount,
            photoAttachments = draft.existingPhotos,
            placeholder = if (draft.photos.isNotEmpty()) 0xFFF3E3B5 to 0xFFD6B25C else null,
            emoji = if (draft.photos.isNotEmpty()) "📷" else null,
            mine = true,
        )
        posts.update { list -> if (old != null) list.map { if (it.id == old.id) post else it } else listOf(post) + list }
        _revision.update { it + 1 }
        return post
    }

    override suspend fun editComment(commentId: String, text: String): Comment {
        delay(FAKE_LATENCY)
        return Comment(commentId, FAKE_MY_NICKNAME, text, mine = true, edited = true)
    }

    override suspend fun delete(postId: String) {
        delay(FAKE_LATENCY)
        posts.update { list -> list.filterNot { it.id == postId } }
        _revision.update { it + 1 }
    }

    /** 반복해 늘린 글(p1-6 등)은 원래 글의 댓글을 같이 쓴다. */
    private fun baseId(id: String) = id.substringBefore('-')
}
