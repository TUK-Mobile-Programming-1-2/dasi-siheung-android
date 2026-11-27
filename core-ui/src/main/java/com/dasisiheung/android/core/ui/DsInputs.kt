package com.dasisiheung.android.core.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp

/** v3/Chip. 시각 높이 40, 터치 영역 최소 48, 알약. Selected = color/text 바탕 + color/bg 글자. */
@Composable
fun DsChip(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = Ds.colors
    Box(
        modifier
            .heightIn(min = 48.dp)
            .selectable(selected = selected, onClick = onClick, role = Role.Tab),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .heightIn(min = 40.dp)
                .clip(CircleShape)
                .background(if (selected) c.text else c.surfaceRaised)
                .then(if (selected) Modifier else Modifier.border(1.dp, c.line, CircleShape))
                .padding(horizontal = DsSpace.gutter, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(label, style = DsType.label, color = if (selected) c.bg else c.text, maxLines = 1)
        }
    }
}

/**
 * 설정 > 화면 모드처럼 하나만 고르는 세그먼트. 트랙 color/surface, 옵션 높이 최소 48.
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
                Modifier.weight(1f).heightIn(min = 48.dp).clip(CircleShape)
                    .background(if (selected) c.text else Color.Transparent)
                    .selectable(selected = selected, onClick = { onSelect(i) }, role = Role.RadioButton)
                    .padding(horizontal = 8.dp, vertical = 8.dp),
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
