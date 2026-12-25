package com.ptut.expense.locale

/** 0–9 as ၀–၉, for a figure inside Burmese text. */
fun String.inMyanmarDigits(): String = map { if (it in '0'..'9') '၀' + (it - '0') else it }.joinToString("")

fun Long.inMyanmarDigits(): String = toString().inMyanmarDigits()

fun Int.inMyanmarDigits(): String = toString().inMyanmarDigits()

/** A figure as the app shows it: ၁,၂၅၀.၀၀ in Burmese, unchanged in the other languages. */
fun String.inAppDigits(): String = if (AppText.language.value == Language.Burmese) inMyanmarDigits() else this

/** ၀–၉ as 0–9: a figure is kept and read in these, whatever keyboard typed it. */
fun String.inWesternDigits(): String = map { if (it in MYANMAR_DIGITS) '0' + (it - '၀') else it }.joinToString("")

fun String.hasMyanmarDigits(): Boolean = any { it in MYANMAR_DIGITS }

private val MYANMAR_DIGITS = '၀'..'၉'

/** A count with its thousands marked, "1,182". */
internal fun Int.grouped(): String = toString().reversed().chunked(3).joinToString(",").reversed()
