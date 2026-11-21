package com.dasisiheung.android.feature.explore

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dasisiheung.android.core.data.LoadState
import com.dasisiheung.android.core.data.explore.ActivityType
import com.dasisiheung.android.core.data.explore.Application
import com.dasisiheung.android.core.data.explore.ApplicationDraft
import com.dasisiheung.android.core.data.explore.ApplicationRepository
import com.dasisiheung.android.core.data.explore.BeforeAfter
import com.dasisiheung.android.core.data.explore.CancelResult
import com.dasisiheung.android.core.data.explore.ChatMessage
import com.dasisiheung.android.core.data.explore.ChatRoom
import com.dasisiheung.android.core.data.explore.ChatRoomRepository
import com.dasisiheung.android.core.data.explore.InboxItem
import com.dasisiheung.android.core.data.explore.InboxRepository
import com.dasisiheung.android.core.data.explore.PriceAgreement
import com.dasisiheung.android.core.data.explore.Region
import com.dasisiheung.android.core.data.explore.Review
import com.dasisiheung.android.core.data.explore.ReviewSort
import com.dasisiheung.android.core.data.explore.ReviewSummary
import com.dasisiheung.android.core.data.explore.Space
import com.dasisiheung.android.core.data.explore.SpaceFilter
import com.dasisiheung.android.core.data.explore.SpacePage
import com.dasisiheung.android.core.data.explore.SpaceRepository
import com.dasisiheung.android.core.data.explore.SpaceSort
import com.dasisiheung.android.core.data.explore.ThemeArea
import com.dasisiheung.android.core.data.loadInto
import com.dasisiheung.android.core.data.remote.ApiException
import com.dasisiheung.android.core.data.remote.searchablePeriod
import com.dasisiheung.android.core.data.tryOrNull
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import javax.inject.Inject
import javax.inject.Singleton

/*
 * 03 탐색·신청 ViewModel 모음. 화면(…Content)은 여기서 만든 상태만 받아 그린다.
 */

// ── 공통: 검색 조건 ─────────────────────────────────────────

/**
 * 홈·탐색 목록·필터·지도가 함께 보는 검색 조건(필터·정렬·이용 날짜·인원).
 * 화면을 오가도 조건이 그대로 남도록 앱 전체에 하나만 둔다.
 */
@Singleton
class SearchConditions @Inject constructor() {
    val sort = MutableStateFlow(SpaceSort.LATEST)
    /** 홈 검색 블록·공간 상세의 이용 날짜. 기본은 가장 가까운 토~월 3일. */
    val dates = MutableStateFlow(defaultDates())
    val people = MutableStateFlow(20)
    val filter = MutableStateFlow(SpaceFilter(headcount = people.value, dateRange = dates.value))
    val mapFocusSpaceId = MutableStateFlow<String?>(null)

    /** 로그아웃·계정 전환 때 이전 계정의 검색 조건을 비운다. */
    fun reset() {
        sort.value = SpaceSort.LATEST
        dates.value = defaultDates()
        people.value = 20
        filter.value = SpaceFilter(headcount = people.value, dateRange = dates.value)
        mapFocusSpaceId.value = null
    }

    /**
     * 이용 날짜를 바꾼다. 검색에는 서버가 받는 기간(오늘부터 90일)일 때만 넣는다. 공간 상세는 6개월 뒤까지
     * 고를 수 있는데, 그 날짜를 검색 칩으로 보이면서 실제로는 빼고 검색하면 화면과 결과가 어긋난다.
     */
    fun setDates(start: LocalDate, end: LocalDate, today: LocalDate = LocalDate.now()) {
        val range = start to end
        dates.value = range
        filter.update { it.copy(dateRange = searchablePeriod(range, today)) }
    }

    /**
     * 앱 전체에 하나뿐이라 앱이 며칠 켜져 있으면 이용 날짜가 지난 날이 된다. 화면을 열 때 지났으면 다음 주말로 바꾼다.
     * 검색 조건에 같은 날짜가 들어 있을 때만 함께 바꾼다(사용자가 목록에서 뺐으면 그대로 둔다).
     */
    fun refreshStaleDates(today: LocalDate = LocalDate.now()) {
        val old = dates.value
        if (old.first.isBefore(today)) {
            val fresh = defaultDates(today)
            dates.value = fresh
            filter.update { if (it.dateRange == old) it.copy(dateRange = fresh) else it }
        }
        // 검색 조건의 날짜는 홈 날짜와 따로 지날 수 있다(공간 상세에서 고른 날짜는 검색에 넣지 않는다).
        // 지난 날짜 칩이 남아 결과와 어긋나지 않게, 지났으면 지금 홈 날짜(검색 가능한 경우)로 바꾼다.
        val range = filter.value.dateRange
        if (range != null && range.first.isBefore(today)) {
            filter.update { it.copy(dateRange = searchablePeriod(dates.value, today)) }
        }
    }

    private fun defaultDates(today: LocalDate = LocalDate.now()): Pair<LocalDate, LocalDate> {
        val sat = today.with(TemporalAdjusters.next(DayOfWeek.SATURDAY))
        return sat to sat.plusDays(2)
    }
}

// ── USR-01 홈 ───────────────────────────────────────────────

