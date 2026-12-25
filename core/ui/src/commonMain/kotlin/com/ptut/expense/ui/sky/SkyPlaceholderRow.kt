package com.ptut.expense.ui.sky

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.ptut.expense.design.PtutRadii
import com.ptut.expense.design.SkySizes
import com.ptut.expense.design.Spacing
import com.ptut.expense.design.inMillis
import com.ptut.expense.design.ptutMotion
import com.ptut.expense.design.ptutReduceMotion

/**
 * A grey row in a purchase row's shape, held while the real rows are read: circle, name, meta and
 * amount. It breathes softly rather than shimmering, which is calmer and costs less on an old
 * phone; with reduce motion on it holds still. [contentDescription] says what is on its way.
 */
@Composable
fun SkyPlaceholderRow(contentDescription: String?, modifier: Modifier = Modifier, breathing: Boolean = true) {
    val fill = MaterialTheme.colorScheme.surfaceVariant
    val breath = if (breathing) {
        skyPlaceholderBreath()
    } else {
        { 1f }
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = SkySizes.transactionRow)
            .padding(vertical = Spacing.xs)
            .graphicsLayer { alpha = breath() }
            .then(if (contentDescription == null) Modifier else Modifier.semantics(mergeDescendants = true) { this.contentDescription = contentDescription }),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(SkySizes.rowCircle).clip(CircleShape).background(fill))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Box(Modifier.fillMaxWidth(NAME_WIDTH).height(Spacing.s12).clip(PtutRadii.r12).background(fill))
            Box(Modifier.fillMaxWidth(META_WIDTH).height(Spacing.xs).clip(PtutRadii.r12).background(fill))
        }
        Box(Modifier.size(width = SkySizes.rowCircle, height = Spacing.s12).clip(PtutRadii.r12).background(fill))
    }
}

/** A grey block in a chart's or card's place, breathing with the rows. */
@Composable
fun SkyPlaceholderBlock(modifier: Modifier = Modifier) {
    val breath = skyPlaceholderBreath()
    Box(modifier.graphicsLayer { alpha = breath() }.clip(PtutRadii.r16).background(MaterialTheme.colorScheme.surfaceVariant))
}

/** One breath for every placeholder on screen, read in the draw phase so it never recomposes. */
@Composable
private fun skyPlaceholderBreath(): () -> Float {
    if (ptutReduceMotion) return { 1f }
    val breath = MaterialTheme.ptutMotion.placeholderBreath.inMillis
    val pulse = rememberInfiniteTransition(label = "placeholder")
    val alpha by pulse.animateFloat(
        initialValue = 1f,
        targetValue = LOW,
        animationSpec = infiniteRepeatable(tween(breath, easing = LinearEasing), RepeatMode.Reverse),
        label = "breath",
    )
    return { alpha }
}

private const val NAME_WIDTH = 0.6f
private const val META_WIDTH = 0.35f
private const val LOW = 0.45f

/**
 * Placeholder rows over a screen that is still reading, fading out as its content fades in over
 * them (skyArrive), so there is never a blank frame and never a jump. [top] is any block drawn
 * above the rows, such as a chart's place.
 */
@Composable
fun SkyLoadingRows(
    loading: Boolean,
    modifier: Modifier = Modifier,
    rows: Int = LOADING_ROWS,
    top: (@Composable () -> Unit)? = null,
) {
    val motion = MaterialTheme.ptutMotion
    AnimatedVisibility(
        visible = loading,
        enter = EnterTransition.None,
        exit = if (ptutReduceMotion) ExitTransition.None else fadeOut(tween(motion.arrive.inMillis, easing = motion.exit)),
        modifier = modifier,
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.md), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            top?.invoke()
            repeat(rows) { SkyPlaceholderRow(contentDescription = null) }
        }
    }
}

private const val LOADING_ROWS = 6
