package com.dasisiheung.android.feature.provider

import com.dasisiheung.android.core.ui.DsBadge
import com.dasisiheung.android.core.ui.DsIcon
import androidx.compose.foundation.shape.CircleShape
import com.dasisiheung.android.core.ui.DsIconButton
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.dasisiheung.android.core.ui.LightDarkPreview
import com.dasisiheung.android.core.ui.PreviewTheme
import com.dasisiheung.android.core.ui.Ds
import com.dasisiheung.android.core.ui.DsColors
import com.dasisiheung.android.core.ui.DsImage
import com.dasisiheung.android.core.ui.DsType

// region HST-00 내 공간 (Figma 802:13076)
internal data class ProviderHomeActions(
    val load: () -> Unit,
    val retryRequests: () -> Unit,
    val loadMySpaceRequestDetails: () -> Unit,
    val selectMySpaceFilter: (MySpaceFilter) -> Unit,
    val openReviews: (String?) -> Unit,
    val showPendingRequests: (String) -> Unit,
    val openSpaceDetail: (String) -> Unit,
    val openPendingRequest: (String) -> Unit,
    val editSpace: (String) -> Unit,
    val askSpaceAction: (String, SpaceAction) -> Unit,
    val register: () -> Unit,
)

@Composable
internal fun HomeScreen(state: ProviderUiState, c: DsColors, actions: ProviderHomeActions, onNotifications: (() -> Unit)?) =
    StateBox(state, c, actions.load, actions.retryRequests) {
        val pendingCounts = remember(state.requests) {
            state.requests.filter { it.status == RequestStatus.Pending }.groupingBy { it.spaceId }.eachCount()
        }
        LaunchedEffect(state.requests) {
            if (state.mySpaceFilter == MySpaceFilter.PendingRequests) actions.loadMySpaceRequestDetails()
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                Row(Modifier.fillMaxWidth().padding(16.dp, 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("내 공간", style = DsType.display, color = c.text)
                    Spacer(Modifier.width(8.dp))
                    DsBadge("제공자", color = c.pointText, background = c.pointTint)
                    Spacer(Modifier.weight(1f))
                    if (onNotifications == null) DsIcon(R.drawable.provider_ic_bell, tint = Ds.colors.text, size = 22.dp)
                    else DsIconButton(R.drawable.provider_ic_bell, contentDescription = "알림", onClick = onNotifications, iconSize = 22.dp)
                }
                Row(
                    Modifier.padding(16.dp, 4.dp, 16.dp, 12.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.surface)
                        .selectableGroup().padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Stat(state.spaces.count { it.status == SpaceStatus.Published }, "공개 중", c.text, c,
                        state.mySpaceFilter == MySpaceFilter.Published) { actions.selectMySpaceFilter(MySpaceFilter.Published) }
                    Box(Modifier.width(1.dp).height(28.dp).background(c.line))
                    // Paused/hidden spaces are neither public nor in review, so they are in neither count.
                    Stat(state.spaces.count { it.status?.inReview == true }, "검수 중", c.text, c,
                        state.mySpaceFilter == MySpaceFilter.InReview) { actions.selectMySpaceFilter(MySpaceFilter.InReview) }
                    Box(Modifier.width(1.dp).height(28.dp).background(c.line))
                    Stat(state.pendingCount, "대기 신청", c.pointText, c,
                        state.mySpaceFilter == MySpaceFilter.PendingRequests) { actions.selectMySpaceFilter(MySpaceFilter.PendingRequests) }
                }
            }
            item {
                Btn(state.unrepliedReviews?.takeIf { it > 0 }?.let { "받은 후기 · 답글 대기 $it" } ?: "받은 후기", c.surfaceRaised, c.text, Modifier.fillMaxWidth().padding(16.dp, 8.dp), border = c.line) { actions.openReviews(null) }
            }
            item {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(state.mySpaceFilter.label, Modifier.weight(1f), style = DsType.subhead, color = c.text)
                    TextButton({ actions.selectMySpaceFilter(MySpaceFilter.All) }) { Text("전체 보기", color = c.pointText) }
                }
            }
            if (if (state.mySpaceFilter == MySpaceFilter.PendingRequests) state.pendingCount == 0 else state.mySpaces.isEmpty()) item {
                Column(Modifier.padding(16.dp, 24.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(when (state.mySpaceFilter) {
                        MySpaceFilter.All -> "아직 등록한 공간이 없어요"
                        MySpaceFilter.Published -> "공개 중인 공간이 없어요"
                        MySpaceFilter.InReview -> "검수 중인 공간이 없어요"
                        MySpaceFilter.PendingRequests -> "대기 중인 신청이 없어요"
                    }, style = DsType.subhead, color = c.text)
                    if (state.mySpaceFilter == MySpaceFilter.All) Text("첫 공간을 등록하면 검수 후 창작자에게 공개돼요", style = DsType.caption, color = c.textSub, textAlign = TextAlign.Center)
                }
            }
            if (state.mySpaceFilter == MySpaceFilter.PendingRequests) pendingSpaceItems(state, c, actions.loadMySpaceRequestDetails, actions.openSpaceDetail, actions.openPendingRequest)
            else items(state.mySpaces, key = { it.id }) { space ->
                SpaceCard(space, pendingCounts[space.id] ?: 0, c, onReviewRequests = { actions.showPendingRequests(space.id) }, onReviews = { actions.openReviews(space.id) },
                    onDetail = { actions.openSpaceDetail(space.id) },
                    enabled = !state.submitting && !state.detailLoading, onEdit = { actions.editSpace(space.id) }, onAction = { actions.askSpaceAction(space.id, it) })
            }
            item {
                Column(
                    Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp))
                        .dashedBorder(c.inactive, 18.dp)
                        .clickable(enabled = state.registrationAvailable, role = Role.Button) { actions.register() }.padding(vertical = 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(Modifier.size(44.dp).clip(CircleShape).background(c.pointTint), Alignment.Center) { DsIcon(R.drawable.provider_ic_plus, tint = Ds.colors.point, size = 22.dp) }
                    Text("새 공간 등록하기", style = DsType.labelBold, color = c.text)
                    Text(if (state.registrationAvailable) "빈 상가 정보를 올리면 검수 후 지도에 공개돼요" else "공간 등록은 아직 앱에서 준비 중이에요", style = DsType.caption, color = c.textSub)
                }
            }
            item { Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars)) }
        }
    }

