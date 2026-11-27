package com.dasisiheung.android.core.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/** Figma 변수 컬렉션 "v3 · 야놀자형" (Light·Dark). 이름은 color/… 를 따른다. */
@Immutable
data class DsColors(
    val bg: Color,
    val surface: Color,
    val surfaceRaised: Color,
    val text: Color,
    val textSub: Color,
    val line: Color,
    val lineStrong: Color,
    val point: Color,
    val pointTint: Color,
    val pointText: Color,
    val onPoint: Color,
    val star: Color,
    val danger: Color,
    val onDanger: Color,
    val toastBg: Color,
    val toastText: Color,
    val toastSub: Color,
    val toastLine: Color,
    val scrim: Color,
    val shade: Color,
    val onMedia: Color,
    val onMediaSub: Color,
    val success: Color,
    val warning: Color,
    val inactive: Color,
    val warningPanel: Color,
    val warningLine: Color,
    val warningText: Color,
    val skeleton: Color,
    val skeletonShine: Color,
    val category: DsCategoryColors,
)

/** color/category/… — 홈 카테고리 아이콘 색. */
@Immutable
data class DsCategoryColors(
    val exhibit: Color,
    val workshop: Color,
    val photo: Color,
    val meetup: Color,
    val lecture: Color,
    val party: Color,
    val outdoor: Color,
    val map: Color,
)

val LightDsColors = DsColors(
    bg = Color(0xFFFFFFFF),
    surface = Color(0xFFF3F4F6),
    surfaceRaised = Color(0xFFFFFFFF),
    text = Color(0xFF111418),
    textSub = Color(0xFF5B6270),
    line = Color(0xFFE6E8EC),
    lineStrong = Color(0xFF858C99),
    point = Color(0xFFFF8C09),
    pointTint = Color(0xFFFFF1E8),
    pointText = Color(0xFFA35000),
    onPoint = Color(0xFF111418),
    star = Color(0xFFFFB400),
    danger = Color(0xFFC8281C),
    onDanger = Color(0xFFFFFFFF),
    toastBg = Color(0xFFFFFFFF),
    toastText = Color(0xFF111418),
    toastSub = Color(0xFF5B616E),
    toastLine = Color(0xFFE3E6EB),
    scrim = Color(0x73000000),
    shade = Color(0x4D000000),
    onMedia = Color(0xFFFFFFFF),
    onMediaSub = Color(0xBFFFFFFF),
    success = Color(0xFF1E7A45),
    warning = Color(0xFF8A5A00),
    inactive = Color(0xFFC4C9D0),
    warningPanel = Color(0xB3FFFFFF),
    warningLine = Color(0xFFF1E3B8),
    warningText = Color(0xFF5C4300),
    skeleton = Color(0xFFEEF0F3),
    skeletonShine = Color(0xFFF8F9FA),
    category = DsCategoryColors(
        exhibit = Color(0xFF3B5BDB),
        workshop = Color(0xFFB7791F),
        photo = Color(0xFF5F3DC4),
        meetup = Color(0xFFC92A4A),
        lecture = Color(0xFF2B8A3E),
        party = Color(0xFFC2255C),
        outdoor = Color(0xFF37853A),
        map = Color(0xFF1C7ED6),
    ),
)

val DarkDsColors = DsColors(
    bg = Color(0xFF0E0F12),
    surface = Color(0xFF1C1E23),
    surfaceRaised = Color(0xFF16181C),
    text = Color(0xFFF5F6F8),
    textSub = Color(0xFFA0A7B4),
    line = Color(0xFF2C3038),
    lineStrong = Color(0xFF686F7C),
    point = Color(0xFFFF8C09),
    pointTint = Color(0xFF3A2214),
    pointText = Color(0xFFFF8C09),
    onPoint = Color(0xFF111418),
    star = Color(0xFFFFB400),
    danger = Color(0xFFFF6B5E),
    onDanger = Color(0xFF111418),
    toastBg = Color(0xFF2C2F36),
    toastText = Color(0xFFF3F4F6),
    toastSub = Color(0xFFA9AFB9),
    toastLine = Color(0xFF40444D),
    scrim = Color(0x8C000000),
    shade = Color(0x4D000000),
    onMedia = Color(0xFFFFFFFF),
    onMediaSub = Color(0xBFFFFFFF),
    success = Color(0xFF5BD08C),
    warning = Color(0xFFF2C94C),
    inactive = Color(0xFF4A4F59),
    warningPanel = Color(0xB3141518),
    warningLine = Color(0xFF3D3418),
    warningText = Color(0xFFE8D9A8),
    skeleton = Color(0xFF2A2D33),
    skeletonShine = Color(0xFF363A42),
    category = DsCategoryColors(
        exhibit = Color(0xFF899DE9),
        workshop = Color(0xFFD4AF79),
        photo = Color(0xFF9F8BDC),
        meetup = Color(0xFFDF7F92),
        lecture = Color(0xFF80B98B),
        party = Color(0xFFDA7C9D),
        outdoor = Color(0xFF87B689),
        map = Color(0xFF77B2E6),
    ),
)

