package com.dasisiheung.android.feature.provider

import com.dasisiheung.android.core.ui.DsTopBar
import com.dasisiheung.android.core.ui.DsButtonStyle
import com.dasisiheung.android.core.ui.DsCompactButton
import com.dasisiheung.android.core.ui.DsBadge
import com.dasisiheung.android.core.ui.DsIcon
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.dasisiheung.android.core.ui.LightDarkPreview
import com.dasisiheung.android.core.ui.PreviewTheme
import com.dasisiheung.android.core.ui.Ds
import com.dasisiheung.android.core.ui.DsColors
import com.dasisiheung.android.core.ui.DsType
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.style.TextOverflow
import com.dasisiheung.android.core.ui.DsTextField
import com.dasisiheung.android.core.ui.NumberUnitTransformation

// region HST-03 받은 신청 — UNVERIFIED provisional layout: no Figma node observed yet (backlog), not design-accepted.
internal data class ProviderRequestsActions(
    val back: () -> Unit,
    val showAllSpaceRequests: () -> Unit,
    val selectRequestTab: (RequestStatus) -> Unit,
    val openReview: (String) -> Unit,
    val load: () -> Unit,
    val retryRequests: () -> Unit,
)

internal data class ProviderReviewActions(
    val back: () -> Unit,
    val retryReviewPlan: () -> Unit,
    val askCounterOffer: () -> Unit,
    val askAcceptOffer: () -> Unit,
    val askReject: () -> Unit,
    val askRejectOffer: () -> Unit,
    val askApprove: () -> Unit,
    val cancelConfirm: () -> Unit,
    val confirmApprove: () -> Unit,
    val confirmReject: () -> Unit,
    val confirmAcceptOffer: () -> Unit,
    val confirmRejectOffer: () -> Unit,
    val confirmCounterOffer: () -> Unit,
    val editRejectReason: (String) -> Unit,
    val editOfferRejectMessage: (String) -> Unit,
    val editOfferAmount: (String) -> Unit,
    val editOfferMessage: (String) -> Unit,
)

