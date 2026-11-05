package com.dasisiheung.android.feature.community

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.border
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dasisiheung.android.core.data.LoadState
import com.dasisiheung.android.core.data.community.FeedFilter
import com.dasisiheung.android.core.data.community.Post
import com.dasisiheung.android.core.data.community.PostCategory
import com.dasisiheung.android.core.data.community.TradeType
import com.dasisiheung.android.core.data.explore.Region
import com.dasisiheung.android.core.ui.Ds
import com.dasisiheung.android.core.ui.DsBottomSheet
import com.dasisiheung.android.core.ui.DsButton
import com.dasisiheung.android.core.ui.DsButtonStyle
import com.dasisiheung.android.core.ui.DsChip
import com.dasisiheung.android.core.ui.DsDivider
import com.dasisiheung.android.core.ui.DsHeroIcon
import com.dasisiheung.android.core.ui.DsIcon
import com.dasisiheung.android.core.ui.DsIconButton
import com.dasisiheung.android.core.ui.DsSheetOption
import com.dasisiheung.android.core.ui.DsSpace
import com.dasisiheung.android.core.ui.DsType
import com.dasisiheung.android.core.ui.LightDarkPreview
import com.dasisiheung.android.core.ui.PreviewTheme
import com.dasisiheung.android.core.ui.dsClickable
import com.dasisiheung.android.core.ui.dsLoadingSemantics
import com.dasisiheung.android.core.ui.R as UiR

/** 동네생활 피드에서 나가는 길. */
data class FeedActions(
    val onNotifications: () -> Unit,
    val onSearch: () -> Unit,
    val onPost: (String) -> Unit,
    /** 글쓰기. 지금 고른 분류(전체면 null)를 넘겨 글쓰기 분류의 처음 값으로 쓴다. */
    val onWrite: (PostCategory?) -> Unit,
)

/**
 * COMM-01 동네생활 피드. 분류 칩별로 상태가 4개 더 있다(거래·대여 · 네트워킹·공동 기획 · 상권 정보(글 없음) · 견적 요청).
 * '전체'는 사진 썸네일이 있는 피드, 분류를 고르면 글자 위주 피드로 그린다(시안이 두 모양이다).
 * 탭 루트라 하단 탭바가 보인다(탭바는 앱 Scaffold가 그린다).
 */
@Composable
fun FeedScreen(actions: FeedActions, viewModel: FeedViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    FeedContent(
        state = state, filter = filter, neighborhood = viewModel.neighborhood, actions = actions,
        onCategory = viewModel::selectCategory,
        onTradeType = viewModel::selectTradeType,
        onRegion = viewModel::selectRegion,
        onReload = viewModel::reload,
        onLoadMore = viewModel::loadMore,
    )
}

