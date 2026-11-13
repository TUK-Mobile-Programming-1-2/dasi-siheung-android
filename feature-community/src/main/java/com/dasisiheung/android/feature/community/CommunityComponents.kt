package com.dasisiheung.android.feature.community

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dasisiheung.android.core.ui.Ds
import com.dasisiheung.android.core.ui.DsIcon
import com.dasisiheung.android.core.ui.DsRadius
import com.dasisiheung.android.core.ui.DsSkeleton
import com.dasisiheung.android.core.ui.DsSkeletonShape
import com.dasisiheung.android.core.ui.DsType
import com.dasisiheung.android.core.ui.dsClickable
import com.dasisiheung.android.core.ui.R as UiR

/*
 * 04 커뮤니티 화면들이 같이 쓰는 작은 부품.
 */

/** 꼬리표 알약(tag · 정왕 등): color/surface 바탕 + color/text-sub Caption Strong, 좌우 8 · 위아래 3. */
@Composable
internal fun PostTag(text: String, modifier: Modifier = Modifier) {
    Text(
        text, style = DsType.captionStrong, color = Ds.colors.textSub, maxLines = 1,
        modifier = modifier.clip(CircleShape).background(Ds.colors.surface).padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

/** 거래 방식 알약(pill · 양도): color/point-tint 바탕 + color/point-text Caption Bold. 전체 피드에서만 쓴다. */
@Composable
internal fun TradeTag(text: String, modifier: Modifier = Modifier) {
    Text(
        text, style = DsType.captionBold, color = Ds.colors.pointText, maxLines = 1,
        modifier = modifier.clip(CircleShape).background(Ds.colors.pointTint).padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

/**
 * 게시글 사진 자리(photo placeholder). 첨부 사진이 없을 때 시안처럼 그라데이션 + 그림 문자를 그린다.
 * 실제 앱은 첨부 사진을 Coil AsyncImage로 불러온다.
 */
@Composable
internal fun PostThumb(emoji: String, colors: Pair<Long, Long>, size: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier.size(size).clip(RoundedCornerShape(12.dp))
            .background(Brush.linearGradient(listOf(Color(colors.first), Color(colors.second)))),
        contentAlignment = Alignment.Center,
    ) {
        Text(emoji, fontSize = 33.sp, color = Ds.colors.onMediaSub, modifier = Modifier.clearAndSetSemantics {})
    }
}

/** 이름 첫 글자 아바타. 글쓴이(36)는 color/point-tint, 댓글(32)은 color/surface 바탕. */
@Composable
internal fun InitialAvatar(name: String, size: Dp, highlighted: Boolean, modifier: Modifier = Modifier) {
    val c = Ds.colors
    Box(
        modifier.size(size).clip(CircleShape).background(if (highlighted) c.pointTint else c.surface).clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        Text(name.take(1), style = DsType.captionStrong, color = if (highlighted) c.pointText else c.textSub)
    }
}

/** 회색 안내 줄(trade-note): 아이콘 + Caption. */
@Composable
internal fun InfoNote(
    text: String,
    @DrawableRes icon: Int,
    iconSize: Dp,
    corner: Dp,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(corner)).background(Ds.colors.surface)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        DsIcon(icon, tint = Ds.colors.textSub, size = iconSize)
        Text(text, style = DsType.caption, color = Ds.colors.textSub, modifier = Modifier.weight(1f))
    }
}

/** 글쓰기 버튼 모양. 전체 피드는 검정 알약(48), 분류 피드는 주황 알약(52)이다. */
enum class WriteFabStyle { Dark, Point }

/**
 * fab · 글쓰기. Figma 구현 메모: 스크롤을 내리면 아이콘만 남게 줄어든다([expanded]).
 */
@Composable
internal fun WriteFab(
    style: WriteFabStyle,
    expanded: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = Ds.colors
    val dark = style == WriteFabStyle.Dark
    val (bg, fg) = if (dark) c.text to c.bg else c.point to c.onPoint
    val height = if (dark) 48.dp else 52.dp
    val iconSize = if (dark) 18.dp else 20.dp
    Row(
        modifier.height(height)
            .shadow(if (dark) 16.dp else 12.dp, CircleShape, ambientColor = Color.Black.copy(alpha = 0.2f), spotColor = Color.Black.copy(alpha = 0.2f))
            .clip(CircleShape).background(bg)
            .dsClickable(onClick = onClick, onClickLabel = "글쓰기")
            .semantics { contentDescription = "글쓰기" }
            // 펼침: 시안 여백(왼쪽 18 · 오른쪽 20/18). 접힘: 아이콘만 남는 원(가로 = 높이).
            .padding(
                start = if (expanded) 18.dp else (height - iconSize) / 2,
                end = if (expanded) (if (dark) 20.dp else 18.dp) else (height - iconSize) / 2,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DsIcon(if (dark) UiR.drawable.ic_pencil else UiR.drawable.ic_edit_20, tint = fg, size = iconSize)
        AnimatedVisibility(expanded, enter = fadeIn() + expandHorizontally(), exit = fadeOut() + shrinkHorizontally()) {
            Row {
                Spacer(Modifier.width(6.dp))
                Text("글쓰기", style = if (dark) DsType.labelBold else DsType.heading, color = fg, modifier = Modifier.clearAndSetSemantics {})
            }
        }
    }
}

/** 피드 글 한 줄 자리 스켈레톤(꼬리표 · 제목 · 요약 · 메타). */
@Composable
internal fun SkeletonPostRow(modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        DsSkeleton(Modifier.width(96.dp).height(20.dp), DsSkeletonShape.Box)
        DsSkeleton(Modifier.fillMaxWidth(0.8f).height(18.dp))
        DsSkeleton(Modifier.fillMaxWidth(0.6f).height(14.dp))
        DsSkeleton(Modifier.width(120.dp).height(12.dp))
    }
}

/** 상세·글쓰기 공통: 첨부 사진 한 장 자리(radius/card). [onClick]이 있으면 눌러서 크게 볼 수 있다. */
@Composable
internal fun PhotoBox(label: String, modifier: Modifier = Modifier, url: String? = null, onClick: (() -> Unit)? = null) {
    Box(
        modifier.fillMaxWidth().height(180.dp).clip(RoundedCornerShape(DsRadius.card)).background(Ds.colors.surface)
            .then(if (onClick != null && url != null) Modifier.dsClickable(onClickLabel = "사진 크게 보기", onClick = onClick) else Modifier)
            .semantics { contentDescription = label },
    ) {
        if (url != null) coil3.compose.AsyncImage(model = url, contentDescription = label, contentScale = androidx.compose.ui.layout.ContentScale.Crop, modifier = Modifier.fillMaxWidth().height(180.dp))
    }
}

/**
 * 사진 크게 보기: 화면 가득 원본 비율(잘리지 않게)로 보여 주고, 여러 장이면 좌우로 넘긴다.
 * 사진을 한 번 누르거나 닫기 버튼, 뒤로 가기로 닫는다.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun PhotoViewer(urls: List<String>, startIndex: Int, onDismiss: () -> Unit) {
    if (urls.isEmpty()) return
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
    ) {
        val pager = androidx.compose.foundation.pager.rememberPagerState(initialPage = startIndex.coerceIn(0, urls.lastIndex)) { urls.size }
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            androidx.compose.foundation.pager.HorizontalPager(pager, Modifier.fillMaxSize()) { page ->
                coil3.compose.AsyncImage(
                    model = urls[page],
                    contentDescription = "사진 ${page + 1}/${urls.size}",
                    contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().dsClickable(role = null, onClickLabel = "닫기", onClick = onDismiss),
                )
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 12.dp).statusBarsPadding(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                com.dasisiheung.android.core.ui.DsIconButton(UiR.drawable.ic_close, contentDescription = "닫기", onClick = onDismiss, tint = Color.White)
                Spacer(Modifier.weight(1f))
                if (urls.size > 1) Text("${pager.currentPage + 1} / ${urls.size}", style = DsType.label, color = Color.White)
                Spacer(Modifier.width(12.dp))
            }
        }
    }
}

