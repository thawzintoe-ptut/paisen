package com.ptut.expense.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import com.ptut.expense.design.BinDraw
import com.ptut.expense.design.CheckDraw
import com.ptut.expense.design.GlassSurface
import com.ptut.expense.design.LocalShellBackdrop
import com.ptut.expense.design.PtutIcon
import com.ptut.expense.design.PtutRadii
import com.ptut.expense.design.Sizes
import com.ptut.expense.design.Spacing
import com.ptut.expense.design.inMillis
import com.ptut.expense.design.orStill
import com.ptut.expense.design.ptut
import com.ptut.expense.design.ptutMotion
import com.ptut.expense.design.ptutReduceMotion
import com.ptut.expense.ui.sky.SkyTextAction
import kotlinx.coroutines.launch

/**
 * Renders the one toast the app has at a time. It takes the message rather than the channel, so
 * the timing lives in a state holder that outlives this composition and can be tested without one.
 */
@Composable
fun ToastHost(
    message: ToastMessage?,
    onAction: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    // The words have to outlive the message for as long as the exit runs, or the toast empties
    // itself before it has finished leaving.
    var lastShown by remember { mutableStateOf<ToastMessage?>(null) }
    LaunchedEffect(message) { if (message != null) lastShown = message }

    val motion = MaterialTheme.ptutMotion
    val rise = motion.toastRise.orStill()
    val leave = motion.scrim.orStill()

    val milestone = message?.tone == ToastTone.Milestone && !ptutReduceMotion
    AnimatedVisibility(
        visible = message != null,
        // The toast takes the emphasized curve page 01 assigns it, and leaves on the exit one:
        // "nothing should linger once the user has decided it is done". It rises a short way and
        // grows a touch rather than travelling its whole height, and sinks the same way as it goes.
        // A milestone rises on a spring with a little overshoot; an everyday save stays calm.
        enter = if (milestone) {
            fadeIn(tween(rise, easing = motion.emphasized)) +
                slideInVertically(spring(dampingRatio = MILESTONE_BOUNCE, stiffness = MILESTONE_STIFFNESS)) { height -> (height * TOAST_TRAVEL).toInt() } +
                scaleIn(spring(dampingRatio = MILESTONE_BOUNCE, stiffness = MILESTONE_STIFFNESS), initialScale = MILESTONE_GROW)
        } else {
            fadeIn(tween(rise, easing = motion.emphasized)) +
                slideInVertically(tween(rise, easing = motion.emphasized)) { height -> (height * TOAST_TRAVEL).toInt() } +
                scaleIn(tween(rise, easing = motion.emphasized), initialScale = TOAST_GROW)
        },
        exit = fadeOut(tween(leave, easing = motion.exit)) +
            slideOutVertically(tween(leave, easing = motion.exit)) { height -> (height * TOAST_TRAVEL).toInt() } +
            scaleOut(tween(leave, easing = motion.exit), targetScale = TOAST_GROW),
        modifier = modifier,
    ) {
        val tone = lastShown?.tone ?: ToastTone.Success
        val container = when (tone) {
            ToastTone.Success, ToastTone.Deleted, ToastTone.Milestone -> MaterialTheme.ptut.toastBg
            ToastTone.Error -> MaterialTheme.colorScheme.errorContainer
        }
        val content = when (tone) {
            ToastTone.Success, ToastTone.Deleted, ToastTone.Milestone -> MaterialTheme.ptut.toastOn
            ToastTone.Error -> MaterialTheme.colorScheme.onErrorContainer
        }
        val action = lastShown?.action

        // #216: Polite, so TalkBack and VoiceOver read the line and its Undo when it rises.
        Surface(
            shape = PtutRadii.r22,
            color = Color.Transparent,
            contentColor = content,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        ) {
            // iOS glass over the page. An error stays solid, so a refusal is never read through glass.
            GlassSurface(
                backdrop = LocalShellBackdrop.current.takeIf { tone != ToastTone.Error },
                shape = PtutRadii.r22,
                fill = container,
                tint = TOAST_GLASS_TINT,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = Spacing.sm, vertical = Spacing.s12),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    when (tone) {
                        // Page 05: the check "draws in the toast as it rises. Plays once and holds."
                        // Keyed on the message so a second save redraws it rather than showing a
                        // finished check for something that has only just happened.
                        ToastTone.Success -> key(lastShown) {
                            CheckDraw(size = Sizes.toastIcon, color = MaterialTheme.ptut.toastCheck)
                        }

                        ToastTone.Milestone -> key(lastShown) { MilestoneMark(size = Sizes.toastIcon) }

                        ToastTone.Deleted -> key(lastShown) {
                            BinDraw(size = Sizes.toastIcon, color = MaterialTheme.ptut.toastOn)
                        }

                        ToastTone.Error -> Icon(
                            imageVector = PtutIcon.Error.image,
                            contentDescription = null,
                            modifier = Modifier.size(Sizes.toastIcon),
                        )
                    }

                    // weight, not wrap: the draining bar below fills this column's width, and without
                    // a weight that fill claimed the whole row — which pushed the Undo button off the
                    // edge and left it wrapping its own label one letter per line.
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = lastShown?.text.orEmpty(),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }

                    // FR-21's undo. Drawn from [lastShown] like the words, so it does not vanish
                    // half-way through the exit and leave the pill visibly re-laying itself out.
                    action?.let { SkyTextAction(label = it.label, onClick = onAction, enabled = true, ink = content) }
                }
            }
        }
    }
}

/**
 * How much of the toast's own colour lies over the glass. The toast carries text, which needs 4.5:1:
 * at 0.75 white text keeps 4.86:1 over a white chip in night mode, and 7.26:1 in day mode.
 */
private const val TOAST_GLASS_TINT = 0.75f

/** How far the toast rises into place, as a share of its own height: enough to read as arriving. */
private const val TOAST_TRAVEL = 0.6f

/** The size it grows from, and shrinks back to as it leaves. */
private const val TOAST_GROW = 0.92f

/**
 * A milestone's mark: an accent disc springs open, the tick draws on it, and one ring spreads out
 * and fades. With reduce motion on the disc and tick are simply there and no ring is drawn.
 */
@Composable
private fun MilestoneMark(size: Dp) {
    val motion = MaterialTheme.ptutMotion
    val still = ptutReduceMotion
    val disc = remember { Animatable(if (still) 1f else 0f) }
    val ring = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(Unit) {
        launch { disc.animateTo(1f, spring(dampingRatio = MILESTONE_BOUNCE, stiffness = MILESTONE_STIFFNESS)) }
        launch { ring.animateTo(1f, tween(motion.navIndicator.inMillis * 2, easing = motion.standard)) }
    }
    val accent = MaterialTheme.ptut.accent
    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(size)) {
        Canvas(Modifier.matchParentSize()) {
            val radius = this.size.minDimension / 2
            if (!still) {
                drawCircle(
                    color = accent.copy(alpha = RING_ALPHA * (1f - ring.value)),
                    radius = radius * (1f + RING_GROW * ring.value),
                    style = Stroke(width = radius * RING_WIDTH),
                )
            }
            drawCircle(color = accent, radius = radius * disc.value)
        }
        CheckDraw(size = size * CHECK_ON_DISC, color = MaterialTheme.ptut.accentOn)
    }
}

private const val MILESTONE_BOUNCE = 0.6f
private const val MILESTONE_STIFFNESS = 500f
private const val MILESTONE_GROW = 0.85f
private const val RING_ALPHA = 0.5f
private const val RING_GROW = 0.9f
private const val RING_WIDTH = 0.18f
private const val CHECK_ON_DISC = 0.7f
