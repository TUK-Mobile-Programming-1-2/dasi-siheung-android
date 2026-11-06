package com.dasisiheung.android.feature.community

import androidx.lifecycle.SavedStateHandle
import com.dasisiheung.android.core.data.LoadState
import com.dasisiheung.android.core.data.community.FakeCommunityRepository
import com.dasisiheung.android.core.data.community.PostCategory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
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
}
