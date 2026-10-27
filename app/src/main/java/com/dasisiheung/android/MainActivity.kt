package com.dasisiheung.android

import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.dasisiheung.android.core.data.OnboardingRepository
import com.dasisiheung.android.core.data.UserRole
import com.dasisiheung.android.core.ui.DasiTheme
import com.dasisiheung.android.feature.auth.IdLoginRoute
import com.dasisiheung.android.feature.auth.PhoneLoginRoute
import com.dasisiheung.android.feature.auth.RoleSelectionRoute
import com.dasisiheung.android.feature.auth.SignupRoute
import com.dasisiheung.android.feature.auth.PasswordRecoveryRoute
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
            saved?.let { DasiTheme { AuthNavHost(it.first()) } }
        }
    }
}

private object Routes {
    const val ROLE = "role"
    const val PHONE = "login/phone"
    const val ID = "login/id"
    const val SIGNUP = "signup"
    const val RECOVERY = "password-recovery"
}

/** Pre-login graph (no tab bar). Post-login destinations (USR-01 / HST-00) are owned by other modules. */
@Composable
private fun AuthNavHost(savedRole: UserRole?) {
    val nav = rememberNavController()
    // savedRole updates from DataStore after COM-00; start destination is fixed at first composition.
    val start = remember { if (savedRole == null) Routes.ROLE else Routes.PHONE }
    val role = savedRole ?: UserRole.CREATOR
    NavHost(nav, startDestination = start) {
        composable(Routes.ROLE) {
            RoleSelectionRoute(onConfirmed = {
                // Single top: a repeated callback can never stack a second login screen.
                nav.navigate(Routes.PHONE) { popUpTo(Routes.ROLE) { inclusive = true }; launchSingleTop = true }
            })
        }
        composable(Routes.PHONE) {
            PhoneLoginRoute(
                // Tabs swap roots but save/restore each other's state, so a typed number and OTP timer survive a tab switch.
                onSwitchToId = { nav.navigate(Routes.ID) { popUpTo(Routes.PHONE) { inclusive = true; saveState = true }; launchSingleTop = true; restoreState = true } },
                onSignup = { nav.navigate(Routes.SIGNUP) { launchSingleTop = true } },
            )
        }
        composable(Routes.ID) {
            IdLoginRoute(
                onSwitchToPhone = { nav.navigate(Routes.PHONE) { popUpTo(Routes.ID) { inclusive = true; saveState = true }; launchSingleTop = true; restoreState = true } },
                onSignup = { nav.navigate(Routes.SIGNUP) { launchSingleTop = true } },
                onForgotPassword = { nav.navigate(Routes.RECOVERY) { launchSingleTop = true } },
            )
        }
        composable(Routes.RECOVERY) {
            // Pop by route, not "top": a second tap during the exit transition finds nothing to pop instead of the login screen.
            PasswordRecoveryRoute(onExit = { nav.popBackStack(Routes.RECOVERY, inclusive = true) })
        }
        composable(Routes.SIGNUP) {
            SignupRoute(
                role = role,
                onChangeRole = { nav.navigate(Routes.ROLE) { popUpTo(nav.graph.id) { inclusive = true }; launchSingleTop = true } },
                onExit = { nav.popBackStack(Routes.SIGNUP, inclusive = true) },
                // ponytail: USR-01 / HST-00 are not in this graph yet (shared tab bar pending), so finishing returns to login.
                // Clear the whole graph so signup started from ID login does not leave ID under the new login root.
                onFinished = { nav.navigate(Routes.PHONE) { popUpTo(nav.graph.id) { inclusive = true }; launchSingleTop = true } },
            )
        }
    }
}
