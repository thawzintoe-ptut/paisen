package com.ptut.expense.nav

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedContentTransitionScope.SlideDirection
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.navigation.NavBackStackEntry
import com.ptut.expense.design.PtutMotion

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

/**
 * The screen being dismissed leaves on the same time and curve as the one returning under it. The
 * back gesture scrubs this pair, so a slow-start curve here would leave the screen behind the finger.
 */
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
 * A back swipe that edge [edge] started: the screen being swiped away. Linear, because the swipe
 * seeks this transition and the screen must stay under the finger.
 */
internal fun AnimatedContentTransitionScope<NavBackStackEntry>.swipeAway(
    edge: Int,
    millis: Int,
    motion: PtutMotion,
): ExitTransition = slideOutOfContainer(
    towards = edge.swipeDirection(),
    animationSpec = tween(millis, easing = motion.linear),
)

/** And the screen under it, coming back from its 22% drift and its dim at the same pace. */
internal fun AnimatedContentTransitionScope<NavBackStackEntry>.swipeReturn(
    edge: Int,
    millis: Int,
    motion: PtutMotion,
): EnterTransition = slideIntoContainer(
    towards = edge.swipeDirection(),
    animationSpec = tween(millis, easing = motion.linear),
    initialOffset = { width -> (width * motion.pushParallax).toInt() },
) + fadeIn(tween(millis, easing = motion.linear), initialAlpha = motion.pushDim)

/** A swipe from the right edge (an RTL layout's start) moves the screens left. */
private fun Int.swipeDirection(): SlideDirection =
    if (this == SWIPE_FROM_RIGHT) SlideDirection.Left else SlideDirection.Right

/** NavigationEvent.EDGE_RIGHT. */
private const val SWIPE_FROM_RIGHT = 1
