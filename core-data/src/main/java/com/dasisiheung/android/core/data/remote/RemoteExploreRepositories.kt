package com.dasisiheung.android.core.data.remote

import java.time.LocalDate

/*
 * 03 탐색·신청 — 서버 연결 저장소.
 * 서버에 없는 것: 홈 '다시 불 켜진 공간'(전후 사진 카드)과 알림함 → 빈 목록.
 * 서버가 지원하지 않는 필터(빠른 조건 칩 중 '역 근처'·'촬영 가능'·'금액 협의')는 서버에 보내지 않는다.
 */

/** 서버 공간 검색은 오늘부터 이 일수 안의 기간만 받는다(밖이면 400 INVALID_SEARCH_PERIOD). */
const val SEARCH_PERIOD_DAYS = 90L

/**
 * 검색에 보낼 수 있는 기간이면 그대로, 아니면 null(기간 조건 없이 검색).
 * 지난 날짜(오래 켜 둔 앱의 기본값)나 90일 밖의 날짜로 목록 전체가 실패하지 않게 한다.
 */
fun searchablePeriod(range: Pair<LocalDate, LocalDate>, today: LocalDate): Pair<LocalDate, LocalDate>? {
    val (start, end) = range
    val ok = !start.isBefore(today) && !end.isBefore(start) && !end.isAfter(today.plusDays(SEARCH_PERIOD_DAYS))
    return range.takeIf { ok }
}