data class HomeState(
    val popular: LoadState<List<Space>> = LoadState.Pending,
    val nearby: List<Space> = emptyList(),
    val beforeAfter: List<BeforeAfter> = emptyList(),
    val region: Region? = null,
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val spaces: SpaceRepository,
    private val conditions: SearchConditions,
) : ViewModel() {
    private val popular = MutableStateFlow<LoadState<List<Space>>>(LoadState.Pending)
    private val _state = MutableStateFlow(HomeState())
    val state: StateFlow<HomeState> = _state.asStateFlow()
    val favorites = spaces.favorites
    val dates = conditions.dates.asStateFlow()
    val people = conditions.people.asStateFlow()

    init {
        viewModelScope.launch {
            conditions.refreshStaleDates()
            combine(dates, people) { range, headcount ->
                // 검색할 수 있는 기간일 때만 날짜 조건을 넣는다(제목도 같은 기준으로 바뀐다).
                SpaceFilter(dateRange = searchablePeriod(range, LocalDate.now()), headcount = headcount)
            }.collectLatest { filter ->
                coroutineScope {
                    loadInto(popular) { spaces.search(filter, SpaceSort.POPULAR, 0, 4).items }
                }
            }
        }
        viewModelScope.launch { popular.collect { p -> _state.update { it.copy(popular = p) } } }
        viewModelScope.launch { _state.update { it.copy(beforeAfter = spaces.beforeAfter()) } }
        selectRegion(null)
    }

    /** '우리 동네 공간' 지역 칩. */
    fun selectRegion(region: Region?) = viewModelScope.launch {
        _state.update { it.copy(region = region) }
        tryOrNull { spaces.nearby(region) }?.let { list -> _state.update { it.copy(nearby = list) } }
    }

    fun setDates(start: LocalDate, end: LocalDate) = conditions.setDates(start, end)
    /** 고른 인원은 검색 조건(수용 인원)으로도 쓴다. */
    fun setPeople(n: Int) {
        conditions.people.value = n
        conditions.filter.update { it.copy(headcount = n) }
    }

    /** 찜을 켜고 끈다. 켜졌으면 [onAdded](TOAST 찜 추가). */
    fun toggleFavorite(id: String, onAdded: () -> Unit) = viewModelScope.launch { if (spaces.toggleFavorite(id)) onAdded() }

    /** 홈 카테고리는 이전 검색어와 활동 유형을 대체한다. */
    fun searchCategory(activity: ActivityType) {
        conditions.filter.update { it.copy(keyword = "", activities = setOf(activity)) }
    }
}

// ── USR-01 공간 탐색 목록 ───────────────────────────────────

data class ExploreListState(
    val first: LoadState<Unit> = LoadState.Pending,
    val items: List<Space> = emptyList(),
    val total: Int? = null,
    val hasMore: Boolean = false,
    /** 다음 페이지를 불러오는 중이면 목록 끝에 스켈레톤 카드 1개(USR-01 목록 · 지연 로딩). */
    val loadingMore: Boolean = false,
)

@HiltViewModel
class ExploreListViewModel @Inject constructor(
    private val spaces: SpaceRepository,
    private val conditions: SearchConditions,
) : ViewModel() {
    private val _state = MutableStateFlow(ExploreListState())
    val state: StateFlow<ExploreListState> = _state.asStateFlow()
    val filter = conditions.filter.asStateFlow()
    val sort = conditions.sort.asStateFlow()
    val favorites = spaces.favorites
    val recentSearches = spaces.recentSearches
    private var page = 0
    private var job: Job? = null
    private var loadMoreJob: Job? = null

    init {
        conditions.refreshStaleDates()
        // 조건(필터·정렬)이 바뀌면 첫 페이지부터 다시 불러온다.
        viewModelScope.launch { combine(conditions.filter, conditions.sort) { f, s -> f to s }.collect { reload() } }
    }

    fun reload() {
        job?.cancel()
        loadMoreJob?.cancel()
        page = 0
        _state.update { it.copy(first = LoadState.Pending, loadingMore = false) }
        val first = MutableStateFlow<LoadState<Unit>>(LoadState.Pending)
        job = viewModelScope.launch {
            launch { first.collect { f -> _state.update { it.copy(first = f) } } }
            loadInto(first) {
                val p = spaces.search(conditions.filter.value, conditions.sort.value, 0)
                _state.update { it.copy(items = p.items, total = p.total, hasMore = p.hasMore, loadingMore = false) }
            }
        }
    }

    /** 끝에서 3개 남았을 때 부른다(정의서 로딩 정책). */
    fun loadMore() {
        val s = _state.value
        if (!s.hasMore || s.loadingMore || s.first !is LoadState.Loaded) return
        _state.update { it.copy(loadingMore = true) }
        loadMoreJob = viewModelScope.launch {
            val seen = s.items.mapTo(mutableSetOf(), Space::id)
            var result: SpacePage
            var newItems: List<Space>
            var fetched = 0
            do {
                result = tryOrNull { spaces.search(conditions.filter.value, conditions.sort.value, page + 1) }
                    ?: run {
                        _state.update { it.copy(loadingMore = false) }
                        return@launch
                    }
                page++
                fetched++
                newItems = result.items.filter { seen.add(it.id) }
            } while (newItems.isEmpty() && result.hasMore && fetched < MAX_EMPTY_PAGES)
            // 새 공간 없이 페이지만 계속 오면(서버가 page를 무시하는 등) 거기서 멈춘다. 끝없이 요청하지 않는다.
            val hasMore = result.hasMore && newItems.isNotEmpty()
            _state.update {
                val items = it.items + newItems
                // 서버가 정말 끝이라고 할 때만 받은 개수를 전체 수로 쓴다. 중복 때문에 멈춘 경우는 서버 전체 수를 둔다.
                it.copy(items = items, total = if (result.hasMore) it.total else items.size, hasMore = hasMore, loadingMore = false)
            }
        }
    }

    fun search(keyword: String) {
        spaces.addRecentSearch(keyword)
        conditions.filter.update { it.copy(keyword = keyword.trim()) }
    }

    fun updateFilter(transform: (SpaceFilter) -> SpaceFilter) = conditions.filter.update(transform)
    fun setSort(sort: SpaceSort) { conditions.sort.value = sort }
    fun removeRecent(keyword: String) = spaces.removeRecentSearch(keyword)
    fun clearRecent() = spaces.clearRecentSearches()
    fun toggleFavorite(id: String, onAdded: () -> Unit) = viewModelScope.launch { if (spaces.toggleFavorite(id)) onAdded() }
}

