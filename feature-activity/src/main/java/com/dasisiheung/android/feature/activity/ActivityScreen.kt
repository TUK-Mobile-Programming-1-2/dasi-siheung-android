package com.dasisiheung.android.feature.activity

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dasisiheung.android.core.data.LoadState
import com.dasisiheung.android.core.data.activity.MyReview
import com.dasisiheung.android.core.data.activity.reviewDaysLeft
import com.dasisiheung.android.core.data.explore.Application
import com.dasisiheung.android.core.data.explore.ApplicationStatus
import com.dasisiheung.android.core.data.explore.NegotiationStatus
import com.dasisiheung.android.core.data.explore.Space
import com.dasisiheung.android.core.ui.CreatorNavItem
import com.dasisiheung.android.core.ui.Ds
import com.dasisiheung.android.core.ui.DsBadge
import com.dasisiheung.android.core.ui.DsBottomNavigation
import com.dasisiheung.android.core.ui.DsButton
import com.dasisiheung.android.core.ui.DsButtonStyle
import com.dasisiheung.android.core.ui.DsCheckbox
import com.dasisiheung.android.core.ui.DsDialog
import com.dasisiheung.android.core.ui.DsIcon
import com.dasisiheung.android.core.ui.DsIconButton
import com.dasisiheung.android.core.ui.DsRadius
import com.dasisiheung.android.core.ui.DsSkeleton
import com.dasisiheung.android.core.ui.DsSkeletonShape
import com.dasisiheung.android.core.ui.DsSpace
import com.dasisiheung.android.core.ui.DsStatusBody
import com.dasisiheung.android.core.ui.DsErrorState
import com.dasisiheung.android.core.ui.DsToastHost
import com.dasisiheung.android.core.ui.DsToastState
import com.dasisiheung.android.core.ui.DsToastTone
import com.dasisiheung.android.core.ui.DsTopBarHome
import com.dasisiheung.android.core.ui.DsType
import com.dasisiheung.android.core.ui.LightDarkPreview
import com.dasisiheung.android.core.ui.PreviewTheme
import com.dasisiheung.android.core.ui.dsClickable
import com.dasisiheung.android.core.ui.dsLoadingSemantics
import com.dasisiheung.android.core.ui.rememberDsToastState
import com.dasisiheung.android.core.ui.R as UiR

/*
 * 05 내 활동 탭 루트. 정의서: 내 활동 탭은 신청 내역·찜한 공간·내 후기 3개 탭으로 나뉜다.
 * - 신청 내역: ACT-01 내 신청 내역
 * - 찜한 공간: ACT-03 찜한 공간 · ACT-03 찜한 공간 없음 · TOAST 찜 해제
 * - 내 후기: ACT-04 내 후기 · REVIEW 후기 삭제 확인 · TOAST 후기 삭제
 * 하단 탭바는 앱 호스트(MainActivity)가 그린다.
 */

/** 내 활동 밖으로 나가는 길. */
data class ActivityActions(
    val onNotifications: () -> Unit,
    val onApplication: (applicationId: String) -> Unit,
    val onWriteReview: (applicationId: String) -> Unit,
    val onEditReview: (MyReview) -> Unit,
    val onReapply: (spaceId: String) -> Unit,
    val onSpace: (spaceId: String) -> Unit,
    val onBrowseSpaces: () -> Unit,
    val onSimilar: (SimilarSuggestion) -> Unit,
)

/** 화면 안에서 상태를 바꾸는 동작(ViewModel로 간다). */
internal data class ActivityHandlers(
    val onTab: (ActivityTab) -> Unit,
    val onFilter: (ApplicationFilter) -> Unit,
    val onUnfavorite: (spaceId: String) -> Unit,
    val onToggleEditFavorites: () -> Unit,
    val onToggleFavoriteSelection: (spaceId: String) -> Unit,
    val onRemoveSelectedFavorites: () -> Unit,
    val onRequestDelete: (MyReview?) -> Unit,
    val onConfirmDelete: () -> Unit,
    val onRetryReviews: () -> Unit,
    val onRetryApplications: (() -> Unit)? = null,
    val onRetryFavorites: (() -> Unit)? = null,
)

