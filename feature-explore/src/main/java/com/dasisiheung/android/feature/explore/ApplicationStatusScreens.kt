package com.dasisiheung.android.feature.explore

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dasisiheung.android.core.data.LoadState
import com.dasisiheung.android.core.data.explore.Application
import com.dasisiheung.android.core.data.explore.ApplicationStatus
import com.dasisiheung.android.core.data.explore.NegotiationStatus
import com.dasisiheung.android.core.ui.Ds
import com.dasisiheung.android.core.ui.DsBadge
import com.dasisiheung.android.core.ui.DsButton
import com.dasisiheung.android.core.ui.DsButtonStyle
import com.dasisiheung.android.core.ui.DsDialog
import com.dasisiheung.android.core.ui.DsDivider
import com.dasisiheung.android.core.ui.DsIcon
import com.dasisiheung.android.core.ui.DsInputField
import com.dasisiheung.android.core.ui.DsOfferHistory
import com.dasisiheung.android.core.ui.DsOfferRow
import com.dasisiheung.android.core.ui.DsToastHost
import com.dasisiheung.android.core.ui.DsToastTone
import com.dasisiheung.android.core.ui.rememberDsToastState
import com.dasisiheung.android.core.ui.DsRadius
import com.dasisiheung.android.core.ui.DsSkeleton
import com.dasisiheung.android.core.ui.DsSkeletonShape
import com.dasisiheung.android.core.ui.DsErrorState
import com.dasisiheung.android.core.ui.DsStatusScreen
import com.dasisiheung.android.core.ui.DsStatusTone
import com.dasisiheung.android.core.ui.DsSubScreen
import com.dasisiheung.android.core.ui.DsSubmittingOverlay
import com.dasisiheung.android.core.ui.DsType
import com.dasisiheung.android.core.ui.LightDarkPreview
import com.dasisiheung.android.core.ui.PreviewTheme
import com.dasisiheung.android.core.ui.dsClickable
import com.dasisiheung.android.core.ui.dsLoadingSemantics
import com.dasisiheung.android.core.ui.R as UiR
import java.time.LocalDate

/*
 * USR-05 신청 상세. 신청 상태마다 Figma 화면이 하나씩 있다.
 * - 검토 중: USR-05 접수 상태(+ USR-05 신청 취소 확인)
 * - 예약 확정: APP 예약 확정(+ CANCEL 예약 취소 확인, CANCEL 취소 협의 필요)
 * - 거절: APP 신청 거절 · 이용 완료: APP 이용 완료 · 자동 마감: USR-05 자동 마감
 * 취소가 끝나면 결과 화면(CANCEL 신청 취소 완료 / 예약 취소 완료)으로 간다. 화면 문구는 '신청'으로 통일한다.
 */

/** 신청 상세 밖으로 나가는 길. 내 활동(05)·02 공통 화면은 호스트가 연결한다. */
data class ApplicationStatusActions(
    val onBack: () -> Unit,
    val onChat: (conversationId: String) -> Unit,
    /** 전후 사진 기록(02 공통 COM-04). */
    val onPhotoRecord: (Application) -> Unit,
    /** 후기 쓰기(05 내 활동). */
    val onWriteReview: (Application) -> Unit,
    /** 내 신청 내역(05 내 활동). */
    val onApplications: () -> Unit,
    /** 거절 '다른 공간 찾기': 공간 탐색 목록. */
    val onBrowseSpaces: () -> Unit,
    /** 다시 신청(다른 날짜로 신청 · 남은 날짜로 다시 신청). */
    val onReapply: (spaceId: String) -> Unit,
    /** 남은 날짜 보기: 공간 상세 일정. */
    val onSpace: (spaceId: String) -> Unit,
    /** 취소가 끝났을 때 결과 화면. */
    val onCanceled: (DoneKind) -> Unit,
)

@Composable
fun ApplicationStatusScreen(actions: ApplicationStatusActions, viewModel: ApplicationStatusViewModel = hiltViewModel()) {
    val app by viewModel.app.collectAsStateWithLifecycle()
    val dialog by viewModel.dialog.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val messageIsError by viewModel.messageIsError.collectAsStateWithLifecycle()
    ApplicationStatusContent(
        app = app,
        dialog = dialog,
        busy = busy,
        actions = actions,
        onDialog = viewModel::showDialog,
        onConfirmCancelApplication = { viewModel.cancelApplication { actions.onCanceled(DoneKind.ApplicationCanceled) } },
        onConfirmCancelReservation = { viewModel.cancelReservation { actions.onCanceled(DoneKind.ReservationCanceled) } },
        onAcceptOffer = viewModel::acceptOffer,
        onRejectOffer = viewModel::rejectOffer,
        onCounterOffer = viewModel::counterOffer,
        message = message,
        messageIsError = messageIsError,
        onMessageShown = viewModel::consumeMessage,
        onRetry = viewModel::retry,
    )
}

