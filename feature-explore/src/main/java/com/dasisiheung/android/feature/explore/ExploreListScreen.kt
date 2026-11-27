package com.dasisiheung.android.feature.explore

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dasisiheung.android.core.data.LoadState
import com.dasisiheung.android.core.data.explore.QuickTag
import com.dasisiheung.android.core.data.explore.SpaceFilter
import com.dasisiheung.android.core.data.explore.SpaceSort
import com.dasisiheung.android.core.ui.Ds
import com.dasisiheung.android.core.ui.DsBottomSheet
import com.dasisiheung.android.core.ui.DsButton
import com.dasisiheung.android.core.ui.DsButtonStyle
import com.dasisiheung.android.core.ui.DsChip
import com.dasisiheung.android.core.ui.DsIcon
import com.dasisiheung.android.core.ui.DsIconButton
import com.dasisiheung.android.core.ui.DsSheetOption
import com.dasisiheung.android.core.ui.DsSpace
import com.dasisiheung.android.core.ui.DsStatusBody
import com.dasisiheung.android.core.ui.DsErrorState
import com.dasisiheung.android.core.ui.DsTabHeader
import com.dasisiheung.android.core.ui.DsToastHost
import com.dasisiheung.android.core.ui.DsToastTone
import com.dasisiheung.android.core.ui.DsType
import com.dasisiheung.android.core.ui.LightDarkPreview
import com.dasisiheung.android.core.ui.PreviewTheme
import com.dasisiheung.android.core.ui.dsClickable
import com.dasisiheung.android.core.ui.dsLoadingSemantics
import com.dasisiheung.android.core.ui.rememberDsToastState
import com.dasisiheung.android.core.ui.R as UiR

/** 공간 탐색 목록에서 나가는 길. */
data class ExploreListActions(
    val onNotifications: () -> Unit,
    val onMap: () -> Unit,
    val onFilter: () -> Unit,
    val onSpace: (String) -> Unit,
)

/**
 * USR-01 공간 탐색 목록 (+ 목록 불러오는 중, 검색 결과 없음, SEARCH 공간 불러오기 실패,
 * USR-01-SORT 정렬 선택, USR-01 목록 · 지연 로딩, TOAST 최근 검색어 삭제, TOAST 찜 추가).
 * 홈 탭 안의 화면이라 탭바가 보인다.
 */
@Composable
fun ExploreListScreen(actions: ExploreListActions, viewModel: ExploreListViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val sort by viewModel.sort.collectAsStateWithLifecycle()
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    val recent by viewModel.recentSearches.collectAsStateWithLifecycle()
    val defaultPeople by viewModel.defaultPeople.collectAsStateWithLifecycle()
    ExploreListContent(
        state = state, filter = filter, sort = sort, favorites = favorites, recentSearches = recent,
        defaultPeople = defaultPeople,
        actions = actions,
        onSearch = viewModel::search,
        onSetDates = viewModel::setDates,
        onClearDates = viewModel::clearDates,
        onSetPeople = viewModel::setPeople,
        onClearPeople = viewModel::clearPeople,
        onFilterChange = { viewModel.updateFilter(it) },
        onSort = viewModel::setSort,
        onRemoveRecent = viewModel::removeRecent,
        onClearRecent = viewModel::clearRecent,
        onReload = viewModel::reload,
        onLoadMore = viewModel::loadMore,
        onFavorite = { id, added, error -> viewModel.toggleFavorite(id, added, error) },
    )
}

