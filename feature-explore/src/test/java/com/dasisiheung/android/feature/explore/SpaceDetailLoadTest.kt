package com.dasisiheung.android.feature.explore

import androidx.lifecycle.SavedStateHandle
import com.dasisiheung.android.core.data.LoadState
import com.dasisiheung.android.core.data.explore.ActivityType
import com.dasisiheung.android.core.data.explore.FakeApplicationRepository
import com.dasisiheung.android.core.data.explore.FakeSpaceRepository
import com.dasisiheung.android.core.data.explore.Review
import com.dasisiheung.android.core.data.explore.ReviewSort
import com.dasisiheung.android.core.data.explore.ReviewSummary
import com.dasisiheung.android.core.data.explore.Space
import com.dasisiheung.android.core.data.explore.SpaceRepository
import com.dasisiheung.android.core.data.remote.ApiException
import java.io.IOException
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

/** COM-404: 없는 공간은 없는 페이지로, 일시 실패는 '다시 시도'로 갈라 보여 준다. */
@OptIn(ExperimentalCoroutinesApi::class)
class SpaceDetailLoadTest {
    private val dispatcher = StandardTestDispatcher()
    @Before fun before() = Dispatchers.setMain(dispatcher)
    @After fun after() = Dispatchers.resetMain()

    /** 처음 [failures]번은 네트워크 오류, 그 뒤로는 실제 가짜 저장소에 맡긴다. */
    private class FlakySpaces(var failures: Int, private val real: SpaceRepository = FakeSpaceRepository()) : SpaceRepository by real {
        override suspend fun space(id: String): Space? {
            if (failures > 0) { failures--; throw IOException("offline") }
            return real.space(id)
        }
    }

    private fun vm(id: String, spaces: SpaceRepository) =
        SpaceDetailViewModel(SavedStateHandle(mapOf(ExploreRoutes.ARG_ID to id)), spaces, FakeApplicationRepository(), SearchConditions())

    @Test fun missingSpaceIsNotFoundAndRetryIsNotOffered() = runTest(dispatcher) {
        val vm = vm("no-such-space", FlakySpaces(failures = 0))
        advanceUntilIdle()
        assertEquals(LoadState.Failed, vm.space.value)
        assertTrue(vm.notFound.value)
    }

    @Test fun networkFailureIsRetryableAndRetryLoadsTheSpace() = runTest(dispatcher) {
        val vm = vm("s1", FlakySpaces(failures = 1))
        advanceUntilIdle()
        assertEquals(LoadState.Failed, vm.space.value)
        assertFalse(vm.notFound.value)

        vm.retry()
        advanceUntilIdle()
        assertEquals("s1", (vm.space.value as LoadState.Loaded).data.id)
        assertFalse(vm.notFound.value)
    }

    @Test fun retryWhileLoadedDoesNothing() = runTest(dispatcher) {
        val spaces = FlakySpaces(failures = 0)
        val vm = vm("s1", spaces)
        advanceUntilIdle()
        val loaded = vm.space.value
        spaces.failures = 1
        vm.retry()
        advanceUntilIdle()
        assertEquals(loaded, vm.space.value)
    }

    @Test fun `찜 추가와 해제 성공 시 상태와 토스트가 기대대로 동작한다`() = runTest(dispatcher) {
        val spaces = FakeSpaceRepository()
        // s3는 초기 찜 목록에 없다.
        val vm = vm("s3", spaces)
        advanceUntilIdle()
        assertFalse("s3" in vm.favorites.value)

        vm.toggleFavorite()
        advanceUntilIdle()
        assertTrue("s3" in vm.favorites.value)
        assertEquals("찜한 공간에 추가했어요", vm.message.value)
        assertFalse(vm.messageIsError.value)
        vm.consumeMessage()

        vm.toggleFavorite()
        advanceUntilIdle()
        assertFalse("s3" in vm.favorites.value)
        assertNull(vm.message.value)
    }

    @Test fun `찜 추가 또는 해제 실패 시 이전 상태를 유지하고 오류 토스트를 띄운다`() = runTest(dispatcher) {
        val real = FakeSpaceRepository()
        var failure: Throwable? = null
        var returnUnchanged = false
        val spaces = object : SpaceRepository by real {
            override suspend fun toggleFavorite(spaceId: String): Boolean {
                failure?.let { throw it }
                if (returnUnchanged) return spaceId in real.favorites.value
                return real.toggleFavorite(spaceId)
            }
        }
        // s1은 이미 찜한 상태, s3는 미찜 상태.
        val vmSaved = vm("s1", spaces)
        val vmUnsaved = vm("s3", spaces)
        advanceUntilIdle()

        // 1) 해제 실패(ApiException): 상태 유지 + 서버 오류 토스트(추가 성공 토스트 금지)
        failure = ApiException(500, "ERR", "서버에서 찜을 해제하지 못했어요.")
        vmSaved.toggleFavorite()
        advanceUntilIdle()
        assertTrue("s1" in vmSaved.favorites.value)
        assertTrue(vmSaved.messageIsError.value)
        assertEquals("서버에서 찜을 해제하지 못했어요.", vmSaved.message.value)
        vmSaved.consumeMessage()

        // 2) 해제 실패(IOException): 상태 유지 + 기본 오류 토스트
        failure = IOException("offline")
        vmSaved.toggleFavorite()
        advanceUntilIdle()
        assertTrue("s1" in vmSaved.favorites.value)
        assertTrue(vmSaved.messageIsError.value)
        assertTrue(vmSaved.message.value!!.contains("해제"))
        vmSaved.consumeMessage()

        // 3) 저장소가 예외 없이 이전 상태(true)를 그대로 돌려준 해제 실패: 추가 토스트가 아니라 오류 토스트
        failure = null
        returnUnchanged = true
        vmSaved.toggleFavorite()
        advanceUntilIdle()
        assertTrue("s1" in vmSaved.favorites.value)
        assertTrue(vmSaved.messageIsError.value)
        assertTrue(vmSaved.message.value!!.contains("해제"))
        vmSaved.consumeMessage()

        // 4) 추가 실패(IOException): 미찜 유지 + 오류 토스트
        returnUnchanged = false
        failure = IOException("offline")
        vmUnsaved.toggleFavorite()
        advanceUntilIdle()
        assertFalse("s3" in vmUnsaved.favorites.value)
        assertTrue(vmUnsaved.messageIsError.value)
        assertTrue(vmUnsaved.message.value!!.contains("추가"))
    }

