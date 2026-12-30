package com.ptut.expense.agent

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SpeechLanguageTest {

    @Test
    fun `an offline pack names its language by its full tag`() {
        assertEquals(SpeechLanguage.English, SpeechLanguage.forPack("en-US"))
        assertEquals(SpeechLanguage.English, SpeechLanguage.forPack("en_us"))
        assertEquals(SpeechLanguage.Thai, SpeechLanguage.forPack("th-TH"))
        assertEquals(SpeechLanguage.Burmese, SpeechLanguage.forPack("my-MM"))
    }

    /** The mic listens in en-US, so an en-GB pack on the phone cannot answer for it. */
    @Test
    fun `a pack for another region of a language does not stand in for ours`() {
        assertNull(SpeechLanguage.forPack("en-GB"))
        assertNull(SpeechLanguage.forPack("en-IN"))
    }

    @Test
    fun theSurestLanguageComesFirst() {
        val heard = listOf(
            HeardIn(SpeechLanguage.English, "coffee chow say", confidence = 0.3f),
            HeardIn(SpeechLanguage.Burmese, "ကော်ဖီ ၆၀"),
            HeardIn(SpeechLanguage.Thai, "กาแฟ 60", confidence = 0.9f),
        )

        assertEquals(Heard.Words("กาแฟ 60", inEach = listOf(heard[2], heard[1], heard[0])), heard.together(preferred = SpeechLanguage.English))
    }

    @Test
    fun thePreferredLanguageWinsATie() {
        val heard = listOf(HeardIn(SpeechLanguage.English, "lunch 60"), HeardIn(SpeechLanguage.Thai, "ข้าว 60"))

        assertEquals(Heard.Words("ข้าว 60", inEach = heard.reversed()), heard.together(preferred = SpeechLanguage.Thai))
    }

    /** Google's Burmese service wrote this for "coffee 61 baht" said in English. */
    @Test
    fun aLanguageThatWroteEnglishComesAfterEnglishItself() {
        val heard = listOf(HeardIn(SpeechLanguage.Burmese, "coffee 1615", confidence = 0.9f), HeardIn(SpeechLanguage.English, "Coffee 61 baht"))

        assertEquals(Heard.Words("Coffee 61 baht", inEach = heard.reversed()), heard.together(preferred = SpeechLanguage.Burmese))
    }

    @Test
    fun onlyThaiAndBurmeseCanBeInOtherLetters() {
        for ((language, text) in listOf(
            SpeechLanguage.Burmese to "coffee 1615",
            SpeechLanguage.Burmese to "coffee ၆၀",
            SpeechLanguage.Thai to "ขอ free sex don't board",
        )) {
            assertTrue(HeardIn(language, text).isInOtherLetters, text)
        }
        for ((language, text) in listOf(
            SpeechLanguage.English to "Coffee 61 baht",
            SpeechLanguage.Burmese to "ကော်ဖီ ၆၀ ဘတ်",
            SpeechLanguage.Burmese to "၈၅",
            SpeechLanguage.Thai to "กาแฟ latte 60 บาท",
        )) {
            assertFalse(HeardIn(language, text).isInOtherLetters, text)
        }
    }

    @Test
    fun aLanguageThatCouldNotListenIsSaid() {
        val noInternet = Heard.Failed("no internet")

        val heard = listOf(HeardIn(SpeechLanguage.English, "coffee chow say"))
        assertEquals(Heard.Words("coffee chow say", inEach = heard, unheard = "no internet"), heard.together(SpeechLanguage.English, failed = noInternet))

        assertEquals(noInternet, emptyList<HeardIn>().together(SpeechLanguage.English, failed = noInternet))
        assertEquals(Heard.Nothing, emptyList<HeardIn>().together(SpeechLanguage.English))
    }
}
