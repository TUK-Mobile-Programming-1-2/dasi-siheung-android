package com.dasisiheung.android.feature.provider

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.dasisiheung.android.core.ui.Ds
import com.dasisiheung.android.core.ui.DsColors
import com.dasisiheung.android.core.ui.DsImage
import com.dasisiheung.android.core.ui.DsPrimaryButton
import com.dasisiheung.android.core.ui.DsSwitch
import com.dasisiheung.android.core.ui.DsType
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.em
import com.dasisiheung.android.core.ui.DsTextField
import com.dasisiheung.android.core.ui.NumberUnitTransformation
import java.text.NumberFormat
import java.time.format.DateTimeFormatter
import java.time.LocalDate
import java.time.ZoneId
import java.time.Instant
import java.util.Locale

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
    val pickers = rememberAttachmentPickers(viewModel)
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.recheckAttachments(onlyIfNeeded = true) }
    val c = Ds.colors
    fun choices(items: List<ProviderChoice>?) = ProviderChoicePresentation(state.choiceState(items), viewModel::loadOptions)
    val facilityChoices = if (facilities.state == ProviderChoiceState.NotRequested) choices(state.options?.facilities) else facilities
    val proofChoices = if (proofTypes.state == ProviderChoiceState.NotRequested) ProviderChoicePresentation(ProviderChoiceState.Content(ProofType.choices)) else proofTypes
    val useChoices = if (buildingUses.state == ProviderChoiceState.NotRequested) choices(state.options?.buildingUses) else buildingUses
    BackHandler { if (!viewModel.back()) onExit() }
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
                ProviderScreen.Home -> HomeScreen(state, c, viewModel, onOpenNotifications)
                is ProviderScreen.SpaceInfo -> ProviderSpaceDetailScreen(state, c, viewModel)
                is ProviderScreen.Requests -> RequestsScreen(state, s, c, viewModel, isRoot = state.stack.size == 1)
                is ProviderScreen.Review -> ReviewScreen(state, s, c, viewModel) { viewModel.openChat(it, onOpenChat) }
                is ProviderScreen.Register -> RegisterScreen(state, s.step, c, viewModel, pickers, attachments, facilityChoices, useChoices, proofChoices)
                ProviderScreen.Reviews -> ProviderReviewsScreen(state, viewModel)
                is ProviderScreen.Reply -> ProviderReplyScreen(state, s.reviewId, viewModel)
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
    state.fileDeletion?.let { deletion -> FileDeletionDialog(deletion, viewModel) }
}

// Bold variants missing from DsType (Figma v3 Caption Bold / Label Bold / Subhead / Body Bold).
private fun t(size: Int, line: Int, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontSize = size.sp, lineHeight = line.sp, fontWeight = weight, letterSpacing = (-0.01).em)
private val Subhead = t(15, 22, FontWeight.Bold)
private val LabelBold = t(13, 18, FontWeight.Bold)
private val CaptionBold = t(12, 16, FontWeight.Bold)
internal val BodyBold = t(14, 22, FontWeight.Bold)

private val won = NumberFormat.getInstance(Locale.KOREA)
private val md = DateTimeFormatter.ofPattern("MM.dd")
private val ymd = DateTimeFormatter.ofPattern("yyyy.MM.dd")
private fun SpaceRequest.period() = "${md.format(start)} ~ ${md.format(end)}"
internal val PillShape = RoundedCornerShape(999.dp)

/** Drawables are single-colour light-mode strokes; tint from tokens so dark mode stays legible. */
@Composable
internal fun Icon(@DrawableRes id: Int, size: Int, contentDescription: String? = null) {
    val c = Ds.colors
    val tint = when (id) {
        R.drawable.provider_ic_alert -> c.warning
        R.drawable.provider_ic_bell_small, R.drawable.provider_ic_chat -> c.pointText
        R.drawable.provider_ic_plus -> c.point
        R.drawable.provider_ic_calendar, R.drawable.provider_ic_edit, R.drawable.provider_ic_info,
        R.drawable.provider_ic_right, R.drawable.provider_ic_upload -> c.textSub
        else -> c.text
    }
    Image(painterResource(id), contentDescription, Modifier.size(size.dp), colorFilter = ColorFilter.tint(tint))
}

@Composable
private fun Pill(text: String, bg: Color, fg: Color) =
    Text(text, style = CaptionBold, color = fg, modifier = Modifier.clip(PillShape).background(bg).padding(horizontal = 10.dp, vertical = 4.dp))

/** Figma draws 44dp card buttons; height is raised to the 48dp minimum touch target. */
@Composable
private fun Btn(
    text: String, bg: Color, fg: Color, modifier: Modifier = Modifier, height: Int = 48, radius: Int = 12,
    style: TextStyle = CaptionBold, border: Color? = null, enabled: Boolean = true, onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(radius.dp)
    Box(
        // alpha first: the button draws in its own layer, so one that appears when the state changes is drawn whole (issue #66).
        modifier.alpha(if (enabled) 1f else 0.45f).heightIn(min = maxOf(height, 48).dp).clip(shape).background(bg)
            .then(if (border != null) Modifier.border(1.dp, border, shape) else Modifier)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = style, color = fg, textAlign = TextAlign.Center) }
}

@Composable
private fun TopBar(title: String, c: DsColors, onBack: (() -> Unit)?, trailing: @Composable () -> Unit = {}) =
    Row(Modifier.fillMaxWidth().height(56.dp).padding(start = if (onBack == null) 16.dp else 4.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) Box(Modifier.size(48.dp).clickable(role = Role.Button, onClick = onBack), Alignment.Center) {
            Icon(R.drawable.provider_ic_back, 24, contentDescription = "뒤로 가기")
        }
        Text(title, style = DsType.heading, color = c.text, modifier = Modifier.weight(1f).semantics { heading() })
        trailing()
    }

