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
 * iOS draws the same push, back and tab fade-through as Android. The edge back swipe comes from
 * Compose UI's own edge pan recognizer, so passing our transitions no longer costs it.
 *
 * The swipe is the same move under the finger, [swipeAway] and [swipeReturn], and once it is let go
 * the rest plays on the standard curve like a tapped back.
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
