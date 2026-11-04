package com.dasisiheung.android

import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.dasisiheung.android.core.data.OnboardingRepository
import com.dasisiheung.android.core.data.ThemeMode
import com.dasisiheung.android.core.data.ThemeModeRepository
import com.dasisiheung.android.core.data.UserRole
import com.dasisiheung.android.core.ui.DasiTheme
import com.dasisiheung.android.core.ui.Ds
import com.dasisiheung.android.core.ui.rememberReduceMotion
import com.dasisiheung.android.feature.auth.EmailLoginRoute
import com.dasisiheung.android.feature.auth.RoleSelectionRoute
import com.dasisiheung.android.feature.auth.SignupRoute
import com.dasisiheung.android.feature.auth.StartupErrorScreen
import com.dasisiheung.android.feature.auth.StartupRole
import com.dasisiheung.android.feature.auth.StartupRoleState
import com.dasisiheung.android.feature.auth.signupRole
import com.kakao.vectormap.KakaoMapSdk
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class DasiApp : Application() {
    override fun onCreate() {
        super.onCreate()
        if (BuildConfig.KAKAO_NATIVE_APP_KEY.isNotEmpty()) KakaoMapSdk.init(this, BuildConfig.KAKAO_NATIVE_APP_KEY)
    }
}

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var onboarding: OnboardingRepository
    @Inject lateinit var themeModeRepository: ThemeModeRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            // Loading until a read succeeds; Unavailable after 3 s without one (audit S1). "다시 시도" bumps the attempt,
            // which creates a fresh holder and re-subscribes the read.
            var attempt by remember { mutableIntStateOf(0) }
            val startup by remember(attempt) { StartupRoleState(onboarding.role) }.events
                .collectAsStateWithLifecycle(initialValue = StartupRole.Loading)
            // Screen mode comes from the imported setting (설정 > 화면 모드); system bar icons follow the chosen mode.
            val mode by themeModeRepository.themeMode.collectAsStateWithLifecycle(ThemeMode.SYSTEM)
            val dark = mode.isDark(systemDark = isSystemInDarkTheme())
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
                    when (val s = startup) {
                        StartupRole.Loading -> Unit
                        StartupRole.Unavailable -> StartupErrorScreen(onRetry = { attempt++ })
                        // Only a successful read builds the auth graph; signup still needs a known/confirmed role.
                        is StartupRole.Known -> AuthNavHost(s.role)
                    }
                }
            }
        }
    }
}

internal object Routes {
    const val ROLE = "role"
    const val EMAIL = "login/email"
    const val SIGNUP = "signup"
}

/** Pre-login graph (no tab bar). Post-login destinations (USR-01 / HST-00) are owned by other modules. */
@Composable
private fun AuthNavHost(savedRole: UserRole?) {
    val nav = rememberNavController()
    // savedRole updates from DataStore after COM-00; start destination is fixed at first composition.
    val start = remember { if (savedRole == null) Routes.ROLE else Routes.EMAIL }
    // The role confirmed on COM-00 in this session; signup never falls back to a default role (audit R1).
    var confirmed by rememberSaveable { mutableStateOf<UserRole?>(null) }
    val role = signupRole(confirmed, savedRole)
    // 280 ms dissolve (0 ms when the user turned animations off). The opaque host in MainActivity stays under it.
    val transition = if (rememberReduceMotion()) 0 else 280
    NavHost(
        nav, startDestination = start,
        enterTransition = { fadeIn(tween(transition)) }, exitTransition = { fadeOut(tween(transition)) },
        popEnterTransition = { fadeIn(tween(transition)) }, popExitTransition = { fadeOut(tween(transition)) },
    ) {
        composable(Routes.ROLE) {
            RoleSelectionRoute(onConfirmed = {
                confirmed = it
                // Single top: a repeated callback can never stack a second login screen.
                nav.navigate(Routes.EMAIL) { popUpTo(Routes.ROLE) { inclusive = true }; launchSingleTop = true }
            })
        }
        composable(Routes.EMAIL) {
            EmailLoginRoute(onSignup = { nav.navigate(Routes.SIGNUP) { launchSingleTop = true } })
        }
        composable(Routes.SIGNUP) {
            if (role == null) {
                LaunchedEffect(Unit) { nav.navigate(Routes.ROLE) { popUpTo(nav.graph.id) { inclusive = true }; launchSingleTop = true } }
                return@composable
            }
            SignupRoute(
                role = role,
                onChangeRole = { nav.navigate(Routes.ROLE) { popUpTo(nav.graph.id) { inclusive = true }; launchSingleTop = true } },
                onExit = { nav.popBackStack(Routes.SIGNUP, inclusive = true) },
                // ponytail: USR-01 / HST-00 are not in this graph yet (shared tab bar pending), so finishing returns to login.
                // Return to the single email login root after the signup preview.
                onFinished = { nav.navigate(Routes.EMAIL) { popUpTo(nav.graph.id) { inclusive = true }; launchSingleTop = true } },
            )
        }
    }
}
