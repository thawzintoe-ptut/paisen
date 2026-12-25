package com.ptut.expense.domain.shared

import com.ptut.expense.domain.Home
import com.ptut.expense.domain.HomeMoney
import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.formatCompact
import com.ptut.expense.domain.formatDigits
import com.ptut.expense.domain.groupThousands
import com.ptut.expense.domain.plainDigits
import com.ptut.expense.domain.pow10
import com.ptut.expense.locale.inAppDigits

/**
 * #181: an expense in another currency, at a rate the user types (decided 13 Oct). Amounts stay
 * in each currency's own minor units and the rate is an exact decimal, so nothing here is a float.
 */

/**
 * [digits] is how many minor units the currency is typed with. The ones Thai travellers carry as
 * cash with no coins in use (VND, KRW, LAK…) take none, whatever ISO 4217 lists. [rateUnit] is how
 * many units the rate is typed for: "฿1.38 per 1,000 ₫" reads better than "฿0.00138 per ₫".
 */
data class Currency(val code: String, val symbol: String, val digits: Int, val rateUnit: Long = 1) {
    /** #44: the ledger's own money, which needs no rate. */
    val isHome: Boolean get() = code == Home.money.code

    /** #41: what the money format needs from this currency when it is the ledger's home. */
    fun toHomeMoney(): HomeMoney = HomeMoney(code, symbol, digits)
}

/** "MMK  K": one row in every currency picker. */
val Currency.pickerLabel: String get() = "$code  $symbol"

object Currencies {
    val Thb = HomeMoney.Baht.let { Currency(it.code, it.symbol, it.digits) }

    val all: List<Currency> = listOf(
        Thb,
        Currency("USD", "$", 2),
        Currency("EUR", "€", 2),
        Currency("GBP", "£", 2),
        Currency("JPY", "¥", 0, rateUnit = 100),
        Currency("CNY", "CN¥", 2),
        Currency("KRW", "₩", 0, rateUnit = 1_000),
        Currency("SGD", "S$", 2),
        Currency("MYR", "RM", 2),
        Currency("VND", "₫", 0, rateUnit = 1_000),
        Currency("LAK", "₭", 0, rateUnit = 1_000),
        Currency("KHR", "៛", 0, rateUnit = 1_000),
        Currency("MMK", "K", 0, rateUnit = 1_000),
        Currency("IDR", "Rp", 0, rateUnit = 1_000),
        Currency("PHP", "₱", 2),
        Currency("HKD", "HK$", 2),
        Currency("TWD", "NT$", 2),
        Currency("AUD", "A$", 2),
        Currency("INR", "₹", 2),
        Currency("CHF", "CHF", 2),
    )

    /** A code this table does not hold still reads back, with two digits, rather than failing. */
    fun of(code: String): Currency = all.firstOrNull { it.code == code } ?: Currency(code, code, 2)
}

/** Baht per one unit of a currency: [unscaled] ÷ 10^[scale], exactly. */
data class Rate(val unscaled: Long, val scale: Int) {
    init {
        require(unscaled > 0) { "A rate is above zero" }
        require(scale in 0..MAX_SCALE) { "A rate keeps at most $MAX_SCALE decimals" }
    }

    /** The rate as the user types it, for [unit] units of the currency: "1.38" per 1,000 ₫. */
    fun typedFor(unit: Long): String {
        val shift = decimalsOf(unit)
        var digits = unscaled
        var decimals = scale - shift
        while (decimals < 0) {
            digits *= 10
            decimals++
        }
        val text = digits.toString().padStart(decimals + 1, '0')
        return if (decimals == 0) text else "${text.dropLast(decimals)}.${text.takeLast(decimals)}".trimEnd('0').trimEnd('.')
    }

