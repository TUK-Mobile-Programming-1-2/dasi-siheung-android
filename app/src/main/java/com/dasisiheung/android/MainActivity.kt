package com.dasisiheung.android

import android.app.Application
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.Lifecycle
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.dasisiheung.android.core.data.AuthRepository
import com.dasisiheung.android.core.data.OnboardingRepository
import com.dasisiheung.android.core.data.ThemeMode
import com.dasisiheung.android.core.data.ThemeModeRepository
import com.dasisiheung.android.core.data.UserRole
import com.dasisiheung.android.core.data.common.AccountRole
import com.dasisiheung.android.core.data.common.AuthenticatedSession
import com.dasisiheung.android.core.data.common.SessionSnapshot
import com.dasisiheung.android.core.ui.DasiTheme
import com.dasisiheung.android.core.ui.Ds
import com.dasisiheung.android.core.ui.rememberReduceMotion
import com.dasisiheung.android.feature.auth.EmailLoginRoute
import com.dasisiheung.android.feature.auth.LaunchSplash
import com.dasisiheung.android.feature.auth.RoleSelectionRoute
import com.dasisiheung.android.feature.auth.SignupRoute
import com.dasisiheung.android.feature.auth.StartupErrorScreen
import com.dasisiheung.android.feature.auth.StartupRole
import com.dasisiheung.android.feature.auth.StartupRoleState
import com.dasisiheung.android.feature.auth.signupRole
import com.dasisiheung.android.feature.common.CommonNavigator
import com.dasisiheung.android.feature.common.CommonRoutes
import com.dasisiheung.android.feature.common.commonGraph
import com.kakao.vectormap.KakaoMapSdk
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import java.io.IOException
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var onboarding: OnboardingRepository
    @Inject lateinit var themeModeRepository: ThemeModeRepository
    @Inject lateinit var session: AuthenticatedSession
    @Inject lateinit var auth: AuthRepository
    @Inject lateinit var providerRepositories: ProviderRepositories
    @Inject lateinit var activityTabSelector: com.dasisiheung.android.feature.activity.ActivityTabSelector
    @Inject lateinit var searchConditions: com.dasisiheung.android.feature.explore.SearchConditions
    @Inject lateinit var unreadBadge: com.dasisiheung.android.core.data.remote.UnreadBadge
    @Inject lateinit var accountCleaner: AccountStateCleaner

    /** 채팅 알림으로 들어온 대화방 id. 열고 나면 비운다. */
    private var pendingConversation by mutableStateOf<String?>(null)

    /** 신청 알림(제공자의 가격 제안 등)으로 들어온 신청 id. 열고 나면 비운다. */
    private var pendingApplication by mutableStateOf<String?>(null)

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val targets = takeNotificationTargets(intent::getStringExtra) { intent.removeExtra(it) }
        pendingConversation = targets.conversation
        pendingApplication = targets.application
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString(PENDING_CHAT, pendingConversation)
        outState.putString(PENDING_APPLICATION, pendingApplication)
        super.onSaveInstanceState(outState)
    }

    private companion object {
        const val PENDING_CHAT = "pending.notification.chat"
        const val PENDING_APPLICATION = "pending.notification.application"
    }

    /** Account switch: the chosen type becomes the COM-00 preference. Sign-out already happened, so a failed write only loses the hint. */
    private fun rememberRole(role: AccountRole?) {
        val next = authRole(role) ?: return
        lifecycleScope.launch { try { onboarding.setRole(next) } catch (_: IOException) { } }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val targets = takeNotificationTargets({ intent?.getStringExtra(it) }) { intent?.removeExtra(it) }
        pendingConversation = if (savedInstanceState == null) targets.conversation else savedInstanceState.getString(PENDING_CHAT)
        pendingApplication = if (savedInstanceState == null) targets.application else savedInstanceState.getString(PENDING_APPLICATION)
        // 계정이 바뀌면 이전 계정의 알림에서 들어온 대화방은 열지 않는다.
        lifecycleScope.launch { accountCleaner.changed.collect { pendingConversation = null; pendingApplication = null } }
        // Android 13+: 알림 권한을 허용해야 채팅 알림이 뜬다.
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1001)
        setContent {
            // Loading until a read succeeds; Unavailable after 3 s without one (audit S1). "다시 시도" bumps the attempt,
            // which creates a fresh holder and re-subscribes the read.
            var attempt by remember { mutableIntStateOf(0) }
            val startup by remember(attempt) { StartupRoleState(onboarding.role) }.events
                .collectAsStateWithLifecycle(initialValue = StartupRole.Loading)
            // Screen mode comes from the imported setting (설정 > 화면 모드); system bar icons follow the chosen mode.
            val mode by themeModeRepository.themeMode.collectAsStateWithLifecycle(ThemeMode.SYSTEM)
            val dark = mode.isDark(systemDark = isSystemInDarkTheme())
            // The stored identity is loaded before anything is shown, so a signed-in user never sees the login screen flash.
            var restored by remember { mutableStateOf(false) }
            var splash by rememberSaveable { mutableStateOf(true) }
            val splashState = remember { MutableTransitionState(splash) }.apply { targetState = splash }
            LaunchedEffect(Unit) { session.restore(); restored = true }
            val identity by session.snapshot.collectAsStateWithLifecycle()
            DisposableEffect(dark) {
                val style = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT) { dark }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                onDispose {}
            }
            DasiTheme(darkTheme = dark) {
                // Opaque themed host under every destination. NavHost's default transition fades the outgoing and
                // incoming screens at the same time (fadeIn/fadeOut, 700ms), so mid-transition both are translucent;
                // without this layer the light window background (Theme.Material.Light) bleeds through as a
                // screen-wide grey veil in dark mode. Also covers the DataStore-loading frame.
                Box(Modifier.fillMaxSize().background(Ds.colors.bg)) {
                    when {
                        // Until the splash (fade-out included) is gone the host is not composed at all: no hidden button,
                        // field, TalkBack node or back callback exists, so back keeps the platform default. Session
                        // restore and the role read above still run meanwhile.
                        splashState.currentState || splashState.targetState -> Unit
                        !restored -> Unit
                        // The guard is the server's role. A debug fixture identity never opens the product host.
                        identity.role != null && identity.memberId != null && !auth.isDemo -> key(signedInGraphKey(identity)) { SignedInHost(identity, providerRepositories, ::rememberRole, ::finish, pendingConversation, { pendingConversation = null }, unreadBadge, pendingApplication, { pendingApplication = null }) { toLogin ->
                            CreatorApp(toLogin, activityTabSelector, searchConditions, pendingConversation, { pendingConversation = null }, unreadBadge, pendingApplication, { pendingApplication = null })
                        } }
                        else -> when (val s = startup) {
                            StartupRole.Loading -> Unit
                            StartupRole.Unavailable -> StartupErrorScreen(onRetry = { attempt++ })
                            // Only a successful read builds the auth graph; signup still needs a known/confirmed role.
                            is StartupRole.Known -> AuthNavHost(s.role, identity.expired, identity.withdrawn)
                        }
                    }
                    // COM-00 launch animation: plays once, then fades away. `splash` is saveable, so it never replays after
                    // finishing; mid-play progress is restored inside LaunchSplash.
                    AnimatedVisibility(splashState, exit = fadeOut(tween(300))) {
                        LaunchSplash(BuildConfig.VERSION_NAME) { splash = false }
                    }
                }
            }
        }
    }
}

