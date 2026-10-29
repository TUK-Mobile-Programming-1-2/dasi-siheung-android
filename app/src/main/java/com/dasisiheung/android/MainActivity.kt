package com.dasisiheung.android

import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.dasisiheung.android.core.data.OnboardingRepository
import com.dasisiheung.android.core.data.UserRole
import com.dasisiheung.android.core.ui.DasiTheme
import com.dasisiheung.android.core.ui.Ds
import com.dasisiheung.android.feature.auth.EmailLoginRoute
import com.dasisiheung.android.feature.auth.RoleSelectionRoute
import com.dasisiheung.android.feature.auth.SignupRoute
import com.kakao.vectormap.KakaoMapSdk
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.flow.map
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

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            // null = DataStore not read yet; List wrapper distinguishes "no role saved".
            val saved by remember { onboarding.role.map { listOf(it) } }.collectAsStateWithLifecycle(initialValue = null)
            DasiTheme {
                // Opaque themed host under every destination. NavHost's default transition fades the outgoing and
                // incoming screens at the same time (fadeIn/fadeOut, 700ms), so mid-transition both are translucent;
                // without this layer the light window background (Theme.Material.Light) bleeds through as a
                // screen-wide grey veil in dark mode. Also covers the DataStore-loading frame.
                Box(Modifier.fillMaxSize().background(Ds.colors.bg)) {
                    saved?.let { AuthNavHost(it.first()) }
                }
            }
        }
    }
}

private object Routes {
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
    val role = savedRole ?: UserRole.CREATOR
    NavHost(nav, startDestination = start) {
        composable(Routes.ROLE) {
            RoleSelectionRoute(onConfirmed = {
                // Single top: a repeated callback can never stack a second login screen.
                nav.navigate(Routes.EMAIL) { popUpTo(Routes.ROLE) { inclusive = true }; launchSingleTop = true }
            })
        }
        composable(Routes.EMAIL) {
            EmailLoginRoute(onSignup = { nav.navigate(Routes.SIGNUP) { launchSingleTop = true } })
        }
        composable(Routes.SIGNUP) {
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
