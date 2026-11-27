package com.dasisiheung.android.feature.explore

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dasisiheung.android.core.data.LoadState
import com.dasisiheung.android.core.data.explore.Space
import com.dasisiheung.android.core.data.explore.SpaceFilter
import com.dasisiheung.android.core.data.explore.SpacePage
import com.dasisiheung.android.core.data.explore.SpaceRepository
import com.dasisiheung.android.core.data.explore.SpaceSort
import com.dasisiheung.android.core.data.loadInto
import com.dasisiheung.android.core.data.tryOrNull
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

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
    val defaultPeople = conditions.people.asStateFlow()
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

    fun setDates(start: java.time.LocalDate, end: java.time.LocalDate) = conditions.setDates(start, end)
    fun clearDates() = conditions.clearDates()
    fun setPeople(n: Int) = conditions.setPeople(n)
    fun clearPeople() = conditions.clearPeople()
    fun updateFilter(transform: (SpaceFilter) -> SpaceFilter) = conditions.filter.update(transform)
    fun setSort(sort: SpaceSort) { conditions.sort.value = sort }
    fun removeRecent(keyword: String) = spaces.removeRecentSearch(keyword)
    fun clearRecent() = spaces.clearRecentSearches()
    fun toggleFavorite(id: String, onAdded: () -> Unit, onError: (String) -> Unit = {}) = viewModelScope.launch {
        when (val outcome = spaces.toggleFavoriteResult(id)) {
            FavoriteToggleOutcome.Added -> onAdded()
            FavoriteToggleOutcome.Removed -> Unit
            is FavoriteToggleOutcome.Failed -> onError(outcome.message)
        }
    }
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

    fun apply() {
        val next = _draft.value
        conditions.filter.value = next
        next.dateRange?.let { conditions.dates.value = it }
        next.headcount?.let { conditions.people.value = it }
    }

    private fun recount() {
        countJob?.cancel()
        _count.value = null
        countJob = viewModelScope.launch { _count.value = tryOrNull { spaces.search(_draft.value, SpaceSort.LATEST, 0).total } }
    }
}

/** 탐색 목록 '더 보기' 한 번에 새 공간 없이 넘겨 볼 최대 페이지 수. */
internal const val MAX_EMPTY_PAGES = 5