@Composable
fun ActivityScreen(actions: ActivityActions, viewModel: ActivityViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val toast = rememberDsToastState()
    LaunchedEffect(error) {
        error?.let {
            toast.show(it, DsToastTone.Error)
            viewModel.consumeError()
        }
    }
    // 신청 상세에서 취소하거나 후기를 쓰고 돌아오면 목록을 새로 받는다.
    LifecycleResumeEffect(Unit) {
        viewModel.refreshApplications()
        onPauseOrDispose {}
    }
    ActivityContent(
        state = state,
        actions = actions,
        toast = toast,
        handlers = ActivityHandlers(
            onTab = viewModel::selectTab,
            onFilter = viewModel::selectFilter,
            onUnfavorite = { id -> viewModel.unfavorite(id) { toast.show("찜을 해제했어요") } },
            onToggleEditFavorites = { viewModel.toggleEditFavorites() },
            onToggleFavoriteSelection = { viewModel.toggleFavoriteSelection(it) },
            onRemoveSelectedFavorites = { viewModel.removeSelectedFavorites { toast.show("찜을 해제했어요") } },
            onRequestDelete = viewModel::requestDelete,
            onConfirmDelete = { viewModel.confirmDelete { toast.show("후기를 삭제했어요") } },
            onRetryReviews = viewModel::retryReviews,
            onRetryApplications = viewModel::retryApplications,
            onRetryFavorites = viewModel::retryFavorites,
        ),
    )
}

@Composable
internal fun ActivityContent(state: ActivityState, actions: ActivityActions, toast: DsToastState, handlers: ActivityHandlers) {
    Box(Modifier.fillMaxSize().background(Ds.colors.bg)) {
        Column(Modifier.fillMaxSize()) {
            DsTopBarHome("내 활동", onNotifications = actions.onNotifications)
            ActivityTabs(state.tab, handlers.onTab)
            val body = Modifier.weight(1f).fillMaxWidth()
            when (state.tab) {
                ActivityTab.Applications -> ApplicationsTab(state, actions, handlers, body)
                ActivityTab.Favorites -> FavoritesTab(state, actions, handlers, body)
                ActivityTab.Reviews -> ReviewsTab(state, actions, handlers, body)
            }
        }
        // TOAST 찜 해제 · TOAST 후기 삭제: 하단 탭바 위 16.
        DsToastHost(toast, bottomPadding = 16.dp)
    }

    // REVIEW 후기 삭제 확인: 파괴적 동작이라 확인 버튼이 color/danger 바탕이다.
    if (state.deleteTarget != null) {
        DsDialog(
            title = "후기를 삭제할까요?",
            message = "삭제한 후기는 되돌릴 수 없어요. 이용 완료 후 14일이 지나지 않았다면 다시 쓸 수 있어요.",
            confirmLabel = "삭제",
            onConfirm = handlers.onConfirmDelete,
            onDismiss = { handlers.onRequestDelete(null) },
            dismissLabel = "취소",
            destructive = true,
        )
    }
}

// ── ACT-01 내 신청 내역 ─────────────────────────────────────

