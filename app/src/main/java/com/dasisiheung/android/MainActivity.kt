package com.dasisiheung.android

import android.Manifest
import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.dasisiheung.android.core.data.AuthRepository
import com.dasisiheung.android.core.data.OnboardingRepository
import com.dasisiheung.android.core.data.ThemeMode
import com.dasisiheung.android.core.data.ThemeModeRepository
import com.dasisiheung.android.core.data.UserRole
import com.dasisiheung.android.core.data.common.AccountRole
import com.dasisiheung.android.core.data.common.AuthenticatedSession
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
import com.dasisiheung.android.feature.common.CommonDoc
import com.dasisiheung.android.feature.common.DocumentScreen
import com.dasisiheung.android.feature.explore.SpaceShareLink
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

    /**
     * Target of a tap on this app's own notification (chat room or application), with the account that posted it. Only
     * [NotificationTapActivity] supplies it through the inbox. Cleared once opened.
     */
    private var pendingTap by mutableStateOf<NotificationTap?>(null)
    /** 대기 중인 공간 공유 링크와 수신 시각(부팅 뒤 경과 ms). 함께 묶어 같은 링크 재수신도 갱신으로 본다. */
    private data class PendingSharedSpace(val id: String, val receivedAt: Long)
    private var pendingSharedSpace by mutableStateOf<PendingSharedSpace?>(null)

    override fun onNewIntent(intent: Intent) {
        val launchIntent = readLaunchIntent(intent, acceptSharedSpace = true)
        super.onNewIntent(launchIntent)
        setIntent(launchIntent)
        NotificationTapInbox.take()?.let { pendingTap = it }
    }

    private fun readLaunchIntent(intent: Intent, acceptSharedSpace: Boolean): Intent {
        if (intent.action != Intent.ACTION_VIEW) return intent
        if (acceptSharedSpace) {
            SpaceShareLink.spaceId(intent.dataString)?.let {
                pendingSharedSpace = PendingSharedSpace(it, android.os.SystemClock.elapsedRealtime())
            }
        }
        // Navigation reads the activity intent when it creates a graph. Only the validated ID may select a destination.
        return Intent(Intent.ACTION_MAIN)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString(PENDING_TAP, pendingTap?.uri())
        outState.putString(PENDING_SHARED_SPACE, pendingSharedSpace?.id)
        outState.putLong(PENDING_SHARED_SPACE_AT, pendingSharedSpace?.receivedAt ?: 0L)
        super.onSaveInstanceState(outState)
    }

    private companion object {
        const val PENDING_TAP = "pending.notification.tap"
        const val PENDING_SHARED_SPACE = "pending.shared.space"
        const val PENDING_SHARED_SPACE_AT = "pending.shared.space.at"
        /** 공유 링크를 로그인 뒤 열어 주는 최대 대기 시간(10분). */
        const val SHARED_SPACE_TTL_MS = 10 * 60 * 1000L
    }

    /** Account switch: the chosen type becomes the COM-00 preference. Sign-out already happened, so a failed write only loses the hint. */
    private fun rememberRole(role: AccountRole?) {
        val next = authRole(role) ?: return
        lifecycleScope.launch { try { onboarding.setRole(next) } catch (_: IOException) { } }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // A recreated Activity (also after process death) keeps its unopened tap; the owner check below still applies.
        pendingTap = NotificationTapInbox.take() ?: NotificationTap.parse(savedInstanceState?.getString(PENDING_TAP))
        pendingSharedSpace = savedInstanceState?.getString(PENDING_SHARED_SPACE)?.let {
            PendingSharedSpace(it, savedInstanceState.getLong(PENDING_SHARED_SPACE_AT, 0L))
        }
        setIntent(readLaunchIntent(intent, acceptSharedSpace = savedInstanceState == null))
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
            // A tap belongs to the account that posted it. Once the stored identity is known, any other identity (or none)
            // drops it, so it can neither open in another account nor wait for the next login.
            val tap = pendingTap
            LaunchedEffect(restored, identity, tap) { if (restored && tap != null && !tap.ownedBy(identity)) pendingTap = null }
            val owned = tap?.takeIf { restored && it.ownedBy(identity) }
            val chat = owned?.takeIf { it.destination == NotificationDestination.CHAT }?.id
            val application = owned?.takeIf { it.destination == NotificationDestination.APPLICATION }?.id
            val chatOpened = { if (pendingTap?.destination == NotificationDestination.CHAT) pendingTap = null }
            val applicationOpened = { if (pendingTap?.destination == NotificationDestination.APPLICATION) pendingTap = null }
            // 오래된 링크(10분 넘게 로그인하지 않음)는 버린다. 나중에 로그인한 계정이 갑자기 그 공간으로 이동하지 않게.
            val activeSharedSpace = pendingSharedSpace?.takeIf {
                val age = android.os.SystemClock.elapsedRealtime() - it.receivedAt
                it.receivedAt > 0L && age in 0..SHARED_SPACE_TTL_MS
            }
            val sharedSpace = activeSharedSpace?.id
            val staleSharedSpace = pendingSharedSpace?.takeIf { activeSharedSpace == null }
            // 상태는 그리는 도중이 아니라 효과 안에서 바꾼다.
            LaunchedEffect(staleSharedSpace) { if (staleSharedSpace != null && pendingSharedSpace == staleSharedSpace) pendingSharedSpace = null }
            val sharedSpaceHandled: (String) -> Unit = { id ->
                if (pendingSharedSpace?.id == id) pendingSharedSpace = null
            }
            var notificationPrompted by rememberSaveable { mutableStateOf(false) }
            val notificationPermissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission(),
            ) { }
            // Android 13+: 로그인 후 실제 홈이 열릴 때만 알림 권한을 요청한다(스플래시·로그인 화면 차단 방지).
            val hostVisible = !splashState.currentState && !splashState.targetState &&
                restored && identity.memberId != null && !auth.isDemo && identity.role != null
            LaunchedEffect(hostVisible, notificationPrompted) {
                if (hostVisible && !notificationPrompted) {
                    notificationPrompted = true
                    if (Build.VERSION.SDK_INT >= 33 &&
                        ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                    ) {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
            }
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
                        // The guard is the server's role, and each role has its own host. A debug fixture identity never
                        // opens the product host. Sign-out and expiry leave by changing the session.
                        else -> when (if (identity.memberId == null || auth.isDemo) null else identity.role) {
                            AccountRole.PROVIDER -> key(signedInGraphKey(identity)) {
                                ProviderSignedInHost(identity, providerRepositories, ::rememberRole, ::finish, chat, chatOpened, unreadBadge, application, applicationOpened)
                                LaunchedEffect(sharedSpace) {
                                    if (sharedSpace != null) {
                                        Toast.makeText(this@MainActivity, "이용자 계정으로 전환한 뒤 공간 링크를 다시 열어 주세요.", Toast.LENGTH_LONG).show()
                                        sharedSpaceHandled(sharedSpace)
                                    }
                                }
                            }
                            AccountRole.CREATOR -> key(signedInGraphKey(identity)) {
                                CreatorApp(
                                    ::rememberRole, activityTabSelector, searchConditions, chat, chatOpened, unreadBadge,
                                    application, applicationOpened, sharedSpace, sharedSpaceHandled,
                                )
                            }
                            null -> when (val s = startup) {
                                StartupRole.Loading -> Unit
                                StartupRole.Unavailable -> StartupErrorScreen(onRetry = { attempt++ })
                                // Only a successful read builds the auth graph; signup still needs a known/confirmed role.
                                is StartupRole.Known -> AuthNavHost(s.role, identity.expired, identity.withdrawn)
                            }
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
    const val DOC = "auth/doc/{doc}"

    fun doc(doc: CommonDoc) = "auth/doc/${doc.route}"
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
            val active = { nav.currentBackStackEntry == entry && entry.lifecycle.currentState == Lifecycle.State.RESUMED }
            EmailLoginRoute(
                onSignup = {
                    if (active()) nav.navigate(Routes.ROLE) { launchSingleTop = true }
                },
                sessionExpired = sessionExpired,
                accountWithdrawn = accountWithdrawn,
                onOpenPrivacy = { if (active()) nav.navigate(Routes.doc(CommonDoc.Privacy)) { launchSingleTop = true } },
                onOpenTerms = { if (active()) nav.navigate(Routes.doc(CommonDoc.Terms)) { launchSingleTop = true } },
            )
        }
        composable(Routes.SIGNUP) { entry ->
            val role = roleState.value
            if (role == null) {
                LaunchedEffect(Unit) { nav.navigate(Routes.ROLE) { popUpTo(Routes.SIGNUP) { inclusive = true }; launchSingleTop = true } }
                return@composable
            }
            val active = { nav.currentBackStackEntry == entry && entry.lifecycle.currentState == Lifecycle.State.RESUMED }
            SignupRoute(
                role = role,
                canInteract = active,
                onChangeRole = {
                    if (active()) nav.navigate(Routes.CHANGE_ROLE) { launchSingleTop = true }
                },
                onExit = { if (active()) nav.popBackStack(Routes.SIGNUP, inclusive = true) },
                // Signup issues no tokens, so finishing always returns to the single email login root.
                onFinished = {
                    if (active()) nav.navigate(Routes.EMAIL) {
                        popUpTo(Routes.EMAIL) { inclusive = false }
                        launchSingleTop = true
                    }
                },
                onViewTerm = { term ->
                    val doc = termToCommonDoc(term)
                    if (doc != null && active()) nav.navigate(Routes.doc(doc)) { launchSingleTop = true }
                },
                onOpenPrivacy = { if (active()) nav.navigate(Routes.doc(CommonDoc.Privacy)) { launchSingleTop = true } },
                onOpenTerms = { if (active()) nav.navigate(Routes.doc(CommonDoc.Terms)) { launchSingleTop = true } },
            )
        }
        composable(
            Routes.DOC,
            arguments = listOf(navArgument("doc") { type = NavType.StringType }),
        ) { entry ->
            val doc = CommonDoc.entries.firstOrNull { it.route == entry.arguments?.getString("doc") } ?: CommonDoc.Terms
            DocumentScreen(
                doc = doc,
                onBack = {
                    if (nav.currentBackStackEntry == entry && entry.lifecycle.currentState == Lifecycle.State.RESUMED) {
                        nav.popBackStack()
                    }
                },
            )
        }
    }
}
