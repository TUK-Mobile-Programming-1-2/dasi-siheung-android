package com.dasisiheung.android

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.dasisiheung.android.core.data.common.AccountRole
import com.dasisiheung.android.core.data.common.SessionSnapshot
import com.dasisiheung.android.core.ui.Ds
import com.dasisiheung.android.core.ui.DsBottomNavigation
import com.dasisiheung.android.core.ui.DsButton
import com.dasisiheung.android.core.ui.DsButtonStyle
import com.dasisiheung.android.core.ui.DsSpace
import com.dasisiheung.android.core.ui.DsType
import com.dasisiheung.android.core.ui.ProviderTabItem
import com.dasisiheung.android.core.ui.rememberReduceMotion
import com.dasisiheung.android.feature.common.CommonNavigator
import com.dasisiheung.android.feature.common.CommonRoutes
import com.dasisiheung.android.feature.common.commonGraph
import com.dasisiheung.android.feature.provider.ProviderRoute
import com.dasisiheung.android.feature.provider.ProviderViewModel
import com.dasisiheung.android.feature.provider.commonExits
import com.dasisiheung.android.feature.provider.providerViewModel

/**
 * DEBUG PREVIEW of the provider app: provider screens plus the shared common screens (마이, 채팅, 설정 …) on one
 * navigation graph, with the fixture session bound by [ProviderPreviewActivity]. It is not a login and not the product
 * host: the production host stays unavailable until a verified secure session adapter exists.
 *
 * Stack model: the provider destination is the bottom of the stack and keeps the provider ViewModel (owner = its
 * NavBackStackEntry). 마이/채팅 are pushed above it, so a round trip returns to the same stack and draft; system Back
 * from a common tab returns to the provider and from the provider root leaves the activity ([onExit]).
 *
 * Account isolation (H2): every callback handed to a screen belongs to ONE [Origin] (session snapshot + provider
 * entry id) fixed when it was created and is checked again at delivery ([OriginGuard]); an old callback is inert and is
 * never rebound to the next account's ViewModel. While the gate and the stack disagree (cleanup pending) nothing
 * actionable is composed. A change of account navigates with popUpTo(0), dropping the old entries and ViewModels.
 */