@Composable
private fun ApplicationsTab(state: ActivityState, actions: ActivityActions, handlers: ActivityHandlers, modifier: Modifier) {
    when (val apps = state.applications) {
        LoadState.Pending -> Box(modifier)
        LoadState.Skeleton -> Column(
            modifier.padding(DsSpace.gutter).dsLoadingSemantics(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) { repeat(2) { SkeletonApplicationCard() } }
        LoadState.Failed -> DsErrorState(
            title = "신청 내역을 불러오지 못했어요",
            message = "연결 상태를 확인하고 다시 시도해 주세요.",
            modifier = modifier.padding(horizontal = DsSpace.gutter),
            onRetry = handlers.onRetryApplications,
        )
        is LoadState.Loaded -> if (apps.data.isEmpty()) {
            Column(modifier) {
                DsStatusBody(
                    UiR.drawable.ic_doc, Ds.colors.textSub, Ds.colors.surface,
                    "아직 신청한 공간이 없어요", "마음에 드는 공간을 찾아\n이용 신청을 보내 보세요.", Modifier.weight(1f),
                    action = { DsButton("공간 둘러보기", actions.onBrowseSpaces, Modifier.width(200.dp), style = DsButtonStyle.Secondary) },
                )
            }
        } else {
            LazyColumn(modifier, contentPadding = PaddingValues(bottom = 24.dp)) {
                item(key = "chips") {
                    // chips: 위 16 · 아래 8, 가로로 넘친다.
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                            .padding(start = DsSpace.gutter, end = DsSpace.gutter, top = 16.dp, bottom = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ApplicationFilter.entries.forEach { f ->
                            // 신청 목록을 다 받기 전에는 개수를 보이지 않는다(일부만 센 숫자를 보여 주지 않으려고).
                            val label = if (state.applications is LoadState.Loaded) "${f.label} ${state.count(f)}" else f.label
                            FilterPill(label, f == state.filter) { handlers.onFilter(f) }
                        }
                    }
                }
                val visible = state.visibleApplications
                if (visible.isEmpty()) {
                    item(key = "none") {
                        Text(
                            "이 상태의 신청이 없어요", style = DsType.body, color = Ds.colors.textSub,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = DsSpace.gutter, vertical = 32.dp),
                        )
                    }
                }
                items(visible, key = { it.id }) { a ->
                    ApplicationCard(
                        a, state, actions,
                        onMyReviews = { handlers.onTab(ActivityTab.Reviews) },
                        modifier = Modifier.padding(horizontal = DsSpace.gutter).padding(top = if (a == visible.first()) 8.dp else 12.dp),
                    )
                }
            }
        }
    }
}

/** 상태 칩(pill · 전체 4). 선택 = color/text 바탕 + color/bg 글자, 기본 = 흰 바탕 + color/line 테두리. */
@Composable
private fun FilterPill(label: String, selected: Boolean, onClick: () -> Unit) {
    val c = Ds.colors
    Box(
        Modifier.heightIn(min = 40.dp).clip(CircleShape)
            .background(if (selected) c.text else c.surfaceRaised)
            .then(if (selected) Modifier else Modifier.border(1.dp, c.line, CircleShape))
            .selectable(selected = selected, onClick = onClick, role = Role.Tab)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = if (selected) DsType.captionBold else DsType.captionStrong, color = if (selected) c.bg else c.text, maxLines = 1)
    }
}

/** 신청 카드에 보이는 내용. 구현 메모: '다음 할 일'은 상태별 문구 고정, 아래 버튼은 그 할 일로 바로 이동. */
private class CardSpec(
    val badge: String,
    val badgeBg: Color,
    val badgeFg: Color,
    val date: String,
    val subtitle: String,
    val next: String,
    val button: String,
    val buttonStyle: CardButtonStyle,
    val onButton: () -> Unit,
)

