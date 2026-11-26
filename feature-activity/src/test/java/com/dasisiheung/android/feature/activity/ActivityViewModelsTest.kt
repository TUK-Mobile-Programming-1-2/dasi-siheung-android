package com.dasisiheung.android.feature.activity

import androidx.lifecycle.SavedStateHandle
import com.dasisiheung.android.core.data.LoadState
import com.dasisiheung.android.core.data.activity.FakeReviewRepository
import com.dasisiheung.android.core.data.activity.MyReview
import com.dasisiheung.android.core.data.activity.ReviewDraft
import com.dasisiheung.android.core.data.activity.ReviewRepository
import com.dasisiheung.android.core.data.activity.reviewDaysLeft
import com.dasisiheung.android.core.data.explore.Application
import com.dasisiheung.android.core.data.explore.ApplicationStatus
import com.dasisiheung.android.core.data.explore.FakeApplicationRepository
import com.dasisiheung.android.core.data.explore.FakeApplications
import com.dasisiheung.android.core.data.explore.FakeSpaceRepository
import com.dasisiheung.android.core.data.explore.Space
import com.dasisiheung.android.core.data.explore.SpaceRepository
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
import java.io.IOException
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class ActivityViewModelsTest {
    private val dispatcher = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private fun activityVm(
        apps: FakeApplicationRepository = FakeApplicationRepository(),
        spaces: SpaceRepository = FakeSpaceRepository(),
        reviews: FakeReviewRepository = FakeReviewRepository(),
        selector: ActivityTabSelector = ActivityTabSelector(),
    ) = ActivityViewModel(apps, spaces, reviews, selector)

    @Test fun `후기 기한은 이용 완료 후 14일이고 하루 지나면 13일 남는다`() {
        val app = FakeApplications.first { it.id == "a7" } // 10.11 이용 완료
        assertEquals(13L, app.reviewDaysLeft(LocalDate.of(2026, 10, 12)))
        assertEquals(0L, app.reviewDaysLeft(LocalDate.of(2026, 10, 25)))
        assertTrue(app.reviewDaysLeft(LocalDate.of(2026, 10, 26))!! < 0)
        assertNull(FakeApplications.first { it.id == "a1" }.reviewDaysLeft(LocalDate.of(2026, 10, 12)))
    }

    @Test fun `별점과 10자 이상 후기가 있어야 등록할 수 있다`() {
        assertFalse(ReviewDraft("a6", rating = 0, text = "아주 좋았어요 다시 올게요").canSubmit)
        assertFalse(ReviewDraft("a6", rating = 5, text = "좋아요").canSubmit)
        assertTrue(ReviewDraft("a6", rating = 5, text = "조명이 좋아서 편했어요").canSubmit)
    }

    @Test fun `신청 내역은 취소만 빼고 거절은 남겨 상태 칩별로 센다`() = runTest(dispatcher) {
        val vm = activityVm()
        advanceUntilIdle()
        val s = vm.state.value
        val apps = (s.applications as LoadState.Loaded).data
        assertTrue(apps.none { it.status == ApplicationStatus.CANCELED })
        // 서버가 거절 알림을 주지 않아도 신청자가 거절을 알 수 있어야 하므로 목록과 '거절' 칩에 나온다.
        val rejected = apps.count { it.status == ApplicationStatus.REJECTED }
        assertTrue(rejected > 0)
        assertEquals(rejected, s.count(ApplicationFilter.Rejected))
        assertEquals(apps.size, s.count(ApplicationFilter.All))
        assertEquals(1, s.count(ApplicationFilter.Waiting))
        vm.selectFilter(ApplicationFilter.Completed)
        advanceUntilIdle()
        assertTrue(vm.state.value.visibleApplications.all { it.status == ApplicationStatus.COMPLETED })
    }

    @Test fun `어제 이용 완료한 신청은 쓸 수 있는 후기로 보이고 이미 쓴 신청은 빠진다`() = runTest(dispatcher) {
        val vm = activityVm()
        advanceUntilIdle()
        val writable = vm.state.value.writable.map { it.id }
        assertTrue("a6" in writable)
        assertFalse("a7" in writable) // 이미 후기를 썼다(FakeMyReviews)
    }

    @Test fun `찜한 공간은 최근 찜한 순이고 하트를 누르면 목록에서 빠진다`() = runTest(dispatcher) {
        val spaces = FakeSpaceRepository()
        val vm = activityVm(spaces = spaces)
        advanceUntilIdle()
        val ids = (vm.state.value.favorites as LoadState.Loaded).data.map { it.id }
        assertEquals(listOf("s1", "s2", "s99"), ids)
        var toast = false
        vm.unfavorite("s2") { toast = true }
        advanceUntilIdle()
        assertTrue(toast)
        assertEquals(listOf("s1", "s99"), (vm.state.value.favorites as LoadState.Loaded).data.map { it.id })
    }

    @Test fun `편집에서 고른 공간을 한 번에 찜 해제한다`() = runTest(dispatcher) {
        val vm = activityVm()
        advanceUntilIdle()
        vm.toggleEditFavorites()
        vm.toggleFavoriteSelection("s1")
        vm.toggleFavoriteSelection("s99")
        vm.removeSelectedFavorites {}
        advanceUntilIdle()
        val s = vm.state.value
        assertFalse(s.editingFavorites)
        assertEquals(listOf("s2"), (s.favorites as LoadState.Loaded).data.map { it.id })
    }

    @Test fun `일부 찜 상세가 실패하면 요약을 쓰고 다음 목록 변경도 받는다`() = runTest(dispatcher) {
        val fake = FakeSpaceRepository()
        val summary = checkNotNull(fake.space("s1")).copy(name = "요약 정보")
        val spaces = object : SpaceRepository by fake {
            override fun favoriteSummary(id: String): Space? = summary.takeIf { it.id == id }
            override suspend fun space(id: String): Space? {
                if (id == "s1") throw IOException("offline")
                return fake.space(id)
            }
        }
        val vm = activityVm(spaces = spaces)
        advanceUntilIdle()
        val initial = (vm.state.value.favorites as LoadState.Loaded).data
        assertEquals(listOf("s1", "s2", "s99"), initial.map { it.id })
        assertEquals(summary, initial.single { it.id == "s1" })

        fake.toggleFavorite("s1")
        advanceUntilIdle()

        assertEquals(listOf("s2", "s99"), (vm.state.value.favorites as LoadState.Loaded).data.map { it.id })
    }

    @Test fun `다른 화면에서 요청한 탭이 열린다`() = runTest(dispatcher) {
        val selector = ActivityTabSelector()
        val vm = activityVm(selector = selector)
        selector.select(ActivityTab.Favorites)
        advanceUntilIdle()
        assertEquals(ActivityTab.Favorites, vm.state.value.tab)
        assertNull(selector.requested.value)
    }

    @Test fun `후기 삭제는 확인 뒤에 지워진다`() = runTest(dispatcher) {
        val reviews = FakeReviewRepository()
        val vm = activityVm(reviews = reviews)
        advanceUntilIdle()
        val target = vm.state.value.reviews.first()
        vm.requestDelete(target)
        advanceUntilIdle()
        assertEquals(target, vm.state.value.deleteTarget)
        var deleted = false
        vm.confirmDelete { deleted = true }
        advanceUntilIdle()
        assertTrue(deleted)
        assertTrue(reviews.myReviews.value.none { it.id == target.id })
        assertNull(vm.state.value.deleteTarget)
    }

    private fun writeVm(reviews: ReviewRepository, applicationId: String = "a6", reviewId: String? = null) =
        WriteReviewViewModel(
            SavedStateHandle(mapOf(ActivityRoutes.ARG_APPLICATION_ID to applicationId, ActivityRoutes.ARG_REVIEW_ID to reviewId)),
            FakeApplicationRepository(),
            reviews,
        )

    @Test fun `후기 제출이 취소되면 작성 중 상태와 입력이 남는다`() = runTest(dispatcher) {
        val reviews = object : ReviewRepository by FakeReviewRepository() {
            override suspend fun submit(application: Application, draft: ReviewDraft): MyReview =
                withTimeout(50) { awaitCancellation() }
        }
        val vm = writeVm(reviews)
        advanceUntilIdle()
        vm.setRating(5)
        vm.setText("조명이 좋고 공간이 넓어서 편했어요.")
        advanceUntilIdle()
        val before = vm.state.value

        vm.submit()
        advanceUntilIdle()

        assertEquals(before, vm.state.value)
    }

    @Test fun `후기 등록이 실패하면 입력한 내용이 남고 다시 등록할 수 있다`() = runTest(dispatcher) {
        val reviews = FakeReviewRepository().apply { failNextSubmit = true }
        val vm = writeVm(reviews)
        advanceUntilIdle()
        vm.setRating(5)
        vm.setText("조명이 좋고 공간이 넓어서 편했어요.")
        vm.submit()
        advanceUntilIdle()
        assertEquals(ReviewPhase.Failed, vm.state.value.phase)
        assertEquals(5, vm.state.value.draft.rating)
        vm.submit()
        advanceUntilIdle()
        assertEquals(ReviewPhase.Done, vm.state.value.phase)
        assertTrue(reviews.myReviews.value.any { it.applicationId == "a6" })
    }

    @Test fun `전후 사진 기록에서 불러오면 최대 5장까지만 붙는다`() = runTest(dispatcher) {
        val vm = writeVm(FakeReviewRepository())
        advanceUntilIdle()
        assertEquals(6, vm.state.value.recordedPhotoCount)
        vm.importRecordedPhotos()
        advanceUntilIdle()
        assertEquals(5, vm.state.value.draft.photos.size)
    }

    @Test fun `후기 수정은 기존 내용으로 시작하고 같은 후기를 고친다`() = runTest(dispatcher) {
        val reviews = FakeReviewRepository()
        val vm = writeVm(reviews, applicationId = "a7", reviewId = "mr1")
        advanceUntilIdle()
        assertTrue(vm.state.value.isEdit)
        assertEquals(5, vm.state.value.draft.rating)
        vm.setRating(4)
        vm.submit()
        advanceUntilIdle()
        assertEquals(ReviewPhase.Done, vm.state.value.phase)
        assertEquals(1, reviews.myReviews.value.size)
        assertEquals(4, reviews.myReviews.value.first().rating)
    }
}
