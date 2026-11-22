package com.dasisiheung.android.core.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** 눌림: 라이트에서 검정 8%, 다크에서 흰색 8%를 겹친다. 터치 피드백 120ms. */
@Composable
fun dsPressOverlay(): Color =
    if (Ds.colors.bg.luminance() < 0.5f) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.08f)

/** 리플 대신 디자인의 눌림 오버레이를 그리는 clickable. */
fun Modifier.dsClickable(
    enabled: Boolean = true,
    role: Role? = Role.Button,
    onClickLabel: String? = null,
    onClick: () -> Unit,
): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val overlay = dsPressOverlay()
    this
        .clickable(source, indication = null, enabled = enabled, onClickLabel = onClickLabel, role = role, onClick = onClick)
        .drawWithContent {
            drawContent()
            if (pressed) drawRect(overlay)
        }
}

/** 아이콘만 있는 버튼. 터치 영역 48, contentDescription 필수. */
@Composable
fun DsIconButton(
    @DrawableRes icon: Int,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = Ds.colors.text,
    iconSize: Dp = 24.dp,
) {
    IconButton(onClick = onClick, modifier = modifier.size(48.dp).semantics { this.contentDescription = contentDescription }) {
        DsIcon(icon, tint = tint, size = iconSize)
    }
}

enum class DsButtonStyle { Primary, Secondary, Ghost }

/** v3/Button. 높이 52, 모서리 14. Primary 라벨은 Bold 16. */
@Composable
fun DsButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: DsButtonStyle = DsButtonStyle.Primary,
    enabled: Boolean = true,
    destructive: Boolean = false,
) {
    val c = Ds.colors
    val shape = RoundedCornerShape(DsRadius.sm)
    val (bg, fg) = when {
        destructive -> c.danger to c.onDanger
        style == DsButtonStyle.Primary -> c.point to c.onPoint
        style == DsButtonStyle.Secondary -> c.surfaceRaised to c.text
        else -> Color.Transparent to c.text
    }
    Box(
        modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(shape)
            .background(if (enabled) bg else bg.copy(alpha = if (style == DsButtonStyle.Primary) 0.4f else bg.alpha))
            .then(if (style == DsButtonStyle.Secondary && !destructive) Modifier.border(1.dp, c.line, shape) else Modifier)
            .dsClickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = DsType.heading, color = if (enabled) fg else fg.copy(alpha = 0.4f), maxLines = 1)
    }
}

/** v3/BottomCTA. 화면 하단 고정 버튼 영역(위 12 · 좌우 16 · 아래 24). 내비게이션 바 인셋 포함. */
@Composable
fun DsBottomCta(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(
        modifier.fillMaxWidth().background(Ds.colors.bg).navigationBarsPadding()
            .padding(start = DsSpace.gutter, end = DsSpace.gutter, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) { content() }
}
