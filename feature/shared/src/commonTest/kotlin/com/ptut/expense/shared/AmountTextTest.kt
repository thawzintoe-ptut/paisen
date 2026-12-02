package com.ptut.expense.shared

import com.ptut.expense.domain.shared.Currency
import kotlin.test.Test
import kotlin.test.assertEquals

class AmountTextTest {
    private val baht = Currency("THB", "฿", digits = 2)
    private val yen = Currency("JPY", "¥", digits = 0)

    @Test
    fun aDecimalCommaIsAPoint() {
        assertEquals("12.50", cleanAmount("12,50", baht))
    }

    @Test
    fun thousandsCommasGo() {
        assertEquals("1500", cleanAmount("1,500", baht))
        assertEquals("1500.25", cleanAmount("1,500.25", baht))
    }

    @Test
    fun onlyTheFirstPointStays() {
        assertEquals("1.23", cleanAmount("1.2.3", baht))
    }

    @Test
    fun decimalsStopAtWhatTheMoneyHas() {
        assertEquals("12.50", cleanAmount("12.505", baht))
        assertEquals("12", cleanAmount("12.50", yen))
    }

    @Test
    fun wholeDigitsStopWhereOtherPhonesStillTakeTheAmount() {
        assertEquals("9".repeat(11), cleanAmount("9".repeat(13), baht))
        assertEquals("9".repeat(13), cleanAmount("9".repeat(14), yen))
    }

    @Test
    fun aRateKeepsAllItsDecimals() {
        assertEquals("0.012345", cleanDecimal("0,012345"))
    }
}
