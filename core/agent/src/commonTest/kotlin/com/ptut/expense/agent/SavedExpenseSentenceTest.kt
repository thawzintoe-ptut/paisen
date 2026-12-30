package com.ptut.expense.agent

import com.ptut.expense.domain.Category
import com.ptut.expense.domain.Direction
import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.SubCategory
import com.ptut.expense.domain.Transaction
import com.ptut.expense.domain.TransactionSource
import com.ptut.expense.domain.ledger.FakeLedger
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

/** What the person says or types in Quick add about an expense already saved. */
class SavedExpenseSentenceTest {

    /** Noon in Bangkok. */
    private val now = Instant.parse("2026-12-27T05:00:00Z")
    private val coffee = row("c", "coffee", baht = 88)
    private val taxi = row("t", "taxi", baht = 85, categoryId = "transport")
    private val both = listOf(coffee, taxi)

    @Test
    fun aNewAmountOpensTheExpenseWithItFilledIn() = runTest {
        for (said in listOf(
            "change coffee to 70", "Change coffee to 70.", "change the 88 baht coffee to 70 baht", "change coffee from 88 to 70", "please edit my coffee expense to ฿70",
            "change the price of coffee to 70", "can you change today's coffee to 70 please", "change coffee 70",
            // How a phone writes down "to 70".
            "change coffee two 70", "change coffee 2 70", "change coffee too 70",
            // And "88 baht" and "70 baht".
            "Change the 88 Bog coffee to 70", "change the 88 bot coffee to 70 Bot", "Change the 88 Bog coffee To 70 baht", "change coffee to 70 part",
            "แก้กาแฟเป็น 70", "เปลี่ยนราคากาแฟเป็น 70 บาทครับ", "แก้ไขกาแฟจาก 88 เป็น ๗๐ บาท", "ช่วยแก้กาแฟเป็น 70 หน่อย",
            "ကော်ဖီကို ၇၀ ပြင်ပေးပါ", "ကော်ဖီ ၈၈ ကို ၇၀ ပြောင်းပေးပါ", "ကော်ဖီ ၇၀ ပြင်ပေးပါ", "ကော်ဖီကို ၇၀ ဘတ် ပြင်ချင်တယ်", "ကော်ဖီ ဈေးကို ၇၀ ပြင်",
        )) {
            assertEquals(ProposedAction.EditTransaction("c", amount = baht(70)), ask(said, listOf(named(said), taxi)), said)
        }
    }

    @Test
    fun aRowIsFoundInEitherSpelling() = runTest {
        for (saved in listOf("နေ့လည်စာ", "နေ့လယ်စာ")) {
            val rows = listOf(row("l", saved, baht = 120), taxi)
            for (said in listOf("နေ့လည်စာကို ၇၀ ပြင်ပေးပါ", "နေ့လည်စာ စားတာကို ၇၀ ပြင်ပေးပါ", "နေ့လယ်စာကို ၇၀ ပြင်ပေးပါ")) {
                assertEquals(ProposedAction.EditTransaction("l", amount = baht(70)), ask(said, rows), "$said for $saved")
            }
        }
    }

    @Test
    fun aSentenceThatNamesNoExpenseIsAboutTheOneInTheQuestion() = runTest {
        for (said in listOf("change it to 70", "please change the price to 70", "แก้เป็น 70", "ဒါကို ၇၀ ပြင်ပေးပါ")) {
            assertEquals("70", assertIs<AskAboutIt.Change>(entry(both).aboutIt(said), said).to, said)
        }
        for (said in listOf("change", "change it", "แก้")) assertEquals(AskAboutIt.Change(null), entry(both).aboutIt(said), said)
        for (said in listOf("delete it", "please delete it", "ลบอันนี้", "ဖျက်ပေးပါ")) assertEquals(AskAboutIt.Delete, entry(both).aboutIt(said), said)
    }

    @Test
    fun aSentenceThatNamesOneIsNot() = runTest {
        for (said in listOf(
            "change coffee to 70", "delete the taxi", "delete the 88 one", "delete yesterday's", "delete the last one", "delete 7-11",
            "move to a new flat 5000", "coffee 60", "yes", "แก้กาแฟเป็น 70", "ကော်ဖီ ဖျက်ပေးပါ",
        )) {
            assertNull(entry(both).aboutIt(said), said)
        }
    }

    @Test
    fun aNewCategoryIsPickedAndTheNoteStays() = runTest {
        for (said in listOf("move the taxi to bills", "change taxi to Bills", "move taxi into bills", "ย้ายแท็กซี่ไปบิล", "ย้ายแท็กซี่ไปที่บิลครับ", "တက္ကစီကို ဘေလ် ထဲ ရွှေ့ပေးပါ")) {
            assertEquals(ProposedAction.EditTransaction("t", categoryId = "bills"), ask(said, listOf(coffee, named(said))), said)
        }
    }

