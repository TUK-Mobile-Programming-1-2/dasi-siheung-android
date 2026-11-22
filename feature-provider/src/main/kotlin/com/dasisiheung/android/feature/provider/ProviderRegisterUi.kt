package com.dasisiheung.android.feature.provider

import com.dasisiheung.android.core.ui.DsIcon
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.dasisiheung.android.core.ui.LightDarkPreview
import com.dasisiheung.android.core.ui.PreviewTheme
import com.dasisiheung.android.core.ui.Ds
import com.dasisiheung.android.core.ui.DsColors
import com.dasisiheung.android.core.ui.DsPrimaryButton
import com.dasisiheung.android.core.ui.DsSwitch
import com.dasisiheung.android.core.ui.DsType
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.text.input.VisualTransformation
import com.dasisiheung.android.core.ui.DsTextField
import com.dasisiheung.android.core.ui.NumberUnitTransformation
import java.time.LocalDate
import java.time.ZoneId
import java.time.Instant

// Registration and editing share the existing five-step form. Layout changes have no new Figma acceptance.
private val STEPS = listOf("기본 정보", "시설·활동", "일정·요금", "첨부 자료", "확인")

internal data class ProviderRegisterActions(
    val back: () -> Unit,
    val nextStep: () -> Unit,
    val saveDraftAndExit: () -> Unit,
    val goToStep: (Int) -> Unit,
    val editDraft: ((SpaceDraft) -> SpaceDraft) -> Unit,
    val geocodeAddress: () -> Unit,
    val toggleManualCoordinates: () -> Unit,
    val selectBuildingUse: (String?, ProviderChoiceState) -> Unit,
    val loadOptions: () -> Unit,
    val selectActivity: (String, Boolean) -> Unit,
    val selectTheme: (String?) -> Unit,
    val setFacilitySelected: (String, Boolean, ProviderChoiceState) -> Unit,
    val clearFacilities: () -> Unit,
    val askDeleteFile: (ServerFileKind, String) -> Unit,
    val movePhoto: (String, Int) -> Unit,
    val removeAttachment: (LocalAttachment) -> Unit,
    val cancelAttachmentSelection: () -> Unit,
    val recheckAttachments: () -> Unit,
    val retryAfterUnknownOutcome: () -> Unit,
    val discardAfterUnknownOutcome: () -> Unit,
)

