package com.dasisiheung.android.feature.explore

import com.dasisiheung.android.core.data.explore.Space
import java.text.NumberFormat
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Locale

/*
 * 03 탐색·신청 화면 표기 규칙(금액·날짜). 화면마다 같은 모양으로 보이게 한곳에 모은다.
 */

private val won = NumberFormat.getIntegerInstance(Locale.KOREA)

/** 30000 → "30,000원". */
internal fun formatWon(amount: Int): String = "${won.format(amount)}원"

/** 서버에는 수용 인원 정보가 없어서 0이면 '정보 없음'이다. */
internal val Space.capacityFact: String get() = if (capacity > 0) "최대 ${capacity}명" else "정보 없음"

/** 목록·상세 캡션 뒤에 붙는 수용 인원(없으면 빈 문자열). */
internal val Space.capacitySuffix: String get() = if (capacity > 0) " · 최대 ${capacity}명" else ""

/** 30000 → "3만", 25000 → "2.5만"(지도 마커). */
internal fun formatManWon(amount: Int): String {
    val man = amount / 10_000.0
    return if (man % 1.0 == 0.0) "${man.toInt()}만" else "${"%.1f".format(man)}만"
}

private fun DayOfWeek.ko() = when (this) {
    DayOfWeek.MONDAY -> "월"
    DayOfWeek.TUESDAY -> "화"
    DayOfWeek.WEDNESDAY -> "수"
    DayOfWeek.THURSDAY -> "목"
    DayOfWeek.FRIDAY -> "금"
    DayOfWeek.SATURDAY -> "토"
    DayOfWeek.SUNDAY -> "일"
}

internal fun daysBetween(start: LocalDate, end: LocalDate) = (ChronoUnit.DAYS.between(start, end) + 1).toInt()

/** 홈 검색 블록: "11.1 일 – 11.3 화 · 3일". */
internal fun formatHomeRange(start: LocalDate, end: LocalDate) =
    "${start.monthValue}.${start.dayOfMonth} ${start.dayOfWeek.ko()} – ${end.monthValue}.${end.dayOfMonth} ${end.dayOfWeek.ko()} · ${daysBetween(start, end)}일"

/** 공간 상세 날짜 카드: "11.1 (일) – 11.3 (화)". */
internal fun formatDetailRange(start: LocalDate, end: LocalDate) =
    "${start.monthValue}.${start.dayOfMonth} (${start.dayOfWeek.ko()}) – ${end.monthValue}.${end.dayOfMonth} (${end.dayOfWeek.ko()})"

/** 신청서: "2026.11.01 ~ 11.03 (3일)". */
internal fun formatApplyRange(start: LocalDate, end: LocalDate) =
    "${start.year}.${start.monthValue.pad()}.${start.dayOfMonth.pad()} ~ ${end.monthValue.pad()}.${end.dayOfMonth.pad()} (${daysBetween(start, end)}일)"

/** 신청 확인·상태: "11.01 ~ 11.03 · 3일". */
internal fun formatShortRange(start: LocalDate, end: LocalDate) =
    "${start.monthValue.pad()}.${start.dayOfMonth.pad()} ~ ${end.monthValue.pad()}.${end.dayOfMonth.pad()} · ${daysBetween(start, end)}일"

/** 예약 확정: "2026.10.25 (일) · 1일" 또는 기간. */
internal fun formatConfirmedRange(start: LocalDate, end: LocalDate) =
    if (start == end) "${start.year}.${start.monthValue.pad()}.${start.dayOfMonth.pad()} (${start.dayOfWeek.ko()}) · 1일"
    else "${start.year}.${start.monthValue.pad()}.${start.dayOfMonth.pad()} ~ ${end.monthValue.pad()}.${end.dayOfMonth.pad()} · ${daysBetween(start, end)}일"

/** 남은 날짜: "11.01 (1일)". */
internal fun formatRemaining(dates: List<LocalDate>) =
    dates.firstOrNull()?.let { "${it.monthValue.pad()}.${it.dayOfMonth.pad()} (${dates.size}일)" }.orEmpty()

private fun Int.pad() = toString().padStart(2, '0')
