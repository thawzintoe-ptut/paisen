package com.ptut.expense.design

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString

/** Whether [this] holds a letter the phone's own font draws. `฿` sits in the Thai block and is not a letter. */
fun String.hasThaiOrBurmese(): Boolean = any { char -> char.category != CharCategory.CURRENCY_SYMBOL && SCRIPTS.any { char in it } }

/** Whether [this] holds a Burmese letter or digit. */
fun String.hasBurmese(): Boolean = any { char -> BURMESE.any { char in it } }

/** An amount whose decimals, at its end, take [cents]. */
fun amountText(text: String, cents: Color): AnnotatedString = buildAnnotatedString {
    append(text)
    val point = text.lastIndexOf('.')
    if (point >= 0 && point < text.lastIndex && text.drop(point + 1).all(Char::isDigit)) addStyle(SpanStyle(color = cents), point, text.length)
}

/** Burmese and its two extensions. */
private val BURMESE = listOf('\u1000'..'\u109F', '\uA9E0'..'\uA9FF', '\uAA60'..'\uAA7F')
private val SCRIPTS = BURMESE.plusElement('\u0E01'..'\u0E5B')
