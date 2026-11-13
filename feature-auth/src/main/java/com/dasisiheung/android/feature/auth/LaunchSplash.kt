package com.dasisiheung.android.feature.auth

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.dasisiheung.android.core.ui.DasiTheme
import com.dasisiheung.android.core.ui.Ds
import com.dasisiheung.android.core.ui.DsAppIcon
import com.dasisiheung.android.core.ui.DsType
import kotlin.math.max
import kotlin.math.roundToInt

// ---- COM-00 스플래시 (802:12826 / Dark 802:12851) · 런칭 애니메이션 ----
// Keyframes come from the Figma motion file HChP10s3XioZNDgbBnIc5C ("COM-00 런칭 애니메이션", Light 1:2 / Dark 5:2);
// times below are seconds. Burst = 112 circle #FF8C09 @18 %, spinner = r7 270° clockwise arc from 3 o'clock,
// stroke 2 round — both drawn natively, no asset needed (checked against the exported SVGs).

internal const val SPLASH_SECONDS = 2f

/** Figma EASE_OUT = CSS ease-out (identical to Compose's EaseOut; spelled out so the source matches the spec). */
private val FigmaEaseOut = CubicBezierEasing(0f, 0f, 0.58f, 1f)

/** Figma EASE_OUT_BACK as exported for the icon pop (not Compose's EaseOutBack, which overshoots more). */
private val FigmaEaseOutBack = CubicBezierEasing(0.45f, 1.45f, 0.8f, 1f)

/** Eased 0→1 progress of a keyframe segment [start, end] at time [t]; holds 0 before and 1 after, like Figma. */
internal fun splashPhase(t: Float, start: Float, end: Float, easing: Easing = FigmaEaseOut): Float =
    easing.transform(((t - start) / (end - start)).coerceIn(0f, 1f))

/** Every animated value of the timeline at time t (s). Kept pure so the Figma keyframes are unit-tested. */
internal object SplashMotion {
    fun burstScale(t: Float) = 1f + 1.6f * splashPhase(t, 0.2f, 1.0f)
    fun burstAlpha(t: Float) = if (t < 0.3f) splashPhase(t, 0.2f, 0.3f, LinearEasing) else 1f - splashPhase(t, 0.3f, 1.0f)
    fun iconScale(t: Float) = 0.6f + 0.4f * splashPhase(t, 0f, 0.6f, FigmaEaseOutBack)
    fun iconAlpha(t: Float) = splashPhase(t, 0f, 0.3f)
    fun taglineAlpha(t: Float) = splashPhase(t, 0.45f, 0.9f)
    /** Upward offset in dp. */
    fun taglineRise(t: Float) = 12f * (1f - splashPhase(t, 0.45f, 0.9f))
    fun loadingAlpha(t: Float) = splashPhase(t, 0.8f, 1.1f)
    fun footerAlpha(t: Float) = splashPhase(t, 0.9f, 1.2f)
    /** Clockwise degrees, 450°/s from 0.8 s (Figma: -540° over 0.8–2.0 s). */
    fun spinnerDegrees(t: Float) = 450f * (t - 0.8f).coerceAtLeast(0f)
}

/** Time left after a restore, so a rotation mid-splash continues instead of replaying 2 s. */
internal fun splashRemainingMillis(played: Float): Int = ((SPLASH_SECONDS - played) * 1000).roundToInt().coerceAtLeast(0)

/** Vertical placement inside the safe area, all in px. */
internal data class SplashPlacement(val groupY: Int, val footerY: Int, val height: Int)

/**
 * Figma reference (360x780 frame, top 24 dp = status bar, no bottom inset → safe area 756 dp tall): icon group at
 * safe y 224, footer at 700 with 40 below, i.e. the free height splits 224 : 240 above/below the group. Other heights
 * keep that ratio; when space runs out each gap keeps [minGap] and the content grows past the viewport (scrolls)
 * instead of overlapping.
 */
