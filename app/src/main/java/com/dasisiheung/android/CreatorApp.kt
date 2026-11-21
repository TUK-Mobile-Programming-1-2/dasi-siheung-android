package com.dasisiheung.android

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.dasisiheung.android.core.data.ThemeMode
import com.dasisiheung.android.core.data.ThemeModeRepository
import com.dasisiheung.android.core.data.common.AccountRole
import com.dasisiheung.android.core.data.explore.SpaceFilter
import com.dasisiheung.android.core.data.remote.UnreadBadge
import com.dasisiheung.android.core.ui.CreatorNavItem
import com.dasisiheung.android.core.ui.DasiTheme
import com.dasisiheung.android.core.ui.Ds
import com.dasisiheung.android.core.ui.DsBottomNavigation
import com.dasisiheung.android.core.ui.rememberReduceMotion
import com.dasisiheung.android.feature.activity.ActivityNavigator
import com.dasisiheung.android.feature.activity.ActivityRoutes
import com.dasisiheung.android.feature.activity.ActivityTab
import com.dasisiheung.android.feature.activity.ActivityTabSelector
import com.dasisiheung.android.feature.activity.activityGraph
import com.dasisiheung.android.feature.common.CommonNavigator
import com.dasisiheung.android.feature.common.CommonRoutes
import com.dasisiheung.android.feature.common.commonGraph
import com.dasisiheung.android.feature.community.CommunityNavigator
import com.dasisiheung.android.feature.community.CommunityRoutes
import com.dasisiheung.android.feature.community.communityGraph
import com.dasisiheung.android.feature.explore.ExploreNavigator
import com.dasisiheung.android.feature.explore.ExploreRoutes
import com.dasisiheung.android.feature.explore.SearchConditions
import com.dasisiheung.android.feature.explore.exploreGraph

/** 화면이 옆으로 밀리는 거리: 화면 너비의 1/8. */
private const val SLIDE_DIVISOR = 8

private val creatorTabs = mapOf(
    CreatorNavItem.Home to ExploreRoutes.HOME,
    CreatorNavItem.Community to CommunityRoutes.FEED,
    CreatorNavItem.Chat to CommonRoutes.CHAT_LIST,
    CreatorNavItem.Activity to ActivityRoutes.HOME,
    CreatorNavItem.My to CommonRoutes.MY,
)

/**
 * 창작자(이용자) 로그인 뒤 화면: 하단 탭(홈·동네생활·채팅·내 활동·마이)과 03·04·05·02 화면 그래프.
 * 로그인·세션은 01 인증(MainActivity)이 맡고, 로그아웃·계정 전환은 [toLogin]으로 돌려보낸다.
 */