@Composable
internal fun RegisterScreen(state: ProviderUiState, step: Int, c: DsColors, actions: ProviderRegisterActions,
    pickers: AttachmentPickerActions, attachments: AndroidProviderAttachments,
    facilities: ProviderChoicePresentation, buildingUses: ProviderChoicePresentation, proofTypes: ProviderChoicePresentation) =
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))) {
        val d = state.draft
        // Keyed by step so advancing starts at the top without a LaunchedEffect that resets restored scroll on rotation.
        val scroll = key(step) { rememberScrollState() }
        val compact = LocalConfiguration.current.screenHeightDp < 480
        TopBar(if (state.editing) "공간 수정" else "공간 등록", c, { actions.back() }) { DsIcon(R.drawable.provider_ic_help, tint = Ds.colors.text, size = 22.dp) }
        Column(Modifier.padding(16.dp, 4.dp, 16.dp, 0.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                STEPS.indices.forEach { Box(Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(2.dp)).background(if (it <= step) c.point else c.surface)) }
            }
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                STEPS.forEachIndexed { i, l -> Text(l, style = if (i == step) DsType.captionMedium else DsType.caption, color = if (i == step) c.pointText else c.textSub) }
            }
        }
        Column(Modifier.weight(1f).verticalScroll(scroll).padding(16.dp, 20.dp, 16.dp, 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            when (step) {
                0 -> {
                    Text("공간의 기본 정보를\n알려 주세요", style = DsType.display, color = c.text)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Field("공간명 (최대 ${MAX_SPACE_TITLE}자)", d.name, c, enabled = !state.submitting) { v -> actions.editDraft { it.copy(name = v.take(MAX_SPACE_TITLE)) } }
                        Text("${d.name.length} / $MAX_SPACE_TITLE", style = DsType.caption, color = c.textSub, textAlign = TextAlign.End, modifier = Modifier.fillMaxWidth())
                    }
                    Field("공간 소개 (최대 $MAX_SPACE_DESCRIPTION 자)", d.description, c, enabled = !state.submitting) { v -> actions.editDraft { it.copy(description = v) } }
                    Field("건물 이름 (선택)", d.buildingName, c, enabled = !state.submitting) { v -> actions.editDraft { it.copy(buildingName = v) } }
                    Field("호실 (선택)", d.unitNumber, c, enabled = !state.submitting) { v -> actions.editDraft { it.copy(unitNumber = v) } }
                    Field("도로명 주소", d.address, c, enabled = !state.submitting) { v -> actions.editDraft { it.copy(address = v) } }
                    val hasCoords = coordinateOf(d.latitude, MAX_LATITUDE) != null &&
                        coordinateOf(d.longitude, MAX_LONGITUDE) != null
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.surface).padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text("공간 위치 좌표", style = DsType.labelBold, color = c.text)
                        when {
                            state.geocoding -> Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                            ) {
                                CircularProgressIndicator(Modifier.size(16.dp), color = c.point, strokeWidth = 2.dp)
                                Text("주소로 위치 좌표를 찾고 있어요...", style = DsType.caption, color = c.textSub)
                            }
                            state.geocodeError != null -> Text(
                                state.geocodeError,
                                style = DsType.captionMedium,
                                color = c.danger,
                                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                            )
                            hasCoords -> Text(
                                "위치 좌표 확인됨 (${d.latitude}, ${d.longitude})",
                                style = DsType.captionMedium,
                                color = c.success,
                                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                            )
                            else -> Text(
                                "도로명 주소를 입력하고 좌표를 찾거나, 다음을 누르면 자동으로 위치를 확인해요.",
                                style = DsType.caption,
                                color = c.textSub,
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Btn(
                                text = when {
                                    state.geocoding -> "좌표 찾는 중..."
                                    hasCoords -> "위치 좌표 다시 찾기"
                                    else -> "주소로 위치 좌표 찾기"
                                },
                                bg = c.surfaceRaised,
                                fg = c.text,
                                modifier = Modifier.weight(1f),
                                border = c.line,
                                enabled = !state.submitting && !state.geocoding && d.address.isNotBlank(),
                                onClick = { actions.geocodeAddress() },
                            )
                            val manualToggleLabel = when {
                                state.manualCoordinatesOpen -> "직접 입력 접기"
                                hasCoords -> "좌표 직접 수정"
                                else -> "좌표 직접 입력"
                            }
                            val manualToggleEnabled = !state.submitting && !state.geocoding
                            Box(
                                Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(enabled = manualToggleEnabled, role = Role.Button) { actions.toggleManualCoordinates() }
                                    .padding(horizontal = 10.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(manualToggleLabel, style = DsType.captionBold, color = if (manualToggleEnabled) c.pointText else c.textSub)
                            }
                        }
                        if (state.manualCoordinatesOpen) {
                            Field("위도 (예: 37.3517)", d.latitude, c, decimal = true, enabled = !state.submitting) { v ->
                                actions.editDraft { it.copy(latitude = v) }
                            }
                            Field("경도 (예: 126.7428)", d.longitude, c, decimal = true, enabled = !state.submitting) { v ->
                                actions.editDraft { it.copy(longitude = v) }
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Field("전용 면적", d.area, c, Modifier.weight(1f), number = true, decimal = true, unit = NumberUnitTransformation("㎡"), enabled = !state.submitting) { v -> actions.editDraft { it.copy(area = v.filter { ch -> ch.isDigit() || ch == '.' }) } }
                        Field("최대 수용 인원 (선택)", d.capacity, c, Modifier.weight(1f), number = true, unit = NumberUnitTransformation("명"), enabled = !state.submitting) { v -> actions.editDraft { it.copy(capacity = v) } }
                    }
                    ProviderChoiceField("건축물 용도 (필수)", setOfNotNull(d.buildingUseCode), false, buildingUses, c, !state.submitting,
                        onChecked = { code, selected -> actions.selectBuildingUse(code.takeIf { selected }, buildingUses.state) },
                        onClear = { actions.selectBuildingUse(null, buildingUses.state) })
                    if (d.buildingUseCode == BUILDING_USE_ETC) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            DsTextField(
                                label = "기타 건축물 용도 직접 입력 (필수)",
                                value = d.buildingUseEtc,
                                onValueChange = { v -> actions.editDraft { it.copy(buildingUseEtc = v) } },
                                placeholder = "예: 공방, 스튜디오, 소규모 갤러리",
                                enabled = !state.submitting,
                            )
                            Text(
                                "${d.buildingUseEtc.length} / $MAX_BUILDING_USE_ETC",
                                style = DsType.caption,
                                color = c.textSub,
                                textAlign = TextAlign.End,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                    Note(R.drawable.provider_ic_info, "증빙 서류는 4단계에서 선택해요", "등기사항증명서나 임대차계약서 중 하나가 필요해요.", c)
                }
                1 -> {
                    Headline("시설과 허용 활동을\n선택해 주세요", "활동은 한 개 이상 선택해 주세요.", c)
                    val options = state.options
                    ProviderChoiceField("허용 활동 (필수)", d.activityCodes, true,
                        ProviderChoicePresentation(state.choiceState(options?.activityTypes), actions.loadOptions), c, !state.submitting,
                        onChecked = actions.selectActivity, onClear = { actions.editDraft { it.copy(activityCodes = emptySet()) } })
                    ProviderChoiceField("상권 테마 (선택)", setOfNotNull(d.commercialThemeCode), false,
                        ProviderChoicePresentation(state.choiceState(options?.commercialThemes), actions.loadOptions), c, !state.submitting,
                        onChecked = { code, selected -> actions.selectTheme(code.takeIf { selected }) }, onClear = { actions.selectTheme(null) })
                    ProviderChoiceField("보유 시설 (선택)", d.facilityCodes, true, facilities, c, !state.submitting,
                        onChecked = { code, selected -> actions.setFacilitySelected(code, selected, facilities.state) },
                        onClear = actions.clearFacilities)
                    EquipmentRows(d.equipment, !state.submitting, c, actions.editDraft)
                }
                2 -> {
                    Headline("일정과 요금을\n정해 주세요", "공개할 기본 이용 조건이에요.", c)
                    Field("기본 요금 (1일)", d.pricePerDay, c, number = true, unit = NumberUnitTransformation("원", grouped = true)) { v -> actions.editDraft { it.copy(pricePerDay = v.filter(Char::isDigit)) } }
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .toggleable(d.negotiable, enabled = !state.submitting, role = Role.Switch) { v -> actions.editDraft { it.copy(negotiable = v) } },
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text("가격 협의 가능", style = DsType.bodyMedium, color = c.text)
                            Text(if (d.negotiable) "이용자가 다른 금액을 제안할 수 있어요" else "이용자는 정가로만 신청할 수 있어요", style = DsType.caption, color = c.textSub)
                        }
                        DsSwitch(d.negotiable, null, enabled = !state.submitting)
                    }
                    CalendarField(d.availableDates, !state.submitting, c) { dates -> actions.editDraft { it.copy(availableDates = dates) } }
                    Field("이용 수칙 (선택)", d.rules, c) { v -> actions.editDraft { it.copy(rules = v) } }
                }
                3 -> {
                    Headline("제공 권한 증빙을\n선택해 주세요", "증빙은 관리자 검수에만 쓰고 외부에 공개하지 않아요.", c)
                    ProviderChoiceField("증빙 종류", setOfNotNull(d.proofTypeCode), false,
                        proofTypes, c, !state.submitting,
                        onChecked = { code, selected -> actions.editDraft { it.copy(proofTypeCode = code.takeIf { selected }) } },
                        onClear = { actions.editDraft { it.copy(proofTypeCode = null) } })
                    state.detail?.let { ServerFilesSection(it, !state.submitting, c, actions.askDeleteFile, actions.movePhoto) }
                    LocalAttachmentSection(
                        state, c, pickers, attachments,
                        actions.removeAttachment, actions.cancelAttachmentSelection, actions.recheckAttachments,
                    )
                    Note(R.drawable.provider_ic_info, "검수 방식", "관리자가 주소·호실·면적·용도와 제공 권한을 확인해요.", c)
                }
                else -> {
                    Headline("제출 내용을\n확인해 주세요", "검수를 통과하면 탐색 목록과 지도에 공개돼요.", c)
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.surface).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Summary("공간 기본 정보", "${d.name} · ${d.area}㎡", c)
                        Summary("위치", listOf(d.address, d.buildingName, d.unitNumber).filter { it.isNotBlank() }.joinToString(" "), c)
                        Summary("건축물 용도", describeBuildingUse(d.buildingUseCode, d.buildingUseEtc, buildingUses.state), c)
                        Summary("보유 시설 (선택)", d.facilityCodes.takeIf { it.isNotEmpty() }
                            ?.joinToString(" · ") { describeProviderChoice(it, facilities.state) } ?: "선택 안 함", c)
                        Summary("최대 수용 인원", d.capacity.ifEmpty { null }?.let { "${countText(it)}명" } ?: "제한 없음", c)
                        Summary("빌려주는 비품", d.equipment.takeIf { it.isNotEmpty() }?.joinToString(" · ") { "${it.name.trim()} ${countText(it.quantity)}개" } ?: "없음", c)
                        Summary("가격 협의", if (d.negotiable) "협의 가능" else "정가로만 신청", c)
                        Summary("기본 요금 · 일정", "${d.pricePerDay.toIntOrNull()?.let(won::format) ?: "-"}원/일 · 이용 가능 날짜 ${d.availableDates.size}일", c)
                        state.detail?.let { Summary("저장된 첨부 자료", "제공 권한 증빙 ${it.proofs.size}건 · 현장 사진 ${it.photos.size}장", c) }
                        Summary("추가할 첨부 자료", "제공 권한 증빙 ${if (d.proof != null) 1 else 0}건 · 현장 사진 ${d.photos.size}장 · 업로드 전", c)
                    }
                    Text(if (state.serverBacked) "공간 정보를 저장한 뒤 사진·증빙을 차례로 업로드해요. 관리자가 검수 상태를 결정해요." else "검수 요청은 이 기기 안에서만 모의로 처리돼요.", style = DsType.caption, color = c.textSub)
                    if (state.attachmentBusy) Text("선택한 파일을 확인하고 있어요", style = DsType.caption, color = c.textSub)
                    state.uploadProgress?.let { Text("파일을 올리고 있어요 $it", style = DsType.caption, color = c.textSub) }
                    if (d.outcomeUnknown) UnknownOutcomeActions(!state.submitting, c, actions.retryAfterUnknownOutcome, actions.discardAfterUnknownOutcome)
                }
            }
            if (compact) RegisterActions(state, step, c, actions, Modifier.padding(top = 4.dp))
        }
        if (!compact) RegisterActions(state, step, c, actions, Modifier.background(c.bg).padding(16.dp, 12.dp, 16.dp, 24.dp))
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CalendarField(dates: List<String>, enabled: Boolean, c: DsColors, onChange: (List<String>) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    Text("이용 가능 날짜 ${dates.size}일", style = DsType.label, color = c.text)
    Text(if (dates.isEmpty()) "설정된 날짜가 없어요" else dates.take(6).joinToString(" · ") + if (dates.size > 6) " …" else "",
        style = DsType.caption, color = c.textSub)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TextButton({ open = true }, enabled = enabled) { Text("기간으로 날짜 바꾸기") }
        TextButton({ onChange(emptyList()) }, enabled = enabled && dates.isNotEmpty()) { Text("날짜 모두 해제") }
    }
    if (open) {
        val today = LocalDate.now(ZoneId.of("Asia/Seoul"))
        val picker = rememberDateRangePickerState(selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                val day = Instant.ofEpochMilli(utcTimeMillis).atZone(ZoneId.of("UTC")).toLocalDate()
                return day >= today && day <= today.plusYears(1)
            }
        })
        DatePickerDialog(onDismissRequest = { open = false }, confirmButton = {
            TextButton({
                val start = picker.selectedStartDateMillis; val end = picker.selectedEndDateMillis
                if (start != null && end != null) {
                    val from = Instant.ofEpochMilli(start).atZone(ZoneId.of("UTC")).toLocalDate()
                    val to = Instant.ofEpochMilli(end).atZone(ZoneId.of("UTC")).toLocalDate()
                    val selected = datesBetween(from, to)
                    if (selected.size <= MAX_AVAILABLE_DATES) { onChange(selected); open = false }
                }
            }, enabled = picker.selectedEndDateMillis != null) { Text("이 기간으로 교체") }
        }, dismissButton = { TextButton({ open = false }) { Text("취소") } }) {
            DateRangePicker(picker, Modifier.heightIn(max = 500.dp), showModeToggle = false)
        }
    }
}