internal fun splashPlacement(viewport: Int, group: Int, footer: Int, bottomMargin: Int, minGap: Int): SplashPlacement {
    val free = viewport - group - footer - bottomMargin
    val top = max(minGap, (free * 224f / 464f).roundToInt())
    val below = max(minGap, free - (free * 224f / 464f).roundToInt())
    val footerY = top + group + below
    return SplashPlacement(top, footerY, max(viewport, footerY + footer + bottomMargin))
}

/**
 * Launch animation over the startup host: the icon pops in with an orange burst, the tagline rises, then the loading
 * row and footer fade in. [onFinished] runs once the 2 s timeline (Docs rule: auto-advance 1.5–2 s) has played.
 * Progress is saved, so a configuration change resumes rather than restarts. The host must not compose anything under
 * it (MainActivity waits for the fade-out). With system animations off, Compose completes the tween at once and the
 * splash hands off immediately.
 */
@Composable
fun LaunchSplash(version: String, onFinished: () -> Unit) {
    val c = Ds.colors
    var played by rememberSaveable { mutableFloatStateOf(0f) }
    val time = remember { Animatable(played) }
    LaunchedEffect(Unit) {
        time.animateTo(SPLASH_SECONDS, tween(splashRemainingMillis(time.value), easing = LinearEasing)) { played = value }
        onFinished()
    }
    // Every animated value is read inside graphicsLayer/draw lambdas, so the timeline redraws without recomposing.
    val t = { time.value }
    BoxWithConstraints(Modifier.fillMaxSize().background(c.bg).safeDrawingPadding()) {
        val viewport = constraints.maxHeight
        Layout(
            modifier = Modifier.verticalScroll(rememberScrollState()),
            content = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                    Box(contentAlignment = Alignment.Center) {
                        Box(
                            Modifier.size(112.dp)
                                .graphicsLayer { scaleX = SplashMotion.burstScale(t()); scaleY = scaleX; alpha = SplashMotion.burstAlpha(t()) }
                                .background(c.point.copy(alpha = 0.18f), CircleShape),
                        )
                        Box(Modifier.graphicsLayer { scaleX = SplashMotion.iconScale(t()); scaleY = scaleX; alpha = SplashMotion.iconAlpha(t()) }) {
                            DsAppIcon(112.dp)
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Text(
                        "비어 있던 시흥의 상가를\n창작과 활기로 다시 채워요",
                        style = DsType.body, color = c.textSub, textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().graphicsLayer {
                            alpha = SplashMotion.taglineAlpha(t()); translationY = SplashMotion.taglineRise(t()).dp.toPx()
                        },
                    )
                    Spacer(Modifier.height(48.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.graphicsLayer { alpha = SplashMotion.loadingAlpha(t()) },
                    ) {
                        Canvas(Modifier.size(16.dp).graphicsLayer { rotationZ = SplashMotion.spinnerDegrees(t()) }) {
                            val w = 2.dp.toPx()
                            drawArc(c.point, 0f, 270f, false, topLeft = Offset(w / 2, w / 2), size = Size(size.width - w, size.height - w), style = Stroke(w, cap = StrokeCap.Round))
                        }
                        // Wraps instead of pushing past the edge at large font scales.
                        Text("공간 정보를 불러오는 중", style = DsType.caption, color = c.textSub, modifier = Modifier.weight(1f, fill = false))
                    }
                }
                Text(
                    "시흥시 유휴 상가 활성화 프로젝트 · v$version",
                    style = DsType.caption, color = c.textSub, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).graphicsLayer { alpha = SplashMotion.footerAlpha(t()) },
                )
            },
        ) { measurables, constraints ->
            val loose = Constraints(maxWidth = constraints.maxWidth)
            val group = measurables[0].measure(loose)
            val footer = measurables[1].measure(loose)
            val p = splashPlacement(viewport, group.height, footer.height, bottomMargin = 40.dp.roundToPx(), minGap = 16.dp.roundToPx())
            layout(constraints.maxWidth, p.height) {
                group.place(0, p.groupY)
                footer.place(0, p.footerY)
            }
        }
    }
}

@Preview(widthDp = 360, heightDp = 780)
@Composable
private fun LaunchSplashPreview() = DasiTheme { LaunchSplash("1.0.0") {} }