@Composable
private fun cardSpec(a: Application, state: ActivityState, actions: ActivityActions, onMyReviews: () -> Unit): CardSpec {
    val c = Ds.colors
    val period = formatPeriod(a.start, a.end)
    val detail = { actions.onApplication(a.id) }
    return when (a.status) {
        // 진행 중인 가격 협의는 배지로 구분한다. 내가 답할 차례면 버튼도 바로 답하러 가도록 바꾼다.
        ApplicationStatus.REVIEWING -> CardSpec(
            when (a.negotiation) {
                NegotiationStatus.WAITING_APPLICANT -> "답변 필요"
                NegotiationStatus.WAITING_PROVIDER -> "협의 중"
                NegotiationStatus.OFFER_REJECTED -> "제안 거절"
                NegotiationStatus.AGREED -> "합의 완료"
                NegotiationStatus.NONE -> "신청 완료"
            },
            c.pointTint, c.pointText, "${shortDate(a.appliedAt)} 신청",
            "$period · ${formatWon(a.proposedPrice)} ${if (a.awaitingMyAnswer) "제안 도착" else "제안"}",
            when (a.negotiation) {
                NegotiationStatus.WAITING_APPLICANT -> "제공자가 가격을 제안했어요"
                NegotiationStatus.WAITING_PROVIDER -> "제공자의 답변을 기다려요"
                NegotiationStatus.OFFER_REJECTED -> "제안이 거절되어 다시 제안할 수 있어요"
                NegotiationStatus.AGREED -> "가격 합의를 마쳤어요"
                NegotiationStatus.NONE -> "제공자와 금액 협의"
            },
            if (a.awaitingMyAnswer) "제안 확인하고 답하기" else "신청 상세 · 협의 보기",
            if (a.awaitingMyAnswer) CardButtonStyle.Primary else CardButtonStyle.Outline, detail,
        )
        ApplicationStatus.CONFIRMED -> CardSpec(
            "예약 확정", c.surface, c.success, "${shortDate(a.appliedAt)} 확정",
            "$period · ${formatWon(a.finalPrice ?: a.proposedPrice)} 확정", "이용 안내 확인, 전후 사진 등록",
            "이용 안내 · 전후 사진 등록", CardButtonStyle.Primary, detail,
        )
        ApplicationStatus.COMPLETED -> {
            val base = "$period · ${formatWon(a.finalPrice ?: a.proposedPrice)}"
            val date = "${(a.completedAt ?: a.end).md()} 이용"
            val daysLeft = a.reviewDaysLeft(state.today) ?: -1
            when {
                state.reviewOf(a.id) != null -> CardSpec(
                    "이용 완료", c.surface, c.toastSub, date, base, "후기를 남겼어요",
                    "내 후기 보기", CardButtonStyle.Outline, onMyReviews,
                )
                daysLeft >= 0 -> CardSpec(
                    "이용 완료", c.surface, c.toastSub, date, base, "후기 작성 · ${formatDaysLeft(daysLeft)}",
                    "후기 쓰기", CardButtonStyle.Primary,
                ) { actions.onWriteReview(a.id) }
                else -> CardSpec(
                    "이용 완료", c.surface, c.toastSub, date, base, "후기 작성 기한이 지났어요",
                    "신청 상세 보기", CardButtonStyle.Outline, detail,
                )
            }
        }
        ApplicationStatus.AUTO_CLOSED -> CardSpec(
            "자동 취소", c.pointTint, c.danger, "${shortDate(a.conflictAt ?: a.appliedAt)} 자동 취소",
            "다른 신청이 겹치는 기간에 확정돼 자동 취소됐어요.", "남은 날짜 확인 후 다시 신청",
            "다른 날짜로 다시 신청하기", CardButtonStyle.Outline,
        ) { actions.onReapply(a.spaceId) }
        // 거절: 서버가 거절 알림을 주지 않아도 여기서 알 수 있게 목록에 남긴다.
        // 거절 사유는 목록 응답에 없고 상세 응답에만 있어서, 카드는 사유가 상세에 있다고 안내한다.
        ApplicationStatus.REJECTED -> CardSpec(
            "신청 거절", c.pointTint, c.danger, "${shortDate(a.appliedAt)} 신청",
            "$period · ${formatWon(a.proposedPrice)} 제안",
            "제공자가 신청을 승인하지 않았어요. 사유는 상세에서 확인해요",
            "신청 상세 보기", CardButtonStyle.Outline, detail,
        )
        // 취소된 신청은 목록에 오지 않지만, 오면 신청 상세로 보낸다.
        else -> CardSpec(
            "취소됨", c.surface, c.textSub,
            "${shortDate(a.appliedAt)} 신청", period, "신청 상세 확인", "신청 상세 보기", CardButtonStyle.Outline, detail,
        )
    }
}