@Composable
internal fun ExploreListContent(
    state: ExploreListState,
    filter: SpaceFilter,
    sort: SpaceSort,
    favorites: Set<String>,
    recentSearches: List<String>,
    defaultPeople: Int = 1,
    actions: ExploreListActions,
    onSearch: (String) -> Unit,
    onSetDates: (java.time.LocalDate, java.time.LocalDate) -> Unit = { _, _ -> },
    onClearDates: () -> Unit = {},
    onSetPeople: (Int) -> Unit = {},
    onClearPeople: () -> Unit = {},
    onFilterChange: ((SpaceFilter) -> SpaceFilter) -> Unit,
    onSort: (SpaceSort) -> Unit,
    onRemoveRecent: (String) -> Unit,
    onClearRecent: () -> Unit,
    onReload: () -> Unit,
    onLoadMore: () -> Unit,
    onFavorite: (id: String, onAdded: () -> Unit, onError: (String) -> Unit) -> Unit,
    initialSortSheet: Boolean = false,
    initialToast: String? = null,
) {
    val c = Ds.colors
    val toast = rememberDsToastState(initialToast)
    var sortSheet by rememberSaveable { mutableStateOf(initialSortSheet) }
    var picking by rememberSaveable { mutableStateOf<String?>(null) } // "date" | "people"
    var query by rememberSaveable(filter.keyword) { mutableStateOf(filter.keyword) }
    val focus = LocalFocusManager.current
    val listState = rememberLazyListState()

    // 끝에서 3개 남았을 때 다음 페이지를 부른다(정의서 로딩 정책).
    val nearEnd by remember { derivedStateOf { (listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) >= listState.layoutInfo.totalItemsCount - 3 } }
    LaunchedEffect(nearEnd, state.items.size) { if (nearEnd) onLoadMore() }

    Box(Modifier.fillMaxSize().background(c.bg)) {
        Column(Modifier.fillMaxSize()) {
            DsTabHeader("공간 탐색") {
                DsIconButton(UiR.drawable.ic_bell, contentDescription = "알림", onClick = actions.onNotifications)
            }
            LazyColumn(Modifier.weight(1f), state = listState, contentPadding = PaddingValues(bottom = 24.dp)) {
                item(key = "controls") {
                    Column(Modifier.padding(horizontal = DsSpace.gutter), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        // search-row: 검색 입력 + 지도 버튼
                        Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SearchInput(query, { query = it }, Modifier.weight(1f)) { onSearch(query); focus.clearFocus() }
                            RoundIconButton(UiR.drawable.ic_map, "지도로 보기", actions.onMap)
                        }
                        ExploreDatePeopleBar(
                            dateRange = filter.dateRange,
                            headcount = filter.headcount,
                            onTapDate = { focus.clearFocus(); picking = "date" },
                            onClearDate = onClearDates,
                            onTapPeople = { focus.clearFocus(); picking = "people" },
                            onClearPeople = onClearPeople,
                        )
                        if (recentSearches.isNotEmpty()) {
                            RecentSearches(
                                recentSearches,
                                onPick = { query = it; onSearch(it) },
                                onRemove = { onRemoveRecent(it); toast.show("최근 검색어를 지웠어요") },
                                onClear = { onClearRecent(); toast.show("최근 검색어를 지웠어요") },
                            )
                        }
                        // 빠른 조건 칩
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(QuickTag.FREE_PARKING, QuickTag.NEGOTIABLE).forEach { t ->
                                val label = if (t == QuickTag.FREE_PARKING) "주차 가능" else t.label
                                DsChip(label, t in filter.quickTags, { onFilterChange { f -> f.copy(quickTags = f.quickTags.toggle(t)) } })
                            }
                        }
                        // filter-bar: 필터 n + 고른 활동·지역 칩(× 로 빼기)
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterButton(filter.count, actions.onFilter)
                            filter.activities.forEach { a -> RemovableChip(a.label) { onFilterChange { f -> f.copy(activities = f.activities - a) } } }
                            filter.regions.forEach { r -> RemovableChip(r.label) { onFilterChange { f -> f.copy(regions = f.regions - r) } } }
                        }
                        // 결과 수 + 정렬
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                when (state.first) {
                                    is LoadState.Loaded -> state.total?.let { "공간 ${it}곳" }.orEmpty()
                                    LoadState.Failed -> ""
                                    else -> "공간 찾는 중"
                                },
                                style = DsType.labelBold, color = c.text, modifier = Modifier.weight(1f),
                            )
                            Row(Modifier.heightIn(min = 48.dp).dsClickable(onClick = { sortSheet = true }, onClickLabel = "정렬 바꾸기"), verticalAlignment = Alignment.CenterVertically) {
                                Text(sort.label, style = DsType.captionStrong, color = c.textSub)
                                DsIcon(UiR.drawable.ic_chevron_down_14, tint = c.textSub, size = 16.dp)
                            }
                        }
                    }
                }
                when (state.first) {
                    LoadState.Pending -> Unit
                    LoadState.Skeleton -> item(key = "skeleton") {
                        Column(Modifier.padding(horizontal = DsSpace.gutter).padding(top = 12.dp).dsLoadingSemantics(), verticalArrangement = Arrangement.spacedBy(24.dp)) {
                            repeat(3) { SkeletonSpaceCard() }
                        }
                    }
                    LoadState.Failed -> item(key = "failed") {
                        DsErrorState(
                            title = "공간을 불러오지 못했어요",
                            message = "네트워크 상태를 확인한 뒤 다시 시도해 주세요.\n고른 조건은 그대로 남아 있어요.",
                            modifier = Modifier.padding(horizontal = DsSpace.gutter),
                            onRetry = onReload,
                            secondaryAction = {
                                DsButton("필터 조정", actions.onFilter, Modifier.widthIn(max = 200.dp), style = DsButtonStyle.Ghost)
                            },
                        )
                    }
                    is LoadState.Loaded -> {
                        if (state.items.isEmpty()) {
                            item(key = "empty") {
                                DsStatusBody(
                                    UiR.drawable.ic_search, c.point, c.pointTint,
                                    "조건에 맞는 공간이 없어요", "필터를 줄이거나 다른 지역을 골라 보세요.",
                                    Modifier.padding(horizontal = DsSpace.gutter).height(440.dp), // LazyColumn 안이라 높이를 정해 준다
                                ) { DsButton("필터 조정하기", actions.onFilter, Modifier.widthIn(max = 200.dp), style = DsButtonStyle.Secondary) }
                            }
                        } else {
                            items(state.items, key = { it.id }) { s ->
                                Box(Modifier.padding(horizontal = DsSpace.gutter).padding(top = 20.dp)) {
                                    SpaceListCard(
                                        s,
                                        s.id in favorites,
                                        { onFavorite(s.id, { toast.show("찜한 공간에 추가했어요") }) { toast.show(it, DsToastTone.Error) } },
                                        { actions.onSpace(s.id) },
                                    )
                                }
                            }
                            // 다음 페이지 불러오는 동안 목록 끝에 스켈레톤 카드 1개(USR-01 목록 · 지연 로딩).
                            if (state.loadingMore) item(key = "more") {
                                SkeletonSpaceCard(Modifier.padding(horizontal = DsSpace.gutter).padding(top = 20.dp).dsLoadingSemantics())
                            }
                        }
                    }
                }
            }
        }
        DsToastHost(toast, bottomPadding = 16.dp)
    }

    if (sortSheet) {
        DsBottomSheet(onDismiss = { sortSheet = false }, title = "정렬") {
            SpaceSort.entries.forEach { s -> DsSheetOption(s.label, s == sort, onClick = { onSort(s); sortSheet = false }) }
        }
    }

    when (picking) {
        "date" -> DateRangeDialog(
            start = filter.dateRange?.first,
            end = filter.dateRange?.second,
            booked = emptySet(),
            onDismiss = { picking = null },
            onConfirm = { s, e -> onSetDates(s, e); picking = null },
            searchOnly = true,
            onClear = { onClearDates(); picking = null },
        )
        "people" -> PeopleSheet(
            initial = filter.headcount ?: defaultPeople,
            max = 50,
            onDismiss = { picking = null },
            onConfirm = { onSetPeople(it); picking = null },
            onClear = if (filter.headcount != null) {
                { onClearPeople(); picking = null }
            } else {
                null
            },
        )
    }
}

