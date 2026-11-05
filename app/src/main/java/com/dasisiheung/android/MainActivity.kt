package com.dasisiheung.android

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.dasisiheung.android.core.data.ThemeMode
import com.dasisiheung.android.core.data.ThemeModeRepository
import com.dasisiheung.android.core.data.common.AccountRole
import com.dasisiheung.android.core.ui.CreatorNavItem
import com.dasisiheung.android.core.ui.DasiTheme
import com.dasisiheung.android.core.ui.Ds
import com.dasisiheung.android.core.ui.DsBottomNavigation
import com.dasisiheung.android.core.ui.DsButton
import com.dasisiheung.android.core.ui.DsSpace
import com.dasisiheung.android.core.ui.DsType
import com.dasisiheung.android.core.ui.rememberReduceMotion
import com.dasisiheung.android.core.data.explore.SpaceFilter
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
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/** 아직 다른 모듈이 맡는 화면(01 로그인). */
private object PendingRoutes {
    const val LOGIN = "login"
}

private val creatorTabs = mapOf(
    CreatorNavItem.Home to ExploreRoutes.HOME,
    CreatorNavItem.Community to CommunityRoutes.FEED,
    CreatorNavItem.Chat to CommonRoutes.CHAT_LIST,
    CreatorNavItem.Activity to ActivityRoutes.HOME,
    CreatorNavItem.My to CommonRoutes.MY,
)

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var themeModeRepository: ThemeModeRepository
    @Inject lateinit var activityTabSelector: ActivityTabSelector
    @Inject lateinit var searchConditions: SearchConditions

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val mode by themeModeRepository.themeMode.collectAsStateWithLifecycle(ThemeMode.SYSTEM)
            val dark = when (mode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            // 상태바·내비게이션 바 아이콘 색은 기기 설정이 아니라 앱에서 고른 화면 모드를 따른다.
            DisposableEffect(dark) {
                val style = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                onDispose {}
            }
            DasiTheme(darkTheme = dark) { CreatorApp(activityTabSelector, searchConditions) }
        }
    }
}

@Composable
private fun CreatorApp(activityTabSelector: ActivityTabSelector, searchConditions: SearchConditions) {
    val nav = rememberNavController()
    // 내 활동 탭으로 가면서 그 안의 탭(신청 내역·찜한 공간·내 후기)을 고른다.
    val openActivityTab: (ActivityTab) -> Unit = { tab ->
        activityTabSelector.select(tab)
        nav.switchTab(ActivityRoutes.HOME)
    }
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    // 홈 탭 안의 탐색 목록·지도도 탭바를 보이고 '홈'을 고른 상태로 둔다.
    val selectedTab = if (route in ExploreRoutes.tabRoutes) CreatorNavItem.Home else creatorTabs.entries.firstOrNull { it.value == route }?.key
    // 화면 전환 280ms(디졸브), 애니메이션 줄이기가 켜져 있으면 0ms.
    val transition = if (rememberReduceMotion()) 0 else 280

    Scaffold(
        containerColor = Ds.colors.bg,
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0),
        // 탭 루트에서만 탭바를 보인다. 하위 화면·하단 CTA 화면은 탭바를 숨긴다.
        bottomBar = {
            if (selectedTab != null) {
                DsBottomNavigation(CreatorNavItem.entries, selectedTab, onSelected = { nav.switchTab(creatorTabs.getValue(it)) })
            }
        },
    ) { padding ->
        NavHost(
            navController = nav,
            startDestination = ExploreRoutes.HOME,
            modifier = Modifier.padding(padding),
            enterTransition = { fadeIn(tween(transition)) },
            exitTransition = { fadeOut(tween(transition)) },
        ) {
            commonGraph(
                nav,
                CommonNavigator(
                    openApplications = { openActivityTab(ActivityTab.Applications) },
                    openFavorites = { openActivityTab(ActivityTab.Favorites) },
                    openReviews = { openActivityTab(ActivityTab.Reviews) },
                    openChatTab = { nav.switchTab(CommonRoutes.CHAT_LIST) },
                    openConversation = { nav.navigate(ExploreRoutes.chat(it)) },
                    openChatSearch = { /* TODO: 대화 검색 화면은 시안에 없음 */ },
                    browseSpaces = { nav.switchTab(ExploreRoutes.HOME) },
                    openApplicationDetail = { nav.navigate(ExploreRoutes.application(it)) },
                    toLogin = { role -> nav.toLogin(role) },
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
                        searchConditions.filter.value = SpaceFilter(regions = s.regions.toSet(), activities = setOf(s.activity))
                        nav.switchTab(ExploreRoutes.HOME)
                        nav.navigate(ExploreRoutes.LIST) { launchSingleTop = true }
                    },
                ),
            )
            composable("${PendingRoutes.LOGIN}?role={role}") { e ->
                PendingLogin(e.arguments?.getString("role")) {
                    nav.navigate(ExploreRoutes.HOME) { popUpTo(0) { inclusive = true } }
                }
            }
        }
    }
}

/** 탭 전환: 탭별 스택·스크롤 위치를 저장하고 복원한다(일반적인 Android 동작). */
private fun NavHostController.switchTab(route: String) = navigate(route) {
    popUpTo(graph.findStartDestination().id) { saveState = true }
    launchSingleTop = true
    restoreState = true
}

private fun NavHostController.toLogin(role: AccountRole?) =
    navigate("${PendingRoutes.LOGIN}?role=${role?.name.orEmpty()}") { popUpTo(0) { inclusive = true } }

/** 개발용 자리: 로그인은 01 인증·온보딩(이우진) 모듈이 맡는다. */
@Composable
private fun PendingLogin(role: String?, onEnter: () -> Unit) {
    Box(Modifier.fillMaxSize().background(Ds.colors.bg)) {
        Column(Modifier.padding(DsSpace.gutter).padding(top = 80.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("로그인", style = DsType.display, color = Ds.colors.text)
            val target = AccountRole.entries.firstOrNull { it.name == role }
            Text(
                (if (target != null) "${target.label} 계정 로그인 화면으로 가요. " else "") +
                    "로그인 화면은 01 인증·온보딩 모듈과 합칠 때 연결돼요.",
                style = DsType.body, color = Ds.colors.textSub,
            )
            DsButton("다시 들어가기 (개발용)", onEnter)
        }
    }
}
