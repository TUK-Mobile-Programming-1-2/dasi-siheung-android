package com.dasisiheung.android.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

/**
 * v3/Checkbox(24×24). Checked = color/point 바탕 + color/on-point 체크, Off = color/line-strong 테두리.
 * [label]이 있으면 글자까지 한 덩어리로 눌린다(터치 영역 최소 48).
 */
@Composable
fun DsCheckbox(checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier = Modifier, label: String? = null) {
    val c = Ds.colors
    Row(
        modifier.heightIn(min = 48.dp).toggleable(value = checked, role = Role.Checkbox, onValueChange = onCheckedChange),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val shape = RoundedCornerShape(6.dp)
        Box(
            Modifier.size(24.dp).clip(shape)
                .background(if (checked) c.point else c.surfaceRaised)
                .then(if (checked) Modifier else Modifier.border(2.dp, c.lineStrong, shape)),
            contentAlignment = Alignment.Center,
        ) {
            if (checked) DsIcon(R.drawable.ic_check, tint = c.onPoint, size = 16.dp)
        }
        if (label != null) Text(label, style = DsType.bodyStrong, color = c.text)
    }
}