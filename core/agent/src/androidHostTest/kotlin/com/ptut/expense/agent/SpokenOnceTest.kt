package com.ptut.expense.agent

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class SpokenOnceTest {
    private var over = 0

    @Test
    fun `the end of an older sentence is not the end of this one`() {
        val before = SpokenOnce {}
        val now = SpokenOnce { over++ }

        now.isOver(before.id)
        now.isOver(null)
        assertEquals(0, over)

        now.isOver(now.id)
        assertEquals(1, over)
    }

    @Test
    fun `the same words said again are another sentence`() {
        assertNotEquals(SpokenOnce {}.id, SpokenOnce {}.id)
    }
}
