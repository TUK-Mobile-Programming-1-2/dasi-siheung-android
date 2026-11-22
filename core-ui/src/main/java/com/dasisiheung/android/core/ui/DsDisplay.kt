package com.dasisiheung.android.core.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
fun DsIcon(@DrawableRes icon: Int, modifier: Modifier = Modifier, tint: Color = Ds.colors.text, size: Dp = 24.dp) {
    Icon(painterResource(icon), contentDescription = null, modifier = modifier.size(size), tint = tint)
}

/** v3/Badge. 기본은 color/surface 바탕 + color/text 글자, 높이 20. 상태 배지는 [color]·[background] 로 톤을 바꾼다. */
@Composable
fun DsBadge(text: String, modifier: Modifier = Modifier, color: Color = Ds.colors.text, background: Color = Ds.colors.surface) {
    Box(
        modifier.heightIn(min = 20.dp).clip(CircleShape).background(background).padding(horizontal = 8.dp, vertical = 2.dp),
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
