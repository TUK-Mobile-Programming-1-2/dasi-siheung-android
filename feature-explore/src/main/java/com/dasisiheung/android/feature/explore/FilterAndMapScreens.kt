package com.dasisiheung.android.feature.explore

import com.dasisiheung.android.core.ui.DsImage
import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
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
import com.dasisiheung.android.core.ui.DsIcon
import com.dasisiheung.android.core.ui.DsRadius
import com.dasisiheung.android.core.ui.DsSpace
import com.dasisiheung.android.core.ui.DsSubScreen
import com.dasisiheung.android.core.ui.DsInputField
import com.dasisiheung.android.core.ui.DsToastHost
import com.dasisiheung.android.core.ui.DsTopBar
import com.dasisiheung.android.core.ui.DsType
import com.dasisiheung.android.core.ui.LightDarkPreview
import com.dasisiheung.android.core.ui.PreviewTheme
import com.dasisiheung.android.core.ui.dsClickable
import com.dasisiheung.android.core.ui.DsToastTone
import com.dasisiheung.android.core.ui.rememberDsToastState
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
data class MapActions(
    val onBack: () -> Unit,
    val onList: () -> Unit,
    val onSearch: () -> Unit,
    val onSpace: (String) -> Unit,
    val onFilter: () -> Unit = {},
    val onPermissionGuide: () -> Unit = {},
)

/** USR-02 카카오맵 공간 지도 마커 뷰 (+ USR-02-POPUP 지도 공간 미리보기). */
@Composable
fun MapScreen(actions: MapActions, viewModel: MapViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    MapContent(
        state = state,
        actions = actions,
        onRegion = { viewModel.selectRegion(it) },
        onSelect = viewModel::select,
        onOpenPopup = viewModel::loadPopupDetail,
        onFocusLocation = viewModel::focusCoordinates,
        onUserCameraMoved = viewModel::onUserCameraMoved,
        onSearchHere = viewModel::searchInCurrentMap,
        onReload = viewModel::reload,
    )
}

@Composable
internal fun MapContent(
    state: MapState,
    actions: MapActions,
    onRegion: (Region?) -> Unit,
    onSelect: (String) -> Unit,
    onOpenPopup: (String) -> Unit = {},
    onFocusLocation: (Double, Double) -> Unit = { _, _ -> },
    onUserCameraMoved: (Double, Double) -> Unit = { _, _ -> },
    onSearchHere: () -> Unit = {},
    onReload: () -> Unit = {},
    initialPopup: Boolean = false,
) {
    val c = Ds.colors
    val context = LocalContext.current
    val toast = rememberDsToastState()
    var popup by rememberSaveable { mutableStateOf(initialPopup) }
    var userLocation by remember { mutableStateOf<Pair<Double, Double>?>(null) }

    fun moveToLastKnownLocation(): Boolean {
        val coords = lastKnownCoordinates(context) ?: return false
        userLocation = coords
        onFocusLocation(coords.first, coords.second)
        return true
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            if (!moveToLastKnownLocation()) {
                toast.show("현재 위치를 찾을 수 없어요", DsToastTone.Error)
            }
        } else {
            toast.show("위치 권한을 허용해 주세요", DsToastTone.Error)
            actions.onPermissionGuide()
        }
    }

    Box(Modifier.fillMaxSize().background(c.bg)) {
        Column(Modifier.fillMaxSize()) {
            DsTopBar(title = "시흥시 공간 지도", onBack = actions.onBack)
            Column(
                Modifier.padding(horizontal = DsSpace.gutter).padding(top = 4.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SearchPill("공간명, 활동 목적 검색", Modifier.weight(1f), onClick = actions.onSearch)
                    RoundIconButton(UiR.drawable.ic_list, "목록으로 보기", actions.onList)
                }
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterButton(state.filterCount, actions.onFilter)
                    DsChip("시흥시 전체", state.region == null, { onRegion(null) })
                    Region.entries.forEach { r -> DsChip(r.label, state.region == r, { onRegion(r) }) }
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                KakaoSpaceMap(
                    spaces = state.spaces,
                    selectedId = state.selectedId,
                    cameraTarget = state.cameraTarget,
                    cameraTrigger = state.cameraTrigger,
                    userLocation = userLocation,
                    onSelect = onSelect,
                    onFallbackList = actions.onList,
                    onUserCameraMove = onUserCameraMoved,
                    modifier = Modifier.fillMaxSize(),
                )
                if (state.failed) {
                    MapStatusPill(
                        text = "공간을 불러오지 못했어요 · 다시 시도",
                        onClick = onReload,
                        modifier = Modifier.align(Alignment.TopCenter).padding(top = 12.dp),
                    )
                } else {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .align(Alignment.TopCenter)
                            .padding(horizontal = DsSpace.gutter, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (!state.loading) {
                            MapStatusPill(
                                text = if (state.spaces.isEmpty()) "조건에 맞는 공간이 없어요" else "공간 ${state.spaces.size}곳",
                                icon = UiR.drawable.ic_pin,
                                iconTint = c.point,
                                onClick = null,
                            )
                        } else {
                            Spacer(Modifier.size(1.dp))
                        }
                        if (state.searchHerePending) {
                            MapStatusPill(
                                text = "현 지도에서 검색",
                                icon = UiR.drawable.ic_search,
                                iconTint = c.bg,
                                containerColor = c.text,
                                contentColor = c.bg,
                                onClick = onSearchHere,
                            )
                        }
                    }
                }
                RoundIconButton(
                    icon = UiR.drawable.ic_gps,
                    contentDescription = "내 위치로",
                    onClick = {
                        val hasPermission = ContextCompat.checkSelfPermission(
                            context, Manifest.permission.ACCESS_FINE_LOCATION,
                        ) == PackageManager.PERMISSION_GRANTED || ContextCompat.checkSelfPermission(
                            context, Manifest.permission.ACCESS_COARSE_LOCATION,
                        ) == PackageManager.PERMISSION_GRANTED
                        if (hasPermission) {
                            if (!moveToLastKnownLocation()) {
                                toast.show("현재 위치를 찾을 수 없어요", DsToastTone.Error)
                            }
                        } else {
                            permissionLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION,
                                ),
                            )
                        }
                    },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = DsSpace.gutter, bottom = if (state.selected != null) 140.dp else 20.dp)
                        .shadow(6.dp, CircleShape),
                    raised = true,
                )
                state.selected?.let { s ->
                    MapPreviewCard(
                        space = s,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(horizontal = DsSpace.gutter, vertical = 14.dp),
                    ) {
                        onOpenPopup(s.id)
                        popup = true
                    }
                }
            }
        }
        DsToastHost(toast, bottomPadding = 16.dp)
    }
    val selected = state.selected
    if (popup && selected != null) {
        val detail = state.popupSpace?.takeIf { it.id == selected.id } ?: selected
        MapPopupSheet(
            space = detail,
            onDismiss = { popup = false },
            onDetail = { popup = false; actions.onSpace(detail.id) },
        )
    }
}

