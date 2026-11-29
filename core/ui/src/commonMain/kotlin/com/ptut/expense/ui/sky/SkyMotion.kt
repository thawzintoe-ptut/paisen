package com.ptut.expense.ui.sky

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import com.ptut.expense.design.SkySizes
import com.ptut.expense.design.Spacing
import com.ptut.expense.design.inMillis
import com.ptut.expense.design.ptutMotion
import com.ptut.expense.design.ptutReduceMotion
import kotlin.math.ceil

/**
 * #200: a figure or a line that changes slides up into place and fades, so the eye sees that it
 * changed. With reduce motion on it simply shows the new value (the motion page's rule).
 */
@Composable
fun <T> SkyChange(target: T, modifier: Modifier = Modifier, content: @Composable (T) -> Unit) {
    val still = ptutReduceMotion
    val duration = MaterialTheme.ptutMotion.toastRise.inMillis
    AnimatedContent(
        targetState = target,
        modifier = modifier,
        transitionSpec = {
            if (still) {
                ContentTransform(EnterTransition.None, ExitTransition.None)
            } else {
                (slideInVertically(tween(durationMillis = duration)) { it / 2 } + fadeIn(tween(durationMillis = duration)))
                    .togetherWith(slideOutVertically(tween(durationMillis = duration)) { -it / 2 } + fadeOut(tween(durationMillis = duration)))
            }
        },
        label = "sky-change",
    ) { content(it) }
}

/**
 * #200: a list row that fades in, fades out and slides to its new place, or just appears. The slide
 * is a spring, so a list that changes again mid-slide (typing in search) carries on without a jerk.
 */
@Composable
fun LazyItemScope.skyItem(): Modifier {
    if (ptutReduceMotion) return Modifier
    val motion = MaterialTheme.ptutMotion
    val duration = motion.chip.inMillis
    return Modifier.animateItem(
        fadeInSpec = tween(durationMillis = duration, easing = motion.emphasized),
        placementSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow,
            visibilityThreshold = IntOffset.VisibilityThreshold,
        ),
        fadeOutSpec = tween(durationMillis = duration, easing = motion.exit),
    )
}

/**
 * Content that fades and lifts in once [ready], so a screen does not pop from blank to full. It
 * moves only when the screen first showed while loading: coming back to loaded data stays still.
 */
@Composable
fun Modifier.skyArrive(ready: Boolean): Modifier {
    val motion = MaterialTheme.ptutMotion
    val waited = remember { !ready } && !ptutReduceMotion
    val shown = remember { Animatable(if (waited) 0f else 1f) }
    val lift = with(LocalDensity.current) { Spacing.sm.toPx() }
    LaunchedEffect(ready) {
        if (ready) shown.animateTo(1f, tween(motion.arrive.inMillis, easing = motion.emphasized))
    }
    return graphicsLayer {
        alpha = shown.value
        translationY = lift * (1f - shown.value)
    }
}

/**
 * #200: something is on its way (sign-in, join, a link). Always beside words that say what, so
 * with reduce motion on, where the ring is not drawn, nothing is lost.
 */
@Composable
fun SkyProgress(modifier: Modifier = Modifier) {
    if (ptutReduceMotion) return
    CircularProgressIndicator(
        modifier = modifier.size(SkySizes.progress),
        strokeWidth = SkySizes.progressStroke,
        color = MaterialTheme.colorScheme.primary,
    )
}

/**
 * A glyph that turns while [turning] (a sync, a refresh) and, once the work ends, finishes its turn
 * upright instead of stopping at an angle. With reduce motion on it stays still.
 */
@Composable
fun SkyTurningIcon(icon: ImageVector, turning: Boolean, tint: Color, modifier: Modifier = Modifier) {
    val still = ptutReduceMotion
    val angle = remember { Animatable(0f) }
    val motion = MaterialTheme.ptutMotion
    LaunchedEffect(turning, still) {
        if (still) {
            angle.snapTo(0f)
            return@LaunchedEffect
        }
        if (turning) {
            while (true) {
                angle.animateTo(angle.value + FULL_TURN, tween(TURN_MILLIS, easing = LinearEasing))
            }
        } else {
            val upright = ceil(angle.value / FULL_TURN) * FULL_TURN
            angle.animateTo(upright, tween(motion.chip.inMillis, easing = motion.standard))
            angle.snapTo(0f)
        }
    }
    Icon(icon, contentDescription = null, tint = tint, modifier = modifier.graphicsLayer { rotationZ = angle.value })
}

private const val FULL_TURN = 360f
private const val TURN_MILLIS = 900
