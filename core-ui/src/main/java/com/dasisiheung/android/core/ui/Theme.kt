package com.dasisiheung.android.core.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/** Figma variable collection "v3 · 야놀자형" (Light·Dark), names follow color/…. */
@Immutable
data class DsColors(
    val bg: Color, val surface: Color, val surfaceRaised: Color,
    val text: Color, val textSub: Color, val line: Color, val lineStrong: Color,
    val point: Color, val pointTint: Color, val pointText: Color, val onPoint: Color,
    val star: Color, val danger: Color, val onDanger: Color, val success: Color,
    val toastBg: Color, val toastText: Color, val toastSub: Color, val toastLine: Color,
    val scrim: Color,
)

val LightDsColors = DsColors(
    bg = Color(0xFFFFFFFF), surface = Color(0xFFF3F4F6), surfaceRaised = Color(0xFFFFFFFF),
    text = Color(0xFF111418), textSub = Color(0xFF5B6270), line = Color(0xFFE6E8EC), lineStrong = Color(0xFF858C99),
    point = Color(0xFFFF8C09), pointTint = Color(0xFFFFF1E8), pointText = Color(0xFFA35000), onPoint = Color(0xFF111418),
    star = Color(0xFFFFB400), danger = Color(0xFFC8281C), onDanger = Color(0xFFFFFFFF), success = Color(0xFF1E7A45),
    toastBg = Color(0xFFFFFFFF), toastText = Color(0xFF111418), toastSub = Color(0xFF5B616E), toastLine = Color(0xFFE3E6EB),
    scrim = Color(0x73000000),
)

val DarkDsColors = DsColors(
    bg = Color(0xFF0E0F12), surface = Color(0xFF1C1E23), surfaceRaised = Color(0xFF16181C),
    text = Color(0xFFF5F6F8), textSub = Color(0xFFA0A7B4), line = Color(0xFF2C3038), lineStrong = Color(0xFF686F7C),
    point = Color(0xFFFF8C09), pointTint = Color(0xFF3A2214), pointText = Color(0xFFFF8C09), onPoint = Color(0xFF111418),
    star = Color(0xFFFFB400), danger = Color(0xFFFF6B5E), onDanger = Color(0xFF111418), success = Color(0xFF5BD08C),
    toastBg = Color(0xFF2C2F36), toastText = Color(0xFFF3F4F6), toastSub = Color(0xFFA9AFB9), toastLine = Color(0xFF40444D),
    scrim = Color(0x8C000000),
)

object DsRadius {
    val sm = 14.dp
    val card = 18.dp
    val field = 10.dp
}

private fun style(size: Int, line: Int, weight: FontWeight) =
    TextStyle(fontSize = size.sp, lineHeight = line.sp, fontWeight = weight, letterSpacing = (-0.01).em)

object DsType {
    val display = style(22, 30, FontWeight.Bold)
    val title = style(18, 26, FontWeight.Bold)
    val heading = style(16, 24, FontWeight.Bold)
    val body = style(14, 22, FontWeight.Normal)
    val bodyMedium = style(14, 22, FontWeight.Medium)
    val label = style(13, 18, FontWeight.Medium)
    val caption = style(12, 16, FontWeight.Normal)
    val captionMedium = style(12, 16, FontWeight.Medium)
}

val LocalDsColors = staticCompositionLocalOf { LightDsColors }

object Ds {
    val colors: DsColors @Composable get() = LocalDsColors.current
}

/** App theme. Screen-mode setting UI is out of scope here; callers may pass [darkTheme]. */
@Composable
fun DasiTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val c = if (darkTheme) DarkDsColors else LightDsColors
    val scheme = (if (darkTheme) darkColorScheme() else lightColorScheme()).copy(
        primary = c.point, onPrimary = c.onPoint, primaryContainer = c.pointTint, onPrimaryContainer = c.pointText,
        background = c.bg, onBackground = c.text, surface = c.bg, onSurface = c.text,
        surfaceVariant = c.surface, onSurfaceVariant = c.textSub, surfaceContainer = c.surfaceRaised,
        outline = c.lineStrong, outlineVariant = c.line, error = c.danger, onError = c.onDanger, scrim = c.scrim,
    )
    MaterialTheme(colorScheme = scheme) {
        CompositionLocalProvider(LocalDsColors provides c, content = content)
    }
}