@Composable
internal fun ApplicationStatusContent(
    app: LoadState<Application>,
    dialog: StatusDialog?,
    busy: Boolean,
    actions: ApplicationStatusActions,
    onDialog: (StatusDialog?) -> Unit,
    onConfirmCancelApplication: () -> Unit,
    onConfirmCancelReservation: () -> Unit,
    onAcceptOffer: () -> Unit = {},
    onRejectOffer: (note: String) -> Unit = {},
    onCounterOffer: (amount: Int, note: String) -> Unit = { _, _ -> },
    message: String? = null,
    messageIsError: Boolean = false,
    onMessageShown: () -> Unit = {},
    onRetry: (() -> Unit)? = null,
) {
    val a = (app as? LoadState.Loaded)?.data
    val toast = rememberDsToastState()
    var rejectNote by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(dialog) { if (dialog != StatusDialog.RejectOffer) rejectNote = "" }
    LaunchedEffect(message) { message?.let { toast.show(it, if (messageIsError) DsToastTone.Error else DsToastTone.Success); onMessageShown() } }
    Box(Modifier.fillMaxSize()) {
        when {
            a == null -> DsSubScreen(title = "신청 상세", onBack = actions.onBack, scroll = false) {
                when (app) {
                    LoadState.Failed -> DsErrorState(
                        title = "신청 내역을 불러오지 못했어요",
                        message = "연결 상태를 확인하고 다시 시도해 주세요.",
                        modifier = Modifier.weight(1f),
                        onRetry = onRetry,
                    )
                    LoadState.Skeleton -> StatusSkeleton()
                    else -> Unit
                }
            }
            a.status == ApplicationStatus.REVIEWING -> ReviewingBody(
                a, actions, onCancel = { onDialog(StatusDialog.CancelApplication) },
                onAccept = { onDialog(StatusDialog.AcceptOffer) },
                onRejectOffer = { onDialog(StatusDialog.RejectOffer) },
                onCounter = { onDialog(StatusDialog.CounterOffer) },
            )
            a.status == ApplicationStatus.CONFIRMED -> ConfirmedBody(a, actions, onCancel = { onDialog(StatusDialog.CancelReservation) })
            a.status == ApplicationStatus.REJECTED -> RejectedBody(a, actions)
            a.status == ApplicationStatus.COMPLETED -> CompletedBody(a, actions)
            a.status == ApplicationStatus.AUTO_CLOSED -> AutoClosedBody(a, actions)
            else -> CanceledBody(a, actions)
        }
        DsToastHost(toast, bottomPadding = 96.dp)
        DsSubmittingOverlay(busy)
    }

    when (dialog) {
        // 제공자의 가격 제안 수락: 합의 금액이 되므로 확인을 한 번 거친다.
        StatusDialog.AcceptOffer -> DsDialog(
            title = "제안을 수락할까요?",
            message = "제공자가 보낸 ${formatWon(a?.proposedPrice ?: 0)}(${a?.days ?: 0}일 전체)이 합의 금액이 돼요.",
            confirmLabel = "수락", onConfirm = { onDialog(null); onAcceptOffer() },
            onDismiss = { onDialog(null) }, dismissLabel = "닫기",
        )
        // 제공자의 가격 제안 거절: 신청은 검토 중으로 남고 양쪽 모두 다시 제안할 수 있다.
        StatusDialog.RejectOffer -> DsDialog(
            title = "가격 제안을 거절할까요?",
            message = "제안 금액(${formatWon(a?.proposedPrice ?: 0)})은 반영되지 않고 신청은 검토 중으로 남아요. 다시 가격을 제안할 수 있어요.",
            confirmLabel = "제안 거절",
            destructive = true,
            onConfirm = {
                val note = rejectNote
                rejectNote = ""
                onDialog(null)
                onRejectOffer(note)
            },
            onDismiss = { rejectNote = ""; onDialog(null) },
            dismissLabel = "닫기",
        ) {
            DsInputField(
                value = rejectNote,
                onValueChange = { if (it.length <= 300) rejectNote = it },
                label = "거절 사유 (선택)",
                placeholder = "예: 예산 범위와 조금 차이가 있어요",
                singleLine = false,
                minHeight = 76.dp,
                helper = "${rejectNote.trim().length} / 300",
            )
        }
        // 역제안: 가격 제안 시트를 대화방과 같이 쓴다.
        StatusDialog.CounterOffer -> ProposalSheet(
            initialPrice = a?.proposedPrice, application = a,
            onDismiss = { onDialog(null) },
            onSend = { price, note -> onDialog(null); onCounterOffer(price, note) },
        )
        // USR-05 신청 취소 확인: '신청 취소하기'는 반드시 이 확인창을 거친다(Figma 구현 메모).
        StatusDialog.CancelApplication -> DsDialog(
            title = "신청을 취소할까요?",
            message = "취소하면 되돌릴 수 없어요. 같은 날짜에 다시 신청하려면 신청서를 처음부터 작성해야 해요.",
            confirmLabel = "신청 취소", onConfirm = onConfirmCancelApplication,
            onDismiss = { onDialog(null) }, dismissLabel = "닫기", destructive = true,
        )
        // CANCEL 예약 취소 확인: 정의서 이용 3일 전까지 무료 취소.
        StatusDialog.CancelReservation -> DsDialog(
            title = "예약을 취소할까요?",
            message = "이용일 3일 전까지는 무료로 취소돼요. 지금 취소하면 무료예요.",
            confirmLabel = "예약 취소", onConfirm = onConfirmCancelReservation,
            onDismiss = { onDialog(null) }, dismissLabel = "닫기", destructive = true,
        )
        // CANCEL 취소 협의 필요: 3일 전이 지났으면 바로 취소하지 않고 대화로 보낸다.
        StatusDialog.NeedsNegotiation -> DsDialog(
            title = "제공자와 협의가 필요해요",
            message = "이용일 3일 전이 지나서 바로 취소할 수 없어요. 대화로 취소 조건을 맞춰 주세요.",
            confirmLabel = "제공자와 대화",
            onConfirm = { onDialog(null); a?.let { actions.onChat(it.conversationId) } },
            onDismiss = { onDialog(null) }, dismissLabel = "닫기",
        )
        null -> Unit
    }
}