internal object Routes {
    const val ROLE = "role"
    const val CHANGE_ROLE = "signup/change-role"
    const val EMAIL = "login/email"
    const val SIGNUP = "signup"
}

/**
 * Post-login graph: the 02 common screens, reached only with a server-confirmed identity. Sign-out and expiry leave it
 * by changing the session, so [toLogin] only has to keep the account-switch choice. A PROVIDER gets the provider host.
 * ponytail: no tab bar or USR-01 yet (owned by other modules); they replace the toast when they join this graph.
 */
@Composable
private fun SignedInHost(identity: SessionSnapshot, repositories: ProviderRepositories, toLogin: (AccountRole?) -> Unit, onExit: () -> Unit, pendingConversation: String?, onPendingOpened: () -> Unit, unreadBadge: com.dasisiheung.android.core.data.remote.UnreadBadge, pendingApplication: String?, onApplicationOpened: () -> Unit, creator: @Composable ((AccountRole?) -> Unit) -> Unit) {
    if (identity.role == AccountRole.PROVIDER) return ProviderSignedInHost(identity, repositories, toLogin, onExit, pendingConversation, onPendingOpened, unreadBadge, pendingApplication, onApplicationOpened)
    if (identity.role == AccountRole.CREATOR) return creator(toLogin)
    val nav = rememberNavController()
    val context = LocalContext.current
    val pending = { Toast.makeText(context, "아직 준비 중인 화면이에요", Toast.LENGTH_SHORT).show() }
    val navigator = CommonNavigator(
        openApplications = pending,
        openChatTab = { nav.navigate(CommonRoutes.CHAT_LIST) { launchSingleTop = true } },
        browseSpaces = pending,
        toLogin = toLogin,
        appVersion = BuildConfig.VERSION_NAME,
        openConversation = { id -> nav.navigate(CommonRoutes.conversation(id)) },
    )
    NavHost(nav, startDestination = CommonRoutes.MY) { commonGraph(nav, navigator) }
}

