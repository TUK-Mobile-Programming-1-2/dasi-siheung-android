package com.dasisiheung.android.feature.explore

import com.dasisiheung.android.core.ui.DsImage
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dasisiheung.android.core.data.LoadState
import com.dasisiheung.android.core.data.explore.Equipment
import com.dasisiheung.android.core.data.explore.EquipmentStatus
import com.dasisiheung.android.core.data.explore.Review
import com.dasisiheung.android.core.data.explore.Space
import com.dasisiheung.android.core.ui.Ds
import com.dasisiheung.android.core.ui.DsAvatar
import com.dasisiheung.android.core.ui.DsBottomCta
import com.dasisiheung.android.core.ui.DsBottomSheet
import com.dasisiheung.android.core.ui.DsButton
import com.dasisiheung.android.core.ui.DsButtonStyle
import com.dasisiheung.android.core.ui.DsDivider
import com.dasisiheung.android.core.ui.DsIcon
import com.dasisiheung.android.core.ui.DsRadius
import com.dasisiheung.android.core.ui.DsSkeleton
import com.dasisiheung.android.core.ui.DsSkeletonShape
import com.dasisiheung.android.core.ui.DsSpace
import com.dasisiheung.android.core.ui.DsNotFoundScreen
import com.dasisiheung.android.core.ui.DsErrorState
import com.dasisiheung.android.core.ui.DsSubScreen
import com.dasisiheung.android.core.ui.DsToastHost
import com.dasisiheung.android.core.ui.DsToastTone
import com.dasisiheung.android.core.ui.DsType
import com.dasisiheung.android.core.ui.LightDarkPreview
import com.dasisiheung.android.core.ui.PreviewTheme
import com.dasisiheung.android.core.ui.dsClickable
import com.dasisiheung.android.core.ui.dsLoadingSemantics
import com.dasisiheung.android.core.ui.rememberDsToastState
import com.dasisiheung.android.core.ui.R as UiR
import java.time.LocalDate

/** 공간 상세에서 나가는 길. */
data class SpaceDetailActions(
    val onBack: () -> Unit,
    val onReviews: () -> Unit,
    val onMap: () -> Unit,
    val onChat: (conversationId: String) -> Unit,
    val onApply: () -> Unit,
    /** '시설 및 비품 전체 n개 >' → 시설·비품 내역 화면. */
    val onEquipment: () -> Unit = {},
    /** 더보기(⋯) 시트의 '신고하기' → 신고 화면(02 공통 COM-07). */
    val onReport: (spaceId: String, title: String) -> Unit = { _, _ -> },
)

/** USR-03 공간 상세 (+ USR-03 공간 상세 12월 일정). 날짜 '변경'은 DateRangePicker를 연다. */
@Composable
fun SpaceDetailScreen(actions: SpaceDetailActions, viewModel: SpaceDetailViewModel = hiltViewModel()) {
    val space by viewModel.space.collectAsStateWithLifecycle()
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    val dates by viewModel.dates.collectAsStateWithLifecycle()
    val booked by viewModel.booked.collectAsStateWithLifecycle()
    val recentReviews by viewModel.recentReviews.collectAsStateWithLifecycle()
    val notFound by viewModel.notFound.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val messageIsError by viewModel.messageIsError.collectAsStateWithLifecycle()
    val context = LocalContext.current
    when (val s = space) {
        // 삭제·비공개된 공간(또는 잘못된 공유 링크): COM-404 없는 페이지.
        LoadState.Failed -> if (notFound) DsNotFoundScreen(
            topTitle = "공간 상세", onBack = actions.onBack,
            title = "공간을 찾을 수 없어요", message = "삭제되었거나 비공개된 공간이에요.",
        ) else DsSubScreen(title = "공간 상세", onBack = actions.onBack, scroll = false) {
            DsErrorState(
                title = "공간을 불러오지 못했어요",
                message = "네트워크 상태를 확인한 뒤 다시 시도해 주세요.",
                modifier = Modifier.weight(1f),
                onRetry = viewModel::retry,
                secondaryAction = {
                    DsButton("이전 화면으로", actions.onBack, Modifier.widthIn(max = 200.dp), style = DsButtonStyle.Ghost)
                },
            )
        }
        is LoadState.Loaded -> SpaceDetailContent(
            space = s.data,
            favorite = s.data.id in favorites,
            dates = dates,
            booked = booked,
            actions = actions.copy(
                onApply = { viewModel.startApply(); actions.onApply() },
                onMap = { viewModel.focusOnMap(); actions.onMap() },
            ),
            onDates = viewModel::setDates,
            onFavorite = viewModel::toggleFavorite,
            onShare = {
                val send = Intent(Intent.ACTION_SEND)
                    .setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, SpaceShareLink.shareText(s.data.id, s.data.name, s.data.address))
                runCatching { context.startActivity(Intent.createChooser(send, "공간 공유")) }
            },
            message = message,
            messageIsError = messageIsError,
            onMessageShown = viewModel::consumeMessage,
            recentReviews = recentReviews,
            onRetryReviews = viewModel::loadRecentReviews,
        )
        else -> SpaceDetailSkeleton()
    }
}

