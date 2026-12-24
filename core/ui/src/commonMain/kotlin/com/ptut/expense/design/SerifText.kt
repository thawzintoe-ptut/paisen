package com.ptut.expense.design

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import com.ptut.expense.locale.hasMyanmarDigits

/** Whether [this] holds a letter Fraunces does not have. `฿` sits in the Thai block and is not a letter. */
fun String.hasThaiOrBurmese(): Boolean = any { char -> char.category != CharCategory.CURRENCY_SYMBOL && SCRIPTS.any { char in it } }

/**
 * An amount for a style in Fraunces: letters and currency signs go to [sign], and so does a whole
 * figure in Burmese digits, which Fraunces lacks. The decimals at its end take [cents].
 */
fun amountText(text: String, sign: FontFamily, cents: Color): AnnotatedString = buildAnnotatedString {
    append(text)
    val burmese = text.hasMyanmarDigits()
    var start = 0
    while (start < text.length) {
        val plain = burmese || text[start].isWritten()
        val end = if (burmese) text.length else (start until text.length).firstOrNull { text[it].isWritten() != plain } ?: text.length
        if (plain) addStyle(SpanStyle(fontFamily = sign), start, end)
        start = end
    }
    val point = text.lastIndexOf('.')
    if (point >= 0 && point < text.lastIndex && text.drop(point + 1).all(Char::isDigit)) addStyle(SpanStyle(color = cents), point, text.length)
}

/** A letter with its marks, or a currency sign: "HK$" is one run of them. */
private fun Char.isWritten() = isLetter() || category in WRITTEN

private val WRITTEN = setOf(CharCategory.CURRENCY_SYMBOL, CharCategory.NON_SPACING_MARK, CharCategory.COMBINING_SPACING_MARK)

/** Thai, then Burmese and its two extensions. */
private val SCRIPTS = listOf('\u0E01'..'\u0E5B', '\u1000'..'\u109F', '\uA9E0'..'\uA9FF', '\uAA60'..'\uAA7F')
