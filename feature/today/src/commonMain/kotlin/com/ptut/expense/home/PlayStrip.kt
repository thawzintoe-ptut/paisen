package com.ptut.expense.home

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import com.ptut.expense.design.PlaySizes
import com.ptut.expense.design.PtutIcon
import com.ptut.expense.design.PtutRadii
import com.ptut.expense.design.Sizes
import com.ptut.expense.design.SkySizes
import com.ptut.expense.design.Spacing
import com.ptut.expense.design.glassCard
import com.ptut.expense.design.ptut
import com.ptut.expense.design.ptutIcon
import com.ptut.expense.design.ptutType
import com.ptut.expense.design.tappable
import com.ptut.expense.ui.play.PlayMeter

/** #87: the whole card opens today's question. Frosted, so the one charcoal card stays the next step. */
@Composable
internal fun PlayQuestionCard(card: PlayQuestionCardUiModel, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .fillMaxWidth()
            .glassCard()
            .tappable(PtutRadii.card, Role.Button, onClick = onOpen)
            .padding(Spacing.sm),
        verticalArrangement = Arrangement.spacedBy(Spacing.s14),
    ) {
        Text(card.eyebrow, style = MaterialTheme.ptutType.eyebrow, color = scheme.onSurfaceVariant)
        Text(card.title, style = MaterialTheme.typography.titleLarge, color = scheme.onSurface)
        Text(
            text = card.action,
            style = MaterialTheme.typography.labelLarge,
            color = scheme.onPrimary,
            modifier = Modifier.background(scheme.primary, CircleShape).padding(horizontal = Spacing.md, vertical = Spacing.s10),
        )
    }
}

/** #89: PaiSeN's one line, its disc and its number; the tap opens the rows behind it (FR-89.2). */
@Composable
internal fun CoachRow(coach: CoachLineUiModel, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val ink = MaterialTheme.colorScheme.onSurface
    Row(
        modifier = modifier
            .fillMaxWidth()
            .glassCard()
            .tappable(PtutRadii.card, Role.Button, onClick = onOpen)
            .clearAndSetSemantics { contentDescription = coach.label }
            .padding(horizontal = Spacing.sm, vertical = Spacing.s14),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.s12),
    ) {
        Icon(PtutIcon.AutoAwesome.image, contentDescription = null, tint = ink, modifier = Modifier.size(SkySizes.cardGlyph))
        Text(coach.text, style = MaterialTheme.ptutType.meta, color = ink, modifier = Modifier.weight(1f))
    }
}

/** #91: the week's challenge with its meter; the tap opens p05. */
@Composable
internal fun ChallengeRow(row: ChallengeRowUiModel, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .glassCard()
            .tappable(PtutRadii.card, Role.Button, onClick = onOpen)
            .padding(Spacing.sm),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Text(row.line, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
        PlayMeter(fraction = row.fraction, label = row.progress)
        Text(row.progress, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** The ways into the extras, one pill each, scrolling sideways when they outgrow the row. */
@Composable
internal fun PlayShelf(items: List<ShelfItemUiModel>, onOpen: (ShelfItemUiModel) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        items.forEach { item ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.s6),
                modifier = Modifier
                    .heightIn(min = PlaySizes.step)
                    .background(MaterialTheme.ptut.raised, CircleShape)
                    .tappable(CircleShape, Role.Button) { onOpen(item) }
                    .padding(horizontal = Spacing.s12),
            ) {
                Icon(ptutIcon(item.icon), contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(Sizes.statusGlyph))
                Text(item.label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}