/** app-card: 테두리 카드(상태 배지 + 날짜 · 사진 64 + 이름·요약 · 다음 할 일 · 버튼). */
@Composable
private fun ApplicationCard(a: Application, state: ActivityState, actions: ActivityActions, onMyReviews: () -> Unit, modifier: Modifier = Modifier) {
    val c = Ds.colors
    val spec = cardSpec(a, state, actions, onMyReviews)
    val closed = a.status == ApplicationStatus.AUTO_CLOSED || a.status == ApplicationStatus.REJECTED
    val shape = RoundedCornerShape(DsRadius.card)
    Column(
        modifier.fillMaxWidth().clip(shape).border(1.dp, c.line, shape)
            .dsClickable(onClickLabel = "신청 상세 보기") { actions.onApplication(a.id) }
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            StatusPill(spec.badge, spec.badgeBg, spec.badgeFg)
            Spacer(Modifier.weight(1f))
            Text(spec.date, style = DsType.caption, color = c.textSub)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SpaceThumb(a.thumbnailUrl, Modifier.size(64.dp).alpha(if (closed) 0.45f else 1f))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(a.spaceName, style = DsType.bodyBold, color = if (closed) c.textSub else c.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(spec.subtitle, style = DsType.caption, color = c.textSub, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.surface).padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text("다음 할 일", style = DsType.captionBold, color = c.textSub)
            Text(spec.next, style = DsType.captionStrong, color = c.text)
        }
        CardButton(spec.button, spec.onButton, style = spec.buttonStyle)
    }
}

/** 신청 카드 자리 스켈레톤(로딩 정책: 300ms가 지나면 보인다). */
@Composable
private fun SkeletonApplicationCard() {
    val shape = RoundedCornerShape(DsRadius.card)
    Column(
        Modifier.fillMaxWidth().clip(shape).border(1.dp, Ds.colors.line, shape).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        DsSkeleton(Modifier.width(72.dp).height(24.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            DsSkeleton(Modifier.size(64.dp), DsSkeletonShape.Box)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DsSkeleton(Modifier.fillMaxWidth(0.7f).height(14.dp))
                DsSkeleton(Modifier.fillMaxWidth(0.9f).height(12.dp))
            }
        }
        DsSkeleton(Modifier.fillMaxWidth().height(48.dp), DsSkeletonShape.Box)
    }
}

// ── ACT-03 찜한 공간 ────────────────────────────────────────

@Composable
private fun FavoritesTab(state: ActivityState, actions: ActivityActions, handlers: ActivityHandlers, modifier: Modifier) {
    when (val favs = state.favorites) {
        LoadState.Pending -> Box(modifier)
        LoadState.Skeleton -> Column(
            modifier.padding(DsSpace.gutter).dsLoadingSemantics(),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) { repeat(3) { SkeletonFavoriteRow() } }
        LoadState.Failed -> DsErrorState(
            title = "찜한 공간을 불러오지 못했어요",
            message = "연결 상태를 확인하고 다시 시도해 주세요.",
            modifier = modifier.padding(horizontal = DsSpace.gutter),
            onRetry = handlers.onRetryFavorites,
        )
        is LoadState.Loaded -> if (favs.data.isEmpty()) {
            // ACT-03 찜한 공간 없음
            Column(modifier) {
                DsStatusBody(
                    UiR.drawable.ic_heart, Ds.colors.point, Ds.colors.pointTint,
                    "찜한 공간이 없어요", "마음에 드는 공간의 하트를 누르면\n여기에 모아 볼 수 있어요.", Modifier.weight(1f),
                    action = { DsButton("공간 둘러보기", actions.onBrowseSpaces, Modifier.width(200.dp), style = DsButtonStyle.Secondary) },
                )
            }
        } else {
            LazyColumn(modifier, contentPadding = PaddingValues(DsSpace.gutter), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                item(key = "head") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("찜한 공간 ${favs.data.size}곳 · 최근 찜한 순", style = DsType.bodyStrong, color = Ds.colors.text, modifier = Modifier.weight(1f))
                        TextLink(if (state.editingFavorites) "완료" else "편집", handlers.onToggleEditFavorites)
                    }
                }
                items(favs.data, key = { it.id }) { space ->
                    FavoriteRow(
                        space = space,
                        editing = state.editingFavorites,
                        selected = space.id in state.selectedFavorites,
                        onClick = { actions.onSpace(space.id) },
                        onUnfavorite = { handlers.onUnfavorite(space.id) },
                        onToggleSelect = { handlers.onToggleFavoriteSelection(space.id) },
                    )
                }
                if (state.editingFavorites) {
                    item(key = "remove") {
                        val n = state.selectedFavorites.size
                        DsButton(
                            if (n > 0) "선택한 ${n}곳 찜 해제" else "해제할 공간을 골라 주세요",
                            handlers.onRemoveSelectedFavorites, enabled = n > 0, style = DsButtonStyle.Secondary,
                        )
                    }
                } else {
                    state.similar?.let { s -> item(key = "similar") { SimilarCard(s) { actions.onSimilar(s) } } }
                }
            }
        }
    }
}