@Composable
internal fun FeedContent(
    state: FeedState,
    filter: FeedFilter,
    neighborhood: String,
    actions: FeedActions,
    onCategory: (PostCategory?) -> Unit,
    onTradeType: (TradeType?) -> Unit,
    onRegion: (Region?) -> Unit,
    onReload: () -> Unit,
    onLoadMore: () -> Unit,
    initialRegionSheet: Boolean = false,
) {
    val c = Ds.colors
    val all = filter.category == null
    var regionSheet by rememberSaveable { mutableStateOf(initialRegionSheet) }
    val listState = rememberLazyListState()

    // 끝에서 3개 남았을 때 다음 페이지를 부른다(정의서 로딩 정책 · 구현 메모: 리스트 끝 도달 시 자동).
    val nearEnd by remember {
        derivedStateOf { (listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) >= listState.layoutInfo.totalItemsCount - 3 }
    }
    LaunchedEffect(nearEnd, state.items.size) { if (nearEnd && !state.moreFailed) onLoadMore() }
    // 구현 메모: 스크롤을 내리면 글쓰기 버튼이 아이콘만 남게 줄어든다.
    val fabExpanded by remember { derivedStateOf { listState.firstVisibleItemIndex == 0 } }

    Box(Modifier.fillMaxSize().background(c.bg)) {
        Column(Modifier.fillMaxSize()) {
            if (all) {
                FeedMainHeader(
                    regionLabel = filter.region?.label ?: neighborhood,
                    onRegion = { regionSheet = true },
                    onSearch = actions.onSearch,
                    onNotifications = actions.onNotifications,
                )
            } else {
                FeedHomeTopBar(onNotifications = actions.onNotifications)
            }
            LazyColumn(Modifier.weight(1f), state = listState, contentPadding = PaddingValues(bottom = 88.dp)) {
                item(key = "chips") {
                    if (all) MainCategoryChips(onCategory) else CategoryChips(filter.category, onCategory)
                }
                if (filter.category == PostCategory.TRADE) item(key = "trade-filter") {
                    Column(Modifier.padding(horizontal = DsSpace.gutter)) {
                        TradeSubFilter(filter.tradeType, onTradeType)
                        InfoNote(
                            "결제·배송 기능은 없어요. 거래는 앱 밖에서 직접 협의해요.",
                            UiR.drawable.ic_info_18, iconSize = 18.dp, corner = 14.dp,
                        )
                    }
                }
                if (all) item(key = "trade-note") {
                    InfoNote(
                        "결제·배송 없이 앱 밖에서 직접 협의해요. 불법·위험 물품은 올릴 수 없어요.",
                        UiR.drawable.ic_info, iconSize = 16.dp, corner = 12.dp,
                        modifier = Modifier.padding(horizontal = DsSpace.gutter).padding(bottom = 4.dp),
                    )
                }
                when (state.first) {
                    LoadState.Pending -> Unit
                    LoadState.Skeleton -> item(key = "skeleton") {
                        Column(Modifier.padding(horizontal = DsSpace.gutter).dsLoadingSemantics()) { repeat(4) { SkeletonPostRow() } }
                    }
                    LoadState.Failed -> item(key = "failed") {
                        FeedMessage(
                            UiR.drawable.ic_wifi_off, c.danger, c.surface,
                            "게시글을 불러오지 못했어요", "네트워크 상태를 확인한 뒤 다시 시도해 주세요.",
                        ) { DsButton("다시 불러오기", onReload, Modifier.widthIn(max = 200.dp)) }
                    }
                    is LoadState.Loaded -> {
                        if (state.items.isEmpty()) {
                            item(key = "empty") {
                                val (title, message) = emptyCopy(filter.category)
                                FeedMessage(UiR.drawable.ic_nav_community, c.point, c.pointTint, title, message) {
                                    DsButton("첫 글 쓰기", { actions.onWrite(filter.category) }, Modifier.width(200.dp), style = DsButtonStyle.Secondary)
                                }
                            }
                        } else {
                            itemsIndexed(state.items, key = { _, p -> p.id }) { i, p ->
                                Column(Modifier.padding(horizontal = DsSpace.gutter)) {
                                    if (all) {
                                        MainPostRow(p) { actions.onPost(p.id) }
                                        // 전체 피드는 마지막 글 아래 구분선이 없다.
                                        if (i < state.items.lastIndex || state.hasMore) DsDivider()
                                    } else {
                                        CategoryPostRow(p) { actions.onPost(p.id) }
                                        DsDivider()
                                    }
                                }
                            }
                            if (state.loadingMore) item(key = "more") {
                                Text(
                                    "다음 게시글을 불러오는 중…", style = DsType.caption, color = c.textSub, textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 24.dp),
                                )
                            }
                            if (state.moreFailed) item(key = "more-failed") {
                                Column(
                                    Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text("다음 게시글을 불러오지 못했어요", style = DsType.caption, color = c.textSub)
                                    DsButton("다시 시도", onLoadMore, Modifier.width(160.dp), style = DsButtonStyle.Secondary)
                                }
                            }
                        }
                    }
                }
            }
        }
        WriteFab(
            style = if (all) WriteFabStyle.Dark else WriteFabStyle.Point,
            expanded = fabExpanded,
            onClick = { actions.onWrite(filter.category) },
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = DsSpace.gutter, bottom = DsSpace.gutter),
        )
    }

    if (regionSheet) {
        DsBottomSheet(onDismiss = { regionSheet = false }, title = "동네 고르기") {
            DsSheetOption("전체", filter.region == null, onClick = { onRegion(null); regionSheet = false })
            Region.entries.forEach { r ->
                DsSheetOption(r.label, filter.region == r, onClick = { onRegion(r); regionSheet = false })
            }
        }
    }
}