@Composable
internal fun RequestsScreen(state: ProviderUiState, s: ProviderScreen.Requests, c: DsColors, actions: ProviderRequestsActions, isRoot: Boolean) = Column {
    val today = state.today
    var showsCalendar by rememberSaveable { mutableStateOf(false) }
    var selectedEpochDay by rememberSaveable { mutableLongStateOf(today.toEpochDay()) }
    val showsBookings = s.tab == RequestStatus.Approved && showsCalendar
    LaunchedEffect(showsBookings, s.spaceId, state.loading) {
        if (showsBookings && !state.loading) actions.retryRequests()
    }
    DsTopBar("받은 신청", if (isRoot) null else ({ actions.back() }), headingTitle = true) {
        if (showsBookings) {
            TextButton(onClick = actions.retryRequests, enabled = !state.loading) {
                Text("새로고침", color = c.pointText)
            }
        }
    }
    // Rows of a one-space view were read with the server's spaceId filter (ProviderViewModel.showPendingRequests); this only selects them.
    // One pass yields every tab's count and the selected tab's rows (in original order); recomputed only when these inputs change.
    val tabView = remember(state.requests, s.spaceId, s.tab, today) {
        val counts = IntArray(RequestStatus.entries.size)
        val rows = ArrayList<SpaceRequest>()
        for (r in state.requests) {
            if (s.spaceId != null && r.spaceId != s.spaceId) continue
            val status = r.displayStatus(today)
            counts[status.ordinal]++
            if (status == s.tab) rows += r
        }
        counts to rows
    }
    val (tabCounts, list) = tabView
    // First match wins for a repeated space id, as the former firstOrNull lookup did.
    val spaceNames = remember(state.spaces) {
        HashMap<String, String>().also { names -> state.spaces.forEach { names.putIfAbsent(it.id, it.name) } }
    }
    s.spaceId?.let { id ->
        Row(Modifier.padding(horizontal = 16.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("${spaceNames[id] ?: "선택한 공간"}의 신청만 보고 있어요", Modifier.weight(1f), style = DsType.caption, color = c.textSub)
            TextButton(actions.showAllSpaceRequests) { Text("전체 공간 보기", color = c.pointText) }
        }
    }
    Row(Modifier.selectableGroup().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        RequestStatus.tabs.forEach { tab ->
            val sel = tab == s.tab
            Box(Modifier.heightIn(min = 48.dp).clip(CircleShape).selectable(sel, role = Role.Tab) { actions.selectRequestTab(tab) }, contentAlignment = Alignment.Center) {
                Text(
                    "${tab.tabLabel} ${tabCounts[tab.ordinal]}", style = if (sel) DsType.captionBold else DsType.captionMedium,
                    color = if (sel) c.bg else c.textSub,
                    modifier = Modifier.clip(CircleShape).background(if (sel) c.text else c.surface).padding(14.dp, 8.dp),
                )
            }
        }
    }
    if (s.tab == RequestStatus.Approved) {
        Row(Modifier.selectableGroup().padding(horizontal = 16.dp)) {
            listOf(false to "목록", true to "달력").forEach { (calendar, label) ->
                val selected = showsCalendar == calendar
                Box(
                    Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(8.dp))
                        .background(if (selected) c.pointTint else c.bg)
                        .selectable(selected, role = Role.Tab) { showsCalendar = calendar },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(label, style = DsType.labelBold, color = c.text)
                }
            }
        }
    }
    StateBox(state, c, actions.load, actions.retryRequests) {
        if (showsBookings) {
            ProviderBookingsCalendar(list, spaceNames, c, selectedEpochDay, { selectedEpochDay = it }, actions.openReview)
        } else if (list.isEmpty()) Box(Modifier.fillMaxSize(), Alignment.Center) { Text("${s.tab.tabLabel} 신청이 없어요", style = DsType.body, color = c.textSub) }
        else LazyColumn(contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 6.dp)) {
            items(list, key = { it.id }) { r ->
                Row(
                    Modifier.padding(bottom = 10.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.surface)
                        .clickable { actions.openReview(r.id) }.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("${r.applicant} · 창작자", style = DsType.labelBold, color = c.text)
                        Text("${spaceNames[r.spaceId].orEmpty()} · ${r.period()}", style = DsType.caption, color = c.textSub)
                        if (s.tab == RequestStatus.Pending && r.negotiation != Negotiation.Settled) {
                            val badgeText = when (r.negotiation) {
                                Negotiation.WaitingForApplicant -> "상대 답변 대기 중"
                                Negotiation.WaitingForProvider -> "제안 답변 필요"
                                Negotiation.OfferRejected -> "가격 제안 거절됨"
                                else -> "가격 협의 중"
                            }
                            Text(badgeText, style = DsType.captionBold, color = c.warning)
                        }
                    }
                    Text("${won.format(r.agreedPrice)}원", style = DsType.labelBold, color = c.text)
                }
            }
            item { Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars)) }
        }
    }
}
// endregion