@Composable
internal fun SpaceDetailContent(
    space: Space,
    favorite: Boolean,
    dates: Pair<LocalDate, LocalDate>,
    booked: Set<LocalDate>,
    actions: SpaceDetailActions,
    onDates: (LocalDate, LocalDate) -> Unit,
    onFavorite: () -> Unit,
    onShare: () -> Unit,
    initialToast: String? = null,
    message: String? = null,
    messageIsError: Boolean = false,
    onMessageShown: () -> Unit = {},
    recentReviews: LoadState<List<Review>> = LoadState.Pending,
    onRetryReviews: () -> Unit = {},
) {
    val c = Ds.colors
    val toast = rememberDsToastState(initialToast)
    LaunchedEffect(message) {
        message?.let {
            toast.show(it, if (messageIsError) DsToastTone.Error else DsToastTone.Success)
            onMessageShown()
        }
    }
    var picking by rememberSaveable { mutableStateOf(false) }
    // 더보기(⋯) 시트(REPORT-ENTRY): 신고하기 · 닫기.
    var menuOpen by rememberSaveable { mutableStateOf(false) }
    // 사진을 눌렀을 때 크게 보는 화면. 눌린 사진 번호(없으면 닫힘).
    var viewerIndex by rememberSaveable { mutableStateOf<Int?>(null) }
    val (start, end) = dates
    val days = daysBetween(start, end)
    val allOpen = generateSequence(start) { it.plusDays(1) }.takeWhile { !it.isAfter(end) }.none { it in booked }

    Box(Modifier.fillMaxSize().background(c.bg)) {
        Column(Modifier.fillMaxSize()) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                // hero (사진 캐러셀). 사진이 없으면 한 칸짜리 '이미지 없음'.
                val photos: List<String?> = space.photoUrls.ifEmpty { listOf(null) }
                val pager = rememberPagerState { photos.size }
                Box(Modifier.fillMaxWidth().height(280.dp)) {
                    HorizontalPager(pager, Modifier.fillMaxSize()) { i ->
                        val hasPhoto = space.photoUrls.isNotEmpty()
                        DsImage(
                            photos[i],
                            Modifier.fillMaxSize().then(
                                if (hasPhoto) Modifier.dsClickable(onClick = { viewerIndex = i }, onClickLabel = "사진 크게 보기") else Modifier,
                            ),
                            contentDescription = "${space.name} 사진 ${i + 1}/${photos.size}",
                        )
                    }
                    Row(Modifier.fillMaxWidth().statusBarsPadding().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CircleButton(UiR.drawable.ic_back, "뒤로", actions.onBack)
                        Spacer(Modifier.weight(1f))
                        Box(Modifier.size(44.dp).clip(CircleShape).background(c.surfaceRaised), contentAlignment = Alignment.Center) {
                            FavButton(favorite, onFavorite, onPhoto = false, iconSize = 20.dp)
                        }
                        CircleButton(UiR.drawable.ic_share, "공유", onShare)
                        CircleButton(UiR.drawable.ic_more, "더보기", { menuOpen = true })
                    }
                    if (photos.size > 1) Pill("${pager.currentPage + 1} / ${photos.size}", PillTone.Shade, Modifier.align(Alignment.BottomEnd).padding(14.dp))
                }
                // title-block
                Column(Modifier.padding(horizontal = DsSpace.gutter).padding(top = 20.dp, bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { space.activities.forEach { Pill(it.shortLabel(), PillTone.Surface) } }
                    Text(space.name, style = DsType.titleL, color = c.text)
                    Row(
                        Modifier.heightIn(min = 32.dp).dsClickable(onClick = actions.onReviews, onClickLabel = "후기 보기"),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        DsIcon(UiR.drawable.ic_star_fill, tint = c.star, size = 16.dp)
                        Text("${space.rating}", style = DsType.labelBold, color = c.text)
                        Text("후기 ${space.reviewCount}개", style = DsType.captionStrong, color = c.textSub)
                        DsIcon(UiR.drawable.ic_right_14, tint = c.textSub, size = 14.dp)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        DsIcon(UiR.drawable.ic_pin, tint = c.textSub, size = 15.dp)
                        Text(space.address, style = DsType.caption, color = c.textSub)
                        Text("지도 보기", style = DsType.captionBold, color = c.text, modifier = Modifier.heightIn(min = 32.dp).dsClickable(onClick = actions.onMap).padding(top = 8.dp))
                    }
                    // key-facts
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(DsRadius.sm)).background(c.surface).padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        KeyFact("면적", "${space.areaM2}㎡", Modifier.weight(1f))
                        Box(Modifier.width(1.dp).height(28.dp).background(c.line))
                        KeyFact("수용 인원", space.capacityFact, Modifier.weight(1f))
                        Box(Modifier.width(1.dp).height(28.dp).background(c.line))
                        KeyFact("대관 단위", "${space.rentUnitDays}일", Modifier.weight(1f))
                    }
                }
                Band()
                Section("이전 이용 기록", action = "후기 전체보기", onAction = actions.onReviews) {
                    when (recentReviews) {
                        is LoadState.Loaded -> if (recentReviews.data.isEmpty()) {
                            Text("아직 공개된 이용 후기가 없어요.", style = DsType.body, color = c.textSub)
                        } else {
                            recentReviews.data.forEach { ReviewRow(it, preview = true) }
                        }
                        LoadState.Skeleton -> Box(Modifier.dsLoadingSemantics()) {
                            DsSkeleton(Modifier.fillMaxWidth().height(64.dp), DsSkeletonShape.Box)
                        }
                        LoadState.Failed -> DsErrorState(
                            title = "이용 기록을 불러오지 못했어요",
                            message = "연결 상태를 확인하고 다시 시도해 주세요.",
                            onRetry = onRetryReviews,
                        )
                        LoadState.Pending -> Unit
                    }
                }
                Band()
                // section · 이용 날짜 · 요금
                Section("이용 날짜 · 요금") {
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(DsRadius.sm)).border(1.dp, c.line, RoundedCornerShape(DsRadius.sm))
                            .dsClickable(onClick = { picking = true }, onClickLabel = "이용 날짜 변경").padding(horizontal = 17.dp, vertical = 18.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        DsIcon(UiR.drawable.ic_calendar, tint = c.text, size = 22.dp)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(formatDetailRange(start, end), style = DsType.labelBold, color = c.text)
                            Text(
                                if (allOpen) "${days}일 · 모두 예약 가능" else "${days}일 · 일부 날짜는 예약이 확정됐어요",
                                style = DsType.captionStrong, color = if (allOpen) c.success else c.warning,
                            )
                        }
                        Text("변경", style = DsType.captionStrong, color = c.textSub)
                        DsIcon(UiR.drawable.ic_right_14, tint = c.textSub, size = 14.dp)
                    }
                    Spacer(Modifier.height(14.dp))
                    PriceLine("1일 요금", space.pricePerUnit?.let(::formatWon) ?: "가격 문의")
                    DsDivider(Modifier.padding(vertical = 14.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${days}일 합계", style = DsType.caption, color = c.textSub, modifier = Modifier.weight(1f))
                        Text(space.pricePerUnit?.let { formatWon(it * days) } ?: "가격 문의", style = DsType.headingL, color = c.text)
                    }
                    if (space.negotiable) {
                        Spacer(Modifier.height(14.dp))
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(DsRadius.sm)).background(c.pointTint).padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Pill("금액 협의", PillTone.Point)
                            Text("신청서에서 희망 가격을 제안할 수 있어요", style = DsType.caption, color = c.text)
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Text("회색 날짜는 이미 예약이 확정된 날이에요. 같은 날짜 신청이 겹쳐도 접수되고, 제공자가 한 건을 승인하면 나머지는 자동 취소돼요.", style = DsType.caption, color = c.textSub)
                }
                Band()
                // section · 시설 및 비품
                Section("시설 및 비품", action = "전체 ${space.equipment.size}개", onAction = actions.onEquipment) {
                    space.equipment.forEachIndexed { i, e -> EquipmentRow(e, divider = i != space.equipment.lastIndex) }
                }
                Band()
                // section · 공간 제공자
                Section("공간 제공자") {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        DsAvatar(space.host.name.take(1), size = 48.dp, gradient = false)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(space.host.name, style = DsType.labelBold, color = c.text)
                            Text(space.host.responseNote, style = DsType.caption, color = c.textSub)
                        }
                        Box(
                            Modifier.heightIn(min = 40.dp).clip(CircleShape).border(1.dp, c.line, CircleShape)
                                .dsClickable(onClick = { actions.onChat(space.host.conversationId) }).padding(horizontal = 15.dp, vertical = 9.dp),
                            contentAlignment = Alignment.Center,
                        ) { Text("채팅하기", style = DsType.captionBold, color = c.text) }
                    }
                }
                Band()
                // section · 이용 수칙
                Section("이용 수칙") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        space.rules.forEach { r ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Box(Modifier.padding(top = 7.dp).size(4.dp).clip(CircleShape).background(c.textSub))
                                Text(r, style = DsType.caption, color = c.text)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
            // bottom-cta (고정): 가격 + 신청하기
            DsBottomCta {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f).padding(start = 4.dp)) {
                        PriceText(space.pricePerUnit, space.priceUnit, large = true)
                        if (space.negotiable) Text("금액 협의 가능", style = DsType.captionStrong, color = c.pointText)
                    }
                    DsButton("신청하기", actions.onApply, Modifier.width(176.dp))
                }
            }
        }
        DsToastHost(toast, bottomPadding = 100.dp)
    }

    if (picking) {
        DateRangeDialog(start, end, booked, onDismiss = { picking = false }, onConfirm = { s, e -> onDates(s, e); picking = false })
    }
    viewerIndex?.let { i ->
        PhotoViewerDialog(space.photoUrls, startIndex = i, title = space.name, onDismiss = { viewerIndex = null })
    }
    if (menuOpen) {
        DsBottomSheet(onDismiss = { menuOpen = false }, title = null) {
            SheetActionRow(UiR.drawable.ic_flag, "신고하기") {
                menuOpen = false
                actions.onReport(space.id, space.name)
            }
            Spacer(Modifier.height(12.dp))
            DsButton("닫기", { menuOpen = false }, style = DsButtonStyle.Secondary)
        }
    }
}

