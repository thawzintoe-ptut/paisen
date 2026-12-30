package com.ptut.expense.agent

import com.ptut.expense.domain.Category
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.time.Instant

class BurmeseNameTest {

    private val now = Instant.parse("2026-12-26T05:00:00Z")
    private val text = TextNormaliser(zawgyi = null)

    @Test
    fun wordsThatEndASentenceAreNotInTheName() {
        for (said in listOf(
            "ကော်ဖီ ၆၀ ဘတ် လိုက်တော့", "ကော်ဖီ ၆၀ ဘတ်ပဲ", "ကော်ဖီပဲ ၆၀", "ကော်ဖီ ပဲ ၆၀", "ကော်ဖီ ၆၀ ပြီးပြီ", "ကော်ဖီသည် ၆၀ ဘတ် ဖြစ်သည်",
            "ကော်ဖီ ၆၀ ပါ", "ကော်ဖီ ၆၀ နော်", "ကော်ဖီ ၆၀ ပါပဲ", "ကော်ဖီ ၆၀ ပေါ့", "ကော်ဖီ ၆၀ ပါဗျာ", "ကော်ဖီ ၆၀ ကျတယ်", "ကော်ဖီ ၆၀ ကုန်သွားပြီ",
        )) {
            assertEquals("ကော်ဖီ", name(said), said)
        }
    }

    @Test
    fun theVerbOfTheSentenceIsNotEither() {
        for (said in listOf(
            "ကော်ဖီသောက်တယ် ၆၀", "ကော်ဖီ ၆၀ သောက်လိုက်တယ်", "ကော်ဖီ ဝယ်ပြီးပြီ ၆၀", "ကော်ဖီ ဝယ်လိုက်တော့ ၆၀", "ကော်ဖီသောက်တာ ၆၀ ကုန်တယ်", "ကော်ဖီ ၆၀ ပေးလိုက်ရတယ်",
            "ကော်ဖီသောက်ဖို့ ၆၀ သုံးခဲ့ပါသည်", "ကော်ဖီ ဝယ်လာတယ် ၆၀", "ကော်ဖီ ဝယ်ယူခဲ့သည် ၆၀", "ကော်ဖီ သောက် လိုက် တယ် ၆၀", "ဝယ်လိုက်တယ် ကော်ဖီ ၆၀",
        )) {
            assertEquals("ကော်ဖီ", name(said), said)
        }
        assertEquals("ထမင်း", name("ထမင်းစားတယ် ၁၂၀"))
        assertEquals("ထမင်း", name("ထမင်းစားတာ ၁၂၀ ကုန်သွားတယ်"))
        assertEquals("ထမင်း", name("ထမင်း သွားစားတယ် ၁၂၀"))
        assertEquals("ညစာ", name("ညစာ စားတယ် ၂၀၀"))
        assertEquals("တက္ကစီ", name("တက္ကစီစီးတယ် ၈၅ ဘတ်"))
        assertEquals("မုန့်", name("မုန့်ဝယ်လာတယ် ၄၅"))
        assertEquals("ဈေး", name("မနေ့က ဈေးသွားတယ် ၅၀၀"))
        assertEquals("မီတာခ", name("မီတာခဆောင်တယ် ၉၀၀"))
        assertEquals("ရုပ်ရှင်", name("ရုပ်ရှင်ကြည့်ခဲ့တယ် ၂၅၀"))
        assertEquals("ကော်ဖီ မုန့်", name("ကော်ဖီသောက်တယ် မုန့်စားတယ် ၁၀၅"))
    }

    @Test
    fun wordsAroundTheNameAreNotEither() {
        for (said in listOf(
            "ကော်ဖီကို ၆၀နဲ့ ဝယ်ခဲ့ပါတယ်",
            "ကော်ဖီအတွက် ၆၀",
            "ကော်ဖီ ၆၀ ဖိုး ဝယ်တယ်",
            "ခုနက ကော်ဖီသောက်တာ ၆၀",
            "ကျွန်တော် ကော်ဖီ ၆၀ သောက်တယ်",
        )) {
            assertEquals("ကော်ဖီ", name(said), said)
        }
        assertEquals("အဝတ်", name("အဝတ်တွေကို ဝယ်လိုက်တယ် ၅၀၀"))
        assertEquals("ရန်ကုန် ကားခ", name("ရန်ကုန်ကို ကားခ ၅၀၀"))
    }

    @Test
    fun aNounThatEndsLikeOneStaysWhole() {
        for (noun in listOf(
            "ဟိုတယ်", "မြေပဲ", "ကုလားပဲ", "ပဲ", "ပဲပြုတ်", "လက်တော့", "ဧည့်သည်", "ဈေးသည်", "ခရီးသည်", "အစ်ကို", "ကွန်ပျူတာ", "ပါစတာ", "ဒေတာ", "မီတာ", "စနေ", "ဆိုင်ရှင်",
            "လက်ဆောင်", "မီးရထား", "ရုပ်ရှင်", "အဆောင်", "စင်တာ", "ခရီးသွား", "အစားအသောက်", "အသုံးအဆောင်", "အားကစား", "ကာရာမယ်", "ကိုကာကိုလာ", "မုန့်ဖိုး", "စားသောက်ဆိုင်", "သွားဆေး", "ဘတ်စ်ကားခ",
        )) {
            assertEquals(noun, name("$noun ၅၀၀"), noun)
            assertEquals(noun, name("$noun ၅၀၀ ပေးလိုက်တယ်"), noun)
        }
    }

