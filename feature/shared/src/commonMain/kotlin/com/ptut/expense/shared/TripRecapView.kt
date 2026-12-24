package com.ptut.expense.shared

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import com.ptut.expense.design.CrewKind
import com.ptut.expense.design.CrewMood
import com.ptut.expense.design.MoneyCrew
import com.ptut.expense.design.SkySizes
import com.ptut.expense.design.Spacing
import com.ptut.expense.design.glassCard
import com.ptut.expense.design.ptut
import com.ptut.expense.design.ptutCrewOn
import com.ptut.expense.design.ptutType
import com.ptut.expense.platform.share.encodePngOffMain
import com.ptut.expense.platform.share.rememberShareSheet
import com.ptut.expense.ui.sky.SkyAmount
import com.ptut.expense.ui.sky.SkyButton
import com.ptut.expense.ui.sky.SkyButtonKind
import com.ptut.expense.ui.sky.SkyListScreen
import com.ptut.expense.ui.sky.SkyName
import com.ptut.expense.ui.sky.SkyTextAction
import com.ptut.expense.ui.sky.drawStripes
import kotlinx.coroutines.launch

/** The smallest a day's bar draws, so a quiet day still shows it was there. */
private const val MIN_BAR = 0.04f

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
    val page = MaterialTheme.colorScheme.background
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
                SharedPicture(state, layer, page)
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.md).padding(top = Spacing.xs, bottom = Spacing.md),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.s12),
                ) {
                    SkyButton(state.keepGroup, onClick = onBack, kind = SkyButtonKind.Second, modifier = Modifier.weight(1f))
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

            is TripRecapUiState.None -> item { Text(uiState.line, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(horizontal = Spacing.md)) }

            is TripRecapUiState.Loaded -> {
                item { RecapCard(uiState, showAmounts = true, modifier = Modifier.padding(horizontal = Spacing.sm), crew = ptutCrewOn) }
                if (uiState.facts.isNotEmpty()) item { TripFacts(uiState.facts, Modifier.padding(horizontal = Spacing.sm)) }
                item { NextTripCard(uiState, onStartJar, Modifier.padding(horizontal = Spacing.sm)) }
            }
        }
    }
}

/**
 * The picture that is sent, amounts only when Settings > Play shows them. It is drawn into [layer] and takes
 * no room. It sits with Share, not in the list, which does not draw its last row until the page is scrolled.
 */
@Composable
private fun SharedPicture(state: TripRecapUiState.Loaded, layer: GraphicsLayer, page: Color) = RecapCard(
    state,
    showAmounts = state.shareAmounts,
    modifier = Modifier
        .padding(horizontal = Spacing.sm)
        .layout { measurable, constraints ->
            val card = measurable.measure(constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity))
            layout(card.width, 0) { card.place(0, 0) }
        }
        // Glass has nothing behind it in the picture that is sent, so the page is painted in.
        .drawWithContent {
            layer.record {
                drawRect(page)
                this@drawWithContent.drawContent()
            }
        }
        .padding(Spacing.sm)
        .clearAndSetSemantics { },
)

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
        modifier = modifier.fillMaxWidth().glassCard().padding(Spacing.sm),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Text(state.eyebrow, style = MaterialTheme.typography.labelLarge, color = colors.heroOn)
        if (showAmounts) {
            Text(state.headline, style = MaterialTheme.typography.headlineMedium, color = colors.heroOn)
            Text(state.inAll, style = MaterialTheme.typography.bodyMedium, color = colors.heroOn)
        }
        if (crew) RecapCrew()
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            // One whole width for every day: weights differ by a pixel, and some bars would hold a stripe more.
            val day = with(LocalDensity.current) {
                val count = state.bars.size.coerceAtLeast(1)
                val room = (constraints.maxWidth - Spacing.xxs.roundToPx() * (count - 1)) / count
                room.coerceIn(0, SkySizes.recapDayBar.roundToPx()).toDp()
            }
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Row(
                    modifier = Modifier.fillMaxWidth().height(SkySizes.chart / 2).padding(top = Spacing.xs),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xxs),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    state.bars.forEach { bar ->
                        Spacer(
                            Modifier
                                .width(day)
                                .fillMaxHeight(bar.fraction.coerceAtLeast(MIN_BAR))
                                .clearAndSetSemantics { contentDescription = bar.label }
                                .drawBehind { drawStripes(SkySizes.stripe, SkySizes.stripeGap, colors.heroOn) },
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
                            modifier = Modifier.width(day).clearAndSetSemantics { },
                        )
                    }
                }
            }
        }
    }
}

/** V2 C24: what stood out on the trip, one label over one value a row. */
@Composable
private fun TripFacts(facts: List<Pair<String, String>>, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier.fillMaxWidth().glassCard().padding(horizontal = Spacing.sm)) {
        facts.forEachIndexed { index, (label, value) ->
            if (index > 0) HorizontalDivider(thickness = SkySizes.hairline, color = scheme.outlineVariant)
            Column(Modifier.fillMaxWidth().padding(vertical = Spacing.s12)) {
                Text(label, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                SkyName(value, maxLines = Int.MAX_VALUE)
            }
        }
    }
}

/** p13: PaiSeN's card under the recap: the next trip's cost, the plan in a line, and a jar to start. */
@Composable
private fun NextTripCard(state: TripRecapUiState.Loaded, onStartJar: (name: String, target: String) -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = modifier.fillMaxWidth().glassCard().padding(Spacing.sm),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            PayerBadge()
            Text(state.nextTripTitle, style = MaterialTheme.ptutType.sectionTitle, color = scheme.onSurface, modifier = Modifier.weight(1f))
            SkyAmount(state.nextTripAmount)
        }
        Text(state.nextTrip, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
        state.startJar?.let { label ->
            // V2 C24: a text link, so Share stays the one button on the screen.
            SkyTextAction(label = label, onClick = { onStartJar(state.jarName, state.jarTarget) }, enabled = true, modifier = Modifier.offset(x = -Spacing.xs))
        }
    }
}
