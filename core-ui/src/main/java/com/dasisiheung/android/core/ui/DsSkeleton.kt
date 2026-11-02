package com.dasisiheung.android.core.ui

import android.provider.Settings
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** 시스템 '애니메이션 삭제'가 켜져 있으면 true. 반짝임·전환을 끈다. */
@Composable
fun rememberReduceMotion(): Boolean {
    val context = LocalContext.current
    return remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}

enum class DsSkeletonShape { Line, Box, Circle }

/** v3/Skeleton. 바탕 color/skeleton, 1.2초마다 왼쪽→오른쪽 반짝임(color/skeleton-shine). */
@Composable
fun DsSkeleton(modifier: Modifier, shape: DsSkeletonShape = DsSkeletonShape.Line) {
    val c = Ds.colors
    val clip: Shape = when (shape) {
        DsSkeletonShape.Circle -> CircleShape
        DsSkeletonShape.Line -> RoundedCornerShape(DsRadius.pill)
        DsSkeletonShape.Box -> RoundedCornerShape(DsRadius.sm)
    }
    val reduce = rememberReduceMotion()
    val progress by rememberInfiniteTransition(label = "shine").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1200, easing = LinearEasing), RepeatMode.Restart),
        label = "shine",
    )
    Box(
        modifier.clip(clip).background(c.skeleton).drawWithContent {
            if (!reduce) {
                val w = size.width
                val x = -w + progress * 2 * w
                drawRect(
                    Brush.linearGradient(
                        listOf(Color.Transparent, c.skeletonShine, Color.Transparent),
                        start = Offset(x, 0f),
                        end = Offset(x + w, 0f),
                    ),
                )
            }
        },
    )
}

/** v3/Skeleton · ListRow. 원형 48 + 글 2줄. 목록 하나는 「불러오는 중」으로 묶어 읽힌다. */
@Composable
fun DsSkeletonListRow(modifier: Modifier = Modifier, avatar: Dp = 48.dp) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        DsSkeleton(Modifier.size(avatar), DsSkeletonShape.Circle)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            DsSkeleton(Modifier.fillMaxWidth(0.6f).height(12.dp))
            DsSkeleton(Modifier.fillMaxWidth(0.9f).height(12.dp))
        }
    }
}

/** 스켈레톤 묶음을 스크린리더에 「불러오는 중」 하나로 읽힌다. */
fun Modifier.dsLoadingSemantics() = clearAndSetSemantics { contentDescription = "불러오는 중" }
