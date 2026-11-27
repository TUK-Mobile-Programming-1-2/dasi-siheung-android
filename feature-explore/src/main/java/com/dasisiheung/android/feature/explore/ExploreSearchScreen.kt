package com.dasisiheung.android.feature.explore

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.dasisiheung.android.core.data.LoadState
import com.dasisiheung.android.core.data.explore.ActivityType
import com.dasisiheung.android.core.data.explore.QuickTag
import com.dasisiheung.android.core.data.explore.Region
import com.dasisiheung.android.core.data.explore.Space
import com.dasisiheung.android.core.data.explore.SpaceFilter
import com.dasisiheung.android.core.data.explore.SpacePage
import com.dasisiheung.android.core.data.explore.SpaceRepository
import com.dasisiheung.android.core.data.explore.SpaceSort
import com.dasisiheung.android.core.data.loadInto
import com.dasisiheung.android.core.data.tryOrNull
import com.dasisiheung.android.core.ui.Ds
import com.dasisiheung.android.core.ui.DsBottomSheet
import com.dasisiheung.android.core.ui.DsButton
import com.dasisiheung.android.core.ui.DsButtonStyle
import com.dasisiheung.android.core.ui.DsChip
import com.dasisiheung.android.core.ui.DsDivider
import com.dasisiheung.android.core.ui.DsErrorState
import com.dasisiheung.android.core.ui.DsIcon
import com.dasisiheung.android.core.ui.DsIconButton
import com.dasisiheung.android.core.ui.DsSheetOption
import com.dasisiheung.android.core.ui.DsSpace
import com.dasisiheung.android.core.ui.DsStatusBody
import com.dasisiheung.android.core.ui.DsToastHost
import com.dasisiheung.android.core.ui.DsToastTone
import com.dasisiheung.android.core.ui.DsType
import com.dasisiheung.android.core.ui.dsClickable
import com.dasisiheung.android.core.ui.dsLoadingSemantics
import com.dasisiheung.android.core.ui.rememberDsToastState
import com.dasisiheung.android.core.ui.R as UiR
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
class ExploreSearchViewModel @Inject constructor(
    private val spaces: SpaceRepository,
    private val conditions: SearchConditions,
) : ViewModel() {
    private val _results = MutableStateFlow(ExploreListState())
    val results: StateFlow<ExploreListState> = _results.asStateFlow()
    val filter = conditions.filter.asStateFlow()
    val sort = conditions.sort.asStateFlow()
    val favorites = spaces.favorites
    val recentSearches = spaces.recentSearches
    val defaultPeople = conditions.people.asStateFlow()

    private var page = 0
    private var job: Job? = null
    private var loadMoreJob: Job? = null
    private var activeResults = false

    init {
        conditions.refreshStaleDates()
        viewModelScope.launch {
            combine(conditions.filter, conditions.sort) { f, s -> f to s }.collect {
                if (activeResults) reload()
            }
        }
    }

    fun activateResults() {
        if (!activeResults) {
            activeResults = true
            reload()
        }
    }

    fun submitSearch(
        keyword: String,
        dateRange: Pair<LocalDate, LocalDate>?,
        headcount: Int?,
        activities: Set<ActivityType>,
        regions: Set<Region>,
        resetDetailedFilters: Boolean = false,
    ) {
        val trimmed = keyword.trim().take(50)
        spaces.addRecentSearch(trimmed)
        if (dateRange != null) {
            conditions.setDates(dateRange.first, dateRange.second)
        } else {
            conditions.clearDates()
        }
        if (headcount != null) {
            conditions.setPeople(headcount)
        } else {
            conditions.clearPeople()
        }
        activeResults = true
        conditions.filter.update { current ->
            val base = if (resetDetailedFilters) SpaceFilter() else current
            base.copy(
                keyword = trimmed,
                dateRange = current.dateRange,
                headcount = current.headcount,
                activities = activities,
                regions = regions,
            )
        }
        reload()
    }

    fun setDates(start: LocalDate, end: LocalDate) = conditions.setDates(start, end)
    fun clearDates() = conditions.clearDates()
    fun setPeople(n: Int) = conditions.setPeople(n)
    fun clearPeople() = conditions.clearPeople()
    fun updateFilter(transform: (SpaceFilter) -> SpaceFilter) = conditions.filter.update(transform)
    fun setSort(sort: SpaceSort) { conditions.sort.value = sort }
    fun removeRecent(keyword: String) = spaces.removeRecentSearch(keyword)
    fun clearRecent() = spaces.clearRecentSearches()

    fun reload() {
        job?.cancel()
        loadMoreJob?.cancel()
        page = 0
        _results.update { it.copy(first = LoadState.Pending, loadingMore = false) }
        val first = MutableStateFlow<LoadState<Unit>>(LoadState.Pending)
        job = viewModelScope.launch {
            launch { first.collect { f -> _results.update { it.copy(first = f) } } }
            loadInto(first) {
                val p = spaces.search(conditions.filter.value, conditions.sort.value, 0)
                _results.update { it.copy(items = p.items, total = p.total, hasMore = p.hasMore, loadingMore = false) }
            }
        }
    }

    fun loadMore() {
        val s = _results.value
        if (!s.hasMore || s.loadingMore || s.first !is LoadState.Loaded) return
        _results.update { it.copy(loadingMore = true) }
        loadMoreJob = viewModelScope.launch {
            val seen = s.items.mapTo(mutableSetOf(), Space::id)
            var result: SpacePage
            var newItems: List<Space>
            var fetched = 0
            do {
                result = tryOrNull { spaces.search(conditions.filter.value, conditions.sort.value, page + 1) }
                    ?: run {
                        _results.update { it.copy(loadingMore = false) }
                        return@launch
                    }
                page++
                fetched++
                newItems = result.items.filter { seen.add(it.id) }
            } while (newItems.isEmpty() && result.hasMore && fetched < MAX_EMPTY_PAGES)
            val hasMore = result.hasMore && newItems.isNotEmpty()
            _results.update {
                val items = it.items + newItems
                it.copy(items = items, total = if (result.hasMore) it.total else items.size, hasMore = hasMore, loadingMore = false)
            }
        }
    }

    fun toggleFavorite(id: String, onAdded: () -> Unit, onError: (String) -> Unit = {}) = viewModelScope.launch {
        when (val outcome = spaces.toggleFavoriteResult(id)) {
            FavoriteToggleOutcome.Added -> onAdded()
            FavoriteToggleOutcome.Removed -> Unit
            is FavoriteToggleOutcome.Failed -> onError(outcome.message)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExploreSearchScreen(
    onBack: () -> Unit,
    onMap: () -> Unit,
    onFilter: () -> Unit,
    onSpace: (String) -> Unit,
    viewModel: ExploreSearchViewModel = hiltViewModel(),
) {
    val c = Ds.colors
    val results by viewModel.results.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val sort by viewModel.sort.collectAsStateWithLifecycle()
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    val recent by viewModel.recentSearches.collectAsStateWithLifecycle()
    val defaultPeople by viewModel.defaultPeople.collectAsStateWithLifecycle()
    val toast = rememberDsToastState()

    var initialized by rememberSaveable { mutableStateOf(false) }
    var text by rememberSaveable { mutableStateOf("") }
    var draftDateRange by remember { mutableStateOf<Pair<LocalDate, LocalDate>?>(null) }
    var draftHeadcount by rememberSaveable { mutableStateOf<Int?>(null) }
    var draftActivities by remember { mutableStateOf<Set<ActivityType>>(emptySet()) }
    var draftRegions by remember { mutableStateOf<Set<Region>>(emptySet()) }
    var showingResults by rememberSaveable { mutableStateOf(false) }
    var hasSubmitted by rememberSaveable { mutableStateOf(false) }
    var resetDetailedFilters by rememberSaveable { mutableStateOf(false) }
    var activeSheet by rememberSaveable { mutableStateOf<String?>(null) } // "date" | "people" | "sort"

    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val listState = rememberLazyListState()

    LaunchedEffect(Unit) {
        if (!initialized) {
            initialized = true
            text = filter.keyword
            draftDateRange = filter.dateRange
            draftHeadcount = filter.headcount
            draftActivities = filter.activities
            draftRegions = filter.regions
            resetDetailedFilters = false
            showingResults = false
            focusRequester.requestFocus()
        } else if (showingResults) {
            viewModel.activateResults()
        }
    }

    LaunchedEffect(filter, showingResults) {
        if (showingResults) {
            text = filter.keyword
            draftDateRange = filter.dateRange
            draftHeadcount = filter.headcount
            draftActivities = filter.activities
            draftRegions = filter.regions
            resetDetailedFilters = false
        }
    }

    val activePeriod = if (showingResults) filter.dateRange else draftDateRange
    val activePeople = if (showingResults) filter.headcount else draftHeadcount
    val hasDetailedFilters = !resetDetailedFilters && (
        filter.budget != null ||
            filter.minPrice > 0 ||
            filter.maxPrice != SpaceFilter.DEFAULT_MAX_PRICE ||
            filter.facilities.isNotEmpty() ||
            filter.quickTags.isNotEmpty()
        )
    val hasDraftConditions = text.isNotBlank() ||
        draftDateRange != null ||
        draftHeadcount != null ||
        draftActivities.isNotEmpty() ||
        draftRegions.isNotEmpty() ||
        hasDetailedFilters

    fun submit() {
        focusManager.clearFocus()
        val clearDetails = resetDetailedFilters
        resetDetailedFilters = false
        hasSubmitted = true
        showingResults = true
        viewModel.submitSearch(text, draftDateRange, draftHeadcount, draftActivities, draftRegions, clearDetails)
    }

    fun handleBack() {
        if (!showingResults && hasSubmitted) {
            focusManager.clearFocus()
            text = filter.keyword
            draftDateRange = filter.dateRange
            draftHeadcount = filter.headcount
            draftActivities = filter.activities
            draftRegions = filter.regions
            resetDetailedFilters = false
            showingResults = true
        } else {
            onBack()
        }
    }

    BackHandler(enabled = !showingResults && hasSubmitted) {
        handleBack()
    }

    val nearEnd by remember {
        derivedStateOf {
            (listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) >= listState.layoutInfo.totalItemsCount - 3
        }
    }
    LaunchedEffect(nearEnd, results.items.size, showingResults) {
        if (showingResults && nearEnd) viewModel.loadMore()
    }

    Box(Modifier.fillMaxSize().background(c.bg)) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            // 상단 검색 바 (당근마켓 스타일)
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 4.dp, end = DsSpace.gutter, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DsIconButton(UiR.drawable.ic_back, contentDescription = "뒤로", onClick = ::handleBack)

                BasicTextField(
                    value = text,
                    onValueChange = { if (it.length <= 50) text = it },
                    singleLine = true,
                    textStyle = DsType.label.copy(color = c.text),
                    cursorBrush = SolidColor(c.point),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { submit() }),
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(focusRequester)
                        .onFocusChanged { state ->
                            if (state.isFocused && showingResults) {
                                showingResults = false
                            }
                        }
                        .semantics { contentDescription = "공간 검색" },
                    decorationBox = { inner ->
                        Row(
                            Modifier
                                .height(44.dp)
                                .clip(CircleShape)
                                .background(c.surface)
                                .padding(start = 14.dp, end = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            DsIcon(UiR.drawable.ic_search, tint = c.textSub, size = 18.dp)
                            Box(Modifier.weight(1f)) {
                                if (text.isEmpty()) {
                                    Text("어떤 공간을 찾고 있나요?", style = DsType.label, color = c.textSub, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                inner()
                            }
                            if (text.isNotEmpty()) {
                                Box(
                                    Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .dsClickable(
                                            onClick = {
                                                text = ""
                                                showingResults = false
                                                focusRequester.requestFocus()
                                            },
                                            onClickLabel = "검색어 지우기",
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    DsIcon(UiR.drawable.ic_close, tint = c.textSub, size = 16.dp)
                                }
                            }
                        }
                    },
                )

                if (showingResults) {
                    RoundIconButton(UiR.drawable.ic_map, "지도로 보기", onMap)
                }
            }

            // 날짜 · 인원 선택 바
            ExploreDatePeopleBar(
                dateRange = activePeriod,
                headcount = activePeople,
                onTapDate = {
                    focusManager.clearFocus()
                    activeSheet = "date"
                },
                onClearDate = {
                    draftDateRange = null
                    if (showingResults) viewModel.clearDates()
                },
                onTapPeople = {
                    focusManager.clearFocus()
                    activeSheet = "people"
                },
                onClearPeople = {
                    draftHeadcount = null
                    if (showingResults) viewModel.clearPeople()
                },
                modifier = Modifier.padding(horizontal = DsSpace.gutter).padding(top = 4.dp, bottom = 10.dp),
            )

            if (!showingResults) {
                // 검색 입력 모드
                Column(
                    Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = DsSpace.gutter)
                        .padding(top = 8.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(24.dp),
                ) {
                    if (recent.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text("최근 검색어", style = DsType.heading, color = c.text, modifier = Modifier.weight(1f))
                                Text(
                                    "전체 삭제",
                                    style = DsType.caption,
                                    color = c.textSub,
                                    modifier = Modifier
                                        .heightIn(min = 36.dp)
                                        .dsClickable(onClick = {
                                            viewModel.clearRecent()
                                            toast.show("최근 검색어를 지웠어요")
                                        })
                                        .padding(horizontal = 4.dp, vertical = 8.dp),
                                )
                            }
                            Column {
                                recent.forEachIndexed { index, term ->
                                    Row(
                                        Modifier.fillMaxWidth().heightIn(min = 44.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Row(
                                            Modifier
                                                .weight(1f)
                                                .heightIn(min = 44.dp)
                                                .dsClickable(onClick = {
                                                    text = term
                                                    submit()
                                                }),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            DsIcon(UiR.drawable.ic_search, tint = c.textSub, size = 16.dp)
                                            Text(term, style = DsType.body, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        Box(
                                            Modifier
                                                .size(width = 36.dp, height = 44.dp)
                                                .dsClickable(
                                                    onClick = {
                                                        viewModel.removeRecent(term)
                                                        toast.show("최근 검색어를 지웠어요")
                                                    },
                                                    onClickLabel = "$term 지우기",
                                                ),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            DsIcon(UiR.drawable.ic_close, tint = c.textSub, size = 14.dp)
                                        }
                                    }
                                    if (index < recent.lastIndex) DsDivider()
                                }
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("활동 목적", style = DsType.heading, color = c.text)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            ActivityType.entries.forEach { activity ->
                                DsChip(activity.label, activity in draftActivities, onClick = {
                                    draftActivities = if (activity in draftActivities) draftActivities - activity else draftActivities + activity
                                })
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("지역", style = DsType.heading, color = c.text)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            DsChip("시흥 전체", draftRegions.isEmpty(), onClick = {
                                draftRegions = emptySet()
                            })
                            Region.entries.forEach { region ->
                                DsChip(region.label, region in draftRegions, onClick = {
                                    draftRegions = if (region in draftRegions) draftRegions - region else draftRegions + region
                                })
                            }
                        }
                    }
                }

                DsDivider()
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(c.bg)
                        .navigationBarsPadding()
                        .padding(horizontal = DsSpace.gutter, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (hasDraftConditions) {
                        DsButton(
                            "초기화",
                            onClick = {
                                text = ""
                                draftDateRange = null
                                draftHeadcount = null
                                draftActivities = emptySet()
                                draftRegions = emptySet()
                                resetDetailedFilters = true
                            },
                            modifier = Modifier.width(96.dp),
                            style = DsButtonStyle.Secondary,
                        )
                    }
                    DsButton("공간 검색하기", onClick = ::submit, modifier = Modifier.weight(1f))
                }
            } else {
                // 검색 결과 모드
                LazyColumn(
                    Modifier.weight(1f).navigationBarsPadding(),
                    state = listState,
                    contentPadding = PaddingValues(bottom = 24.dp),
                ) {
                    item(key = "result-controls") {
                        Column(Modifier.padding(horizontal = DsSpace.gutter).padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(QuickTag.FREE_PARKING, QuickTag.NEGOTIABLE).forEach { t ->
                                    val label = if (t == QuickTag.FREE_PARKING) "주차 가능" else t.label
                                    DsChip(label, t in filter.quickTags, {
                                        viewModel.updateFilter { f ->
                                            val next = if (t in f.quickTags) f.quickTags - t else f.quickTags + t
                                            f.copy(quickTags = next)
                                        }
                                    })
                                }
                            }

                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterButton(filter.count, onFilter)
                                filter.activities.forEach { a ->
                                    RemovableChip(a.label) { viewModel.updateFilter { f -> f.copy(activities = f.activities - a) } }
                                }
                                filter.regions.forEach { r ->
                                    RemovableChip(r.label) { viewModel.updateFilter { f -> f.copy(regions = f.regions - r) } }
                                }
                            }

                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    when (results.first) {
                                        is LoadState.Loaded -> results.total?.let { "공간 ${it}곳" }.orEmpty()
                                        LoadState.Failed -> ""
                                        else -> "공간 찾는 중"
                                    },
                                    style = DsType.labelBold,
                                    color = c.text,
                                    modifier = Modifier.weight(1f),
                                )
                                Row(
                                    Modifier.heightIn(min = 40.dp).dsClickable(onClick = { activeSheet = "sort" }, onClickLabel = "정렬 바꾸기"),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(sort.label, style = DsType.captionStrong, color = c.textSub)
                                    DsIcon(UiR.drawable.ic_chevron_down_14, tint = c.textSub, size = 16.dp)
                                }
                            }
                        }
                    }

                    when (results.first) {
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
                                onRetry = viewModel::reload,
                                secondaryAction = {
                                    DsButton("필터 조정", onFilter, Modifier.widthIn(max = 200.dp), style = DsButtonStyle.Ghost)
                                },
                            )
                        }
                        is LoadState.Loaded -> {
                            if (results.items.isEmpty()) {
                                item(key = "empty") {
                                    DsStatusBody(
                                        UiR.drawable.ic_search, c.point, c.pointTint,
                                        "조건에 맞는 공간이 없어요", "필터를 줄이거나 다른 검색어를 입력해 보세요.",
                                        Modifier.padding(horizontal = DsSpace.gutter).height(420.dp),
                                    ) { DsButton("필터 조정하기", onFilter, Modifier.widthIn(max = 200.dp), style = DsButtonStyle.Secondary) }
                                }
                            } else {
                                items(results.items, key = { it.id }) { s ->
                                    Box(Modifier.padding(horizontal = DsSpace.gutter).padding(top = 20.dp)) {
                                        SpaceListCard(
                                            s,
                                            s.id in favorites,
                                            { viewModel.toggleFavorite(s.id, { toast.show("찜한 공간에 추가했어요") }) { toast.show(it, DsToastTone.Error) } },
                                            { onSpace(s.id) },
                                        )
                                    }
                                }
                                if (results.loadingMore) {
                                    item(key = "more") {
                                        SkeletonSpaceCard(Modifier.padding(horizontal = DsSpace.gutter).padding(top = 20.dp).dsLoadingSemantics())
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        DsToastHost(toast, bottomPadding = 16.dp)
    }

    when (activeSheet) {
        "date" -> DateRangeDialog(
            start = activePeriod?.first,
            end = activePeriod?.second,
            booked = emptySet(),
            onDismiss = { activeSheet = null },
            onConfirm = { s, e ->
                draftDateRange = s to e
                if (showingResults) viewModel.setDates(s, e)
                activeSheet = null
            },
            searchOnly = true,
            onClear = {
                draftDateRange = null
                if (showingResults) viewModel.clearDates()
                activeSheet = null
            },
        )
        "people" -> PeopleSheet(
            initial = activePeople ?: defaultPeople,
            max = 50,
            onDismiss = { activeSheet = null },
            onConfirm = { n ->
                draftHeadcount = n
                if (showingResults) viewModel.setPeople(n)
                activeSheet = null
            },
            onClear = if (activePeople != null) {
                {
                    draftHeadcount = null
                    if (showingResults) viewModel.clearPeople()
                    activeSheet = null
                }
            } else {
                null
            },
        )
        "sort" -> DsBottomSheet(onDismiss = { activeSheet = null }, title = "정렬") {
            SpaceSort.entries.forEach { s ->
                DsSheetOption(s.label, s == sort, onClick = { viewModel.setSort(s); activeSheet = null })
            }
        }
    }
}
