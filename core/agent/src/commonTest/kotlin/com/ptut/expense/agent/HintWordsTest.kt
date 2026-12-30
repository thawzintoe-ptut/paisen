package com.ptut.expense.agent

import com.ptut.expense.domain.Home
import com.ptut.expense.domain.HomeChoice
import com.ptut.expense.domain.HomeMoney
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class HintWordsTest {

    private val own = listOf("Mai's allowance", "ค่าขนมน้องมะลิ", "မုန့်ဖိုးလေး")

    @AfterTest
    fun backToBaht() = Home.use(HomeChoice.Default)

    @Test
    fun ownNamesStayOnThePhone() {
        for (language in SpeechLanguage.entries) {
            assertTrue(hintWords(language, staysOnPhone = false, own).none { it in own }, language.name)
        }
    }

    @Test
    fun ownNamesComeFirstWhereThePhoneListens() {
        assertEquals("Mai's allowance", hintWords(SpeechLanguage.English, staysOnPhone = true, own).first())
        assertEquals("ค่าขนมน้องมะลิ", hintWords(SpeechLanguage.Thai, staysOnPhone = true, own).first())
        assertEquals("မုန့်ဖိုးလေး", hintWords(SpeechLanguage.Burmese, staysOnPhone = true, own).first())
    }

    @Test
    fun eachLanguageGetsItsOwnWords() {
        for ((language, words) in mapOf(
            SpeechLanguage.English to listOf("coffee", "taxi", "baht"),
            SpeechLanguage.Thai to listOf("กาแฟ", "แท็กซี่", "บาท"),
            SpeechLanguage.Burmese to listOf("ကော်ဖီ", "တက္ကစီ", "ဘတ်"),
        )) {
            val hints = hintWords(language, staysOnPhone = false, own = emptyList())
            assertTrue(hints.containsAll(words), language.name)
            for (other in SpeechLanguage.entries - language) assertFalse(hints.any { it in hintWords(other, staysOnPhone = false, own = emptyList()) }, language.name)
        }
    }

    @Test
    fun theMoneyIsTheLedgersOwn() {
        Home.use(HomeChoice(HomeMoney("MMK", "K", 0), "Asia/Yangon"))

        val hints = hintWords(SpeechLanguage.Burmese, staysOnPhone = false, own = emptyList())

        assertTrue("ကျပ်" in hints)
        assertFalse("ဘတ်" in hints)
    }

    @Test
    fun theListIsShortAndSaysNothingTwice() {
        val many = List(300) { "Shop $it" } + "coffee"

        val hints = hintWords(SpeechLanguage.English, staysOnPhone = true, many)

        assertEquals(100, hints.size)
        assertEquals(hints.distinct(), hints)
        assertTrue("taxi" in hints)
    }
}
