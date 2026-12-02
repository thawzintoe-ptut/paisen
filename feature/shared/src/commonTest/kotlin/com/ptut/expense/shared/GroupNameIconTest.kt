package com.ptut.expense.shared

import com.ptut.expense.design.PtutIcon
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class GroupNameIconTest {

    @Test
    fun `a group's name picks its icon in English Burmese and Thai`() {
        assertEquals(PtutIcon.Place, groupIconFor("Bangkok Trip")?.icon)
        assertEquals(PtutIcon.Apartment, groupIconFor("Flat 12")?.icon)
        assertEquals(PtutIcon.MonitorHeart, groupIconFor("ချစ်သူ")?.icon)
        assertEquals(PtutIcon.Restaurant, groupIconFor("ข้าวเย็น")?.icon)
    }

    @Test
    fun `a word inside another English word does not count`() {
        assertNull(groupIconFor("Business partners"))
        assertNull(groupIconFor("Great friends"))
    }

    @Test
    fun `the more particular word wins and a name with no known word keeps its own icon`() {
        assertEquals(PtutIcon.CardGiftcard, groupIconFor("งานแต่ง")?.icon)
        assertNull(groupIconFor("QA5"))
    }
}