    companion object {
        const val MAX_SCALE = 9
        private const val MAX_TYPED_DECIMALS = 6

        // 12 whole digits and 6 decimals stay inside a Long's 19.
        private const val MAX_WHOLE_DIGITS = 12

        /** What the user typed as baht for [unit] units, or null when it is not a positive number. */
        fun parse(text: String, unit: Long = 1): Rate? {
            val clean = cleanNumber(text) ?: return null
            val whole = clean.substringBefore('.')
            val fraction = clean.substringAfter('.', "")
            if (fraction.length > MAX_TYPED_DECIMALS || whole.length > MAX_WHOLE_DIGITS) return null
            var unscaled = (whole + fraction).trimStart('0').ifEmpty { "0" }.toLong()
            var scale = fraction.length + decimalsOf(unit)
            if (unscaled == 0L) return null
            while (scale > 0 && unscaled % 10 == 0L) {
                unscaled /= 10
                scale--
            }
            return if (scale > MAX_SCALE) null else Rate(unscaled, scale)
        }
    }
}

/** No rate at all, or a whole one [Rate] accepts. Half a rate, a zero or too many decimals is not. */
fun readableRate(unscaled: Long?, scale: Int?): Boolean = when {
    unscaled == null && scale == null -> true
    unscaled == null || scale == null -> false
    else -> unscaled > 0 && scale in 0..Rate.MAX_SCALE
}

/** 1 → 0, 1,000 → 3. The units are always a power of ten. */
private fun decimalsOf(unit: Long): Int {
    var rest = unit
    var count = 0
    while (rest >= 10) {
        rest /= 10
        count++
    }
    return count
}

/**
 * #44: an amount in [from] as [to], at [rate] ([to] per one [from]), rounded half away from zero to
 * [to]'s minor unit. The same currency needs no rate. A ledger converts into its home with this.
 */
fun convert(amountMinor: Long, from: Currency, rate: Rate?, to: Currency): Satang {
    if (from.code == to.code) return Satang.ofMinorUnits(amountMinor)
    requireNotNull(rate) { "${from.code} needs a rate to become ${to.code}" }
    // amount × rate × 10^to ÷ 10^(from + scale): the × 10^to comes off the divisor, so a long rate never overflows it.
    val shift = from.digits + rate.scale - to.digits
    val factor = if (shift >= 0) rate.unscaled else rate.unscaled * pow10(-shift)
    val magnitude = mulDivRound(if (amountMinor < 0) -amountMinor else amountMinor, factor, pow10(shift.coerceAtLeast(0)))
    return Satang.ofMinorUnits(if (amountMinor < 0) -magnitude else magnitude)
}

/**
 * #47: this rate followed by [next] as one rate, X → old home → new home, rounded to
 * [Rate.MAX_SCALE] decimals. A product too small to show becomes the smallest rate there is.
 */
fun Rate.then(next: Rate): Rate {
    val excess = (scale + next.scale - Rate.MAX_SCALE).coerceAtLeast(0)
    var unscaled = mulDivRound(this.unscaled, next.unscaled, pow10(excess)).coerceAtLeast(1)
    var scale = scale + next.scale - excess
    while (scale > 0 && unscaled % 10 == 0L) {
        unscaled /= 10
        scale--
    }
    return Rate(unscaled, scale)
}

/** a × b ÷ divisor, rounded half up, for a, b ≥ 0. */
internal fun mulDivRound(a: Long, b: Long, divisor: Long): Long {
    val (quotient, remainder) = mulDivRem(a, b, divisor)
    // remainder × 2 ≥ divisor, without doubling anything past a Long.
    return if (remainder >= divisor - remainder) quotient + 1 else quotient
}

/** [convert], or null when the result is too large to hold in minor units: a stuck key, never real money. */
fun convertOrNull(amountMinor: Long, from: Currency, rate: Rate?, to: Currency): Satang? = try {
    convert(amountMinor, from, rate, to)
} catch (tooLarge: IllegalStateException) {
    null
}

/**
 * a × b ÷ divisor, rounded down, and what is left, for a, b ≥ 0. The product is held in 128 bits,
 * so a big VND bill at a nine-decimal rate, or a large Exact split, never passes a Long's range.
 */