/** Pre-login graph (no tab bar). */
@Composable
private fun AuthNavHost(savedRole: UserRole?, sessionExpired: Boolean, accountWithdrawn: Boolean) {
    val nav = rememberNavController()
    // Login stays first; choosing a signup role is a separate, explicit action.
    val start = remember { authEntryRoute(savedRole) }
    // The role confirmed on COM-00 in this session; signup never falls back to a default role (audit R1).
    var confirmed by rememberSaveable { mutableStateOf<UserRole?>(null) }
    // Capture a stable State in the graph builder; role publications must not rebuild the graph.
    val roleState = rememberUpdatedState(signupRole(confirmed, savedRole))
    // 280 ms dissolve (0 ms when the user turned animations off). The opaque host in MainActivity stays under it.
    val transition = if (rememberReduceMotion()) 0 else 280
    NavHost(
        nav, startDestination = start,
        enterTransition = { fadeIn(tween(transition)) }, exitTransition = { fadeOut(tween(transition)) },
        popEnterTransition = { fadeIn(tween(transition)) }, popExitTransition = { fadeOut(tween(transition)) },
    ) {
        composable(Routes.ROLE) { entry ->
            RoleSelectionRoute(onConfirmed = {
                if (nav.currentBackStackEntry == entry && entry.lifecycle.currentState == Lifecycle.State.RESUMED) {
                    confirmed = it
                    nav.navigate(Routes.SIGNUP) {
                        popUpTo(Routes.ROLE) { inclusive = true }
                        launchSingleTop = true
                    }
                }
            }, onBack = { if (nav.currentBackStackEntry == entry && entry.lifecycle.currentState == Lifecycle.State.RESUMED) nav.popBackStack() })
        }
        composable(Routes.CHANGE_ROLE) { entry ->
            // Keep the existing signup entry (and its ViewModel / safe draft) underneath the chooser.
            RoleSelectionRoute(onConfirmed = {
                if (nav.currentBackStackEntry == entry && entry.lifecycle.currentState == Lifecycle.State.RESUMED) {
                    confirmed = it
                    nav.popBackStack()
                }
            }, onBack = { if (nav.currentBackStackEntry == entry && entry.lifecycle.currentState == Lifecycle.State.RESUMED) nav.popBackStack() }, initialRole = roleState.value)
        }
        composable(Routes.EMAIL) { entry ->
            EmailLoginRoute(onSignup = {
                if (nav.currentBackStackEntry == entry && entry.lifecycle.currentState == Lifecycle.State.RESUMED) nav.navigate(Routes.ROLE) { launchSingleTop = true }
            }, sessionExpired = sessionExpired, accountWithdrawn = accountWithdrawn)
        }
        composable(Routes.SIGNUP) { entry ->
            val role = roleState.value
            if (role == null) {
                LaunchedEffect(Unit) { nav.navigate(Routes.ROLE) { popUpTo(Routes.SIGNUP) { inclusive = true }; launchSingleTop = true } }
                return@composable
            }
            SignupRoute(
                role = role,
                canInteract = { nav.currentBackStackEntry == entry && entry.lifecycle.currentState == Lifecycle.State.RESUMED },
                onChangeRole = {
                    if (nav.currentBackStackEntry == entry && entry.lifecycle.currentState == Lifecycle.State.RESUMED) nav.navigate(Routes.CHANGE_ROLE) { launchSingleTop = true }
                },
                onExit = { if (nav.currentBackStackEntry == entry && entry.lifecycle.currentState == Lifecycle.State.RESUMED) nav.popBackStack(Routes.SIGNUP, inclusive = true) },
                // Signup issues no tokens, so finishing always returns to the single email login root.
                onFinished = {
                    if (nav.currentBackStackEntry == entry && entry.lifecycle.currentState == Lifecycle.State.RESUMED) nav.navigate(Routes.EMAIL) {
                        popUpTo(Routes.EMAIL) { inclusive = false }
                        launchSingleTop = true
                    }
                },
            )
        }
    }
}
