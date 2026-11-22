package com.dasisiheung.android.feature.provider

import com.dasisiheung.android.core.ui.Ds
import com.dasisiheung.android.core.ui.DsIcon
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dasisiheung.android.core.ui.DsColors
import com.dasisiheung.android.core.ui.DsRadius
import com.dasisiheung.android.core.ui.DsType

/**
 * Select box in the v3/TextField shape (label, 52dp, DsRadius.sm). All values come from the host; users see labels,
 * never server codes. No server enums or requiredness rules are introduced here.
 */
@Composable
internal fun ProviderChoiceField(
    title: String,
    selectedCodes: Set<String>,
    multiple: Boolean,
    presentation: ProviderChoicePresentation,
    colors: DsColors,
    enabled: Boolean,
    onChecked: (String, Boolean) -> Unit,
    onClear: () -> Unit,
) {
    val shown = presentation.state.forDisplay()
    val loaded = shown is ProviderChoiceState.Content
    var open by rememberSaveable(title) { mutableStateOf(false) }
    LaunchedEffect(shown, enabled) {
        if (!loaded || !enabled) open = false
    }
    val value = when {
        selectedCodes.isEmpty() -> null
        !loaded -> "${selectedCodes.size}개 선택됨 · 목록을 불러오면 이름이 보여요"
        else -> selectedCodes.joinToString(", ") { describeProviderChoice(it, shown) }
    }
    val placeholder = when (shown) {
        ProviderChoiceState.NotRequested -> "선택 목록이 연결되지 않았어요"
        ProviderChoiceState.Loading -> "목록을 불러오고 있어요"
        ProviderChoiceState.Empty -> "선택할 항목이 없어요"
        is ProviderChoiceState.Error -> shown.message
        is ProviderChoiceState.Content -> if (multiple) "여러 개 선택할 수 있어요" else "선택해 주세요"
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = DsType.label, color = colors.text)
        Row(
            Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(DsRadius.sm)).background(colors.surfaceRaised)
                .border(1.dp, if (shown is ProviderChoiceState.Error) colors.danger else colors.lineStrong, RoundedCornerShape(DsRadius.sm))
                .clickable(enabled = enabled && loaded, role = Role.DropdownList, onClickLabel = "$title 선택 목록 열기") { open = true }
                .padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(value ?: placeholder, style = DsType.body, maxLines = 2, overflow = TextOverflow.Ellipsis,
                color = when { value != null -> colors.text; shown is ProviderChoiceState.Error -> colors.danger; else -> colors.textSub },
                modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite })
            if (shown == ProviderChoiceState.Loading) CircularProgressIndicator(Modifier.size(18.dp), color = colors.point)
            else if (loaded) Box(Modifier.rotate(90f)) { DsIcon(R.drawable.provider_ic_right, tint = Ds.colors.textSub, size = 18.dp) }
        }
        if (loaded && selectedCodes.any { shown.choice(it) == null }) {
            Text("목록에 없는 항목은 자동으로 바꾸지 않아요. 해제하거나 다시 선택해 주세요.", style = DsType.caption, color = colors.textSub)
        }
        val retry = presentation.onRetry
        val showRetry = retry != null && !loaded && shown != ProviderChoiceState.Loading
        if (showRetry || selectedCodes.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (showRetry) TextButton(retry, Modifier.heightIn(min = 48.dp), enabled = enabled) {
                    Text("다시 불러오기", style = DsType.captionMedium, color = colors.pointText)
                }
                if (selectedCodes.isNotEmpty()) TextButton(onClear, Modifier.heightIn(min = 48.dp), enabled = enabled) {
                    Text(if (multiple) "모두 해제" else "선택 해제", style = DsType.captionMedium, color = colors.textSub)
                }
            }
        }
    }
    if (open && enabled && shown is ProviderChoiceState.Content) {
        AlertDialog(
            onDismissRequest = { open = false },
            containerColor = colors.bg,
            title = { Text("$title 선택", style = DsType.heading, color = colors.text) },
            text = {
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 360.dp)) {
                    items(shown.choices, key = { it.code }) { choice ->
                        val selected = choice.code in selectedCodes
                        val action = if (multiple) Modifier.toggleable(selected, role = Role.Checkbox) {
                            onChecked(choice.code, it)
                        } else Modifier.selectable(selected, role = Role.RadioButton) {
                            onChecked(choice.code, true); open = false
                        }
                        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).then(action).padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (multiple) Checkbox(selected, null, colors = CheckboxDefaults.colors(
                                checkedColor = colors.point, uncheckedColor = colors.textSub, checkmarkColor = colors.onPoint))
                            else RadioButton(selected, null, colors = RadioButtonDefaults.colors(
                                selectedColor = colors.point, unselectedColor = colors.textSub))
                            Text(choice.label, style = DsType.body, color = colors.text)
                        }
                    }
                }
            },
            confirmButton = { TextButton({ open = false }, Modifier.heightIn(min = 48.dp)) { Text("닫기", color = colors.pointText) } },
        )
    }
}
