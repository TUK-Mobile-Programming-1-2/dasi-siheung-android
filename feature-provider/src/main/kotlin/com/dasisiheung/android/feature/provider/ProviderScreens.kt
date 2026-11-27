package com.dasisiheung.android.feature.provider

import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.dasisiheung.android.core.ui.Ds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp

/** Provider tabs (내 공간 | 받은 신청 | 채팅 | 마이), Figma HST-00 bottom-nav 839:9984 order. */
enum class ProviderTab(val label: String) { MySpace("내 공간"), Requests("받은 신청"), Chat("채팅"), My("마이") }

/** Renders the shared bottom bar (common core-ui) for the [active] tab; must apply navigation-bar insets itself. */
typealias ProviderBottomBar = @Composable (active: ProviderTab, onSelect: (ProviderTab) -> Unit) -> Unit

/**
 * Standalone provider entry, expected inside core-ui DasiTheme. Provider owns the 내 공간/받은 신청 roots and shows
 * [bottomBar] only on them (hidden over registration, review and dialogs); the default is [ProviderTabBar], a host with
 * the shared core-ui bar passes it here, and null hides the bar. [onTabSelected] receives Chat/My, which
 * the host owns; null [onTabSelected]/[onOpenChat] means the host has no such screen and the action says so.
 * [onOpenChat] receives only a server conversation id; an absent link reports unavailable without a request-id fallback.
 * A host that shows common screens beside this route passes [providerViewModel] for a shared owner (see ProviderHost.kt).
 * Any other custom [viewModel] must pass `AndroidProviderAttachments(context.applicationContext.contentResolver)` as
 * its attachmentReader; otherwise every file selection is rejected.
 */