// ── USR-01-FILTER 다면 필터 ─────────────────────────────────

@HiltViewModel
class FilterViewModel @Inject constructor(
    private val spaces: SpaceRepository,
    private val conditions: SearchConditions,
) : ViewModel() {
    /** 화면 안에서 고치는 사본. '공간 n곳 보기'를 눌러야 목록에 반영된다. */
    private val _draft = MutableStateFlow(conditions.filter.value)
    val draft: StateFlow<SpaceFilter> = _draft.asStateFlow()
    private val _count = MutableStateFlow<Int?>(null)
    /** 지금 조건에 맞는 공간 수(하단 버튼 '공간 n곳 보기'). */
    val count: StateFlow<Int?> = _count.asStateFlow()
    private var countJob: Job? = null

    init { recount() }

    fun update(transform: (SpaceFilter) -> SpaceFilter) {
        _draft.update(transform)
        recount()
    }

    /** 초기화(USR-01-FILTER 필터 초기화). 검색어만 남기고 이용 날짜·인원 조건도 뺀다('필터 n'에 세므로). */
    fun reset() = update { SpaceFilter(keyword = it.keyword) }

    fun apply() { conditions.filter.value = _draft.value }

    private fun recount() {
        countJob?.cancel()
        _count.value = null
        countJob = viewModelScope.launch { _count.value = tryOrNull { spaces.search(_draft.value, SpaceSort.LATEST, 0).total } }
    }
}

// ── USR-02 지도 ─────────────────────────────────────────────

data class MapState(
    val spaces: List<Space> = emptyList(),
    val region: Region? = null,
    val selectedId: String? = null,
    val filterCount: Int = 0,
    val loading: Boolean = false,
    val failed: Boolean = false,
    val popupSpace: Space? = null,
    val cameraTarget: MapCameraTarget = regionCameraTarget(null),
    val cameraTrigger: Int = 0,
    val searchHerePending: Boolean = false,
    val mapCenter: Pair<Double, Double>? = null,
) {
    val selected: Space? get() = spaces.firstOrNull { it.id == selectedId }
}