/** 사진 위 흰 동그라미 버튼(circle-btn, 44). */
@Composable
private fun CircleButton(icon: Int, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(44.dp).clip(CircleShape).background(Ds.colors.surfaceRaised).dsClickable(onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { DsIcon(icon, tint = Ds.colors.text, size = 20.dp) }
}

@Composable
private fun KeyFact(label: String, value: String, modifier: Modifier) {
    Column(modifier.semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = DsType.caption, color = Ds.colors.textSub)
        Text(value, style = DsType.labelBold, color = Ds.colors.text)
    }
}

/** 섹션 사이 회색 띠(divider-band, 8). */
@Composable
private fun Band() = Box(Modifier.fillMaxWidth().height(8.dp).background(Ds.colors.surface))

@Composable
private fun Section(title: String, action: String? = null, onAction: () -> Unit = {}, content: @Composable () -> Unit) {
    Column(Modifier.padding(horizontal = DsSpace.gutter).padding(top = 24.dp, bottom = 24.dp)) {
        SectionHead(title, action = action, onAction = onAction)
        Spacer(Modifier.height(if (action == null) 14.dp else 4.dp))
        content()
    }
}

@Composable
private fun PriceLine(label: String, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = DsType.caption, color = Ds.colors.textSub, modifier = Modifier.weight(1f))
        Text(value, style = DsType.captionStrong, color = Ds.colors.text)
    }
}