/**
 * Error + primary/secondary buttons. Pinned below the scrolling body so a validation error is never off-screen,
 * except on short windows (landscape), where pinning would leave the body a sliver and so it scrolls with the content.
 */
@Composable
private fun RegisterActions(state: ProviderUiState, step: Int, c: DsColors, actions: ProviderRegisterActions, modifier: Modifier) =
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        state.draftError?.let { Text(it, style = DsType.captionMedium, color = c.danger, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
        val last = step == ProviderViewModel.LAST_STEP
        val geocodingOnStep0 = step == 0 && state.geocoding
        DsPrimaryButton(
            if (last) { if (state.serverBacked) "저장하고 첨부 업로드" else "검수 요청 (로컬 모의)" } else "다음",
            actions.nextStep,
            enabled = !state.submitting && !geocodingOnStep0 && !(state.attachmentBusy && step >= ProviderViewModel.ATTACHMENT_STEP) && !(last && state.draft.outcomeUnknown),
            loading = state.submitting || geocodingOnStep0,
        )
        val (ghost, action) = when {
            step == 0 -> (if (state.editing) "수정 그만두기" else "작성 중 나가기") to { actions.saveDraftAndExit() }
            last -> "첨부 자료 수정" to { actions.goToStep(3) }
            else -> "이전" to { actions.back() }
        }
        Btn(ghost, Color.Transparent, c.text, Modifier.fillMaxWidth(), 52, 14, DsType.heading, enabled = !state.submitting, onClick = action)
    }

@Composable
private fun Headline(title: String, sub: String, c: DsColors) = Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Text(title, style = DsType.display, color = c.text)
    Text(sub, style = DsType.body, color = c.textSub)
}