/** 분류별 빈 화면 문구. 시안에는 상권 정보만 있어 나머지 분류는 같은 틀로 맞췄다. */
private fun emptyCopy(category: PostCategory?): Pair<String, String> = when (category) {
    PostCategory.LOCAL_INFO -> "아직 상권 정보 글이 없어요" to "유동 인구, 새로 생긴 가게, 행사 소식처럼\n동네 상권 이야기를 처음으로 남겨 보세요."
    null -> "아직 동네생활 글이 없어요" to "동네 창작자·제공자와 나누고 싶은 소식을\n처음으로 남겨 보세요."
    else -> "아직 ${category.label} 글이 없어요" to "동네 창작자·제공자와 나누고 싶은 소식을\n처음으로 남겨 보세요."
}

/** 전체 피드 머리(header): 동네생활 + 내 동네 ▾ · 검색 · 알림. */
@Composable
private fun FeedMainHeader(regionLabel: String, onRegion: () -> Unit, onSearch: () -> Unit, onNotifications: () -> Unit) {
    val c = Ds.colors
    Row(
        Modifier.fillMaxWidth().background(c.bg).statusBarsPadding().padding(start = DsSpace.gutter, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("동네생활", style = DsType.display, color = c.text)
        Spacer(Modifier.width(8.dp))
        Row(
            Modifier.heightIn(min = 48.dp).dsClickable(onClick = onRegion, onClickLabel = "동네 바꾸기"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(regionLabel, style = DsType.label, color = c.textSub)
            DsIcon(UiR.drawable.ic_chevron_down_14, tint = c.textSub, size = 16.dp)
        }
        Spacer(Modifier.weight(1f))
        DsIconButton(UiR.drawable.ic_search, contentDescription = "검색", onClick = onSearch, iconSize = 22.dp)
        DsIconButton(UiR.drawable.ic_bell, contentDescription = "알림", onClick = onNotifications, iconSize = 22.dp)
    }
}

/** 분류 피드 머리: v3/TopBar Type=Home(제목 · 알림). */
@Composable
private fun FeedHomeTopBar(onNotifications: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(Ds.colors.bg).statusBarsPadding().height(56.dp).padding(start = DsSpace.gutter, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("동네생활", style = DsType.title, color = Ds.colors.text, modifier = Modifier.weight(1f))
        DsIconButton(UiR.drawable.ic_bell, contentDescription = "알림", onClick = onNotifications)
    }
}

/** 전체 피드 분류 칩(pill): Caption 12, 선택 칩만 진한 배경. 가로 스크롤. */
@Composable
private fun MainCategoryChips(onCategory: (PostCategory?) -> Unit) {
    val c = Ds.colors
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = DsSpace.gutter, end = DsSpace.gutter, bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        (listOf<PostCategory?>(null) + PostCategory.entries).forEach { cat ->
            val selected = cat == null
            Box(
                Modifier.heightIn(min = 38.dp).clip(CircleShape)
                    .background(if (selected) c.text else c.surfaceRaised)
                    .then(if (selected) Modifier else Modifier.border(1.dp, c.line, CircleShape))
                    .selectable(selected = selected, onClick = { onCategory(cat) }, role = Role.Tab)
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(cat?.label ?: "전체", style = if (selected) DsType.captionBold else DsType.captionStrong, color = if (selected) c.bg else c.text)
            }
        }
    }
}

/** 분류 피드 칩: v3/Chip(40). */
@Composable
private fun CategoryChips(selected: PostCategory?, onCategory: (PostCategory?) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = DsSpace.gutter, end = DsSpace.gutter, top = 4.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        (listOf<PostCategory?>(null) + PostCategory.entries).forEach { cat ->
            DsChip(cat?.label ?: "전체", cat == selected, { onCategory(cat) })
        }
    }
}

