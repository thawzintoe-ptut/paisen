package com.ptut.expense.shared

import com.ptut.expense.domain.shared.Member
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MemberFaceTest {

    @Test
    fun `yours shows the letter of You and is marked as yours`() {
        val mine = flat12.face("me")

        assertEquals("Y", mine.letters)
        assertTrue(mine.isMe)
        assertFalse(flat12.face("aye").isMe)
    }

    @Test
    fun `two people who start alike take a second letter`() {
        val group = groupWith("Mali", "Myat Noe", "Ken")

        assertEquals(listOf("Ma", "MN", "K"), listOf("Mali", "Myat Noe", "Ken").map { group.face(it).letters })
    }

    /** Yours is navy and says You, so nobody has to be told apart from your stored name, Ko Ko. */
    @Test
    fun `your own name costs nobody a second letter`() {
        assertEquals("K", groupWith("Ken").face("Ken").letters)
    }

    @Test
    fun `someone who left costs nobody a second letter`() {
        val group = groupWith("Mali", "Myat")

        assertEquals("M", group.copy(members = group.members.map { if (it.id == "Myat") it.copy(archived = true) else it }).face("Mali").letters)
    }

    @Test
    fun `a person who has gone from the group is a question mark`() {
        assertEquals("?", flat12.face("nobody").letters)
    }

    private fun groupWith(vararg names: String) =
        flat12.copy(members = flat12.members.take(1) + names.map { Member(id = it, groupId = "g1", name = it, personId = null) })
}
