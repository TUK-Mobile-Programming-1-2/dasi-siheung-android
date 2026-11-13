package com.dasisiheung.android.feature.auth

import androidx.compose.animation.core.LinearEasing
import org.junit.Assert.assertEquals
import org.junit.Test

class LaunchSplashTest {
    @Test fun phaseHoldsOutsideItsSegmentLikeFigmaKeyframes() {
        assertEquals(0f, splashPhase(0.1f, 0.45f, 0.9f), 0f)
        assertEquals(1f, splashPhase(SPLASH_SECONDS, 0.45f, 0.9f), 0f)
        assertEquals(0.5f, splashPhase(0.25f, 0.2f, 0.3f, LinearEasing), 1e-4f)
    }
}