@HiltViewModel
class MapViewModel @Inject constructor(
    private val spaces: SpaceRepository,
    private val conditions: SearchConditions,
) : ViewModel() {
    private val _state = MutableStateFlow(MapState())
    val state: StateFlow<MapState> = _state.asStateFlow()

    private var pendingFocusId: String? = conditions.mapFocusSpaceId.value?.also {
        conditions.mapFocusSpaceId.value = null
    }
    private var loadJob: Job? = null

    init {
        viewModelScope.launch {
            conditions.filter.collect { filter ->
                loadJob?.cancel()
                loadJob = viewModelScope.launch { loadSpaces(filter) }
            }
        }
        viewModelScope.launch {
            conditions.mapFocusSpaceId.collect { id ->
                if (id != null) {
                    conditions.mapFocusSpaceId.value = null
                    pendingFocusId = id
                    loadJob?.cancel()
                    loadJob = viewModelScope.launch { loadSpaces(conditions.filter.value) }
                }
            }
        }
    }

    private suspend fun loadSpaces(filter: SpaceFilter, preserveCamera: Boolean = false) {
        val singleRegion = filter.regions.singleOrNull()
        _state.update {
            it.copy(
                loading = true,
                failed = false,
                region = singleRegion,
                filterCount = filter.count,
                searchHerePending = false,
            )
        }
        try {
            val searched = spaces.search(filter, SpaceSort.LATEST, 0, pageSize = 100).items
            val focusId = pendingFocusId
            pendingFocusId = null
            val resolved = if (focusId != null && searched.none { it.id == focusId }) {
                val extra = tryOrNull { spaces.space(focusId) }
                if (extra != null) listOf(extra) + searched else searched
            } else {
                searched
            }
            val focusedSpace = focusId?.let { id -> resolved.firstOrNull { it.id == id } }
            val center = _state.value.mapCenter
            val nearestToCenter = if (preserveCamera && center != null) {
                resolved.filter { it.hasValidCoordinates }.minByOrNull { s ->
                    val dLat = s.latitude - center.first
                    val dLng = s.longitude - center.second
                    dLat * dLat + dLng * dLng
                }
            } else null
            val nextSelectedId = when {
                focusedSpace != null -> focusedSpace.id
                nearestToCenter != null -> nearestToCenter.id
                _state.value.selectedId != null && resolved.any { it.id == _state.value.selectedId } -> _state.value.selectedId
                else -> resolved.firstOrNull()?.id
            }
            val nextTarget = when {
                preserveCamera -> _state.value.cameraTarget
                focusedSpace != null && focusedSpace.hasValidCoordinates ->
                    MapCameraTarget(focusedSpace.latitude, focusedSpace.longitude, zoomLevel = 15)
                else -> regionCameraTarget(singleRegion)
            }
            _state.update { cur ->
                cur.copy(
                    spaces = resolved,
                    region = singleRegion,
                    selectedId = nextSelectedId,
                    filterCount = filter.count,
                    loading = false,
                    failed = false,
                    searchHerePending = false,
                    popupSpace = cur.popupSpace?.takeIf { p -> p.id == nextSelectedId },
                    cameraTarget = nextTarget,
                    cameraTrigger = if (preserveCamera) cur.cameraTrigger else cur.cameraTrigger + 1,
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            _state.update { cur ->
                cur.copy(
                    loading = false,
                    failed = true,
                    region = singleRegion,
                    filterCount = filter.count,
                )
            }
        }
    }

    /** 지역 칩. '시흥시 전체'는 null. */
    fun selectRegion(region: Region?) {
        _state.update { it.copy(searchHerePending = false) }
        val targetRegions = setOfNotNull(region)
        if (conditions.filter.value.regions == targetRegions) {
            _state.update {
                it.copy(
                    region = region,
                    cameraTarget = regionCameraTarget(region),
                    cameraTrigger = it.cameraTrigger + 1,
                    searchHerePending = false,
                )
            }
        } else {
            conditions.filter.update { it.copy(regions = targetRegions) }
        }
    }

    /** 마커를 누르면 아래 미리보기 카드가 그 공간으로 바뀐다. */
    fun select(id: String) {
        _state.update { cur ->
            val picked = cur.spaces.firstOrNull { it.id == id }
            val nextTarget = picked?.takeIf { it.hasValidCoordinates }?.let {
                MapCameraTarget(it.latitude, it.longitude, maxOf(cur.cameraTarget.zoomLevel, 14))
            } ?: cur.cameraTarget
            cur.copy(
                selectedId = id,
                searchHerePending = false,
                popupSpace = cur.popupSpace?.takeIf { it.id == id },
                cameraTarget = nextTarget,
                cameraTrigger = if (nextTarget != cur.cameraTarget) cur.cameraTrigger + 1 else cur.cameraTrigger,
            )
        }
    }

    fun onUserCameraMoved(lat: Double, lng: Double) {
        _state.update { it.copy(searchHerePending = true, mapCenter = lat to lng) }
    }

    fun searchInCurrentMap() {
        _state.update { it.copy(searchHerePending = false) }
        loadJob?.cancel()
        loadJob = viewModelScope.launch { loadSpaces(conditions.filter.value, preserveCamera = true) }
    }

    fun loadPopupDetail(id: String) {
        val fallback = _state.value.spaces.firstOrNull { it.id == id }
        _state.update { cur ->
            cur.copy(
                selectedId = id,
                popupSpace = fallback ?: cur.popupSpace?.takeIf { it.id == id },
            )
        }
        viewModelScope.launch {
            val detail = tryOrNull { spaces.space(id) } ?: return@launch
            _state.update { cur ->
                if (cur.selectedId == id) cur.copy(popupSpace = detail) else cur
            }
        }
    }

    fun focusCoordinates(lat: Double, lng: Double) {
        _state.update { cur ->
            cur.copy(
                searchHerePending = false,
                cameraTarget = MapCameraTarget(lat, lng, zoomLevel = 15),
                cameraTrigger = cur.cameraTrigger + 1,
            )
        }
    }

    fun reload() {
        _state.update { it.copy(searchHerePending = false) }
        loadJob?.cancel()
        loadJob = viewModelScope.launch { loadSpaces(conditions.filter.value) }
    }
}

// ── USR-03 공간 상세 ────────────────────────────────────────

@HiltViewModel
class SpaceDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val spaces: SpaceRepository,
    private val applications: ApplicationRepository,
    private val conditions: SearchConditions,
) : ViewModel() {
    private val id: String = savedStateHandle[ExploreRoutes.ARG_ID] ?: ""
    private val _space = MutableStateFlow<LoadState<Space>>(LoadState.Pending)
    val space: StateFlow<LoadState<Space>> = _space.asStateFlow()
    val favorites = spaces.favorites
    val dates = conditions.dates.asStateFlow()
    private val _booked = MutableStateFlow(emptySet<LocalDate>())
    val booked: StateFlow<Set<LocalDate>> = _booked.asStateFlow()

    /** 서버가 '없는 공간'이라고 답했는지. true면 다시 불러와도 같으므로 없는 페이지를, false인 실패는 '다시 시도'를 보여 준다. */
    private val _notFound = MutableStateFlow(false)
    val notFound: StateFlow<Boolean> = _notFound.asStateFlow()

    init {
        load()
    }

    /** 불러오기 실패(네트워크 등) 뒤 '다시 시도'. 불러오는 중이면 무시한다. */
    fun retry() {
        if (_space.value == LoadState.Failed) load()
    }

    private fun load() {
        _notFound.value = false
        viewModelScope.loadInto(_space) {
            spaces.space(id) ?: run { _notFound.value = true; throw NoSuchElementException("space $id") }
        }
        viewModelScope.launch { tryOrNull { spaces.bookedDates(id) }?.let { _booked.value = it } }
    }

    /**
     * 이 공간 신청에 쓸 날짜. 이용 날짜 표시(홈·신청)만 바꾸고 검색 조건은 건드리지 않는다.
     * 바꾸면 뒤에 있는 탐색 목록이 처음부터 다시 불러와, 돌아갔을 때 보던 위치·목록이 사라진다.
     */
    fun setDates(start: LocalDate, end: LocalDate) {
        conditions.dates.value = start to end
        datesPicked = true
    }

    /** 이 화면에서 사용자가 날짜를 직접 골랐는지. 골랐으면 신청서에 저장된 예전 날짜보다 우선한다. */
    private var datesPicked = false
    fun toggleFavorite(onAdded: () -> Unit) = viewModelScope.launch { if (spaces.toggleFavorite(id)) onAdded() }

    fun focusOnMap() {
        conditions.mapFocusSpaceId.value = id
    }

    /** '신청하기': 작성 중 신청서를 열고 고른 날짜·인원을 미리 채운다. */
    fun startApply() {
        applications.startDraft(id)
        val loaded = (_space.value as? LoadState.Loaded)?.data
        val maxCap = loaded?.capacity?.takeIf { it > 0 }?.coerceAtMost(200) ?: 200
        val defaultActivity = loaded?.activities?.firstOrNull()
        val (s, e) = conditions.dates.value
        applications.updateDraft {
            // 기기에 저장된 초안이 있으면 그 내용을 지킨다. 날짜만은 이 화면에서 방금 고른 것이 우선이다.
            // 아무것도 안 쓴 초안(날짜 말고는 기본값)일 때만 홈의 인원을 채운다. 지난 날짜로 비워진 초안의 인원은 그대로 둔다.
            val pristine = it.copy(start = null, end = null) == ApplicationDraft(it.spaceId)
            val useScreenDates = datesPicked || it.start == null
            it.copy(
                start = if (useScreenDates) s else it.start,
                end = if (useScreenDates) e else it.end,
                people = if (pristine) conditions.people.value.coerceIn(1, maxCap) else it.people,
                activityType = it.activityType ?: defaultActivity,
            )
        }
    }
}

// ── USR-07 상권 테마 · USR-08 후기 · NOTI-01 알림 ───────────

@HiltViewModel
class ThemeViewModel @Inject constructor(
    private val spaces: SpaceRepository,
    private val conditions: SearchConditions,
) : ViewModel() {
    private val _activity = MutableStateFlow(ActivityType.POPUP)
    val activity: StateFlow<ActivityType> = _activity.asStateFlow()
    private val _themes = MutableStateFlow<LoadState<List<ThemeArea>>>(LoadState.Pending)
    val themes: StateFlow<LoadState<List<ThemeArea>>> = _themes.asStateFlow()

    init { select(ActivityType.POPUP) }

    fun select(a: ActivityType) {
        _activity.value = a
        viewModelScope.loadInto(_themes) { spaces.themes(a) }
    }

    /** 상권 카드 → 그 생활권·활동 분류로 공간 탐색 목록을 연다. 검색어는 비운다. */
    fun openArea(region: Region) = conditions.filter.update {
        it.copy(keyword = "", regions = setOf(region), activities = setOf(_activity.value))
    }
}

@HiltViewModel
class ReviewsViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val spaces: SpaceRepository,
) : ViewModel() {
    private val id: String = savedStateHandle[ExploreRoutes.ARG_ID] ?: ""
    private val _space = MutableStateFlow<Space?>(null)
    val space: StateFlow<Space?> = _space.asStateFlow()
    private val _summary = MutableStateFlow<ReviewSummary?>(null)
    val summary: StateFlow<ReviewSummary?> = _summary.asStateFlow()
    private val _sort = MutableStateFlow(ReviewSort.LATEST)
    val sort: StateFlow<ReviewSort> = _sort.asStateFlow()
    private val _reviews = MutableStateFlow<LoadState<List<Review>>>(LoadState.Pending)
    val reviews: StateFlow<LoadState<List<Review>>> = _reviews.asStateFlow()

    init {
        viewModelScope.launch { _space.value = tryOrNull { spaces.space(id) } }
        viewModelScope.launch { _summary.value = tryOrNull { spaces.reviewSummary(id) } }
        setSort(ReviewSort.LATEST)
    }

    fun setSort(s: ReviewSort) {
        _sort.value = s
        viewModelScope.loadInto(_reviews) { spaces.reviews(id, s) }
    }
}

