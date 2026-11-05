package com.dasisiheung.android.feature.activity

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dasisiheung.android.core.ui.Ds
import com.dasisiheung.android.core.ui.DsDivider
import com.dasisiheung.android.core.ui.DsIcon
import com.dasisiheung.android.core.ui.DsRadius
import com.dasisiheung.android.core.ui.DsSpace
import com.dasisiheung.android.core.ui.DsType
import com.dasisiheung.android.core.ui.dsClickable
import com.dasisiheung.android.core.ui.R as UiR
import java.text.NumberFormat
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Locale

/*
 * 05 내 활동 화면들이 함께 쓰는 작은 부품과 표기 규칙. 이름은 Figma 레이어 이름을 따른다(tabs, app-card, next …).
 */

// ── 표기 ────────────────────────────────────────────────────

private val won = NumberFormat.getIntegerInstance(Locale.KOREA)

/** 30000 → "30,000원". */
internal fun formatWon(amount: Int): String = "${won.format(amount)}원"

private fun Int.pad() = toString().padStart(2, '0')

/** "10.16". */
internal fun LocalDate.md() = "${monthValue.pad()}.${dayOfMonth.pad()}"

/** "2026.10.12". */
internal fun LocalDate.ymd() = "$year.${md()}"

/** 신청 카드 기간: "11.01 ~ 11.03 (3일)", 하루면 "10.25 (1일)". */
internal fun formatPeriod(start: LocalDate, end: LocalDate): String {
    val days = ChronoUnit.DAYS.between(start, end).toInt() + 1
    return if (start == end) "${start.md()} (1일)" else "${start.md()} ~ ${end.md()} (${days}일)"
}

/** 신청일 문자열("2026.10.16" 또는 "2026.10.16 10:20") → "10.16". */
internal fun shortDate(text: String): String = text.take(10).drop(5)

/** 남은 후기 작성 기한: "13일 남음", 0일이면 "오늘까지". */
internal fun formatDaysLeft(days: Long): String = if (days <= 0L) "오늘까지" else "${days}일 남음"

// ── 상단 탭(tabs) ───────────────────────────────────────────

/**
 * 내 활동 3탭. 균등 배치, 높이 48. 선택 탭은 v3/Heading + 아래 2dp color/text 밑줄,
 * 비선택은 v3/Body color/text-sub. 아래에 color/line 구분선.
 */
@Composable
internal fun ActivityTabs(selected: ActivityTab, onSelect: (ActivityTab) -> Unit) {
    val c = Ds.colors
    Column(Modifier.fillMaxWidth().background(c.bg)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = DsSpace.gutter)) {
            ActivityTab.entries.forEach { tab ->
                val isSelected = tab == selected
                Box(
                    Modifier.weight(1f).heightIn(min = 48.dp)
                        .selectable(selected = isSelected, onClick = { onSelect(tab) }, role = Role.Tab),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        tab.label,
                        style = if (isSelected) DsType.heading else DsType.body,
                        color = if (isSelected) c.text else c.textSub,
                        maxLines = 1,
                    )
                    if (isSelected) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(2.dp).background(c.text))
                }
            }
        }
        DsDivider()
    }
}

// ── 사진 자리 ───────────────────────────────────────────────

/**
 * 신청 카드 사진 자리(photo placeholder). 실제 앱은 대표 사진을 Coil로 받고, 사진이 없거나 오기 전에는
 * Figma처럼 그라데이션 + 이모지를 그린다. 장식이라 스크린리더는 읽지 않는다.
 */
@Composable
internal fun SpaceThumb(emoji: String, colors: Pair<Long, Long>, modifier: Modifier = Modifier, corner: Dp = 12.dp, emojiSize: TextUnit = 25.sp) {
    Box(
        modifier.clip(RoundedCornerShape(corner))
            .background(Brush.linearGradient(listOf(Color(colors.first), Color(colors.second)))),
        contentAlignment = Alignment.Center,
    ) {
        Text(emoji, fontSize = emojiSize, color = Ds.colors.onMediaSub, modifier = Modifier.clearAndSetSemantics {})
    }
}

// ── 버튼 ────────────────────────────────────────────────────

/** 카드 안 작은 버튼 모양. Primary = 주황, Outline = 흰 바탕 + color/line 테두리. */
internal enum class CardButtonStyle { Primary, Outline }

/**
 * 카드 안 버튼(btn-primary · btn-outline, Figma 높이 44). 구현 메모의 「탭할 수 있는 요소는 최소 48dp」에 맞춰 48로 둔다.
 * [textStyle]은 신청 카드에서 v3/Caption Bold, 후기 카드(수정·삭제)에서 v3/Heading이다.
 */
@Composable
internal fun CardButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: CardButtonStyle = CardButtonStyle.Outline,
    textStyle: TextStyle = DsType.captionBold,
    textColor: Color? = null,
    corner: Dp = 12.dp,
) {
    val c = Ds.colors
    val shape = RoundedCornerShape(corner)
    val (bg, fg) = when (style) {
        CardButtonStyle.Primary -> c.point to c.onPoint
        CardButtonStyle.Outline -> c.surfaceRaised to c.text
    }
    Box(
        modifier.fillMaxWidth().heightIn(min = 48.dp).clip(shape).background(bg)
            .then(if (style == CardButtonStyle.Outline) Modifier.border(1.dp, c.line, shape) else Modifier)
            .dsClickable(onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = textStyle, color = textColor ?: fg, maxLines = 1)
    }
}

/** 오른쪽 작은 글자 링크(편집·완료). 터치 영역 48. */
@Composable
internal fun TextLink(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(DsRadius.sm)).dsClickable(onClick = onClick).padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = DsType.label, color = Ds.colors.textSub)
    }
}

// ── 상태 배지 ───────────────────────────────────────────────

/** 상태 배지(pill). 구현 메모: 색만으로 구분하지 말고 글자를 항상 보인다. */
@Composable
internal fun StatusPill(text: String, background: Color, color: Color) {
    Box(Modifier.clip(CircleShape).background(background).padding(horizontal = 10.dp, vertical = 4.dp)) {
        Text(text, style = DsType.captionBold, color = color)
    }
}

/** 별점 줄(16 아이콘 5개 + 점수). 스크린리더는 '별점 5점'으로 읽는다. */
@Composable
internal fun StarRow(rating: Int, modifier: Modifier = Modifier, size: Dp = 16.dp) {
    val c = Ds.colors
    Row(
        modifier.semantics(mergeDescendants = true) { contentDescription = "별점 ${rating}점" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        (1..5).forEach { i ->
            DsIcon(if (i <= rating) UiR.drawable.ic_star_fill else UiR.drawable.ic_star, tint = if (i <= rating) c.star else c.line, size = size)
        }
        Text(" ${"%.1f".format(rating.toDouble())}", style = DsType.captionStrong, color = c.text)
    }
}
