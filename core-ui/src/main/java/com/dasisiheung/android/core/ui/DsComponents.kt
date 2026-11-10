package com.dasisiheung.android.core.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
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

@Composable
fun DsIcon(@DrawableRes icon: Int, modifier: Modifier = Modifier, tint: Color = Ds.colors.text, size: Dp = 24.dp) {
    Icon(painterResource(icon), contentDescription = null, modifier = modifier.size(size), tint = tint)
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

/** v3/TopBar Type=Back. 높이 56, 직각, 배경 color/bg. 상태바 인셋을 스스로 처리한다. */
@Composable
fun DsTopBar(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Box(modifier.fillMaxWidth().background(Ds.colors.bg).statusBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            DsIconButton(R.drawable.ic_back, contentDescription = "뒤로", onClick = onBack)
            Text(title, style = DsType.heading, color = Ds.colors.text, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            actions()
        }
    }
}

/**
 * v3/TopBar Type=Home(제목 + 알림). 높이 56, 직각, 제목 v3/Title. 내 활동처럼 탭 루트 화면 위에 쓴다.
 * 상태바 인셋을 스스로 처리한다.
 */
@Composable
fun DsTopBarHome(
    title: String,
    onNotifications: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier.fillMaxWidth().background(Ds.colors.bg).statusBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().height(56.dp).padding(start = DsSpace.gutter, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(title, style = DsType.title, color = Ds.colors.text, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            DsIconButton(R.drawable.ic_bell, contentDescription = "알림", onClick = onNotifications)
        }
    }
}

/** 탭 루트 화면 머리(마이·채팅). 제목 v3/Display + 오른쪽 아이콘 버튼. */
@Composable
fun DsTabHeader(
    title: String,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Box(modifier.fillMaxWidth().background(Ds.colors.bg).statusBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 54.dp).padding(start = DsSpace.gutter, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, style = DsType.display, color = Ds.colors.text, modifier = Modifier.weight(1f))
            actions()
        }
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

/** v3/Chip. 높이 40, 알약. Selected = color/text 바탕 + color/bg 글자. */
@Composable
fun DsChip(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = Ds.colors
    Box(
        modifier
            .height(40.dp)
            .clip(CircleShape)
            .background(if (selected) c.text else c.surfaceRaised)
            .then(if (selected) Modifier else Modifier.border(1.dp, c.line, CircleShape))
            .selectable(selected = selected, onClick = onClick, role = Role.Tab)
            .padding(horizontal = DsSpace.gutter),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = DsType.label, color = if (selected) c.bg else c.text, maxLines = 1)
    }
}

/**
 * 설정 > 화면 모드처럼 하나만 고르는 세그먼트. 트랙 color/surface, 높이 48.
 * 회색 면 위에 놓일 때(04 글쓰기 거래 정보)는 [track]을 color/surface-raised로 바꾼다.
 */
@Composable
fun DsPillSegmented(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    track: Color = Ds.colors.surface,
) {
    val c = Ds.colors
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(DsRadius.sm)).background(track).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEachIndexed { i, label ->
            val selected = i == selectedIndex
            Box(
                Modifier.weight(1f).height(40.dp).clip(CircleShape)
                    .background(if (selected) c.text else Color.Transparent)
                    .selectable(selected = selected, onClick = { onSelect(i) }, role = Role.RadioButton),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, style = DsType.label, color = if (selected) c.bg else c.text)
            }
        }
    }
}

/** v3/Switch 52×32. On = color/point 트랙 + color/on-point thumb, Off = color/line-strong 트랙. */
@Composable
fun DsSwitch(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val c = Ds.colors
    val track by animateColorAsState(if (checked) c.point else c.lineStrong, tween(120), label = "track")
    val offset by animateDpAsState(if (checked) 24.dp else 4.dp, tween(120), label = "thumb")
    val toggle = if (onCheckedChange != null) {
        Modifier.toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange)
    } else Modifier
    Box(modifier.size(width = 52.dp, height = 32.dp).clip(CircleShape).background(if (enabled) track else track.copy(alpha = 0.4f)).then(toggle)) {
        Box(
            Modifier.offset { IntOffset(offset.roundToPx(), 0) }.align(Alignment.CenterStart).size(24.dp).clip(CircleShape)
                .background(if (checked) c.onPoint else Color.White),
        )
    }
}

/** v3/Badge. color/surface 바탕 + color/text 글자, 높이 20. */
@Composable
fun DsBadge(text: String, modifier: Modifier = Modifier, color: Color = Ds.colors.text) {
    Box(
        modifier.heightIn(min = 20.dp).clip(CircleShape).background(Ds.colors.surface).padding(horizontal = 8.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = DsType.captionStrong, color = color) }
}

/** 설정 그룹 제목(계정·알림…). */
@Composable
fun DsSectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(text, style = DsType.captionStrong, color = Ds.colors.textSub, modifier = modifier.padding(bottom = 8.dp))
}

/** 설정·목록 행. 최소 높이 56, 아래 구분선, 오른쪽 trailing. */
@Composable
fun DsListRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    titleColor: Color = Ds.colors.text,
    value: String? = null,
    divider: Boolean = true,
    onClick: (() -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = { DsIcon(R.drawable.ic_chevron_right, tint = Ds.colors.textSub, size = 20.dp) },
) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .then(if (onClick != null) Modifier.dsClickable(onClick = onClick) else Modifier)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = DsType.bodyStrong, color = titleColor)
            if (subtitle != null) Text(subtitle, style = DsType.caption, color = Ds.colors.textSub)
        }
        if (value != null) Text(value, style = DsType.label, color = Ds.colors.textSub)
        trailing?.invoke()
    }
    if (divider) DsDivider()
}

