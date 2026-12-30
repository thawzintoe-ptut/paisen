package com.ptut.expense.ui.sky

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import com.ptut.expense.design.amountText
import com.ptut.expense.design.hasBurmese
import com.ptut.expense.design.hasThaiOrBurmese
import com.ptut.expense.design.inBurmeseLines
import com.ptut.expense.design.ptutType

/**
 * A name someone typed or a slip gave: a shop, a group, a person. One with a Thai or Burmese letter
 * takes a line its marks fit in, in every language.
 */
@Composable
fun SkyName(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurface,
    style: TextStyle = MaterialTheme.ptutType.rowName,
    maxLines: Int = 1,
) {
    Text(text, style = style.forName(text), color = color, maxLines = maxLines, overflow = TextOverflow.Ellipsis, modifier = modifier)
}

internal fun TextStyle.forName(name: String): TextStyle = when {
    name.hasBurmese() -> copy(letterSpacing = 0.em).inBurmeseLines()
    name.hasThaiOrBurmese() -> copy(lineHeight = TextUnit.Unspecified, letterSpacing = 0.em)
    else -> this
}

/** An amount, its decimals in [cents]. Never split across lines. */
@Composable
fun SkyAmount(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurface,
    cents: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    style: TextStyle = MaterialTheme.ptutType.rowAmount,
) = Text(
    text = remember(text, cents) { amountText(text, cents) },
    style = style,
    color = color,
    maxLines = 1,
    softWrap = false,
    modifier = modifier,
)
