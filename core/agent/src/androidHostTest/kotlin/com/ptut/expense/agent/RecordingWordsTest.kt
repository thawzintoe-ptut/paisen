package com.ptut.expense.agent

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The orders Google's two services on a Samsung answered in when they read a recording. */
class RecordingWordsTest {
    private val heard = RecordingWords()

    @Test
    fun `each part of the sentence is kept`() {
        heard.part("Change the 88 baht coffee", confidence = 0.9f)
        heard.part("to 70 baht", confidence = 0.8f)

        assertEquals("Change the 88 baht coffee to 70 baht", heard.words)
        assertEquals(0.8f, heard.confidence)
    }

    @Test
    fun `words that came only as partial results count when the last answer is empty`() {
        heard.soFar("Coffee")
        heard.soFar("Coffee 61 baht")
        heard.part("", confidence = null)
        heard.soFar(null)

        assertEquals("Coffee 61 baht", heard.words)
    }

    @Test
    fun `a part is not said twice where it came as a partial result too`() {
        heard.soFar("Coffee 61 baht")
        heard.part("Coffee 61 baht", confidence = null)

        assertEquals("Coffee 61 baht", heard.words)
    }

    @Test
    fun `other guesses at a whole sentence are kept`() {
        heard.part("coughy 60", confidence = 0.6f, others = listOf("coffee 60", " ", "coughy 60", "copy 60"))

        assertEquals(listOf("coffee 60", "copy 60"), heard.others)
    }

    @Test
    fun `a sentence in parts has no other guesses`() {
        heard.part("coughy", confidence = null, others = listOf("coffee"))
        heard.part("60", confidence = null, others = listOf("16"))

        assertEquals(emptyList(), heard.others)
    }

    @Test
    fun `silence has no words`() {
        heard.part("", confidence = 0f)
        heard.part(null, confidence = null)

        assertNull(heard.words)
        assertNull(heard.confidence)
    }

    @Test
    fun `a service with no number to give sends zero or less`() {
        heard.part("coffee 61", confidence = -1f)

        assertNull(heard.confidence)
    }
}