@Composable
private fun StateBox(state: ProviderUiState, c: DsColors, vm: ProviderViewModel, content: @Composable () -> Unit) = when {
    state.loading -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator(color = c.point) }
    state.error != null -> Column(Modifier.fillMaxSize().padding(16.dp), Arrangement.Center, Alignment.CenterHorizontally) {
        Text(state.error, style = Subhead, color = c.text)
        Spacer(Modifier.height(12.dp))
        Btn("다시 시도", c.point, c.onPoint, Modifier.width(160.dp)) { vm.load() }
    }
    else -> Column(Modifier.fillMaxSize()) {
        // A failed refresh after a decision leaves statuses/counts possibly outdated; retrying only reads the list again.
        if (state.requestsStale) Row(
            Modifier.padding(16.dp, 8.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.pointTint).padding(12.dp, 4.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("신청 목록이 최신이 아닐 수 있어요", Modifier.weight(1f), style = DsType.captionMedium, color = c.text)
            Btn("다시 불러오기", c.surfaceRaised, c.text, border = c.line) { vm.retryRequests() }
        }
        Box(Modifier.weight(1f)) { content() }
    }
}

// region HST-00 내 공간 (Figma 802:13076)
@Composable
private fun HomeScreen(state: ProviderUiState, c: DsColors, vm: ProviderViewModel, onNotifications: (() -> Unit)?) =
    StateBox(state, c, vm) {
        val pendingCounts = remember(state.requests) {
            state.requests.filter { it.status == RequestStatus.Pending }.groupingBy { it.spaceId }.eachCount()
        }
        LaunchedEffect(state.requests) {
            if (state.mySpaceFilter == MySpaceFilter.PendingRequests) vm.loadMySpaceRequestDetails()
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                Row(Modifier.fillMaxWidth().padding(16.dp, 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("내 공간", style = DsType.display, color = c.text)
                    Spacer(Modifier.width(8.dp))
                    Pill("제공자", c.pointTint, c.pointText)
                    Spacer(Modifier.weight(1f))
                    if (onNotifications == null) Icon(R.drawable.provider_ic_bell, 22)
                    else Box(Modifier.size(44.dp).clip(RoundedCornerShape(22.dp)).clickable(role = Role.Button, onClick = onNotifications), Alignment.Center) {
                        Icon(R.drawable.provider_ic_bell, 22, contentDescription = "알림")
                    }
                }
                Row(
                    Modifier.padding(16.dp, 4.dp, 16.dp, 12.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.surface)
                        .selectableGroup().padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Stat(state.spaces.count { it.status == SpaceStatus.Published }, "공개 중", c.text, c,
                        state.mySpaceFilter == MySpaceFilter.Published) { vm.selectMySpaceFilter(MySpaceFilter.Published) }
                    Box(Modifier.width(1.dp).height(28.dp).background(c.line))
                    // Paused/hidden spaces are neither public nor in review, so they are in neither count.
                    Stat(state.spaces.count { it.status?.inReview == true }, "검수 중", c.text, c,
                        state.mySpaceFilter == MySpaceFilter.InReview) { vm.selectMySpaceFilter(MySpaceFilter.InReview) }
                    Box(Modifier.width(1.dp).height(28.dp).background(c.line))
                    Stat(state.pendingCount, "대기 신청", c.pointText, c,
                        state.mySpaceFilter == MySpaceFilter.PendingRequests) { vm.selectMySpaceFilter(MySpaceFilter.PendingRequests) }
                }
            }
            item {
                Btn(state.unrepliedReviews?.takeIf { it > 0 }?.let { "받은 후기 · 답글 대기 $it" } ?: "받은 후기", c.surfaceRaised, c.text, Modifier.fillMaxWidth().padding(16.dp, 8.dp), border = c.line) { vm.openReviews() }
            }
            item {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(state.mySpaceFilter.label, Modifier.weight(1f), style = Subhead, color = c.text)
                    TextButton({ vm.selectMySpaceFilter(MySpaceFilter.All) }) { Text("전체 보기", color = c.pointText) }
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
                    }, style = Subhead, color = c.text)
                    if (state.mySpaceFilter == MySpaceFilter.All) Text("첫 공간을 등록하면 검수 후 창작자에게 공개돼요", style = DsType.caption, color = c.textSub, textAlign = TextAlign.Center)
                }
            }
            if (state.mySpaceFilter == MySpaceFilter.PendingRequests) pendingSpaceItems(state, c, vm)
            else items(state.mySpaces, key = { it.id }) { space ->
                SpaceCard(space, pendingCounts[space.id] ?: 0, c, onReviewRequests = { vm.showPendingRequests(space.id) }, onReviews = { vm.openReviews(space.id) },
                    onDetail = { vm.openSpaceDetail(space.id) },
                    enabled = !state.submitting && !state.detailLoading, onEdit = { vm.editSpace(space.id) }, onAction = { vm.askSpaceAction(space.id, it) })
            }
            item {
                Column(
                    Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp))
                        .dashedBorder(c.inactive, 18.dp)
                        .clickable(enabled = state.registrationAvailable, role = Role.Button) { vm.open(ProviderScreen.Register()) }.padding(vertical = 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(Modifier.size(44.dp).clip(PillShape).background(c.pointTint), Alignment.Center) { Icon(R.drawable.provider_ic_plus, 22) }
                    Text("새 공간 등록하기", style = LabelBold, color = c.text)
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
                    SpaceStatus.Published -> Pill(status.label, c.surface, c.success)
                    else -> Pill(status?.label ?: "상태 확인 필요", c.pointTint, c.warning)
                }
            }
        }
        Column(Modifier.padding(16.dp, 14.dp, 16.dp, 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(space.name, style = Subhead, color = c.text)
            Text(space.summary, style = DsType.caption, color = c.textSub)
            if (space.status == SpaceStatus.PendingReview) Text("관리자가 공간 정보와 제공 권한 증빙을 검수하고 있어요", style = DsType.caption, color = c.textSub)
            Spacer(Modifier.height(8.dp))
            if (SpaceAction.Resubmit.allowedFrom(space.status)) {
                if (space.fixReason != null) {
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.pointTint).padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(R.drawable.provider_ic_alert, 16)
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(if (space.status == SpaceStatus.OnHold) "검수 보류 사유" else "보완 요청 사유", style = CaptionBold, color = c.warning)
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
                        Icon(R.drawable.provider_ic_bell_small, 16)
                        Text("새 신청 ${pending}건이 검토를 기다리고 있어요", style = CaptionBold, color = c.pointText)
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

// region HST-03 받은 신청 — UNVERIFIED provisional layout: no Figma node observed yet (backlog), not design-accepted.
@Composable
private fun RequestsScreen(state: ProviderUiState, s: ProviderScreen.Requests, c: DsColors, vm: ProviderViewModel, isRoot: Boolean) = Column {
    // A tab root has no visible back arrow; system back still returns to 내 공간 (ProviderViewModel.back).
    TopBar("받은 신청", c, if (isRoot) null else ({ vm.back() }))
    // Rows of a one-space view were read with the server's spaceId filter (ProviderViewModel.showPendingRequests); this only selects them.
    // One pass yields every tab's count and the selected tab's rows (in original order); recomputed only when these inputs change.
    val tabView = remember(state.requests, s.spaceId, s.tab) {
        val counts = IntArray(RequestStatus.entries.size)
        val rows = ArrayList<SpaceRequest>()
        for (r in state.requests) {
            if (s.spaceId != null && r.spaceId != s.spaceId) continue
            counts[r.status.ordinal]++
            if (r.status == s.tab) rows += r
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
            TextButton(vm::showAllSpaceRequests) { Text("전체 공간 보기", color = c.pointText) }
        }
    }
    Row(Modifier.selectableGroup().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        RequestStatus.tabs.forEach { tab ->
            val sel = tab == s.tab
            Box(Modifier.heightIn(min = 48.dp).clip(PillShape).selectable(sel, role = Role.Tab) { vm.selectRequestTab(tab) }, contentAlignment = Alignment.Center) {
                Text(
                    "${tab.tabLabel} ${tabCounts[tab.ordinal]}", style = if (sel) CaptionBold else DsType.captionMedium,
                    color = if (sel) c.bg else c.textSub,
                    modifier = Modifier.clip(PillShape).background(if (sel) c.text else c.surface).padding(14.dp, 8.dp),
                )
            }
        }
    }
    StateBox(state, c, vm) {
        if (list.isEmpty()) Box(Modifier.fillMaxSize(), Alignment.Center) { Text("${s.tab.tabLabel} 신청이 없어요", style = DsType.body, color = c.textSub) }
        else LazyColumn(contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 6.dp)) {
            items(list, key = { it.id }) { r ->
                Row(
                    Modifier.padding(bottom = 10.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.surface)
                        .clickable { vm.open(ProviderScreen.Review(r.id)) }.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("${r.applicant} · 창작자", style = LabelBold, color = c.text)
                        Text("${spaceNames[r.spaceId].orEmpty()} · ${r.period()}", style = DsType.caption, color = c.textSub)
                        if (r.status == RequestStatus.Pending && r.negotiation != Negotiation.Settled) {
                            val badgeText = when (r.negotiation) {
                                Negotiation.WaitingForApplicant -> "상대 답변 대기 중"
                                Negotiation.WaitingForProvider -> "제안 답변 필요"
                                Negotiation.OfferRejected -> "가격 제안 거절됨"
                                else -> "가격 협의 중"
                            }
                            Text(badgeText, style = CaptionBold, color = c.warning)
                        }
                    }
                    Text("${won.format(r.agreedPrice)}원", style = LabelBold, color = c.text)
                }
            }
            item { Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars)) }
        }
    }
}
// endregion

