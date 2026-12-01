package com.dasisiheung.android.feature.explore

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.border
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.dasisiheung.android.core.ui.Ds
import com.dasisiheung.android.core.ui.DsBottomSheet
import com.dasisiheung.android.core.ui.DsButton
import com.dasisiheung.android.core.ui.DsIcon
import com.dasisiheung.android.core.ui.DsIconButton
import com.dasisiheung.android.core.ui.DsRadius
import com.dasisiheung.android.core.ui.DsType
import com.dasisiheung.android.core.ui.dsClickable
import com.dasisiheung.android.core.ui.R as UiR
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit

/*
 * 날짜·인원 고르기. 홈 검색 블록, 공간 상세 '변경', APP-01 이용 날짜·인원 선택이 함께 쓴다.
 * Figma 구현 메모: 날짜는 Material DateRangePicker, 예약 확정일은 선택 불가 + 회색 처리.
 * 정의서: 예약 달력은 이번 달과 다음 달 두 달만 보여 준다.
 */

/** 한 번에 신청할 수 있는 최대 이용 일수(서버 기준). */
internal const val MAX_RENTAL_DAYS = 30L

private fun LocalDate.toMillis() = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
private fun Long.toLocalDate(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()

/** 고를 수 있는 날짜: 오늘부터 6개월 뒤 말일까지, [booked](예약 확정일)는 뺀다. */
internal fun selectableRange(today: LocalDate): ClosedRange<LocalDate> =
    today..today.plusMonths(6).withDayOfMonth(today.plusMonths(6).lengthOfMonth())

/** 공간 검색에 넣을 수 있는 날짜: 서버 계약상 오늘부터 90일 안. */
internal fun searchRange(today: LocalDate): ClosedRange<LocalDate> =
    today..today.plusDays(com.dasisiheung.android.core.data.remote.SEARCH_PERIOD_DAYS)

/** 고른 시작일~종료일 사이에 [booked](예약 불가 날짜)가 하루라도 포함돼 있는지 본다. */
internal fun rangeContainsBooked(start: LocalDate, end: LocalDate, booked: Set<LocalDate>): Boolean {
    if (booked.isEmpty() || end.isBefore(start)) return false
    val days = ChronoUnit.DAYS.between(start, end)
    return (0L..days).any { start.plusDays(it) in booked }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DateRangeDialog(
    start: LocalDate?,
    end: LocalDate?,
    booked: Set<LocalDate>,
    onDismiss: () -> Unit,
    onConfirm: (LocalDate, LocalDate) -> Unit,
    today: LocalDate = LocalDate.now(),
    /** 검색용(홈)은 서버 검색 기간 90일까지만, 신청용은 기본 6개월. */
    searchOnly: Boolean = false,
    onClear: (() -> Unit)? = null,
) {
    val range = remember(today, searchOnly) { if (searchOnly) searchRange(today) else selectableRange(today) }
    val selectable = remember(booked, range) {
        object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                val d = utcTimeMillis.toLocalDate()
                return d in range && d !in booked
            }
            override fun isSelectableYear(year: Int) = year in range.start.year..range.endInclusive.year
        }
    }
    val initialValid = start != null && end != null &&
        !end.isBefore(start) &&
        start in range &&
        end in range &&
        ChronoUnit.DAYS.between(start, end) + 1 <= MAX_RENTAL_DAYS &&
        !rangeContainsBooked(start, end, booked)
    val initialStart = start?.takeIf { initialValid }
    val initialEnd = end?.takeIf { initialValid }
    val state = rememberDateRangePickerState(
        initialSelectedStartDateMillis = initialStart?.toMillis(),
        initialSelectedEndDateMillis = initialEnd?.toMillis(),
        initialDisplayedMonthMillis = (initialStart ?: today).toMillis(),
        yearRange = range.start.year..range.endInclusive.year,
        selectableDates = selectable,
    )
    val c = Ds.colors
    val colors = DatePickerDefaults.colors(
        containerColor = c.surfaceRaised,
        titleContentColor = c.textSub,
        headlineContentColor = c.text,
        weekdayContentColor = c.textSub,
        dayContentColor = c.text,
        disabledDayContentColor = c.inactive,
        selectedDayContainerColor = c.point,
        selectedDayContentColor = c.onPoint,
        dayInSelectionRangeContainerColor = c.pointTint,
        dayInSelectionRangeContentColor = c.text,
        todayContentColor = c.pointText,
        todayDateBorderColor = c.point,
    )
    val startMillis = state.selectedStartDateMillis
    val endMillis = state.selectedEndDateMillis
    val selectedStart = startMillis?.toLocalDate()
    val selectedEnd = endMillis?.toLocalDate()
    // 서버 기준: 한 번에 신청할 수 있는 기간은 최대 30일이며 예약 불가일이 낀 기간은 고를 수 없다.
    val tooLong = selectedStart != null && selectedEnd != null &&
        ChronoUnit.DAYS.between(selectedStart, selectedEnd) + 1 > MAX_RENTAL_DAYS
    val hasBooked = selectedStart != null && selectedEnd != null &&
        rangeContainsBooked(selectedStart, selectedEnd, booked)
    DatePickerDialog(
        onDismissRequest = onDismiss,
        colors = colors,
        confirmButton = {
            TextButton(
                enabled = selectedStart != null && selectedEnd != null && !tooLong && !hasBooked,
                onClick = { if (selectedStart != null && selectedEnd != null) onConfirm(selectedStart, selectedEnd) },
            ) { Text("확인", style = DsType.labelBold, color = c.pointText) }
        },
        dismissButton = {
            Row {
                if (onClear != null && (initialValid || selectedStart != null)) {
                    TextButton(onClick = onClear) { Text("초기화", style = DsType.labelBold, color = c.textSub) }
                }
                TextButton(onClick = onDismiss) { Text("취소", style = DsType.labelBold, color = c.text) }
            }
        },
    ) {
        DateRangePicker(
            state = state,
            colors = colors,
            showModeToggle = false,
            title = {
                val titleText = when {
                    tooLong -> "최대 ${MAX_RENTAL_DAYS}일까지 고를 수 있어요"
                    hasBooked -> "선택한 기간에 예약 불가 날짜가 있어요"
                    else -> "이용 날짜"
                }
                Text(
                    titleText,
                    style = DsType.labelBold, color = if (tooLong || hasBooked) c.danger else c.textSub,
                    modifier = Modifier.padding(start = 24.dp, top = 16.dp),
                )
            },
            modifier = Modifier.height(480.dp),
        )
    }
}

