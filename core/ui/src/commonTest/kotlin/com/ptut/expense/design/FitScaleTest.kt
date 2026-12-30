package com.ptut.expense.design

import kotlin.test.Test
import kotlin.test.assertEquals

/** FR-9: a long amount gets smaller, and one that fits is left alone. */
class FitScaleTest {

    @Test
    fun anAmountThatFitsKeepsItsSize() = assertEquals(1f, fitScale(natural = 300f, available = 400f))

    @Test
    fun anAmountTooWideShrinksToTheRoomItHas() = assertEquals(0.75f, fitScale(natural = 400f, available = 300f))

    @Test
    fun anAmountNotMeasuredYetKeepsItsSize() = assertEquals(1f, fitScale(natural = 0f, available = 300f))
}
