package com.dasisiheung.android.feature.explore

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dasisiheung.android.core.data.LoadState
import com.dasisiheung.android.core.data.explore.BeforeAfter
import com.dasisiheung.android.core.data.explore.Region
import com.dasisiheung.android.core.data.explore.Space
import com.dasisiheung.android.core.ui.Ds
import com.dasisiheung.android.core.ui.DsChip
import com.dasisiheung.android.core.ui.DsIcon
import com.dasisiheung.android.core.ui.DsIconButton
import com.dasisiheung.android.core.ui.DsRadius
import com.dasisiheung.android.core.ui.DsSpace
import com.dasisiheung.android.core.ui.DsToastHost
import com.dasisiheung.android.core.ui.DsType
import com.dasisiheung.android.core.ui.LightDarkPreview
import com.dasisiheung.android.core.ui.PreviewTheme
import com.dasisiheung.android.core.ui.dsClickable
import com.dasisiheung.android.core.ui.dsLoadingSemantics
import com.dasisiheung.android.core.ui.rememberDsToastState
import com.dasisiheung.android.core.ui.R as UiR
import java.time.LocalDate

/** 홈 카테고리 10칸. 누르면 그 이름으로 공간 탐색을 연다('지도'는 지도 화면). */
internal enum class HomeCategory(val label: String, @get:DrawableRes val icon: Int) {
    POPUP("팝업", UiR.drawable.ic_cat_popup), EXHIBIT("전시", UiR.drawable.ic_cat_exhibit),
    WORKSHOP("공방", UiR.drawable.ic_cat_workshop), PHOTO("촬영", UiR.drawable.ic_cat_photo),
    MEETUP("모임", UiR.drawable.ic_cat_meetup), LECTURE("강의", UiR.drawable.ic_cat_lecture),
    PRACTICE("연습실", UiR.drawable.ic_cat_practice), PARTY("파티", UiR.drawable.ic_cat_party),
    OUTDOOR("야외", UiR.drawable.ic_cat_outdoor), MAP("지도", UiR.drawable.ic_cat_map),
}

/** 카테고리 아이콘 색(color/category/…). 팝업은 주황, 연습실은 토큰이 없어 Figma대로 color/text-sub. */
@Composable
private fun HomeCategory.tint(): Color {
    val c = Ds.colors
    return when (this) {
        HomeCategory.POPUP -> c.point
        HomeCategory.EXHIBIT -> c.category.exhibit
        HomeCategory.WORKSHOP -> c.category.workshop
        HomeCategory.PHOTO -> c.category.photo
        HomeCategory.MEETUP -> c.category.meetup
        HomeCategory.LECTURE -> c.category.lecture
        HomeCategory.PRACTICE -> c.textSub
        HomeCategory.PARTY -> c.category.party
        HomeCategory.OUTDOOR -> c.category.outdoor
        HomeCategory.MAP -> c.category.map
    }
}

/** 홈에서 나가는 길. */
data class HomeActions(
    val onNotifications: () -> Unit,
    val onSearch: () -> Unit,
    val onCategory: (keyword: String) -> Unit,
    val onMap: () -> Unit,
    val onSpace: (String) -> Unit,
    val onSeeAll: () -> Unit,
    val onFilter: () -> Unit,
)

/** USR-01 홈(창작자 탭 루트). 탭바는 호스트가 그린다. */
@Composable
fun HomeScreen(actions: HomeActions, viewModel: HomeViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    val dates by viewModel.dates.collectAsStateWithLifecycle()
    val people by viewModel.people.collectAsStateWithLifecycle()
    HomeContent(
        state = state,
        favorites = favorites,
        dates = dates,
        people = people,
        actions = actions.copy(onCategory = { viewModel.searchKeyword(it); actions.onCategory(it) }),
        onRegion = { viewModel.selectRegion(it) },
        onDates = viewModel::setDates,
        onPeople = viewModel::setPeople,
        onFavorite = { id, added -> viewModel.toggleFavorite(id, added) },
    )
}