// ── 검토 중(USR-05 접수 상태) ────────────────────────────────

@Composable
private fun ReviewingBody(
    a: Application, actions: ApplicationStatusActions, onCancel: () -> Unit,
    onAccept: () -> Unit = {}, onRejectOffer: () -> Unit = {}, onCounter: () -> Unit = {},
) {
    val c = Ds.colors
    DsSubScreen(
        title = "신청 상세",
        onBack = actions.onBack,
        bottomBar = {
            // 제공자가 가격을 제안했으면 수락·다시 제안·거절이 먼저, 채팅은 보조로 둔다.
            when {
                a.awaitingMyAnswer -> {
                    DsButton("제안 수락하기", onAccept)
                    DsButton("다시 제안하기", onCounter, style = DsButtonStyle.Secondary)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        TextLinkButton("제안 거절하기", c.danger, onRejectOffer)
                        TextLinkButton("채팅으로 협의하기", c.point, { actions.onChat(a.conversationId) })
                    }
                }
                a.canCounterOffer -> {
                    DsButton("다시 제안하기", onCounter)
                    DsButton("채팅으로 가격 협의", { actions.onChat(a.conversationId) }, style = DsButtonStyle.Secondary)
                }
                else -> IconPrimaryButton(UiR.drawable.ic_chat_18, "채팅으로 가격 협의") { actions.onChat(a.conversationId) }
            }
            TextLinkButton("신청 취소하기", c.textSub, onCancel, Modifier.align(Alignment.CenterHorizontally))
        },
    ) {
        Spacer(Modifier.height(8.dp))
        StatusBadge(
            when (a.negotiation) {
                NegotiationStatus.WAITING_APPLICANT -> "가격 제안 도착 · 답변 필요"
                NegotiationStatus.WAITING_PROVIDER -> "제안 전달 · 제공자 답변 대기"
                NegotiationStatus.OFFER_REJECTED -> "가격 제안 거절 · 재제안 가능"
                NegotiationStatus.AGREED -> "가격 합의 완료 · 승인 대기"
                NegotiationStatus.NONE -> "신청 완료 · 검토 중"
            },
            BadgeTone.Point,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            when (a.negotiation) {
                NegotiationStatus.WAITING_APPLICANT -> "제공자가 가격을\n제안했어요"
                NegotiationStatus.WAITING_PROVIDER -> "제공자의 답변을\n기다리고 있어요"
                NegotiationStatus.OFFER_REJECTED -> "가격 제안이 거절되어\n다시 협의할 수 있어요"
                NegotiationStatus.AGREED -> "합의한 금액으로\n승인을 기다리고 있어요"
                NegotiationStatus.NONE -> "제공자가 신청서를\n검토하고 있어요"
            },
            style = DsType.display, color = c.text, modifier = Modifier.semantics { heading() },
        )
        Spacer(Modifier.height(10.dp))
        Text("${a.appliedAt} 신청 · 신청 번호 ${a.number}", style = DsType.caption, color = c.textSub)
        Spacer(Modifier.height(24.dp))
        ProgressSteps(current = 1)
        Spacer(Modifier.height(24.dp))
        // booking-summary: 테두리 카드(사진 48 + 공간 이름 · 희망 기간 · 희망 제안가).
        val shape = RoundedCornerShape(16.dp)
        Column(
            Modifier.fillMaxWidth().clip(shape).border(1.dp, c.line, shape).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SpacePhoto(a.thumbnailUrl, Modifier.size(48.dp), corner = 12.dp)
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(a.spaceName, style = DsType.labelBold, color = c.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(a.activitySummary, style = DsType.caption, color = c.textSub)
                }
            }
            DsDivider()
            Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
                Text("희망 기간", style = DsType.caption, color = c.textSub, modifier = Modifier.weight(1f))
                Text(formatApplyRange(a.start, a.end), style = DsType.captionStrong, color = c.text)
            }
            Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
                val priceLabel = when {
                    a.awaitingMyAnswer -> "제공자 제안가"
                    a.negotiation == NegotiationStatus.OFFER_REJECTED -> "현재 신청 금액"
                    a.negotiation == NegotiationStatus.AGREED -> "합의 금액"
                    else -> "희망 제안가"
                }
                Text(priceLabel, style = DsType.caption, color = c.textSub, modifier = Modifier.weight(1f))
                Text(formatWon(a.proposedPrice), style = DsType.bodyBold, color = c.text)
            }
        }
        // 가격 제안 내역(누가·얼마를·언제). 제공자 화면과 같은 공통 컴포넌트.
        if (a.offers.isNotEmpty()) {
            Spacer(Modifier.height(20.dp))
            Text("가격 제안 내역", style = DsType.heading, color = c.text, modifier = Modifier.semantics { heading() })
            Spacer(Modifier.height(10.dp))
            DsOfferHistory(
                a.offers.map {
                    DsOfferRow(
                        fromMe = it.fromMe,
                        who = if (it.fromMe) "내 제안" else it.proposerName.ifBlank { "제공자" },
                        amount = formatWon(it.amount),
                        message = it.message,
                        at = it.at,
                        accepted = it.accepted,
                        rejected = it.rejected,
                        rejectionMessage = it.rejectionMessage,
                    )
                },
            )
        }
        Spacer(Modifier.height(12.dp))
        InfoNote("전후 사진 등록은 승인 후, 후기 작성은 이용이 끝나면 열려요.")
        Spacer(Modifier.height(24.dp))
    }
}

