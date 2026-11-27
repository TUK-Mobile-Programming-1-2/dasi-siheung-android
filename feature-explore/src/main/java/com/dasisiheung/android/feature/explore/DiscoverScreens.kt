package com.dasisiheung.android.feature.explore

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dasisiheung.android.core.data.LoadState
import com.dasisiheung.android.core.data.explore.ActivityType
import com.dasisiheung.android.core.data.explore.InboxItem
import com.dasisiheung.android.core.data.explore.InboxKind
import com.dasisiheung.android.core.data.explore.Region
import com.dasisiheung.android.core.data.explore.Review
import com.dasisiheung.android.core.data.explore.ReviewSort
import com.dasisiheung.android.core.data.explore.ReviewSummary
import com.dasisiheung.android.core.data.explore.ThemeArea
import com.dasisiheung.android.core.ui.Ds
import com.dasisiheung.android.core.ui.DsAvatar
import com.dasisiheung.android.core.ui.DsChip
import com.dasisiheung.android.core.ui.DsDivider
import com.dasisiheung.android.core.ui.DsIcon
import com.dasisiheung.android.core.ui.DsInputField
import com.dasisiheung.android.core.ui.DsRadius
import com.dasisiheung.android.core.ui.DsSkeletonListRow
import com.dasisiheung.android.core.ui.DsSpace
import com.dasisiheung.android.core.ui.DsSubScreen
import com.dasisiheung.android.core.ui.DsToastHost
import com.dasisiheung.android.core.ui.DsTopBar
import com.dasisiheung.android.core.ui.DsType
import com.dasisiheung.android.core.ui.DsErrorState
import com.dasisiheung.android.core.ui.LightDarkPreview
import com.dasisiheung.android.core.ui.PreviewTheme
import com.dasisiheung.android.core.ui.dsClickable
import com.dasisiheung.android.core.ui.dsLoadingSemantics
import com.dasisiheung.android.core.ui.DsToastTone
import com.dasisiheung.android.core.ui.rememberDsToastState
import com.dasisiheung.android.core.ui.R as UiR

// ── USR-07 상권 테마 추천 ───────────────────────────────────

