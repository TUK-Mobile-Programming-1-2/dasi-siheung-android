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
import androidx.compose.ui.unit.IntOffset
import androidx.navigation.NavBackStackEntry

/** 화면이 옆으로 밀리는 거리: 화면 너비의 1/8. */
private const val SLIDE_DIVISOR = 8

internal class TabNavigationTransitions(private val tabRoutes: Set<String>, private val reduceMotion: Boolean) {
    private val duration = if (reduceMotion) 0 else 300
    private val slideSpec = tween<IntOffset>(duration, easing = FastOutSlowInEasing)

    private fun AnimatedContentTransitionScope<NavBackStackEntry>.fadeOnly() =
        reduceMotion || (initialState.destination.route in tabRoutes && targetState.destination.route in tabRoutes)

    val enter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
        if (fadeOnly()) fadeIn(tween(duration))
        else fadeIn(tween(duration)) + slideInHorizontally(slideSpec) { it / SLIDE_DIVISOR }
    }
    val exit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
        if (fadeOnly()) fadeOut(tween(duration))
        else fadeOut(tween(duration)) + slideOutHorizontally(slideSpec) { -it / SLIDE_DIVISOR }
    }
    // 뒤로 갈 때(버튼·제스처 모두): 이전 화면은 왼쪽에서 돌아오고, 지금 화면은 오른쪽으로 밀려 나간다. 화면이 줄어들지 않는다.
    val popEnter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
        if (fadeOnly()) fadeIn(tween(duration))
        else fadeIn(tween(duration)) + slideInHorizontally(slideSpec) { -it / SLIDE_DIVISOR }
    }
    val popExit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
        if (fadeOnly()) fadeOut(tween(duration))
        else fadeOut(tween(duration)) + slideOutHorizontally(slideSpec) { it / SLIDE_DIVISOR }
    }
}