/** space/… */
object DsSpace {
    val gutter = 16.dp
    val md = 12.dp
    val sm = 8.dp
    val xs = 4.dp
}

/** radius/… —상단바는 직각이라 토큰이 없다. */
object DsRadius {
    val sm = 14.dp
    val card = 18.dp
    val field = 10.dp // kept from the pre-integration common theme
    val pill = 999.dp
}

/** [tight]는 Figma 자간 -1%(예: 12px → -0.12px). Bold 계열 일부는 자간 0이다. */
private fun style(size: Int, line: Int, weight: FontWeight, tight: Boolean = false) =
    TextStyle(
        fontSize = size.sp,
        lineHeight = line.sp,
        fontWeight = weight,
        letterSpacing = if (tight) (-0.01).em else 0.em,
    )

/** v3/… 텍스트 스타일 17종. 폰트는 Noto Sans KR (아직 미적용, 시스템 폰트 사용). */
object DsType {
    val displayL = style(26, 34, FontWeight.Bold)
    val display = style(22, 30, FontWeight.Bold, tight = true)
    val titleL = style(20, 28, FontWeight.Bold)
    val title = style(18, 26, FontWeight.Bold, tight = true)
    val headingL = style(17, 24, FontWeight.Bold)
    val price = style(17, 24, FontWeight.Bold)
    val heading = style(16, 24, FontWeight.Bold, tight = true)
    val subhead = style(15, 22, FontWeight.Bold)
    val body = style(14, 22, FontWeight.Normal, tight = true)
    val bodyStrong = style(14, 22, FontWeight.Medium, tight = true)
    val bodyMedium = bodyStrong // name used by feature-auth / feature-provider
    val bodyBold = style(14, 22, FontWeight.Bold)
    val label = style(13, 18, FontWeight.Medium, tight = true)
    val labelRegular = style(13, 18, FontWeight.Normal, tight = true)
    val labelBold = style(13, 18, FontWeight.Bold)
    val caption = style(12, 16, FontWeight.Normal, tight = true)
    val captionStrong = style(12, 16, FontWeight.Medium, tight = true)
    val captionMedium = captionStrong // name used by feature-auth / feature-provider
    val captionBold = style(12, 16, FontWeight.Bold)
}

val LocalDsColors = staticCompositionLocalOf { LightDsColors }

object Ds {
    val colors: DsColors @Composable get() = LocalDsColors.current
}

/** 화면 모드(시스템·라이트·다크)는 호출하는 쪽에서 [darkTheme]로 풀어서 넘긴다. */
@Composable
fun DasiTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val c = if (darkTheme) DarkDsColors else LightDsColors
    val scheme = (if (darkTheme) darkColorScheme() else lightColorScheme()).copy(
        primary = c.point,
        onPrimary = c.onPoint,
        primaryContainer = c.pointTint,
        onPrimaryContainer = c.pointText,
        background = c.bg,
        onBackground = c.text,
        surface = c.bg,
        onSurface = c.text,
        surfaceVariant = c.surface,
        onSurfaceVariant = c.textSub,
        surfaceContainer = c.surfaceRaised,
        outline = c.lineStrong,
        outlineVariant = c.line,
        error = c.danger,
        onError = c.onDanger,
        scrim = c.scrim,
    )
    MaterialTheme(colorScheme = scheme) {
        InterceptPlatformTextInput(interceptor = ImeCursorMoveInterceptor) {
            CompositionLocalProvider(LocalDsColors provides c, content = content)
        }
    }
}