/** USR-07 상권 테마 추천. 목적을 고르면 비슷한 업종이 모인 상권과 빈 상가를 보여 준다. */
@Composable
fun ThemeScreen(onBack: () -> Unit, onOpenArea: (Region) -> Unit, viewModel: ThemeViewModel = hiltViewModel()) {
    val activity by viewModel.activity.collectAsStateWithLifecycle()
    val themes by viewModel.themes.collectAsStateWithLifecycle()
    ThemeContent(
        activity, themes, onBack, onSelect = viewModel::select,
        onOpenArea = { viewModel.openArea(it); onOpenArea(it) },
        onRetry = viewModel::retry,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ThemeContent(
    activity: ActivityType,
    themes: LoadState<List<ThemeArea>>,
    onBack: () -> Unit,
    onSelect: (ActivityType) -> Unit,
    onOpenArea: (Region) -> Unit,
    onRetry: (() -> Unit)? = null,
) {
    val c = Ds.colors
    DsSubScreen(title = "상권 테마 추천", onBack = onBack) {
        Spacer(Modifier.height(8.dp))
        Text("어떤 활동을 계획하고 있나요?", style = DsType.display, color = c.text)
        Spacer(Modifier.height(4.dp))
        Text("목적을 고르면 비슷한 업종이 모인 상권과 빈 상가를 추천해요.", style = DsType.body, color = c.textSub)
        Spacer(Modifier.height(16.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ActivityType.entries.forEach { a -> DsChip(a.label, a == activity, { onSelect(a) }) }
        }
        Spacer(Modifier.height(20.dp))
        when (themes) {
            is LoadState.Loaded -> {
                Text("${activity.label}에 맞는 상권 ${themes.data.size}곳", style = DsType.heading, color = c.text)
                // 서버 검색에는 상권 테마 필터가 없어(목적 필터는 여러 테마를 묶는다) 카드는 생활권 단위로 연결된다.
                Text("카드를 누르면 같은 생활권의 공간 전체를 보여 드려요. 상권 테마로만 거르지는 못해요.", style = DsType.caption, color = c.textSub)
                Spacer(Modifier.height(12.dp))
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    themes.data.forEach { t -> ThemeCard(t) { onOpenArea(t.region) } }
                }
            }
            LoadState.Skeleton -> Column(Modifier.dsLoadingSemantics(), verticalArrangement = Arrangement.spacedBy(16.dp)) { repeat(2) { SkeletonSpaceCard() } }
            LoadState.Failed -> DsErrorState(
                title = "추천 상권을 불러오지 못했어요",
                message = "잠시 뒤 다시 시도해 주세요.",
                onRetry = onRetry,
            )
            LoadState.Pending -> Unit
        }
        Spacer(Modifier.height(24.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ThemeCard(t: ThemeArea, onOpen: () -> Unit) {
    val c = Ds.colors
    val shape = RoundedCornerShape(DsRadius.card)
    Column(Modifier.fillMaxWidth().clip(shape).border(1.dp, c.line, shape).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(t.name, style = DsType.headingL, color = c.text, modifier = Modifier.weight(1f))
            Pill("빈 상가 ${t.vacantCount}곳", PillTone.Surface)
        }
        Text("${t.region.label} · ${t.nearby}", style = DsType.caption, color = c.textSub)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            t.tags.forEach { Pill(it, PillTone.Surface) }
        }
        Text(t.description, style = DsType.body, color = c.text)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(t.priceRange, style = DsType.bodyStrong, color = c.text, modifier = Modifier.weight(1f))
            Row(Modifier.heightIn(min = 48.dp).dsClickable(onClick = onOpen), verticalAlignment = Alignment.CenterVertically) {
                Text("공간 보기", style = DsType.captionBold, color = c.pointText)
                DsIcon(UiR.drawable.ic_right_14, tint = c.pointText, size = 14.dp)
            }
        }
    }
}

// ── USR-08 이용 후기 목록 ───────────────────────────────────

@Composable
fun ReviewsScreen(onBack: () -> Unit, viewModel: ReviewsViewModel = hiltViewModel()) {
    val space by viewModel.space.collectAsStateWithLifecycle()
    val summary by viewModel.summary.collectAsStateWithLifecycle()
    val sort by viewModel.sort.collectAsStateWithLifecycle()
    val reviews by viewModel.reviews.collectAsStateWithLifecycle()
    ReviewsContent(space?.name.orEmpty(), summary, sort, reviews, onBack, onSort = viewModel::setSort, onRetry = viewModel::retry)
}

@Composable
internal fun ReviewsContent(
    spaceName: String,
    summary: ReviewSummary?,
    sort: ReviewSort,
    reviews: LoadState<List<Review>>,
    onBack: () -> Unit,
    onSort: (ReviewSort) -> Unit,
    onRetry: (() -> Unit)? = null,
) {
    val c = Ds.colors
    var activity by rememberSaveable { mutableStateOf<ActivityType?>(null) }
    var keyword by rememberSaveable { mutableStateOf("") }
    DsSubScreen(title = "이용 후기", onBack = onBack) {
        Spacer(Modifier.height(8.dp))
        Text(spaceName, style = DsType.caption, color = c.textSub)
        Spacer(Modifier.height(16.dp))
        if (summary != null) ReviewSummaryCard(summary)
        Spacer(Modifier.height(16.dp))
        if (reviews is LoadState.Loaded && reviews.data.isNotEmpty()) {
            DsInputField(keyword, { keyword = it }, label = "후기 검색", placeholder = "예: 커피")
            Spacer(Modifier.height(12.dp))
            val activities = reviews.data.mapNotNull { it.activity }.toSet()
            if (activities.isNotEmpty()) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DsChip("전체 활동", activity == null, { activity = null })
                    ActivityType.entries.filter { it in activities }.forEach { option ->
                        DsChip(option.reviewLabel, activity == option, { activity = option })
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ReviewSort.entries.forEach { s -> DsChip(s.label, s == sort, { onSort(s) }) }
        }
        when (reviews) {
            is LoadState.Loaded -> {
                val visible = visibleSpaceReviews(reviews.data, activity, keyword, sort)
                if (visible.isEmpty()) {
                    Text(
                        if (reviews.data.isEmpty()) "아직 후기가 없어요." else "조건에 맞는 후기가 없어요.",
                        style = DsType.body, color = c.textSub, modifier = Modifier.padding(vertical = 24.dp),
                    )
                }
                visible.forEach { ReviewRow(it) }
            }
            LoadState.Skeleton -> Column(Modifier.padding(top = 16.dp).dsLoadingSemantics(), verticalArrangement = Arrangement.spacedBy(20.dp)) { repeat(3) { DsSkeletonListRow(avatar = 36.dp) } }
            LoadState.Failed -> DsErrorState(
                title = "후기를 불러오지 못했어요",
                message = "연결 상태를 확인하고 다시 시도해 주세요.",
                onRetry = onRetry,
            )
            LoadState.Pending -> Unit
        }
        Spacer(Modifier.height(24.dp))
    }
}

/** 평균 별점 + 점수별 막대. */
@Composable
private fun ReviewSummaryCard(s: ReviewSummary) {
    val c = Ds.colors
    val avgText = String.format(java.util.Locale.US, "%.1f", s.average)
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(DsRadius.card)).background(c.surface).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.width(96.dp).semantics(mergeDescendants = true) { contentDescription = "평균 별점 $avgText, 후기 ${s.count}개" }, horizontalAlignment = Alignment.CenterHorizontally) {
            Text(avgText, style = DsType.display, color = c.text)
            val filledCount = if (s.count > 0) kotlin.math.round(s.average).toInt().coerceIn(0, 5) else 0
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                for (index in 1..5) {
                    val filled = index <= filledCount
                    DsIcon(
                        if (filled) UiR.drawable.ic_star_fill else UiR.drawable.ic_star,
                        tint = if (filled) c.star else c.lineStrong,
                        size = 13.dp,
                    )
                }
            }
            Text("후기 ${s.count}개", style = DsType.caption, color = c.textSub)
        }
        Column(Modifier.weight(1f).padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            // 막대 길이 = 그 점수 후기 수 / 전체 후기 수.
            val total = s.count.coerceAtLeast(1)
            (5 downTo 1).forEach { score ->
                val n = s.distribution[score] ?: 0
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${score}점", style = DsType.caption, color = c.textSub, modifier = Modifier.width(24.dp))
                    Box(Modifier.weight(1f).height(6.dp).clip(CircleShape).background(c.line)) {
                        if (n > 0) Box(Modifier.fillMaxWidth(n / total.toFloat()).height(6.dp).clip(CircleShape).background(c.star))
                    }
                    Text("$n", style = DsType.caption, color = c.textSub, modifier = Modifier.width(16.dp))
                }
            }
        }
    }
}

