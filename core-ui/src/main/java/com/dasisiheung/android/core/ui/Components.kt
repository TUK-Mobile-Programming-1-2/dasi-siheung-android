package com.dasisiheung.android.core.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Opaque light plate behind [R.drawable.app_logo] (transparent PNG with dark charcoal "다시," and navy "시흥").
 * Preserves pure white in Light mode and uses a soft off-white plate (#F5F6F8) in Dark mode so the dark wordmark
 * maintains WCAG AAA contrast regardless of OS or in-app theme overrides.
 */
internal fun appIconPlateColor(colors: DsColors): Color =
    if (colors.bg.luminance() < 0.5f) Color(0xFFF5F6F8) else Color(0xFFFFFFFF)

/** v3/AppIcon (775:965). */
@Composable
fun DsAppIcon(size: Dp = 56.dp) {
    val shape = RoundedCornerShape(8.4.dp)
    Image(
        painter = painterResource(R.drawable.app_logo),
        contentDescription = "다시, 시흥",
        contentScale = ContentScale.Crop,
        modifier = Modifier
            .size(size)
            .clip(shape)
            .background(appIconPlateColor(Ds.colors))
            .border(1.dp, Ds.colors.line, shape),
    )
}

/** v3/Button Primary (740:878). */
@Composable
fun DsPrimaryButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, loading: Boolean = false) {
    val c = Ds.colors
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            // v3 disabled state (Figma COM-01-E 규칙 미충족): same point fill at 40% opacity.
            .alpha(if (enabled) 1f else 0.4f)
            .clip(RoundedCornerShape(DsRadius.sm))
            .background(c.point)
            .clickable(enabled = enabled && !loading, role = Role.Button, onClick = onClick),
    ) {
        if (loading) CircularProgressIndicator(Modifier.size(22.dp), color = c.onPoint, strokeWidth = 2.dp)
        else Text(label, style = DsType.heading, color = c.onPoint)
    }
}

/** v3/Segmented (857:40517). */
@Composable
fun DsSegmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val c = Ds.colors
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier.fillMaxWidth().clip(RoundedCornerShape(DsRadius.sm)).background(c.surface).padding(4.dp),
    ) {
        options.forEachIndexed { i, label ->
            val on = i == selected
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 40.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (on) c.text else c.surface)
                    .selectable(selected = on, role = Role.Tab, onClick = { onSelect(i) }),
            ) { Text(label, style = DsType.label, color = if (on) c.bg else c.textSub) }
        }
    }
}

/** v3/TextField (740:920). [trailing] holds inline actions like 재전송. */
@Composable
fun DsTextField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    error: String? = null,
    enabled: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    trailing: (@Composable () -> Unit)? = null,
    helper: String? = null,
    /** Red border without the built-in error line, for screens that render their own rule hints. */
    errorBorder: Boolean = error != null,
) {
    val c = Ds.colors
    val interaction = remember { MutableInteractionSource() }
    // v3/TextField active state: surface fill + 1.5dp text-colour border while focused.
    val focused by interaction.collectIsFocusedAsState()
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = modifier.fillMaxWidth()) {
        Text(label, style = DsType.label, color = c.text)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .clip(RoundedCornerShape(DsRadius.sm))
                .background(if (focused) c.surface else c.surfaceRaised)
                .border(
                    if (focused || errorBorder) 1.5.dp else 1.dp,
                    when { errorBorder -> c.danger; focused -> c.text; else -> c.lineStrong },
                    RoundedCornerShape(DsRadius.sm),
                )
                .padding(start = 16.dp, end = if (trailing != null) 8.dp else 16.dp),
        ) {
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                enabled = enabled,
                singleLine = true,
                textStyle = DsType.body.copy(color = c.text),
                cursorBrush = SolidColor(c.point),
                keyboardOptions = keyboardOptions,
                visualTransformation = visualTransformation,
                interactionSource = interaction,
                modifier = Modifier.weight(1f).semantics { contentDescription = label; if (error != null) error(error) },
                decorationBox = { inner ->
                    if (value.isEmpty()) Text(placeholder, style = DsType.body, color = c.textSub)
                    inner()
                },
            )
            trailing?.invoke()
        }
        if (error != null) Text(error, style = DsType.caption, color = c.danger)
        else if (helper != null) Text("✓ $helper", style = DsType.captionMedium, color = c.success)
    }
}

/** btn-outline small (703:2788). */
@Composable
fun DsOutlineButton(label: String, onClick: () -> Unit, enabled: Boolean = true) {
    val c = Ds.colors
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .heightIn(min = 36.dp)
            .clip(RoundedCornerShape(DsRadius.field))
            .background(c.surfaceRaised)
            .border(1.dp, c.line, RoundedCornerShape(DsRadius.field))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp),
    ) { Text(label, style = DsType.captionMedium, color = if (enabled) c.text else c.textSub) }
}

/** Visible marker for screens running on fake data until an API contract exists. */
@Composable
fun DsFakeDataBanner(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = DsType.caption,
        color = Ds.colors.pointText,
        modifier = modifier.fillMaxWidth().clip(RoundedCornerShape(DsRadius.field)).background(Ds.colors.pointTint).padding(10.dp),
    )
}

/** Digits-only state shown with an optional thousands separator and unit, e.g. "30000" -> "30,000원", "80" -> "80㎡".
 * [step] is a no-op counting seam called once per unit of work, so tests can check complexity deterministically. */
class NumberUnitTransformation(private val unit: String, private val grouped: Boolean = false, private val step: () -> Unit = {}) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val d = text.text
        if (d.isEmpty()) return TransformedText(text, OffsetMapping.Identity)
        val n = d.length
        // A comma goes before index k (1..n-1) when (n - k) % 3 == 0. commas(i) counts those k <= i in O(1),
        // so formatting is linear and cursor mapping is O(1) / O(log n), even for pasted input (audit F12).
        val first = if (n % 3 == 0) 3 else n % 3 // smallest k >= 1 with k ≡ n (mod 3)
        fun commas(i: Int): Int {
            step()
            val m = minOf(i, n - 1)
            return if (!grouped || m < first) 0 else (m - first) / 3 + 1
        }
        val body = buildString(n + n / 3 + unit.length) {
            d.forEachIndexed { i, ch -> step(); if (grouped && i > 0 && (n - i) % 3 == 0) append(','); append(ch) }
            append(unit)
        }
        return TransformedText(AnnotatedString(body), object : OffsetMapping {
            override fun originalToTransformed(offset: Int) = offset + commas(offset)
            // Largest original index whose transformed position is <= offset (it + commas(it) increases with it).
            override fun transformedToOriginal(offset: Int): Int {
                var lo = 0; var hi = n
                while (lo < hi) { step(); val mid = (lo + hi + 1) / 2; if (mid + commas(mid) <= offset) lo = mid else hi = mid - 1 }
                return lo
            }
        })
    }
}