@Composable
internal fun CreatorApp(
    toLogin: (AccountRole?) -> Unit,
    activityTabSelector: ActivityTabSelector,
    searchConditions: SearchConditions,
    pendingConversation: String?,
    onPendingOpened: () -> Unit,
    unreadBadge: UnreadBadge,
    pendingApplication: String? = null,
    onApplicationOpened: () -> Unit = {},
    pendingSharedSpace: String? = null,
    onSharedSpaceOpened: (String) -> Unit = {},
) {
    val nav = rememberNavController()
    // 신청 알림(역제안 도착 등)을 눌러 들어왔으면 그 신청 상세를 연다.
    LaunchedEffect(pendingApplication) {
        if (pendingApplication != null) {
            nav.navigate(ExploreRoutes.application(pendingApplication))
            onApplicationOpened()
        }
    }
    // 채팅 알림을 눌러 들어왔으면 로그인된 상태에서 그 대화방을 연다.
    LaunchedEffect(pendingConversation) {
        if (pendingConversation != null) {
            nav.navigate(ExploreRoutes.chat(pendingConversation))
            onPendingOpened()
        }
    }
    // 내 활동 탭으로 가면서 그 안의 탭(신청 내역·찜한 공간·내 후기)을 고른다.
    val openActivityTab: (ActivityTab) -> Unit = { tab ->
        activityTabSelector.select(tab)
        nav.switchTab(ActivityRoutes.HOME)
    }
    // 마이에서 신청 내역·찜한 공간·내 후기·채팅을 열 때는 탭을 갈아타지 않고 그 위에 쌓는다.
    // 그래야 뒤로가기를 눌렀을 때 홈이 아니라 마이로 돌아온다.
    val pushActivityTab: (ActivityTab) -> Unit = { tab ->
        activityTabSelector.select(tab)
        nav.navigate(ActivityRoutes.HOME) { launchSingleTop = true }
    }
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    // 홈 탭 안의 탐색 목록·지도도 탭바를 보이고 '홈'을 고른 상태로 둔다.
    val selectedTab = if (route in ExploreRoutes.tabRoutes) CreatorNavItem.Home else creatorTabs.entries.firstOrNull { it.value == route }?.key
    // 화면 전환 300ms, 애니메이션 줄이기가 켜져 있으면 0ms.
    val reduceMotion = rememberReduceMotion()
    val transition = if (reduceMotion) 0 else 300
    // 하단 탭끼리 오갈 때는 옆으로 밀지 않고 페이드만, 그 밖의 화면 이동은 옆으로 살짝 밀리며 페이드한다.
    val tabRoutes = remember { creatorTabs.values.toSet() + ExploreRoutes.tabRoutes }
    fun AnimatedContentTransitionScope<NavBackStackEntry>.isTabSwitch() =
        initialState.destination.route in tabRoutes && targetState.destination.route in tabRoutes
    // 앞으로 열 때: 새 화면은 오른쪽에서 살짝 들어오고, 이전 화면은 왼쪽으로 살짝 밀리며 사라진다.
    val enter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
        if (isTabSwitch() || reduceMotion) fadeIn(tween(transition))
        else fadeIn(tween(transition)) + slideInHorizontally(tween(transition, easing = FastOutSlowInEasing)) { it / SLIDE_DIVISOR }
    }
    val exit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
        if (isTabSwitch() || reduceMotion) fadeOut(tween(transition))
        else fadeOut(tween(transition)) + slideOutHorizontally(tween(transition, easing = FastOutSlowInEasing)) { -it / SLIDE_DIVISOR }
    }
    // 뒤로 갈 때(버튼·제스처 모두): 이전 화면은 왼쪽에서 돌아오고, 지금 화면은 오른쪽으로 밀려 나간다. 화면이 줄어들지 않는다.
    val popEnter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
        if (isTabSwitch() || reduceMotion) fadeIn(tween(transition))
        else fadeIn(tween(transition)) + slideInHorizontally(tween(transition, easing = FastOutSlowInEasing)) { -it / SLIDE_DIVISOR }
    }
    val popExit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
        if (isTabSwitch() || reduceMotion) fadeOut(tween(transition))
        else fadeOut(tween(transition)) + slideOutHorizontally(tween(transition, easing = FastOutSlowInEasing)) { it / SLIDE_DIVISOR }
    }

    Scaffold(
        containerColor = Ds.colors.bg,
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0),
        // 탭 루트에서만 탭바를 보인다. 하위 화면·하단 CTA 화면은 탭바를 숨긴다.
        bottomBar = {
            if (selectedTab != null) {
                val unread by unreadBadge.count.collectAsStateWithLifecycle()
                DsBottomNavigation(
                    CreatorNavItem.entries, selectedTab,
                    onSelected = { tab ->
                        // 이미 홈 탭(탐색 목록·지도)에 있는데 홈을 또 누르면 메인 홈('어떤 공간을 찾고 있나요?')으로 돌아간다.
                        if (tab == selectedTab) {
                            if (tab == CreatorNavItem.Home && route != ExploreRoutes.HOME) nav.goToMainHome()
                        } else {
                            nav.switchTab(creatorTabs.getValue(tab))
                        }
                    },
                    badges = mapOf(CreatorNavItem.Chat to unread),
                )
            }
        },
    ) { padding ->
        NavHost(
            navController = nav,
            startDestination = ExploreRoutes.HOME,
            modifier = Modifier.padding(padding),
            enterTransition = enter,
            exitTransition = exit,
            popEnterTransition = popEnter,
            popExitTransition = popExit,
            // 뒤로가기 제스처를 끌 때도 같은 전환을 쓴다(기본값은 화면이 0.9배로 줄어드는 효과).
            predictivePopEnterTransition = { popEnter() },
            predictivePopExitTransition = { popExit() },
        ) {
            commonGraph(
                nav,
                CommonNavigator(
                    openApplications = { pushActivityTab(ActivityTab.Applications) },
                    openFavorites = { pushActivityTab(ActivityTab.Favorites) },
                    openReviews = { pushActivityTab(ActivityTab.Reviews) },
                    openChatTab = { nav.navigate(CommonRoutes.CHAT_LIST) { launchSingleTop = true } },
                    openConversation = { nav.navigate(ExploreRoutes.chat(it)) },
                    browseSpaces = { nav.switchTab(ExploreRoutes.HOME) },
                    openApplicationDetail = { nav.navigate(ExploreRoutes.application(it)) },
                    toLogin = toLogin,
                    appVersion = BuildConfig.VERSION_NAME,
                ),
            )
            exploreGraph(
                nav,
                ExploreNavigator(
                    openApplications = { openActivityTab(ActivityTab.Applications) },
                    openWriteReview = { a -> nav.navigate(ActivityRoutes.writeReview(a.id)) },
                    openPhotoRecord = { a ->
                        nav.navigate(CommonRoutes.photoRecord(a.id, a.spaceName, "%d.%02d.%02d ~ %02d.%02d".format(
                            a.start.year, a.start.monthValue, a.start.dayOfMonth, a.end.monthValue, a.end.dayOfMonth,
                        )))
                    },
                    openReport = { kind, id, title -> nav.navigate(CommonRoutes.report(kind, id, title)) },
                    openPermissionGuide = { nav.navigate(CommonRoutes.PERMISSION) },
                ),
            )
            communityGraph(
                nav,
                CommunityNavigator(
                    // 피드 오른쪽 위 종 → 알림함(03 NOTI-01).
                    openNotifications = { nav.navigate(ExploreRoutes.INBOX) },
                    // 남의 글 ⋯ → 통합 신고 센터(02 COM-07, 대상 '게시글').
                    openReport = { kind, id, title -> nav.navigate(CommonRoutes.report(kind, id, title)) },
                    // 피드 검색은 시안에 목적지 화면이 없어 연결하지 않는다.
                ),
            )
            activityGraph(
                nav,
                ActivityNavigator(
                    openTab = openActivityTab,
                    openNotifications = { nav.navigate(ExploreRoutes.INBOX) },
                    openApplication = { nav.navigate(ExploreRoutes.application(it)) },
                    openReapply = { nav.navigate(ExploreRoutes.applyDate(it)) },
                    openSpace = { nav.navigate(ExploreRoutes.space(it)) },
                    openSpaceReviews = { nav.navigate(ExploreRoutes.reviews(it)) },
                    browseSpaces = { nav.switchTab(ExploreRoutes.HOME) },
                    openSimilar = { s ->
                        // '찜한 공간과 비슷한 곳': 같은 생활권·활동 분류 조건으로 홈 탭의 탐색 목록을 연다.
                        // 홈에 보이는 이용 날짜·인원은 다른 화면처럼 그대로 적용한다(목록에서 칩으로 뺄 수 있다).
                        searchConditions.refreshStaleDates()
                        searchConditions.filter.value = SpaceFilter(
                            regions = s.regions.toSet(), activities = setOf(s.activity),
                            // 검색할 수 없는 기간(90일 밖)은 칩으로도 넣지 않는다. 결과와 칩이 어긋나지 않게.
                            dateRange = com.dasisiheung.android.core.data.remote.searchablePeriod(searchConditions.dates.value, java.time.LocalDate.now()),
                            headcount = searchConditions.people.value,
                        )
                        nav.switchTab(ExploreRoutes.HOME)
                        nav.navigate(ExploreRoutes.LIST) { launchSingleTop = true }
                    },
                ),
            )
        }
        LaunchedEffect(pendingSharedSpace) {
            if (pendingSharedSpace != null) {
                // 이미 같은 공간 상세가 최상단에 열려 있으면 같은 화면을 중복으로 쌓지 않는다.
                val alreadyShowing = nav.currentBackStackEntry?.destination?.route == ExploreRoutes.SPACE &&
                    nav.currentBackStackEntry?.arguments?.getString(ExploreRoutes.ARG_ID) == pendingSharedSpace
                if (!alreadyShowing) nav.navigate(ExploreRoutes.space(pendingSharedSpace))
                onSharedSpaceOpened(pendingSharedSpace)
            }
        }
    }
}

/** 홈 탭 안의 탐색 목록·지도를 닫고 메인 홈으로 돌아간다. 뒤로 스택에 홈이 없으면 홈을 새로 연다. */
private fun NavHostController.goToMainHome() {
    if (!popBackStack(ExploreRoutes.HOME, inclusive = false)) navigate(ExploreRoutes.HOME) { launchSingleTop = true }
}

/** 탭 전환: 탭별 스택·스크롤 위치를 저장하고 복원한다(일반적인 Android 동작). */
private fun NavHostController.switchTab(route: String) = navigate(route) {
    popUpTo(graph.findStartDestination().id) { saveState = true }
    launchSingleTop = true
    restoreState = true
}