/** 거래·대여 하위 필터(seg · 전체/양도/대여/구함): 선택은 color/point-tint 바탕 + color/point-text. */
@Composable
private fun TradeSubFilter(selected: TradeType?, onSelect: (TradeType?) -> Unit) {
    val c = Ds.colors
    Row(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        (listOf<TradeType?>(null) + TradeType.entries).forEach { t ->
            val on = t == selected
            Box(
                Modifier.heightIn(min = 36.dp).clip(CircleShape)
                    .background(if (on) c.pointTint else c.bg)
                    .selectable(selected = on, onClick = { onSelect(t) }, role = Role.Tab)
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(t?.label ?: "전체", style = DsType.label, color = if (on) c.pointText else c.textSub)
            }
        }
    }
}

/** 전체 피드 글 한 줄: 분류·거래 방식·지역 / 제목 / 요약 / 글쓴이 · 시간 · 댓글 수 + 오른쪽 썸네일(84). */
@Composable
private fun MainPostRow(post: Post, onClick: () -> Unit) {
    val c = Ds.colors
    Row(
        Modifier.fillMaxWidth().dsClickable(onClick = onClick).padding(vertical = 18.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                PostTag(post.category.label)
                post.tradeType?.let { TradeTag(it.label) }
                post.region?.let { Text(it.label, style = DsType.caption, color = c.textSub) }
            }
            Text(post.title, style = DsType.bodyBold, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (post.summary.isNotBlank()) Text(post.summary, style = DsType.caption, color = c.textSub, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(Modifier.padding(top = 2.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(post.author, style = DsType.captionStrong, color = c.textSub)
                Text("·", style = DsType.caption, color = c.textSub)
                Text(post.postedAgo, style = DsType.caption, color = c.textSub)
                Spacer(Modifier.width(4.dp))
                Row(
                    Modifier.semantics(mergeDescendants = true) { contentDescription = "댓글 ${post.commentCount}개" },
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    DsIcon(UiR.drawable.ic_chat_18, tint = c.textSub, size = 13.dp)
                    Text("${post.commentCount}", style = DsType.captionStrong, color = c.textSub)
                }
            }
        }
        if (post.emoji != null && post.placeholder != null) PostThumb(post.emoji!!, post.placeholder!!, 84.dp)
    }
}

/** 분류 피드 글 한 줄: 지역·꼬리표 / 제목(Heading) / 요약(Body) / 글쓴이 · 댓글 n · 시간. */
@Composable
private fun CategoryPostRow(post: Post, onClick: () -> Unit) {
    val c = Ds.colors
    Column(
        Modifier.fillMaxWidth().dsClickable(onClick = onClick).padding(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            post.region?.let { PostTag(it.label) }
            PostTag(post.subLabel)
        }
        Text(post.title, style = DsType.heading, color = c.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (post.summary.isNotBlank()) Text(post.summary, style = DsType.body, color = c.textSub, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(post.author, style = DsType.caption, color = c.textSub)
            Text("댓글 ${post.commentCount}", style = DsType.caption, color = c.textSub)
            Text(post.postedAgo, style = DsType.caption, color = c.textSub)
        }
    }
}

/** 피드 가운데 안내(글 없음·불러오기 실패): 아이콘 80 + 제목 + 설명 + 버튼, 간격 12. */
@Composable
private fun LazyItemScope.FeedMessage(
    icon: Int,
    tint: androidx.compose.ui.graphics.Color,
    background: androidx.compose.ui.graphics.Color,
    title: String,
    message: String,
    action: @Composable () -> Unit,
) {
    Column(
        Modifier.fillParentMaxHeight(0.8f).fillMaxWidth().padding(horizontal = DsSpace.gutter),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
    ) {
        DsHeroIcon(icon, tint = tint, background = background)
        Text(title, style = DsType.title, color = Ds.colors.text, textAlign = TextAlign.Center)
        Text(message, style = DsType.body, color = Ds.colors.textSub, textAlign = TextAlign.Center)
        action()
    }
}

// ── Preview ─────────────────────────────────────────────────
// 함수마다 Light·Dark 두 장이 나온다. 이름 옆 [ ]는 피그마 화면 이름이다.
// 하단 탭바는 앱 Scaffold가 그리므로 Preview에서는 같이 그려 피그마와 맞춘다.

private val previewFeedActions = FeedActions({}, {}, {}, {})

@Composable
private fun FeedPreview(
    filter: FeedFilter,
    items: List<Post>,
    first: LoadState<Unit> = LoadState.Loaded(Unit),
    loadingMore: Boolean = false,
    moreFailed: Boolean = false,
    regionSheet: Boolean = false,
) = PreviewTheme {
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
            FeedContent(
                state = FeedState(first, items, hasMore = loadingMore || moreFailed, loadingMore = loadingMore, moreFailed = moreFailed),
                filter = filter, neighborhood = "배곧동", actions = previewFeedActions,
                onCategory = {}, onTradeType = {}, onRegion = {}, onReload = {}, onLoadMore = {},
                initialRegionSheet = regionSheet,
            )
        }
        com.dasisiheung.android.core.ui.DsBottomNavigation(
            com.dasisiheung.android.core.ui.CreatorNavItem.entries,
            com.dasisiheung.android.core.ui.CreatorNavItem.Community,
            onSelected = {},
        )
    }
}

/** [COMM-01 동네생활 피드] 전체 */
@LightDarkPreview
@Composable
private fun FeedAllPreview() = FeedPreview(FeedFilter(), previewAllFeed, loadingMore = true)

/** [COMM-01 거래·대여] */
@LightDarkPreview
@Composable
private fun FeedTradePreview() = FeedPreview(FeedFilter(PostCategory.TRADE), previewTradeFeed)

/** [COMM-01 네트워킹·공동 기획] */
@LightDarkPreview
@Composable
private fun FeedNetworkingPreview() = FeedPreview(FeedFilter(PostCategory.NETWORKING), previewNetworkingFeed)

/** [COMM-01 상권 정보 (글 없음)] */
@LightDarkPreview
@Composable
private fun FeedLocalInfoEmptyPreview() = FeedPreview(FeedFilter(PostCategory.LOCAL_INFO), emptyList())

/** [COMM-01 견적 요청] */
@LightDarkPreview
@Composable
private fun FeedQuotePreview() = FeedPreview(FeedFilter(PostCategory.QUOTE), previewQuoteFeed)

/** 피드 불러오는 중(스켈레톤). 로딩 정책에 따른 상태로, 시안에는 따로 없다. */
@LightDarkPreview
@Composable
private fun FeedSkeletonPreview() = FeedPreview(FeedFilter(), emptyList(), first = LoadState.Skeleton)

/** 피드 불러오기 실패. 시안에는 따로 없다. */
@LightDarkPreview
@Composable
private fun FeedFailedPreview() = FeedPreview(FeedFilter(), emptyList(), first = LoadState.Failed)

/** 다음 글 불러오기 실패 → '다시 시도'(구현 메모). */
@LightDarkPreview
@Composable
private fun FeedMoreFailedPreview() = FeedPreview(FeedFilter(PostCategory.TRADE), previewTradeFeed, moreFailed = true)

/** 동네 고르기 하단 시트(헤더 '배곧동 ▾'). 시안에는 따로 없다. */
@LightDarkPreview
@Composable
private fun FeedRegionSheetPreview() = FeedPreview(FeedFilter(), previewAllFeed, regionSheet = true)
