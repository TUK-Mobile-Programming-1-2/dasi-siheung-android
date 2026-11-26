package com.dasisiheung.android.feature.community

import androidx.lifecycle.SavedStateHandle
import com.dasisiheung.android.core.data.LoadState
import com.dasisiheung.android.core.data.community.Comment
import com.dasisiheung.android.core.data.community.CommentPage
import com.dasisiheung.android.core.data.community.CommunityRepository
import com.dasisiheung.android.core.data.community.FakeCommunityRepository
import com.dasisiheung.android.core.data.community.Post
import com.dasisiheung.android.core.data.community.PostCategory
import com.dasisiheung.android.core.data.community.PostDraft
import com.dasisiheung.android.core.data.community.PostCreationUnconfirmed
import com.dasisiheung.android.core.data.remote.ApiException
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CommunityViewModelsTest {
    private val dispatcher = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    @Test fun `분류를 고르면 그 글만 보인다`() = runTest(dispatcher) {
        val vm = FeedViewModel(FakeCommunityRepository(total = 6))
        advanceUntilIdle()
        assertEquals(6, vm.state.value.items.size)

        vm.selectCategory(PostCategory.SPACE_STORY)
        advanceUntilIdle()
        assertTrue(vm.state.value.items.all { it.category == PostCategory.SPACE_STORY })
        assertEquals(listOf("p3", "p4"), vm.state.value.items.map { it.id })

        // 글이 없는 분류는 빈 목록(오류가 아니다).
        vm.selectCategory(PostCategory.NOTICE)
        advanceUntilIdle()
        assertTrue(vm.state.value.first is LoadState.Loaded)
        assertTrue(vm.state.value.items.isEmpty())
    }

    @Test fun `검색어를 넣으면 제목이나 본문에 있는 글만 보이고 비우면 전체로 돌아간다`() = runTest(dispatcher) {
        val vm = FeedViewModel(FakeCommunityRepository(total = 6))
        advanceUntilIdle()
        val all = vm.state.value.items
        val word = all.first().title.take(2)

        vm.search("  $word  ")
        advanceUntilIdle()
        assertEquals(word, vm.filter.value.keyword) // 앞뒤 공백은 지운다
        assertTrue(vm.state.value.items.isNotEmpty())
        assertTrue(vm.state.value.items.all { it.title.contains(word, true) || it.body.contains(word, true) })

        vm.search("절대없는검색어zzz")
        advanceUntilIdle()
        assertTrue(vm.state.value.first is LoadState.Loaded)
        assertTrue(vm.state.value.items.isEmpty())

        vm.search("")
        advanceUntilIdle()
        assertEquals(all.size, vm.state.value.items.size)
    }

    @Test fun `목록 끝에 닿으면 다음 20개를 붙인다`() = runTest(dispatcher) {
        val vm = FeedViewModel(FakeCommunityRepository(total = 26))
        advanceUntilIdle()
        assertEquals(20, vm.state.value.items.size)
        assertTrue(vm.state.value.hasMore)
        vm.loadMore()
        advanceUntilIdle()
        assertEquals(26, vm.state.value.items.size)
        assertFalse(vm.state.value.hasMore)
    }

    @Test fun `필수 항목을 채워야 올릴 수 있고 실패해도 작성 내용이 남는다`() = runTest(dispatcher) {
        val repo = FakeCommunityRepository(total = 6).apply { failNextSubmit = true }
        val vm = WriteViewModel(SavedStateHandle(), repo)
        advanceUntilIdle()
        assertFalse(vm.draft.value.isComplete)

        vm.update { it.copy(title = "3단 원목 진열 매대 양도해요", body = "직접 가져가실 분을 찾아요.") }
        assertTrue(vm.draft.value.isComplete)

        var posted: String? = null
        vm.submit { posted = it }
        advanceUntilIdle()
        assertEquals(SubmitPhase.Failed, vm.phase.value)
        assertNull(posted)
        assertEquals("3단 원목 진열 매대 양도해요", vm.draft.value.title)

        vm.submit { posted = it }
        advanceUntilIdle()
        val id = checkNotNull(posted)
        val detail = checkNotNull(repo.post(id))
        assertTrue(detail.post.mine)
        assertEquals(PostCategory.LOCAL_NEWS, detail.post.category)
    }

    @Test fun `댓글을 달면 목록 끝에 내 댓글로 붙는다`() = runTest(dispatcher) {
        val repo = FakeCommunityRepository(total = 6)
        val vm = PostDetailViewModel(SavedStateHandle(mapOf(CommunityRoutes.ARG_ID to "p1")), repo)
        advanceUntilIdle()
        var cleared = false
        vm.sendComment("저도 참여하고 싶어요!") { cleared = true }
        advanceUntilIdle()
        val d = (vm.state.value as LoadState.Loaded).data
        assertTrue(cleared)
        assertEquals(3, d.post.commentCount)
        assertTrue(d.comments.last().mine)
    }

    @Test fun `수정할 원본을 읽을 수 없으면 저장하지 않고 다시 읽는다`() = runTest(dispatcher) {
        val base = FakeCommunityRepository(total = 1)
        var reads = 0
        var writes = 0
        val repo = object : CommunityRepository by base {
            override suspend fun postContent(id: String): Post? {
                if (++reads == 1) throw IOException("offline")
                return base.post(id)?.post
            }
            override suspend fun submit(draft: PostDraft): Post {
                writes++
                return base.submit(draft)
            }
        }
        val vm = WriteViewModel(SavedStateHandle(mapOf(CommunityRoutes.ARG_ID to "p1")), repo)
        advanceUntilIdle()
        assertEquals(LoadState.Failed, vm.editLoad.value)
        vm.update { it.copy(title = "임시 제목", body = "임시 본문") }
        vm.submit {}
        advanceUntilIdle()
        assertEquals(0, writes)

        vm.reloadOriginal()
        advanceUntilIdle()
        assertEquals(LoadState.Loaded(Unit), vm.editLoad.value)
        assertEquals(base.post("p1")?.post?.title, vm.draft.value.title)
    }

    @Test fun `등록 응답을 잃으면 다시 눌러도 새 글을 보내지 않는다`() = runTest(dispatcher) {
        var writes = 0
        val repo = object : CommunityRepository by FakeCommunityRepository() {
            override suspend fun submit(draft: PostDraft): Post {
                writes++
                throw PostCreationUnconfirmed()
            }
        }
        val vm = WriteViewModel(SavedStateHandle(), repo)
        vm.update { it.copy(title = "새 글", body = "본문") }
        vm.submit {}
        advanceUntilIdle()
        assertEquals(SubmitPhase.CreationUnconfirmed, vm.phase.value)
        vm.backToEditing()
        vm.submit {}
        advanceUntilIdle()
        assertEquals(1, writes)
        assertEquals("본문", vm.draft.value.body)
    }

    @Test fun `게시글 제출이 취소되면 작성 내용이 남고 완료 이벤트가 없다`() = runTest(dispatcher) {
        val repo = object : CommunityRepository by FakeCommunityRepository() {
            override suspend fun submit(draft: PostDraft): Post = withTimeout(50) { awaitCancellation() }
        }
        val vm = WriteViewModel(SavedStateHandle(), repo)
        vm.update { it.copy(title = "진열 매대 양도해요", body = "직접 가져가실 분을 찾아요.") }
        val draft = vm.draft.value
        var posted: String? = null

        vm.submit { posted = it }
        advanceUntilIdle()

        assertEquals(SubmitPhase.Editing, vm.phase.value)
        assertEquals(draft, vm.draft.value)
        assertNull(posted)
    }

    @Test fun `앞쪽 댓글이 지워져 페이지가 당겨져도 다음 페이지에서 빠지는 댓글이 없다`() = runTest(dispatcher) {
        val base = FakeCommunityRepository(total = 1)
        val all = (1..150).map { Comment("c$it", "작성자", "댓글 $it") }.toMutableList()
        val repo = object : CommunityRepository by base {
            override suspend fun post(id: String) = checkNotNull(base.post(id)).copy(comments = all.take(100), hasMoreComments = true)
            override suspend fun comments(post: Post, page: Int): CommentPage {
                val from = (page * 100).coerceAtMost(all.size)
                val to = ((page + 1) * 100).coerceAtMost(all.size)
                return CommentPage(all.subList(from, to).toList(), hasMore = to < all.size)
            }
        }
        val vm = PostDetailViewModel(SavedStateHandle(mapOf(CommunityRoutes.ARG_ID to "p1")), repo)
        advanceUntilIdle()
        all.removeAt(9) // 첫 페이지를 받은 뒤 c10이 지워진다: c101이 0페이지 끝으로 당겨진다
        vm.loadMoreComments()
        advanceUntilIdle()
        val ids = (vm.state.value as LoadState.Loaded).data.comments.map { it.id }
        assertTrue("c101" in ids)
        assertEquals((1..150).map { "c$it" }, ids) // c10은 이미 받아 둔 목록에 남는다
    }

    @Test fun `댓글의 다음 페이지가 실패하면 목록을 유지하고 같은 페이지를 다시 불러온다`() = runTest(dispatcher) {
        val base = FakeCommunityRepository(total = 1)
        val firstPage = (1..100).map { Comment("c$it", "작성자", "댓글 $it") }
        val lastComment = Comment("c101", "작성자", "댓글 101")
        val requestedPages = mutableListOf<Int>()
        val repo = object : CommunityRepository by base {
            override suspend fun post(id: String) = checkNotNull(base.post(id)).copy(
                comments = firstPage,
                hasMoreComments = true,
            )

            var pageCalls = 0
            override suspend fun comments(post: Post, page: Int): CommentPage {
                requestedPages += page
                if (page == 0) return CommentPage(firstPage, hasMore = true) // 이전 페이지 다시 읽기(겹쳐 받기)
                pageCalls++
                return when {
                    pageCalls == 1 -> throw IOException("offline")
                    page == 1 -> CommentPage(emptyList(), hasMore = true)
                    else -> CommentPage(listOf(firstPage.last(), lastComment), hasMore = false)
                }
            }
        }
        val vm = PostDetailViewModel(SavedStateHandle(mapOf(CommunityRoutes.ARG_ID to "p1")), repo)
        advanceUntilIdle()
        assertTrue((vm.state.value as LoadState.Loaded).data.hasMoreComments)
        assertTrue(requestedPages.isEmpty())

        vm.loadMoreComments()
        vm.loadMoreComments()
        assertEquals(CommentPageLoadState.Loading, vm.commentPageLoad.value)
        advanceUntilIdle()
        assertEquals(listOf(0, 1), requestedPages)
        assertEquals(CommentPageLoadState.Failed, vm.commentPageLoad.value)
        assertEquals(firstPage, (vm.state.value as LoadState.Loaded).data.comments)

        vm.loadMoreComments()
        advanceUntilIdle()
        assertEquals(CommentPageLoadState.Idle, vm.commentPageLoad.value)
        assertTrue((vm.state.value as LoadState.Loaded).data.hasMoreComments)

        vm.loadMoreComments()
        advanceUntilIdle()
        val detail = (vm.state.value as LoadState.Loaded).data
        assertEquals(listOf(0, 1, 0, 1, 1, 2), requestedPages)
        assertEquals(firstPage + lastComment, detail.comments)
        assertFalse(detail.hasMoreComments)
        vm.loadMoreComments()
        advanceUntilIdle()
        assertEquals(listOf(0, 1, 0, 1, 1, 2), requestedPages)

        vm.reload()
        advanceUntilIdle()
        assertEquals(firstPage, (vm.state.value as LoadState.Loaded).data.comments)
        assertTrue((vm.state.value as LoadState.Loaded).data.hasMoreComments)
    }

    @Test fun `새 댓글과 페이지를 함께 불러와도 중복되거나 누락되지 않는다`() = runTest(dispatcher) {
        val repo = FakeCommunityRepository(total = 1)
        repeat(99) { repo.addComment("p1", "댓글 $it") }
        val vm = PostDetailViewModel(SavedStateHandle(mapOf(CommunityRoutes.ARG_ID to "p1")), repo)
        advanceUntilIdle()
        assertEquals(100, (vm.state.value as LoadState.Loaded).data.comments.size)

        var sent = false
        vm.sendComment("새 댓글") { sent = true }
        vm.loadMoreComments()
        advanceUntilIdle()

        val detail = (vm.state.value as LoadState.Loaded).data
        val firstPage = checkNotNull(repo.post("p1"))
        val lastPage = repo.comments(firstPage.post, page = 1)
        assertTrue(sent)
        assertEquals(102, detail.post.commentCount)
        assertEquals(firstPage.comments + lastPage.items, detail.comments)
        assertEquals("새 댓글", detail.comments.last().text)
        assertFalse(detail.hasMoreComments)

        val otherComment = repo.addComment("p1", "다른 화면에서 쓴 댓글")
        advanceUntilIdle()
        val refreshed = (vm.state.value as LoadState.Loaded).data
        assertEquals(103, refreshed.post.commentCount)
        assertEquals(detail.comments + otherComment, refreshed.comments)
    }

    @Test fun `내 글을 지우면 피드에서 빠진다`() = runTest(dispatcher) {
        val repo = FakeCommunityRepository(total = 6)
        val feed = FeedViewModel(repo)
        val vm = PostDetailViewModel(SavedStateHandle(mapOf(CommunityRoutes.ARG_ID to "p3")), repo)
        advanceUntilIdle()
        var deleted = false
        vm.delete { deleted = true }
        advanceUntilIdle()
        assertTrue(deleted)
        assertFalse(feed.state.value.items.any { it.id == "p3" })
    }

    @Test fun `댓글을 수정하면 수정된 내용과 수정 표시로 바뀐다`() = runTest(dispatcher) {
        val repo = FakeCommunityRepository(total = 6)
        val vm = PostDetailViewModel(SavedStateHandle(mapOf(CommunityRoutes.ARG_ID to "p1")), repo)
        advanceUntilIdle()
        vm.sendComment("처음 적은 댓글") {}
        advanceUntilIdle()
        val targetId = (vm.state.value as LoadState.Loaded).data.comments.last().id

        var done = false
        vm.editComment(targetId, "  고친 댓글 내용  ") { done = true }
        advanceUntilIdle()
        assertTrue(done)
        val updated = (vm.state.value as LoadState.Loaded).data.comments.first { it.id == targetId }
        assertEquals("고친 댓글 내용", updated.text)
        assertTrue(updated.edited)
    }

    @Test fun `댓글 수정에 실패하면 서버 오류 문구를 띄우고 기존 댓글을 유지한다`() = runTest(dispatcher) {
        val base = FakeCommunityRepository(total = 6)
        val repo = object : CommunityRepository by base {
            override suspend fun editComment(commentId: String, text: String) =
                throw ApiException(403, "FORBIDDEN", "작성자만 댓글을 수정할 수 있어요.")
        }
        val vm = PostDetailViewModel(SavedStateHandle(mapOf(CommunityRoutes.ARG_ID to "p1")), repo)
        advanceUntilIdle()
        val before = (vm.state.value as LoadState.Loaded).data.comments.first()

        var done = false
        vm.editComment(before.id, "바꿀 내용") { done = true }
        advanceUntilIdle()
        assertFalse(done)
        assertEquals("작성자만 댓글을 수정할 수 있어요.", vm.message.value)
        assertEquals(before.text, (vm.state.value as LoadState.Loaded).data.comments.first().text)
    }

    @Test fun `삭제 때문에 이전 페이지가 이미 마지막이 되면 다음 페이지를 요청하지 않는다`() = runTest(dispatcher) {
        val base = FakeCommunityRepository(total = 1)
        val all = (1..101).map { Comment("c$it", "작성자", "댓글 $it") }.toMutableList()
        val requested = mutableListOf<Int>()
        val repo = object : CommunityRepository by base {
            override suspend fun post(id: String) = checkNotNull(base.post(id)).copy(comments = all.take(100), hasMoreComments = true)
            override suspend fun comments(post: Post, page: Int): CommentPage {
                requested += page
                val from = (page * 100).coerceAtMost(all.size)
                val to = ((page + 1) * 100).coerceAtMost(all.size)
                return CommentPage(all.subList(from, to).toList(), hasMore = to < all.size)
            }
        }
        val vm = PostDetailViewModel(SavedStateHandle(mapOf(CommunityRoutes.ARG_ID to "p1")), repo)
        advanceUntilIdle()
        all.removeAt(0) // 이제 총 100건: 0페이지(c2..c101) 자체가 hasMore=false
        vm.loadMoreComments()
        advanceUntilIdle()
        val detail = (vm.state.value as LoadState.Loaded).data
        assertEquals(listOf(0), requested)
        assertFalse(detail.hasMoreComments)
        assertTrue("c101" in detail.comments.map { it.id })
    }

    @Test fun `게시글 삭제 실패 시 완료 콜백을 부르지 않고 오류 메시지를 남긴다`() = runTest(dispatcher) {
        val base = FakeCommunityRepository(total = 6)
        var failure: Throwable = ApiException(403, "FORBIDDEN", "작성자만 게시글을 삭제할 수 있어요.")
        val repo = object : CommunityRepository by base {
            override suspend fun delete(postId: String) = throw failure
        }
        val vm = PostDetailViewModel(SavedStateHandle(mapOf(CommunityRoutes.ARG_ID to "p3")), repo)
        advanceUntilIdle()

        var deleted = false
        vm.delete { deleted = true }
        advanceUntilIdle()
        assertFalse(deleted)
        assertFalse(vm.deleting.value)
        assertEquals("작성자만 게시글을 삭제할 수 있어요.", vm.message.value)
        vm.consumeMessage()

        failure = IOException("offline")
        vm.delete { deleted = true }
        advanceUntilIdle()
        assertFalse(deleted)
        assertFalse(vm.deleting.value)
        assertTrue(vm.message.value!!.contains("삭제"))
    }
}
