package com.dasisiheung.android.feature.provider

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.dasisiheung.android.core.ui.DsColors
import com.dasisiheung.android.core.ui.DsIconButton
import com.dasisiheung.android.core.ui.DsType
import java.time.LocalDate
import java.time.YearMonth

@Composable
internal fun ProviderBookingsCalendar(
    bookings: List<SpaceRequest>,
    spaceNames: Map<String, String>,
    c: DsColors,
    selectedEpochDay: Long,
    selectDay: (Long) -> Unit,
    open: (String) -> Unit,
) {
    val selectedDay = LocalDate.ofEpochDay(selectedEpochDay)
    val month = YearMonth.from(selectedDay)
    val offset = month.atDay(1).dayOfWeek.value % 7
    val selectedBookings = bookings.filter { it.isBookedOn(selectedDay) }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                DsIconButton(
                    R.drawable.provider_ic_right, "이전 달",
                    onClick = { selectDay(month.minusMonths(1).atDay(1).toEpochDay()) },
                    modifier = Modifier.rotate(180f),
                )
                Text(
                    "${month.year}년 ${month.monthValue}월", Modifier.weight(1f),
                    style = DsType.heading, color = c.text, textAlign = TextAlign.Center,
                )
                DsIconButton(
                    R.drawable.provider_ic_right, "다음 달",
                    onClick = { selectDay(month.plusMonths(1).atDay(1).toEpochDay()) },
                )
            }
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val dateGridWidth = maxOf(maxWidth, 48.dp * 7)
                Column(Modifier.horizontalScroll(rememberScrollState()).width(dateGridWidth)) {
                    Row(Modifier.fillMaxWidth()) {
                        for (weekday in listOf("일", "월", "화", "수", "목", "금", "토")) {
                            Box(Modifier.weight(1f).heightIn(min = 24.dp), Alignment.Center) {
                                Text(weekday, style = DsType.caption, color = c.textSub)
                            }
                        }
                    }
                    for (week in (0 until offset + month.lengthOfMonth()).chunked(7)) {
                        Row(Modifier.fillMaxWidth()) {
                            for (column in 0..6) {
                                val number = week.first() + column - offset + 1
                                if (number !in 1..month.lengthOfMonth()) {
                                    Spacer(Modifier.weight(1f))
                                    continue
                                }
                                val day = month.atDay(number)
                                val count = bookings.count { it.isBookedOn(day) }
                                val selected = day == selectedDay
                                Column(
                                    Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(8.dp))
                                        .background(if (selected) c.pointTint else c.bg)
                                        .selectable(selected, role = Role.Button) { selectDay(day.toEpochDay()) }
                                        .semantics { contentDescription = "${month.monthValue}월 ${number}일, 확정 예약 ${count}건" },
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
                                ) {
                                    Text(number.toString(), style = DsType.label, color = c.text)
                                    Box(Modifier.size(5.dp).background(if (count > 0) c.pointText else Color.Transparent, CircleShape))
                                }
                            }
                        }
                    }
                }
            }
        }
        item {
            Text("${selectedDay.monthValue}월 ${selectedDay.dayOfMonth}일 예약 ${selectedBookings.size}건",
                style = DsType.labelBold, color = c.text)
        }
        if (selectedBookings.isEmpty()) item {
            Text("이 날짜에 확정된 예약이 없어요", style = DsType.caption, color = c.textSub)
        }
        items(selectedBookings, key = { it.id }) { booking ->
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.surface)
                    .clickable(role = Role.Button) { open(booking.id) }.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(booking.activity.ifBlank { spaceNames[booking.spaceId].orEmpty().ifBlank { "공간 예약" } },
                    style = DsType.labelBold, color = c.text)
                val caption = listOfNotNull(booking.applicant, spaceNames[booking.spaceId])
                    .filter { it.isNotBlank() }.joinToString(" · ")
                Text(caption, style = DsType.caption, color = c.textSub)
                Text("${ymd.format(booking.start)} ~ ${ymd.format(booking.end)}", style = DsType.caption, color = c.textSub)
                Text("${won.format(booking.agreedPrice)}원", style = DsType.labelBold, color = c.text)
            }
        }
        item { Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars)) }
    }
}
