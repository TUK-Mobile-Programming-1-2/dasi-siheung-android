package com.dasisiheung.android.feature.provider

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dasisiheung.android.core.ui.Ds
import com.dasisiheung.android.core.ui.DsColors
import com.dasisiheung.android.core.ui.DsType
import androidx.compose.ui.unit.em
import java.text.NumberFormat
import java.time.format.DateTimeFormatter
import java.util.Locale

// Bold variants missing from DsType (Figma v3 Caption Bold / Label Bold / Subhead / Body Bold).
internal fun t(size: Int, line: Int, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontSize = size.sp, lineHeight = line.sp, fontWeight = weight, letterSpacing = (-0.01).em)
internal val Subhead = t(15, 22, FontWeight.Bold)
internal val LabelBold = t(13, 18, FontWeight.Bold)
internal val CaptionBold = t(12, 16, FontWeight.Bold)
internal val BodyBold = t(14, 22, FontWeight.Bold)

internal val won = NumberFormat.getInstance(Locale.KOREA)
internal val md = DateTimeFormatter.ofPattern("MM.dd")
internal val ymd = DateTimeFormatter.ofPattern("yyyy.MM.dd")
internal fun SpaceRequest.period() = "${md.format(start)} ~ ${md.format(end)}"
internal val PillShape = RoundedCornerShape(999.dp)

/** Drawables are single-colour light-mode strokes; tint from tokens so dark mode stays legible. */
@Composable
internal fun Icon(@DrawableRes id: Int, size: Int, contentDescription: String? = null) {
    val c = Ds.colors
    val tint = when (id) {
        R.drawable.provider_ic_alert -> c.warning
        R.drawable.provider_ic_bell_small, R.drawable.provider_ic_chat -> c.pointText
        R.drawable.provider_ic_plus -> c.point
        R.drawable.provider_ic_calendar, R.drawable.provider_ic_edit, R.drawable.provider_ic_info,
        R.drawable.provider_ic_right, R.drawable.provider_ic_upload -> c.textSub
        else -> c.text
    }
    Image(painterResource(id), contentDescription, Modifier.size(size.dp), colorFilter = ColorFilter.tint(tint))
}

@Composable
internal fun Pill(text: String, bg: Color, fg: Color) =
    Text(text, style = CaptionBold, color = fg, modifier = Modifier.clip(PillShape).background(bg).padding(horizontal = 10.dp, vertical = 4.dp))

/** Figma draws 44dp card buttons; height is raised to the 48dp minimum touch target. */
@Composable
internal fun Btn(
    text: String, bg: Color, fg: Color, modifier: Modifier = Modifier, height: Int = 48, radius: Int = 12,
    style: TextStyle = CaptionBold, border: Color? = null, enabled: Boolean = true, onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(radius.dp)
    Box(
        // alpha first: the button draws in its own layer, so one that appears when the state changes is drawn whole (issue #66).
        modifier.alpha(if (enabled) 1f else 0.45f).heightIn(min = maxOf(height, 48).dp).clip(shape).background(bg)
            .then(if (border != null) Modifier.border(1.dp, border, shape) else Modifier)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = style, color = fg, textAlign = TextAlign.Center) }
}

@Composable
internal fun TopBar(title: String, c: DsColors, onBack: (() -> Unit)?, trailing: @Composable () -> Unit = {}) =
    Row(Modifier.fillMaxWidth().height(56.dp).padding(start = if (onBack == null) 16.dp else 4.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) Box(Modifier.size(48.dp).clickable(role = Role.Button, onClick = onBack), Alignment.Center) {
            Icon(R.drawable.provider_ic_back, 24, contentDescription = "뒤로 가기")
        }
        Text(title, style = DsType.heading, color = c.text, modifier = Modifier.weight(1f).semantics { heading() })
        trailing()
    }

@Composable
internal fun StateBox(state: ProviderUiState, c: DsColors, onLoad: () -> Unit, onRetryRequests: () -> Unit, content: @Composable () -> Unit) = when {
    state.loading -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator(color = c.point) }
    state.error != null -> Column(Modifier.fillMaxSize().padding(16.dp), Arrangement.Center, Alignment.CenterHorizontally) {
        Text(state.error, style = Subhead, color = c.text)
        Spacer(Modifier.height(12.dp))
        Btn("다시 시도", c.point, c.onPoint, Modifier.width(160.dp)) { onLoad() }
    }
    else -> Column(Modifier.fillMaxSize()) {
        // A failed refresh after a decision leaves statuses/counts possibly outdated; retrying only reads the list again.
        if (state.requestsStale) Row(
            Modifier.padding(16.dp, 8.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.pointTint).padding(12.dp, 4.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("신청 목록이 최신이 아닐 수 있어요", Modifier.weight(1f), style = DsType.captionMedium, color = c.text)
            Btn("다시 불러오기", c.surfaceRaised, c.text, border = c.line) { onRetryRequests() }
        }
        Box(Modifier.weight(1f)) { content() }
    }
}