private val ActivityType.reviewLabel: String
    get() = if (this == ActivityType.POPUP) "팝업" else label

@Composable
internal fun ReviewRow(r: Review, preview: Boolean = false) {
    val c = Ds.colors
    val author = r.author.ifBlank { "이용자" }
    val meta = listOfNotNull(
        r.activity?.reviewLabel,
        r.usagePeriod?.let { "이용 $it" },
        r.date.takeIf { it.isNotBlank() && (!preview || r.usagePeriod == null) },
    ).joinToString(" · ")
    Column(Modifier.fillMaxWidth().padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            DsAvatar(author.take(1), size = 36.dp, gradient = false)
            Column(Modifier.weight(1f)) {
                Text(author, style = DsType.labelBold, color = c.text)
                if (meta.isNotEmpty()) Text(meta, style = DsType.caption, color = c.textSub)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                DsIcon(UiR.drawable.ic_star, tint = c.star, size = 14.dp)
                Text("${r.rating}", style = DsType.captionBold, color = c.text)
            }
        }
        Text(r.text, style = DsType.body, color = c.text, maxLines = if (preview) 3 else Int.MAX_VALUE, overflow = TextOverflow.Ellipsis)
        if (r.hasPhotoRecord) Pill("전후 사진 기록 있음", PillTone.Surface)
        if (!preview && !r.reply.isNullOrBlank()) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(DsRadius.sm)).background(c.surface).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text("제공자 답글", style = DsType.captionBold, color = c.text)
                Text(r.reply.orEmpty(), style = DsType.caption, color = c.textSub)
            }
        }
        Spacer(Modifier.height(6.dp))
        DsDivider()
    }
}

// ── NOTI-01 알림 ────────────────────────────────────────────

@Composable
fun InboxScreen(onBack: () -> Unit, onOpen: (InboxItem) -> Unit, viewModel: InboxViewModel = hiltViewModel()) {
    val items by viewModel.items.collectAsStateWithLifecycle()
    val notice by viewModel.notice.collectAsStateWithLifecycle()
    val toast = rememberDsToastState()
    LaunchedEffect(notice) { notice?.let { toast.show(it, DsToastTone.Error); viewModel.noticeShown() } }
    Box(Modifier.fillMaxSize()) {
        InboxContent(
            items = items,
            onBack = onBack,
            onOpen = { item ->
                viewModel.markRead(item)
                onOpen(item)
            },
            onMarkAllRead = viewModel::markAllRead,
            onRetry = viewModel::reload,
        )
        // 읽음 처리 실패 안내: 하단 탭바 위.
        DsToastHost(toast, bottomPadding = 16.dp)
    }
}

