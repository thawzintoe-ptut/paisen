package com.ptut.expense.design

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.shadow.DropShadowPainter
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.platform.LocalGraphicsContext
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/** What a card is filled with. [Waiting] is the one thing waiting for the reader; [Warning] a stopped import or an error; [Check] a row to look over. */
enum class CardFill { Clear, Waiting, Warning, Check }

/** What stands on a card: its words and icons, its quiet lines, and the ground of a meter, a dot or a round icon. */
@Immutable
data class CardInk(val ink: Color, val quiet: Color, val inner: Color)

fun CardFill.ink(colors: PtutColors, scheme: ColorScheme): CardInk = when (this) {
    CardFill.Waiting -> CardInk(colors.onWait, colors.onWaitQuiet, colors.waitInner)
    CardFill.Check -> CardInk(colors.onAttention, colors.onAttention, colors.barTrack)
    CardFill.Clear, CardFill.Warning -> CardInk(scheme.onSurface, scheme.onSurfaceVariant, colors.barTrack)
}

/**
 * A card (FR-4): a see-through fill, light on its rim and a soft shadow, with no live blur. It only
 * paints, so put it before [tappable]; a card whose rows reach its edge also clips.
 */
@Composable
fun Modifier.glassCard(shape: Shape = PtutRadii.card, fill: CardFill = CardFill.Clear): Modifier {
    val colors = MaterialTheme.ptut
    val shadow = rememberSoftShadow(shape, SkySizes.cardShadow, SkySizes.cardShadowDrop)
    val stops = when (fill) {
        CardFill.Clear -> listOf(colors.cardTop, colors.cardBottom)
        CardFill.Waiting -> listOf(colors.waitTop, colors.waitBottom)
        CardFill.Warning -> listOf(colors.warnBg, colors.warnBg)
        CardFill.Check -> listOf(colors.attention, colors.attention)
    }
    return drawWithCache {
        val outline = shape.createOutline(size, layoutDirection, this)
        val edge = Path().apply { addOutline(outline) }
        val brush = Brush.verticalGradient(stops)
        val rim = SkySizes.cardRim.toPx()
        val inside = shape.createOutline(Size(size.width - rim, size.height - rim), layoutDirection, this)
        onDrawBehind {
            // Outside the edge only: under a see-through fill a shadow would show as dirt.
            clipPath(edge, ClipOp.Difference) { with(shadow) { draw(size) } }
            drawOutline(outline, brush)
            // Light catches frosted glass; the solid navy card has none.
            if (fill != CardFill.Waiting) translate(rim / 2, rim / 2) { drawOutline(inside, colors.cardRim, style = Stroke(rim)) }
        }
    }
}

/** Which piece of a tall card a list item draws. [Whole] is a card of one item. */
enum class CardPart {
    Top,
    Middle,
    Foot,
    Whole,
    ;

    internal val opens get() = this == Top || this == Whole
    internal val closes get() = this == Foot || this == Whole

    companion object {
        fun of(first: Boolean, last: Boolean): CardPart = when {
            first && last -> Whole
            first -> Top
            last -> Foot
            else -> Middle
        }
    }
}

/** One [glassCard] drawn by many list items, so a day of purchases stays a lazy list. */
@Composable
fun Modifier.glassCardPart(part: CardPart): Modifier {
    val colors = MaterialTheme.ptut
    val shadow = rememberSoftShadow(PtutRadii.card, SkySizes.cardShadow, SkySizes.cardShadowDrop)
    val stops = listOf(if (part.opens) colors.cardTop else colors.cardBottom, colors.cardBottom)
    return drawWithCache {
        val rim = SkySizes.cardRim.toPx()
        val corner = SkySizes.cardCorner.toPx()
        // Each open side runs past the item and is cut off there, so the pieces meet with no seam.
        val top = if (part.opens) 0f else -corner * 2
        val bottom = if (part.closes) size.height else size.height + corner * 2
        val whole = Size(size.width, bottom - top)
        val edge = Path().apply { addOutline(PtutRadii.card.createOutline(whole, layoutDirection, this@drawWithCache)) }
        edge.translate(Offset(0f, top))
        val brush = Brush.verticalGradient(stops, startY = 0f, endY = size.height)
        onDrawBehind {
            // Every piece draws its own stretch of the shadow; only the foot's falls below the item.
            clipRect(left = -corner * 2, top = 0f, right = size.width + corner * 2, bottom = if (part.closes) size.height + corner * 2 else size.height) {
                clipPath(edge, ClipOp.Difference) { translate(top = top) { with(shadow) { draw(whole) } } }
            }
            clipRect {
                drawPath(edge, brush)
                drawRoundRect(
                    color = colors.cardRim,
                    topLeft = Offset(rim / 2, top + rim / 2),
                    size = Size(whole.width - rim, whole.height - rim),
                    cornerRadius = CornerRadius(corner - rim / 2),
                    style = Stroke(rim),
                )
            }
        }
    }
}

/** A solid control that floats a little: a white or an ink button, a chip, Add. */
@Composable
fun Modifier.raised(shape: Shape = CircleShape, fill: Color = MaterialTheme.ptut.raised): Modifier {
    val shadow = rememberSoftShadow(shape, SkySizes.controlShadow, SkySizes.controlShadowDrop)
    return drawWithCache {
        val outline = shape.createOutline(size, layoutDirection, this)
        onDrawBehind {
            with(shadow) { draw(size) }
            drawOutline(outline, fill)
        }
    }
}

/** A pill drawn smaller than its node, so a 42 circle or a 40 chip still takes a finger's 48. */
data class InsetPill(val side: Dp, val end: Dp = side) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline = with(density) {
        val pill = Rect(side.toPx(), end.toPx(), size.width - side.toPx(), size.height - end.toPx())
        Outline.Rounded(RoundRect(pill, CornerRadius(pill.minDimension / 2)))
    }
}

@Composable
private fun rememberSoftShadow(shape: Shape, blur: Dp, drop: Dp): DropShadowPainter {
    val context = LocalGraphicsContext.current.shadowContext
    val color = MaterialTheme.ptut.pillShadow
    return remember(context, shape, color, blur, drop) {
        context.createDropShadowPainter(shape, Shadow(radius = blur, color = color, offset = DpOffset(0.dp, drop), alpha = SHADOW_ALPHA))
    }
}

/** A card lifts less than the bar: under half of the bar's own shadow. */
private const val SHADOW_ALPHA = 0.45f