@HiltViewModel
class InboxViewModel @Inject constructor(private val inbox: InboxRepository) : ViewModel() {
    private val _items = MutableStateFlow<LoadState<List<InboxItem>>>(LoadState.Pending)
    val items: StateFlow<LoadState<List<InboxItem>>> = _items.asStateFlow()

    init { reload() }

    fun reload() {
        viewModelScope.loadInto(_items) { inbox.items() }
    }

    private val _notice = MutableStateFlow<String?>(null)
    /** 사용자에게 알릴 실패 문구. 화면이 토스트로 보여 준 뒤 [noticeShown]을 부른다. */
    val notice: StateFlow<String?> = _notice.asStateFlow()

    fun noticeShown() { _notice.value = null }

    private fun setUnread(id: String, unread: Boolean) {
        _items.update { state ->
            if (state is LoadState.Loaded) LoadState.Loaded(state.data.map { if (it.id == id) it.copy(unread = unread) else it }) else state
        }
    }

    /** 알림을 읽음으로 바꾼다. 서버가 받지 못하면 안 읽음으로 되돌리고 실패를 알린다. */
    fun markRead(item: InboxItem) {
        if (!item.unread) return
        setUnread(item.id, unread = false)
        viewModelScope.launch {
            try {
                inbox.markRead(item.id)
                confirmedRead += item.id
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // 그 사이 '모두 읽음'이 서버에 반영됐으면 되돌리지 않는다.
                if (item.id !in confirmedRead) setUnread(item.id, unread = true)
                _notice.value = "알림을 읽음으로 바꾸지 못했어요. 다시 시도해 주세요."
            }
        }
    }

    /** 서버가 읽음으로 받은 알림. '모두 읽음'이 실패해도 이 알림들은 안 읽음으로 되돌리지 않는다. */
    private val confirmedRead = mutableSetOf<String>()

