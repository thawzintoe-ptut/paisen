package com.ptut.expense.ui.sky

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import com.ptut.expense.design.CardFill
import com.ptut.expense.design.CardPart
import com.ptut.expense.design.PtutIcon
import com.ptut.expense.design.PtutRadii
import com.ptut.expense.design.Sizes
import com.ptut.expense.design.SkySizes
import com.ptut.expense.design.Spacing
import com.ptut.expense.design.TappableArea
import com.ptut.expense.design.glassCard
import com.ptut.expense.design.glassCardPart
import com.ptut.expense.design.ink
import com.ptut.expense.design.ptut
import com.ptut.expense.design.ptutType
import com.ptut.expense.design.tappable
import com.ptut.expense.locale.LocalCopy

/**
 * Settings' card (p21), a hairline between its rows, 16 in from each side. On a sheet, pass a flat
 * [color] so the card still shows.
 */
@Composable
fun SkyGroupedCard(
    rows: List<@Composable () -> Unit>,
    modifier: Modifier = Modifier,
    color: Color? = null,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(if (color == null) Modifier.glassCard() else Modifier.background(color, PtutRadii.card))
            .clip(PtutRadii.card),
    ) {
        rows.forEachIndexed { index, row ->
            if (index > 0) SkyHairline(Modifier.padding(horizontal = Spacing.sm))
            row()
        }
    }
}

/** A stretch of a tall card, inset as the page's cards are, so a long list stays a lazy one. */
@Composable
fun SkyCardPiece(part: CardPart, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(
        modifier
            .padding(horizontal = Spacing.sm)
            .fillMaxWidth()
            .glassCardPart(part)
            .padding(horizontal = Spacing.sm)
            .padding(bottom = if (part == CardPart.Foot || part == CardPart.Whole) Spacing.s6 else Spacing.none),
    ) { content() }
}

/** The card a page's list sits on: top categories, the groups. Today's rows draw it a piece at a time, with `glassCardPart`. */
@Composable
fun SkyPageSheet(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.sm)
            .glassCard()
            .padding(start = Spacing.sm, end = Spacing.sm, top = Spacing.xs, bottom = Spacing.sm),
        content = content,
    )
}

/**
 * A card's title, "Purchases". One that opens something ends in a chevron, or in "View all" when it opens the
 * full list of what the card shows. The title and its end are one button, and "View all" alone shows the press.
 */
@Composable
fun SkySectionHeader(text: String, modifier: Modifier = Modifier, viewAll: Boolean = false, onClick: (() -> Unit)? = null) {
    val ink = MaterialTheme.colorScheme.onSurface
    val title: @Composable (Modifier) -> Unit = { Text(text, style = MaterialTheme.ptutType.sectionTitle, color = ink, modifier = it) }
    if (viewAll && onClick != null) {
        TappableArea(CircleShape, Role.Button, onClick, modifier.fillMaxWidth().heightIn(min = Sizes.minTouchTarget)) { press ->
            SkyWordsAndPill(
                words = { title(Modifier) },
                pill = { SkyViewAllPill(press = press) },
                ink = MaterialTheme.colorScheme.primary,
                modifier = Modifier.fillMaxWidth(),
                press = press,
            )
        }
        return
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (onClick == null) {
                    Modifier.padding(vertical = Spacing.s6)
                } else {
                    Modifier.heightIn(min = Sizes.minTouchTarget).tappable(PtutRadii.r12, Role.Button, onClick = onClick)
                },
            ),
        horizontalArrangement = Arrangement.spacedBy(Spacing.xxs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        title(Modifier.weight(1f))
        if (onClick != null) Icon(PtutIcon.ChevronRight.image, contentDescription = null, tint = ink, modifier = Modifier.size(SkySizes.cardGlyph))
    }
}

/**
 * Something to know before acting (p07, p16). Not tinted: red means delete and stale data only, green
 * the one thing that waits, and [CardFill.Check] is yellow for a row Gemini added. A [title] leads [text] in a heavier weight, as "Why Groceries?" does.
 */