/** 신청 → 검토·협의 → 예약 확정 → 이용 완료 단계 표시. [current]까지 지난 단계는 주황 체크, 지금 단계는 주황 테두리. */
@Composable
private fun ProgressSteps(current: Int) {
    val c = Ds.colors
    val labels = listOf("신청", "검토·협의", "예약 확정", "이용 완료")
    Row(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {
            contentDescription = "진행 단계 ${labels.size}단계 중 ${current + 1}단계, ${labels[current]}"
        },
    ) {
        labels.forEachIndexed { i, label ->
            if (i > 0) {
                Box(Modifier.weight(1f).padding(top = 13.dp).height(2.dp).background(if (i <= current) c.point else c.line))
            }
            Column(Modifier.width(60.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                when {
                    i < current -> Box(Modifier.size(28.dp).clip(CircleShape).background(c.point), contentAlignment = Alignment.Center) {
                        DsIcon(UiR.drawable.ic_check, tint = c.onPoint, size = 16.dp)
                    }
                    i == current -> Box(Modifier.size(28.dp).clip(CircleShape).border(2.dp, c.point, CircleShape), contentAlignment = Alignment.Center) {
                        Box(Modifier.size(10.dp).clip(CircleShape).background(c.point))
                    }
                    else -> Box(Modifier.size(28.dp).clip(CircleShape).background(c.surface), contentAlignment = Alignment.Center) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(c.lineStrong))
                    }
                }
                Text(
                    label,
                    style = if (i <= current) DsType.captionBold else DsType.captionStrong,
                    color = if (i <= current) c.text else c.textSub,
                    maxLines = 1,
                )
            }
        }
    }
}

