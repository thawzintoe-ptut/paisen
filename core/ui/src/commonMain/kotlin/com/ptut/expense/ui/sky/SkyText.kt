package com.ptut.expense.ui.sky

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import com.ptut.expense.design.amountText
import com.ptut.expense.design.hasThaiOrBurmese
import com.ptut.expense.design.ptutType

/**
 * A name someone typed or a slip gave: a shop, a group, a person. In Fraunces, or whole in Geist's
 * family when it holds a Thai or Burmese letter, in every language.
 */
@Composable
fun SkyName(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurface,
    style: TextStyle = MaterialTheme.ptutType.rowName,
    maxLines: Int = 1,
) {
    val drawn = if (text.hasThaiOrBurmese()) {
        style.copy(fontFamily = plainFont, fontWeight = FontWeight.Medium, lineHeight = TextUnit.Unspecified, letterSpacing = 0.em)
    } else {
        style.copy(fontFamily = MaterialTheme.ptutType.rowName.fontFamily)
    }
    Text(text, style = drawn, color = color, maxLines = maxLines, overflow = TextOverflow.Ellipsis, modifier = modifier)
}

/** An amount in Fraunces in every language, its sign in Geist and its decimals in [cents]. Never split across lines. */
@Composable
fun SkyAmount(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurface,
    cents: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    style: TextStyle = MaterialTheme.ptutType.rowAmount,
) = Text(
    text = rememberAmountText(text, cents),
    style = style.copy(fontFamily = MaterialTheme.ptutType.rowAmount.fontFamily, fontWeight = FontWeight.Normal),
    color = color,
    maxLines = 1,
    softWrap = false,
    modifier = modifier,
)

@Composable
private fun rememberAmountText(text: String, cents: Color): AnnotatedString {
    val sign = plainFont
    return remember(text, sign, cents) { amountText(text, sign, cents) }
}

/** Geist, which the body slots wear in every language. */
internal val plainFont: FontFamily
    @Composable
    @ReadOnlyComposable
    get() = MaterialTheme.typography.bodyLarge.fontFamily ?: FontFamily.Default
