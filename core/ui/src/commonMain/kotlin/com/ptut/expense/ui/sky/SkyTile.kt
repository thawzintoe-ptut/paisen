package com.ptut.expense.ui.sky

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import com.ptut.expense.design.PtutRadii
import com.ptut.expense.design.SkySizes
import com.ptut.expense.design.Spacing
import com.ptut.expense.design.glassCard
import com.ptut.expense.design.ptut
import com.ptut.expense.design.ptutType
import com.ptut.expense.design.tappable

/**
 * A small card: its name, one figure, and a [note] beside a tiny chart ([extra]) at its
 * foot. The chart goes first when the two do not fit. A screen reader hears [spoken] once.
 */
@Composable
fun SkyTile(
    title: String,
    figure: String,
    spoken: String,
    modifier: Modifier = Modifier,
    unit: String? = null,
    note: String? = null,
    extra: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    val ink = MaterialTheme.colorScheme.onSurface
    val foot = note != null || extra != null
    Column(
        modifier = modifier
            .glassCard()
            .then(if (onClick == null) Modifier else Modifier.tappable(PtutRadii.card, Role.Button, onClick = onClick))
            .clearAndSetSemantics { contentDescription = spoken }
            .then(if (foot) Modifier.heightIn(min = SkySizes.tile) else Modifier)
            .padding(horizontal = Spacing.sm, vertical = Spacing.s14),
    ) {
        SkyName(title, color = ink, style = MaterialTheme.ptutType.sectionTitle, maxLines = Int.MAX_VALUE)
        Row(Modifier.padding(top = Spacing.s6), horizontalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
            SkyAmount(figure, color = ink, cents = MaterialTheme.ptut.cents, style = MaterialTheme.ptutType.tile, modifier = Modifier.alignByBaseline())
            unit?.let { SkyAmount(it, color = ink, modifier = Modifier.alignByBaseline()) }
        }
        if (foot) TileFoot(note.orEmpty(), extra ?: {})
    }
}

@Composable
private fun TileFoot(note: String, extra: @Composable () -> Unit) {
    Layout(
        content = {
            Text(note, style = MaterialTheme.ptutType.meta, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Box { extra() }
        },
        modifier = Modifier.fillMaxWidth(),
    ) { (words, chart), constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val text = words.measure(loose)
        val drawn = chart.measure(loose)
        val fits = text.width + Spacing.xs.roundToPx() + drawn.width <= constraints.maxWidth
        val height = maxOf(text.height, SkySizes.tileFoot.roundToPx())
        layout(constraints.maxWidth, height) {
            text.place(0, (height - text.height) / 2)
            if (fits) drawn.place(constraints.maxWidth - drawn.width, (height - drawn.height) / 2)
        }
    }
}

/** One day of [SkyMiniBars]: its share of the week's biggest day, and whether it is today. */
@Immutable
data class WeekBar(val share: Float, val today: Boolean)

/** The week by day, today in ink. A day with nothing spent, or still to come, is a row of dots. */
@Composable
fun SkyMiniBars(days: List<WeekBar>, modifier: Modifier = Modifier) {
    val ink = MaterialTheme.colorScheme.onSurface
    val rest = MaterialTheme.ptut.chartRest
    Row(modifier.height(SkySizes.miniBars), horizontalArrangement = Arrangement.spacedBy(SkySizes.miniBarGap), verticalAlignment = Alignment.Bottom) {
        days.forEach { day ->
            Spacer(
                Modifier
                    .width(SkySizes.miniBar)
                    .height((SkySizes.miniBars * day.share).coerceAtLeast(SkySizes.miniBarStub))
                    .drawBehind { drawStripes(SkySizes.stripeSmall, SkySizes.stripeSmallGap, if (day.today) ink else rest) },
            )
        }
    }
}