// ── 예약 확정(APP 예약 확정) ─────────────────────────────────

@Composable
private fun ConfirmedBody(a: Application, actions: ApplicationStatusActions, onCancel: () -> Unit) {
    DsSubScreen(
        title = "신청 상세",
        onBack = actions.onBack,
        bottomBar = { TextLinkButton("예약 취소하기", Ds.colors.danger, onCancel, Modifier.fillMaxWidth().height(52.dp), large = true) },
    ) {
        StatusHeader("예약 확정", Ds.colors.text, "예약이 확정됐어요", "제공자가 신청을 승인했어요. 확정 일정과 이용 안내를 확인해 주세요.")
        SummaryCard {
            SummaryRow("공간", a.spaceName)
            SummaryRow("확정 일정", formatConfirmedRange(a.start, a.end))
            SummaryRow("최종 합의 금액", formatWon(a.finalPrice ?: a.proposedPrice), strong = true)
        }
        Spacer(Modifier.height(16.dp))
        ActionRow(UiR.drawable.ic_camera, "전후 사진 기록", "이용 전 사진을 올려 주세요") { actions.onPhotoRecord(a) }
        ActionRow(UiR.drawable.ic_chat, "제공자와 대화") { actions.onChat(a.conversationId) }
        ActionRow(UiR.drawable.ic_check, "이용 완료 상태 보기", onClick = actions.onApplications)
        Spacer(Modifier.height(24.dp))
    }
}

// ── 거절(APP 신청 거절) ──────────────────────────────────────

@Composable
private fun RejectedBody(a: Application, actions: ApplicationStatusActions) {
    val c = Ds.colors
    DsSubScreen(
        title = "신청 상세",
        onBack = actions.onBack,
        bottomBar = {
            DsButton("다른 공간 찾기", actions.onBrowseSpaces)
            DsButton("다른 날짜로 신청", { actions.onReapply(a.spaceId) }, style = DsButtonStyle.Ghost)
        },
    ) {
        StatusHeader("승인되지 않음", c.danger, "신청이 승인되지 않았어요", null)
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(DsRadius.card)).background(c.surface).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text("제공자가 남긴 사유", style = DsType.captionStrong, color = c.textSub)
            Text(a.rejectReason ?: "제공자가 사유를 남기지 않았어요.", style = DsType.body, color = c.text)
        }
        Spacer(Modifier.height(16.dp))
        SummaryCard(outlined = true) {
            SummaryRow("공간", a.spaceName)
            SummaryRow("신청 기간", formatShortRange(a.start, a.end))
        }
        Spacer(Modifier.height(24.dp))
    }
}

// ── 이용 완료(APP 이용 완료) ─────────────────────────────────

@Composable
private fun CompletedBody(a: Application, actions: ApplicationStatusActions) {
    DsSubScreen(
        title = "신청 상세",
        onBack = actions.onBack,
        bottomBar = { DsButton("후기 쓰기", { actions.onWriteReview(a) }) },
    ) {
        StatusHeader("이용 완료", Ds.colors.textSub, "공간 이용을 마쳤어요", "다음 창작자를 위해 후기를 남겨 주세요. 14일 안에 쓸 수 있어요.")
        SummaryCard {
            SummaryRow("이용 공간", a.spaceName)
            SummaryRow("이용 기간", formatConfirmedRange(a.start, a.end))
        }
        Spacer(Modifier.height(16.dp))
        ActionRow(UiR.drawable.ic_camera, "전후 사진 확인") { actions.onPhotoRecord(a) }
        ActionRow(UiR.drawable.ic_check, "신청 내역 보기", onClick = actions.onApplications)
        Spacer(Modifier.height(24.dp))
    }
}

// ── 자동 마감(USR-05 자동 마감) ──────────────────────────────