// region HST-04 받은 신청 검토 (Figma 802:13078)
@Composable
private fun ReviewScreen(state: ProviderUiState, s: ProviderScreen.Review, c: DsColors, vm: ProviderViewModel, onOpenChat: (String) -> Unit) {
    val r = state.requests.firstOrNull { it.id == s.requestId } ?: return Column(Modifier.fillMaxSize()) {
        TopBar("받은 신청 검토", c, { vm.back() })
        Text("신청을 찾을 수 없어요", style = DsType.body, color = c.textSub, modifier = Modifier.padding(16.dp))
    }
    val conflicts = conflictsOf(r, state.requests)
    val blockedBy = confirmedOverlap(r, state.requests)
    Column(Modifier.fillMaxSize()) {
        TopBar("받은 신청 검토", c, { vm.back() }) {
            val opening = state.chatOpening == r.id
            Row(Modifier.heightIn(min = 48.dp).clickable(enabled = !state.submitting && !opening, role = Role.Button) { onOpenChat(r.id) }, verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(R.drawable.provider_ic_chat, 18); Text(if (opening) "채팅 여는 중…" else "채팅", style = CaptionBold, color = c.pointText)
            }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Row(Modifier.padding(16.dp, 8.dp, 16.dp, 20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(52.dp).clip(PillShape).background(c.surface), Alignment.Center) { Text(r.applicant.take(1), style = DsType.title, color = c.toastSub) }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("${r.applicant} · 창작자", style = DsType.heading, color = c.text)
                    Text(r.activity, style = DsType.caption, color = c.textSub)
                }
                when (r.status) {
                    RequestStatus.Pending -> when (r.negotiation) {
                        Negotiation.WaitingForApplicant -> Pill("상대 답변 대기 중", c.pointTint, c.warning)
                        Negotiation.WaitingForProvider -> Pill("가격 협의 중", c.pointTint, c.pointText)
                        Negotiation.OfferRejected -> Pill("제안 거절", c.pointTint, c.warning)
                        Negotiation.Unknown -> Pill("가격 협의 확인 중", c.pointTint, c.warning)
                        Negotiation.Settled -> Pill("신규 접수", c.pointTint, c.pointText)
                    }
                    RequestStatus.Approved -> Pill("예약 확정", c.pointTint, c.pointText)
                    RequestStatus.Closed -> Pill("자동 마감", c.surfaceRaised, c.textSub)
                    RequestStatus.Rejected -> Pill("거절", c.surfaceRaised, c.danger)
                    RequestStatus.Cancelled -> Pill("신청 취소", c.surfaceRaised, c.textSub)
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
                    Text(if (r.negotiating) "현재 협의 금액" else "최종 합의 금액", style = CaptionBold, color = c.text)
                    Text("${won.format(r.agreedPrice)}원", style = t(17, 24, FontWeight.Bold), color = c.text)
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
                        Icon(R.drawable.provider_ic_right, 14)
                    }
                }
                Spacer(Modifier.height(8.dp))
                when {
                    plan != null && plan.isBlank() -> Text("작성된 활동 계획서가 없어요", style = DsType.caption, color = c.textSub)
                    plan != null -> Text(plan, style = t(13, 18), color = c.text, maxLines = if (expanded) Int.MAX_VALUE else 3, overflow = TextOverflow.Ellipsis)
                    state.reviewPlanFailed -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("활동 계획서를 불러오지 못했어요", Modifier.weight(1f), style = DsType.caption, color = c.textSub)
                        Btn("다시 불러오기", c.surfaceRaised, c.text, border = c.line) { vm.retryReviewPlan() }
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
            if (r.status == RequestStatus.Pending) {
                Column(Modifier.padding(16.dp, 24.dp, 16.dp, 28.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("승인 전 확인", style = DsType.heading, color = c.text)
                    when (r.negotiation) {
                        Negotiation.Settled -> Unit
                        Negotiation.WaitingForProvider -> OfferSection(state, c, vm)
                        Negotiation.WaitingForApplicant -> {
                            Text("상대 답변 대기 중", style = LabelBold, color = c.warning)
                            Text("보낸 제안에 신청자의 답을 기다리고 있어요. 답이 오면 승인할 수 있어요", style = DsType.caption, color = c.textSub)
                            state.sentOfferAmount?.let {
                                KV("보낸 제안 금액", "${won.format(it)}원", c)
                            }
                        }
                        Negotiation.OfferRejected -> {
                            Text("가격 제안이 거절됐어요", style = LabelBold, color = c.warning)
                            Text("현재 금액(${won.format(r.agreedPrice)}원)으로 바로 승인하거나 다시 가격을 제안할 수 있어요", style = DsType.caption, color = c.textSub)
                        }
                        Negotiation.Unknown -> Text("가격 협의 상태를 확인하지 못해 승인할 수 없어요", style = LabelBold, color = c.warning)
                    }
                    if (blockedBy != null) Text("${blockedBy.applicant} 님의 확정 예약(${blockedBy.period()})과 겹쳐 승인할 수 없어요", style = LabelBold, color = c.danger)
                    else if (conflicts.isEmpty()) Text("겹치는 신청이 없어요", style = DsType.caption, color = c.success)
                    else Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.pointTint).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(R.drawable.provider_ic_alert, 18)
                            Text("승인하면 겹치는 신청 ${conflicts.size}건이 자동 마감돼요", style = LabelBold, color = c.warning)
                        }
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.bg.copy(alpha = .7f))) {
                            conflicts.forEachIndexed { i, (o, overlap) ->
                                if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(c.line))
                                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text("${o.applicant} · 창작자", style = CaptionBold, color = c.text)
                                        Text(o.period(), style = DsType.caption, color = c.textSub)
                                    }
                                    Pill(overlap.label, c.pointTint, c.warning)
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
                    val (statusText, statusColor) = when (r.status) {
                        RequestStatus.Approved -> "예약이 확정된 신청이에요" to c.success
                        RequestStatus.Closed -> "다른 신청이 확정되어 자동 마감된 신청이에요" to c.textSub
                        RequestStatus.Rejected -> "거절한 신청이에요" to c.danger
                        RequestStatus.Cancelled -> "신청자가 취소한 신청이에요" to c.textSub
                        RequestStatus.Pending -> "" to c.textSub
                    }
                    Text(statusText, style = LabelBold, color = statusColor)
                    r.statusReason?.takeIf { it.isNotBlank() }?.let { KV("사유", it, c) }
                    r.decidedAt?.take(10)?.takeIf { it.isNotBlank() }?.let { KV("처리일", it, c) }
                }
                Spacer(Modifier.navigationBarsPadding())
            }
        }
        if (r.status == RequestStatus.Pending) {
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
                        Btn("역제안", c.surfaceRaised, c.text, Modifier.weight(1f), 50, 14, BodyBold, c.line, !state.submitting && offer?.listTotal != null) { vm.askCounterOffer() }
                        Btn(if (state.submitting) "처리 중…" else "제안 수락", c.point, c.onPoint, Modifier.weight(1f), 50, 14,
                            BodyBold, enabled = !state.submitting && offer?.pendingAmount != null) { vm.askAcceptOffer() }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Btn("신청 거절", c.surfaceRaised, c.danger, Modifier.weight(1f), 42, 13, BodyBold, c.line, !state.submitting) { vm.askReject() }
                        Btn("제안 거절", c.surfaceRaised, c.text, Modifier.weight(1f), 42, 13, BodyBold, c.line, !state.submitting && offer != null) { vm.askRejectOffer() }
                    }
                } else {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Btn("거절", c.surfaceRaised, c.text, Modifier.width(if (canReoffer) 84.dp else 104.dp), 52, 14, BodyBold, c.line, !state.submitting) { vm.askReject() }
                        if (canReoffer) {
                            Btn("다시 제안", c.surfaceRaised, c.text, Modifier.weight(1f), 52, 14, BodyBold, c.line, !state.submitting) { vm.askCounterOffer() }
                        }
                        Btn(if (state.submitting) "처리 중…" else "승인하기", c.point, c.onPoint, Modifier.weight(1f), 52, 14,
                            BodyBold, enabled = !state.submitting && blockedBy == null && r.approvable) { vm.askApprove() }
                    }
                }
            }
        }
    }
    // Figma "HOST 신청 승인 확인"; M3 dialog supplies the scrim + tap-outside dismiss. Confirm buttons call the guarded VM actions directly.
    when (s.confirm) {
        ReviewConfirm.Approve -> AlertDialog(
            onDismissRequest = vm::cancelConfirm,
            title = { Text("이 신청을 승인할까요?") },
            text = { Text(if (conflicts.isEmpty()) "승인하면 예약이 확정돼요." else "겹치는 신청 ${conflicts.size}건은 자동 마감돼요.") },
            confirmButton = { TextButton(vm::confirmApprove) { Text("승인하기", color = c.pointText) } },
            dismissButton = { TextButton(vm::cancelConfirm) { Text("취소", color = c.text) } },
        )
        ReviewConfirm.Reject -> AlertDialog(
            onDismissRequest = vm::cancelConfirm,
            title = { Text("이 신청을 거절할까요?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("거절하면 되돌릴 수 없어요. 사유는 신청자도 볼 수 있어요.")
                    // Server requires a reason (1..500 chars); the VM refuses growth past the limit and validates on confirm.
                    DsTextField("거절 사유", state.rejectReason, vm::editRejectReason, enabled = !state.submitting,
                        error = state.rejectError, helper = "${state.rejectReason.trim().length} / $MAX_REJECT_REASON")
                }
            },
            confirmButton = { TextButton(vm::confirmReject, enabled = !state.submitting) { Text("거절하기", color = c.danger) } },
            dismissButton = { TextButton(vm::cancelConfirm) { Text("취소", color = c.text) } },
        )
        ReviewConfirm.AcceptOffer -> state.offerToAnswer?.pendingAmount?.let { pending ->
            AlertDialog(
                onDismissRequest = vm::cancelConfirm,
                title = { Text("${won.format(pending)}원으로 합의할까요?") },
                text = { Text("합의해도 예약은 아직 확정되지 않아요. 합의 후 승인해 주세요.") },
                confirmButton = { TextButton(vm::confirmAcceptOffer, enabled = !state.submitting) { Text("제안 수락", color = c.pointText) } },
                dismissButton = { TextButton(vm::cancelConfirm) { Text("취소", color = c.text) } },
            )
        }
        ReviewConfirm.RejectOffer -> AlertDialog(
            onDismissRequest = vm::cancelConfirm,
            title = { Text("가격 제안을 거절할까요?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("제안을 거절해도 신청은 검토 중으로 남고, 양쪽 모두 다시 제안할 수 있어요.")
                    DsTextField("거절 사유 (선택)", state.offerRejectMessage, vm::editOfferRejectMessage, enabled = !state.submitting,
                        error = state.offerRejectMessageError, helper = "${state.offerRejectMessage.trim().length} / $MAX_OFFER_MESSAGE")
                }
            },
            confirmButton = { TextButton(vm::confirmRejectOffer, enabled = !state.submitting) { Text("제안 거절", color = c.danger) } },
            dismissButton = { TextButton(vm::cancelConfirm) { Text("취소", color = c.text) } },
        )
        ReviewConfirm.CounterOffer -> AlertDialog(
            onDismissRequest = vm::cancelConfirm,
            title = { Text("역제안을 보낼까요?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    DsTextField("제안 금액 (기간 합계)", state.offerAmount, vm::editOfferAmount, enabled = !state.submitting, error = state.offerError,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), visualTransformation = NumberUnitTransformation("원", grouped = true),
                        helper = state.offerToAnswer?.listTotal?.let { "정가 합계 ${won.format(it)}원 이하" })
                    DsTextField("한마디 (선택)", state.offerMessage, vm::editOfferMessage, enabled = !state.submitting, error = state.offerMessageError,
                        helper = "${state.offerMessage.trim().length} / $MAX_OFFER_MESSAGE")
                }
            },
            confirmButton = { TextButton(vm::confirmCounterOffer, enabled = !state.submitting) { Text("보내기", color = c.pointText) } },
            dismissButton = { TextButton(vm::cancelConfirm) { Text("취소", color = c.text) } },
        )
        null -> Unit
    }
}

