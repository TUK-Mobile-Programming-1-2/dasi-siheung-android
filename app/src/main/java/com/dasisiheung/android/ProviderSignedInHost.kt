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
import androidx.navigation.NavBackStackEntry
import androidx.compose.runtime.LaunchedEffect
import com.dasisiheung.android.core.data.remote.UnreadBadge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.dasisiheung.android.core.data.common.AccountRole
import com.dasisiheung.android.core.data.common.SessionSnapshot
import com.dasisiheung.android.core.data.explore.InboxKind
import com.dasisiheung.android.core.ui.Ds
import com.dasisiheung.android.core.ui.DsBottomNavigation
import com.dasisiheung.android.core.ui.ProviderTabItem
import com.dasisiheung.android.core.ui.rememberReduceMotion
import com.dasisiheung.android.feature.common.CommonNavigator
import com.dasisiheung.android.feature.common.CommonRoutes
import com.dasisiheung.android.feature.common.commonGraph
import com.dasisiheung.android.feature.explore.InboxScreen
import com.dasisiheung.android.feature.provider.ProviderRepository
import com.dasisiheung.android.feature.provider.ProviderRoute
import com.dasisiheung.android.feature.provider.ProviderTab
import com.dasisiheung.android.feature.provider.commonExits
import com.dasisiheung.android.feature.provider.providerViewModel

/** The repository for one signed-in identity: the live server in release, fixtures in debug (bound per source set). */
fun interface ProviderRepositories {
    fun forIdentity(identity: SessionSnapshot): ProviderRepository
}

private const val PROVIDER_ROOT = "provider"
private const val PROVIDER_INBOX = "provider/inbox"

/** The common tab a route belongs to. */
internal fun commonTabOf(route: String?): ProviderTabItem? = when (route) {
    CommonRoutes.MY -> ProviderTabItem.My
    CommonRoutes.CHAT_LIST -> ProviderTabItem.Chat
    else -> null
}

/** Resolves which bottom navigation tab should be highlighted, or null if the bar should be hidden. */
internal fun activeTabOf(route: String?, providerTab: ProviderTab?, showsProviderBar: Boolean): ProviderTabItem? = when (route) {
    CommonRoutes.MY -> ProviderTabItem.My
    CommonRoutes.CHAT_LIST -> ProviderTabItem.Chat
    PROVIDER_ROOT -> if (showsProviderBar) {
        when (providerTab) {
            ProviderTab.Requests -> ProviderTabItem.Requests
            else -> ProviderTabItem.MySpace
        }
    } else null
    else -> null
}

/**
 * Signed-in host of a server-confirmed PROVIDER: provider roots at the bottom of the stack, 마이/채팅 pushed above them.
 * [MainActivity] keys the saveable graph by stable member/role, and [providerViewModel]'s VM ends itself when that identity does.
 * The shared bottom navigation bar is hoisted here across both provider roots and common tabs, eliminating duplicate
 * overlapping bars and ghost crossfades when transitioning between tabs.
 */
