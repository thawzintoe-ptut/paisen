package com.ptut.expense.nav

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.navigation.NavBackStackEntry
import androidx.navigationevent.NavigationEventTransitionState
import androidx.navigationevent.NavigationEventTransitionState.InProgress
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import com.ptut.expense.design.PtutMotion
import kotlinx.coroutines.flow.StateFlow

/*
 * Page 02's screen moves, shared by both platforms' [PtutNavHost]: a push drifts the screen it
 * covers 22% and dims it, back reverses that on the same time and curve, and tabs fade through.
 */

/** Both ends of the move are entries of the bottom bar, so neither is deeper than the other. */
internal fun AnimatedContentTransitionScope<NavBackStackEntry>.siblings(): Boolean =
    initialState.destination.isBarDestination() && targetState.destination.isBarDestination()

/** The arriving screen, in from the trailing edge. */
internal fun AnimatedContentTransitionScope<NavBackStackEntry>.pushIn(
    millis: Int,
    motion: PtutMotion,
): EnterTransition = slideIntoContainer(
    towards = SlideDirection.Start,
    animationSpec = tween(millis, easing = motion.standard),
)

/** The screen it covers, which drifts and dims but never leaves. */
internal fun AnimatedContentTransitionScope<NavBackStackEntry>.pushUnder(
    millis: Int,
    motion: PtutMotion,
): ExitTransition = slideOutOfContainer(
    towards = SlideDirection.Start,
    animationSpec = tween(millis, easing = motion.standard),
    targetOffset = { width -> (width * motion.pushParallax).toInt() },
) + fadeOut(tween(millis, easing = motion.standard), targetAlpha = motion.pushDim)

/** Coming back: the screen underneath returns from where it drifted to, and brightens. */
internal fun AnimatedContentTransitionScope<NavBackStackEntry>.pullBack(
    millis: Int,
    motion: PtutMotion,
): EnterTransition = slideIntoContainer(
    towards = SlideDirection.End,
    animationSpec = tween(millis, easing = motion.standard),
    initialOffset = { width -> (width * motion.pushParallax).toInt() },
) + fadeIn(tween(millis, easing = motion.standard), initialAlpha = motion.pushDim)

/** The screen being dismissed leaves on the same time and curve as the one returning under it. */
internal fun AnimatedContentTransitionScope<NavBackStackEntry>.pushAway(
    millis: Int,
    motion: PtutMotion,
): ExitTransition = slideOutOfContainer(
    towards = SlideDirection.End,
    animationSpec = tween(millis, easing = motion.standard),
)

/**
 * Tabs fade through (Material): the new tab starts as the old one is nearly gone, then fades in and
 * grows a little. Nothing moves sideways, because nothing got deeper.
 */
internal fun tabArrive(millis: Int, wait: Int, motion: PtutMotion): EnterTransition =
    fadeIn(tween(millis, delayMillis = wait, easing = motion.emphasized)) +
        scaleIn(tween(millis, delayMillis = wait, easing = motion.emphasized), initialScale = motion.tabGrow)

internal fun tabLeave(millis: Int, motion: PtutMotion): ExitTransition =
    fadeOut(tween(millis, easing = motion.exit))

/**
 * The back button's move, held by a finger: [pushAway] and [pullBack] on [curve]. The edge the swipe
 * began at does not turn it round, because a page came in from the trailing edge and leaves by it.
 */
internal fun AnimatedContentTransitionScope<NavBackStackEntry>.swipeAway(
    millis: Int,
    curve: SwipeCurve,
): ExitTransition = slideOutOfContainer(
    towards = SlideDirection.End,
    animationSpec = tween(millis, easing = curve),
)

/** And the screen under it, coming back from its 22% drift and its dim at the same pace. */
internal fun AnimatedContentTransitionScope<NavBackStackEntry>.swipeReturn(
    millis: Int,
    curve: SwipeCurve,
    motion: PtutMotion,
): EnterTransition = slideIntoContainer(
    towards = SlideDirection.End,
    animationSpec = tween(millis, easing = curve),
    initialOffset = { width -> (width * motion.pushParallax).toInt() },
) + fadeIn(tween(millis, easing = curve), initialAlpha = motion.pushDim)

/**
 * Level while the finger holds the screen, so it stays under it. Once let go, the way that is left
 * takes the button's curve: the library plays it at one speed and stops dead.
 */
internal class SwipeCurve(private val back: StateFlow<NavigationEventTransitionState>?, private val letGo: Easing) : Easing {
    private var held = 0f

    override fun transform(fraction: Float): Float {
        val swipe = back?.value as? InProgress
        if (swipe != null) held = swipe.latestEvent.progress
        if (swipe != null || fraction <= held) return fraction
        return held + (1f - held) * letGo.transform((fraction - held) / (1f - held))
    }
}

@Composable
internal fun rememberSwipeCurve(motion: PtutMotion): SwipeCurve {
    val back = LocalNavigationEventDispatcherOwner.current?.navigationEventDispatcher
    return remember(back, motion) { SwipeCurve(back?.transitionState, motion.standard) }
}