/** It is the provider's turn; the 역제안/제안 수락 buttons are in the bottom bar. Layout is provisional: no Figma node was checked for it. */
@Composable
private fun OfferSection(state: ProviderUiState, c: DsColors, vm: ProviderViewModel) {
    val pending = state.offerToAnswer?.pendingAmount
    Text("신청자가 가격을 제안했어요. 합의해야 승인할 수 있어요", style = LabelBold, color = c.warning)
    when {
        pending != null -> KV("제안 금액", "${won.format(pending)}원", c)
        state.reviewPlanFailed -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("제안 금액을 불러오지 못했어요", Modifier.weight(1f), style = DsType.caption, color = c.textSub)
            Btn("다시 불러오기", c.surfaceRaised, c.text, border = c.line) { vm.retryReviewPlan() }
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
                Text(r.who, style = CaptionBold, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (r.accepted) Text("합의", style = CaptionBold, color = c.pointText)
                if (r.rejected) Text("거절", style = CaptionBold, color = c.danger)
                Text(r.at, Modifier.weight(1f), style = DsType.caption, color = c.textSub, maxLines = 1)
                Text(r.amount, style = BodyBold, color = c.text)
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

// Registration and editing share the existing five-step form. Layout changes have no new Figma acceptance.
private val STEPS = listOf("기본 정보", "시설·활동", "일정·요금", "첨부 자료", "확인")

@Composable
private fun RegisterScreen(state: ProviderUiState, step: Int, c: DsColors, vm: ProviderViewModel,
    pickers: AttachmentPickerActions, attachments: AndroidProviderAttachments,
    facilities: ProviderChoicePresentation, buildingUses: ProviderChoicePresentation, proofTypes: ProviderChoicePresentation) =
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars))) {
        val d = state.draft
        // Keyed by step so advancing starts at the top without a LaunchedEffect that resets restored scroll on rotation.
        val scroll = key(step) { rememberScrollState() }
        val compact = LocalConfiguration.current.screenHeightDp < 480
        TopBar(if (state.editing) "공간 수정" else "공간 등록", c, { vm.back() }) { Icon(R.drawable.provider_ic_help, 22) }
        Column(Modifier.padding(16.dp, 4.dp, 16.dp, 0.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                STEPS.indices.forEach { Box(Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(2.dp)).background(if (it <= step) c.point else c.surface)) }
            }
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                STEPS.forEachIndexed { i, l -> Text(l, style = if (i == step) DsType.captionMedium else DsType.caption, color = if (i == step) c.pointText else c.textSub) }
            }
        }
        Column(Modifier.weight(1f).verticalScroll(scroll).padding(16.dp, 20.dp, 16.dp, 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            when (step) {
                0 -> {
                    Text("공간의 기본 정보를\n알려 주세요", style = DsType.display, color = c.text)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Field("공간명 (최대 ${MAX_SPACE_TITLE}자)", d.name, c, enabled = !state.submitting) { v -> vm.editDraft { it.copy(name = v.take(MAX_SPACE_TITLE)) } }
                        Text("${d.name.length} / $MAX_SPACE_TITLE", style = DsType.caption, color = c.textSub, textAlign = TextAlign.End, modifier = Modifier.fillMaxWidth())
                    }
                    Field("공간 소개 (최대 $MAX_SPACE_DESCRIPTION 자)", d.description, c, enabled = !state.submitting) { v -> vm.editDraft { it.copy(description = v) } }
                    Field("건물 이름 (선택)", d.buildingName, c, enabled = !state.submitting) { v -> vm.editDraft { it.copy(buildingName = v) } }
                    Field("호실 (선택)", d.unitNumber, c, enabled = !state.submitting) { v -> vm.editDraft { it.copy(unitNumber = v) } }
                    Field("도로명 주소", d.address, c, enabled = !state.submitting) { v -> vm.editDraft { it.copy(address = v) } }
                    val hasCoords = coordinateOf(d.latitude, MAX_LATITUDE) != null &&
                        coordinateOf(d.longitude, MAX_LONGITUDE) != null
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.surface).padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text("공간 위치 좌표", style = LabelBold, color = c.text)
                        when {
                            state.geocoding -> Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                            ) {
                                CircularProgressIndicator(Modifier.size(16.dp), color = c.point, strokeWidth = 2.dp)
                                Text("주소로 위치 좌표를 찾고 있어요...", style = DsType.caption, color = c.textSub)
                            }
                            state.geocodeError != null -> Text(
                                state.geocodeError,
                                style = DsType.captionMedium,
                                color = c.danger,
                                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                            )
                            hasCoords -> Text(
                                "위치 좌표 확인됨 (${d.latitude}, ${d.longitude})",
                                style = DsType.captionMedium,
                                color = c.success,
                                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                            )
                            else -> Text(
                                "도로명 주소를 입력하고 좌표를 찾거나, 다음을 누르면 자동으로 위치를 확인해요.",
                                style = DsType.caption,
                                color = c.textSub,
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Btn(
                                text = when {
                                    state.geocoding -> "좌표 찾는 중..."
                                    hasCoords -> "위치 좌표 다시 찾기"
                                    else -> "주소로 위치 좌표 찾기"
                                },
                                bg = c.surfaceRaised,
                                fg = c.text,
                                modifier = Modifier.weight(1f),
                                border = c.line,
                                enabled = !state.submitting && !state.geocoding && d.address.isNotBlank(),
                                onClick = { vm.geocodeAddress() },
                            )
                            val manualToggleLabel = when {
                                state.manualCoordinatesOpen -> "직접 입력 접기"
                                hasCoords -> "좌표 직접 수정"
                                else -> "좌표 직접 입력"
                            }
                            val manualToggleEnabled = !state.submitting && !state.geocoding
                            Box(
                                Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(enabled = manualToggleEnabled, role = Role.Button) { vm.toggleManualCoordinates() }
                                    .padding(horizontal = 10.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(manualToggleLabel, style = CaptionBold, color = if (manualToggleEnabled) c.pointText else c.textSub)
                            }
                        }
                        if (state.manualCoordinatesOpen) {
                            Field("위도 (예: 37.3517)", d.latitude, c, decimal = true, enabled = !state.submitting) { v ->
                                vm.editDraft { it.copy(latitude = v) }
                            }
                            Field("경도 (예: 126.7428)", d.longitude, c, decimal = true, enabled = !state.submitting) { v ->
                                vm.editDraft { it.copy(longitude = v) }
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Field("전용 면적", d.area, c, Modifier.weight(1f), number = true, decimal = true, unit = NumberUnitTransformation("㎡"), enabled = !state.submitting) { v -> vm.editDraft { it.copy(area = v.filter { ch -> ch.isDigit() || ch == '.' }) } }
                        Field("최대 수용 인원 (선택)", d.capacity, c, Modifier.weight(1f), number = true, unit = NumberUnitTransformation("명"), enabled = !state.submitting) { v -> vm.editDraft { it.copy(capacity = v) } }
                    }
                    ProviderChoiceField("건축물 용도 (필수)", setOfNotNull(d.buildingUseCode), false, buildingUses, c, !state.submitting,
                        onChecked = { code, selected -> vm.selectBuildingUse(code.takeIf { selected }, buildingUses.state) },
                        onClear = { vm.selectBuildingUse(null, buildingUses.state) })
                    if (d.buildingUseCode == BUILDING_USE_ETC) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            DsTextField(
                                label = "기타 건축물 용도 직접 입력 (필수)",
                                value = d.buildingUseEtc,
                                onValueChange = { v -> vm.editDraft { it.copy(buildingUseEtc = v) } },
                                placeholder = "예: 공방, 스튜디오, 소규모 갤러리",
                                enabled = !state.submitting,
                            )
                            Text(
                                "${d.buildingUseEtc.length} / $MAX_BUILDING_USE_ETC",
                                style = DsType.caption,
                                color = c.textSub,
                                textAlign = TextAlign.End,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                    Note(R.drawable.provider_ic_info, "증빙 서류는 4단계에서 선택해요", "등기사항증명서나 임대차계약서 중 하나가 필요해요.", c)
                }
                1 -> {
                    Headline("시설과 허용 활동을\n선택해 주세요", "활동은 한 개 이상 선택해 주세요.", c)
                    val options = state.options
                    ProviderChoiceField("허용 활동 (필수)", d.activityCodes, true,
                        ProviderChoicePresentation(state.choiceState(options?.activityTypes), vm::loadOptions), c, !state.submitting,
                        onChecked = vm::selectActivity, onClear = { vm.editDraft { it.copy(activityCodes = emptySet()) } })
                    ProviderChoiceField("상권 테마 (선택)", setOfNotNull(d.commercialThemeCode), false,
                        ProviderChoicePresentation(state.choiceState(options?.commercialThemes), vm::loadOptions), c, !state.submitting,
                        onChecked = { code, selected -> vm.selectTheme(code.takeIf { selected }) }, onClear = { vm.selectTheme(null) })
                    ProviderChoiceField("보유 시설 (선택)", d.facilityCodes, true, facilities, c, !state.submitting,
                        onChecked = { code, selected -> vm.setFacilitySelected(code, selected, facilities.state) },
                        onClear = vm::clearFacilities)
                    EquipmentRows(d.equipment, !state.submitting, c, vm)
                }
                2 -> {
                    Headline("일정과 요금을\n정해 주세요", "공개할 기본 이용 조건이에요.", c)
                    Field("기본 요금 (1일)", d.pricePerDay, c, number = true, unit = NumberUnitTransformation("원", grouped = true)) { v -> vm.editDraft { it.copy(pricePerDay = v.filter(Char::isDigit)) } }
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .toggleable(d.negotiable, enabled = !state.submitting, role = Role.Switch) { v -> vm.editDraft { it.copy(negotiable = v) } },
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text("가격 협의 가능", style = DsType.bodyMedium, color = c.text)
                            Text(if (d.negotiable) "이용자가 다른 금액을 제안할 수 있어요" else "이용자는 정가로만 신청할 수 있어요", style = DsType.caption, color = c.textSub)
                        }
                        DsSwitch(d.negotiable, null, enabled = !state.submitting)
                    }
                    CalendarField(d.availableDates, !state.submitting, c) { dates -> vm.editDraft { it.copy(availableDates = dates) } }
                    Field("이용 수칙 (선택)", d.rules, c) { v -> vm.editDraft { it.copy(rules = v) } }
                }
                3 -> {
                    Headline("제공 권한 증빙을\n선택해 주세요", "증빙은 관리자 검수에만 쓰고 외부에 공개하지 않아요.", c)
                    ProviderChoiceField("증빙 종류", setOfNotNull(d.proofTypeCode), false,
                        proofTypes, c, !state.submitting,
                        onChecked = { code, selected -> vm.editDraft { it.copy(proofTypeCode = code.takeIf { selected }) } },
                        onClear = { vm.editDraft { it.copy(proofTypeCode = null) } })
                    state.detail?.let { ServerFilesSection(it, !state.submitting, c, vm) }
                    LocalAttachmentSection(state, c, vm, pickers, attachments)
                    Note(R.drawable.provider_ic_info, "검수 방식", "관리자가 주소·호실·면적·용도와 제공 권한을 확인해요.", c)
                }
                else -> {
                    Headline("제출 내용을\n확인해 주세요", "검수를 통과하면 탐색 목록과 지도에 공개돼요.", c)
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.surface).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Summary("공간 기본 정보", "${d.name} · ${d.area}㎡", c)
                        Summary("위치", listOf(d.address, d.buildingName, d.unitNumber).filter { it.isNotBlank() }.joinToString(" "), c)
                        Summary("건축물 용도", describeBuildingUse(d.buildingUseCode, d.buildingUseEtc, buildingUses.state), c)
                        Summary("보유 시설 (선택)", d.facilityCodes.takeIf { it.isNotEmpty() }
                            ?.joinToString(" · ") { describeProviderChoice(it, facilities.state) } ?: "선택 안 함", c)
                        Summary("최대 수용 인원", d.capacity.ifEmpty { null }?.let { "${countText(it)}명" } ?: "제한 없음", c)
                        Summary("빌려주는 비품", d.equipment.takeIf { it.isNotEmpty() }?.joinToString(" · ") { "${it.name.trim()} ${countText(it.quantity)}개" } ?: "없음", c)
                        Summary("가격 협의", if (d.negotiable) "협의 가능" else "정가로만 신청", c)
                        Summary("기본 요금 · 일정", "${d.pricePerDay.toIntOrNull()?.let(won::format) ?: "-"}원/일 · 이용 가능 날짜 ${d.availableDates.size}일", c)
                        state.detail?.let { Summary("저장된 첨부 자료", "제공 권한 증빙 ${it.proofs.size}건 · 현장 사진 ${it.photos.size}장", c) }
                        Summary("추가할 첨부 자료", "제공 권한 증빙 ${if (d.proof != null) 1 else 0}건 · 현장 사진 ${d.photos.size}장 · 업로드 전", c)
                    }
                    Text(if (state.serverBacked) "공간 정보를 저장한 뒤 사진·증빙을 차례로 업로드해요. 관리자가 검수 상태를 결정해요." else "검수 요청은 이 기기 안에서만 모의로 처리돼요.", style = DsType.caption, color = c.textSub)
                    if (state.attachmentBusy) Text("선택한 파일을 확인하고 있어요", style = DsType.caption, color = c.textSub)
                    state.uploadProgress?.let { Text("파일을 올리고 있어요 $it", style = DsType.caption, color = c.textSub) }
                    if (d.outcomeUnknown) UnknownOutcomeActions(!state.submitting, c, vm)
                }
            }
            if (compact) RegisterActions(state, step, c, vm, Modifier.padding(top = 4.dp))
        }
        if (!compact) RegisterActions(state, step, c, vm, Modifier.background(c.bg).padding(16.dp, 12.dp, 16.dp, 24.dp))
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CalendarField(dates: List<String>, enabled: Boolean, c: DsColors, onChange: (List<String>) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    Text("이용 가능 날짜 ${dates.size}일", style = DsType.label, color = c.text)
    Text(if (dates.isEmpty()) "설정된 날짜가 없어요" else dates.take(6).joinToString(" · ") + if (dates.size > 6) " …" else "",
        style = DsType.caption, color = c.textSub)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TextButton({ open = true }, enabled = enabled) { Text("기간으로 날짜 바꾸기") }
        TextButton({ onChange(emptyList()) }, enabled = enabled && dates.isNotEmpty()) { Text("날짜 모두 해제") }
    }
    if (open) {
        val today = LocalDate.now(ZoneId.of("Asia/Seoul"))
        val picker = rememberDateRangePickerState(selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean {
                val day = Instant.ofEpochMilli(utcTimeMillis).atZone(ZoneId.of("UTC")).toLocalDate()
                return day >= today && day <= today.plusYears(1)
            }
        })
        DatePickerDialog(onDismissRequest = { open = false }, confirmButton = {
            TextButton({
                val start = picker.selectedStartDateMillis; val end = picker.selectedEndDateMillis
                if (start != null && end != null) {
                    val from = Instant.ofEpochMilli(start).atZone(ZoneId.of("UTC")).toLocalDate()
                    val to = Instant.ofEpochMilli(end).atZone(ZoneId.of("UTC")).toLocalDate()
                    val selected = datesBetween(from, to)
                    if (selected.size <= MAX_AVAILABLE_DATES) { onChange(selected); open = false }
                }
            }, enabled = picker.selectedEndDateMillis != null) { Text("이 기간으로 교체") }
        }, dismissButton = { TextButton({ open = false }) { Text("취소") } }) {
            DateRangePicker(picker, Modifier.heightIn(max = 500.dp), showModeToggle = false)
        }
    }
}

