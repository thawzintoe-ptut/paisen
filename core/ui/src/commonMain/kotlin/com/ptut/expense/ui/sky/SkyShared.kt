package com.ptut.expense.ui.sky

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import com.ptut.expense.design.inMillis
import com.ptut.expense.design.ptutMotion
import com.ptut.expense.design.ptutReduceMotion

/** The nav host's shared-transition layout; null outside it (screen tests, previews). */
val LocalSkySharedScope = staticCompositionLocalOf<SharedTransitionScope?> { null }

/** The destination's own enter and exit, which a shared piece rides on. */
val LocalSkyScreenScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

/** What a row's pieces are keyed by, so a row and the screen it opens find each other. */
data class SkySharedKey(val id: String, val part: Part) {
    enum class Part { Circle, Amount, Name }
}

/**
 * A piece that travels between screens: a row's circle grows into the record's, and back. It
 * moves in step with the push and does nothing outside the nav host or with reduce motion on.
 */
@Composable
fun Modifier.skyShared(key: SkySharedKey?): Modifier {
    if (key == null || ptutReduceMotion) return this
    val shared = LocalSkySharedScope.current ?: return this
    val screen = LocalSkyScreenScope.current ?: return this
    val motion = MaterialTheme.ptutMotion
    val millis = motion.push.inMillis
    val move = BoundsTransform { _, _ -> tween(millis, easing = motion.standard) }
    return with(shared) {
        this@skyShared.sharedBounds(
            sharedContentState = rememberSharedContentState(key),
            animatedVisibilityScope = screen,
            enter = fadeIn(tween(millis, easing = motion.standard)),
            exit = fadeOut(tween(millis, easing = motion.standard)),
            boundsTransform = move,
        )
    }
}