/** fav 행: 사진 96 + 이름·메타·가격 + 찜 해제 하트(편집 중에는 체크박스). */
@Composable
private fun FavoriteRow(space: Space, editing: Boolean, selected: Boolean, onClick: () -> Unit, onUnfavorite: () -> Unit, onToggleSelect: () -> Unit) {
    val c = Ds.colors
    val click = when {
        editing -> Modifier.dsClickable(role = Role.Checkbox, onClick = onToggleSelect)
        // 비공개 공간은 상세를 열 수 없다.
        !space.paused -> Modifier.dsClickable(onClickLabel = "공간 상세 보기", onClick = onClick)
        else -> Modifier
    }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(DsRadius.sm)).then(click),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // thumb: 서버 사진(없으면 '이미지 없음'). 비공개면 흐리게.
        SpaceThumb(space.thumbnailUrl, Modifier.size(96.dp).alpha(if (space.paused) 0.5f else 1f), corner = DsRadius.sm)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(space.name, style = DsType.heading, color = if (space.paused) c.textSub else c.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (space.paused) {
                Text("제공자가 공개를 잠시 멈췄어요", style = DsType.caption, color = c.textSub)
                DsBadge("지금은 비공개예요", color = c.textSub)
            } else {
                Text("${space.region.label} · ${space.areaM2}㎡ · 최대 ${space.capacity}명", style = DsType.caption, color = c.textSub)
                val price = space.pricePerUnit
                if (price == null) {
                    Text("가격 문의", style = DsType.price, color = c.textSub)
                } else {
                    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(formatWon(price), style = DsType.price, color = c.text)
                        Text("/ ${space.priceUnit}", style = DsType.caption, color = c.textSub, modifier = Modifier.padding(bottom = 3.dp))
                    }
                }
            }
        }
        if (editing) {
            DsCheckbox(checked = selected, onCheckedChange = { onToggleSelect() }, modifier = Modifier.padding(horizontal = 12.dp))
        } else {
            DsIconButton(UiR.drawable.ic_heart_fill, contentDescription = "찜 해제", onClick = onUnfavorite, tint = c.point, iconSize = 22.dp)
        }
    }
}

/** similar: '찜한 공간과 비슷한 곳' 주황 연한 카드. 누르면 그 조건으로 탐색 목록을 연다. */
@Composable
private fun SimilarCard(s: SimilarSuggestion, onClick: () -> Unit) {
    val c = Ds.colors
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(DsRadius.card)).background(c.pointTint)
            .dsClickable(onClick = onClick).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("찜한 공간과 비슷한 곳", style = DsType.heading, color = c.text)
            Text(
                "${s.regions.joinToString("·") { it.label }}에서 ${s.activity.label}에 맞는 빈 상가 ${s.count}곳이 더 있어요.",
                style = DsType.caption, color = c.textSub,
            )
        }
        DsIcon(UiR.drawable.ic_chevron_right, tint = c.text, size = 20.dp)
    }
}

@Composable
private fun SkeletonFavoriteRow() {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        DsSkeleton(Modifier.size(96.dp), DsSkeletonShape.Box)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            DsSkeleton(Modifier.fillMaxWidth(0.7f).height(14.dp))
            DsSkeleton(Modifier.fillMaxWidth(0.5f).height(12.dp))
            DsSkeleton(Modifier.fillMaxWidth(0.4f).height(14.dp))
        }
    }
}

// ── ACT-04 내 후기 ──────────────────────────────────────────

