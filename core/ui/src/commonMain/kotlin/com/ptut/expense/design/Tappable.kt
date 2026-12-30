package com.ptut.expense.design

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

/**
 * A tap target whose ripple takes the shape it is drawn in.
 *
 * `Modifier.clickable` draws its indication in the node's own rectangle. On a rounded control that
 * clips nothing, that is a rectangle with the control's corners hanging out of it — the ripple
 * says the target is square when it is not. Clipping first is the whole fix, and the ordering is
 * the part that is easy to get wrong: a `clip` *after* the `clickable` clips the content and
 * leaves the indication exactly where it was.
 *
 * Two more states every target needs (UX pass, Nov 2026):
 * - **Focus.** A keyboard, D-pad or switch user sees a 2dp ring in the theme's ink, 2dp outside the
 *   shape so it shows on an ink fill too (WCAG 2.4.7). Touch never focuses a clickable, so a finger
 *   never sees it.
 * - **Press.** [pressScale] below 1 lets a compact control give under the finger, on top of the
 *   ripple. Rows keep 1: a whole row shrinking reads as a glitch. Off under reduce motion.
 */
fun Modifier.tappable(
    shape: Shape,
    role: Role? = null,
    enabled: Boolean = true,
    pressScale: Float = 1f,
    /** Painted under the control and pressed with it, outside the clip: a shadow, or a whole [glassCard]. */
    ground: Modifier = Modifier,
    onClick: () -> Unit,
): Modifier = composed {
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val scale = rememberPressScale(pressed = pressed && enabled, pressScale = pressScale)
    var focused by remember { mutableStateOf(false) }
    val ring = MaterialTheme.colorScheme.primary

    graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
    }
        .then(ground)
        // Drawn before the clip, so the ring can sit outside the shape.
        .focusRing(shape, ring) { focused }
        .onFocusChanged { focused = it.isFocused }
        .clip(shape)
        .clickable(
            interactionSource = interactions,
            indication = LocalIndication.current,
            enabled = enabled,
            role = role,
            onClick = onClick,
        )
}

/**
 * [tappable] for a wide target that answers in one part of itself, as a title with a pill at its end does.
 * [content] puts `press`, the ripple and the focus ring in [shape], on that part.
 */
@Composable
fun TappableArea(shape: Shape, role: Role, onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable (press: Modifier) -> Unit) {
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.clickable(interactionSource = interactions, indication = null, role = role, onClick = onClick),
    ) {
        content(Modifier.focusRing(shape, MaterialTheme.colorScheme.primary) { focused }.clip(shape).indication(interactions, LocalIndication.current))
    }
}

private fun Modifier.focusRing(shape: Shape, ring: Color, focused: () -> Boolean) = drawWithContent {
    drawContent()
    if (focused()) {
        val width = FOCUS_RING_WIDTH.toPx()
        val grow = FOCUS_RING_GAP.toPx() + width / 2
        val outline = shape.createOutline(Size(size.width + grow * 2, size.height + grow * 2), layoutDirection, this)
        translate(-grow, -grow) { drawOutline(outline, ring, style = Stroke(width)) }
    }
}

/** How far a compact control gives under a finger: 0.96, inside the 0.95–1.05 press range. */
const val PRESS_SCALE_COMPACT = 0.96f

private val FOCUS_RING_WIDTH = 2.dp
private val FOCUS_RING_GAP = 2.dp

/**
 * The press every control shares (page 03): down in `keyDown` on the standard curve, and back on a
 * soft spring that gives just past full size. A tap shorter than the press still shows all of it
 * before springing back, so a quick tap never reads as a twitch. Still under reduce motion.
 */
@Composable
fun rememberPressScale(pressed: Boolean, pressScale: Float): Animatable<Float, AnimationVector1D> {
    val scale = remember { Animatable(1f) }
    val still = ptutReduceMotion || pressScale == 1f
    val down = MaterialTheme.ptutMotion.keyDown.inMillis
    val easing = MaterialTheme.ptutMotion.standard
    LaunchedEffect(pressed, still, pressScale) {
        when {
            still -> scale.snapTo(1f)

            pressed -> scale.animateTo(pressScale, tween(down, easing = easing))

            else -> {
                // Lifted mid-press: finish the way down first, in the time it had left.
                if (scale.targetValue == pressScale && scale.value > pressScale) {
                    val left = (down * ((scale.value - pressScale) / (1f - pressScale))).toInt()
                    scale.animateTo(pressScale, tween(left, easing = easing))
                }
                scale.animateTo(1f, spring(dampingRatio = RELEASE_DAMPING, stiffness = RELEASE_STIFFNESS))
            }
        }
    }
    return scale
}

/** The release's give: 0.55 carries a 0.96 press about half a percent past full size, then settles. */
private const val RELEASE_DAMPING = 0.55f
private const val RELEASE_STIFFNESS = 500f
