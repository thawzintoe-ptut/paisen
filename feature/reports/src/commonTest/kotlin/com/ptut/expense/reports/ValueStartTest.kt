package com.ptut.expense.reports

import kotlin.test.Test
import kotlin.test.assertEquals

/** Seven bars of 100 each and an amount 160 wide. */
class ValueStartTest {

    private fun start(selected: Int) = valueStart(selected = selected, bars = 7, width = 700, value = 160)

    @Test
    fun theAmountStandsOverItsBar() = assertEquals(270, start(selected = 3))

    @Test
    fun theFirstBarsAmountStaysInsideTheChart() = assertEquals(0, start(selected = 0))

    @Test
    fun theLastBarsAmountStaysInsideTheChart() = assertEquals(540, start(selected = 6))
}
