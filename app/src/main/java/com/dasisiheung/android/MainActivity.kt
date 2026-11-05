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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import com.dasisiheung.android.core.ui.DsButtonStyle
import com.dasisiheung.android.core.ui.DsSpace
import com.dasisiheung.android.core.ui.DsTabHeader
import com.dasisiheung.android.core.ui.DsType
import com.dasisiheung.android.core.ui.rememberReduceMotion
import com.dasisiheung.android.feature.common.CommonNavigator
import com.dasisiheung.android.feature.common.CommonRoutes
import com.dasisiheung.android.feature.common.commonGraph
import com.dasisiheung.android.feature.explore.ExploreNavigator
import com.dasisiheung.android.feature.explore.ExploreRoutes
import com.dasisiheung.android.feature.explore.exploreGraph
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/** 아직 다른 모듈이 맡는 탭 루트(04 커뮤니티, 05 내 활동). */
private object PendingRoutes {
    const val COMMUNITY = "community"
    const val ACTIVITY = "activity"
    const val LOGIN = "login"
}

private val creatorTabs = mapOf(
    CreatorNavItem.Home to ExploreRoutes.HOME,
    CreatorNavItem.Community to PendingRoutes.COMMUNITY,
    CreatorNavItem.Chat to CommonRoutes.CHAT_LIST,
    CreatorNavItem.Activity to PendingRoutes.ACTIVITY,
    CreatorNavItem.My to CommonRoutes.MY,
)

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var themeModeRepository: ThemeModeRepository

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
            DasiTheme(darkTheme = dark) { CreatorApp() }
        }
    }
}

@Composable
private fun CreatorApp() {
    val nav = rememberNavController()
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
                    openApplications = { nav.switchTab(PendingRoutes.ACTIVITY) },
                    openFavorites = { nav.switchTab(PendingRoutes.ACTIVITY) },
                    openReviews = { nav.switchTab(PendingRoutes.ACTIVITY) },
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
                    openApplications = { nav.switchTab(PendingRoutes.ACTIVITY) },
                    // TODO(05): 후기 쓰기 화면은 05 내 활동 모듈이 맡는다. 붙기 전에는 내 활동 탭으로 보낸다.
                    openWriteReview = { nav.switchTab(PendingRoutes.ACTIVITY) },
                    openPhotoRecord = { a ->
                        nav.navigate(CommonRoutes.photoRecord(a.id, a.spaceName, "%d.%02d.%02d ~ %02d.%02d".format(
                            a.start.year, a.start.monthValue, a.start.dayOfMonth, a.end.monthValue, a.end.dayOfMonth,
                        )))
                    },
                    openReport = { kind, id, title -> nav.navigate(CommonRoutes.report(kind, id, title)) },
                ),
            )
            composable(PendingRoutes.COMMUNITY) { PendingTab("동네생활", "04 커뮤니티에서 만들어요.") }
            composable(PendingRoutes.ACTIVITY) { PendingTab("내 활동", "05 내 활동에서 만들어요.") { DevMenu(nav) } }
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

@Composable
private fun PendingTab(title: String, note: String, extra: @Composable () -> Unit = {}) {
    Column(Modifier.fillMaxSize().background(Ds.colors.bg)) {
        DsTabHeader(title)
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = DsSpace.gutter)) {
            Text(note, style = DsType.body, color = Ds.colors.textSub)
            Spacer(Modifier.height(24.dp))
            extra()
        }
    }
}

/**
 * 개발용: 다른 모듈(05 내 활동 신청 목록 등)에서 들어오는 화면을 바로 열어 본다. 해당 모듈이 붙으면 지운다.
 */
@Composable
private fun DevMenu(nav: NavHostController) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("개발용 · 03 신청 상세·대화 바로가기", style = DsType.labelBold, color = Ds.colors.text)
        DsButton("신청 상세 · 검토 중 (USR-05)", { nav.navigate(ExploreRoutes.application("a1")) }, style = DsButtonStyle.Secondary)
        DsButton("신청 상세 · 예약 확정", { nav.navigate(ExploreRoutes.application("a2")) }, style = DsButtonStyle.Secondary)
        DsButton("신청 상세 · 거절", { nav.navigate(ExploreRoutes.application("a3")) }, style = DsButtonStyle.Secondary)
        DsButton("신청 상세 · 이용 완료", { nav.navigate(ExploreRoutes.application("a4")) }, style = DsButtonStyle.Secondary)
        DsButton("신청 상세 · 자동 마감", { nav.navigate(ExploreRoutes.application("a5")) }, style = DsButtonStyle.Secondary)
        DsButton("1:1 대화·가격 협의 (USR-06)", { nav.navigate(ExploreRoutes.chat("c1")) }, style = DsButtonStyle.Secondary)
        DsButton("상권 테마 추천 (USR-07)", { nav.navigate(ExploreRoutes.THEMES) }, style = DsButtonStyle.Secondary)
        Spacer(Modifier.height(16.dp))
        Text("개발용 · 02 공통 화면 바로가기", style = DsType.labelBold, color = Ds.colors.text)
        DsButton("통합 신고 센터 (COM-07)", { nav.navigate(CommonRoutes.report("space", "1024", "배곧 아브뉴프랑 팝업스토어 1층")) }, style = DsButtonStyle.Secondary)
        DsButton("전후 사진 기록 (COM-04)", { nav.navigate(CommonRoutes.photoRecord("a1", "배곧 아브뉴프랑 팝업A", "2026.11.01 ~ 11.03")) }, style = DsButtonStyle.Secondary)
        DsButton("접근 권한 안내 (COM-03)", { nav.navigate(CommonRoutes.PERMISSION) }, style = DsButtonStyle.Secondary)
        DsButton("로그인 만료 (SYS)", { nav.navigate(CommonRoutes.SESSION_EXPIRED) }, style = DsButtonStyle.Secondary)
        DsButton("다른 기기 로그인 (SYS)", { nav.navigate(CommonRoutes.OTHER_DEVICE) }, style = DsButtonStyle.Secondary)
    }
}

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