/** 시설 및 비품 한 줄. 상태 알약: 포함·추가 비용·직접 준비·정보 없음. */
@Composable
internal fun EquipmentRow(e: Equipment, divider: Boolean) {
    val c = Ds.colors
    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(e.name, style = DsType.labelBold, color = c.text)
            Text(e.note, style = DsType.caption, color = c.textSub)
        }
        val (bg, fg) = when (e.status) {
            EquipmentStatus.INCLUDED -> c.pointTint to c.pointText
            EquipmentStatus.EXTRA -> c.surface to c.text
            EquipmentStatus.BRING_OWN -> c.surface to c.textSub
            EquipmentStatus.UNKNOWN -> c.bg to c.textSub
        }
        Box(
            Modifier.clip(CircleShape).background(bg)
                .then(if (e.status == EquipmentStatus.UNKNOWN) Modifier.border(1.dp, c.line, CircleShape) else Modifier)
                .padding(horizontal = 10.dp, vertical = 4.dp),
        ) { Text(e.status.label, style = DsType.captionStrong, color = fg) }
    }
    if (divider) DsDivider()
}

/** 상세를 불러오는 동안(300ms 넘게 걸릴 때) 사진·제목 자리 스켈레톤. */
@Composable
private fun SpaceDetailSkeleton() {
    Column(Modifier.fillMaxSize().background(Ds.colors.bg).dsLoadingSemantics()) {
        DsSkeleton(Modifier.fillMaxWidth().height(280.dp), DsSkeletonShape.Box)
        Column(Modifier.padding(DsSpace.gutter), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            DsSkeleton(Modifier.width(90.dp).height(20.dp))
            DsSkeleton(Modifier.fillMaxWidth(0.8f).height(24.dp))
            DsSkeleton(Modifier.width(140.dp).height(14.dp))
            DsSkeleton(Modifier.fillMaxWidth().height(64.dp), DsSkeletonShape.Box)
        }
    }
}

