package com.dasisiheung.android.feature.auth

import androidx.compose.animation.core.LinearEasing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LaunchSplashTest {
    private val eps = 1e-3f

    @Test fun phaseHoldsOutsideItsSegmentLikeFigmaKeyframes() {
        assertEquals(0f, splashPhase(0.1f, 0.45f, 0.9f), 0f)
        assertEquals(1f, splashPhase(SPLASH_SECONDS, 0.45f, 0.9f), 0f)
        assertEquals(0.5f, splashPhase(0.25f, 0.2f, 0.3f, LinearEasing), 1e-4f)
        // Figma EASE_OUT is CSS ease-out (0,0,0.58,1): 0.6846 at the midpoint (independent bezier solve).
        assertEquals(0.6846f, splashPhase(0.5f, 0f, 1f), eps)
    }

    @Test fun keyframesMatchFigmaMotionFile() = with(SplashMotion) {
        assertEquals(1f, burstScale(0.2f), 0f); assertEquals(2.6f, burstScale(1.0f), eps)
        assertEquals(0f, burstAlpha(0.2f), 0f); assertEquals(0.5f, burstAlpha(0.25f), eps)
        assertEquals(1f, burstAlpha(0.3f), eps); assertEquals(0f, burstAlpha(1.0f), eps)
        assertEquals(0.6f, iconScale(0f), 0f); assertEquals(1f, iconScale(0.6f), eps)
        assertEquals(0f, iconAlpha(0f), 0f); assertEquals(1f, iconAlpha(0.3f), eps)
        assertEquals(0f, taglineAlpha(0.45f), 0f); assertEquals(12f, taglineRise(0.45f), 0f)
        assertEquals(1f, taglineAlpha(0.9f), eps); assertEquals(0f, taglineRise(0.9f), eps)
        assertEquals(0f, loadingAlpha(0.8f), 0f); assertEquals(1f, loadingAlpha(1.1f), eps)
        assertEquals(0f, footerAlpha(0.9f), 0f); assertEquals(1f, footerAlpha(1.2f), eps)
        assertEquals(0f, spinnerDegrees(0.8f), 0f); assertEquals(540f, spinnerDegrees(SPLASH_SECONDS), eps)
    }

    @Test fun iconPopUsesTheFigmaCurveNotComposeEaseOutBack() {
        // cubic-bezier(0.45,1.45,0.8,1): 0.995 at 0.3 s, peak ≈ 1.026. Compose EaseOutBack would give 1.035 here.
        assertEquals(0.995f, SplashMotion.iconScale(0.3f), 2e-3f)
        val peak = (0..600).maxOf { SplashMotion.iconScale(it / 1000f) }
        assertTrue("overshoots like the design", peak in 1.02f..1.03f)
    }

    @Test fun restoredProgressResumesInsteadOfReplaying() {
        assertEquals(2000, splashRemainingMillis(0f))
        assertEquals(750, splashRemainingMillis(1.25f)) // rotated at 1.25 s: only the rest plays
        assertEquals(0, splashRemainingMillis(SPLASH_SECONDS))
        assertEquals(0, splashRemainingMillis(2.5f))
    }

    @Test fun referenceFramePutsIconAt248AndFooterAt724() {
        // 360x780 frame, 24 dp status bar, safe area 756; group = 112 + 16 + 44 + 48 + 16; footer 16; density 1.
        val p = splashPlacement(viewport = 756, group = 236, footer = 16, bottomMargin = 40, minGap = 16)
        assertEquals(248, 24 + p.groupY)
        assertEquals(724, 24 + p.footerY)
        assertEquals(756, p.height)
    }

    @Test fun shortScreensAndLargeFontsNeverOverlapAndScroll() {
        // Landscape-ish safe height with fontScale ~2 text.
        val p = splashPlacement(viewport = 300, group = 296, footer = 32, bottomMargin = 40, minGap = 16)
        assertEquals(16, p.groupY)
        assertTrue("footer below the group", p.footerY >= p.groupY + 296 + 16)
        assertEquals(p.footerY + 32 + 40, p.height)
        assertTrue("content scrolls past the viewport", p.height > 300)
        // Tall screen keeps the 224 : 240 split and pins the footer 40 above the bottom.
        val tall = splashPlacement(viewport = 900, group = 236, footer = 16, bottomMargin = 40, minGap = 16)
        assertEquals(900 - 40 - 16, tall.footerY)
        assertNear(((900 - 236 - 16 - 40) * 224f / 464f).toInt(), tall.groupY, 1)
    }

    private fun assertNear(expected: Int, actual: Int, tolerance: Int) = assertTrue("$actual ≈ $expected", kotlin.math.abs(expected - actual) <= tolerance)
}
