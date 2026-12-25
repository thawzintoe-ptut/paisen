package com.ptut.expense.ui.sky

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import com.ptut.expense.design.PtutIcon
import com.ptut.expense.design.PtutRadii
import com.ptut.expense.design.Sizes
import com.ptut.expense.design.SkySizes
import com.ptut.expense.design.Spacing
import com.ptut.expense.design.orStill
import com.ptut.expense.design.ptut
import com.ptut.expense.design.ptutMotion
import com.ptut.expense.design.raised
import com.ptut.expense.locale.LocalCopy

/**
 * A category chip (p10, p13): white, and navy with white words when chosen, with [icon] before the
 * name when given. The pill is painted at [height] inside a 48 tap area, so a wrapped row needs no gap of its own.
 */
@Composable
fun SkyChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = SkySizes.chip,
    icon: ImageVector? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val ink = if (selected) scheme.onPrimary else scheme.onSurface
    SkyChipTarget(selected = selected, onClick = onClick, modifier = modifier) { press ->
        Row(
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .heightIn(min = height)
                .chipGround(selected)
                .clip(CircleShape)
                .then(press)
                .padding(horizontal = Spacing.s14),
        ) {
            icon?.let { Icon(imageVector = it, contentDescription = null, tint = ink, modifier = Modifier.size(SkySizes.chipGlyph)) }
            Text(text = label, style = MaterialTheme.typography.labelLarge, color = ink, maxLines = 1)
        }
    }
}

/** A chip's ground: raised and white, and navy once it is chosen. */
@Composable
private fun Modifier.chipGround(selected: Boolean): Modifier {
    val fill = MaterialTheme.colorScheme.primary
    val chosen by animateFloatAsState(if (selected) 1f else 0f, chipFade(), label = "sky chip chosen")
    return raised().drawBehind { drawRoundRect(fill, cornerRadius = CornerRadius(size.height / 2), alpha = chosen) }
}

/**
 * One of a few tabs, drawn as a chip: Expense and Income, Reports' periods, a group's three. A screen
 * reader hears [spoken] in place of the word when it is given. [wide] fills the place it is given, and [end] follows the word.
 */
@Composable
fun SkyTab(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    spoken: String? = null,
    wide: Boolean = false,
    end: @Composable () -> Unit = {},
) {
    SkyChipTarget(selected = selected, onClick = onClick, modifier = modifier.semantics { spoken?.let { contentDescription = it } }, role = Role.Tab) { press ->
        Row(
            horizontalArrangement = Arrangement.spacedBy(Spacing.s6, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .then(if (wide) Modifier.fillMaxWidth() else Modifier.widthIn(min = Sizes.minTouchTarget))
                .heightIn(min = SkySizes.tabChip)
                .chipGround(selected)
                .clip(CircleShape)
                .then(press)
                .padding(horizontal = if (wide) Spacing.xxs else Spacing.s14),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                modifier = if (spoken == null) Modifier else Modifier.clearAndSetSemantics {},
            )
            end()
        }
    }
}

/**
 * A sub-category chip in the box under the categories (p18): white, navy when chosen. The chosen
 * chip also draws a tick, so it does not rest on colour alone.
 */
@Composable
fun SkySubChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    /** The tap takes the chip away, so a cross after the name stands in for the tick. */
    removes: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    val fill by animateColorAsState(
        targetValue = if (selected) scheme.primary else MaterialTheme.ptut.raised,
        animationSpec = chipFade(),
        label = "sky sub-chip fill",
    )
    val ink = if (selected) scheme.onPrimary else scheme.onSurface
    SkyChipTarget(selected = selected, onClick = onClick, modifier = modifier) { press ->
        Row(
            horizontalArrangement = Arrangement.spacedBy(Spacing.xxs),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .heightIn(min = SkySizes.subChip)
                .clip(CircleShape)
                .then(press)
                .background(fill)
                .padding(horizontal = Spacing.s13),
        ) {
            if (selected && !removes) {
                Icon(
                    imageVector = PtutIcon.Check.image,
                    contentDescription = null,
                    tint = ink,
                    modifier = Modifier.size(SkySizes.subChipTick),
                )
            }
            Text(text = label, style = MaterialTheme.typography.labelLarge, color = ink, maxLines = 1)
            if (removes) Icon(PtutIcon.Close.image, contentDescription = null, tint = ink, modifier = Modifier.size(SkySizes.subChipTick))
        }
    }
}

/**
 * The box under the category chips (p18): its label, then one [SkySubChip] per option. A
 * screen draws it only once a parent with sub-categories is chosen, so the common path is unchanged.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> SkySubChipBox(
    options: List<T>,
    name: (T) -> String,
    selected: T?,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    label: String = LocalCopy.current.common.subCategory,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(PtutRadii.r16)
            .background(MaterialTheme.colorScheme.surface)
            // The page is nearly the box's own grey, so an edge says where the box ends.
            .border(SkySizes.hairline, MaterialTheme.colorScheme.outlineVariant, PtutRadii.r16)
            .padding(horizontal = Spacing.s12, vertical = Spacing.xs),
    ) {
        Text(text = label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(
            modifier = Modifier.selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            options.forEach { option ->
                SkySubChip(label = name(option), selected = option == selected, onClick = { onSelect(option) })
            }
        }
    }
}

/**
 * The 48 tall tap area around a painted pill. The ripple is handed to the pill through [content]'s
 * modifier, so it takes the pill's shape rather than the taller tap area's.
 */
@Composable
internal fun SkyChipTarget(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
    role: Role = Role.RadioButton,
    content: @Composable (press: Modifier) -> Unit,
) {
    val interactions = remember { MutableInteractionSource() }
    val ripple = LocalIndication.current
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .heightIn(min = Sizes.minTouchTarget)
            .selectable(
                selected = selected,
                interactionSource = interactions,
                indication = null,
                role = role,
                onClick = onClick,
            ),
    ) {
        content(Modifier.indication(interactions, ripple))
    }
}

@Composable
internal fun <T> chipFade() = tween<T>(
    durationMillis = MaterialTheme.ptutMotion.chip.orStill(),
    easing = MaterialTheme.ptutMotion.standard,
)