    @Test
    fun aNewNameIsTheNoteAndItsCategory() = runTest {
        assertEquals(ProposedAction.EditTransaction("t", categoryId = "food", memo = "lunch"), ask("change taxi to lunch"))
        assertEquals(ProposedAction.EditTransaction("t", memo = "airport"), ask("change taxi to airport"))
        assertEquals(ProposedAction.EditTransaction("t", amount = baht(120), categoryId = "food", memo = "lunch"), ask("change taxi to lunch 120"))
        assertEquals(ProposedAction.EditTransaction("t", categoryId = "food"), ask("change taxi to food"))
        assertEquals(ProposedAction.EditTransaction("t", memo = "airport"), ask("change the taxi note to airport"))
    }

    @Test
    fun aNewDayMovesTheRow() = runTest {
        assertEquals(ProposedAction.EditTransaction("c", occurredAtEpochMillis = (now - 1.days).toEpochMilliseconds()), ask("move coffee to yesterday"))
        assertEquals(ProposedAction.EditTransaction("c", occurredAtEpochMillis = (now - 1.days).toEpochMilliseconds()), ask("แก้วันกาแฟเป็นเมื่อวาน", listOf(named("กาแฟ"), taxi)))
    }

    @Test
    fun aDeleteOpensTheQuestion() = runTest {
        for (said in listOf(
            "delete the taxi", "Delete taxi.", "remove the 85 baht taxi", "please delete my taxi expense", "delete taxi 85", "delete today's taxi",
            "I want to delete the taxi", "delete taxi, thank you",
            "ลบแท็กซี่", "ลบแท็กซี่ให้หน่อยครับ", "ลบแท็กซี่ 85 บาท", "ลบแท็กซี่ออก", "ช่วยลบแท็กซี่ 85 ออกหน่อยครับ",
            "တက္ကစီ ဖျက်ပေးပါ", "တက္ကစီကို ဖျက်လိုက်ပါ", "တက္ကစီ ၈၅ ဖျက်", "ဒီနေ့ တက္ကစီ ဖျက်မယ်",
        )) {
            assertEquals(asksToDelete("t"), ask(said, listOf(coffee, named(said))), said)
        }
    }

    @Test
    fun aDayTellsTwoApart() = runTest {
        val rows = listOf(taxi, row("y", "taxi", baht = 85, at = now - 1.days, categoryId = "transport"))

        assertEquals(asksToDelete("y"), ask("delete yesterday's taxi", rows))
        assertEquals(asksToDelete("y"), ask("delete the taxi from yesterday’s", rows))
    }

    @Test
    fun theLastOneIsTheLastOneThePersonAdded() = runTest {
        val rows = listOf(
            row("slip", "lotus", source = TransactionSource.Scan, filedAt = now),
            row("said", "taxi", at = now - 1.days, source = TransactionSource.Manual, filedAt = now - 1.hours),
            row("gemini", "coffee", source = TransactionSource.Gemini, filedAt = now - 2.hours),
        )

        for (said in listOf("delete the last one", "delete it", "remove that", "delete last expense", "ลบอันล่าสุด", "ลบรายการล่าสุดครับ", "နောက်ဆုံးတစ်ခု ဖျက်ပေးပါ", "နောက်ဆုံးဟာကို ဖျက်", "ဒါကို ဖျက်ပါ")) {
            assertEquals(asksToDelete("said"), ask(said, rows), said)
        }
        assertEquals(ProposedAction.EditTransaction("said", amount = baht(70)), ask("change it to 70", rows))
        assertEquals(ProposedAction.EditTransaction("said", amount = baht(70)), ask("change the amount to 70", rows))
    }

    @Test
    fun noneOrSeveralOpenHistory() = runTest {
        val two = listOf(coffee, row("c2", "coffee"))

        assertEquals(ProposedAction.FindInHistory("coffee"), ask("change coffee to 70", two))
        assertEquals(ProposedAction.FindInHistory("coffee"), ask("delete coffee", two))
        assertEquals(ProposedAction.FindInHistory(null), ask("ဈေးကို ဖျက်ပါ"))
        assertEquals(ProposedAction.FindInHistory(null), ask("delete the cinema"))
        assertEquals(ProposedAction.FindInHistory(null), ask("delete the cinema 300"))
    }

    @Test
    fun aNewValueThatCannotBeReadChangesNothing() = runTest {
        for (said in listOf("change coffee to", "edit coffee", "change coffee to 1.5k", "change coffee to 12:30", "change coffee to 5 dollars", "change coffee to $5", "change coffee to 5000 kyats", "change coffee to 60 or 70")) {
            assertEquals(ProposedAction.EditTransaction("c"), ask(said), said)
        }
    }

    @Test
    fun aNameMayHoldAnyOfTheseWords() = runTest {
        val rows = listOf(row("a", "taxi to airport"), row("s", "7-11"), row("k", "ကိုကာကိုလာ"))

        assertEquals(ProposedAction.EditTransaction("a", amount = baht(90)), ask("change taxi to airport to 90", rows))
        assertEquals(asksToDelete("s"), ask("delete 7-11", rows))
        assertEquals(ProposedAction.EditTransaction("s", amount = baht(45)), ask("change 7-11 to 45", rows))
        assertEquals(ProposedAction.EditTransaction("k", amount = baht(25)), ask("ကိုကာကိုလာကို ၂၅ ပြင်ပေးပါ", rows))
    }

