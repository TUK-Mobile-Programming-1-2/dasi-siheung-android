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
    /** 공간 상세·신청서에서 기본으로 쓰는 이용 날짜. 기본은 가장 가까운 토~월 3일. */
    val dates = MutableStateFlow(defaultDates())
    val people = MutableStateFlow(1)
    val filter = MutableStateFlow(SpaceFilter())
    val mapFocusSpaceId = MutableStateFlow<String?>(null)

    /** 로그아웃·계정 전환 때 이전 계정의 검색 조건을 비운다. */
    fun reset() {
        sort.value = SpaceSort.LATEST
        dates.value = defaultDates()
        people.value = 1
        filter.value = SpaceFilter()
        mapFocusSpaceId.value = null
    }

    /**
     * 이용 날짜를 바꾼다. 검색에는 서버가 받는 기간(오늘부터 90일)일 때만 넣는다.
     */
    fun setDates(start: LocalDate, end: LocalDate, today: LocalDate = LocalDate.now()) {
        val range = start to end
        dates.value = range
        filter.update { it.copy(dateRange = searchablePeriod(range, today)) }
    }

    fun clearDates() {
        filter.update { it.copy(dateRange = null) }
    }

    fun setPeople(n: Int) {
        val clamped = n.coerceAtLeast(1)
        people.value = clamped
        filter.update { it.copy(headcount = clamped) }
    }

    fun clearPeople() {
        filter.update { it.copy(headcount = null) }
    }

    /**
     * 앱 전체에 하나뿐이라 앱이 며칠 켜져 있으면 이용 날짜가 지난 날이 된다. 화면을 열 때 지났으면 다음 주말로 바꾼다.
     * 검색 필터에 들어 있던 기간이 지났거나 검색 범위(90일) 밖이면 비운다.
     */
    fun refreshStaleDates(today: LocalDate = LocalDate.now()) {
        val old = dates.value
        if (old.first.isBefore(today)) {
            dates.value = defaultDates(today)
        }
        val range = filter.value.dateRange
        if (range != null && searchablePeriod(range, today) == null) {
            filter.update { it.copy(dateRange = null) }
        }
    }

    private fun defaultDates(today: LocalDate = LocalDate.now()): Pair<LocalDate, LocalDate> {
        val sat = today.with(TemporalAdjusters.next(DayOfWeek.SATURDAY))
        return sat to sat.plusDays(2)
    }
}
