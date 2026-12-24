package com.ptut.expense.ui.sky

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import com.ptut.expense.design.SkySizes
import com.ptut.expense.design.Spacing
import com.ptut.expense.design.amountText
import com.ptut.expense.design.ptutType

/** Two cards across, or one when the reader's text is large or a figure is wider than its card's inside. */
internal fun tileColumns(fontScale: Float, columnWidth: Float, figureWidths: List<Float>): Int =
    if (fontScale >= LARGE_TEXT || figureWidths.any { it > columnWidth }) 1 else 2

/** Small cards two across, a last one left alone filling its row. [figures] are the amounts that must not be cut. */
@Composable
fun SkyTileGrid(figures: List<String>, tiles: List<@Composable (Modifier) -> Unit>, modifier: Modifier = Modifier) {
    val figure = MaterialTheme.ptutType.tile
    val sign = plainFont
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    BoxWithConstraints(modifier) {
        val inside = with(density) { (maxWidth - SkySizes.cardGap).toPx() / 2 - (Spacing.sm * 2).toPx() }
        val columns = tileColumns(density.fontScale, inside, figures.map { measurer.measure(amountText(it, sign, Color.Unspecified), figure).size.width * 1f })
        Column(verticalArrangement = Arrangement.spacedBy(SkySizes.cardGap)) {
            tiles.chunked(columns).forEach { row ->
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(SkySizes.cardGap)) {
                    row.forEach { tile -> tile(Modifier.weight(1f).fillMaxHeight()) }
                }
            }
        }
    }
}