/**
 * Error + primary/secondary buttons. Pinned below the scrolling body so a validation error is never off-screen,
 * except on short windows (landscape), where pinning would leave the body a sliver and so it scrolls with the content.
 */
@Composable
private fun RegisterActions(state: ProviderUiState, step: Int, c: DsColors, vm: ProviderViewModel, modifier: Modifier) =
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        state.draftError?.let { Text(it, style = DsType.captionMedium, color = c.danger, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
        val last = step == ProviderViewModel.LAST_STEP
        val geocodingOnStep0 = step == 0 && state.geocoding
        DsPrimaryButton(
            if (last) { if (state.serverBacked) "저장하고 첨부 업로드" else "검수 요청 (로컬 모의)" } else "다음",
            vm::nextStep,
            enabled = !state.submitting && !geocodingOnStep0 && !(state.attachmentBusy && step >= ProviderViewModel.ATTACHMENT_STEP) && !(last && state.draft.outcomeUnknown),
            loading = state.submitting || geocodingOnStep0,
        )
        val (ghost, action) = when {
            step == 0 -> (if (state.editing) "수정 그만두기" else "작성 중 나가기") to { vm.saveDraftAndExit() }
            last -> "첨부 자료 수정" to { vm.goToStep(3) }
            else -> "이전" to { vm.back(); Unit }
        }
        Btn(ghost, Color.Transparent, c.text, Modifier.fillMaxWidth(), 52, 14, DsType.heading, enabled = !state.submitting, onClick = action)
    }

@Composable
private fun Headline(title: String, sub: String, c: DsColors) = Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Text(title, style = DsType.display, color = c.text)
    Text(sub, style = DsType.body, color = c.textSub)
}