    @Test
    fun everyWordItCameWithStaysWholeBeforeAnyEnding() {
        val known = GrammarWords.categories.values.flatten().filter { it.first() in '\u1000'..'\u109F' && it != "စား" }
        for (word in known) {
            for (end in listOf("", " ပဲ", " ပါ", " လိုက်တော့", " ပြီးပြီ", " ဖြစ်သည်", " ဝယ်လိုက်တယ်", " ပေးခဲ့ပါတယ်")) {
                assertEquals(CommandGrammar().spelled(word), CommandGrammar().nameOf(word + end), word + end)
            }
        }
    }

    @Test
    fun wordsThatSayWhatItWasStay() {
        for (said in listOf("ဆံပင်ညှပ်တယ် ၂၀၀", "ဆံပင်ညှပ်တာ ၂၀၀", "ဆံပင်ညှပ်ထားတာ ၂၀၀ ကျတယ်")) assertEquals("ဆံပင်ညှပ်", name(said), said)
        assertEquals("ဖုန်းပြင်", name("ဖုန်းပြင်တာ ၅၀၀"))
        assertEquals("အမေ့အတွက် ဆေး", name("အမေ့အတွက် ဆေး ၂၀၀ ဝယ်ခဲ့တယ်"))
        assertEquals("အမေ့ကို", name("အမေ့ကို ၅၀၀ ပေးတယ်"))
        assertEquals("မွေးနေ့အတွက်", name("မွေးနေ့အတွက် ၅၀၀"))
        assertEquals("ကော်ဖီဖိုး ပြန်ရ", name("ကော်ဖီဖိုး ၆၀ ပြန်ရတယ်"))
        assertEquals("ကော်ဖီ မဝယ်ဘူး", name("ကော်ဖီ ၆၀ မဝယ်ဘူး"))
    }

    @Test
    fun aSentenceMayGoOnAfterAnEnding() {
        assertEquals("ကော်ဖီ", name("ကော်ဖီသောက်လို့ ၆၀ ကုန်သွားတယ်"))
        assertEquals("ကော်ဖီ", name("ကော်ဖီ ၆၀ ပေးပြီး သောက်ခဲ့ကြတယ်"))
        assertEquals("ထမင်း အမေနဲ့", name("ထမင်း အမေနဲ့ စားတယ် ၁၂၀"))
        assertEquals("မုန့် ပဲ သရေစာ", name("မုန့် ပဲ သရေစာ ၅၀"))
        assertEquals("ကား တစ်စီး", name("ကား တစ်စီး ၅၀၀ ပေးလိုက်တယ်"))
        assertEquals("ဖုန်းဘေ", name("ဖုန်းဘေ ဖြည့်လိုက်တယ် ၁၀၀"))
        assertEquals("coffee", name("coffee ၆၀ သောက်လိုက်တယ်"))
    }

    @Test
    fun aVerbAloneIsNoName() {
        for (said in listOf("စားတယ် ၁၂၀", "၁၂၀ သုံးလိုက်တယ်", "၁၂၀ ပဲ")) assertNull(name(said), said)
    }

    @Test
    fun theNameIsSpelledAsInTheDictionary() {
        assertEquals("နေ့လယ်စာ", name("နေ့လည်စာ ၁၂၀"))
        assertEquals("ဓာတ်ဆီ", name("ဓါတ်ဆီ ၅၀၀"))
        assertEquals("လက်ဖက်ရည်", name("လဘက်ရည် ၃၀ သောက်တယ်"))
        assertEquals("ဈေးဖိုး", name("စျေးဖိုး ၃၀၀"))
        assertEquals("ဘတ်စ်ကား", name("ဘတ်စကား ၂၀ ဘတ်"))
    }

    @Test
    fun anAssistantsWordsAreCleanedToo() = runTest {
        fun memo(category: String?, note: String?) =
            SpokenExpenseReader().read(SpokenExpense(amount = "60", category = category, note = note), text, Category.seed(), emptyList(), now).action.memo

        assertEquals("ကော်ဖီ", memo("ကော်ဖီ", "ကော်ဖီ သောက်လိုက်တယ်"))
        assertEquals("coffee with Mai", memo("coffee", "coffee with Mai"))
        assertEquals("ကော်ဖီ", memo("ကော်ဖီ သောက်လိုက်တယ်", null))
    }

    /** As the panel names it: from the sentence when it is sure, else as the sheet reads it. */
    private fun name(said: String): String? {
        SpokenExpenseReader().readSentence(said, text, Category.seed(), emptyList(), now)?.let { return it.memo }
        val call = when (val read = CommandGrammar().read(text.normalise(said), Category.seed(), emptyList(), now)) {
            is GrammarReading.Full -> read.call
            is GrammarReading.Partial -> read.call
            GrammarReading.Missed -> null
        }
        return assertIs<ProposedAction.AddTransaction>(call, said).memo
    }
}
