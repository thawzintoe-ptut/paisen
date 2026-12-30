package com.ptut.expense.domain.slip

/**
 * Whether this is a bank's own id: 12 or more letters and digits, 8 of them digits.
 *
 * A slip whose id was lost can carry a label such as `Fee:` in its place, and two of those are not one payment.
 */
fun String.isPaymentId(): Boolean =
    PAYMENT_ID_SHAPE.matches(this) && count { it in '0'..'9' } >= MIN_ID_DIGITS

private val PAYMENT_ID_SHAPE = Regex("""[A-Za-z0-9]{12,}""")
private const val MIN_ID_DIGITS = 8