@Composable
private fun AutoClosedBody(a: Application, actions: ApplicationStatusActions) {
    val overlap = overlapRange(a)
    DsSubScreen(
        title = "신청 상세",
        onBack = actions.onBack,
        bottomBar = {
            DsButton("남은 날짜로 다시 신청", { actions.onReapply(a.spaceId) }, enabled = a.remainingDates.isNotEmpty())
            DsButton("남은 날짜 보기", { actions.onSpace(a.spaceId) }, style = DsButtonStyle.Ghost)
        },
    ) {
        StatusHeader(
            "자동 취소", Ds.colors.danger, "다른 신청이 먼저 확정됐어요",
            "겹치는 기간${overlap?.let { "($it)" }.orEmpty()}에 다른 신청이 승인돼 이 신청은 자동으로 취소됐어요.",
        )
        SummaryCard {
            SummaryRow("신청 번호", a.number)
            SummaryRow("공간", a.spaceName)
            SummaryRow("희망 기간", formatShortRange(a.start, a.end))
            SummaryRow(
                "남은 날짜",
                if (a.remainingDates.isEmpty()) "남은 날짜 없음" else "${formatRemaining(a.remainingDates)} 예약 가능",
                strong = true,
            )
        }
        Spacer(Modifier.height(16.dp))
        TimelineStep("신청 완료", a.appliedAt, done = true, last = false)
        TimelineStep("다른 신청이 예약 확정됨", "${a.conflictAt.orEmpty()} · 같은 기간 겹침", done = true, last = false)
        TimelineStep(
            "자동 취소",
            if (a.remainingDates.isEmpty()) "다른 날짜로 다시 신청할 수 있어요" else "남은 날짜로 다시 신청할 수 있어요",
            done = false, last = true,
        )
        Spacer(Modifier.height(24.dp))
    }
}

/** 희망 기간 중 남은 날짜를 뺀 겹친 기간: '11.02 ~ 11.03'. 겹친 날이 없으면 null. */
internal fun overlapRange(a: Application): String? {
    val days = generateSequence(a.start) { it.plusDays(1) }.takeWhile { !it.isAfter(a.end) }
        .filter { it !in a.remainingDates }.toList()
    if (days.isEmpty()) return null
    fun LocalDate.md() = "%02d.%02d".format(monthValue, dayOfMonth)
    return if (days.size == 1) days.first().md() else "${days.first().md()} ~ ${days.last().md()}"
}

/** 세로 진행선 한 단계: 점(주황 체크 또는 빨강 ×) + 선 + 제목·설명. */
@Composable
private fun TimelineStep(title: String, caption: String, done: Boolean, last: Boolean) {
    val c = Ds.colors
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(20.dp).clip(CircleShape).background(if (done) c.point else c.danger), contentAlignment = Alignment.Center) {
                DsIcon(if (done) UiR.drawable.ic_check else UiR.drawable.ic_close, tint = if (done) c.onPoint else c.onDanger, size = 12.dp)
            }
            if (!last) Box(Modifier.width(2.dp).weight(1f).background(c.point))
        }
        Column(Modifier.weight(1f).padding(bottom = 18.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = DsType.bodyStrong, color = if (done) c.text else c.danger)
            Text(caption, style = DsType.caption, color = c.textSub)
        }
    }
}

// ── 취소됨(상세에서 다시 열었을 때) ──────────────────────────

@Composable
private fun CanceledBody(a: Application, actions: ApplicationStatusActions) {
    DsSubScreen(
        title = "신청 상세",
        onBack = actions.onBack,
        bottomBar = { DsButton("다른 공간 찾기", actions.onBrowseSpaces) },
    ) {
        StatusHeader("취소됨", Ds.colors.textSub, "취소한 신청이에요", "같은 공간에 다시 신청하려면 신청서를 처음부터 작성해 주세요.")
        SummaryCard {
            SummaryRow("신청 번호", a.number)
            SummaryRow("공간", a.spaceName)
            SummaryRow("희망 기간", formatShortRange(a.start, a.end))
        }
        Spacer(Modifier.height(24.dp))
    }
}

// ── 공통 조각 ───────────────────────────────────────────────

/** 상태 배지(v3/Badge) + 제목(v3/Display) + 설명. */
@Composable
private fun StatusHeader(badge: String, badgeColor: Color, title: String, message: String?) {
    val c = Ds.colors
    Spacer(Modifier.height(16.dp))
    DsBadge(badge, color = badgeColor)
    Spacer(Modifier.height(16.dp))
    Text(title, style = DsType.display, color = c.text, modifier = Modifier.semantics { heading() })
    if (message != null) {
        Spacer(Modifier.height(8.dp))
        Text(message, style = DsType.body, color = c.textSub)
    }
    Spacer(Modifier.height(16.dp))
}

