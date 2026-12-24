package com.ptut.expense.ui.sky

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import com.ptut.expense.design.InsetPill
import com.ptut.expense.design.PRESS_SCALE_COMPACT
import com.ptut.expense.design.PtutIcon
import com.ptut.expense.design.PtutRadii
import com.ptut.expense.design.Sizes
import com.ptut.expense.design.SkySizes
import com.ptut.expense.design.Spacing
import com.ptut.expense.design.ptut
import com.ptut.expense.design.raised
import com.ptut.expense.design.tappable

/** Ink fills the one commitment on a screen, white is every other button, and red means delete and nothing else. */
enum class SkyButtonKind { Ink, Second, DangerSecond, Danger }

/** The pill, drawn as its label is written. [small] is the one inside a card. */
@Composable
fun SkyButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: SkyButtonKind = SkyButtonKind.Ink,
    enabled: Boolean = true,
    small: Boolean = false,
    icon: PtutIcon? = null,
) {
    val colors = skyButtonColors(kind, enabled)
    val shape = if (small) SmallPill else CircleShape
    // An inert button lies flat: with no shadow it does not look ready to press.
    val ground = if (enabled) Modifier.raised(shape, colors.fill) else Modifier.background(colors.fill, shape)
    Row(
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .heightIn(min = if (small) Sizes.minTouchTarget else SkySizes.button)
            .semantics { contentDescription = label }
            .tappable(shape, Role.Button, enabled, pressScale = PRESS_SCALE_COMPACT, ground = ground, onClick = onClick)
            .padding(horizontal = if (small) Spacing.sm else SkySizes.buttonSide),
    ) {
        icon?.let { Icon(it.image, contentDescription = null, tint = colors.ink, modifier = Modifier.size(SkySizes.buttonGlyph)) }
        Text(
            text = label,
            style = if (small) MaterialTheme.typography.labelLarge else MaterialTheme.typography.titleMedium,
            color = colors.ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.clearAndSetSemantics {},
        )
    }
}

/**
 * A page's two answers side by side, the [main] one wider. When a longer language or larger text
 * would cut either label they stand one under the other, the main one on top.
 */
@Composable
fun SkyButtonPair(second: @Composable () -> Unit, main: @Composable () -> Unit, modifier: Modifier = Modifier) {
    Layout(
        content = {
            Box(propagateMinConstraints = true) { second() }
            Box(propagateMinConstraints = true) { main() }
        },
        modifier = modifier.fillMaxWidth(),
    ) { (left, right), constraints ->
        val gap = Spacing.s10.roundToPx()
        val room = constraints.maxWidth - gap
        val least = left.maxIntrinsicWidth(Constraints.Infinity)
        val most = room - right.maxIntrinsicWidth(Constraints.Infinity)
        if (least <= most) {
            val narrow = (room * PAIR_SECOND_SHARE).toInt().coerceIn(least, most)
            val wide = room - narrow
            val a = left.measure(Constraints.fixedWidth(narrow))
            val b = right.measure(Constraints.fixedWidth(wide))
            layout(constraints.maxWidth, maxOf(a.height, b.height)) {
                a.placeRelative(0, 0)
                b.placeRelative(narrow + gap, 0)
            }
        } else {
            val a = left.measure(Constraints.fixedWidth(constraints.maxWidth))
            val b = right.measure(Constraints.fixedWidth(constraints.maxWidth))
            layout(constraints.maxWidth, a.height + gap + b.height) {
                b.placeRelative(0, 0)
                a.placeRelative(0, b.height + gap)
            }
        }
    }
}

/** 1 to 1.5. */
private const val PAIR_SECOND_SHARE = 0.4f

/** 44 painted in the 48 a finger needs. */
private val SmallPill = InsetPill(side = Spacing.none, end = (Sizes.minTouchTarget - SkySizes.buttonSmall) / 2)

/**
 * The top bar's word action, "Save". Inert and grey until the screen holds a change to keep. [ink]
 * is for a surface with its own colours, such as the toast's Undo (#179).
 */
@Composable
fun SkyTextAction(
    label: String,
    onClick: () -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    ink: Color = MaterialTheme.colorScheme.onSurface,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .sizeIn(minWidth = Sizes.minTouchTarget, minHeight = Sizes.minTouchTarget)
            .tappable(PtutRadii.r12, Role.Button, enabled, onClick = onClick)
            .padding(horizontal = Spacing.xs),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            color = if (enabled) ink else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private class SkyButtonColors(val fill: Color, val ink: Color)

@Composable
private fun skyButtonColors(kind: SkyButtonKind, enabled: Boolean): SkyButtonColors {
    val scheme = MaterialTheme.colorScheme
    val ptut = MaterialTheme.ptut
    return when {
        !enabled -> SkyButtonColors(scheme.surfaceContainerHigh, scheme.onSurfaceVariant)
        kind == SkyButtonKind.Ink -> SkyButtonColors(scheme.primary, scheme.onPrimary)
        kind == SkyButtonKind.Second -> SkyButtonColors(ptut.raised, scheme.onSurface)
        kind == SkyButtonKind.DangerSecond -> SkyButtonColors(ptut.raised, ptut.warn)
        else -> SkyButtonColors(ptut.warn, ptut.warnOn)
    }
}