@Composable
internal fun InboxContent(
    items: LoadState<List<InboxItem>>,
    onBack: () -> Unit,
    onOpen: (InboxItem) -> Unit,
    onMarkAllRead: () -> Unit = {},
    onRetry: () -> Unit = {},
) {
    val c = Ds.colors
    val hasUnread = (items as? LoadState.Loaded)?.data?.any { it.unread } == true
    Column(Modifier.fillMaxSize().background(c.bg)) {
        DsTopBar(
            title = "알림",
            onBack = onBack,
            actions = {
                if (hasUnread) {
                    Text(
                        "모두 읽음",
                        style = DsType.captionStrong,
                        color = c.pointText,
                        modifier = Modifier
                            .clip(RoundedCornerShape(DsRadius.sm))
                            .dsClickable(onClick = onMarkAllRead)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                    )
                }
            },
        )
        when (items) {
            is LoadState.Loaded -> if (items.data.isEmpty()) {
                Text("새 알림이 없어요.", style = DsType.body, color = c.textSub, modifier = Modifier.padding(DsSpace.gutter))
            } else LazyColumn {
                items(items.data, key = { it.id }) { InboxRow(it) { onOpen(it) } }
            }
            LoadState.Skeleton -> Column(Modifier.padding(DsSpace.gutter).dsLoadingSemantics(), verticalArrangement = Arrangement.spacedBy(20.dp)) { repeat(5) { DsSkeletonListRow(avatar = 40.dp) } }
            LoadState.Failed -> DsErrorState(
                title = "알림을 불러오지 못했어요",
                message = "연결 상태를 확인하고 다시 시도해 주세요.",
                modifier = Modifier.padding(horizontal = DsSpace.gutter),
                onRetry = onRetry,
            )
            LoadState.Pending -> Unit
        }
    }
}

/** 알림 한 줄. 안 읽은 알림은 color/surface 바탕. */
@Composable
private fun InboxRow(item: InboxItem, onClick: () -> Unit) {
    val c = Ds.colors
    val icon = when (item.kind) {
        InboxKind.CONFIRMED -> UiR.drawable.ic_check
        InboxKind.MESSAGE -> UiR.drawable.ic_chat
        InboxKind.REJECTED, InboxKind.AUTO_CANCELED -> UiR.drawable.ic_close
        InboxKind.REVIEW_REQUEST -> UiR.drawable.ic_star
        InboxKind.PRICE_CHANGED, InboxKind.PRICE_OFFER -> UiR.drawable.ic_bell
    }
    Column(Modifier.fillMaxWidth().background(if (item.unread) c.surface else c.bg).dsClickable(onClick = onClick)) {
        Row(
            Modifier.padding(horizontal = DsSpace.gutter, vertical = 14.dp).semantics(mergeDescendants = true) { if (item.unread) contentDescription = "안 읽음" },
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(if (item.unread) c.bg else c.surface), contentAlignment = Alignment.Center) {
                DsIcon(icon, tint = c.text, size = 20.dp)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(item.title, style = DsType.labelBold, color = c.text, modifier = Modifier.weight(1f))
                    Text(item.time, style = DsType.caption, color = c.textSub)
                }
                Text(item.body, style = DsType.caption, color = c.textSub)
            }
        }
        DsDivider()
    }
}

// ── Preview ─────────────────────────────────────────────────
// 함수마다 Light·Dark 두 장이 나온다. 이름 옆 [ ]는 피그마 화면 이름이다.

/** [USR-07 상권 테마 추천] */
@LightDarkPreview
@Composable
private fun ThemePreview() = PreviewTheme {
    ThemeContent(ActivityType.POPUP, LoadState.Loaded(previewThemes.getValue(ActivityType.POPUP)), {}, {}, {})
}

/** [USR-08 이용 후기 목록] */
@LightDarkPreview
@Composable
private fun ReviewsPreview() = PreviewTheme {
    ReviewsContent(previewSpace.name, previewReviewSummary, ReviewSort.LATEST, LoadState.Loaded(previewReviews), {}, {})
}

/** [NOTI-01 알림] */
@LightDarkPreview
@Composable
private fun InboxPreview() = PreviewTheme { InboxContent(LoadState.Loaded(previewInbox), {}, {}) }
