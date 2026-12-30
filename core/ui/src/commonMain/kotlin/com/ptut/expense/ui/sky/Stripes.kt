package com.ptut.expense.ui.sky

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/** Whole pixels, so every stripe is equally sharp, and never thinner than 1dp. */
private fun Density.stripePx(size: Dp): Float = floor(size.toPx()).coerceAtLeast(ceil(density))

private fun stripeCount(width: Float, stripe: Float, gap: Float): Int = ((width + gap) / (stripe + gap)).toInt().coerceAtLeast(1)

/** A share between none and all always shows both sides: 1% has a stripe, 99% still lacks one. */
private fun filledStripes(share: Float, count: Int): Int = when {
    share <= 0f -> 0
    share >= 1f -> count
    else -> (share * count).roundToInt().coerceIn(1, maxOf(1, count - 1))
}

/**
 * Fills the box with upright, square-ended stripes, as many whole ones as fit. The first [share] of
 * them take [color] and the others [rest].
 */
fun DrawScope.drawStripes(stripe: Dp, gap: Dp, color: Color, rest: Color = color, share: Float = 1f) {
    val wide = stripePx(stripe)
    val step = wide + stripePx(gap)
    val count = stripeCount(size.width, wide, step - wide)
    val filled = filledStripes(share, count)
    val start = floor((size.width - (count * step - (step - wide))) / 2).coerceAtLeast(0f)
    repeat(count) { index ->
        drawRect(if (index < filled) color else rest, topLeft = Offset(start + index * step, 0f), size = Size(wide, size.height))
    }
}