@Composable
internal fun HomeContent(
    state: HomeState,
    favorites: Set<String>,
    dates: Pair<LocalDate, LocalDate>,
    people: Int,
    actions: HomeActions,
    onRegion: (Region?) -> Unit,
    onDates: (LocalDate, LocalDate) -> Unit,
    onPeople: (Int) -> Unit,
    onFavorite: (id: String, onAdded: () -> Unit) -> Unit,
    initialToast: String? = null,
) {
    val c = Ds.colors
    val toast = rememberDsToastState(initialToast)
    var picking by rememberSaveable { mutableStateOf<String?>(null) } // "date" · "people"
    val fav: (String) -> Unit = { id -> onFavorite(id) { toast.show("찜한 공간에 추가했어요") } }

    Box(Modifier.fillMaxSize().background(c.bg)) {
        Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState())) {
            // header: 동네 이름 + 알림 종
            Row(Modifier.fillMaxWidth().padding(start = DsSpace.gutter, end = 4.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("배곧동", style = DsType.title, color = c.text)
                DsIcon(UiR.drawable.ic_chevron_down, tint = c.text, size = 20.dp)
                Spacer(Modifier.weight(1f))
                DsIconButton(UiR.drawable.ic_bell_20, contentDescription = "알림", onClick = actions.onNotifications, iconSize = 20.dp)
            }
            // search-block: 검색창 + 날짜·인원
            Column(Modifier.padding(horizontal = DsSpace.gutter).padding(top = 8.dp, bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SearchPill("어떤 공간을 찾고 있나요?", Modifier.fillMaxWidth(), height = 52.dp, radius = DsRadius.sm, onClick = actions.onSearch)
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(DsRadius.sm)).border(1.dp, c.line, RoundedCornerShape(DsRadius.sm)),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        Modifier.weight(1f).heightIn(min = 48.dp).dsClickable(onClick = { picking = "date" }, onClickLabel = "이용 날짜 고르기").padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        DsIcon(UiR.drawable.ic_calendar, tint = c.text, size = 16.dp)
                        Text(formatHomeRange(dates.first, dates.second), style = DsType.captionStrong, color = c.text)
                    }
                    Box(Modifier.width(1.dp).height(20.dp).background(c.line))
                    Row(
                        Modifier.heightIn(min = 48.dp).dsClickable(onClick = { picking = "people" }, onClickLabel = "이용 인원 고르기").padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        DsIcon(UiR.drawable.ic_person, tint = c.text, size = 16.dp)
                        Text("${people}명", style = DsType.captionStrong, color = c.text)
                    }
                }
            }
            // category-grid: 5칸 × 2줄
            Column(Modifier.padding(horizontal = DsSpace.gutter).padding(top = 22.dp, bottom = 6.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                HomeCategory.entries.chunked(5).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        row.forEach { cat ->
                            CategoryTile(cat, highlighted = cat == HomeCategory.POPUP) {
                                if (cat == HomeCategory.MAP) actions.onMap() else actions.onCategory(cat.label)
                            }
                        }
                    }
                }
            }
            // signature · 다시 불 켜진 공간
            if (state.beforeAfter.isNotEmpty()) {
                BeforeAfterCarousel(state.beforeAfter, Modifier.padding(horizontal = DsSpace.gutter).padding(top = 28.dp), onOpen = actions.onSpace)
            }
            // section-head · 이번 주 예약 가능한 인기 공간
            SectionHead("이번 주 예약 가능한 인기 공간", Modifier.padding(horizontal = DsSpace.gutter).padding(top = 14.dp), action = "전체보기", onAction = actions.onSeeAll)
            when (val p = state.popular) {
                is LoadState.Loaded -> LazyRow(contentPadding = PaddingValues(horizontal = DsSpace.gutter), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(p.data, key = { it.id }) { s -> SpaceCardSmall(s, s.id in favorites, { fav(s.id) }, { actions.onSpace(s.id) }) }
                }
                LoadState.Skeleton -> Row(Modifier.padding(horizontal = DsSpace.gutter).dsLoadingSemantics(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    repeat(2) { com.dasisiheung.android.core.ui.DsSkeleton(Modifier.size(156.dp), com.dasisiheung.android.core.ui.DsSkeletonShape.Box) }
                }
                else -> Unit
            }
            Spacer(Modifier.height(28.dp))
            Box(Modifier.fillMaxWidth().height(8.dp).background(c.surface))
            // section-head · 우리 동네 공간 + 지역 칩
            SectionHead("우리 동네 공간", Modifier.padding(horizontal = DsSpace.gutter).padding(top = 14.dp), action = "추천순", actionIcon = UiR.drawable.ic_chevron_down_14, onAction = actions.onSeeAll)
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = DsSpace.gutter).padding(bottom = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterButton(0, actions.onFilter)
                DsChip("전체", state.region == null, { onRegion(null) })
                Region.entries.forEach { r -> DsChip(r.label, state.region == r, { onRegion(r) }) }
            }
            Column(Modifier.padding(horizontal = DsSpace.gutter).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(28.dp)) {
                state.nearby.forEach { s -> SpaceCardLarge(s, s.id in favorites, { fav(s.id) }, { actions.onSpace(s.id) }) }
            }
        }
        DsToastHost(toast, bottomPadding = 16.dp)
    }

    when (picking) {
        "date" -> DateRangeDialog(dates.first, dates.second, emptySet(), onDismiss = { picking = null }, onConfirm = { s, e -> onDates(s, e); picking = null })
        "people" -> PeopleSheet(people, max = 50, onDismiss = { picking = null }, onConfirm = { onPeople(it); picking = null })
    }
}

