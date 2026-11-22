package com.dasisiheung.android.feature.explore

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dasisiheung.android.core.data.explore.Region
import com.dasisiheung.android.core.data.explore.Space
import com.dasisiheung.android.core.data.explore.SpaceFilter
import com.dasisiheung.android.core.data.explore.SpaceRepository
import com.dasisiheung.android.core.data.explore.SpaceSort
import com.dasisiheung.android.core.data.tryOrNull
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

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
