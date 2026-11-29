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
 * load." Coming back reverses it on the same 300ms and curve for both screens, so a predictive
 * back swipe moves them together under the finger.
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

    SharedHost(modifier) {
        NavHost(
            navController = navController,
            startDestination = startDestination,
            modifier = Modifier.fillMaxSize(),
            enterTransition = { if (siblings()) tabArrive(tabIn, tabWait, motion) else pushIn(push, motion) },
            exitTransition = { if (siblings()) tabLeave(tabOut, motion) else pushUnder(push, motion) },
            popEnterTransition = { if (siblings()) tabArrive(tabIn, tabWait, motion) else pullBack(push, motion) },
            popExitTransition = { if (siblings()) tabLeave(tabOut, motion) else pushAway(push, motion) },
            builder = builder,
        )
    }
}
