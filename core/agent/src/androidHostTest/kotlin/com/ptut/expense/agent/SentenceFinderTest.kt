package com.ptut.expense.agent

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SentenceFinderTest {
    private val finder = SentenceFinder()

    @Test
    fun `a sentence is over soon after the last word`() {
        assertNull(hear(ROOM, seconds = 1.0))
        assertNull(hear(VOICE, seconds = 2.0))

        assertTrue(assertNotNull(hear(ROOM, seconds = 3.0)) < 1.5)
    }

    @Test
    fun `a breath between words does not end it`() {
        hear(ROOM, seconds = 0.5)
        hear(VOICE, seconds = 1.0)
        assertNull(hear(ROOM, seconds = 0.8))
        assertNull(hear(VOICE, seconds = 1.0))
        assertNotNull(hear(ROOM, seconds = 3.0))
    }

    @Test
    fun `it keeps the sentence and a little before it`() {
        hear(ROOM, seconds = 3.0)
        hear(VOICE, seconds = 1.0)

        assertEquals(50, finder.start)
    }

    @Test
    fun `a sentence said at once is kept from the beginning`() {
        hear(ROOM, seconds = 0.2)
        hear(VOICE, seconds = 0.3)

        assertEquals(0, finder.start)
    }

    @Test
    fun `a click is no sentence`() {
        hear(ROOM, seconds = 1.0)
        hear(VOICE, seconds = 0.1)
        hear(ROOM, seconds = 1.0)

        assertNull(finder.start)
    }

    @Test
    fun `a beep or a cough before the sentence does not end it`() {
        for (noise in listOf(0.2, 0.25, 0.4)) {
            val finder = SentenceFinder()
            assertNull(finder.hear(ROOM, seconds = 0.5))
            assertNull(finder.hear(VOICE, seconds = noise))
            assertNull(finder.hear(ROOM, seconds = 2.0), "ended after a sound of $noise s")
            assertNull(finder.hear(VOICE, seconds = 1.5))
            assertTrue(assertNotNull(finder.hear(ROOM, seconds = 3.0)) < 1.5)
            assertEquals(0, finder.start)
        }
    }

    @Test
    fun `one short word still ends by itself`() {
        hear(ROOM, seconds = 1.0)
        hear(VOICE, seconds = 0.3)

        assertEquals(2.5, hear(ROOM, seconds = 5.0))
    }

    @Test
    fun `a yes is over soon when one is expected`() {
        val finder = SentenceFinder(expectsShort = true)
        finder.hear(ROOM, seconds = 1.0)
        finder.hear(VOICE, seconds = 0.3)

        assertTrue(assertNotNull(finder.hear(ROOM, seconds = 5.0)) < 1.5)
    }

    @Test
    fun `it gives up when nobody speaks`() {
        assertEquals(6.0, hear(ROOM, seconds = 20.0))
        assertNull(finder.start)
    }

    @Test
    fun `a quiet voice is heard`() {
        hear(5, seconds = 1.0)
        hear(80, seconds = 1.0)

        assertNotNull(finder.start)
    }

    @Test
    fun `a noisy room is no sentence and a voice over it is one`() {
        assertNull(hear(400, seconds = 2.0))
        assertNull(finder.start)

        hear(VOICE, seconds = 2.0)
        assertNotNull(finder.start)
        assertNotNull(hear(400, seconds = 3.0))
    }

    @Test
    fun `talk that never stops is cut`() {
        hear(ROOM, seconds = 1.0)
        val turns = (1..60).indexOfFirst { hear(VOICE, seconds = 0.5) != null || hear(ROOM, seconds = 0.2) != null }

        assertTrue(turns in 1..15, "the mic was open for ${turns * 0.7} s")
    }

    @Test
    fun `a pause does not end it while the mic is held`() {
        assertNull(hold(ROOM, seconds = 7.0))
        assertNull(hold(VOICE, seconds = 1.0))
        assertNull(hold(ROOM, seconds = 5.0))
        assertNull(hold(VOICE, seconds = 1.0))

        assertTrue(assertNotNull(hear(ROOM, seconds = 3.0)) < 1.5)
    }

    @Test
    fun `a mic held for good is cut too`() {
        hold(VOICE, seconds = 1.0)

        assertEquals(19.0, hold(VOICE, seconds = 60.0))
    }

    @Test
    fun `nothing said while it was held is no sentence`() {
        hold(ROOM, seconds = 8.0)

        assertNull(finder.start)
    }

    @Test
    fun `the ring stands still in a quiet room and grows with the voice`() {
        assertEquals(0f, voiceLevel(0))
        assertEquals(0f, voiceLevel(ROOM))
        assertTrue(voiceLevel(200) in 0.2f..0.5f)
        assertTrue(voiceLevel(VOICE) in 0.7f..0.95f)
        assertEquals(1f, voiceLevel(Short.MAX_VALUE.toInt()))
    }

    @Test
    fun `loudness is that of all the samples together`() {
        assertEquals(0, ShortArray(800).loudness())
        assertEquals(1000, ShortArray(800) { if (it % 2 == 0) 1000 else -1000 }.loudness())
        assertEquals(32767, ShortArray(800) { Short.MAX_VALUE }.loudness())
    }

    /** The seconds it took to be over, or null where it was not. */
    private fun hear(loudness: Int, seconds: Double): Double? = finder.hear(loudness, seconds)

    private fun hold(loudness: Int, seconds: Double): Double? =
        (1..(seconds * 20).toInt()).firstOrNull { finder.isOver(loudness, isHeld = true) }?.let { it / 20.0 }

    private fun SentenceFinder.hear(loudness: Int, seconds: Double): Double? =
        (1..(seconds * 20).toInt()).firstOrNull { isOver(loudness) }?.let { it / 20.0 }

    private companion object {
        const val ROOM = 40
        const val VOICE = 2000
    }
}