private fun <T> Set<T>.toggle(v: T) = if (v in this) this - v else this + v

/** 검색 입력(search): 회색 알약 안 입력란. 키보드 검색 버튼으로 찾는다. */
@Composable
private fun SearchInput(value: String, onChange: (String) -> Unit, modifier: Modifier, onDone: () -> Unit) {
    val c = Ds.colors
    BasicTextField(
        value = value,
        onValueChange = onChange,
        singleLine = true,
        textStyle = DsType.label.copy(color = c.text),
        cursorBrush = SolidColor(c.point),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onDone() }),
        modifier = modifier.semantics { contentDescription = "공간 검색" },
        decorationBox = { inner ->
            Row(
                Modifier.height(48.dp).clip(RoundedCornerShape(24.dp)).background(c.surface).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                DsIcon(UiR.drawable.ic_search, tint = c.text, size = 20.dp)
                Box(Modifier.weight(1f)) {
                    if (value.isEmpty()) Text("공간명, 활동 목적 검색", style = DsType.label, color = c.textSub, maxLines = 1)
                    inner()
                }
            }
        },
    )
}

/** 최근 검색: 검색어(×로 지우기) + 전체 삭제. */
@Composable
private fun RecentSearches(items: List<String>, onPick: (String) -> Unit, onRemove: (String) -> Unit, onClear: () -> Unit) {
    val c = Ds.colors
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("최근 검색", style = DsType.caption, color = c.textSub)
        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()).padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            items.forEach { k ->
                Text(k, style = DsType.labelBold, color = c.text, modifier = Modifier.heightIn(min = 40.dp).dsClickable(onClick = { onPick(k) }).padding(start = 4.dp, top = 11.dp))
                DsIconButton(UiR.drawable.ic_close, contentDescription = "$k 지우기", onClick = { onRemove(k) }, iconSize = 14.dp, modifier = Modifier.padding(0.dp))
            }
        }
        Text("전체 삭제", style = DsType.caption, color = c.textSub, modifier = Modifier.heightIn(min = 40.dp).dsClickable(onClick = onClear).padding(start = 8.dp, top = 12.dp))
    }
}