    /**
     * 모두 읽음. 서버가 받지 못하면 이번에 바꾼 알림만 안 읽음으로 되돌리고 실패를 알린다.
     * 누르기 전 목록 통째로 되돌리면 그 사이 새로 받은 목록이나 따로 읽은 알림까지 덮는다.
     */
    fun markAllRead() {
        val loaded = (_items.value as? LoadState.Loaded)?.data ?: return
        val allLoaded = loaded.map { it.id }.toSet()
        val changed = loaded.filter { it.unread }.map { it.id }.toSet()
        if (changed.isEmpty()) return
        _items.update { state ->
            if (state is LoadState.Loaded) LoadState.Loaded(state.data.map { if (it.id in changed) it.copy(unread = false) else it }) else state
        }
        viewModelScope.launch {
            try {
                inbox.markAllRead()
                // 진행 중이던 개별 읽기가 뒤늦게 실패해도 안 읽음으로 되돌리지 않게 당시 불러온 전체를 확정한다.
                confirmedRead += allLoaded
                _items.update { state ->
                    if (state is LoadState.Loaded) LoadState.Loaded(state.data.map { if (it.id in allLoaded) it.copy(unread = false) else it }) else state
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                val restore = changed - confirmedRead
                _items.update { state ->
                    if (state is LoadState.Loaded) LoadState.Loaded(state.data.map { if (it.id in restore) it.copy(unread = true) else it }) else state
                }
                _notice.value = "모두 읽음으로 바꾸지 못했어요. 다시 시도해 주세요."
            }
        }
    }
}

// ── APP-01~03 이용 신청 ─────────────────────────────────────

/** 신청서 보내기 단계(APP 신청서 보내는 중 · APP 신청 실패). */
enum class SubmitPhase { Editing, Sending, Failed }

/** 활동 계획서 최대 글자 수. */
/** 서버 기준: 활동 계획은 최대 2000자(openapi3.yaml). */
const val PLAN_MAX = 2_000

/** 탐색 목록 '더 보기' 한 번에 새 공간 없이 넘겨 볼 최대 페이지 수. */
internal const val MAX_EMPTY_PAGES = 5

/**
 * 신청 3단계가 함께 쓴다. 작성 중 내용은 [ApplicationRepository.draft]에 있어 단계를 오가도 남는다.
 */
@HiltViewModel
class ApplyViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val spaces: SpaceRepository,
    private val applications: ApplicationRepository,
) : ViewModel() {
    private val spaceId: String = savedStateHandle[ExploreRoutes.ARG_ID] ?: ""
    private val _space = MutableStateFlow<Space?>(null)
    val space: StateFlow<Space?> = _space.asStateFlow()
    private val _booked = MutableStateFlow(emptySet<LocalDate>())
    val booked: StateFlow<Set<LocalDate>> = _booked.asStateFlow()
    private val _bookedLoaded = MutableStateFlow(false)
    val bookedLoaded: StateFlow<Boolean> = _bookedLoaded.asStateFlow()
    val draft: StateFlow<ApplicationDraft?> = applications.draft
    private val _phase = MutableStateFlow(SubmitPhase.Editing)
    val phase: StateFlow<SubmitPhase> = _phase.asStateFlow()
    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()
    /** 신청서 오류는 '다음'을 누른 뒤에만 보인다(Figma 구현 메모). */
    private val _showErrors = MutableStateFlow(false)
    val showErrors: StateFlow<Boolean> = _showErrors.asStateFlow()

    init {
        applications.startDraft(spaceId)
        viewModelScope.launch {
            val loaded = tryOrNull { spaces.space(spaceId) }
            _space.value = loaded
            if (loaded != null) {
                val maxCap = loaded.capacity.takeIf { it > 0 }?.coerceAtMost(200) ?: 200
                applications.updateDraft { cur ->
                    val validActivity = cur.activityType?.takeIf { loaded.activities.isEmpty() || it in loaded.activities }
                        ?: loaded.activities.firstOrNull()
                    cur.copy(
                        people = cur.people.coerceIn(1, maxCap),
                        activityType = validActivity,
                    )
                }
            }
        }
        viewModelScope.launch {
            val result = try {
                Result.success(spaces.bookedDates(spaceId))
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Result.failure(t)
            }
            _booked.value = result.getOrNull().orEmpty()
            _bookedLoaded.value = result.isSuccess
        }
    }

    fun update(transform: (ApplicationDraft) -> ApplicationDraft) = applications.updateDraft(transform)

    /** APP-02 '다음': 필수 항목이 비면 오류를 켜고 false. */
    fun validateForm(): Boolean {
        val ok = draft.value?.let { d ->
            val unitPrice = _space.value?.pricePerUnit?.takeIf { it > 0 }
            val negotiable = _space.value?.let { it.negotiable && unitPrice != null } ?: true
            val maxTotal = unitPrice?.let { it * d.days.coerceAtLeast(1) }
            formErrors(d, negotiable, maxTotal).isEmpty()
        } == true
        _showErrors.value = !ok
        return ok
    }

    fun saveDraft(onResult: (Boolean) -> Unit) = viewModelScope.launch {
        try {
            applications.saveDraft()
            onResult(true)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            onResult(false)
        }
    }

    /** APP-03 '신청하기'. 성공하면 [onDone](신청 id), 실패하면 APP 신청 실패 화면(입력은 남는다). */
    fun submit(onDone: (String) -> Unit) = viewModelScope.launch {
        _errorMessage.value = null
        _phase.value = SubmitPhase.Sending
        try {
            val app = applications.submit()
            _phase.value = SubmitPhase.Editing
            onDone(app.id)
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            _errorMessage.value = applySubmitErrorMessage(t)
            _phase.value = SubmitPhase.Failed
        }
    }

    fun backToEditing() {
        _errorMessage.value = null
        _phase.value = SubmitPhase.Editing
    }
}

internal fun isDateRangeValid(
    start: LocalDate?,
    end: LocalDate?,
    booked: Set<LocalDate>,
    today: LocalDate = LocalDate.now(),
): Boolean {
    if (start == null || end == null) return false
    if (end.isBefore(start) || start.isBefore(today)) return false
    if (ChronoUnit.DAYS.between(start, end) + 1 > MAX_RENTAL_DAYS) return false
    return !rangeContainsBooked(start, end, booked)
}