@Composable
fun DsDivider(modifier: Modifier = Modifier, color: Color = Ds.colors.line) {
    Box(modifier.fillMaxWidth().height(1.dp).background(color))
}

/** v3/TextField. 라벨 + 입력란(높이 52, 모서리 14, 테두리 color/line-strong) + 도움말. */
@Composable
fun DsInputField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String = "",
    helper: String? = null,
    helperColor: Color = Ds.colors.textSub,
    isError: Boolean = false,
    singleLine: Boolean = true,
    minHeight: Dp = 52.dp,
    enabled: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    trailing: @Composable (() -> Unit)? = null,
) {
    val c = Ds.colors
    val shape = RoundedCornerShape(DsRadius.sm)
    Column(modifier.fillMaxWidth()) {
        if (label != null) {
            Text(label, style = DsType.label.copy(fontWeight = FontWeight.Bold), color = c.text)
            Spacer(Modifier.height(8.dp))
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            singleLine = singleLine,
            textStyle = DsType.body.copy(color = c.text),
            cursorBrush = SolidColor(c.point),
            keyboardOptions = keyboardOptions,
            visualTransformation = visualTransformation,
            modifier = Modifier.fillMaxWidth().semantics { if (label != null) contentDescription = label },
            decorationBox = { inner ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = minHeight).clip(shape).background(c.surfaceRaised)
                        .border(BorderStroke(1.dp, if (isError) c.danger else c.lineStrong), shape)
                        .padding(PaddingValues(horizontal = 16.dp, vertical = 14.dp)),
                    verticalAlignment = if (singleLine) Alignment.CenterVertically else Alignment.Top,
                ) {
                    Box(Modifier.weight(1f)) {
                        if (value.isEmpty()) Text(placeholder, style = DsType.body, color = c.textSub)
                        inner()
                    }
                    trailing?.invoke()
                }
            },
        )
        if (helper != null) {
            Spacer(Modifier.height(6.dp))
            Text(helper, style = DsType.caption, color = if (isError) c.danger else helperColor)
        }
    }
}

/** v3/Select 옵션 한 칸. 선택하면 color/point-tint 바탕 + color/point 테두리·라디오. */
@Composable
fun DsSelectOption(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
) {
    val c = Ds.colors
    val shape = RoundedCornerShape(DsRadius.sm)
    Row(
        modifier.fillMaxWidth().heightIn(min = 64.dp).clip(shape)
            .background(if (selected) c.pointTint else c.surfaceRaised)
            .border(if (selected) 2.dp else 1.dp, if (selected) c.point else c.line, shape)
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        DsRadio(selected)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = DsType.bodyBold, color = c.text)
            if (description != null) Text(description, style = DsType.caption, color = c.textSub)
        }
    }
}

@Composable
fun DsRadio(selected: Boolean, modifier: Modifier = Modifier) {
    val c = Ds.colors
    Box(
        modifier.size(22.dp).clip(CircleShape)
            .background(if (selected) c.point else Color.Transparent)
            .border(2.dp, if (selected) c.point else c.lineStrong, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) Box(Modifier.size(8.dp).clip(CircleShape).background(c.surfaceRaised))
    }
}

/** 회색 면 안내 박스(radius/card). */
@Composable
fun DsInfoBox(modifier: Modifier = Modifier, shape: Shape = RoundedCornerShape(DsRadius.card), content: @Composable () -> Unit) {
    Column(
        modifier.fillMaxWidth().clip(shape).background(Ds.colors.surface).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) { content() }
}

/** 상태 화면 가운데 아이콘(80 원 + 36 아이콘). */
@Composable
fun DsHeroIcon(@DrawableRes icon: Int, tint: Color, background: Color, modifier: Modifier = Modifier) {
    Box(modifier.size(80.dp).clip(CircleShape).background(background), contentAlignment = Alignment.Center) {
        DsIcon(icon, tint = tint, size = 36.dp)
    }
}

/** 이름 첫 글자 아바타(마이·프로필). [photoUrl]이 있으면 사진을 보인다. */
@Composable
fun DsAvatar(initial: String, size: Dp, modifier: Modifier = Modifier, gradient: Boolean = true, photoUrl: String? = null) {
    val c = Ds.colors
    // 마이 아바타는 Figma에서 #FFB27A → color/point 그라데이션이다(토큰 없음).
    val bg = if (gradient) Modifier.background(Brush.linearGradient(listOf(Color(0xFFFFB27A), c.point)))
    else Modifier.background(c.pointTint)
    Box(modifier.size(size).clip(CircleShape).then(bg), contentAlignment = Alignment.Center) {
        if (photoUrl.isNullOrBlank()) {
            Text(
                initial,
                style = if (size >= 80.dp) DsType.displayL else DsType.titleL,
                color = if (gradient) c.onMedia else c.pointText,
            )
        } else {
            // 프로필 사진이 있으면 이름 첫 글자 대신 사진을 둥글게 채운다.
            coil3.compose.AsyncImage(
                model = photoUrl,
                contentDescription = "프로필 사진",
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier.size(size),
            )
        }
    }
}