@Composable
private fun ReviewsTab(state: ActivityState, actions: ActivityActions, handlers: ActivityHandlers, modifier: Modifier) {
    LazyColumn(modifier, contentPadding = PaddingValues(DsSpace.gutter), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // 불러오지 못했을 때 "0개"로 보이면 후기가 없는 것처럼 오해하므로 개수는 성공했을 때만 보여 준다.
        if (!state.reviewsFailed) {
            item(key = "head") {
                Text("작성한 후기 ${state.reviews.size}개", style = DsType.bodyStrong, color = Ds.colors.text)
            }
        }
        if (state.reviewsFailed) {
            item(key = "reviews-failed") {
                DsErrorState(
                    title = "후기를 불러오지 못했어요",
                    message = "네트워크를 확인하고 다시 시도해 주세요.",
                    onRetry = handlers.onRetryReviews,
                )
            }
        }
        items(state.reviews, key = { it.id }) { r ->
            ReviewCard(r, onEdit = { actions.onEditReview(r) }, onDelete = { handlers.onRequestDelete(r) })
        }
        // writable: 신청 내역을 받은 뒤에만 쓸 수 있는 후기를 알 수 있다.
        if (state.applications is LoadState.Loaded) {
            val writable = state.writable
            if (writable.isEmpty()) {
                item(key = "writable-none") {
                    SurfaceBox {
                        Text("지금 쓸 수 있는 후기가 없어요", style = DsType.bodyStrong, color = Ds.colors.text)
                        Text("이용을 마치면 여기에서 바로 후기를 쓸 수 있어요. 후기는 이용 완료 후 14일 안에 쓸 수 있어요.", style = DsType.caption, color = Ds.colors.textSub)
                    }
                }
            } else {
                items(writable, key = { "writable-${it.id}" }) { a ->
                    WritableCard(a, a.reviewDaysLeft(state.today) ?: 0) { actions.onWriteReview(a.id) }
                }
            }
        }
    }
}

/** review 카드: 공간 이름·작성일 · 활동·이용일 · 별점 · 본문 · 수정/삭제. */
@Composable
private fun ReviewCard(r: MyReview, onEdit: () -> Unit, onDelete: () -> Unit) {
    val c = Ds.colors
    val shape = RoundedCornerShape(DsRadius.card)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(c.surfaceRaised).border(1.dp, c.line, shape).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(r.spaceName, style = DsType.heading, color = c.text, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text(r.writtenAt.ymd(), style = DsType.caption, color = c.textSub)
        }
        Text("${r.activity} · ${r.usedAt.ymd()} · ${r.usedDays}일 이용", style = DsType.caption, color = c.textSub)
        StarRow(r.rating)
        Text(r.text, style = DsType.body, color = c.text)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CardButton("수정", onEdit, Modifier.weight(1f), textStyle = DsType.heading, corner = DsRadius.sm)
            CardButton("삭제", onDelete, Modifier.weight(1f), textStyle = DsType.heading, textColor = c.danger, corner = DsRadius.sm)
        }
    }
}

/** 지금 쓸 수 있는 후기(Figma에는 '없어요' 상태만 있어 같은 회색 상자 모양으로 그린다). */
@Composable
private fun WritableCard(a: Application, daysLeft: Long, onClick: () -> Unit) {
    val c = Ds.colors
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(DsRadius.card)).background(c.surface)
            .dsClickable(onClickLabel = "후기 쓰기", onClick = onClick).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("${a.spaceName} 후기를 쓸 수 있어요", style = DsType.bodyStrong, color = c.text)
            Text("${formatPeriod(a.start, a.end)} 이용 · 후기 작성 ${formatDaysLeft(daysLeft)}", style = DsType.caption, color = c.textSub)
        }
        DsIcon(UiR.drawable.ic_chevron_right, tint = c.text, size = 20.dp)
    }
}

@Composable
private fun SurfaceBox(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(DsRadius.card)).background(Ds.colors.surface).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        content = content,
    )
}

// ── Preview ─────────────────────────────────────────────────
// 함수마다 Light·Dark 두 장이 나온다. 이름 옆 [ ]는 피그마 화면 이름이다.
// Figma 프레임처럼 하단 탭바('내 활동' 선택)까지 함께 그린다.

private val previewActions = ActivityActions({}, {}, {}, {}, {}, {}, {}, {})
private val previewHandlers = ActivityHandlers({}, {}, {}, {}, {}, {}, {}, {}, {})

private val previewState = ActivityState(
    applications = LoadState.Loaded(previewApplications),
    favorites = LoadState.Loaded(previewFavorites),
    similar = previewSimilar,
    reviews = previewReviews,
    today = previewToday,
)