    @Test
    fun everythingElseIsStillANewExpense() = runTest {
        for (said in listOf(
            "coffee 60", "changed oil 500", "delete", "how much today", "loose change 20", "taxi to airport 300",
            "แก้วน้ำ 50", "กาแฟ 60", "ကော်ဖီ ၆၀", "အပြင် ၁၀၀", "ဖုန်းပြင် ၅၀၀", "ဖုန်းပြင်ခဲ့တယ် ၅၀၀", "ကားပြင်တယ်", "ပြောင်းဖူး ၃၀", "ဖုန်းပြင်ပြီ",
        )) {
            assertNull(ask(said), said)
        }
    }

    @Test
    fun aServiceThatStartsWithTheWordIsANewExpenseUntilOneByThatNameIsSaved() = runTest {
        for (said in listOf("change oil 500", "change tyres 2000", "move house 5000", "move to new apartment 5000", "เปลี่ยนน้ำมันเครื่อง 500", "၅၀၀ ဖုန်းပြင်")) {
            assertNull(ask(said), said)
        }
        // Said again next month, it is the same service and not last month's row.
        assertNull(ask("change oil 500", both + row("o", "change oil")))
        assertNull(ask("เปลี่ยนน้ำมันเครื่อง 500", both + row("o", "เปลี่ยนน้ำมันเครื่อง")))
        assertNull(ask("၅၀၀ ဖုန်းပြင်", both + row("o", "ဖုန်းပြင်")))
    }

    @Test
    fun thePanelHearsAboutEveryRowThatFits() = runTest {
        val early = row("e", "taxi", baht = 60, at = now - 1.hours, categoryId = "transport")
        val rows = listOf(taxi, early, coffee)

        assertEquals(listOf(asksToDelete("t"), asksToDelete("e")), entry(rows).savedChoices("delete the taxi"))
        assertEquals(listOf(asksToDelete("e")), entry(rows).savedChoices("delete the 60 baht taxi"))
        assertEquals(listOf("t", "e").map { ProposedAction.EditTransaction(it, amount = baht(90)) }, entry(rows).savedChoices("change the taxi to 90"))
        assertEquals(listOf("t", "e").map { ProposedAction.EditTransaction(it, amount = baht(90)) }, entry(rows).savedChoices("change taxi 90"))
        assertEquals(emptyList(), entry(rows).savedChoices("delete the pizza"))
        assertNull(entry(rows).savedChoices("coffee 60"))
        assertNull(entry(rows).savedChoices("change oil 500"))
    }

    @Test
    fun aNewValueAloneIsAboutTheRowAskedAbout() = runTest {
        for (said in listOf("70", "70 baht", "to 70", "two 70", "70 please", "เป็น 70 บาท", "၇၀", "၇၀ ဘတ်")) {
            assertEquals(ProposedAction.EditTransaction("c", amount = baht(70)), entry(both).newValue("c", said), said)
        }
        assertEquals("latte", entry(both).newValue("c", "latte")?.memo)
        assertEquals("transport", entry(both).newValue("c", "taxi")?.categoryId)
        assertNull(entry(both).newValue("c", "70 or 80"))
        assertNull(entry(both).newValue("gone", "70"))
    }

    private fun asksToDelete(id: String) = ProposedAction.DeleteTransaction(id, asks = true)

    /** The coffee or the taxi, noted in the language of the sentence. */
    private fun named(said: String): Transaction = when {
        "กาแฟ" in said -> coffee.copy(memo = "กาแฟ")
        "ကော်ဖီ" in said -> coffee.copy(memo = "ကော်ဖီ")
        "แท็กซี่" in said -> taxi.copy(memo = "แท็กซี่")
        "တက္ကစီ" in said -> taxi.copy(memo = "တက္ကစီ")
        "coffee" in said.lowercase() -> coffee
        else -> taxi
    }

    private suspend fun ask(said: String, rows: List<Transaction> = both): ProposedAction.AboutSaved? = entry(rows).aboutSaved(said)

    private fun entry(rows: List<Transaction>) = AgentEntry(
        normaliser = NormaliserSource { null },
        reader = AgentReader(FakeLedger(rows)),
        categories = { Category.seed() },
        subCategories = { emptyList<SubCategory>() },
        groups = { emptyList() },
        hidesTotals = { false },
        now = { now },
    )

    private fun baht(whole: Long) = Satang.ofMinorUnits(whole * 100)

    private fun row(
        id: String,
        memo: String,
        baht: Long = 60,
        at: Instant = now,
        categoryId: String = "food",
        source: TransactionSource = TransactionSource.Manual,
        filedAt: Instant = at,
    ) = Transaction(
        id = id,
        occurredAtEpochMillis = at.toEpochMilliseconds(),
        amount = baht(baht),
        direction = Direction.Expense,
        categoryId = categoryId,
        counterparty = null,
        source = source,
        memo = memo,
        filedAt = filedAt.toEpochMilliseconds(),
    )
}