@Composable
private fun Note(@DrawableRes icon: Int, title: String, body: String, c: DsColors) =
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.surface).padding(14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(icon, 20)
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = DsType.captionMedium, color = c.text)
            Text(body, style = DsType.caption, color = c.textSub)
        }
    }

/**
 * 빌려주는 비품 (backend #48): name and quantity per row, in the provider's order. Replaces Figma REG-02's four provision
 * categories, which had no quantity to send.
 */
@Composable
private fun EquipmentRows(rows: List<EquipmentRow>, enabled: Boolean, c: DsColors, vm: ProviderViewModel) =
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("빌려주는 비품 (선택) ${rows.size} / $MAX_EQUIPMENT", style = DsType.captionMedium, color = c.textSub)
        rows.forEachIndexed { i, row ->
            // Keyed and edited by the row's local id: deleting a row keeps every other row's text, focus and cursor.
            key(row.id) {
                fun edit(change: (EquipmentRow) -> EquipmentRow) =
                    vm.editDraft { d -> d.copy(equipment = d.equipment.map { if (it.id == row.id) change(it) else it }) }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Over-long or non-digit text is refused by the VM with a visible error, never cut here.
                    Field("비품 ${i + 1} 이름", row.name, c, Modifier.weight(1f)) { v -> edit { it.copy(name = v) } }
                    Field("비품 ${i + 1} 수량", row.quantity, c, Modifier.width(112.dp), number = true, unit = NumberUnitTransformation("개")) { v ->
                        edit { it.copy(quantity = v) }
                    }
                    Box(Modifier.size(48.dp).clickable(enabled, role = Role.Button) { vm.editDraft { d -> d.copy(equipment = d.equipment.filterNot { it.id == row.id }) } }
                        .semantics { contentDescription = "비품 ${i + 1} 삭제" }, Alignment.Center) {
                        Text("삭제", style = CaptionBold, color = c.textSub)
                    }
                }
            }
        }
        if (rows.size < MAX_EQUIPMENT) {
            Btn("비품 추가", c.surfaceRaised, c.text, Modifier.fillMaxWidth(), border = c.line, enabled = enabled) {
                vm.editDraft { it.copy(equipment = it.equipment + EquipmentRow()) }
            }
        }
    }