// ── Preview ─────────────────────────────────────────────────
// 함수마다 Light·Dark 두 장이 나온다. 이름 옆 [ ]는 피그마 화면 이름이다.

private val previewDetailActions = SpaceDetailActions({}, {}, {}, {}, {})

@Composable
private fun SpaceDetailPreview(dates: Pair<LocalDate, LocalDate>) = PreviewTheme {
    SpaceDetailContent(previewSpace, false, dates, emptySet(), previewDetailActions, { _, _ -> }, {}, {})
}

/** [USR-03 공간 상세] */
@LightDarkPreview
@Composable
private fun SpaceDetailContentPreview() = SpaceDetailPreview(previewDates)

/** [USR-03 공간 상세 12월 일정] 정의서: 달력은 이번 달과 다음 달 두 달만 보여 준다 */
@LightDarkPreview
@Composable
private fun SpaceDetailDecemberPreview() = SpaceDetailPreview(previewDecDates)

/** 공간 상세 - 전체 길이 (시설·제공자·이용 수칙까지) */
@androidx.compose.ui.tooling.preview.Preview(name = "Light · 전체", showBackground = true, widthDp = 360, heightDp = 1620)
@Composable
private fun SpaceDetailFullPreview() = SpaceDetailPreview(previewDates)

/** 공간 상세 - 불러오는 중 (피그마에 없음, 로딩 정책 스켈레톤) */
@LightDarkPreview
@Composable
private fun SpaceDetailSkeletonPreview() = PreviewTheme { SpaceDetailSkeleton() }