internal fun mulDivRem(a: Long, b: Long, divisor: Long): Pair<Long, Long> {
    require(a >= 0 && b >= 0 && divisor > 0)
    val x = a.toULong()
    val y = b.toULong()
    val low = x * y
    val high = multiplyHigh(x, y)
    val d = divisor.toULong()
    var remainder = 0uL
    var quotient = 0uL
    for (bit in PRODUCT_BITS - 1 downTo 0) {
        val next = if (bit >= Long.SIZE_BITS) (high shr (bit - Long.SIZE_BITS)) and 1uL else (low shr bit) and 1uL
        // remainder < divisor < 2^63, so doubling it stays inside 64 bits.
        remainder = (remainder shl 1) or next
        if (remainder >= d) {
            remainder -= d
            check(bit < Long.SIZE_BITS - 1) { "An amount this large does not fit in satang" }
            quotient = quotient or (1uL shl bit)
        }
    }
    return quotient.toLong() to remainder.toLong()
}

/** The upper 64 bits of x × y. */
private fun multiplyHigh(x: ULong, y: ULong): ULong {
    val x0 = x and LOW_32
    val x1 = x shr HALF_BITS
    val y0 = y and LOW_32
    val y1 = y shr HALF_BITS
    val p01 = x0 * y1
    val p10 = x1 * y0
    val middle = ((x0 * y0) shr HALF_BITS) + (p01 and LOW_32) + (p10 and LOW_32)
    return x1 * y1 + (p01 shr HALF_BITS) + (p10 shr HALF_BITS) + (middle shr HALF_BITS)
}

private const val PRODUCT_BITS = 128
private const val HALF_BITS = 32
private const val LOW_32 = 0xFFFF_FFFFuL

/** "₫1,850,000", "$240.00": an amount in its own currency, for a row or a field. */
fun formatMinor(amountMinor: Long, currency: Currency): String {
    val sign = if (amountMinor < 0) "−" else ""
    return "$sign${currency.symbol}${Satang.ofMinorUnits(amountMinor).formatDigits(currency.toHomeMoney())}"
}

/** [formatMinor] with the decimals only when there are some: "฿295", "฿98.34". */
fun formatMinorCompact(amountMinor: Long, currency: Currency): String = Satang.ofMinorUnits(amountMinor).formatCompact(currency.toHomeMoney())

/** An amount as a field holds it: 0–9 and '.', no symbol, sign or grouping. */
fun Currency.typedText(minor: Long): String = Satang.ofMinorUnits(minor).plainDigits(toHomeMoney()).filter { it.isDigit() || it == '.' }

/** What one rate is typed for: "1,000 K", or "$" for a rate per single unit. */
fun Currency.rateUnitLabel(): String = if (rateUnit == 1L) symbol else "${groupThousands(rateUnit).inAppDigits()} $symbol"

/** Typed digits ("1850000", "240.5") to minor units, or null when the text is not an amount. */
fun parseMinor(text: String, currency: Currency): Long? {
    val clean = cleanNumber(text) ?: return null
    val whole = clean.substringBefore('.').ifEmpty { "0" }
    val fraction = clean.substringAfter('.', "")
    if (fraction.length > currency.digits || whole.length > MAX_AMOUNT_WHOLE_DIGITS) return null
    return whole.toLong() * pow10(currency.digits) + fraction.padEnd(currency.digits, '0').ifEmpty { "0" }.toLong()
}

/**
 * The most whole digits an amount is read with, typed or off a slip. A longer run is a stuck key
 * or a misread, and times 100 it would wrap round a Long.
 */
const val MAX_AMOUNT_WHOLE_DIGITS = 13

/** [text] without space or thousands commas, or null when it is not digits with at most one '.'. */
private fun cleanNumber(text: String): String? {
    val clean = text.trim().replace(",", "")
    val number = clean.isNotEmpty() && clean.count { it == '.' } <= 1 && clean.all { it.isDigit() || it == '.' }
    return clean.takeIf { number }
}
