package com.ptut.expense.nav

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import com.ptut.expense.design.orStill
import com.ptut.expense.design.ptutMotion

/**
 * Android draws page 02's push: 300ms on the standard curve, and the screen being left behind
 * drifts 22% of the way and dims to 35% rather than leaving.
 *
 * "It stays visibly underneath, which is what makes back feel like a return instead of a new
 * load." Coming back reverses it on the same 300ms and curve for both screens.
 *
 * Predictive back is the same move under the finger, [swipeAway] and [swipeReturn]. Left out, the
 * library shrinks the screen into the middle, which is not our back.
 *
 * A move between two bar entries fades through instead. Page 02 spends direction on hierarchy, and
 * four tabs are not deeper than each other; the travelling pill in the bar is what carries that.
 */
@Composable
actual fun PtutNavHost(
    navController: NavHostController,
    startDestination: PtutRoute,
    modifier: Modifier,
    builder: NavGraphBuilder.() -> Unit,
) {
    val motion = MaterialTheme.ptutMotion
    val push = motion.push.orStill()
    val tabOut = motion.tabOut.orStill()
    val tabWait = motion.tabWait.orStill()
    val tabIn = motion.tabIn.orStill()
    val curve = rememberSwipeCurve(motion)

    SharedHost(modifier) {
        NavHost(
            navController = navController,
            startDestination = startDestination,
            modifier = Modifier.fillMaxSize(),
            enterTransition = { if (siblings()) tabArrive(tabIn, tabWait, motion) else pushIn(push, motion) },
            exitTransition = { if (siblings()) tabLeave(tabOut, motion) else pushUnder(push, motion) },
            popEnterTransition = { if (siblings()) tabArrive(tabIn, tabWait, motion) else pullBack(push, motion) },
            popExitTransition = { if (siblings()) tabLeave(tabOut, motion) else pushAway(push, motion) },
            predictivePopEnterTransition = {
                // Waits for the old tab to be gone, so a finger held halfway never shows both.
                if (siblings()) tabArrive(tabIn, tabOut, motion) else swipeReturn(push, curve, motion)
            },
            predictivePopExitTransition = { if (siblings()) tabLeave(tabOut, motion) else swipeAway(push, curve) },
            builder = builder,
        )
    }
}
