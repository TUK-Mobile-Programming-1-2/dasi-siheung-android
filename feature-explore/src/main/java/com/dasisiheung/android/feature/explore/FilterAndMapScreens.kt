package com.dasisiheung.android.feature.explore

import com.dasisiheung.android.core.ui.DsImage
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dasisiheung.android.core.data.explore.ActivityType
import com.dasisiheung.android.core.data.explore.BudgetPreset
import com.dasisiheung.android.core.data.explore.Facility
import com.dasisiheung.android.core.data.explore.Region
import com.dasisiheung.android.core.data.explore.Space
import com.dasisiheung.android.core.data.explore.SpaceFilter
import com.dasisiheung.android.core.ui.Ds
import com.dasisiheung.android.core.ui.DsBottomSheet
import com.dasisiheung.android.core.ui.DsButton
import com.dasisiheung.android.core.ui.DsButtonStyle
import com.dasisiheung.android.core.ui.DsChip
import com.dasisiheung.android.core.ui.DsRadius
import com.dasisiheung.android.core.ui.DsSpace
import com.dasisiheung.android.core.ui.DsSubScreen
import com.dasisiheung.android.core.ui.DsInputField
import com.dasisiheung.android.core.ui.DsTopBar
import com.dasisiheung.android.core.ui.DsType
import com.dasisiheung.android.core.ui.LightDarkPreview
import com.dasisiheung.android.core.ui.PreviewTheme
import com.dasisiheung.android.core.ui.dsClickable
import com.dasisiheung.android.core.ui.R as UiR
import com.dasisiheung.android.core.ui.WonVisualTransformation

// ── USR-01-FILTER 다면 필터 ─────────────────────────────────

