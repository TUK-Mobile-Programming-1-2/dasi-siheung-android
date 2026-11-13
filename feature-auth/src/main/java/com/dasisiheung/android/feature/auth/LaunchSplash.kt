package com.dasisiheung.android.feature.auth

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.EaseOutBack
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.dasisiheung.android.core.ui.DasiTheme
import com.dasisiheung.android.core.ui.Ds
import com.dasisiheung.android.core.ui.DsAppIcon
import com.dasisiheung.android.core.ui.DsType

// ---- COM-00 스플래시 (802:12826 / Dark 802:12851) · 런칭 애니메이션 ----
// Keyframes come from the Figma motion file HChP10s3XioZNDgbBnIc5C ("COM-00 런칭 애니메이션"); times below are seconds.

internal const val SPLASH_SECONDS = 2f

/** Eased 0→1 progress of a keyframe segment [start, end] at time [t]; holds 0 before and 1 after, like Figma. */
internal fun splashPhase(t: Float, start: Float, end: Float, easing: Easing = EaseOut): Float =
    easing.transform(((t - start) / (end - start)).coerceIn(0f, 1f))

/**
 * Launch animation over the startup host: the icon pops in with an orange burst, the tagline rises, then the loading
 * row and footer fade in. [onFinished] runs once the 2 s timeline (Docs rule: auto-advance 1.5–2 s) has played.
 * With system animations off, Compose completes the tween at once and the splash hands off immediately.
 */
@Composable
fun LaunchSplash(version: String, onFinished: () -> Unit) {
    val c = Ds.colors
    val time = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        time.animateTo(SPLASH_SECONDS, tween((SPLASH_SECONDS * 1000).toInt(), easing = LinearEasing))
        onFinished()
    }
    // Every animated value is read inside graphicsLayer/draw lambdas, so the timeline redraws without recomposing.
    val t = { time.value }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxSize().background(c.bg).safeDrawingPadding().padding(horizontal = 16.dp),
    ) {
        Spacer(Modifier.weight(1f))
        Box(contentAlignment = Alignment.Center) {
            Box(
                Modifier.size(112.dp)
                    .graphicsLayer {
                        val grow = splashPhase(t(), 0.2f, 1.0f)
                        scaleX = 1f + 1.6f * grow; scaleY = scaleX
                        alpha = if (t() < 0.3f) splashPhase(t(), 0.2f, 0.3f, LinearEasing) else 1f - splashPhase(t(), 0.3f, 1.0f)
                    }
                    .background(c.point.copy(alpha = 0.18f), CircleShape),
            )
            Box(
                Modifier.graphicsLayer {
                    scaleX = 0.6f + 0.4f * splashPhase(t(), 0f, 0.6f, EaseOutBack); scaleY = scaleX
                    alpha = splashPhase(t(), 0f, 0.3f)
                },
            ) { DsAppIcon(112.dp) }
        }
        Spacer(Modifier.height(16.dp))
        Text(
            "비어 있던 시흥의 상가를\n창작과 활기로 다시 채워요",
            style = DsType.body, color = c.textSub, textAlign = TextAlign.Center,
            modifier = Modifier.graphicsLayer {
                val p = splashPhase(t(), 0.45f, 0.9f)
                alpha = p; translationY = 12.dp.toPx() * (1f - p)
            },
        )
        Spacer(Modifier.height(48.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.graphicsLayer { alpha = splashPhase(t(), 0.8f, 1.1f) },
        ) {
            // 270° arc turning clockwise at 450°/s (Figma: -540° over 0.8–2.0 s).
            Canvas(Modifier.size(16.dp).graphicsLayer { rotationZ = 450f * (t() - 0.8f).coerceAtLeast(0f) }) {
                val w = 2.dp.toPx()
                drawArc(c.point, 0f, 270f, false, topLeft = Offset(w / 2, w / 2), size = Size(size.width - w, size.height - w), style = Stroke(w, cap = StrokeCap.Round))
            }
            Text("공간 정보를 불러오는 중", style = DsType.caption, color = c.textSub)
        }
        Spacer(Modifier.weight(1f))
        Text(
            "시흥시 유휴 상가 활성화 프로젝트 · v$version",
            style = DsType.caption, color = c.textSub, textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(bottom = 40.dp).graphicsLayer { alpha = splashPhase(t(), 0.9f, 1.2f) },
        )
    }
}

@Preview
@Composable
private fun LaunchSplashPreview() = DasiTheme { LaunchSplash("1.0.0") {} }