/** 신청서 필수 항목 오류. 키는 항목 이름. */
internal fun formErrors(
    d: ApplicationDraft,
    negotiable: Boolean = true,
    maxTotalPrice: Int? = null,
): Map<String, String> = buildMap {
    if (!d.noticeChecked) put("notice", "안내를 확인해 주세요")
    if (d.purpose.isBlank()) put("purpose", "활동 분류와 목적을 적어 주세요")
    if (d.plan.isBlank()) put("plan", "활동 계획서를 적어 주세요")
    // 가격 협의를 받지 않거나 등록가가 0원인 공간은 정가(또는 가격 문의)로만 신청하므로 희망 대관료를 받지 않는다.
    if (negotiable) {
        val parsed = d.price.trim().replace(",", "").toIntOrNull()
        when {
            d.price.isBlank() -> put("price", "희망 대관료를 적어 주세요")
            parsed == null || parsed <= 0 -> put("price", "1원 이상의 금액을 적어 주세요")
            maxTotalPrice != null && parsed > maxTotalPrice -> put("price", "등록가(${formatWon(maxTotalPrice)}) 이하로 적어 주세요")
        }
    }
}

private fun applySubmitErrorMessage(t: Throwable): String {
    if (t is ApiException) {
        val fieldReason = t.fieldErrors.firstOrNull { !it.reason.isNullOrBlank() }?.reason
        if (!fieldReason.isNullOrBlank()) return fieldReason
        return when (t.code) {
            "ACTIVITY_NOT_ALLOWED" -> "이 공간에서 허용하지 않는 활동 유형이에요. 활동 목적을 다시 확인해 주세요."
            "PRICE_NEGOTIATION_NOT_ALLOWED" -> "가격 협의를 받지 않는 공간이에요. 정가로 다시 신청해 주세요."
            "INVALID_OFFER_PRICE" -> t.message.takeIf { it.isNotBlank() } ?: "희망 대관료는 등록가 이하의 금액이어야 해요."
            "HEADCOUNT_EXCEEDS_CAPACITY" -> "동시 이용 인원이 공간 최대 수용 인원을 넘었어요."
            "PERIOD_NOT_AVAILABLE" -> "고른 기간에 예약할 수 없는 날짜가 포함돼 있어요."
            "SPACE_NOT_AVAILABLE", "SPACE_PAUSED" -> "현재 신청을 받을 수 없는 공간이에요."
            else -> t.message.takeIf { it.isNotBlank() } ?: "신청서를 보내지 못했어요.\n입력한 내용은 그대로 남아 있어요."
        }
    }
    return "연결이 끊어졌어요.\n입력한 내용은 그대로 남아 있어요."
}

// ── USR-05 신청 상태 · CANCEL ───────────────────────────────

/** 신청 상세에서 띄우는 확인창. */
enum class StatusDialog { CancelApplication, CancelReservation, NeedsNegotiation, AcceptOffer, RejectOffer, CounterOffer }

@HiltViewModel
class ApplicationStatusViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val applications: ApplicationRepository,
) : ViewModel() {
    private val id: String = savedStateHandle[ExploreRoutes.ARG_ID] ?: ""
    private val _app = MutableStateFlow<LoadState<Application>>(LoadState.Pending)
    val app: StateFlow<LoadState<Application>> = _app.asStateFlow()
    private val _dialog = MutableStateFlow<StatusDialog?>(null)
    val dialog: StateFlow<StatusDialog?> = _dialog.asStateFlow()
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    init { viewModelScope.loadInto(_app) { checkNotNull(applications.application(id)) } }

    fun showDialog(d: StatusDialog?) { _dialog.value = d }

    /** 제안을 수락·역제안했는데 서버가 거절했을 때 화면에 한 번 알릴 문구. */
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()
    fun consumeMessage() { _message.value = null }

    /** 제공자가 보낸 제안 수락. 성공하면 신청을 다시 받아 합의 상태를 보여 준다. */
    fun acceptOffer() = respond("제안을 수락했어요. 합의한 금액으로 진행돼요.") { applications.acceptOffer(id) }

    /** 제공자가 보낸 제안 거절. 신청은 검토 중으로 남고 다시 제안할 수 있다. */
    fun rejectOffer(note: String = "") = respond("제안을 거절했어요. 새 가격을 제안하거나 대화로 조율할 수 있어요.") {
        applications.rejectOffer(id, note)
    }

    /** 제공자의 제안에 다시 제안(역제안). */
    fun counterOffer(amount: Int, note: String) = respond("다시 제안을 보냈어요. 제공자의 답변을 기다려요.") { applications.counterOffer(id, amount, note) }

    private fun respond(success: String, call: suspend () -> Application) = viewModelScope.launch {
        if (_busy.value) return@launch
        _busy.value = true
        try {
            call()
            // 제안 내역·협상 상태는 서버 값으로 다시 받는다.
            applications.application(id)?.let { _app.value = LoadState.Loaded(it) }
            _message.value = success
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiException) {
            _message.value = e.message
        } catch (e: Exception) {
            _message.value = "처리하지 못했어요. 잠시 뒤 다시 시도해 주세요."
        } finally {
            _busy.value = false
        }
    }

    /** '신청 취소하기' → 확인창 → 취소(CANCEL 신청 취소 완료). */
    fun cancelApplication(onDone: () -> Unit) = viewModelScope.launch {
        _dialog.value = null
        _busy.value = true
        runCatching { applications.cancelApplication(id) }.onSuccess { onDone() }
        _busy.value = false
    }

    /** '예약 취소하기' → 확인창 → 3일 전이면 취소, 지났으면 '제공자와 협의가 필요해요'. */
    fun cancelReservation(onDone: () -> Unit) = viewModelScope.launch {
        _dialog.value = null
        _busy.value = true
        val result = runCatching { applications.cancelReservation(id) }.getOrNull()
        _busy.value = false
        when (result) {
            CancelResult.CANCELED -> onDone()
            CancelResult.NEEDS_NEGOTIATION -> _dialog.value = StatusDialog.NeedsNegotiation
            null -> Unit
        }
    }
}

