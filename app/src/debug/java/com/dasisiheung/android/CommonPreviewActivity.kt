package com.dasisiheung.android

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.dasisiheung.android.core.data.ThemeMode
import com.dasisiheung.android.core.data.ThemeModeRepository
import com.dasisiheung.android.core.data.common.AccountRole
import com.dasisiheung.android.core.data.common.FixtureAuthenticatedSession
import com.dasisiheung.android.core.ui.CreatorNavItem
import com.dasisiheung.android.core.ui.DasiTheme
import com.dasisiheung.android.core.ui.Ds
import com.dasisiheung.android.core.ui.DsBottomNavigation
import com.dasisiheung.android.core.ui.DsButton
import com.dasisiheung.android.core.ui.DsSpace
import com.dasisiheung.android.core.ui.DsType
import com.dasisiheung.android.core.ui.ProviderTabItem
import com.dasisiheung.android.feature.common.CommonNavigator
import com.dasisiheung.android.feature.common.CommonRoutes
import com.dasisiheung.android.feature.common.ReportKinds
import com.dasisiheung.android.feature.common.commonGraph
import com.dasisiheung.android.feature.common.openReport
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * DEBUG PREVIEW of the imported 02 common screens with labelled fixtures (see debug [CommonDataModule]).
 * It is not a login, not a server check and not the product host: the role is chosen here, nothing is authenticated.
 */
@AndroidEntryPoint
class CommonPreviewActivity : ComponentActivity() {
    @Inject lateinit var session: FixtureAuthenticatedSession
    @Inject lateinit var themeModeRepository: ThemeModeRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            val mode by themeModeRepository.themeMode.collectAsStateWithLifecycle(ThemeMode.SYSTEM)
            DasiTheme(darkTheme = mode.isDark(isSystemInDarkTheme())) { PreviewHost(session) }
        }
    }
}

private const val PICK = "preview/pick"

@Composable
private fun PreviewHost(session: FixtureAuthenticatedSession) {
    val nav = rememberNavController()
    val context = LocalContext.current
    val role by session.role.collectAsStateWithLifecycle()
    val route = nav.currentBackStackEntryAsState().value?.destination?.route
    val pending = { what: String -> Toast.makeText(context, "$what 은(는) 이 미리보기에 없어요", Toast.LENGTH_SHORT).show() }
    fun tab(r: String) = nav.navigate(r) { launchSingleTop = true }
    val navigator = CommonNavigator(
        openApplications = { pending("신청 화면") },
        openChatTab = { tab(CommonRoutes.CHAT_LIST) },
        browseSpaces = { pending("공간 목록") },
        toLogin = { _ -> nav.navigate(PICK) { popUpTo(0) { inclusive = true } } }, // no login here: back to the role chooser
        appVersion = BuildConfig.VERSION_NAME,
        openFavorites = if (role == AccountRole.CREATOR) ({ pending("찜한 공간") }) else null,
        openReviews = if (role == AccountRole.CREATOR) ({ pending("내 후기") }) else null,
    )
    Scaffold(
        containerColor = Ds.colors.bg,
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0),
        bottomBar = {
            when {
                route != CommonRoutes.MY && route != CommonRoutes.CHAT_LIST -> Unit
                role == AccountRole.PROVIDER -> DsBottomNavigation(
                    ProviderTabItem.entries, if (route == CommonRoutes.MY) ProviderTabItem.My else ProviderTabItem.Chat,
                    onSelected = { item ->
                        when (item) {
                            ProviderTabItem.My -> tab(CommonRoutes.MY)
                            ProviderTabItem.Chat -> tab(CommonRoutes.CHAT_LIST)
                            else -> pending("제공자 화면")
                        }
                    },
                )
                else -> DsBottomNavigation(
                    CreatorNavItem.entries, if (route == CommonRoutes.MY) CreatorNavItem.My else CreatorNavItem.Chat,
                    onSelected = { item ->
                        when (item) {
                            CreatorNavItem.My -> tab(CommonRoutes.MY)
                            CreatorNavItem.Chat -> tab(CommonRoutes.CHAT_LIST)
                            else -> pending("창작자 화면")
                        }
                    },
                )
            }
        },
    ) { padding ->
        NavHost(nav, startDestination = PICK, modifier = Modifier.padding(padding)) {
            composable(PICK) {
                Column(Modifier.fillMaxSize().background(Ds.colors.bg).padding(DsSpace.gutter), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
                    Text("개발용 미리보기 · 모의 데이터", style = DsType.display, color = Ds.colors.text)
                    Text("서버·로그인과 연결되지 않았어요. 고른 유형으로 공통 화면(마이·채팅·설정 등)만 열어 봐요.", style = DsType.body, color = Ds.colors.textSub)
                    DsButton("창작자로 열기", { session.setRole(AccountRole.CREATOR); nav.navigate(CommonRoutes.MY) })
                    DsButton("제공자로 열기", { session.setRole(AccountRole.PROVIDER); nav.navigate(CommonRoutes.MY) })
                    // 공간 상세·대화방의 신고하기가 호출하는 입구를 미리보기에서 직접 연다(예시 공간).
                    DsButton("신고 화면 열기 (예시 공간)", { nav.openReport(ReportKinds.SPACE, "1024", "배곧 아브뉴프랑 팝업A") })
                }
            }
            commonGraph(nav, navigator)
        }
    }
}
