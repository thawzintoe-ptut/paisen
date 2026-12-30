package com.ptut.expense.design

import kotlin.test.Test
import kotlin.test.assertEquals

class GroupGroundTest {

    /** Every phone works the colour out for itself, so a new rule would recolour everyone's groups. */
    @Test
    fun `a group has the same colour on every phone`() {
        assertEquals(PINNED, PINNED.mapValues { (name, _) -> groupGroundFor(name) })
    }

    @Test
    fun `every colour is given to some group`() {
        assertEquals(groupGrounds.indices.toSet(), (1..100).map { groupGroundFor("Group $it") }.toSet())
    }
}

private val PINNED = mapOf("Flat 12" to 4, "ခရီး" to 2, "ทริป" to 2, "" to 5)
