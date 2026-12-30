package com.ptut.expense.nav

import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import com.ptut.expense.ui.sky.LocalSkyScreenScope
import com.ptut.expense.ui.sky.LocalSkySharedScope

/**
 * The app's [androidx.navigation.compose.NavHost], one per platform so each can tune the back
 * gesture. Both draw page 02's moves from NavTransitions.kt: a push at 300ms on the standard curve
 * with the covered screen drifting 22% and dimming, back as the same move reversed, and tabs
 * fading through.
 */
@Composable
expect fun PtutNavHost(
    navController: NavHostController,
    startDestination: PtutRoute,
    modifier: Modifier = Modifier,
    builder: NavGraphBuilder.() -> Unit,
)

/**
 * Whether this move is between two entries of the bottom bar rather than deeper into one.
 *
 * Page 02 hangs meaning on direction: "Horizontal means deeper into the same subject." Four tabs
 * are not deeper than each other, so sliding between them would say something untrue — a reader
 * who saw Reports push in from the right would expect back to return to Today, and it does not.
 * Siblings cross-fade instead; the travelling nav pill is what carries that move.
 */
internal fun isSiblingMove(from: PtutRoute?, to: PtutRoute?): Boolean =
    from.isBarDestination() && to.isBarDestination()

private fun PtutRoute?.isBarDestination(): Boolean =
    this != null && BarDestination.entries.any { it.route::class == this::class }

/** The same question, asked of the destinations a transition scope actually hands over. */
internal fun androidx.navigation.NavDestination.isBarDestination(): Boolean =
    BarDestination.entries.any { hasRoute(it.route::class) }

/**
 * The layer a row's circle and amount fly over while they grow into the record (see skyShared).
 * The host fills it, so [modifier] goes here and the NavHost inside fills the layer.
 */
@Composable
internal fun SharedHost(modifier: Modifier, content: @Composable () -> Unit) {
    SharedTransitionLayout(modifier) {
        CompositionLocalProvider(LocalSkySharedScope provides this) { content() }
    }
}

/**
 * A destination whose rows or record may grow into another's (skyShared rides its enter and exit).
 * They fly only into a page being opened. A back, tapped or swiped, leaves them on their own screens.
 */
internal inline fun <reified T : Any> NavGraphBuilder.sharedComposable(
    noinline content: @Composable AnimatedContentScope.(NavBackStackEntry) -> Unit,
) {
    composable<T> { entry ->
        val scope = takeUnless { isComingBack() }
        CompositionLocalProvider(LocalSkyScreenScope provides scope) { content(entry) }
    }
}

/**
 * True from the moment a screen shown before is uncovered until it is in place. Asked once, as it is
 * composed again, so a page closed while it still opens lets its pieces fly home.
 */
@Composable
internal fun AnimatedContentScope.isComingBack(): Boolean {
    var shown by rememberSaveable { mutableStateOf(false) }
    var comingBack by remember { mutableStateOf(shown) }
    val inPlace = transition.currentState == EnterExitState.Visible
    LaunchedEffect(inPlace) {
        if (inPlace) {
            shown = true
            comingBack = false
        }
    }
    return comingBack
}
