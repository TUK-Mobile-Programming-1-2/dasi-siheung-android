package com.dasisiheung.android.feature.explore

import androidx.lifecycle.SavedStateHandle
import com.dasisiheung.android.core.data.explore.ApplicationDraft
import com.dasisiheung.android.core.data.explore.FakeApplicationRepository
import com.dasisiheung.android.core.data.explore.FakeSpaceRepository
import com.dasisiheung.android.core.data.explore.Region
import com.dasisiheung.android.core.data.explore.SpaceFilter
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SearchConditionsTest {
    @Before fun before() = Dispatchers.setMain(StandardTestDispatcher())
    @After fun after() = Dispatchers.resetMain()

    private val day = LocalDate.parse("2026-11-21")

    @Test fun datesTheServerCannotSearchAreKeptForDisplayButNotPutInTheFilter() {
        val conditions = SearchConditions()
        conditions.setDates(LocalDate.parse("2027-03-10"), LocalDate.parse("2027-03-12"), today = day) // 4 months ahead
        assertEquals(LocalDate.parse("2027-03-10"), conditions.dates.value.first)
        assertNull(conditions.filter.value.dateRange) // no chip that the results would ignore

        conditions.setDates(LocalDate.parse("2026-11-28"), LocalDate.parse("2026-11-30"), today = day)
        assertEquals(LocalDate.parse("2026-11-28") to LocalDate.parse("2026-11-30"), conditions.filter.value.dateRange)
    }

    @Test fun staleDatesMoveToTheNextWeekendTogetherWithTheFilter() {
        val conditions = SearchConditions()
        conditions.setDates(LocalDate.parse("2026-11-21"), LocalDate.parse("2026-11-23"), today = day)
        conditions.refreshStaleDates(today = LocalDate.parse("2026-11-25")) // a Wednesday after those dates
        val expected = LocalDate.parse("2026-11-28") to LocalDate.parse("2026-11-30")
        assertEquals(expected, conditions.dates.value)
        assertEquals(expected, conditions.filter.value.dateRange)
    }

    @Test fun currentDatesAndUserRemovedDateFilterAreLeftAlone() {
        val conditions = SearchConditions()
        conditions.setDates(LocalDate.parse("2026-11-21"), LocalDate.parse("2026-11-23"), today = day)
        conditions.refreshStaleDates(today = LocalDate.parse("2026-11-21"))
        assertEquals(LocalDate.parse("2026-11-21"), conditions.dates.value.first)

        conditions.filter.value = conditions.filter.value.copy(dateRange = null) // removed with × in the list
        conditions.refreshStaleDates(today = LocalDate.parse("2026-11-25"))
        assertNull(conditions.filter.value.dateRange)
    }

    @Test fun homeDateAndHeadcountCountAsFiltersAndResetClearsThem() {
        val filter = SpaceFilter(regions = setOf(Region.entries.first()), headcount = 20, dateRange = LocalDate.parse("2026-11-28") to LocalDate.parse("2026-11-30"))
        assertEquals(3, filter.count)

        val conditions = SearchConditions().apply { this.filter.value = filter.copy(keyword = "카페") }
        val vm = FilterViewModel(FakeSpaceRepository(), conditions)
        vm.reset()
        assertEquals(SpaceFilter(keyword = "카페"), vm.draft.value)
        assertEquals(0, vm.draft.value.count)
    }

    @Test fun staleFilterDateRefreshesEvenWhenDisplayDateIsStillFuture() {
        val conditions = SearchConditions()
        conditions.setDates(LocalDate.parse("2026-11-21"), LocalDate.parse("2026-11-23"), today = day)
        // 공간 상세에서 미래 날짜를 고르면 dates만 바뀌고 검색 조건(filter.dateRange)은 예전 날짜가 남는다.
        conditions.dates.value = LocalDate.parse("2026-12-05") to LocalDate.parse("2026-12-07")

        conditions.refreshStaleDates(today = LocalDate.parse("2026-11-25"))
        assertEquals(LocalDate.parse("2026-12-05") to LocalDate.parse("2026-12-07"), conditions.filter.value.dateRange)

        // 홈 날짜가 서버 검색 한도(90일) 밖이면 지난 필터 날짜는 비운다.
        conditions.filter.value = conditions.filter.value.copy(dateRange = LocalDate.parse("2026-11-21") to LocalDate.parse("2026-11-23"))
        conditions.dates.value = LocalDate.parse("2027-04-01") to LocalDate.parse("2027-04-03")
        conditions.refreshStaleDates(today = LocalDate.parse("2026-11-25"))
        assertNull(conditions.filter.value.dateRange)
    }

    @Test fun startApplyPrefillsPristineDraftAndRespectsPickedDatesOverSavedDraft() {
        val spaces = FakeSpaceRepository()
        val apps = FakeApplicationRepository()
        val conditions = SearchConditions().apply {
            dates.value = LocalDate.parse("2026-12-05") to LocalDate.parse("2026-12-07")
            people.value = 12
        }
        val vm = SpaceDetailViewModel(SavedStateHandle(mapOf(ExploreRoutes.ARG_ID to "s1")), spaces, apps, conditions)

        // 처음 여는 빈 초안은 화면 날짜·홈 인원을 채운다.
        vm.startApply()
        assertEquals(LocalDate.parse("2026-12-05"), apps.draft.value?.start)
        assertEquals(LocalDate.parse("2026-12-07"), apps.draft.value?.end)
        assertEquals(12, apps.draft.value?.people)

        // 저장된 초안(날짜·인원·목적 입력됨)이 있을 때 날짜를 새로 고르지 않으면 기존 초안을 유지한다.
        apps.updateDraft {
            it.copy(
                start = LocalDate.parse("2026-12-10"),
                end = LocalDate.parse("2026-12-12"),
                people = 5,
                purpose = "전시 준비",
            )
        }
        conditions.people.value = 18
        vm.startApply()
        assertEquals(LocalDate.parse("2026-12-10"), apps.draft.value?.start)
        assertEquals(5, apps.draft.value?.people)
        assertEquals("전시 준비", apps.draft.value?.purpose)

        // 상세 화면에서 날짜를 직접 고르면 날짜만 새 값으로 바꾸고 나머지 초안은 지킨다.
        vm.setDates(LocalDate.parse("2026-12-20"), LocalDate.parse("2026-12-22"))
        vm.startApply()
        assertEquals(LocalDate.parse("2026-12-20"), apps.draft.value?.start)
        assertEquals(LocalDate.parse("2026-12-22"), apps.draft.value?.end)
        assertEquals(5, apps.draft.value?.people)
        assertEquals("전시 준비", apps.draft.value?.purpose)

        // 지난 날짜가 비워진 초안(인원·목적 유지)은 날짜만 채우고 저장된 인원은 덮어쓰지 않는다.
        val vm2 = SpaceDetailViewModel(SavedStateHandle(mapOf(ExploreRoutes.ARG_ID to "s1")), spaces, apps, conditions)
        apps.updateDraft { ApplicationDraft("s1", people = 7, purpose = "워크숍") }
        vm2.startApply()
        assertEquals(LocalDate.parse("2026-12-20"), apps.draft.value?.start)
        assertEquals(7, apps.draft.value?.people)
        assertEquals("워크숍", apps.draft.value?.purpose)
    }
}
