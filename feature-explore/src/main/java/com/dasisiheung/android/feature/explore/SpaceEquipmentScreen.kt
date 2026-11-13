package com.dasisiheung.android.feature.explore

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.dasisiheung.android.core.data.LoadState
import com.dasisiheung.android.core.data.explore.Equipment
import com.dasisiheung.android.core.data.explore.Space
import com.dasisiheung.android.core.data.explore.SpaceRepository
import com.dasisiheung.android.core.data.loadInto
import com.dasisiheung.android.core.ui.Ds
import com.dasisiheung.android.core.ui.DsButton
import com.dasisiheung.android.core.ui.DsSkeletonListRow
import com.dasisiheung.android.core.ui.DsStatusBody
import com.dasisiheung.android.core.ui.DsSubScreen
import com.dasisiheung.android.core.ui.DsType
import com.dasisiheung.android.core.ui.LightDarkPreview
import com.dasisiheung.android.core.ui.PreviewTheme
import com.dasisiheung.android.core.ui.dsLoadingSemantics
import com.dasisiheung.android.core.ui.R as UiR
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

/** 공간 상세에서 '전체 n개 >'를 눌러 여는 시설·비품 내역. 비품(이름·수량)과 보유 시설을 나눠 보여 준다. */
@Composable
fun SpaceEquipmentScreen(onBack: () -> Unit, viewModel: SpaceEquipmentViewModel = hiltViewModel()) {
    val state by viewModel.space.collectAsStateWithLifecycle()
    SpaceEquipmentContent(state, onBack, onReload = viewModel::reload)
}

@Composable
internal fun SpaceEquipmentContent(state: LoadState<Space>, onBack: () -> Unit, onReload: () -> Unit) {
    val c = Ds.colors
    DsSubScreen(title = "시설 및 비품", onBack = onBack, scroll = state !is LoadState.Failed) {
        when (state) {
            is LoadState.Loaded -> {
                val space = state.data
                // 서버가 비품으로 준 것(수량 있음)과 보유 시설(수량 없음)을 나눈다.
                val items = space.equipment.filter { it.quantity != null }
                val facilities = space.equipment.filter { it.quantity == null }
                Spacer(Modifier.height(8.dp))
                Text(space.name, style = DsType.caption, color = c.textSub)
                Spacer(Modifier.height(8.dp))
                EquipmentGroup("빌려주는 비품", items, empty = "제공자가 등록한 비품이 없어요.")
                EquipmentGroup("보유 시설", facilities, empty = "등록된 시설 정보가 없어요.")
                Spacer(Modifier.height(24.dp))
            }
            LoadState.Failed -> DsStatusBody(
                UiR.drawable.ic_wifi_off, c.danger, c.surface,
                "시설 정보를 불러오지 못했어요", "연결 상태를 확인하고 다시 시도해 주세요.",
                Modifier.fillMaxSize(),
            ) { DsButton("다시 불러오기", onReload, Modifier.widthIn(max = 200.dp)) }
            else -> Column(Modifier.padding(top = 16.dp).dsLoadingSemantics(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                repeat(5) { DsSkeletonListRow() }
            }
        }
    }
}

@Composable
private fun EquipmentGroup(title: String, items: List<Equipment>, empty: String) {
    val c = Ds.colors
    Spacer(Modifier.height(16.dp))
    Text("$title ${items.size}개", style = DsType.heading, color = c.text)
    Spacer(Modifier.height(4.dp))
    if (items.isEmpty()) {
        Text(empty, style = DsType.caption, color = c.textSub, modifier = Modifier.padding(vertical = 12.dp))
    } else {
        items.forEachIndexed { i, e -> EquipmentRow(e, divider = i != items.lastIndex) }
    }
}

// ── Preview ─────────────────────────────────────────────────

@LightDarkPreview
@Composable
private fun SpaceEquipmentPreview() = PreviewTheme {
    SpaceEquipmentContent(LoadState.Loaded(previewSpace), onBack = {}, onReload = {})
}
