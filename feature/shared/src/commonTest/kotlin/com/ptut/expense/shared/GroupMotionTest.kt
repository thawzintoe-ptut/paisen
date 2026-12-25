package com.ptut.expense.shared

import kotlin.test.Test
import kotlin.test.assertEquals

/** The icon rests where its loop begins, so a heart that began part-grown would stay grown. */
class GroupMotionTest {

    @Test
    fun `a pulse starts and ends at the size of the icon`() {
        assertEquals(1f, groupPulseAt(0f), absoluteTolerance = 0.001f)
        assertEquals(1f, groupPulseAt(1f), absoluteTolerance = 0.001f)
    }

    @Test
    fun `a pulse is fullest halfway through`() {
        assertEquals(1.1f, groupPulseAt(0.5f), absoluteTolerance = 0.001f)
    }
}
