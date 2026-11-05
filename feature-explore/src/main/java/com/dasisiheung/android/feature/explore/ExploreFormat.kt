package com.dasisiheung.android.feature.explore

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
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

/**
 * 희망 대관료 입력의 천 단위 콤마(Figma 구현 메모: KeyboardType.Number + VisualTransformation).
 * 값에는 숫자만 담고, 보이는 글자에만 콤마와 '원'을 붙인다.
 */
internal object WonVisualTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val digits = text.text
        if (digits.isEmpty()) return TransformedText(text, OffsetMapping.Identity)
        val out = won.format(digits.toLongOrNull() ?: 0) + "원"
        // 원래 i번째 숫자 뒤의 위치 → 콤마가 끼어든 뒤의 위치.
        val map = IntArray(digits.length + 1)
        var d = 0
        for ((idx, ch) in out.withIndex()) {
            if (ch.isDigit()) { d++; map[d] = idx + 1 }
        }
        return TransformedText(
            AnnotatedString(out),
            object : OffsetMapping {
                override fun originalToTransformed(offset: Int) = map[offset.coerceIn(0, digits.length)]
                override fun transformedToOriginal(offset: Int): Int {
                    var count = 0
                    for (i in 0 until offset.coerceAtMost(out.length)) if (out[i].isDigit()) count++
                    return count.coerceAtMost(digits.length)
                }
            },
        )
    }
}