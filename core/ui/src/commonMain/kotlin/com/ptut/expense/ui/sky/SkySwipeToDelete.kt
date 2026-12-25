package com.ptut.expense.ui.sky

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import com.ptut.expense.design.PtutIcon
import com.ptut.expense.design.Sizes
import com.ptut.expense.design.Spacing
import com.ptut.expense.design.ptut
import com.ptut.expense.design.ptutReduceMotion
import com.ptut.expense.locale.LocalCopy
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * A row that deletes when swiped left past [THRESHOLD] of its width. The red area grows behind it
 * as it is dragged, a haptic marks the line, and a row let go early springs back. [onDelete] says
 * whether the row went: if it did the row stays off to the left while the list removes it; if not
 * (a shared row opens its record instead) it springs back. Either way it moves on at the finger's
 * speed; speed alone never deletes. Screen readers get Delete as an action.
 */
@Composable
fun SkySwipeToDelete(
    onDelete: suspend () -> Boolean,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    if (!enabled) {
        Box(modifier) { content() }
        return
    }
    val label = LocalCopy.current.common.delete
    val still = ptutReduceMotion
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val delete by rememberUpdatedState(onDelete)
    val offset = remember { Animatable(0f) }
    var width by remember { mutableStateOf(0) }
    var past by remember { mutableStateOf(false) }
    val moved by remember { derivedStateOf { offset.value != 0f } }
    val back = if (still) snap<Float>() else spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)
    // Ends a pixel short: the default threshold would hold the delete back for a tail nobody sees.
    val leave = if (still) snap<Float>() else spring(stiffness = Spring.StiffnessMedium, visibilityThreshold = 1f)

    suspend fun settle(velocity: Float) {
        if (past && width > 0) {
            offset.animateTo(-width * 1f, leave, initialVelocity = velocity.coerceAtMost(0f))
            if (!delete()) offset.animateTo(0f, back)
        } else if (offset.value != 0f) {
            offset.animateTo(0f, back, initialVelocity = velocity)
        }
        past = false
    }

    val ground = MaterialTheme.ptut.navBg
    val iconGrow by animateFloatAsState(if (past) 1f else ICON_REST, if (still) snap() else spring(dampingRatio = Spring.DampingRatioMediumBouncy), label = "bin")
    Box(
        modifier
            .onSizeChanged {
                width = it.width
                offset.updateBounds(lowerBound = -it.width * 1f)
            }
            .semantics {
                customActions = listOf(
                    CustomAccessibilityAction(label) {
                        scope.launch { delete() }
                        true
                    },
                )
            },
    ) {
        if (moved) {
            val error = MaterialTheme.colorScheme.error
            val onError = MaterialTheme.colorScheme.onError
            // matchParentSize: a list item has no height bound, so the red area takes the row's own.
            Box(Modifier.matchParentSize()) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .fillMaxHeight()
                        // Read while laying out, so a drag never recomposes the row.
                        .layout { measurable, constraints ->
                            val shown = abs(offset.value).roundToInt()
                            val area = measurable.measure(constraints.copy(minWidth = shown, maxWidth = shown))
                            layout(shown, area.height) { area.place(0, 0) }
                        }
                        .clipToBounds()
                        .background(error),
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = Spacing.sm)) {
                        Icon(
                            PtutIcon.Delete.image,
                            contentDescription = null,
                            tint = onError,
                            modifier = Modifier
                                .size(Sizes.settingsGlyph)
                                .graphicsLayer {
                                    scaleX = iconGrow
                                    scaleY = iconGrow
                                },
                        )
                        Text(label, color = onError, style = MaterialTheme.typography.labelMedium, maxLines = 1, modifier = Modifier.padding(top = Spacing.xxs))
                    }
                }
            }
        }
        Box(
            Modifier
                // Outside the layer that moves: inside it, each move is measured against a row that
                // has moved too, and the row follows at half the finger's speed.
                .pointerInput(Unit) {
                    val speed = VelocityTracker()
                    detectHorizontalDragGestures(
                        onDragStart = { speed.resetTracking() },
                        onDragEnd = {
                            val velocity = speed.calculateVelocity().x
                            scope.launch { settle(velocity) }
                        },
                        // The phone took the finger over, so nobody let go past the line.
                        onDragCancel = {
                            past = false
                            scope.launch { settle(velocity = 0f) }
                        },
                    ) { change, dx ->
                        change.consume()
                        speed.addPointerInputChange(change)
                        val next = (offset.value + dx).coerceIn(-size.width * 1f, 0f)
                        scope.launch { offset.snapTo(next) }
                        val nowPast = abs(next) >= size.width * THRESHOLD
                        if (nowPast != past) {
                            past = nowPast
                            if (nowPast) haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                        }
                    }
                }
                .graphicsLayer { translationX = offset.value }
                // The card behind is see-through, so a row that has moved covers the red with its own ground.
                .drawBehind { if (offset.value != 0f) drawRect(ground) },
        ) { content() }
    }
}

private const val THRESHOLD = 0.4f
private const val ICON_REST = 0.8f