@Composable
private fun MapStatusPill(
    text: String,
    icon: Int? = null,
    iconTint: androidx.compose.ui.graphics.Color = Ds.colors.text,
    containerColor: androidx.compose.ui.graphics.Color = Ds.colors.surfaceRaised,
    contentColor: androidx.compose.ui.graphics.Color = Ds.colors.text,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val base = modifier
        .shadow(6.dp, CircleShape)
        .clip(CircleShape)
        .background(containerColor)
    Row(
        if (onClick != null) base.dsClickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 9.dp)
        else base.padding(horizontal = 14.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) DsIcon(icon, tint = iconTint, size = 14.dp)
        Text(text, style = DsType.captionStrong, color = contentColor)
    }
}

private fun lastKnownCoordinates(context: Context): Pair<Double, Double>? {
    val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
    val best = buildList {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            try {
                lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)?.let(::add)
            } catch (_: SecurityException) {
            }
        }
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        ) {
            try {
                lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)?.let(::add)
            } catch (_: SecurityException) {
            }
            try {
                lm.getLastKnownLocation(LocationManager.PASSIVE_PROVIDER)?.let(::add)
            } catch (_: SecurityException) {
            }
        }
    }.maxByOrNull { it.time } ?: return null
    return best.latitude to best.longitude
}

/** 지도 아래 미리보기 카드(preview-card). 누르면 미리보기 시트를 연다. */
@Composable
private fun MapPreviewCard(space: Space, modifier: Modifier, onClick: () -> Unit) {
    val c = Ds.colors
    Row(
        modifier.fillMaxWidth().shadow(12.dp, RoundedCornerShape(DsRadius.card)).clip(RoundedCornerShape(DsRadius.card))
            .background(c.surfaceRaised).dsClickable(onClick = onClick).padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DsImage(space.thumbnailUrl, Modifier.size(88.dp), corner = DsRadius.sm)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("${space.region.label} · ${space.areaM2}㎡", style = DsType.caption, color = c.textSub)
                DsIcon(UiR.drawable.ic_star_fill, tint = c.star, size = 12.dp)
                Text("${space.rating}", style = DsType.captionStrong, color = c.text)
            }
            Text(space.name, style = DsType.heading, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            PriceText(space.pricePerUnit, space.priceUnit, large = true)
        }
        DsIcon(UiR.drawable.ic_right_16, tint = c.textSub, size = 16.dp)
    }
}

/** USR-02-POPUP 지도 공간 미리보기(하단 시트). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MapPopupSheet(space: Space, onDismiss: () -> Unit, onDetail: () -> Unit) {
    val c = Ds.colors
    val photos = remember(space.id, space.photoUrls, space.thumbnailUrl) {
        space.photoUrls.ifEmpty { listOfNotNull(space.thumbnailUrl) }.take(5)
    }
    DsBottomSheet(onDismiss = onDismiss, title = "") {
        if (photos.size > 1) {
            val pager = rememberPagerState(pageCount = { photos.size })
            Box(Modifier.fillMaxWidth().height(160.dp)) {
                HorizontalPager(pager, Modifier.fillMaxSize()) { page ->
                    DsImage(photos[page], Modifier.fillMaxSize(), corner = DsRadius.card)
                }
                Box(
                    Modifier
                        .align(Alignment.BottomEnd)
                        .padding(12.dp)
                        .clip(CircleShape)
                        .background(c.shade)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text("${pager.currentPage + 1} / ${photos.size}", style = DsType.captionStrong, color = c.onMedia)
                }
            }
        } else {
            DsImage(photos.firstOrNull(), Modifier.fillMaxWidth().height(160.dp), corner = DsRadius.card)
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