/** 요약 표(summary). 기본은 회색 면, [outlined]면 흰 바탕 + 테두리(APP 신청 거절). */
@Composable
private fun SummaryCard(outlined: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val c = Ds.colors
    val shape = RoundedCornerShape(DsRadius.card)
    Column(
        Modifier.fillMaxWidth().clip(shape)
            .then(if (outlined) Modifier.background(c.bg).border(1.dp, c.line, shape) else Modifier.background(c.surface))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        content = content,
    )
}

/** 요약 표 한 줄: 라벨 84 + 오른쪽 정렬 값. [strong]은 금액·남은 날짜(v3/Heading). */
@Composable
private fun SummaryRow(label: String, value: String, strong: Boolean = false) {
    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, style = DsType.caption, color = Ds.colors.textSub, modifier = Modifier.width(84.dp).padding(top = 3.dp))
        Text(
            value, style = if (strong) DsType.heading else DsType.bodyStrong, color = Ds.colors.text,
            textAlign = TextAlign.End, modifier = Modifier.weight(1f),
        )
    }
}

/** 이동 행: 회색 아이콘 상자 40 + 제목(+설명) + ›. 최소 높이 56, 아래 구분선. */
@Composable
private fun ActionRow(@DrawableRes icon: Int, title: String, subtitle: String? = null, onClick: () -> Unit) {
    val c = Ds.colors
    Column(Modifier.fillMaxWidth().dsClickable(onClick = onClick)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(DsRadius.sm)).background(c.surface), contentAlignment = Alignment.Center) {
                DsIcon(icon, tint = c.text, size = 20.dp)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = DsType.bodyStrong, color = c.text)
                if (subtitle != null) Text(subtitle, style = DsType.caption, color = c.textSub)
            }
            DsIcon(UiR.drawable.ic_chevron_right, tint = c.textSub, size = 20.dp)
        }
        DsDivider()
    }
}

/** 아이콘이 붙은 주황 버튼(채팅으로 가격 협의). v3/Button과 같은 크기, 라벨 v3/Body Bold. */
@Composable
private fun IconPrimaryButton(@DrawableRes icon: Int, label: String, onClick: () -> Unit) {
    val c = Ds.colors
    Row(
        Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(DsRadius.sm)).background(c.point).dsClickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
    ) {
        DsIcon(icon, tint = c.onPoint, size = 18.dp)
        Text(label, style = DsType.bodyBold, color = c.onPoint)
    }
}

/** 글자만 있는 버튼(신청 취소하기 · 예약 취소하기). 터치 영역 48 이상. */
@Composable
private fun TextLinkButton(label: String, color: Color, onClick: () -> Unit, modifier: Modifier = Modifier, large: Boolean = false) {
    Box(
        modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(DsRadius.sm)).dsClickable(onClick = onClick).padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = if (large) DsType.heading else DsType.captionStrong, color = color)
    }
}