@Composable
private fun RowScope.Stat(n: Int, label: String, color: Color, c: DsColors, selected: Boolean, onClick: () -> Unit) =
    Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (selected) c.pointTint else Color.Transparent)
        .selectable(selected, role = Role.Tab, onClick = onClick).padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text("$n", style = DsType.title, color = color)
        Text(label, style = DsType.captionMedium, color = c.textSub)
    }

@Composable
private fun SpaceCard(space: Space, pending: Int, c: DsColors, onReviewRequests: () -> Unit, onReviews: () -> Unit, onDetail: () -> Unit, enabled: Boolean, onEdit: () -> Unit, onAction: (SpaceAction) -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth().clip(shape).border(1.dp, c.line, shape)
        .clickable(enabled = enabled, role = Role.Button, onClickLabel = "공간 상세 보기", onClick = onDetail)) {
        DsImage(space.thumbnailUrl, Modifier.fillMaxWidth().height(150.dp), contentDescription = "${space.name} 대표 사진") {
            Box(Modifier.padding(12.dp)) {
                when (val status = space.status) {
                    SpaceStatus.Published -> DsBadge(status.label, color = c.success, background = c.surface)
                    else -> DsBadge(status?.label ?: "상태 확인 필요", color = c.warning, background = c.pointTint)
                }
            }
        }
        Column(Modifier.padding(16.dp, 14.dp, 16.dp, 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(space.name, style = DsType.subhead, color = c.text)
            Text(space.summary, style = DsType.caption, color = c.textSub)
            if (space.status == SpaceStatus.PendingReview) Text("관리자가 공간 정보와 제공 권한 증빙을 검수하고 있어요", style = DsType.caption, color = c.textSub)
            Spacer(Modifier.height(8.dp))
            if (SpaceAction.Resubmit.allowedFrom(space.status)) {
                if (space.fixReason != null) {
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.pointTint).padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DsIcon(R.drawable.provider_ic_alert, tint = Ds.colors.warning, size = 16.dp)
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(if (space.status == SpaceStatus.OnHold) "검수 보류 사유" else "보완 요청 사유", style = DsType.captionBold, color = c.warning)
                            Text(space.fixReason, style = DsType.captionMedium, color = c.text)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }
                Btn("보완 내용 수정", c.surfaceRaised, c.text, Modifier.fillMaxWidth(), enabled = enabled, onClick = onEdit)
                Btn("다시 검수 요청", c.point, c.onPoint, Modifier.fillMaxWidth(), enabled = enabled) { onAction(SpaceAction.Resubmit) }
            } else {
                if (pending > 0) {
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.pointTint).padding(12.dp, 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        DsIcon(R.drawable.provider_ic_bell_small, tint = Ds.colors.pointText, size = 16.dp)
                        Text("새 신청 ${pending}건이 검토를 기다리고 있어요", style = DsType.captionBold, color = c.pointText)
                    }
                    Spacer(Modifier.height(10.dp))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Btn("공간 수정", c.surfaceRaised, c.text, Modifier.weight(1f), border = c.line, enabled = enabled && space.status != null && space.status != SpaceStatus.Hidden, onClick = onEdit)
                    Btn("받은 신청 검토", c.point, c.onPoint, Modifier.weight(1f), enabled = enabled, onClick = onReviewRequests)
                }
            }
            if (space.status == SpaceStatus.Published || space.status == SpaceStatus.Paused) {
                val action = if (space.status == SpaceStatus.Published) SpaceAction.Pause else SpaceAction.Resume
                Btn("이 공간 받은 후기", c.surfaceRaised, c.text, Modifier.fillMaxWidth(), border = c.line, enabled = enabled, onClick = onReviews)
                Btn(action.label, c.surfaceRaised, c.text, Modifier.fillMaxWidth(), border = c.line, enabled = enabled) { onAction(action) }
            }
        }
    }
}
// endregion

@LightDarkPreview
@Composable
private fun HomeScreenPreview() = PreviewTheme {
    HomeScreen(
        ProviderUiState(loading = false), Ds.colors,
        ProviderHomeActions(
            load = { },
            retryRequests = { },
            loadMySpaceRequestDetails = { },
            selectMySpaceFilter = { },
            openReviews = { },
            showPendingRequests = { },
            openSpaceDetail = { },
            openPendingRequest = { },
            editSpace = { },
            askSpaceAction = { _, _ -> },
            register = { },
        ),
        onNotifications = null,
    )
}