// region HST-04 받은 신청 검토 (Figma 802:13078)
@Composable
internal fun ReviewScreen(state: ProviderUiState, s: ProviderScreen.Review, c: DsColors, actions: ProviderReviewActions, onOpenChat: (String) -> Unit) {
    val r = state.requests.firstOrNull { it.id == s.requestId } ?: return Column(Modifier.fillMaxSize()) {
        DsTopBar("받은 신청 검토", { actions.back() }, headingTitle = true)
        Text("신청을 찾을 수 없어요", style = DsType.body, color = c.textSub, modifier = Modifier.padding(16.dp))
    }
    val displayStatus = r.displayStatus(state.today)
    val conflicts = conflictsOf(r, state.requests)
    val blockedBy = confirmedOverlap(r, state.requests)
    Column(Modifier.fillMaxSize()) {
        DsTopBar("받은 신청 검토", { actions.back() }, headingTitle = true) {
            val opening = state.chatOpening == r.id
            Row(Modifier.heightIn(min = 48.dp).clickable(enabled = !state.submitting && !opening, role = Role.Button) { onOpenChat(r.id) }.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                DsIcon(R.drawable.provider_ic_chat, tint = Ds.colors.pointText, size = 18.dp); Text(if (opening) "채팅 여는 중…" else "채팅", style = DsType.captionBold, color = c.pointText)
            }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Row(Modifier.padding(16.dp, 8.dp, 16.dp, 20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(52.dp).clip(CircleShape).background(c.surface), Alignment.Center) { Text(r.applicant.take(1), style = DsType.title, color = c.toastSub) }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("${r.applicant} · 창작자", style = DsType.heading, color = c.text)
                    Text(r.activity, style = DsType.caption, color = c.textSub)
                }
                when (displayStatus) {
                    RequestStatus.Pending -> when (r.negotiation) {
                        Negotiation.WaitingForApplicant -> DsBadge("상대 답변 대기 중", color = c.warning, background = c.pointTint)
                        Negotiation.WaitingForProvider -> DsBadge("가격 협의 중", color = c.pointText, background = c.pointTint)
                        Negotiation.OfferRejected -> DsBadge("제안 거절", color = c.warning, background = c.pointTint)
                        Negotiation.Unknown -> DsBadge("가격 협의 확인 중", color = c.warning, background = c.pointTint)
                        Negotiation.Settled -> DsBadge("신규 접수", color = c.pointText, background = c.pointTint)
                    }
                    RequestStatus.Approved -> DsBadge("예약 확정", color = c.pointText, background = c.pointTint)
                    RequestStatus.Closed -> DsBadge("자동 마감", color = c.textSub, background = c.surfaceRaised)
                    RequestStatus.Rejected -> DsBadge("거절", color = c.danger, background = c.surfaceRaised)
                    RequestStatus.Cancelled -> DsBadge("신청 취소", color = c.textSub, background = c.surfaceRaised)
                }
            }
            Column(Modifier.padding(16.dp, 0.dp, 16.dp, 24.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.surface).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                KV("공간", state.spaces.firstOrNull { it.id == r.spaceId }?.name.orEmpty(), c)
                KV("희망 기간", "${r.start.format(ymd)} ~ ${md.format(r.end)} (${r.end.toEpochDay() - r.start.toEpochDay() + 1}일)", c)
                r.activityType?.takeIf { it.isNotBlank() }?.let { code ->
                    val label = state.options?.activityTypes?.firstOrNull { it.code == code }?.label ?: code
                    KV("활동 종류", label, c)
                }
                r.headcount?.let { KV("예상 인원", "${it}명", c) }
                r.listDailyPrice?.let { KV("1일 이용료", "${won.format(it)}원", c) }
                r.listTotalPrice?.takeIf { it != r.agreedPrice }?.let { KV("정가 합계", "${won.format(it)}원", c) }
                r.createdAt?.take(10)?.takeIf { it.isNotBlank() }?.let { KV("신청일", it, c) }
                Box(Modifier.fillMaxWidth().height(1.dp).background(c.line))
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Text(if (r.negotiating) "현재 협의 금액" else "최종 합의 금액", style = DsType.captionBold, color = c.text)
                    Text("${won.format(r.agreedPrice)}원", style = DsType.price, color = c.text)
                }
            }
            Box(Modifier.fillMaxWidth().height(8.dp).background(c.surface))
            // Figma 707:3594 py-24 with a 24dp header; the 48dp "전체 보기" target adds 24dp, taken back from the top padding and the gap
            // (values tuned against the 360dp overlay in design-qa/compare).
            Column(Modifier.padding(16.dp, 17.dp, 16.dp, 24.dp)) {
                var expanded by rememberSaveable { mutableStateOf(false) }
                val plan = r.plan ?: state.reviewPlan
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("활동 계획서", style = DsType.heading, color = c.text, modifier = Modifier.weight(1f))
                    Row(Modifier.heightIn(min = 48.dp).clickable(role = Role.Button) { expanded = !expanded }, verticalAlignment = Alignment.CenterVertically) {
                        Text(if (expanded) "접기" else "전체 보기", style = DsType.captionMedium, color = c.textSub)
                        DsIcon(R.drawable.provider_ic_right, tint = Ds.colors.textSub, size = 14.dp)
                    }
                }
                Spacer(Modifier.height(8.dp))
                when {
                    plan != null && plan.isBlank() -> Text("작성된 활동 계획서가 없어요", style = DsType.caption, color = c.textSub)
                    plan != null -> Text(plan, style = DsType.labelRegular, color = c.text, maxLines = if (expanded) Int.MAX_VALUE else 3, overflow = TextOverflow.Ellipsis)
                    state.reviewPlanFailed -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("활동 계획서를 불러오지 못했어요", Modifier.weight(1f), style = DsType.caption, color = c.textSub)
                        DsCompactButton("다시 불러오기", actions.retryReviewPlan)
                    }
                    else -> Text("활동 계획서를 불러오고 있어요", style = DsType.caption, color = c.textSub)
                }
            }
            Box(Modifier.fillMaxWidth().height(8.dp).background(c.surface))
            if (r.offers.isNotEmpty()) {
                Column(Modifier.padding(16.dp, 24.dp, 16.dp, 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("가격 제안 내역", style = DsType.heading, color = c.text, modifier = Modifier.semantics { heading() })
                    OfferHistory(r.offers.historyRows(), c)
                }
                Box(Modifier.fillMaxWidth().height(8.dp).background(c.surface))
            }
            if (displayStatus == RequestStatus.Pending) {
                Column(Modifier.padding(16.dp, 24.dp, 16.dp, 28.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("승인 전 확인", style = DsType.heading, color = c.text)
                    when (r.negotiation) {
                        Negotiation.Settled -> Unit
                        Negotiation.WaitingForProvider -> OfferSection(state, c, actions.retryReviewPlan)
                        Negotiation.WaitingForApplicant -> {
                            Text("상대 답변 대기 중", style = DsType.labelBold, color = c.warning)
                            Text("보낸 제안에 신청자의 답을 기다리고 있어요. 답이 오면 승인할 수 있어요", style = DsType.caption, color = c.textSub)
                            state.sentOfferAmount?.let {
                                KV("보낸 제안 금액", "${won.format(it)}원", c)
                            }
                        }
                        Negotiation.OfferRejected -> {
                            Text("가격 제안이 거절됐어요", style = DsType.labelBold, color = c.warning)
                            Text("현재 금액(${won.format(r.agreedPrice)}원)으로 바로 승인하거나 다시 가격을 제안할 수 있어요", style = DsType.caption, color = c.textSub)
                        }
                        Negotiation.Unknown -> Text("가격 협의 상태를 확인하지 못해 승인할 수 없어요", style = DsType.labelBold, color = c.warning)
                    }
                    if (blockedBy != null) Text("${blockedBy.applicant} 님의 확정 예약(${blockedBy.period()})과 겹쳐 승인할 수 없어요", style = DsType.labelBold, color = c.danger)
                    else if (conflicts.isEmpty()) Text("겹치는 신청이 없어요", style = DsType.caption, color = c.success)
                    else Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.pointTint).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            DsIcon(R.drawable.provider_ic_alert, tint = Ds.colors.warning, size = 18.dp)
                            Text("승인하면 겹치는 신청 ${conflicts.size}건이 자동 마감돼요", style = DsType.labelBold, color = c.warning)
                        }
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.bg.copy(alpha = .7f))) {
                            conflicts.forEachIndexed { i, (o, overlap) ->
                                if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(c.line))
                                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text("${o.applicant} · 창작자", style = DsType.captionBold, color = c.text)
                                        Text(o.period(), style = DsType.caption, color = c.textSub)
                                    }
                                    DsBadge(overlap.label, color = c.warning, background = c.pointTint)
                                }
                            }
                        }
                        // CLOSED, not CANCELLED: the server closes these; whether and how applicants are told is not in this slice.
                        Text("일부만 겹쳐도 마감돼요. 신청자는 남은 날짜를 확인해 다시 신청할 수 있어요.", style = DsType.caption, color = c.warning)
                    }
                }
            } else {
                Column(Modifier.padding(16.dp, 24.dp, 16.dp, 28.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("처리 상태", style = DsType.heading, color = c.text)
                    val (statusText, statusColor) = when (displayStatus) {
                        RequestStatus.Approved -> "예약이 확정된 신청이에요" to c.success
                        RequestStatus.Closed -> {
                            val message = if (r.status == RequestStatus.Pending) "이용 시작일이 지나 자동 마감된 신청이에요"
                            else "다른 신청이 확정되어 자동 마감된 신청이에요"
                            message to c.textSub
                        }
                        RequestStatus.Rejected -> "거절한 신청이에요" to c.danger
                        RequestStatus.Cancelled -> "신청자가 취소한 신청이에요" to c.textSub
                        RequestStatus.Pending -> "" to c.textSub
                    }
                    Text(statusText, style = DsType.labelBold, color = statusColor)
                    r.statusReason?.takeIf { it.isNotBlank() }?.let { KV("사유", it, c) }
                    r.decidedAt?.take(10)?.takeIf { it.isNotBlank() }?.let { KV("처리일", it, c) }
                }
                Spacer(Modifier.navigationBarsPadding())
            }
        }
        if (displayStatus == RequestStatus.Pending) {
            val answering = r.negotiation == Negotiation.WaitingForProvider
            val canReoffer = !answering && r.negotiation != Negotiation.WaitingForApplicant && r.negotiation != Negotiation.Unknown &&
                (r.negotiation == Negotiation.OfferRejected || "PROVIDER" in r.offerableSides || "PROVIDER" in state.reviewOffer?.offerableSides.orEmpty()) &&
                state.reviewOffer?.listTotal != null
            Column(
                Modifier.fillMaxWidth().background(c.surfaceRaised).drawBehind { drawLine(c.line, Offset.Zero, Offset(size.width, 0f), 1.dp.toPx()) }
                    .navigationBarsPadding().padding(16.dp, 12.dp, 16.dp, 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (answering) {
                    val offer = state.offerToAnswer
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DsCompactButton("역제안", actions.askCounterOffer, Modifier.weight(1f).heightIn(min = 52.dp), enabled = !state.submitting && offer?.listTotal != null)
                        DsCompactButton(if (state.submitting) "처리 중…" else "제안 수락", actions.askAcceptOffer, Modifier.weight(1f).heightIn(min = 52.dp),
                            DsButtonStyle.Primary, enabled = !state.submitting && offer?.pendingAmount != null)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DsCompactButton("신청 거절", actions.askReject, Modifier.weight(1f), enabled = !state.submitting, destructive = true)
                        DsCompactButton("제안 거절", actions.askRejectOffer, Modifier.weight(1f), enabled = !state.submitting && offer != null)
                    }
                } else {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DsCompactButton("거절", actions.askReject, Modifier.width(if (canReoffer) 84.dp else 104.dp).heightIn(min = 52.dp), enabled = !state.submitting)
                        if (canReoffer) {
                            DsCompactButton("다시 제안", actions.askCounterOffer, Modifier.weight(1f).heightIn(min = 52.dp), enabled = !state.submitting)
                        }
                        DsCompactButton(if (state.submitting) "처리 중…" else "승인하기", actions.askApprove, Modifier.weight(1f).heightIn(min = 52.dp),
                            DsButtonStyle.Primary, enabled = !state.submitting && blockedBy == null && r.approvable)
                    }
                }
            }
        }
    }
    // Figma "HOST 신청 승인 확인"; M3 dialog supplies the scrim + tap-outside dismiss. Confirm buttons call the guarded VM actions directly.
    when (s.confirm) {
        ReviewConfirm.Approve -> AlertDialog(
            onDismissRequest = actions.cancelConfirm,
            title = { Text("이 신청을 승인할까요?") },
            text = { Text(if (conflicts.isEmpty()) "승인하면 예약이 확정돼요." else "겹치는 신청 ${conflicts.size}건은 자동 마감돼요.") },
            confirmButton = { TextButton(actions.confirmApprove) { Text("승인하기", color = c.pointText) } },
            dismissButton = { TextButton(actions.cancelConfirm) { Text("취소", color = c.text) } },
        )
        ReviewConfirm.Reject -> AlertDialog(
            onDismissRequest = actions.cancelConfirm,
            title = { Text("이 신청을 거절할까요?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("거절하면 되돌릴 수 없어요. 사유는 신청자도 볼 수 있어요.")
                    // Server requires a reason (1..500 chars); the VM refuses growth past the limit and validates on confirm.
                    DsTextField("거절 사유", state.rejectReason, actions.editRejectReason, enabled = !state.submitting,
                        error = state.rejectError, helper = "${state.rejectReason.trim().length} / $MAX_REJECT_REASON")
                }
            },
            confirmButton = { TextButton(actions.confirmReject, enabled = !state.submitting) { Text("거절하기", color = c.danger) } },
            dismissButton = { TextButton(actions.cancelConfirm) { Text("취소", color = c.text) } },
        )
        ReviewConfirm.AcceptOffer -> state.offerToAnswer?.pendingAmount?.let { pending ->
            AlertDialog(
                onDismissRequest = actions.cancelConfirm,
                title = { Text("${won.format(pending)}원으로 합의할까요?") },
                text = { Text("합의해도 예약은 아직 확정되지 않아요. 합의 후 승인해 주세요.") },
                confirmButton = { TextButton(actions.confirmAcceptOffer, enabled = !state.submitting) { Text("제안 수락", color = c.pointText) } },
                dismissButton = { TextButton(actions.cancelConfirm) { Text("취소", color = c.text) } },
            )
        }
        ReviewConfirm.RejectOffer -> AlertDialog(
            onDismissRequest = actions.cancelConfirm,
            title = { Text("가격 제안을 거절할까요?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("제안을 거절해도 신청은 검토 중으로 남고, 양쪽 모두 다시 제안할 수 있어요.")
                    DsTextField("거절 사유 (선택)", state.offerRejectMessage, actions.editOfferRejectMessage, enabled = !state.submitting,
                        error = state.offerRejectMessageError, helper = "${state.offerRejectMessage.trim().length} / $MAX_OFFER_MESSAGE")
                }
            },
            confirmButton = { TextButton(actions.confirmRejectOffer, enabled = !state.submitting) { Text("제안 거절", color = c.danger) } },
            dismissButton = { TextButton(actions.cancelConfirm) { Text("취소", color = c.text) } },
        )
        ReviewConfirm.CounterOffer -> AlertDialog(
            onDismissRequest = actions.cancelConfirm,
            title = { Text("역제안을 보낼까요?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    DsTextField("제안 금액 (기간 합계)", state.offerAmount, actions.editOfferAmount, enabled = !state.submitting, error = state.offerError,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), visualTransformation = NumberUnitTransformation("원", grouped = true),
                        helper = state.offerToAnswer?.listTotal?.let { "정가 합계 ${won.format(it)}원 이하" })
                    DsTextField("한마디 (선택)", state.offerMessage, actions.editOfferMessage, enabled = !state.submitting, error = state.offerMessageError,
                        helper = "${state.offerMessage.trim().length} / $MAX_OFFER_MESSAGE")
                }
            },
            confirmButton = { TextButton(actions.confirmCounterOffer, enabled = !state.submitting) { Text("보내기", color = c.pointText) } },
            dismissButton = { TextButton(actions.cancelConfirm) { Text("취소", color = c.text) } },
        )
        null -> Unit
    }
}

