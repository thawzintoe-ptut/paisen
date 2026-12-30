package com.ptut.expense.platform.share

import kotlin.test.Test
import kotlin.test.assertEquals

class SlipPicturePicksTest {

    private var shown = 0
    private val received = mutableListOf<String>()
    private val picks = SlipPicturePicks<String>(show = { shown++ }, receive = { received += it })

    @Test
    fun `a picked picture is handed on`() {
        picks.open()
        picks.picked("slip.png")

        assertEquals(listOf("slip.png"), received)
    }

    @Test
    fun `closing the picker hands on nothing`() {
        picks.open()
        picks.picked(null)

        assertEquals(emptyList(), received)
    }

    @Test
    fun `two fast taps show one picker and a later tap shows it again`() {
        picks.open()
        picks.open()
        assertEquals(1, shown)

        picks.picked(null)
        picks.open()
        assertEquals(2, shown)
    }

    /** Android closed the app behind its picker: the new process never opened one, and the picture still arrives. */
    @Test
    fun `a picture that arrives after a restart is handed on`() {
        picks.picked("slip.png")

        assertEquals(listOf("slip.png"), received)
    }
}
