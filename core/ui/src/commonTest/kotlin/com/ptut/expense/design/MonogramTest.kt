package com.ptut.expense.design

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MonogramTest {

    /** Every phone works the tone out for itself, so a new rule would recolour everyone's friends. */
    @Test
    fun `a name has the same tone on every phone`() {
        assertEquals(PINNED, PINNED.mapValues { (name, _) -> monogramToneFor(name) })
    }

    @Test
    fun `case and the spaces around a name change neither its tone nor its letter`() {
        assertEquals(monogramToneFor("Aye"), monogramToneFor(" aye "))
        assertEquals("A", monogramLetters(" aye "))
    }

    @Test
    fun `every tone is given to someone`() {
        assertEquals(monogramTones.indices.toSet(), (1..100).map { monogramToneFor("Person $it") }.toSet())
    }

    /** The letter is small in a pile of faces, so it is held to the ratio of body text. */
    @Test
    fun `every letter reads on its tone`() {
        val low = monogramTones.map { contrast(it.ink, it.ground) }.filter { it < BODY_TEXT }

        assertTrue(low.isEmpty(), "too faint: $low")
    }

    @Test
    fun `a letter that starts one name in a group stands alone`() {
        assertEquals("M", monogramLetters("Mali", others = listOf("Aye", "Bo Bo")))
    }

    @Test
    fun `names that start alike take a second letter`() {
        assertEquals("Ma", monogramLetters("Mali", others = listOf("Myat Noe", "Aye")))
        assertEquals("MN", monogramLetters("Myat Noe", others = listOf("Mali", "Aye")))
        assertEquals("สม", monogramLetters("สมชาย", others = listOf("แสง")))
        // The letter that closes a Burmese syllable starts nothing, so the second is the next syllable's.
        assertEquals("မြနို", monogramLetters("မြတ်နိုး", others = listOf("မြ")))
    }

    /** Two people called Thaw are "Thaw" and "Thaw (2)": a second letter would not tell them apart. */
    @Test
    fun `one name on two people keeps one letter`() {
        assertEquals("T", monogramLetters("Thaw", others = listOf("thaw ")))
    }

    @Test
    fun `a Thai name shows its first consonant not the vowel written before it`() {
        assertEquals("อ", monogramLetters("เอ"))
        assertEquals("น", monogramLetters("แนน"))
        assertEquals("น", monogramLetters("น้ำ"))
    }

    @Test
    fun `a Burmese name shows its first consonant with the signs that sit on it`() {
        assertEquals("မြ", monogramLetters("မြတ်"))
        assertEquals("ကို", monogramLetters("ကိုကို"))
        assertEquals("အ", monogramLetters("အေးအေး"))
    }

    @Test
    fun `an emoji or a bracket before the name is passed over`() {
        assertEquals("A", monogramLetters("❤️ Aye"))
        assertEquals("K", monogramLetters("(Ken)"))
    }

    @Test
    fun `a name with no letter shows a question mark`() {
        assertEquals("?", monogramLetters(""))
        assertEquals("?", monogramLetters("🐱"))
    }
}

private const val BODY_TEXT = 4.5

private val PINNED = mapOf("Ko Ko" to 0, "Aye" to 2, "မြတ်" to 1, "สมชาย" to 1, "" to 5)