/** A count as the server will store it: "007" is sent and read back as 7, so the summary shows 7. */
internal fun countText(digits: String): String = digits.toIntOrNull()?.toString() ?: digits

@Composable
private fun Summary(label: String, value: String, c: DsColors) = Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
    Text(label, style = DsType.caption, color = c.textSub)
    Text(value, style = DsType.bodyMedium, color = c.text)
}

/** v3/TextField (52dp) via core-ui DsTextField; [unit] renders e.g. "80㎡" while state stays digits (area: digits and a dot). */
@Composable
private fun Field(
    label: String, value: String, c: DsColors, modifier: Modifier = Modifier, number: Boolean = false, decimal: Boolean = false,
    unit: VisualTransformation = VisualTransformation.None, @DrawableRes trailing: Int? = null, enabled: Boolean = true, onChange: (String) -> Unit,
) = DsTextField(
    label, value, onChange, modifier,
    enabled = enabled,
    keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else if (number) KeyboardType.Number else KeyboardType.Text),
    visualTransformation = unit,
    trailing = trailing?.let { { Box(Modifier.padding(end = 8.dp)) { Icon(it, 20) } } },
)

/** Figma dashed 1.5dp outline (v3 dashed card / upload button). */
internal fun Modifier.dashedBorder(color: Color, radius: Dp) = drawBehind {
    val stroke = 1.5.dp.toPx()
    drawRoundRect(
        color, topLeft = Offset(stroke / 2, stroke / 2), size = Size(size.width - stroke, size.height - stroke),
        cornerRadius = CornerRadius(radius.toPx()), style = Stroke(stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))),
    )
}
// endregion
