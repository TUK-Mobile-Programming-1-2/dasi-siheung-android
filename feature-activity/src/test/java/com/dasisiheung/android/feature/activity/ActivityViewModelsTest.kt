package com.dasisiheung.android.feature.activity

import androidx.lifecycle.SavedStateHandle
import com.dasisiheung.android.core.data.LoadState
import com.dasisiheung.android.core.data.activity.FakeReviewRepository
import com.dasisiheung.android.core.data.activity.MyReview
import com.dasisiheung.android.core.data.activity.ReviewDraft
import com.dasisiheung.android.core.data.activity.ReviewPhoto
import com.dasisiheung.android.core.data.activity.ReviewRepository
import com.dasisiheung.android.core.data.activity.reviewDaysLeft
import com.dasisiheung.android.core.data.explore.Application
import com.dasisiheung.android.core.data.explore.ApplicationStatus
import com.dasisiheung.android.core.data.explore.FakeApplicationRepository
import com.dasisiheung.android.core.data.explore.FakeApplications
import com.dasisiheung.android.core.data.explore.FakeSpaceRepository
import com.dasisiheung.android.core.data.explore.Space
import com.dasisiheung.android.core.data.explore.SpaceRepository
import com.dasisiheung.android.core.data.remote.ApiException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
        reviews: ReviewRepository = FakeReviewRepository(),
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

    @Test fun `찜한 공간 조회 실패 뒤에도 다음 찜 목록 변경을 받는다`() = runTest(dispatcher) {
        val fake = FakeSpaceRepository()
        val spaces = object : SpaceRepository by fake {
            override suspend fun space(id: String): Space? {
                if (id == "s1") throw IOException("offline")
                return fake.space(id)
            }
        }
        val vm = activityVm(spaces = spaces)
        advanceUntilIdle()
        assertEquals(LoadState.Failed, vm.state.value.favorites)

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

    @Test fun `후기 삭제 실패 시 완료 콜백을 부르지 않고 후기와 오류 메시지를 유지한다`() = runTest(dispatcher) {
        val fake = FakeReviewRepository()
        var failure: Throwable = ApiException(403, "FORBIDDEN", "본인 후기만 삭제할 수 있어요.")
        val reviews = object : ReviewRepository by fake {
            override suspend fun delete(reviewId: String) = throw failure
        }
        val vm = activityVm(reviews = reviews)
        advanceUntilIdle()
        val target = vm.state.value.reviews.first()
        vm.requestDelete(target)
        advanceUntilIdle()

        var deleted = false
        vm.confirmDelete { deleted = true }
        advanceUntilIdle()
        assertFalse(deleted)
        assertNull(vm.state.value.deleteTarget)
        assertTrue(fake.myReviews.value.any { it.id == target.id })
        assertEquals("본인 후기만 삭제할 수 있어요.", vm.error.value)
        vm.consumeError()

        failure = IOException("offline")
        vm.requestDelete(target)
        vm.confirmDelete { deleted = true }
        advanceUntilIdle()
        assertFalse(deleted)
        assertTrue(fake.myReviews.value.any { it.id == target.id })
        assertTrue(vm.error.value!!.contains("삭제"))
    }

    @Test fun `내 활동 찜 해제와 일괄 해제 실패 시 오류를 알리고 실패한 항목만 남긴다`() = runTest(dispatcher) {
        val real = FakeSpaceRepository()
        val failingIds = mutableSetOf("s1")
        val spaces = object : SpaceRepository by real {
            override suspend fun toggleFavorite(spaceId: String): Boolean {
                if (spaceId in failingIds) throw IOException("offline")
                return real.toggleFavorite(spaceId)
            }
        }
        val vm = activityVm(spaces = spaces)
        advanceUntilIdle()

        var unfavorited = false
        vm.unfavorite("s1") { unfavorited = true }
        advanceUntilIdle()
        assertFalse(unfavorited)
        assertTrue("s1" in real.favorites.value)
        assertNotNull(vm.error.value)
        vm.consumeError()

        vm.toggleEditFavorites()
        vm.toggleFavoriteSelection("s1")
        vm.toggleFavoriteSelection("s99")
        var bulkDone = false
        vm.removeSelectedFavorites { bulkDone = true }
        advanceUntilIdle()
        assertFalse(bulkDone)
        assertTrue(vm.state.value.editingFavorites)
        assertEquals(setOf("s1"), vm.state.value.selectedFavorites)
        assertTrue("s1" in real.favorites.value)
        assertFalse("s99" in real.favorites.value)
        assertNotNull(vm.error.value)
    }

    private fun sampleReview(photos: List<String> = emptyList()) = MyReview(
        id = "mr1",
        applicationId = "a7",
        spaceId = "s2",
        spaceName = "정왕역 인근 공방 갤러리",
        activity = "체험 클래스",
        usedAt = LocalDate.of(2026, 10, 10),
        usedDays = 1,
        rating = 5,
        text = "기존에 작성해 둔 상세한 후기 본문 내용입니다.",
        photos = photos,
        writtenAt = LocalDate.of(2026, 10, 12),
    )

    @Test fun `후기 수정 진입 시 목록이 비어 있어도 다시 조회해 별점 본문 사진을 채운다`() = runTest(dispatcher) {
        val fake = FakeReviewRepository()
        val reviewFlow = MutableStateFlow<List<MyReview>>(emptyList())
        val existingPhotos = listOf("https://cdn.example.com/r1.jpg", "https://cdn.example.com/r2.jpg")
        val reviews = object : ReviewRepository by fake {
            override val myReviews: StateFlow<List<MyReview>> = reviewFlow.asStateFlow()
            override suspend fun reloadMyReviews() {
                reviewFlow.value = listOf(sampleReview(existingPhotos))
            }
        }
        val vm = writeVm(reviews, applicationId = "a7", reviewId = "mr1")
        advanceUntilIdle()

        val s = vm.state.value
        assertTrue(s.isEdit)
        assertEquals(LoadState.Loaded(Unit), s.existingReview)
        assertEquals("mr1", s.draft.reviewId)
        assertEquals(5, s.draft.rating)
        assertEquals("기존에 작성해 둔 상세한 후기 본문 내용입니다.", s.draft.text)
        assertEquals(existingPhotos, s.draft.photos)
        assertEquals(existingPhotos, s.draft.keptExistingPhotos)
        assertTrue(s.draft.addedLocalPhotos.isEmpty())
    }

    @Test fun `후기 수정 진입 시 비동기 myReviews 스트림 방출만으로도 폼을 채운다`() = runTest(dispatcher) {
        val fake = FakeReviewRepository()
        val reviewFlow = MutableStateFlow<List<MyReview>>(emptyList())
        val reviews = object : ReviewRepository by fake {
            override val myReviews: StateFlow<List<MyReview>> = reviewFlow.asStateFlow()
            override suspend fun reloadMyReviews() = Unit
        }
        val vm = writeVm(reviews, applicationId = "a7", reviewId = "mr1")
        reviewFlow.value = listOf(sampleReview(listOf("https://cdn.example.com/async.jpg")))
        advanceUntilIdle()

        val s = vm.state.value
        assertEquals(LoadState.Loaded(Unit), s.existingReview)
        assertEquals(5, s.draft.rating)
        assertEquals("기존에 작성해 둔 상세한 후기 본문 내용입니다.", s.draft.text)
        assertEquals(listOf("https://cdn.example.com/async.jpg"), s.draft.photos)
    }

    @Test fun `후기 수정 데이터 조회 실패 후 다시 시도로 복구해 폼을 채운다`() = runTest(dispatcher) {
        val fake = FakeReviewRepository()
        val reviewFlow = MutableStateFlow<List<MyReview>>(emptyList())
        var shouldFail = true
        val reviews = object : ReviewRepository by fake {
            override val myReviews: StateFlow<List<MyReview>> = reviewFlow.asStateFlow()
            override suspend fun reloadMyReviews() {
                if (shouldFail) throw IOException("offline")
                reviewFlow.value = listOf(sampleReview(listOf("https://cdn.example.com/recovered.jpg")))
            }
        }
        val vm = writeVm(reviews, applicationId = "a7", reviewId = "mr1")
        advanceUntilIdle()
        assertEquals(LoadState.Failed, vm.state.value.existingReview)

        shouldFail = false
        vm.retryApplication()
        advanceUntilIdle()
        val s = vm.state.value
        assertEquals(LoadState.Loaded(Unit), s.existingReview)
        assertEquals(5, s.draft.rating)
        assertEquals("기존에 작성해 둔 상세한 후기 본문 내용입니다.", s.draft.text)
        assertEquals(listOf("https://cdn.example.com/recovered.jpg"), s.draft.photos)
    }

    @Test fun `후기 수정 시 기존 서버 사진과 새 로컬 사진을 구분해 유지와 삭제가 동작한다`() = runTest(dispatcher) {
        val existing1 = "https://cdn.example.com/1.jpg"
        val existing2 = "https://cdn.example.com/2.jpg"
        val local1 = "content://media/picker/101"
        val fake = FakeReviewRepository()
        val reviewFlow = MutableStateFlow(listOf(sampleReview(listOf(existing1, existing2))))
        var submittedDraft: ReviewDraft? = null
        val reviews = object : ReviewRepository by fake {
            override val myReviews: StateFlow<List<MyReview>> = reviewFlow.asStateFlow()
            override suspend fun submit(application: Application, draft: ReviewDraft): MyReview {
                submittedDraft = draft
                return fake.submit(application, draft)
            }
        }
        val vm = writeVm(reviews, applicationId = "a7", reviewId = "mr1")
        advanceUntilIdle()

        vm.addPhotos(listOf(local1))
        advanceUntilIdle()
        assertEquals(
            listOf(
                ReviewPhoto.Existing(existing1),
                ReviewPhoto.Existing(existing2),
                ReviewPhoto.Local(local1),
            ),
            vm.state.value.draft.photoItems,
        )

        vm.removePhoto(existing1)
        advanceUntilIdle()
        assertEquals(listOf(existing2), vm.state.value.draft.keptExistingPhotos)
        assertEquals(listOf(local1), vm.state.value.draft.addedLocalPhotos)
        assertEquals(listOf(existing2, local1), vm.state.value.draft.photos)

        vm.removePhoto(local1)
        advanceUntilIdle()
        assertEquals(listOf(existing2), vm.state.value.draft.keptExistingPhotos)
        assertTrue(vm.state.value.draft.addedLocalPhotos.isEmpty())

        vm.addPhotos(listOf(local1))
        advanceUntilIdle()
        vm.submit()
        advanceUntilIdle()
        assertEquals(ReviewPhase.Done, vm.state.value.phase)
        assertEquals(listOf(existing2, local1), submittedDraft?.photos)
        assertEquals(listOf(existing2), submittedDraft?.keptExistingPhotos)
        assertEquals(listOf(local1), submittedDraft?.addedLocalPhotos)
    }

    @Test fun `후기 첨부 사진 모델은 유효한 원격·로컬 URI만 렌더링하고 가짜 스킴은 자리표시자로 보낸다`() {
        assertEquals("https://cdn.example.com/a.jpg", ReviewPhoto.Existing("https://cdn.example.com/a.jpg").renderModel())
        assertEquals("http://cdn.example.com/a.jpg", ReviewPhoto.Existing("http://cdn.example.com/a.jpg").renderModel())
        assertEquals("content://media/picker/1", ReviewPhoto.Local("content://media/picker/1").renderModel())
        assertEquals("file:///tmp/photo.jpg", ReviewPhoto.Local("file:///tmp/photo.jpg").renderModel())
        assertNull(ReviewPhoto.Existing("existing://mr1/0").renderModel())
        assertNull(ReviewPhoto.Existing("record://a7/1").renderModel())
        assertNull(ReviewPhoto.Local("preview://1").renderModel())
        assertNull(ReviewPhoto.Local("").renderModel())
    }
}