@Composable
internal fun ProviderCombinedHost(
    session: State<SessionSnapshot>,
    currentSession: () -> SessionSnapshot,
    receipts: SignOutReceipts,
    onStartFixture: () -> Unit,
    onExit: () -> Unit,
) {
    val nav = rememberNavController()
    val current by nav.currentBackStackEntryAsState()
    val route = current?.destination?.route
    // Recomputed on every navigation (current changes); getBackStackEntry throws when no provider entry is in the stack.
    val providerEntry = remember(current) { runCatching { nav.getBackStackEntry(HostRoutes.PROVIDER) }.getOrNull() }
    val providerScope = providerEntry?.arguments?.getLong(HostRoutes.ARG_SCOPE)
    val gate = gateFor(session.value)
    var requestedRole by remember { mutableStateOf<AccountRole?>(null) }

    LaunchedEffect(gate, route, providerEntry) {
        destinationFor(gate, route, providerScope)?.let { dest -> nav.navigate(dest) { popUpTo(0) { inclusive = true } } }
    }
    if (!renderable(gate, route, providerScope)) { // cleanup pending: nothing actionable from the previous identity
        Box(Modifier.fillMaxSize().background(Ds.colors.bg))
        return
    }

    val port = remember(nav) { SessionPort(currentSession) { runCatching { nav.getBackStackEntry(HostRoutes.PROVIDER) }.getOrNull()?.id } }
    val providerVm: ProviderViewModel? = providerEntry?.let { providerViewModel(it) }
    // Owner = the provider entry: the same ViewModel for every tab round trip, cleared when the entry is popped.
    val bound: BoundEntry? = if (providerEntry != null && providerVm != null && providerScope != null) {
        remember(providerEntry.id) {
            val guard = port.guardFor(SessionSnapshot(AccountRole.PROVIDER, providerScope, memberId = 1L), providerEntry.id)
            val toProvider = { nav.backToProvider(); Unit }
            BoundEntry(
                guard = guard,
                tabs = HostTabs(guard, showCommon = nav::showCommonTab, toProvider = toProvider, showProviderRoot = { providerVm.showRoot(it); Unit }),
                navigator = providerNavigator(
                    guard, providerVm.commonExits(toProvider),
                    openChatTab = { nav.showCommonTab(CommonRoutes.CHAT_LIST) },
                    receipts = receipts,
                    toLogin = { requested -> requestedRole = requested }, // nothing is authenticated here; only the requested target is kept
                    appVersion = BuildConfig.VERSION_NAME,
                ),
            )
        }
    } else null
    val navigator = bound?.navigator ?: remember { providerNavigator(OriginGuard.never(), NO_EXITS, {}, receipts, {}, BuildConfig.VERSION_NAME) }
    val providerState by (providerVm?.state?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(null) })
    val barTab = hostActiveTab(route, providerState?.rootTab, providerState?.showsTabBar ?: true)
    val transitionDuration = if (rememberReduceMotion()) 0 else 200

    Column(Modifier.fillMaxSize().background(Ds.colors.bg)) {
        Text(
            "개발용 미리보기 · 모의 제공자 계정 · 서버 미연결",
            style = DsType.caption, color = Ds.colors.textSub,
            modifier = Modifier.fillMaxWidth().background(Ds.colors.pointTint).statusBarsPadding().padding(horizontal = DsSpace.gutter, vertical = 2.dp),
        )
        Scaffold(
            modifier = Modifier.weight(1f).consumeWindowInsets(WindowInsets.statusBars),
            containerColor = Ds.colors.bg,
            contentWindowInsets = WindowInsets(0),
            bottomBar = {
                if (barTab != null && bound != null) DsBottomNavigation(ProviderTabItem.entries, barTab, onSelected = bound.tabs::onBarTap)
            },
        ) { padding ->
            NavHost(
                nav,
                startDestination = HostRoutes.ENTRY,
                modifier = Modifier.padding(padding),
                enterTransition = { fadeIn(tween(transitionDuration)) },
                exitTransition = { fadeOut(tween(transitionDuration)) },
                popEnterTransition = { fadeIn(tween(transitionDuration)) },
                popExitTransition = { fadeOut(tween(transitionDuration)) },
            ) {
                composable(HostRoutes.ENTRY) { Box(Modifier.fillMaxSize().background(Ds.colors.bg)) }
                composable(HostRoutes.PROVIDER, arguments = listOf(navArgument(HostRoutes.ARG_SCOPE) { type = NavType.LongType })) { entry ->
                    val b = bound?.takeIf { it.guard.origin.entryId == entry.id }
                    if (b == null) Box(Modifier.fillMaxSize().background(Ds.colors.bg)) else ProviderRoute(
                        onExit = { b.guard.run(onExit) },
                        onTabSelected = b.tabs::onProviderTab,
                        onOpenChat = null, // a request id is not a conversation id; provider shows "not connected"
                        viewModel = providerViewModel(entry),
                        bottomBar = null,
                    )
                }
                composable(HostRoutes.SIGNED_OUT) { entry ->
                    val rendered = session.value // the snapshot this screen is composed for
                    val g = remember(entry.id, rendered) { port.guardFor(rendered, null) }
                    GateScreen(
                        title = "로그아웃됐어요",
                        body = buildString {
                            append("개발용 미리보기 세션이 끝났어요. 모의 데이터라 서버에는 아무 요청도 보내지 않았어요. 이전 계정의 내용은 지워졌고, 새로 시작해도 복원되지 않아요.")
                            if (requestedRole == AccountRole.CREATOR) append("\n\n창작자 계정으로 전환하는 화면은 이 제공자 미리보기에 없어요.")
                        },
                        primary = "새 제공자 미리보기 시작" to { g.run { requestedRole = null; onStartFixture() } },
                        onExit = { g.run(onExit) },
                    )
                }
                composable(HostRoutes.MISMATCH) { entry ->
                    val rendered = session.value // the snapshot this screen is composed for
                    val g = remember(entry.id, rendered) { port.guardFor(rendered, null) }
                    GateScreen(
                        title = "제공자 전용 미리보기예요",
                        body = "지금 모의 역할이 제공자가 아니라서 제공자 화면과 공통 화면을 열지 않았어요.",
                        primary = "새 제공자 미리보기 시작" to { g.run(onStartFixture) },
                        onExit = { g.run(onExit) },
                    )
                }
                commonGraph(nav, navigator)
            }
        }
    }
}

/** Everything created for ONE provider entry/identity; replaced as a whole when the entry changes. */
private class BoundEntry(val guard: OriginGuard, val tabs: HostTabs, val navigator: CommonNavigator)

private val NO_EXITS = com.dasisiheung.android.feature.provider.ProviderCommonExits({}, {}, {})

/** Common tab pushed above the provider; switching between common tabs replaces the current one. */
private fun NavController.showCommonTab(route: String) =
    navigate(route) { popUpTo(HostRoutes.PROVIDER) { inclusive = false }; launchSingleTop = true }

/** Back to the provider destination (its ViewModel and stack untouched); no-op when it is already on top. */
private fun NavController.backToProvider() = popBackStack(HostRoutes.PROVIDER, inclusive = false)

@Composable
private fun GateScreen(title: String, body: String, primary: Pair<String, () -> Unit>, onExit: () -> Unit) {
    Column(Modifier.fillMaxSize().background(Ds.colors.bg).padding(DsSpace.gutter), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(title, style = DsType.display, color = Ds.colors.text)
        Text(body, style = DsType.body, color = Ds.colors.textSub)
        DsButton(primary.first, primary.second)
        DsButton("닫기", onExit, style = DsButtonStyle.Secondary)
    }
}
