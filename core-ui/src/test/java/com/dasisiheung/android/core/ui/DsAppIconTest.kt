package com.dasisiheung.android.core.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import kotlin.math.max
import kotlin.math.min
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DsAppIconTest {
    private fun wcagContrast(a: Color, b: Color): Float {
        val lumA = a.luminance()
        val lumB = b.luminance()
        return (max(lumA, lumB) + 0.05f) / (min(lumA, lumB) + 0.05f)
    }

    @Test
    fun lightThemeUsesWhitePlate() {
        assertEquals(Color(0xFFFFFFFF), appIconPlateColor(LightDsColors))
    }

    @Test
    fun darkThemeUsesHighContrastLightPlate() {
        val plate = appIconPlateColor(DarkDsColors)
        assertEquals(Color(0xFFF5F6F8), plate)

        val charcoalWordmark = Color(0xFF2E3236)
        val navyWordmark = Color(0xFF1E3D7B)
        assertTrue(wcagContrast(charcoalWordmark, plate) >= 7.0f)
        assertTrue(wcagContrast(navyWordmark, plate) >= 7.0f)
    }
}