@Composable
internal fun ProviderSignedInHost(
    identity: SessionSnapshot,
    repositories: ProviderRepositories,
    toLogin: (AccountRole?) -> Unit,
    onExit: () -> Unit,
    pendingConversation: String? = null,
    onPendingOpened: () -> Unit = {},
    unreadBadge: UnreadBadge? = null,
    pendingApplication: String? = null,
    onApplicationOpened: () -> Unit = {},
) {
    val nav = rememberNavController()
    // 채팅 알림을 눌러 들어왔으면 그 대화방을 연다.
    LaunchedEffect(pendingConversation) {
        if (pendingConversation != null) {
            nav.navigate(CommonRoutes.conversation(pendingConversation))
            onPendingOpened()
        }
    }
    val current by nav.currentBackStackEntryAsState()
    val root = remember(current) { runCatching { nav.getBackStackEntry(PROVIDER_ROOT) }.getOrNull() }
    val generationSaver = remember {
        androidx.compose.runtime.saveable.listSaver<ProviderGenerationState, Any>(
            save = { listOf(it.generation, it.scope, it.process) },
            restore = { ProviderGenerationState(it[0] as Long, it[1] as Long, it[2] as String) },
        )
    }
    var generationState by androidx.compose.runtime.saveable.rememberSaveable(stateSaver = generationSaver) {
        mutableStateOf(ProviderGenerationState(0L, identity.scope, SignedInProcessEpoch.id))
    }
    val currentGeneration = advanceProviderGeneration(generationState, identity.scope, SignedInProcessEpoch.id)
    if (generationState != currentGeneration) generationState = currentGeneration
    val generation = currentGeneration.generation
    val viewModel = root?.let { providerViewModel(it, key = providerModelKey(generation)) { repositories.forIdentity(identity) } }
    val providerState by (viewModel?.state?.collectAsStateWithLifecycle() ?: remember { mutableStateOf(null) })
    val toRoot = remember(nav) { { nav.popBackStack(PROVIDER_ROOT, inclusive = false); Unit } }
    val showCommon = remember(nav) {
        { route: String -> nav.navigate(route) { popUpTo(PROVIDER_ROOT) { inclusive = false }; launchSingleTop = true } }
    }
    // Retain the Activity target through registration/review/submission and loading. Only a successful open consumes it.
    val applicationReady = providerState?.let {
        it.showsTabBar && !it.submitting && !it.detailLoading && !it.loading && it.error == null && !it.requestsStale
    } == true
    LaunchedEffect(pendingApplication, viewModel, applicationReady, providerState?.requests) {
        if (applicationReady) deliverProviderApplication(pendingApplication, viewModel?.let { vm ->
            { id -> deliverReadyProviderTarget(id, vm.state.value, vm::openRequest)
                .also { handled -> if (handled) toRoot() } }
        }, onApplicationOpened)
    }
    val exits by rememberUpdatedState(viewModel?.commonExits(toRoot))
    val latestToLogin by rememberUpdatedState(toLogin)
    val navigator = remember(nav) {
        CommonNavigator(
            openApplications = { exits?.openApplications?.invoke() },
            openChatTab = { showCommon(CommonRoutes.CHAT_LIST) },
            browseSpaces = { exits?.browseSpaces?.invoke() },
            toLogin = { latestToLogin(it) },
            appVersion = BuildConfig.VERSION_NAME,
            openApplicationDetail = { id -> exits?.openApplicationDetail?.invoke(id) },
            openConversation = { id -> nav.navigate(CommonRoutes.conversation(id)) },
            openSpace = { id -> exits?.openSpace?.invoke(id) },
        )
    }

    val currentRoute = current?.destination?.route ?: PROVIDER_ROOT
    val activeTab = activeTabOf(currentRoute, providerState?.rootTab, providerState?.showsTabBar ?: true)
    val reduceMotion = rememberReduceMotion()
    val transitionDuration = if (reduceMotion) 0 else 300
    // 하단 탭끼리 오갈 때는 페이드만, 그 밖의 화면 이동은 옆으로 살짝 밀리며 페이드한다.
    val tabRoutes = remember { setOf(PROVIDER_ROOT, CommonRoutes.MY, CommonRoutes.CHAT_LIST) }
    fun AnimatedContentTransitionScope<NavBackStackEntry>.plain() =
        reduceMotion || (initialState.destination.route in tabRoutes && targetState.destination.route in tabRoutes)
    val slideSpec = tween<androidx.compose.ui.unit.IntOffset>(transitionDuration, easing = FastOutSlowInEasing)
    val enter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
        if (plain()) fadeIn(tween(transitionDuration)) else fadeIn(tween(transitionDuration)) + slideInHorizontally(slideSpec) { it / 8 }
    }
    val exit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
        if (plain()) fadeOut(tween(transitionDuration)) else fadeOut(tween(transitionDuration)) + slideOutHorizontally(slideSpec) { -it / 8 }
    }
    val popEnter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
        if (plain()) fadeIn(tween(transitionDuration)) else fadeIn(tween(transitionDuration)) + slideInHorizontally(slideSpec) { -it / 8 }
    }
    val popExit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
        if (plain()) fadeOut(tween(transitionDuration)) else fadeOut(tween(transitionDuration)) + slideOutHorizontally(slideSpec) { it / 8 }
    }

    Column(Modifier.fillMaxSize().background(Ds.colors.bg)) {
        // The bar owns the navigation-bar inset while shown, as in ProviderRoute.
        Box(Modifier.weight(1f).then(if (activeTab != null) Modifier.consumeWindowInsets(WindowInsets.navigationBars) else Modifier)) {
            NavHost(
                nav,
                startDestination = PROVIDER_ROOT,
                enterTransition = enter,
                exitTransition = exit,
                popEnterTransition = popEnter,
                popExitTransition = popExit,
                predictivePopEnterTransition = { popEnter() },
                predictivePopExitTransition = { popExit() },
            ) {
                composable(PROVIDER_ROOT) { entry ->
                    ProviderRoute(
                        onExit = onExit,
                        onTabSelected = { tab -> showCommon(if (tab == ProviderTab.Chat) CommonRoutes.CHAT_LIST else CommonRoutes.MY) },
                        onOpenChat = { id -> nav.navigate(CommonRoutes.conversation(id)) },
                        onOpenNotifications = { nav.navigate(PROVIDER_INBOX) { launchSingleTop = true } },
                        viewModel = viewModel ?: providerViewModel(entry, key = providerModelKey(generation)) { repositories.forIdentity(identity) },
                        bottomBar = null,
                    )
                }
                // 창작자와 같은 알림함(03 NOTI).
                composable(PROVIDER_INBOX) {
                    InboxScreen(onBack = { nav.popBackStack() }, onOpen = { item ->
                        if (item.targetId.isBlank()) return@InboxScreen
                        if (item.kind == InboxKind.MESSAGE) nav.navigate(CommonRoutes.conversation(item.targetId))
                        else {
                            nav.popBackStack()
                            exits?.openApplicationDetail?.invoke(item.targetId)
                        }
                    })
                }
                commonGraph(nav, navigator)
            }
        }
        if (activeTab != null) DsBottomNavigation(
            items = ProviderTabItem.entries,
            selected = activeTab,
            badges = mapOf(ProviderTabItem.Chat to (unreadBadge?.count?.collectAsStateWithLifecycle()?.value ?: 0)),
            onSelected = { item ->
                if (providerState?.submitting == true) return@DsBottomNavigation
                when (item) {
                    ProviderTabItem.My -> showCommon(CommonRoutes.MY)
                    ProviderTabItem.Chat -> showCommon(CommonRoutes.CHAT_LIST)
                    ProviderTabItem.MySpace -> {
                        toRoot()
                        viewModel?.showRoot(ProviderTab.MySpace)
                    }
                    ProviderTabItem.Requests -> {
                        toRoot()
                        viewModel?.showRoot(ProviderTab.Requests)
                    }
                }
            },
        )
    }
}