/** 카테고리 한 칸: 56 둥근 사각 + 아이콘 + 이름. 선택된 칸(팝업)은 color/point-tint 바탕. */
@Composable
private fun CategoryTile(cat: HomeCategory, highlighted: Boolean, onClick: () -> Unit) {
    val c = Ds.colors
    Column(
        Modifier.clip(RoundedCornerShape(18.dp)).dsClickable(onClick = onClick).semantics(mergeDescendants = true) { contentDescription = cat.label },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.size(56.dp).clip(RoundedCornerShape(18.dp)).background(if (highlighted) c.pointTint else c.surface), contentAlignment = Alignment.Center) {
            DsIcon(cat.icon, tint = cat.tint(), size = 26.dp)
        }
        Text(cat.label, style = DsType.captionStrong, color = c.text)
    }
}

/**
 * '이번 주 다시 불 켜진 공간': 제공자가 등록한 전후 사진 중 최근 승인 건 3개를 좌우로 넘긴다(Figma 구현 메모).
 */
@Composable
private fun BeforeAfterCarousel(items: List<BeforeAfter>, modifier: Modifier, onOpen: (String) -> Unit) {
    val c = Ds.colors
    val pager = rememberPagerState { items.size }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("이번 주 다시 불 켜진 공간", style = DsType.heading, color = c.text)
                Text("비어 있던 상가가 이렇게 바뀌었어요", style = DsType.caption, color = c.textSub)
            }
            Pill("${pager.currentPage + 1} / ${items.size}", PillTone.Surface, Modifier.padding(start = 8.dp))
        }
        HorizontalPager(pager, pageSpacing = 12.dp) { page ->
            val item = items[page]
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(DsRadius.card)).border(1.dp, c.line, RoundedCornerShape(DsRadius.card))
                    .dsClickable(onClick = { onOpen(item.spaceId) }),
            ) {
                Box {
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        BeforeAfterHalf(item.beforeEmoji, 0xFFD5D8DD to 0xFFA9AEB7, item.beforeLabel, PillTone.Scrim, Modifier.weight(1f))
                        BeforeAfterHalf(item.afterEmoji, item.afterPlaceholder, item.afterLabel, PillTone.Point, Modifier.weight(1f))
                    }
                    Box(Modifier.align(Alignment.Center).size(28.dp).clip(CircleShape).background(c.surfaceRaised), contentAlignment = Alignment.Center) {
                        DsIcon(UiR.drawable.ic_right_16, tint = c.text, size = 16.dp)
                    }
                }
                Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(item.spaceName, style = DsType.labelBold, color = c.text)
                    Text(item.description, style = DsType.caption, color = c.textSub)
                }
            }
        }
    }
}

@Composable
private fun BeforeAfterHalf(emoji: String, colors: Pair<Long, Long>, label: String, tone: PillTone, modifier: Modifier) {
    Box(modifier.height(124.dp).background(Brush.linearGradient(listOf(Color(colors.first), Color(colors.second))))) {
        Text(emoji, fontSize = 38.sp, color = Ds.colors.onMediaSub, modifier = Modifier.align(Alignment.Center))
        Pill(label, tone, Modifier.align(Alignment.BottomStart).padding(10.dp))
    }
}

// ── Preview ─────────────────────────────────────────────────
// 함수마다 Light·Dark 두 장이 나온다. 이름 옆 [ ]는 피그마 화면 이름이다.

private val previewHomeActions = HomeActions({}, {}, {}, {}, {}, {}, {})

@Composable
private fun HomePreview(initialToast: String? = null) = PreviewTheme {
    HomeContent(
        state = HomeState(LoadState.Loaded(previewSpaces.take(4)), previewSpaces.take(3), previewBeforeAfter, null),
        favorites = emptySet(),
        dates = previewDates,
        people = 20,
        actions = previewHomeActions,
        onRegion = {}, onDates = { _, _ -> }, onPeople = {}, onFavorite = { _, _ -> },
        initialToast = initialToast,
    )
}

/** [USR-01 홈] */
@LightDarkPreview
@Composable
private fun HomeContentPreview() = HomePreview()

/** 홈 - 전체 길이 (피그마 360×780 아래 스크롤 영역까지) */
@androidx.compose.ui.tooling.preview.Preview(name = "Light · 전체", showBackground = true, widthDp = 360, heightDp = 1900)
@Composable
private fun HomeFullPreview() = HomePreview()