@Composable
fun SkyNoticeCard(text: String, icon: ImageVector, modifier: Modifier = Modifier, title: String? = null, fill: CardFill = CardFill.Clear) {
    val ink = if (fill == CardFill.Clear) MaterialTheme.ptut.infoInk else fill.ink(MaterialTheme.ptut, MaterialTheme.colorScheme).ink
    Row(
        modifier = modifier
            .fillMaxWidth()
            .glassCard(fill = fill)
            .padding(horizontal = Spacing.sm, vertical = Spacing.s14),
        horizontalArrangement = Arrangement.spacedBy(Spacing.s12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = ink, modifier = Modifier.size(SkySizes.cardGlyph))
        Text(
            text = buildAnnotatedString {
                if (title != null) {
                    withStyle(SpanStyle(fontWeight = FontWeight.Medium)) { append(title) }
                    append(" ")
                }
                append(text)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = ink,
        )
    }
}

/**
 * The stale-import banner (p06): red tint, a warning glyph, two lines and a white Fix pill. Without an
 * action it is the quiet state C-5 asks for, one to three days stale with nothing to tap.
 */
@Composable
fun SkyWarningBanner(
    title: String,
    body: String?,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .glassCard(fill = CardFill.Warning)
            .padding(start = Spacing.sm, end = Spacing.s12, top = Spacing.xs, bottom = Spacing.xs),
        horizontalArrangement = Arrangement.spacedBy(Spacing.s12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = PtutIcon.Error.image,
            contentDescription = null,
            tint = MaterialTheme.ptut.warnInk,
            modifier = Modifier.size(SkySizes.cardGlyph),
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .semantics(mergeDescendants = true) {}
                .padding(vertical = Spacing.xxs),
        ) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.ptut.warnInk)
            body?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.ptut.warnInk) }
        }
        if (actionLabel != null && onAction != null) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .heightIn(min = Sizes.minTouchTarget)
                    .tappable(CircleShape, Role.Button, onClick = onAction),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .heightIn(min = SkySizes.bannerAction)
                        .clip(CircleShape)
                        .background(MaterialTheme.ptut.raised)
                        .padding(horizontal = Spacing.s15),
                ) {
                    Text(actionLabel, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.ptut.warnInk)
                }
            }
        }
    }
}

/**
 * A small card (p05): two lines and a glyph.
 * The glyph sits at the bottom, so two cards given one height line their glyphs up as p05 does.
 */
@Composable
fun SkyStatCard(
    title: String,
    line: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    /** Navy, for the card that is waiting on the reader. */
    filled: Boolean = false,
) {
    val fill = if (filled) CardFill.Waiting else CardFill.Clear
    val on = fill.ink(MaterialTheme.ptut, MaterialTheme.colorScheme)
    Column(
        modifier = modifier
            .glassCard(fill = fill)
            .then(
                if (onClick == null) {
                    Modifier.semantics(mergeDescendants = true) {}
                } else {
                    Modifier.tappable(PtutRadii.card, Role.Button, onClick = onClick)
                },
            )
            .padding(Spacing.sm),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column {
            Text(title, style = MaterialTheme.typography.titleMedium, color = on.ink)
            Text(line, style = MaterialTheme.typography.bodyMedium, color = on.quiet)
        }
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = on.ink,
            modifier = Modifier.padding(top = Spacing.s10).size(SkySizes.cardGlyph),
        )
    }
}

/**
 * p07 and p08's card under the tabs: an ink circle with a glyph, a grey lead, one sentence and a
 * chevron. The whole card opens the day's receipt (#121, #122).
 */
@Composable
fun SkyMoodCard(lead: String, line: String, icon: ImageVector, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .glassCard()
            .tappable(PtutRadii.card, Role.Button, onClick = onClick)
            .padding(Spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(Spacing.s12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(SkySizes.rowCircle).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(SkySizes.rowGlyph))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(lead, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(line, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
        }
        Icon(PtutIcon.ChevronRight.image, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(Sizes.settingsTrailing))
    }
}

/** [words] with [pill] at the end. The pill gives way to a chevron when it would break the words, and the amount in them, over two lines. [press] is the chevron's. */
@Composable
fun SkyWordsAndPill(words: @Composable () -> Unit, pill: @Composable () -> Unit, ink: Color, modifier: Modifier = Modifier, press: Modifier = Modifier) {
    Layout(
        content = {
            Box { words() }
            Box { pill() }
            Icon(PtutIcon.ChevronRight.image, contentDescription = null, tint = ink, modifier = press.size(SkySizes.cardGlyph))
        },
        modifier = modifier,
    ) { (text, button, chevron), constraints ->
        val gap = Spacing.s12.roundToPx()
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val whole = button.measure(loose)
        val fits = text.maxIntrinsicWidth(Constraints.Infinity) + gap + whole.width <= constraints.maxWidth
        val end = if (fits) whole else chevron.measure(loose)
        val body = text.measure(loose.copy(maxWidth = (constraints.maxWidth - gap - end.width).coerceAtLeast(0)))
        val height = maxOf(body.height, end.height, constraints.minHeight)
        layout(constraints.maxWidth, height) {
            body.placeRelative(0, (height - body.height) / 2)
            end.placeRelative(constraints.maxWidth - end.width, (height - end.height) / 2)
        }
    }
}

/**
 * "View all" at the end of a card's title: a link in the brand ink with a chevron, so it reads as a tap
 * without a button's shape. The title or card it stands on is the button, so it takes no tap of its own.
 */
@Composable
fun SkyViewAllPill(modifier: Modifier = Modifier, press: Modifier = Modifier) {
    val link = MaterialTheme.colorScheme.primary
    Row(
        // The start padding keeps the press's round corner off the first letter.
        modifier = modifier.then(press).padding(start = Spacing.xs).padding(vertical = Spacing.xs),
        horizontalArrangement = Arrangement.spacedBy(Spacing.xxs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(LocalCopy.current.common.viewAll, style = MaterialTheme.typography.labelLarge, color = link, maxLines = 1)
        Icon(PtutIcon.ChevronRight.image, contentDescription = null, tint = link, modifier = Modifier.size(SkySizes.cardGlyph))
    }
}