/** USR-01-FILTER 다면 필터 (+ 필터 초기화). '공간 n곳 보기'를 눌러야 목록에 반영된다. */
@Composable
fun FilterScreen(onBack: () -> Unit, onApplied: () -> Unit, viewModel: FilterViewModel = hiltViewModel()) {
    val draft by viewModel.draft.collectAsStateWithLifecycle()
    val count by viewModel.count.collectAsStateWithLifecycle()
    FilterContent(draft, count, onBack, onChange = { viewModel.update(it) }, onReset = viewModel::reset, onApply = { viewModel.apply(); onApplied() })
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FilterContent(
    draft: SpaceFilter,
    count: Int?,
    onBack: () -> Unit,
    onChange: ((SpaceFilter) -> SpaceFilter) -> Unit,
    onReset: () -> Unit,
    onApply: () -> Unit,
) {
    DsSubScreen(
        title = "필터",
        onBack = onBack,
        bottomBar = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DsButton("초기화", onReset, Modifier.width(104.dp), style = DsButtonStyle.Secondary)
                DsButton(if (count == null) "공간 보기" else "공간 ${count}곳 보기", onApply, Modifier.weight(1f))
            }
        },
    ) {
        FilterGroup("지역", "여러 개 선택") {
            Region.entries.forEach { r -> DsChip(r.label, r in draft.regions, { onChange { it.copy(regions = it.regions.toggle(r)) } }) }
        }
        FilterGroup("활동 목적") {
            ActivityType.entries.forEach { a -> DsChip(a.label, a in draft.activities, { onChange { it.copy(activities = it.activities.toggle(a)) } }) }
        }
        FilterGroup("예산", "1일 기준") {
            BudgetPreset.entries.forEach { b ->
                DsChip(b.label, draft.budget == b, {
                    // 같은 칩을 다시 누르면 해제. 금액 칩은 최대 금액도 같이 맞춘다.
                    onChange { f -> if (f.budget == b) f.copy(budget = null) else f.copy(budget = b, maxPrice = b.max ?: f.maxPrice) }
                })
            }
        }
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PriceField("최소 금액", draft.minPrice, Modifier.weight(1f)) { v -> onChange { it.copy(minPrice = v) } }
            PriceField("최대 금액", draft.maxPrice, Modifier.weight(1f)) { v -> onChange { it.copy(maxPrice = v) } }
        }
        FilterGroup("시설") {
            Facility.entries.forEach { f -> DsChip(f.label, f in draft.facilities, { onChange { it.copy(facilities = it.facilities.toggle(f)) } }) }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilterGroup(title: String, hint: String? = null, chips: @Composable () -> Unit) {
    Column(Modifier.padding(top = 20.dp)) {
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = DsType.heading, color = Ds.colors.text)
            if (hint != null) Text(hint, style = DsType.caption, color = Ds.colors.textSub, modifier = Modifier.padding(bottom = 3.dp))
        }
        Spacer(Modifier.height(12.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { chips() }
    }
}

/** 금액 입력. 숫자만 받고 천 단위 콤마·'원'은 보이는 글자에만 붙인다. */
@Composable
private fun PriceField(label: String, value: Int, modifier: Modifier, onValue: (Int) -> Unit) {
    DsInputField(
        value = value.toString(),
        onValueChange = { s -> onValue(s.filter(Char::isDigit).take(7).toIntOrNull() ?: 0) },
        label = label,
        modifier = modifier,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        visualTransformation = WonVisualTransformation,
    )
}

private fun <T> Set<T>.toggle(v: T) = if (v in this) this - v else this + v

// ── USR-02 지도 마커 뷰 ─────────────────────────────────────

/** 지도에서 나가는 길. */
data class MapActions(val onBack: () -> Unit, val onList: () -> Unit, val onSearch: () -> Unit, val onSpace: (String) -> Unit)

/**
 * USR-02 지도 마커 뷰 (+ USR-02-POPUP 지도 공간 미리보기).
 * TODO(카카오맵): 정의서 확정 SDK는 카카오맵 Android SDK v2. 앱 키를 받으면 [MapCanvas]를 KakaoMap 뷰로 바꾼다.
 *  지금은 Figma 시안처럼 도로 자리 그림 위에 가격 마커를 얹어 흐름을 확인한다.
 */
@Composable
fun MapScreen(actions: MapActions, viewModel: MapViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    MapContent(state, actions, onRegion = { viewModel.selectRegion(it) }, onSelect = viewModel::select)
}

@Composable
internal fun MapContent(
    state: MapState,
    actions: MapActions,
    onRegion: (Region?) -> Unit,
    onSelect: (String) -> Unit,
    initialPopup: Boolean = false,
) {
    val c = Ds.colors
    var popup by rememberSaveable { mutableStateOf(initialPopup) }
    Column(Modifier.fillMaxSize().background(c.bg)) {
        DsTopBar(title = "시흥시 공간 지도", onBack = actions.onBack)
        Column(Modifier.padding(horizontal = DsSpace.gutter).padding(top = 4.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SearchPill("공간명, 활동 목적 검색", Modifier.weight(1f), onClick = actions.onSearch)
                RoundIconButton(UiR.drawable.ic_list, "목록으로 보기", actions.onList)
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DsChip("시흥시 전체", state.region == null, { onRegion(null) })
                Region.entries.forEach { r -> DsChip(r.label, state.region == r, { onRegion(r) }) }
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            MapCanvas(state.spaces, state.selectedId, onSelect)
            // 내 위치 버튼. TODO(카카오맵): 위치 권한이 있으면 현재 위치로 지도를 옮긴다(없으면 COM-03 접근 권한 안내).
            RoundIconButton(UiR.drawable.ic_gps, "내 위치로", {}, Modifier.align(Alignment.CenterEnd).padding(end = 16.dp).offset(y = 20.dp).shadow(6.dp, CircleShape), raised = true)
            state.selected?.let { s ->
                MapPreviewCard(s, Modifier.align(Alignment.BottomCenter).padding(DsSpace.gutter).padding(bottom = 30.dp)) { popup = true }
            }
        }
    }
    val selected = state.selected
    if (popup && selected != null) {
        MapPopupSheet(selected, onDismiss = { popup = false }, onDetail = { popup = false; actions.onSpace(selected.id) })
    }
}

/** 지도 자리 그림: color/surface 바탕에 도로(color/bg) 몇 줄 + 공간 마커. */
@Composable
private fun MapCanvas(spaces: List<Space>, selectedId: String?, onSelect: (String) -> Unit) {
    val c = Ds.colors
    BoxWithConstraints(Modifier.fillMaxSize().background(c.surface).semantics { contentDescription = "공간 지도. 마커 ${spaces.size}개" }) {
        // 도로 자리(Figma 'map' 안 Rectangle들의 위치를 비율로 옮겼다).
        Box(Modifier.offset(y = maxHeight * 0.23f).fillMaxWidth().height(10.dp).background(c.bg))
        Box(Modifier.offset(y = maxHeight * 0.62f).fillMaxWidth().height(6.dp).background(c.bg))
        Box(Modifier.offset(x = maxWidth * 0.11f).width(6.dp).fillMaxSize().background(c.bg))
        Box(Modifier.offset(x = maxWidth * 0.42f).width(10.dp).fillMaxSize().background(c.bg))
        Box(Modifier.offset(x = maxWidth * 0.72f).width(6.dp).fillMaxSize().background(c.bg))
        spaces.distinctBy { it.markerLabel }.forEach { s ->
            MapMarker(
                label = s.markerLabel,
                selected = s.id == selectedId,
                modifier = Modifier.offset(x = maxWidth * s.mapX - 40.dp, y = maxHeight * s.mapY),
            ) { onSelect(s.id) }
        }
    }
}

/** 가격 마커(pin). 고른 마커는 주황. */
@Composable
private fun MapMarker(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = Ds.colors
    Box(
        modifier.shadow(4.dp, CircleShape).clip(CircleShape).background(if (selected) c.point else c.surfaceRaised)
            .dsClickable(onClick = onClick).semantics { this.selected = selected }
            .padding(horizontal = 13.dp, vertical = 10.dp),
    ) { Text(label, style = DsType.captionStrong, color = if (selected) c.onPoint else c.text, maxLines = 1) }
}

/** 지도 아래 미리보기 카드(preview-card). 누르면 미리보기 시트를 연다. */
@Composable
private fun MapPreviewCard(space: Space, modifier: Modifier, onClick: () -> Unit) {
    val c = Ds.colors
    Row(
        modifier.fillMaxWidth().shadow(12.dp, RoundedCornerShape(DsRadius.card)).clip(RoundedCornerShape(DsRadius.card))
            .background(c.surfaceRaised).dsClickable(onClick = onClick).padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        DsImage(space.thumbnailUrl, Modifier.size(88.dp), corner = DsRadius.sm)
        Column(Modifier.weight(1f).padding(top = 2.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("${space.region.label} · ${space.areaM2}㎡", style = DsType.caption, color = c.textSub)
            Text(space.name, style = DsType.heading, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            PriceText(space.pricePerUnit, space.priceUnit, large = true)
        }
    }
}

/** USR-02-POPUP 지도 공간 미리보기(하단 시트). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MapPopupSheet(space: Space, onDismiss: () -> Unit, onDetail: () -> Unit) {
    val c = Ds.colors
    DsBottomSheet(onDismiss = onDismiss, title = "") {
        DsImage(space.thumbnailUrl, Modifier.fillMaxWidth().height(160.dp), corner = DsRadius.card) {
            if (space.photoCount > 1) Text("1 / ${space.photoCount}", style = DsType.captionStrong, color = c.text, modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp))
        }
        Spacer(Modifier.height(12.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { space.activities.forEach { DsChip(it.label, false, {}) } }
        Spacer(Modifier.height(12.dp))
        Text(space.name, style = DsType.title, color = c.text)
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            com.dasisiheung.android.core.ui.DsIcon(UiR.drawable.ic_star, tint = c.star, size = 14.dp)
            Text("${space.rating} · 후기 ${space.reviewCount} · ${space.address.removePrefix("경기도 ")}", style = DsType.caption, color = c.textSub, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FactBox("면적", "${space.areaM2}㎡", Modifier.weight(1f))
            FactBox("수용 인원", space.capacityFact, Modifier.weight(1f))
            FactBox("지역", space.region.label, Modifier.weight(1f))
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text("등록 요금", style = DsType.caption, color = c.textSub)
                Text(space.pricePerUnit?.let { "${formatWon(it)} / ${space.priceUnit}" } ?: "가격 문의", style = DsType.headingL, color = c.text)
            }
            DsButton("상세 보기", onDetail, Modifier.width(216.dp))
        }
    }
}

@Composable
private fun FactBox(label: String, value: String, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(DsRadius.sm)).background(Ds.colors.surface).padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = DsType.caption, color = Ds.colors.textSub)
        Text(value, style = DsType.bodyStrong, color = Ds.colors.text, fontSize = 14.sp)
    }
}

// ── Preview ─────────────────────────────────────────────────
// 함수마다 Light·Dark 두 장이 나온다. 이름 옆 [ ]는 피그마 화면 이름이다.

/** [USR-01-FILTER 다면 필터] */
@LightDarkPreview
@Composable
private fun FilterSelectedPreview() = PreviewTheme {
    FilterContent(
        SpaceFilter(
            regions = setOf(Region.BAEGOT),
            activities = setOf(ActivityType.POPUP, ActivityType.EXHIBIT),
            facilities = setOf(Facility.ELECTRICITY),
        ),
        count = 8, onBack = {}, onChange = {}, onReset = {}, onApply = {},
    )
}

/** [USR-01-FILTER 필터 초기화] */
@LightDarkPreview
@Composable
private fun FilterResetPreview() = PreviewTheme {
    FilterContent(SpaceFilter(), count = 24, onBack = {}, onChange = {}, onReset = {}, onApply = {})
}

private val previewMapActions = MapActions({}, {}, {}, {})
private val previewMapState = MapState(previewSpaces, null, "s1")

/** [USR-02 지도 마커 뷰] */
@LightDarkPreview
@Composable
private fun MapPreview() = PreviewTheme { MapContent(previewMapState, previewMapActions, {}, {}) }

/** [USR-02-POPUP 지도 공간 미리보기] 하단 시트 */
@LightDarkPreview
@Composable
private fun MapPopupPreview() = PreviewTheme { MapContent(previewMapState, previewMapActions, {}, {}, initialPopup = true) }