@Composable
private fun ActivityPreview(state: ActivityState, toast: String? = null) = PreviewTheme {
    Column(Modifier.fillMaxSize().background(Ds.colors.bg)) {
        Box(Modifier.weight(1f)) { ActivityContent(state, previewActions, rememberDsToastState(toast), previewHandlers) }
        DsBottomNavigation(CreatorNavItem.entries, CreatorNavItem.Activity, onSelected = {})
    }
}

/** [ACT-01 내 신청 내역] */
@LightDarkPreview
@Composable
private fun ApplicationsPreview() = ActivityPreview(previewState)

/** 신청 내역 - '예약 확정' 칩을 고른 상태 (피그마에 없음) */
@LightDarkPreview
@Composable
private fun ApplicationsFilteredPreview() = ActivityPreview(previewState.copy(filter = ApplicationFilter.Confirmed))

/** 신청 내역 - 신청이 하나도 없을 때 (피그마에 없음) */
@LightDarkPreview
@Composable
private fun ApplicationsEmptyPreview() = ActivityPreview(previewState.copy(applications = LoadState.Loaded(emptyList())))

/** 신청 내역 - 불러오는 중 (300ms가 지나면 스켈레톤, 피그마에 없음) */
@LightDarkPreview
@Composable
private fun ApplicationsSkeletonPreview() = ActivityPreview(previewState.copy(applications = LoadState.Skeleton))

/** 신청 내역 - 불러오기 실패 (피그마에 없음) */
@LightDarkPreview
@Composable
private fun ApplicationsFailedPreview() = ActivityPreview(previewState.copy(applications = LoadState.Failed))

/** [ACT-03 찜한 공간] */
@LightDarkPreview
@Composable
private fun FavoritesPreview() = ActivityPreview(previewState.copy(tab = ActivityTab.Favorites))

/** [ACT-03 찜한 공간 없음] */
@LightDarkPreview
@Composable
private fun FavoritesEmptyPreview() =
    ActivityPreview(previewState.copy(tab = ActivityTab.Favorites, favorites = LoadState.Loaded(emptyList()), similar = null))

/** [TOAST 찜 해제] */
@LightDarkPreview
@Composable
private fun FavoritesToastPreview() = ActivityPreview(previewState.copy(tab = ActivityTab.Favorites), toast = "찜을 해제했어요")

/** 찜한 공간 - '편집'을 누른 상태 (피그마에 없음) */
@LightDarkPreview
@Composable
private fun FavoritesEditPreview() = ActivityPreview(
    previewState.copy(tab = ActivityTab.Favorites, editingFavorites = true, selectedFavorites = setOf(previewFavorites.last().id)),
)

/** 찜한 공간 - 불러오는 중 (피그마에 없음) */
@LightDarkPreview
@Composable
private fun FavoritesSkeletonPreview() = ActivityPreview(previewState.copy(tab = ActivityTab.Favorites, favorites = LoadState.Skeleton))

/** ACT-04: Figma는 쓸 수 있는 후기가 없는 상태라 이용 완료 신청을 뺀다. */
private val previewReviewsState = previewState.copy(
    tab = ActivityTab.Reviews,
    applications = LoadState.Loaded(previewApplications - previewCompletedApp),
)

/** [ACT-04 내 후기] */
@LightDarkPreview
@Composable
private fun ReviewsPreview() = ActivityPreview(previewReviewsState)

/** [REVIEW 후기 삭제 확인] */
@LightDarkPreview
@Composable
private fun ReviewDeleteConfirmPreview() = ActivityPreview(previewReviewsState.copy(deleteTarget = previewReviews.first()))

/** [TOAST 후기 삭제] */
@LightDarkPreview
@Composable
private fun ReviewDeletedToastPreview() = ActivityPreview(previewReviewsState, toast = "후기를 삭제했어요")

/** 내 후기 - 지금 쓸 수 있는 후기가 있을 때 (피그마에 없음) */
@LightDarkPreview
@Composable
private fun ReviewsWritablePreview() = ActivityPreview(previewState.copy(tab = ActivityTab.Reviews))