/**
 * 인원 스테퍼(Figma 구현 메모: 1명부터 공간 최대 수용 인원까지). − / 숫자 / + 한 줄.
 */
@Composable
internal fun PeopleStepper(value: Int, max: Int, onChange: (Int) -> Unit, modifier: Modifier = Modifier) {
    val c = Ds.colors
    val shape = RoundedCornerShape(DsRadius.sm)
    Row(
        modifier.fillMaxWidth().height(52.dp).clip(shape).border(1.dp, c.lineStrong, shape).padding(horizontal = 2.dp)
            .semantics(mergeDescendants = false) {},
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DsIconButton(UiR.drawable.ic_minus, contentDescription = "인원 줄이기", onClick = { if (value > 1) onChange(value - 1) }, tint = if (value > 1) c.text else c.inactive)
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            Text("${value}명", style = DsType.heading, color = c.text, modifier = Modifier.semantics { contentDescription = "인원 ${value}명" })
        }
        DsIconButton(UiR.drawable.ic_plus, contentDescription = "인원 늘리기", onClick = { if (value < max) onChange(value + 1) }, tint = if (value < max) c.text else c.inactive)
    }
}

/** 홈·검색·신청에서 쓰는 인원 선택 시트. */
@Composable
internal fun PeopleSheet(
    initial: Int,
    max: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
    onClear: (() -> Unit)? = null,
) {
    var value by rememberSaveable { mutableIntStateOf(initial.coerceIn(1, max)) }
    val c = Ds.colors
    DsBottomSheet(onDismiss = onDismiss, title = null) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("이용 인원", style = DsType.titleL, color = c.text, modifier = Modifier.weight(1f))
            if (onClear != null) {
                TextButton(onClick = onClear) { Text("선택 해제", style = DsType.label, color = c.textSub) }
            }
        }
        Spacer(Modifier.height(16.dp))
        PeopleStepper(value, max, { value = it })
        Spacer(Modifier.height(8.dp))
        Text("최대 ${max}명까지 고를 수 있어요", style = DsType.caption, color = c.textSub)
        Spacer(Modifier.height(16.dp))
        DsButton("확인", onClick = { onConfirm(value) })
    }
}

/** 하단 시트 안 아이콘 + 글 한 줄(CHAT 대화 메뉴의 신고하기·차단하기). */
@Composable
internal fun SheetActionRow(icon: Int, label: String, danger: Boolean = false, onClick: () -> Unit) {
    val c = Ds.colors
    val tint = if (danger) c.danger else c.text
    Row(
        Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(DsRadius.sm))
            .dsClickable(onClick = onClick)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        DsIcon(icon, tint = tint, size = 22.dp)
        Text(label, style = DsType.bodyStrong, color = tint)
    }
}