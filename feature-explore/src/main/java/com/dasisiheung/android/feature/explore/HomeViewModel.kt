package com.dasisiheung.android.feature.explore

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dasisiheung.android.core.data.LoadState
import com.dasisiheung.android.core.data.explore.ActivityType
import com.dasisiheung.android.core.data.explore.BeforeAfter
import com.dasisiheung.android.core.data.explore.Region
import com.dasisiheung.android.core.data.explore.Space
import com.dasisiheung.android.core.data.explore.SpaceFilter
import com.dasisiheung.android.core.data.explore.SpaceRepository
import com.dasisiheung.android.core.data.explore.SpaceSort
import com.dasisiheung.android.core.data.loadInto
import com.dasisiheung.android.core.data.remote.searchablePeriod
import com.dasisiheung.android.core.data.tryOrNull
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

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

    init {
        val selectedRegion = state.map { it.region }.distinctUntilChanged()
        viewModelScope.launch {
            conditions.refreshStaleDates()
            selectedRegion.collectLatest { region ->
                coroutineScope {
                    loadInto(popular) {
                        spaces.search(
                            SpaceFilter(regions = listOfNotNull(region).toSet()),
                            SpaceSort.POPULAR,
                            0,
                            4,
                        ).items
                    }
                }
            }
        }
        viewModelScope.launch { popular.collect { p -> _state.update { it.copy(popular = p) } } }
        viewModelScope.launch { _state.update { it.copy(beforeAfter = spaces.beforeAfter()) } }
        viewModelScope.launch {
            conditions.filter.map { it.regions }.distinctUntilChanged().collect { regions ->
                val synced = regions.singleOrNull()
                if (_state.value.region != synced) {
                    _state.update { it.copy(region = synced) }
                }
            }
        }
        viewModelScope.launch {
            selectedRegion.collectLatest { region ->
                _state.update { it.copy(nearby = emptyList()) }
                tryOrNull { spaces.nearby(region) }?.let { list -> _state.update { it.copy(nearby = list) } }
            }
        }
    }

    /** 홈의 인기 공간과 우리 동네 공간에 같은 지역을 적용한다. */
    fun selectRegion(region: Region?) {
        _state.update { it.copy(region = region) }
        conditions.filter.update { it.copy(regions = listOfNotNull(region).toSet()) }
    }

    fun setDates(start: LocalDate, end: LocalDate) = conditions.setDates(start, end)
    /** 고른 인원은 검색 조건(수용 인원)으로도 쓴다. */
    fun setPeople(n: Int) {
        conditions.people.value = n
        conditions.filter.update { it.copy(headcount = n) }
    }

    /** 찜을 켜고 끈다. 켜졌으면 [onAdded](TOAST 찜 추가), 실패하면 [onError]. */
    fun toggleFavorite(id: String, onAdded: () -> Unit, onError: (String) -> Unit = {}) = viewModelScope.launch {
        when (val outcome = spaces.toggleFavoriteResult(id)) {
            FavoriteToggleOutcome.Added -> onAdded()
            FavoriteToggleOutcome.Removed -> Unit
            is FavoriteToggleOutcome.Failed -> onError(outcome.message)
        }
    }

    /** 홈 카테고리는 이전 검색어와 활동 유형을 대체한다. */
    fun searchCategory(activity: ActivityType) {
        conditions.filter.update { it.copy(keyword = "", activities = setOf(activity)) }
    }
}