/** 대화방이 열려 있는 동안 새 메시지를 묻는 간격(서버 안내: 5초). */
const val CHAT_POLL_MS = 5_000L

// ── USR-06 1:1 대화방 ───────────────────────────────────────

@HiltViewModel
class ChatRoomViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val rooms: ChatRoomRepository,
    private val applications: ApplicationRepository,
) : ViewModel() {
    private val id: String = savedStateHandle[ExploreRoutes.ARG_ID] ?: ""
    private val _room = MutableStateFlow<LoadState<ChatRoom>>(LoadState.Pending)
    val room: StateFlow<LoadState<ChatRoom>> = _room.asStateFlow()
    private val _input = MutableStateFlow("")
    val input: StateFlow<String> = _input.asStateFlow()
    /** 대화에 묶인 신청. 가격 제안 시트의 '이용 기간'에 쓴다. */
    private val _application = MutableStateFlow<Application?>(null)
    val application: StateFlow<Application?> = _application.asStateFlow()
    /** 차단하면 서로 메시지를 보낼 수 없다(BLOCK 차단 확인). */
    private val _blocked = MutableStateFlow(false)
    val blocked: StateFlow<Boolean> = _blocked.asStateFlow()

    /** 보내기·가격 제안이 실패했을 때 화면에 한 번 알릴 문구. */
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()
    fun consumeError() { _error.value = null }

    init {
        viewModelScope.loadInto(_room) { rooms.room(id) }
        viewModelScope.launch {
            room.collect { s ->
                // 이전에 차단한 상대면 들어오자마자 입력을 막는다.
                if ((s as? LoadState.Loaded)?.data?.blocked == true) _blocked.value = true
                val appId = (s as? LoadState.Loaded)?.data?.applicationId ?: return@collect
                if (_application.value?.id != appId) _application.value = tryOrNull { applications.application(appId) }
            }
        }
    }

    /** 새 메시지를 한 번 물어본다. 화면이 보이는 동안 [CHAT_POLL_MS]마다 화면이 부른다(서버는 웹소켓 없이 5초 폴링을 안내한다). */
    suspend fun pollNewMessages() {
        val loaded = (_room.value as? LoadState.Loaded)?.data ?: return
        val fresh = tryOrNull { rooms.newMessages(id, loaded.messages.lastOrNull()?.id) }.orEmpty()
        if (fresh.isNotEmpty()) appendMessages(fresh)
        // 내 메시지가 있을 때만 상대의 읽음 위치를 다시 확인한다(서버가 안 주면 null이라 아무 일도 없다).
        if (loaded.messages.any { it.mine } || fresh.any { it.mine }) {
            val read = tryOrNull { rooms.counterpartLastRead(id) }
            if (read != null) _room.update { s ->
                if (s is LoadState.Loaded && s.data.counterpartLastReadMessageId != read) LoadState.Loaded(s.data.copy(counterpartLastReadMessageId = read)) else s
            }
        }
    }

    private fun appendMessages(list: List<ChatMessage>) = _room.update { s ->
        if (s !is LoadState.Loaded) s else {
            val known = s.data.messages.map { it.id }.toSet()
            LoadState.Loaded(s.data.copy(messages = s.data.messages + list.filter { it.id !in known }))
        }
    }

    fun onInput(v: String) { _input.value = v.take(1_000) }

    /** 보내기(USR-06 메시지 보낸 뒤). */
    fun send() {
        val text = _input.value.trim()
        if (text.isEmpty() || _blocked.value) return
        _input.value = ""
        viewModelScope.launch {
            var blockedMessage: String? = null
            val msg = try {
                rooms.send(id, text)
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                // 한 사람이라도 차단했으면 서버가 403 BLOCKED_MEMBER로 막는다(누가 차단했는지는 알려 주지 않는다).
                if (e.code == "BLOCKED_MEMBER") blockedMessage = e.message
                null
            } catch (e: Exception) {
                null
            }
            if (msg != null) appendMessages(listOf(msg)) else {
                // 보내지 못했다: 쓰던 글을 돌려 놓는다.
                if (_input.value.isEmpty()) _input.value = text
                _error.value = blockedMessage ?: "메시지를 보내지 못했어요. 잠시 뒤 다시 시도해 주세요."
            }
        }
    }

    /** 가격 제안 보내기 → TOAST 가격 제안 전송. */
    fun proposePrice(price: Int, note: String, onSent: () -> Unit) = viewModelScope.launch {
        try {
            rooms.proposePrice(id, price, note)
            onSent()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _error.value = (e as? ApiException)?.message ?: "가격 제안을 보내지 못했어요. 잠시 뒤 다시 시도해 주세요."
        }
    }

    /** 차단하기 → TOAST 차단 완료. */
    fun block(onBlocked: () -> Unit) = viewModelScope.launch {
        if (tryOrNull { rooms.block(id) } == null) {
            _error.value = "차단하지 못했어요. 잠시 뒤 다시 시도해 주세요."
            return@launch
        }
        _blocked.value = true
        _input.value = ""
        onBlocked()
    }

    /** '제안 동의하고 신청서 고치기' → CHAT 가격 합의 반영. */
    fun acceptAgreement(onApplied: (applicationId: String, agreement: PriceAgreement) -> Unit) = viewModelScope.launch {
        val r = (_room.value as? LoadState.Loaded)?.data ?: return@launch
        val appId = r.applicationId ?: return@launch
        val agreement = r.agreement ?: return@launch
        if (tryOrNull { applications.applyAgreement(appId, agreement) } == null) {
            _error.value = "제안을 반영하지 못했어요. 잠시 뒤 다시 시도해 주세요."
            return@launch
        }
        onApplied(appId, agreement)
    }
}
