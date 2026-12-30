package com.ptut.expense.shared

import com.ptut.expense.design.GroupPicture
import com.ptut.expense.domain.shared.GroupType
import kotlin.test.Test
import kotlin.test.assertEquals

class GroupLookTest {

    @Test
    fun `a group's name picks its picture in English Burmese and Thai`() {
        assertEquals(GroupPicture.Trip, pictureFor("Bangkok Trip"))
        assertEquals(GroupPicture.Flat, pictureFor("Flat 12"))
        assertEquals(GroupPicture.Love, pictureFor("ချစ်သူ"))
        assertEquals(GroupPicture.Food, pictureFor("ข้าวเย็น"))
    }

    @Test
    fun `a word inside another English word does not count`() {
        assertEquals(GroupPicture.Other, pictureFor("Business partners"))
        assertEquals(GroupPicture.Other, pictureFor("Great friends"))
    }

    @Test
    fun `the more particular word wins`() {
        assertEquals(GroupPicture.Party, pictureFor("งานแต่ง"))
    }

    @Test
    fun `a heart in the name picks the couple's picture`() {
        assertEquals(GroupPicture.Love, pictureFor("❤️ Aye & Ken ❤️", GroupType.Trip))
        assertEquals(GroupPicture.Love, pictureFor("Nilar 💕"))
    }

    @Test
    fun `a name with no known word takes its group type's picture`() {
        assertEquals(GroupPicture.Trip, pictureFor("QA5", GroupType.Trip))
        assertEquals(GroupPicture.Flat, pictureFor("QA5", GroupType.Flat))
        assertEquals(GroupPicture.Love, pictureFor("QA5", GroupType.Couple))
        assertEquals(GroupPicture.Other, pictureFor("QA5", GroupType.Other))
    }

    private fun pictureFor(name: String, type: GroupType = GroupType.Other): GroupPicture = groupPictureFor(name, type)
}