// ── Preview ─────────────────────────────────────────────────
// 함수마다 Light·Dark 두 장이 나온다. 이름 옆 [ ]는 피그마 화면 이름이다.

private val previewListActions = ExploreListActions({}, {}, {}, {})
private val previewFilter = SpaceFilter(activities = setOf(com.dasisiheung.android.core.data.explore.ActivityType.POPUP, com.dasisiheung.android.core.data.explore.ActivityType.EXHIBIT))

@Composable
private fun ExploreListPreview(
    state: ExploreListState,
    recent: List<String> = listOf("팝업", "공방"),
    sortSheet: Boolean = false,
    toastText: String? = null,
) = PreviewTheme {
    ExploreListContent(
        state = state, filter = previewFilter, sort = SpaceSort.LATEST, favorites = emptySet(), recentSearches = recent,
        actions = previewListActions, onSearch = {}, onFilterChange = {}, onSort = {}, onRemoveRecent = {}, onClearRecent = {},
        onReload = {}, onLoadMore = {}, onFavorite = { _, _, _ -> }, initialSortSheet = sortSheet, initialToast = toastText,
    )
}

private val loadedState = ExploreListState(LoadState.Loaded(Unit), previewSpaces, 8, hasMore = false)

/** [USR-01 공간 탐색 목록] */
@LightDarkPreview
@Composable
private fun ExploreListLoadedPreview() = ExploreListPreview(loadedState)

/** [USR-01 목록 불러오는 중] */
@LightDarkPreview
@Composable
private fun ExploreListSkeletonPreview() = ExploreListPreview(ExploreListState(LoadState.Skeleton), recent = emptyList())

/** [USR-01 검색 결과 없음] */
@LightDarkPreview
@Composable
private fun ExploreListEmptyPreview() = ExploreListPreview(ExploreListState(LoadState.Loaded(Unit), emptyList(), 0), recent = emptyList())

/** [SEARCH 공간 불러오기 실패] */
@LightDarkPreview
@Composable
private fun ExploreListFailedPreview() = ExploreListPreview(ExploreListState(LoadState.Failed), recent = emptyList())

/** [USR-01-SORT 정렬 선택] 하단 시트 */
@LightDarkPreview
@Composable
private fun ExploreListSortPreview() = ExploreListPreview(loadedState, sortSheet = true)

/** [USR-01 목록 · 지연 로딩] 목록 끝에 스켈레톤 카드 1개 */
@LightDarkPreview
@Composable
private fun ExploreListLoadingMorePreview() =
    ExploreListPreview(ExploreListState(LoadState.Loaded(Unit), previewSpaces.take(1), 24, hasMore = true, loadingMore = true), recent = emptyList())

/** [TOAST 최근 검색어 삭제] */
@LightDarkPreview
@Composable
private fun ExploreListRecentToastPreview() = ExploreListPreview(loadedState, toastText = "최근 검색어를 지웠어요")

/** [TOAST 찜 추가] */
@LightDarkPreview
@Composable
private fun ExploreListFavToastPreview() = ExploreListPreview(loadedState, recent = listOf("팝업", "공방"), toastText = "찜한 공간에 추가했어요")