    @Test fun `홈과 탐색 목록에서도 찜 토글 실패 시 오류 콜백을 부른다`() = runTest(dispatcher) {
        val real = FakeSpaceRepository()
        val spaces = object : SpaceRepository by real {
            override suspend fun toggleFavorite(spaceId: String): Boolean {
                throw IOException("offline")
            }
        }
        val home = HomeViewModel(spaces, SearchConditions())
        val list = ExploreListViewModel(spaces, SearchConditions())
        advanceUntilIdle()

        var homeAdded = false
        var homeError: String? = null
        home.toggleFavorite("s1", onAdded = { homeAdded = true }, onError = { homeError = it })
        var listAdded = false
        var listError: String? = null
        list.toggleFavorite("s1", onAdded = { listAdded = true }, onError = { listError = it })
        advanceUntilIdle()

        assertFalse(homeAdded)
        assertTrue(homeError?.contains("해제") == true)
        assertFalse(listAdded)
        assertTrue(listError?.contains("해제") == true)
        assertTrue("s1" in spaces.favorites.value)
    }

    @Test fun `공간 상세는 최근 이용 기록을 불러오고 후기 실패 시 독립적으로 재시도한다`() = runTest(dispatcher) {
        var failRecent = true
        val samples = listOf(
            Review("r1", "로스터리", "2026.11.04", ActivityType.POPUP, 3, 5.0, "커피 팝업 후기", false, "2026.11.01 ~ 2026.11.03", "감사합니다"),
            Review("r2", "사진작가", "2026.10.20", ActivityType.EXHIBIT, 1, 4.0, "전시 후기", false, "2026.10.15"),
        )
        val spaces = object : SpaceRepository by FakeSpaceRepository() {
            override suspend fun recentReviews(spaceId: String): List<Review> {
                if (failRecent) throw IOException("reviews down")
                return samples
            }
        }
        val vm = vm("s1", spaces)
        advanceUntilIdle()
        assertTrue(vm.space.value is LoadState.Loaded)
        assertEquals(LoadState.Failed, vm.recentReviews.value)

        failRecent = false
        vm.loadRecentReviews()
        advanceUntilIdle()
        assertEquals(LoadState.Loaded(samples), vm.recentReviews.value)
    }

    @Test fun `후기 목록 ViewModel은 요약과 목록을 불러오고 정렬과 실패 재시도를 처리한다`() = runTest(dispatcher) {
        var failReviews = true
        val summary = ReviewSummary(4.3333333333, 3, mapOf(5 to 1, 4 to 2, 3 to 0, 2 to 0, 1 to 0))
        val reviews = listOf(
            Review("r1", "로스터리", "2026.11.04", ActivityType.POPUP, 3, 5.0, "커피 팝업을 열기 좋았어요", false, "2026.11.01 ~ 2026.11.03", "방문 감사합니다"),
            Review("r2", "사진작가", "2026.10.20", ActivityType.EXHIBIT, 1, 4.0, "전시하기 좋았어요", false, "2026.10.15"),
            Review("r3", "옛이용자", "2026.09.10", null, 1, 4.0, "커피 시음회를 했어요", true, null),
        )
        val spaces = object : SpaceRepository by FakeSpaceRepository() {
            override suspend fun reviewSummary(spaceId: String): ReviewSummary = summary
            override suspend fun reviews(spaceId: String, sort: ReviewSort): List<Review> {
                if (failReviews) throw IOException("offline")
                return reviews
            }
        }
        val vm = ReviewsViewModel(SavedStateHandle(mapOf(ExploreRoutes.ARG_ID to "s1")), spaces)
        advanceUntilIdle()
        assertEquals("s1", vm.space.value?.id)
        assertEquals(summary, vm.summary.value)
        assertEquals(LoadState.Failed, vm.reviews.value)

        failReviews = false
        vm.retry()
        advanceUntilIdle()
        val loaded = (vm.reviews.value as LoadState.Loaded).data
        assertEquals(reviews, loaded)
        assertEquals(listOf(reviews[0]), visibleSpaceReviews(loaded, ActivityType.POPUP, "커피", vm.sort.value))

        vm.setSort(ReviewSort.RATING)
        assertEquals(ReviewSort.RATING, vm.sort.value)
        assertEquals(listOf(reviews[0], reviews[2]), visibleSpaceReviews(loaded, null, "커피", vm.sort.value))

        vm.setSort(ReviewSort.PHOTO_ONLY)
        assertEquals(listOf(reviews[2]), visibleSpaceReviews(loaded, null, "커피", vm.sort.value))
    }
}
