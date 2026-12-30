package com.ptut.expense.ui.sky

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.em
import com.ptut.expense.design.Spacing
import com.ptut.expense.design.amountText
import com.ptut.expense.design.glassCard
import com.ptut.expense.design.ptutType

/**
 * A few named amounts on one card, side by side. They stand one under another when the reader's text is
 * large or an amount or a name is wider than its column.
 */
@Composable
fun SkyFigures(figures: List<Pair<String, String>>, modifier: Modifier = Modifier) {
    // A share of the tile's size, which is already capped for large text.
    val tile = MaterialTheme.ptutType.tile
    // In Burmese the tile's line already fits its digits, and 1.3 would cut them.
    val style = tile.copy(fontSize = tile.fontSize * 0.8f, lineHeight = if (tile.lineHeight.isEm) tile.lineHeight else 1.3.em)
    val name = MaterialTheme.ptutType.meta
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    BoxWithConstraints(modifier.fillMaxWidth().glassCard().padding(horizontal = Spacing.sm, vertical = Spacing.s14)) {
        val column = with(density) { (maxWidth - Spacing.s12 * (figures.size - 1)).toPx() / figures.size }
        val fits = density.fontScale < LARGE_TEXT && figures.all { (label, value) ->
            measurer.measure(amountText(value, Color.Unspecified), style).size.width <= column && measurer.measure(label, name).size.width <= column
        }
        if (fits) {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s12)) {
                figures.forEach { (label, value) -> Figure(label, value, style, Modifier.weight(1f)) }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                figures.forEach { (label, value) -> Figure(label, value, style, Modifier.fillMaxWidth()) }
            }
        }
    }
}

@Composable
private fun Figure(label: String, value: String, style: TextStyle, modifier: Modifier) {
    Column(modifier.clearAndSetSemantics { contentDescription = "$label, $value" }) {
        Text(label, style = MaterialTheme.ptutType.meta, color = MaterialTheme.colorScheme.onSurfaceVariant)
        SkyAmount(value, style = style)
    }
}
