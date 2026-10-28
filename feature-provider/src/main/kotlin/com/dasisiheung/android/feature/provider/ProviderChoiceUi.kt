package com.dasisiheung.android.feature.provider

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.dasisiheung.android.core.ui.DsColors
import com.dasisiheung.android.core.ui.DsType

/** All values come from the host; these fields introduce no server enums or requiredness rules. */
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
    var open by rememberSaveable(title) { mutableStateOf(false) }
    LaunchedEffect(shown, enabled) {
        if (shown !is ProviderChoiceState.Content || !enabled) open = false
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("$title (선택)", style = DsType.bodyMedium, color = colors.text,
            modifier = Modifier.semantics { heading() })
        Text(if (multiple) "여러 항목을 선택할 수 있어요" else "한 항목을 선택할 수 있어요",
            style = DsType.caption, color = colors.textSub)
        if (selectedCodes.isEmpty()) Text("선택 안 함", style = DsType.caption, color = colors.textSub)
        selectedCodes.forEach { code ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(describeProviderChoice(code, shown), style = DsType.caption, color = colors.text,
                    modifier = Modifier.weight(1f))
                TextButton({ onChecked(code, false) }, Modifier.heightIn(min = 48.dp)
                    .semantics { contentDescription = "$title ${describeProviderChoice(code, shown)} 선택 해제" }, enabled = enabled) {
                    Text("해제", color = colors.textSub)
                }
            }
        }
        // Only a loaded list can prove a code is stale; Loading/Error/NotRequested just cannot resolve labels yet.
        if (shown is ProviderChoiceState.Content && selectedCodes.any { shown.choice(it) == null }) {
            Text("저장된 코드를 현재 목록에서 확인하지 못했어요. 자동으로 바꾸지 않으며 해제하거나 다시 선택할 수 있어요.",
                style = DsType.caption, color = colors.textSub)
        }
        when (shown) {
            ProviderChoiceState.NotRequested -> ChoiceMessage("선택 목록이 연결되지 않았어요. 비워 두고 계속할 수 있어요.", colors)
            ProviderChoiceState.Loading -> Row(verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CircularProgressIndicator(Modifier.size(20.dp), color = colors.point)
                ChoiceMessage("$title 목록을 불러오고 있어요", colors)
            }
            ProviderChoiceState.Empty -> ChoiceMessage("$title 목록에 선택할 항목이 없어요", colors)
            is ProviderChoiceState.Error -> ChoiceMessage(shown.message, colors, error = true)
            is ProviderChoiceState.Content -> OutlinedButton({ open = true }, Modifier.fillMaxWidth().heightIn(min = 52.dp),
                enabled = enabled, border = BorderStroke(1.dp, colors.lineStrong)) {
                Text("$title 선택 목록 열기", style = DsType.label, color = colors.text)
            }
        }
        val retry = presentation.onRetry
        if (retry != null && shown !is ProviderChoiceState.Content && shown != ProviderChoiceState.Loading) {
            TextButton(retry, Modifier.heightIn(min = 48.dp)
                .semantics { contentDescription = "$title 목록 다시 불러오기" }, enabled = enabled) {
                Text("$title 목록 다시 불러오기", color = colors.pointText)
            }
        }
        if (multiple && selectedCodes.isNotEmpty()) {
            TextButton(onClear, Modifier.heightIn(min = 48.dp), enabled = enabled) {
                Text("$title 선택 모두 해제", color = colors.textSub)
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
                            Text("${choice.label} (${choice.code})", style = DsType.body, color = colors.text)
                        }
                    }
                }
            },
            confirmButton = { TextButton({ open = false }, Modifier.heightIn(min = 48.dp)) { Text("닫기", color = colors.pointText) } },
        )
    }
}

@Composable
private fun ChoiceMessage(message: String, colors: DsColors, error: Boolean = false) = Text(
    message, style = DsType.caption, color = if (error) colors.danger else colors.textSub,
    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
)
