package com.dasisiheung.android.feature.explore

import androidx.lifecycle.SavedStateHandle
import com.dasisiheung.android.core.data.dataOrNull
import com.dasisiheung.android.core.data.explore.ActivityType
import com.dasisiheung.android.core.data.explore.Application
import com.dasisiheung.android.core.data.explore.ApplicationRepository
import com.dasisiheung.android.core.data.explore.FakeApplicationRepository
import com.dasisiheung.android.core.data.explore.FakeSpaceRepository
import com.dasisiheung.android.core.data.explore.FakeSpaces
import com.dasisiheung.android.core.data.explore.Region
import com.dasisiheung.android.core.data.explore.ReviewSort
import com.dasisiheung.android.core.data.explore.Space
import com.dasisiheung.android.core.data.explore.SpaceFilter
import com.dasisiheung.android.core.data.explore.SpacePage
import com.dasisiheung.android.core.data.explore.SpaceRepository
import com.dasisiheung.android.core.data.explore.SpaceSort
import com.dasisiheung.android.core.data.remote.ApiException
import com.dasisiheung.android.core.data.remote.ReviewDto
import com.dasisiheung.android.core.data.remote.toReview
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class MapAndApplyTest {
    private val dispatcher = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `후기는 기록된 활동과 본문으로 검색하며 유형이 없는 후기는 전체에만 나온다`() {
        val popup = ReviewDto(
            id = 1, activityType = "POPUP_STORE", startDate = "2026-11-01",
            endDate = "2026-11-03", content = "커피 팝업을 열기 좋았어요", rating = 4,
        ).toReview()
        val legacy = ReviewDto(id = 2, activityType = "UNKNOWN", content = "커피를 마셨어요", rating = 5).toReview()
        val reviews = listOf(popup, legacy)
        assertEquals("2026.11.01 ~ 2026.11.03", popup.usagePeriod)
        assertNull(legacy.activity)
        assertNull(legacy.usagePeriod)
        assertEquals(listOf(popup), visibleSpaceReviews(reviews, ActivityType.POPUP, " 커피 ", ReviewSort.LATEST))
        assertEquals(emptyList<Any>(), visibleSpaceReviews(reviews, ActivityType.EXHIBIT, "커피", ReviewSort.LATEST))
        assertEquals(listOf(legacy, popup), visibleSpaceReviews(reviews, null, "커피", ReviewSort.RATING))
    }

    @Test
    fun `홈 지역을 바꾸면 두 공간 목록에 마지막 선택을 적용한다`() = runTest(dispatcher) {
        val spaces = listOf(
            FakeSpaces.first().copy(id = "jeongwang", region = Region.JEONGWANG),
            FakeSpaces.first().copy(id = "baegot", region = Region.BAEGOT),
        )
        val conditions = SearchConditions()
        val repository = object : SpaceRepository by FakeSpaceRepository() {
            override suspend fun search(filter: SpaceFilter, sort: SpaceSort, page: Int, pageSize: Int): SpacePage {
                assertEquals(conditions.people.value, filter.headcount)
                assertEquals(conditions.dates.value, filter.dateRange)
                assertEquals(SpaceSort.POPULAR, sort)
                val matching = nearby(filter.regions.singleOrNull())
                return SpacePage(matching, matching.size, hasMore = false)
            }

            override suspend fun nearby(region: Region?): List<Space> {
                if (region == Region.JEONGWANG) delay(1000)
                return spaces.filter { region == null || it.region == region }
            }
        }
        val home = HomeViewModel(repository, conditions)
        advanceUntilIdle()
        assertEquals(spaces, home.state.value.popular.dataOrNull)

        home.selectRegion(Region.JEONGWANG)
        runCurrent()
        home.selectRegion(Region.BAEGOT)
        advanceUntilIdle()
        assertEquals(listOf(spaces[1]), home.state.value.popular.dataOrNull)
        assertEquals(listOf(spaces[1]), home.state.value.nearby)
        assertEquals(setOf(Region.BAEGOT), conditions.filter.value.regions)

        home.selectRegion(null)
        advanceUntilIdle()
        assertEquals(spaces, home.state.value.popular.dataOrNull)
        assertEquals(spaces, home.state.value.nearby)
        assertTrue(conditions.filter.value.regions.isEmpty())
    }

    @Test
    fun `홈 팝업 버튼은 검색어를 지우고 활동 유형으로 탐색한다`() = runTest(dispatcher) {
        val conditions = SearchConditions()
        val initial = conditions.filter.value
        assertEquals(20, initial.headcount)
        assertEquals(conditions.dates.value, initial.dateRange)
        conditions.filter.value = initial.copy(keyword = "이전 검색", activities = setOf(ActivityType.EXHIBIT))
        val viewModel = HomeViewModel(FakeSpaceRepository(), conditions)

        val activities = HomeCategory.entries.filterNot { it == HomeCategory.MAP }.map { checkNotNull(it.activity) }
        assertEquals(ActivityType.entries.toSet(), activities.toSet())
        assertEquals(activities.size, activities.toSet().size)
        assertNull(HomeCategory.MAP.activity)
        for (activity in activities) {
            viewModel.searchCategory(activity)
            assertEquals(initial.copy(activities = setOf(activity)), conditions.filter.value)
        }
        // 실행 날짜가 지나도 90일 검색 범위 안에 들도록 오늘 기준 상대 날짜를 쓴다.
        val start = LocalDate.now().plusDays(7)
        viewModel.setDates(start, start.plusDays(2))
        assertEquals(start to start.plusDays(2), conditions.filter.value.dateRange)
        advanceUntilIdle()
    }

    @Test
    fun `탐색 결과에서 중복 페이지만 지나치고 고유 공간 수를 표시한다`() = runTest(dispatcher) {
        val first = FakeSpaces[0]
        val second = FakeSpaces[1]
        val repository = object : SpaceRepository by FakeSpaceRepository() {
            override suspend fun search(filter: SpaceFilter, sort: SpaceSort, page: Int, pageSize: Int): SpacePage =
                when (page) {
                    0, 1 -> SpacePage(listOf(first), total = null, hasMore = true)
                    else -> SpacePage(listOf(first, second), total = null, hasMore = false)
                }
        }
        val viewModel = ExploreListViewModel(repository, SearchConditions())
        advanceUntilIdle()
        assertNull(viewModel.state.value.total)

        viewModel.loadMore()
        advanceUntilIdle()
        assertEquals(listOf(first, second), viewModel.state.value.items)
        assertEquals(2, viewModel.state.value.total)
        assertFalse(viewModel.state.value.hasMore)
    }

    @Test
    fun `서버가 새 공간 없는 페이지만 계속 주면 더 보기가 정해진 횟수 뒤 멈춘다`() = runTest(dispatcher) {
        val first = FakeSpaces[0]
        var requests = 0
        val repository = object : SpaceRepository by FakeSpaceRepository() {
            override suspend fun search(filter: SpaceFilter, sort: SpaceSort, page: Int, pageSize: Int): SpacePage {
                requests++
                return SpacePage(listOf(first), total = null, hasMore = true) // page를 무시하는 서버
            }
        }
        val viewModel = ExploreListViewModel(repository, SearchConditions())
        advanceUntilIdle()
        val afterFirst = requests

        viewModel.loadMore()
        advanceUntilIdle()
        assertEquals(MAX_EMPTY_PAGES, requests - afterFirst)
        assertFalse(viewModel.state.value.hasMore)
        assertEquals(listOf(first), viewModel.state.value.items)

        viewModel.loadMore() // 더 이상 요청하지 않는다
        advanceUntilIdle()
        assertEquals(MAX_EMPTY_PAGES, requests - afterFirst)
    }

    @Test
    fun `날짜 범위에 예약 불가일이나 과거 날짜나 30일 초과가 포함되면 다음 단계로 넘어갈 수 없다`() {
        val today = LocalDate.of(2026, 11, 20)
        val booked = setOf(LocalDate.of(2026, 11, 25))
        assertTrue(rangeContainsBooked(LocalDate.of(2026, 11, 24), LocalDate.of(2026, 11, 26), booked))
        assertFalse(rangeContainsBooked(LocalDate.of(2026, 11, 21), LocalDate.of(2026, 11, 23), booked))

        assertTrue(isDateRangeValid(LocalDate.of(2026, 11, 21), LocalDate.of(2026, 11, 23), booked, today))
        assertFalse(isDateRangeValid(LocalDate.of(2026, 11, 24), LocalDate.of(2026, 11, 26), booked, today))
        assertFalse(isDateRangeValid(LocalDate.of(2026, 11, 19), LocalDate.of(2026, 11, 21), booked, today))
        assertFalse(isDateRangeValid(LocalDate.of(2026, 11, 21), LocalDate.of(2026, 12, 22), booked, today))
        assertFalse(isDateRangeValid(null, LocalDate.of(2026, 11, 23), booked, today))
    }

    @Test
    fun `신청 ViewModel은 공간 정원과 허용 활동을 맞추고 서버 거절 사유를 남긴다`() = runTest(dispatcher) {
        val smallSpace = FakeSpaces.first().copy(
            id = "s9",
            capacity = 6,
            activities = listOf(ActivityType.EXHIBIT),
        )
        val spacesRepo = object : SpaceRepository by FakeSpaceRepository() {
            override suspend fun space(id: String): Space? = if (id == "s9") smallSpace else null
            override suspend fun bookedDates(spaceId: String): Set<LocalDate> = emptySet()
        }
        val baseApps = FakeApplicationRepository()
        val appsRepo = object : ApplicationRepository by baseApps {
            override suspend fun submit(): Application {
                throw ApiException(409, "HEADCOUNT_EXCEEDS_CAPACITY", "수용 인원 초과")
            }
        }
        baseApps.startDraft("s9")
        baseApps.updateDraft {
            it.copy(
                start = LocalDate.now().plusDays(1),
                end = LocalDate.now().plusDays(2),
                people = 20,
                noticeChecked = true,
                purpose = "전시",
                plan = "작품 전시",
                price = "30000",
            )
        }
        val vm = ApplyViewModel(SavedStateHandle(mapOf(ExploreRoutes.ARG_ID to "s9")), spacesRepo, appsRepo)
        advanceUntilIdle()

        assertEquals(6, vm.draft.value?.people)
        assertEquals(ActivityType.EXHIBIT, vm.draft.value?.activityType)

        var doneId: String? = null
        vm.submit { doneId = it }
        advanceUntilIdle()
        assertNull(doneId)
        assertEquals(SubmitPhase.Failed, vm.phase.value)
        assertEquals("동시 이용 인원이 공간 최대 수용 인원을 넘었어요.", vm.errorMessage.value)

        vm.backToEditing()
        assertEquals(SubmitPhase.Editing, vm.phase.value)
        assertNull(vm.errorMessage.value)
    }

    @Test
    fun `지도 마커 가격 문구와 생활권 카메라 좌표를 계산한다`() {
        val base = FakeSpaces.first()
        assertEquals("3만원", priceMarkerText(base.copy(pricePerUnit = 30_000)))
        assertEquals("2.5만원", priceMarkerText(base.copy(pricePerUnit = 25_000)))
        assertEquals("9,000원", priceMarkerText(base.copy(pricePerUnit = 9_000)))
        assertEquals("요금 문의", priceMarkerText(base.copy(pricePerUnit = null)))
        assertEquals("요금 문의", priceMarkerText(base.copy(pricePerUnit = 0)))

        val all = regionCameraTarget(null)
        val baegot = regionCameraTarget(Region.BAEGOT)
        assertEquals(12, all.zoomLevel)
        assertEquals(14, baegot.zoomLevel)
        assertTrue(baegot.latitude > all.latitude)
    }

    @Test
    fun `지도 ViewModel은 검색 필터·지역 칩·상세 포커스·팝업 사진을 동기화한다`() = runTest(dispatcher) {
        val baegotSummary = FakeSpaces[0].copy(
            id = "s1",
            region = Region.BAEGOT,
            photoUrls = listOf("https://cdn.example.com/1.jpg"),
            latitude = 37.3696,
            longitude = 126.7279,
        )
        val focusedDetail = FakeSpaces[2].copy(
            id = "s3",
            region = Region.GEOBUKSEOM,
            photoUrls = listOf(
                "https://cdn.example.com/3a.jpg",
                "https://cdn.example.com/3b.jpg",
            ),
            latitude = 37.3228,
            longitude = 126.6830,
        )
        val spacesRepo = object : SpaceRepository by FakeSpaceRepository() {
            override suspend fun search(filter: SpaceFilter, sort: SpaceSort, page: Int, pageSize: Int): SpacePage {
                val items = if (Region.GEOBUKSEOM in filter.regions) listOf(focusedDetail) else listOf(baegotSummary)
                return SpacePage(items, items.size, false)
            }

            override suspend fun space(id: String): Space? = when (id) {
                "s1" -> baegotSummary.copy(photoUrls = listOf("https://cdn.example.com/1a.jpg", "https://cdn.example.com/1b.jpg"))
                "s3" -> focusedDetail
                else -> null
            }
        }
        val conditions = SearchConditions().apply {
            filter.value = SpaceFilter(activities = setOf(ActivityType.POPUP))
            mapFocusSpaceId.value = "s3"
        }
        val vm = MapViewModel(spacesRepo, conditions)
        advanceUntilIdle()

        assertEquals(1, vm.state.value.filterCount)
        assertEquals("s3", vm.state.value.selectedId)
        assertEquals(15, vm.state.value.cameraTarget.zoomLevel)
        assertEquals(37.3228, vm.state.value.cameraTarget.latitude, 0.0001)

        vm.loadPopupDetail("s1")
        advanceUntilIdle()
        assertEquals("s1", vm.state.value.selectedId)
        assertEquals(2, vm.state.value.popupSpace?.photoUrls?.size)

        vm.selectRegion(Region.BAEGOT)
        advanceUntilIdle()
        assertEquals(Region.BAEGOT, vm.state.value.region)
        assertEquals(2, vm.state.value.filterCount)
        assertEquals(14, vm.state.value.cameraTarget.zoomLevel)
    }

    @Test
    fun `사용자가 지도를 드래그하면 현 지도에서 검색 칩이 뜨고 실행 시 카메라 근처 공간이 선택된다`() = runTest(dispatcher) {
        val north = FakeSpaces[0].copy(id = "n1", latitude = 37.3700, longitude = 126.7300)
        val south = FakeSpaces[2].copy(id = "s9", latitude = 37.3200, longitude = 126.6800)
        val spacesRepo = object : SpaceRepository by FakeSpaceRepository() {
            override suspend fun search(filter: SpaceFilter, sort: SpaceSort, page: Int, pageSize: Int): SpacePage {
                return SpacePage(listOf(north, south), 2, false)
            }
        }
        val vm = MapViewModel(spacesRepo, SearchConditions())
        advanceUntilIdle()
        assertEquals("n1", vm.state.value.selectedId)
        assertFalse(vm.state.value.searchHerePending)

        vm.onUserCameraMoved(37.3210, 126.6810)
        assertTrue(vm.state.value.searchHerePending)

        val triggerBefore = vm.state.value.cameraTrigger
        vm.searchInCurrentMap()
        advanceUntilIdle()
        assertFalse(vm.state.value.searchHerePending)
        assertEquals("s9", vm.state.value.selectedId)
        assertEquals(triggerBefore, vm.state.value.cameraTrigger)
    }
    @Test
    fun `draft save reports success and failure`() = runTest(dispatcher) {
        var fail = true
        val repo = object : ApplicationRepository by FakeApplicationRepository() {
            override suspend fun saveDraft() { if (fail) throw java.io.IOException("write failed") }
        }
        val vm = ApplyViewModel(SavedStateHandle(mapOf(ExploreRoutes.ARG_ID to "s1")), FakeSpaceRepository(), repo)
        advanceUntilIdle()
        var result: Boolean? = null
        vm.saveDraft { result = it }; advanceUntilIdle()
        assertEquals(false, result)
        fail = false
        vm.saveDraft { result = it }; advanceUntilIdle()
        assertEquals(true, result)
    }
}