@Composable
private fun ColumnScope.StatusSkeleton() {
    Column(Modifier.fillMaxWidth().padding(top = 16.dp).dsLoadingSemantics(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        DsSkeleton(Modifier.width(80.dp).height(20.dp))
        DsSkeleton(Modifier.width(220.dp).height(28.dp))
        DsSkeleton(Modifier.width(260.dp).height(14.dp))
        DsSkeleton(Modifier.fillMaxWidth().height(140.dp), DsSkeletonShape.Box)
        DsSkeleton(Modifier.fillMaxWidth().height(48.dp), DsSkeletonShape.Box)
    }
}

// ── 결과 화면(CHAT 가격 합의 반영 · CANCEL 신청/예약 취소 완료) ─────────

/**
 * 결과 화면. [summary]는 가격 합의 때 '85,000원 · 빔 프로젝터 포함 조건' 같은 앞 문장이다.
 * [onPrimary]: 가격 합의 → 신청 상세 보기, 취소 → 내 신청 내역으로. [onSecondary]: 대화로 돌아가기(가격 합의만).
 */
@Composable
fun ExploreDoneScreen(kind: DoneKind, summary: String, onBack: () -> Unit, onPrimary: () -> Unit, onSecondary: () -> Unit) {
    when (kind) {
        DoneKind.PriceAgreed -> DsStatusScreen(
            topTitle = "가격 협의", icon = UiR.drawable.ic_check, tone = DsStatusTone.Positive,
            title = "합의 금액을 반영했어요",
            message = "${summary.ifBlank { "합의한 금액" }}으로\n신청서를 고쳤어요. 제공자가 승인하면 확정돼요.",
            primaryLabel = "신청 상세 보기", onPrimary = onPrimary, onBack = onBack,
            secondaryLabel = "대화로 돌아가기", onSecondary = onSecondary,
        )
        DoneKind.ApplicationCanceled -> DsStatusScreen(
            topTitle = "취소 완료", icon = UiR.drawable.ic_check, tone = DsStatusTone.Positive,
            title = "신청을 취소했어요",
            message = "제공자에게 취소 알림을 보냈어요.\n마음이 바뀌면 같은 공간에 다시 신청할 수 있어요.",
            primaryLabel = "내 신청 내역으로", onPrimary = onPrimary, onBack = onBack,
        )
        DoneKind.ReservationCanceled -> DsStatusScreen(
            topTitle = "취소 완료", icon = UiR.drawable.ic_check, tone = DsStatusTone.Positive,
            title = "예약을 취소했어요",
            message = "무료 취소로 처리했어요.\n해당 날짜는 다시 예약할 수 있게 열렸어요.",
            primaryLabel = "내 신청 내역으로", onPrimary = onPrimary, onBack = onBack,
        )
    }
}

/** 가격 합의 결과 문구 앞부분: '85,000원 · 빔 프로젝터 포함 조건'. */
internal fun agreementSummary(price: Int, condition: String) =
    if (condition.isBlank()) formatWon(price) else "${formatWon(price)} · $condition 조건"

// ── Preview ─────────────────────────────────────────────────
// 함수마다 Light·Dark 두 장이 나온다. 이름 옆 [ ]는 피그마 화면 이름이다.

private val previewStatusActions = ApplicationStatusActions({}, {}, {}, {}, {}, {}, {}, {}, {})

@Composable
private fun StatusPreview(app: Application, dialog: StatusDialog? = null) = PreviewTheme {
    ApplicationStatusContent(LoadState.Loaded(app), dialog, false, previewStatusActions, {}, {}, {})
}

/** [USR-05 접수 상태] */
@LightDarkPreview
@Composable
private fun StatusReviewingPreview() = StatusPreview(previewReviewing)

/** [USR-05 신청 취소 확인] */
@LightDarkPreview
@Composable
private fun StatusCancelApplicationPreview() = StatusPreview(previewReviewing, StatusDialog.CancelApplication)

/** [APP 예약 확정] */
@LightDarkPreview
@Composable
private fun StatusConfirmedPreview() = StatusPreview(previewConfirmed)

/** [CANCEL 예약 취소 확인] */
@LightDarkPreview
@Composable
private fun StatusCancelReservationPreview() = StatusPreview(previewConfirmed, StatusDialog.CancelReservation)

/** [CANCEL 취소 협의 필요] */
@LightDarkPreview
@Composable
private fun StatusNeedsNegotiationPreview() = StatusPreview(previewConfirmed, StatusDialog.NeedsNegotiation)

/** [APP 신청 거절] */
@LightDarkPreview
@Composable
private fun StatusRejectedPreview() = StatusPreview(previewRejected)

/** [APP 이용 완료] */
@LightDarkPreview
@Composable
private fun StatusCompletedPreview() = StatusPreview(previewCompleted)

/** [USR-05 자동 마감] */
@LightDarkPreview
@Composable
private fun StatusAutoClosedPreview() = StatusPreview(previewAutoClosed)

/** 신청 상세 - 불러오는 중 (300ms가 지나면 스켈레톤, 피그마에 없음) */
@LightDarkPreview
@Composable
private fun StatusSkeletonPreview() = PreviewTheme {
    ApplicationStatusContent(LoadState.Skeleton, null, false, previewStatusActions, {}, {}, {})
}

/** 신청 상세 - 불러오기 실패 (피그마에 없음) */
@LightDarkPreview
@Composable
private fun StatusFailedPreview() = PreviewTheme {
    ApplicationStatusContent(LoadState.Failed, null, false, previewStatusActions, {}, {}, {})
}

/** [CHAT 가격 합의 반영] */
@LightDarkPreview
@Composable
private fun DonePriceAgreedPreview() = PreviewTheme {
    ExploreDoneScreen(DoneKind.PriceAgreed, agreementSummary(85_000, "빔 프로젝터 포함"), {}, {}, {})
}

/** [CANCEL 신청 취소 완료] */
@LightDarkPreview
@Composable
private fun DoneApplicationCanceledPreview() = PreviewTheme { ExploreDoneScreen(DoneKind.ApplicationCanceled, "", {}, {}, {}) }

/** [CANCEL 예약 취소 완료] */
@LightDarkPreview
@Composable
private fun DoneReservationCanceledPreview() = PreviewTheme { ExploreDoneScreen(DoneKind.ReservationCanceled, "", {}, {}, {}) }
