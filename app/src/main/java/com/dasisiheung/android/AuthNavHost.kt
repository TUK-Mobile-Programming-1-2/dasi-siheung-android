package com.dasisiheung.android

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.Lifecycle
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.dasisiheung.android.core.data.UserRole
import com.dasisiheung.android.core.ui.rememberReduceMotion
import com.dasisiheung.android.feature.auth.EmailLoginRoute
import com.dasisiheung.android.feature.auth.RoleSelectionRoute
import com.dasisiheung.android.feature.auth.SignupRoute
import com.dasisiheung.android.feature.auth.signupRole
import com.dasisiheung.android.feature.common.CommonDoc
import com.dasisiheung.android.feature.common.DocumentScreen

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
internal fun AuthNavHost(savedRole: UserRole?, sessionExpired: Boolean, accountWithdrawn: Boolean) {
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
