package com.dasisiheung.android.core.data.community

import kotlinx.coroutines.flow.StateFlow

/*
 * 04 커뮤니티 저장소 계약. 서버 API가 정해지면 같은 인터페이스로 실제 구현을 만들고 DI 바인딩만 바꾼다.
 */

/** 동네생활 피드·글 상세·댓글·글쓰기·수정·삭제. */
interface CommunityRepository {
    /** 피드 헤더의 내 동네 이름(예: 배곧동). */
    val neighborhood: String

    /** 글·댓글이 바뀔 때마다 1씩 오른다. 피드가 보고 있다가 다시 불러온다(글 등록·삭제 뒤 돌아왔을 때). */
    val revision: StateFlow<Int>

    /** [page]는 0부터. 한 번에 [pageSize]개(정의서: 20개). */
    suspend fun feed(filter: FeedFilter, page: Int, pageSize: Int = PAGE_SIZE): PostPage
    suspend fun post(id: String): PostDetail?
    suspend fun postContent(id: String): Post? = post(id)?.post
    /** [page]는 0부터. 글 상세에 첫 페이지가 포함된다. */
    suspend fun comments(post: Post, page: Int): CommentPage {
        val detail = if (page == 0) post(post.id) else null
        return CommentPage(detail?.comments.orEmpty(), hasMore = detail?.hasMoreComments == true)
    }
    /** 댓글 등록. 등록한 댓글을 돌려준다. */
    suspend fun addComment(postId: String, text: String): Comment
    /** 내 댓글 수정. 고친 댓글을 돌려준다(남의 댓글이면 서버가 403으로 거절한다). */
    suspend fun editComment(commentId: String, text: String): Comment
    /** 새 글 등록 또는 [PostDraft.editingId] 글 수정. 실패하면 예외를 던지고 작성 내용은 화면에 그대로 남는다. */
    suspend fun submit(draft: PostDraft): Post
    suspend fun delete(postId: String)

    companion object {
        const val PAGE_SIZE = 20
        const val COMMENT_PAGE_SIZE = 100
    }
}
