package com.ptut.expense.shared

import com.ptut.expense.domain.shared.Currency
import com.ptut.expense.locale.inWesternDigits

/** Other phones drop an amount of 10^13 minor units or more, so a field never holds one. */
private const val MAX_MINOR_DIGITS = 13

/**
 * Digits and at most one '.'. A keyboard with a decimal comma types "12,50", which is 12.50, not
 * 1250; a lone comma before three digits ("1,500") is a thousands mark and goes.
 */
internal fun cleanDecimal(raw: String): String {
    val text = raw.inWesternDigits()
    val thousands = Regex("""^\d{1,3}(,\d{3})+$""").matches(text.trim())
    val pointed = if (thousands || '.' in text) text.replace(",", "") else text.replace(',', '.')
    val kept = pointed.filter { it.isDigit() || it == '.' }
    val point = kept.indexOf('.')
    return if (point < 0) kept else kept.substring(0, point + 1) + kept.substring(point + 1).replace(".", "")
}

/** [cleanDecimal], with no more decimals than [currency] has and no more whole digits than other phones take. */
internal fun cleanAmount(text: String, currency: Currency?): String {
    val clean = cleanDecimal(text)
    currency ?: return clean
    val whole = clean.substringBefore('.').take(MAX_MINOR_DIGITS - currency.digits)
    if ('.' !in clean || currency.digits == 0) return whole
    return whole + "." + clean.substringAfter('.').take(currency.digits)
}