/** It is the provider's turn; the 역제안/제안 수락 buttons are in the bottom bar. Layout is provisional: no Figma node was checked for it. */
@Composable
private fun OfferSection(state: ProviderUiState, c: DsColors, onRetry: () -> Unit) {
    val pending = state.offerToAnswer?.pendingAmount
    Text("신청자가 가격을 제안했어요. 합의해야 승인할 수 있어요", style = DsType.labelBold, color = c.warning)
    when {
        pending != null -> KV("제안 금액", "${won.format(pending)}원", c)
        state.reviewPlanFailed -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("제안 금액을 불러오지 못했어요", Modifier.weight(1f), style = DsType.caption, color = c.textSub)
            DsCompactButton("다시 불러오기", onRetry)
        }
        else -> Text("제안 금액을 불러오고 있어요", style = DsType.caption, color = c.textSub)
    }
}

/** Oldest first. The provider's own offers are tinted, the applicant's are grey, like the creator's history. */
@Composable
private fun OfferHistory(rows: List<OfferRow>, c: DsColors) = Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    rows.forEach { r ->
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (r.fromProvider == true) c.pointTint else c.surface)
            .padding(14.dp, 12.dp).semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(r.who, style = DsType.captionBold, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (r.accepted) Text("합의", style = DsType.captionBold, color = c.pointText)
                if (r.rejected) Text("거절", style = DsType.captionBold, color = c.danger)
                Text(r.at, Modifier.weight(1f), style = DsType.caption, color = c.textSub, maxLines = 1)
                Text(r.amount, style = DsType.bodyBold, color = c.text)
            }
            if (r.message.isNotBlank()) Text(r.message, style = DsType.caption, color = c.textSub)
            if (r.rejectionMessage.isNotBlank()) Text("거절 사유: ${r.rejectionMessage}", style = DsType.caption, color = c.danger)
        }
    }
}

@Composable
private fun KV(k: String, v: String, c: DsColors) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
    Text(k, style = DsType.caption, color = c.textSub)
    Text(v, style = DsType.captionMedium, color = c.text, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
}
// endregion

@LightDarkPreview
@Composable
private fun RequestsScreenPreview() = PreviewTheme {
    RequestsScreen(
        ProviderUiState(loading = false), ProviderScreen.Requests(), Ds.colors,
        ProviderRequestsActions(
            back = { },
            showAllSpaceRequests = { },
            selectRequestTab = { },
            openReview = { },
            load = { },
            retryRequests = { },
        ),
        isRoot = true,
    )
}

@LightDarkPreview
@Composable
private fun OfferSectionPreview() = PreviewTheme {
    Column {
        OfferSection(ProviderUiState(reviewPlanFailed = true), Ds.colors, onRetry = {})
    }
}
