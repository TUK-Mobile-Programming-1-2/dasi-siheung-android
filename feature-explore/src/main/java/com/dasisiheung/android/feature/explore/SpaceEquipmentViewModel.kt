package com.dasisiheung.android.feature.explore

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dasisiheung.android.core.data.LoadState
import com.dasisiheung.android.core.data.explore.Space
import com.dasisiheung.android.core.data.explore.SpaceRepository
import com.dasisiheung.android.core.data.loadInto
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject

/** 공간 상세 '시설 및 비품 전체 n개' 상세 화면에 필요한 공간 하나를 불러온다. */
@HiltViewModel
class SpaceEquipmentViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val spaces: SpaceRepository,
) : ViewModel() {
    private val id: String = savedStateHandle[ExploreRoutes.ARG_ID] ?: ""
    private val _space = MutableStateFlow<LoadState<Space>>(LoadState.Pending)
    val space: StateFlow<LoadState<Space>> = _space.asStateFlow()

    init { reload() }

    fun reload() = viewModelScope.loadInto(_space) { checkNotNull(spaces.space(id)) }
}
