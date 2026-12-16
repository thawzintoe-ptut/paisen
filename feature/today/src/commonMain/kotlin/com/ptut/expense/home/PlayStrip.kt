package com.ptut.expense.home

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import com.ptut.expense.design.PlaySizes
import com.ptut.expense.design.PtutRadii
import com.ptut.expense.design.Sizes
import com.ptut.expense.design.Spacing
import com.ptut.expense.design.ptut
import com.ptut.expense.design.ptutIcon
import com.ptut.expense.design.ptutType
import com.ptut.expense.design.tappable
import com.ptut.expense.ui.play.PlayMeter

/** #87, Main's ink Play card: the whole card opens today's question. */
@Composable
internal fun PlayQuestionCard(card: PlayQuestionCardUiModel, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .fillMaxWidth()
            .tappable(PtutRadii.r20, Role.Button, onClick = onOpen)
            .clip(PtutRadii.r20)
            .background(scheme.primary)
            .padding(Spacing.sm),
        verticalArrangement = Arrangement.spacedBy(Spacing.s14),
    ) {
        Text(card.eyebrow.uppercase(), style = MaterialTheme.ptutType.eyebrow, color = scheme.onPrimary.copy(alpha = EYEBROW_ALPHA))
        Text(card.title, style = MaterialTheme.typography.titleLarge, color = scheme.onPrimary)
        Text(
            text = card.action.uppercase(),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.ptut.accentOn,
            modifier = Modifier.clip(CircleShape).background(MaterialTheme.ptut.accent).padding(horizontal = Spacing.md, vertical = Spacing.s10),
        )
    }
}

/** #89: PaiSeN's one line, its disc and its number; the tap opens the rows behind it (FR-89.2). */
@Composable
internal fun CoachRow(coach: CoachLineUiModel, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    // Plain text with the ink disc, not a card: the tap still opens the rows behind it.
    Row(
        modifier = modifier
            .fillMaxWidth()
            .tappable(PtutRadii.r12, Role.Button, onClick = onOpen)
            .clearAndSetSemantics { contentDescription = coach.label }
            .padding(horizontal = Spacing.xs, vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.s10),
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(PlaySizes.aiDisc).clip(CircleShape).background(scheme.primary)) {
            Text(coach.disc, style = MaterialTheme.typography.labelMedium, color = scheme.onPrimary)
        }
        Text(coach.text, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface, modifier = Modifier.weight(1f))
    }
}

/** The eyebrow on the ink card reads at four fifths, as the artboard sets it. */
private const val EYEBROW_ALPHA = 0.8f

/** #91: the week's challenge with its meter; the tap opens p05. */
@Composable
internal fun ChallengeRow(row: ChallengeRowUiModel, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .tappable(PtutRadii.r20, Role.Button, onClick = onOpen)
            .clip(PtutRadii.r20)
            .background(MaterialTheme.colorScheme.tertiaryContainer)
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
                    .tappable(CircleShape, Role.Button) { onOpen(item) }
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.tertiaryContainer)
                    .padding(horizontal = Spacing.s12),
            ) {
                Icon(ptutIcon(item.icon), contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(Sizes.statusGlyph))
                Text(item.label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}
