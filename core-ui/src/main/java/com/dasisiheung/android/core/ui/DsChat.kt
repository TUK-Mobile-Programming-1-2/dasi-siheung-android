package com.dasisiheung.android.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** 대화방 날짜 구분 글자. */
@Composable
fun DsChatDateDivider(date: String) {
    Text(date, style = DsType.caption, color = Ds.colors.textSub, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp))
}

/**
 * 말풍선 하나. 내 메시지는 오른쪽 주황, 상대 메시지는 왼쪽 회색. 시간은 말풍선 바깥 아래.
 * [hideBlankTime]이 true면 비어 있는 시간 글자를 그리지 않는다.
 */
@Composable
fun DsChatBubble(mine: Boolean, text: String, time: String, read: Boolean = false, hideBlankTime: Boolean = false) {
    val c = Ds.colors
    val shape = if (mine) RoundedCornerShape(18.dp, 18.dp, 4.dp, 18.dp) else RoundedCornerShape(18.dp, 18.dp, 18.dp, 4.dp)
    val showTime = !hideBlankTime || time.isNotBlank()
    Row(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {
            contentDescription = "${if (mine) "내 메시지" else "상대 메시지"}, $text, $time${if (read) ", 읽음" else ""}"
        },
        horizontalArrangement = Arrangement.spacedBy(6.dp, if (mine) Alignment.End else Alignment.Start),
        verticalAlignment = Alignment.Bottom,
    ) {
        if (mine) Column(horizontalAlignment = Alignment.End) {
            // 상대가 읽은 내 메시지에는 시간 위에 "읽음"을 붙인다(카톡의 숫자 1 대신).
            if (read) Text("읽음", style = DsType.caption, color = c.point)
            if (showTime) Text(time, style = DsType.caption, color = c.textSub)
        }
        Box(
            Modifier.widthIn(max = 256.dp).weight(1f, fill = false).clip(shape)
                .background(if (mine) c.point else c.surface).padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            Text(text, style = DsType.body, color = if (mine) c.onPoint else c.text)
        }
        if (!mine && showTime) Text(time, style = DsType.caption, color = c.textSub)
    }
}

/** 대화방 위쪽 '이 공간에 대한 대화' 배너. [onClick]이 null이면 누를 수 없는 안내 줄이다. */
@Composable
fun DsChatSpaceBanner(title: String, thumbnailUrl: String?, onClick: (() -> Unit)?) {
    val c = Ds.colors
    Row(
        Modifier.fillMaxWidth().padding(horizontal = DsSpace.gutter, vertical = 8.dp)
            .clip(RoundedCornerShape(DsRadius.sm)).background(c.surface)
            .then(if (onClick != null) Modifier.dsClickable(onClickLabel = "공간 상세 보기", onClick = onClick) else Modifier)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        DsImage(thumbnailUrl, Modifier.size(40.dp), corner = 8.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("이 공간에 대한 대화", style = DsType.caption, color = c.textSub)
            Text(title, style = DsType.labelBold, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (onClick != null) {
            Text("공간 보기", style = DsType.captionStrong, color = c.pointText)
            DsIcon(R.drawable.ic_chevron_right, tint = c.textSub, size = 16.dp)
        }
    }
}

/** 대화방을 불러오는 중 자리표시. */
@Composable
fun DsChatSkeleton(modifier: Modifier) {
    Column(
        modifier.fillMaxWidth().padding(DsSpace.gutter).dsLoadingSemantics(),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.Bottom),
    ) {
        DsSkeleton(Modifier.fillMaxWidth(0.7f).height(64.dp), DsSkeletonShape.Box)
        DsSkeleton(Modifier.fillMaxWidth(0.6f).height(44.dp).align(Alignment.End), DsSkeletonShape.Box)
        DsSkeleton(Modifier.fillMaxWidth(0.7f).height(64.dp), DsSkeletonShape.Box)
    }
}

@LightDarkPreview
@Composable
private fun DsChatPreview() = PreviewTheme {
    Column(Modifier.fillMaxWidth().padding(DsSpace.gutter), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        DsChatSpaceBanner("성수동 스튜디오", null, onClick = {})
        DsChatDateDivider("2026년 11월 22일")
        DsChatBubble(mine = false, text = "안녕하세요, 문의드려요.", time = "10:40")
        DsChatBubble(mine = true, text = "네, 말씀하세요.", time = "10:41", read = true)
    }
}

@LightDarkPreview
@Composable
private fun DsChatSkeletonPreview() = PreviewTheme { DsChatSkeleton(Modifier) }