@Composable
private fun Note(@DrawableRes icon: Int, title: String, body: String, c: DsColors) =
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.surface).padding(14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        DsIcon(icon, tint = Ds.colors.textSub, size = 20.dp)
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = DsType.captionMedium, color = c.text)
            Text(body, style = DsType.caption, color = c.textSub)
        }
    }

/**
 * 빌려주는 비품 (backend #48): name and quantity per row, in the provider's order. Replaces Figma REG-02's four provision
 * categories, which had no quantity to send.
 */
@Composable
private fun EquipmentRows(rows: List<EquipmentRow>, enabled: Boolean, c: DsColors, onEditDraft: ((SpaceDraft) -> SpaceDraft) -> Unit) =
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("빌려주는 비품 (선택) ${rows.size} / $MAX_EQUIPMENT", style = DsType.captionMedium, color = c.textSub)
        rows.forEachIndexed { i, row ->
            // Keyed and edited by the row's local id: deleting a row keeps every other row's text, focus and cursor.
            key(row.id) {
                fun edit(change: (EquipmentRow) -> EquipmentRow) =
                    onEditDraft { d -> d.copy(equipment = d.equipment.map { if (it.id == row.id) change(it) else it }) }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Over-long or non-digit text is refused by the VM with a visible error, never cut here.
                    Field("비품 ${i + 1} 이름", row.name, c, Modifier.weight(1f)) { v -> edit { it.copy(name = v) } }
                    Field("비품 ${i + 1} 수량", row.quantity, c, Modifier.width(112.dp), number = true, unit = NumberUnitTransformation("개")) { v ->
                        edit { it.copy(quantity = v) }
                    }
                    Box(Modifier.size(48.dp).clickable(enabled, role = Role.Button) { onEditDraft { d -> d.copy(equipment = d.equipment.filterNot { it.id == row.id }) } }
                        .semantics { contentDescription = "비품 ${i + 1} 삭제" }, Alignment.Center) {
                        Text("삭제", style = DsType.captionBold, color = c.textSub)
                    }
                }
            }
        }
        if (rows.size < MAX_EQUIPMENT) {
            Btn("비품 추가", c.surfaceRaised, c.text, Modifier.fillMaxWidth(), border = c.line, enabled = enabled) {
                onEditDraft { it.copy(equipment = it.equipment + EquipmentRow()) }
            }
        }
    }

/** A count as the server will store it: "007" is sent and read back as 7, so the summary shows 7. */
internal fun countText(digits: String): String = digits.toIntOrNull()?.toString() ?: digits

@Composable
private fun Summary(label: String, value: String, c: DsColors) = Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
    Text(label, style = DsType.caption, color = c.textSub)
    Text(value, style = DsType.bodyMedium, color = c.text)
}

/** v3/TextField (52dp) via core-ui DsTextField; [unit] renders e.g. "80㎡" while state stays digits (area: digits and a dot). */
@Composable
private fun Field(
    label: String, value: String, c: DsColors, modifier: Modifier = Modifier, number: Boolean = false, decimal: Boolean = false,
    unit: VisualTransformation = VisualTransformation.None, enabled: Boolean = true, onChange: (String) -> Unit,
) = DsTextField(
    label, value, onChange, modifier,
    enabled = enabled,
    keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else if (number) KeyboardType.Number else KeyboardType.Text),
    visualTransformation = unit,
)

// endregion

@LightDarkPreview
@Composable
private fun EquipmentRowsPreview() = PreviewTheme {
    EquipmentRows(listOf(EquipmentRow()), enabled = true, c = Ds.colors, onEditDraft = {})
}
