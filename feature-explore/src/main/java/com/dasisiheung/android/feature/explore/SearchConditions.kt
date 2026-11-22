package com.dasisiheung.android.feature.explore

import com.dasisiheung.android.core.data.explore.SpaceFilter
import com.dasisiheung.android.core.data.explore.SpaceSort
import com.dasisiheung.android.core.data.remote.searchablePeriod
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import javax.inject.Inject
import javax.inject.Singleton

// ── 공통: 검색 조건 ─────────────────────────────────────────

/**
 * 홈·탐색 목록·필터·지도가 함께 보는 검색 조건(필터·정렬·이용 날짜·인원).
 * 화면을 오가도 조건이 그대로 남도록 앱 전체에 하나만 둔다.
 */
@Singleton
class SearchConditions @Inject constructor() {
    val sort = MutableStateFlow(SpaceSort.LATEST)
    /** 홈 검색 블록·공간 상세의 이용 날짜. 기본은 가장 가까운 토~월 3일. */
    val dates = MutableStateFlow(defaultDates())
    val people = MutableStateFlow(20)
    val filter = MutableStateFlow(SpaceFilter(headcount = people.value, dateRange = dates.value))
    val mapFocusSpaceId = MutableStateFlow<String?>(null)

    /** 로그아웃·계정 전환 때 이전 계정의 검색 조건을 비운다. */
    fun reset() {
        sort.value = SpaceSort.LATEST
        dates.value = defaultDates()
        people.value = 20
        filter.value = SpaceFilter(headcount = people.value, dateRange = dates.value)
        mapFocusSpaceId.value = null
    }

    /**
     * 이용 날짜를 바꾼다. 검색에는 서버가 받는 기간(오늘부터 90일)일 때만 넣는다. 공간 상세는 6개월 뒤까지
     * 고를 수 있는데, 그 날짜를 검색 칩으로 보이면서 실제로는 빼고 검색하면 화면과 결과가 어긋난다.
     */
    fun setDates(start: LocalDate, end: LocalDate, today: LocalDate = LocalDate.now()) {
        val range = start to end
        dates.value = range
        filter.update { it.copy(dateRange = searchablePeriod(range, today)) }
    }

    /**
     * 앱 전체에 하나뿐이라 앱이 며칠 켜져 있으면 이용 날짜가 지난 날이 된다. 화면을 열 때 지났으면 다음 주말로 바꾼다.
     * 검색 조건에 같은 날짜가 들어 있을 때만 함께 바꾼다(사용자가 목록에서 뺐으면 그대로 둔다).
     */
    fun refreshStaleDates(today: LocalDate = LocalDate.now()) {
        val old = dates.value
        if (old.first.isBefore(today)) {
            val fresh = defaultDates(today)
            dates.value = fresh
            filter.update { if (it.dateRange == old) it.copy(dateRange = fresh) else it }
        }
        // 검색 조건의 날짜는 홈 날짜와 따로 지날 수 있다(공간 상세에서 고른 날짜는 검색에 넣지 않는다).
        // 지난 날짜 칩이 남아 결과와 어긋나지 않게, 지났으면 지금 홈 날짜(검색 가능한 경우)로 바꾼다.
        val range = filter.value.dateRange
        if (range != null && range.first.isBefore(today)) {
            filter.update { it.copy(dateRange = searchablePeriod(dates.value, today)) }
        }
    }

    private fun defaultDates(today: LocalDate = LocalDate.now()): Pair<LocalDate, LocalDate> {
        val sat = today.with(TemporalAdjusters.next(DayOfWeek.SATURDAY))
        return sat to sat.plusDays(2)
    }
}