@Composable
fun ProviderRoute(
    onExit: () -> Unit = {},
    onTabSelected: ((ProviderTab) -> Unit)? = null,
    onOpenChat: ((conversationId: String) -> Unit)? = null,
    /** 알림함. null이면 종은 그림만 보인다. */
    onOpenNotifications: (() -> Unit)? = null,
    viewModel: ProviderViewModel,
    facilities: ProviderChoicePresentation = ProviderChoicePresentation(),
    buildingUses: ProviderChoicePresentation = ProviderChoicePresentation(),
    bottomBar: ProviderBottomBar? = DefaultProviderBottomBar,
    /** Optional common Options.proofTypes group; the branch-local shared DTO has not acquired it yet. */
    proofTypes: ProviderChoicePresentation = ProviderChoicePresentation(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val attachments = rememberProviderAttachments()
    val pickers = rememberAttachmentPickers(viewModel::selectAttachments, viewModel::attachmentPickerUnavailable)
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.recheckAttachments(onlyIfNeeded = true) }
    val c = Ds.colors
    fun choices(items: List<ProviderChoice>?) = ProviderChoicePresentation(state.choiceState(items), viewModel::loadOptions)
    val facilityChoices = if (facilities.state == ProviderChoiceState.NotRequested) choices(state.options?.facilities) else facilities
    val proofChoices = if (proofTypes.state == ProviderChoiceState.NotRequested) ProviderChoicePresentation(ProviderChoiceState.Content(ProofType.choices)) else proofTypes
    val useChoices = if (buildingUses.state == ProviderChoiceState.NotRequested) choices(state.options?.buildingUses) else buildingUses
    BackHandler { if (!viewModel.back()) onExit() }
    val requestsState = rememberSaveableStateHolder()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(state.toast) { state.toast?.let { snackbar.showSnackbar(it); viewModel.toastShown() } }
    // A chat opened on the server goes to the host this composition has now, not the one captured at the tap.
    val currentOpenChat by rememberUpdatedState(onOpenChat)
    LaunchedEffect(state.pendingChat) { if (state.pendingChat != null) viewModel.chatOpened(currentOpenChat) }

    val bar = bottomBar?.takeIf { state.showsTabBar }
    Column(Modifier.fillMaxSize().background(c.bg).statusBarsPadding()) {
        // The bar owns the navigation-bar inset while shown; content above it must not pad for it again.
        Box(Modifier.weight(1f).then(if (bar != null) Modifier.consumeWindowInsets(WindowInsets.navigationBars) else Modifier)) {
            when (val s = state.screen) {
                ProviderScreen.Home -> HomeScreen(
                    state, c,
                    ProviderHomeActions(
                        load = viewModel::load,
                        retryRequests = viewModel::retryRequests,
                        loadMySpaceRequestDetails = viewModel::loadMySpaceRequestDetails,
                        selectMySpaceFilter = viewModel::selectMySpaceFilter,
                        openReviews = { viewModel.openReviews(it) },
                        showPendingRequests = viewModel::showPendingRequests,
                        openSpaceDetail = viewModel::openSpaceDetail,
                        openPendingRequest = viewModel::openPendingRequest,
                        editSpace = viewModel::editSpace,
                        askSpaceAction = viewModel::askSpaceAction,
                        register = { viewModel.open(ProviderScreen.Register()) },
                    ),
                    onOpenNotifications,
                )
                is ProviderScreen.SpaceInfo -> ProviderSpaceDetailScreen(
                    state, c, { viewModel.back() }, viewModel::retrySpaceDetail, { viewModel.openReviews(it) },
                )
                is ProviderScreen.Requests -> requestsState.SaveableStateProvider(ProviderTab.Requests.name) {
                    RequestsScreen(
                        state, s, c,
                        ProviderRequestsActions(
                            back = { viewModel.back() },
                            showAllSpaceRequests = viewModel::showAllSpaceRequests,
                            selectRequestTab = viewModel::selectRequestTab,
                            openReview = { viewModel.open(ProviderScreen.Review(it)) },
                            load = viewModel::load,
                            retryRequests = viewModel::retryRequests,
                        ),
                        isRoot = state.stack.size == 1,
                    )
                }
                is ProviderScreen.Review -> ReviewScreen(
                    state, s, c,
                    ProviderReviewActions(
                        back = { viewModel.back() },
                        retryReviewPlan = viewModel::retryReviewPlan,
                        askCounterOffer = viewModel::askCounterOffer,
                        askAcceptOffer = viewModel::askAcceptOffer,
                        askReject = viewModel::askReject,
                        askRejectOffer = viewModel::askRejectOffer,
                        askApprove = viewModel::askApprove,
                        cancelConfirm = viewModel::cancelConfirm,
                        confirmApprove = viewModel::confirmApprove,
                        confirmReject = viewModel::confirmReject,
                        confirmAcceptOffer = viewModel::confirmAcceptOffer,
                        confirmRejectOffer = viewModel::confirmRejectOffer,
                        confirmCounterOffer = viewModel::confirmCounterOffer,
                        editRejectReason = viewModel::editRejectReason,
                        editOfferRejectMessage = viewModel::editOfferRejectMessage,
                        editOfferAmount = viewModel::editOfferAmount,
                        editOfferMessage = viewModel::editOfferMessage,
                    ),
                ) { viewModel.openChat(it, onOpenChat) }
                is ProviderScreen.Register -> RegisterScreen(
                    state, s.step, c,
                    ProviderRegisterActions(
                        back = { viewModel.back() },
                        nextStep = viewModel::nextStep,
                        saveDraftAndExit = viewModel::saveDraftAndExit,
                        goToStep = viewModel::goToStep,
                        editDraft = viewModel::editDraft,
                        geocodeAddress = { viewModel.geocodeAddress() },
                        toggleManualCoordinates = viewModel::toggleManualCoordinates,
                        selectBuildingUse = viewModel::selectBuildingUse,
                        loadOptions = viewModel::loadOptions,
                        selectActivity = viewModel::selectActivity,
                        selectTheme = viewModel::selectTheme,
                        setFacilitySelected = viewModel::setFacilitySelected,
                        clearFacilities = viewModel::clearFacilities,
                        askDeleteFile = viewModel::askDeleteFile,
                        movePhoto = viewModel::movePhoto,
                        removeAttachment = viewModel::removeAttachment,
                        cancelAttachmentSelection = viewModel::cancelAttachmentSelection,
                        recheckAttachments = { viewModel.recheckAttachments() },
                        retryAfterUnknownOutcome = viewModel::retryAfterUnknownOutcome,
                        discardAfterUnknownOutcome = viewModel::discardAfterUnknownOutcome,
                    ),
                    pickers, attachments, facilityChoices, useChoices, proofChoices,
                )
                ProviderScreen.Reviews -> ProviderReviewsScreen(
                    state,
                    ProviderReviewsActions(
                        back = { viewModel.back() },
                        showAllSpaceReviews = viewModel::showAllSpaceReviews,
                        loadReviews = viewModel::loadReviews,
                        filterReviews = viewModel::filterReviews,
                        openReply = viewModel::openReply,
                    ),
                )
                is ProviderScreen.Reply -> ProviderReplyScreen(
                    state, s.reviewId,
                    ProviderReplyActions(
                        back = { viewModel.back() },
                        editReply = viewModel::editReply,
                        refreshReviewsAfterReply = viewModel::refreshReviewsAfterReply,
                        sendReply = viewModel::sendReply,
                    ),
                )
            }
            if (state.detailLoading) Box(Modifier.fillMaxSize().background(c.bg.copy(alpha = .9f)), Alignment.Center) { CircularProgressIndicator(color = c.point) }
            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(16.dp))
        }
        if (bar != null) bar(state.rootTab) { viewModel.onBottomTab(it, onTabSelected) }
    }
    state.spaceConfirmation?.let { confirmation ->
        AlertDialog(onDismissRequest = viewModel::cancelSpaceAction,
            title = { Text("${confirmation.action.label} 요청을 보낼까요?") },
            text = { Text(if (state.serverBacked) "서버에 요청을 보낸 뒤 최신 검수·공개 상태를 확인해요." else "기기 안에서만 모의로 처리해요.") },
            confirmButton = { TextButton(viewModel::confirmSpaceAction, enabled = !state.submitting) { Text("요청 보내기") } },
            dismissButton = { TextButton(viewModel::cancelSpaceAction) { Text("취소") } })
    }
    state.fileDeletion?.let { deletion -> FileDeletionDialog(deletion, viewModel::cancelDeleteFile, viewModel::confirmDeleteFile) }
}

/** Figma dashed 1.5dp outline (v3 dashed card / upload button). */
internal fun Modifier.dashedBorder(color: Color, radius: Dp) = drawBehind {
    val stroke = 1.5.dp.toPx()
    drawRoundRect(
        color, topLeft = Offset(stroke / 2, stroke / 2), size = Size(size.width - stroke, size.height - stroke),
        cornerRadius = CornerRadius(radius.toPx()), style = Stroke(stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))),
    )
}
