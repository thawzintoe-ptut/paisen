package com.ptut.expense.shared

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ptut.expense.design.CrewKind
import com.ptut.expense.design.CrewMood
import com.ptut.expense.design.MoneyCrew
import com.ptut.expense.design.PtutRadii
import com.ptut.expense.design.SkySizes
import com.ptut.expense.design.Spacing
import com.ptut.expense.design.ptut
import com.ptut.expense.design.ptutCrewOn
import com.ptut.expense.platform.share.encodePngOffMain
import com.ptut.expense.platform.share.rememberShareSheet
import com.ptut.expense.ui.sky.SkyButton
import com.ptut.expense.ui.sky.SkyButtonKind
import com.ptut.expense.ui.sky.SkyListScreen
import com.ptut.expense.ui.sky.SkyTextAction
import kotlinx.coroutines.launch

/** The smallest a day's bar draws, so a quiet day still shows it was there. */
private const val MIN_BAR = 0.04f

/** The day bars in the card’s own ink, softened, so they read as part of the card. */
private const val BAR_ALPHA = 0.85f

/** #97 (p13): the headline per person per day, a bar a day, the next trip, and the card to share. */
@Composable
fun TripRecapView(
    uiState: TripRecapUiState,
    onStartJar: (name: String, target: String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val share = rememberShareSheet()
    val layer = rememberGraphicsLayer()
    val scope = rememberCoroutineScope()
    val title = when (uiState) {
        TripRecapUiState.Missing -> ""
        is TripRecapUiState.None -> uiState.title
        is TripRecapUiState.Loaded -> uiState.title
    }
    val loaded = uiState as? TripRecapUiState.Loaded
    SkyListScreen(
        title = title,
        onBack = onBack,
        modifier = modifier,
        // V2 C24: Share sits at the foot of the screen, not after the cards.
        bottomBar = loaded?.let { state ->
            {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.md).padding(top = Spacing.xs, bottom = Spacing.md),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.s12),
                ) {
                    SkyButton(state.keepGroup, onClick = onBack, kind = SkyButtonKind.Outline, modifier = Modifier.weight(1f))
                    SkyButton(
                        state.share,
                        onClick = { scope.launch { share.sharePng(layer.toImageBitmap().encodePngOffMain()) } },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        },
    ) {
        when (uiState) {
            TripRecapUiState.Missing -> Unit

            is TripRecapUiState.None -> item { Text(uiState.line, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = Spacing.md)) }

            is TripRecapUiState.Loaded -> {
                item { RecapCard(uiState, showAmounts = true, modifier = Modifier.padding(horizontal = Spacing.sm), crew = ptutCrewOn) }
                if (uiState.facts.isNotEmpty()) item { TripFacts(uiState.facts, Modifier.padding(horizontal = Spacing.sm)) }
                item { NextTripCard(uiState, onStartJar, Modifier.padding(horizontal = Spacing.sm)) }
                item {
                    // The picture that is sent: amounts only when Settings > Play shows them. It is drawn
                    // into the share layer and takes no room, so the screen shows one card, as C24 does.
                    RecapCard(
                        uiState,
                        showAmounts = uiState.shareAmounts,
                        modifier = Modifier
                            .padding(horizontal = Spacing.sm)
                            .layout { measurable, constraints ->
                                val card = measurable.measure(constraints)
                                layout(card.width, 0) { card.place(0, 0) }
                            }
                            .drawWithContent { layer.record { this@drawWithContent.drawContent() } }
                            .clearAndSetSemantics { },
                    )
                }
            }
        }
    }
}

/** The whole crew under the total; the picture that is shared is drawn without it. */
@Composable
private fun RecapCrew() {
    Row(verticalAlignment = Alignment.Bottom) {
        MoneyCrew(kind = CrewKind.Slip, mood = CrewMood.Idle, width = SkySizes.crewSmall)
        MoneyCrew(kind = CrewKind.Money, mood = CrewMood.Cheer, width = SkySizes.crewBeside)
        MoneyCrew(kind = CrewKind.Jar, mood = CrewMood.Idle, width = SkySizes.crewBeside)
        MoneyCrew(kind = CrewKind.Bank, mood = CrewMood.Idle, width = SkySizes.crewSmall)
    }
}

@Composable
private fun RecapCard(state: TripRecapUiState.Loaded, showAmounts: Boolean, modifier: Modifier = Modifier, crew: Boolean = false) {
    val colors = MaterialTheme.ptut
    Column(
        modifier = modifier.fillMaxWidth().clip(PtutRadii.r20).background(colors.heroBg).padding(Spacing.sm),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Text(state.eyebrow, style = MaterialTheme.typography.labelLarge, color = colors.heroOn)
        if (showAmounts) {
            Text(state.headline, style = MaterialTheme.typography.headlineMedium, color = colors.heroOn)
            Text(state.inAll, style = MaterialTheme.typography.bodyMedium, color = colors.heroOn)
        }
        if (crew) RecapCrew()
        Row(
            modifier = Modifier.fillMaxWidth().height(SkySizes.chart / 2).padding(top = Spacing.xs),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xxs),
            verticalAlignment = Alignment.Bottom,
        ) {
            state.bars.forEach { bar ->
                Box(
                    Modifier
                        .weight(1f, fill = false)
                        .width(SkySizes.recapDayBar)
                        .fillMaxHeight(bar.fraction.coerceAtLeast(MIN_BAR))
                        .clearAndSetSemantics { contentDescription = bar.label }
                        .clip(PtutRadii.r12)
                        .background(colors.heroOn.copy(alpha = BAR_ALPHA)),
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
            state.bars.forEach { bar ->
                Text(
                    bar.day,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.heroOn,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier.weight(1f, fill = false).width(SkySizes.recapDayBar).clearAndSetSemantics { },
                )
            }
        }
    }
}

/** V2 C24: what stood out on the trip, one label over one value a row. */
@Composable
private fun TripFacts(facts: List<Pair<String, String>>, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier.fillMaxWidth().clip(PtutRadii.r20).background(scheme.surfaceContainer).padding(horizontal = Spacing.sm)) {
        facts.forEachIndexed { index, (label, value) ->
            if (index > 0) HorizontalDivider(thickness = SkySizes.hairline, color = scheme.outlineVariant)
            Column(Modifier.fillMaxWidth().padding(vertical = Spacing.s12)) {
                Text(label, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                Text(value, style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
            }
        }
    }
}

/** p13: PaiSeN's card under the recap: the next trip's cost, the plan in a line, and a jar to start. */
@Composable
private fun NextTripCard(state: TripRecapUiState.Loaded, onStartJar: (name: String, target: String) -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = modifier.fillMaxWidth().clip(PtutRadii.r20).background(scheme.surfaceContainer).padding(Spacing.sm),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            PayerBadge()
            Text(state.nextTripTitle, style = MaterialTheme.typography.titleMedium, color = scheme.onSurface, modifier = Modifier.weight(1f))
            Text(state.nextTripAmount, style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
        }
        Text(state.nextTrip, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
        state.startJar?.let { label ->
            // V2 C24: a text link, so Share stays the one button on the screen.
            SkyTextAction(label = label, onClick = { onStartJar(state.jarName, state.jarTarget) }, enabled = true, modifier = Modifier.offset(x = -Spacing.xs))
        }
    }
}
