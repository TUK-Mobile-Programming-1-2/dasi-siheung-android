package com.dasisiheung.android.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/**
 * v3/Button 의 작은 변형. 카드·행·하단 바 안에서 내용 폭(또는 호출 쪽 weight·width·fillMaxWidth)만 차지한다.
 * 터치 영역은 최소 48×48 이고 글자가 커지면 줄이 늘어나 잘리지 않는다. 더 높게는 호출 쪽 heightIn 으로 올린다.
 * 바탕·테두리 규칙은 [DsButton] 과 같고, [destructive] 는 Primary 면 color/danger 바탕, 그 밖에는 color/danger 글자다.
 */
@Composable
fun DsCompactButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: DsButtonStyle = DsButtonStyle.Secondary,
    enabled: Boolean = true,
    destructive: Boolean = false,
) {
    val c = Ds.colors
    val shape = RoundedCornerShape(DsRadius.sm)
    val (bg, fg) = when (style) {
        DsButtonStyle.Primary -> if (destructive) c.danger to c.onDanger else c.point to c.onPoint
        DsButtonStyle.Secondary -> c.surfaceRaised to if (destructive) c.danger else c.text
        DsButtonStyle.Ghost -> Color.Transparent to if (destructive) c.danger else c.text
    }
    Box(
        modifier
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .clip(shape)
            .background(if (enabled || style != DsButtonStyle.Primary) bg else bg.copy(alpha = 0.4f))
            .then(if (style == DsButtonStyle.Secondary) Modifier.border(1.dp, c.line, shape) else Modifier)
            .dsClickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = DsType.bodyBold, color = if (enabled) fg else fg.copy(alpha = 0.4f), textAlign = TextAlign.Center)
    }
}

@LightDarkPreview
@Composable
private fun DsCompactButtonPreview() = PreviewTheme {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DsCompactButton("거절", {}, Modifier.weight(1f), destructive = true)
            DsCompactButton("다시 제안", {}, Modifier.weight(1f))
            DsCompactButton("승인하기", {}, Modifier.weight(1f), style = DsButtonStyle.Primary)
        }
        DsCompactButton("다시 불러오기", {})
        DsCompactButton("처리 중…", {}, Modifier.fillMaxWidth(), style = DsButtonStyle.Primary, enabled = false)
    }
}
