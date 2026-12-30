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
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

class SavedExpenseTest {

    /** Noon in Bangkok. */
    private val now = Instant.parse("2026-12-27T05:00:00Z")
    private val taxi = SubCategory("taxi", "transport", "Taxi")

    @Test
    fun theOnlyRowWithThoseWordsIsOpenedWithTheNewAmount() = runTest {
        val rows = listOf(row("c", "coffee"), row("n", "noodles"))

        assertEquals(
            ProposedAction.EditTransaction("c", amount = baht(70)),
            change(rows, SpokenExpense(category = "Coffee"), SpokenExpense(amount = "70")),
        )
    }

    @Test
    fun wordsAroundTheNameDoNotHideIt() = runTest {
        val rows = listOf(row("c", "coffee with Mai"))

        assertEquals(asksToDelete("c"), delete(rows, SpokenExpense(category = "my coffee expense")))
    }

    @Test
    fun ofSeveralTheOneFromTodayIsMeant() = runTest {
        val rows = listOf(row("today", "coffee"), row("old", "coffee", at = now - 1.days), row("older", "coffee", at = now - 2.days))

        assertEquals(asksToDelete("today"), delete(rows, SpokenExpense(category = "coffee")))
    }

    @Test
    fun aDayAndAnAmountEachTellTwoRowsApart() = runTest {
        val rows = listOf(row("a", "taxi", 85), row("b", "taxi", 95), row("c", "taxi", 85, at = now - 1.days))

        assertEquals(asksToDelete("c"), delete(rows, SpokenExpense(category = "taxi", day = "yesterday")))
        assertEquals(asksToDelete("b"), delete(rows, SpokenExpense(category = "taxi", amount = "95 baht")))
    }

    @Test
    fun twoThatFitOpenHistorySearchingForThem() = runTest {
        val rows = listOf(row("a", "taxi", 85), row("b", "taxi", 95))

        assertEquals(ProposedAction.FindInHistory("taxi"), delete(rows, SpokenExpense(category = "taxi")))
        assertEquals(ProposedAction.FindInHistory("taxi"), change(rows, SpokenExpense(category = "taxi"), SpokenExpense(amount = "70")))
    }

    @Test
    fun noneThatFitOpensTheWholeHistory() = runTest {
        assertEquals(ProposedAction.FindInHistory(null), delete(listOf(row("a", "taxi")), SpokenExpense(category = "cinema")))
    }

    @Test
    fun aDetailThatCannotBeReadIsNotSkipped() = runTest {
        val rows = listOf(row("a", "taxi", 85))

        assertEquals(ProposedAction.FindInHistory("taxi"), delete(rows, SpokenExpense(category = "taxi", amount = "about 1.5k")))
        assertEquals(ProposedAction.FindInHistory("taxi"), delete(rows, SpokenExpense(category = "taxi", day = "last Friday")))
    }

    @Test
    fun aRowWithNoNoteIsFoundByItsCategoryOrSubCategory() = runTest {
        val rows = listOf(row("t", null, categoryId = "transport", subCategoryId = "taxi"), row("n", "noodles"))

        assertEquals(asksToDelete("t"), delete(rows, SpokenExpense(category = "taxi")))
        assertEquals(asksToDelete("t"), delete(rows, SpokenExpense(category = "Transport")))
    }

    @Test
    fun withNothingNamedItIsTheLastOneGeminiAdded() = runTest {
        val rows = listOf(
            row("byHand", "tea", source = TransactionSource.Manual, filedAt = now),
            row("saidLast", "taxi", at = now - 1.days, filedAt = now - 1.hours),
            row("saidFirst", "coffee", filedAt = now - 2.hours),
        )

        assertEquals(asksToDelete("saidLast"), delete(rows, SpokenExpense()))
        // "Money, delete the last one": the app was called, no expense was named.
        assertEquals(asksToDelete("saidLast"), delete(rows, SpokenExpense(category = "money")))
        assertEquals(ProposedAction.FindInHistory(null), delete(rows.take(1), SpokenExpense()))
    }

    @Test
    fun theLastOneSaidInWordsIsTheSameAsNamingNothing() = runTest {
        val rows = listOf(row("t", "taxi", filedAt = now - 1.hours), row("c", "coffee", filedAt = now - 2.hours))

        listOf("the last one", "last expense", "my expense", "latest", "ล่าสุด", "နောက်ဆုံး").forEach {
            assertEquals(asksToDelete("t"), delete(rows, SpokenExpense(category = it)), it)
        }
        assertEquals(asksToDelete("c"), delete(rows, SpokenExpense(category = "last coffee")))
        assertEquals(asksToDelete("s"), delete(rows + row("s", "7-11"), SpokenExpense(category = "7-11")))
    }

    @Test
    fun incomeIsNeverTakenForAnExpense() = runTest {
        val rows = listOf(row("i", "coffee refund", direction = Direction.Income))

        assertEquals(ProposedAction.FindInHistory(null), delete(rows, SpokenExpense(category = "coffee")))
    }

    @Test
    fun everythingSaidIsFilledInAndTheRestStaysAsItWas() = runTest {
        val at = now - 3.hours
        val rows = listOf(row("c", "coffee", at = at))

        assertEquals(
            ProposedAction.EditTransaction("c", categoryId = "transport", subCategoryId = "taxi", memo = "airport", occurredAtEpochMillis = (at - 1.days).toEpochMilliseconds()),
            change(rows, SpokenExpense(category = "coffee"), SpokenExpense(category = "taxi", note = " airport ", day = "yesterday")),
        )
    }

    @Test
    fun aRowMovedToTodayIsNotPutLaterThanNow() = runTest {
        val rows = listOf(row("c", "coffee", at = now - 1.days + 6.hours))

        assertEquals(
            ProposedAction.EditTransaction("c", occurredAtEpochMillis = now.toEpochMilliseconds()),
            change(rows, SpokenExpense(category = "coffee"), SpokenExpense(day = "today")),
        )
    }

    @Test
    fun aNewValueThatCannotBeReadIsLeftForThePerson() = runTest {
        val rows = listOf(row("c", "coffee"))

        assertEquals(ProposedAction.EditTransaction("c"), change(rows, SpokenExpense(category = "coffee"), SpokenExpense(amount = "5", currency = "USD")))
        assertEquals(ProposedAction.EditTransaction("c"), change(rows, SpokenExpense(category = "coffee"), SpokenExpense(category = "grocery shopping")))
    }

    @Test
    fun burmeseWordsFindTheRowTheyWereSavedWith() = runTest {
        val rows = listOf(row("c", "ကော်ဖီ"), row("t", "တက္ကစီ"))

        assertEquals(
            ProposedAction.EditTransaction("c", amount = baht(70)),
            change(rows, SpokenExpense(category = "ကော်ဖီ"), SpokenExpense(amount = "၇၀ ဘတ်")),
        )
    }

    private suspend fun change(rows: List<Transaction>, which: SpokenExpense, to: SpokenExpense) = entry(rows).changeExpense(which, to)

    private suspend fun delete(rows: List<Transaction>, which: SpokenExpense) = entry(rows).deleteExpense(which)

    private fun asksToDelete(id: String) = ProposedAction.DeleteTransaction(id, asks = true)

    private fun entry(rows: List<Transaction>) = AgentEntry(
        normaliser = NormaliserSource { null },
        reader = AgentReader(FakeLedger(rows)),
        categories = { Category.seed() },
        subCategories = { listOf(taxi) },
        groups = { emptyList() },
        hidesTotals = { false },
        now = { now },
    )

    private fun baht(whole: Long) = Satang.ofMinorUnits(whole * 100)

    private fun row(
        id: String,
        memo: String?,
        baht: Long = 60,
        at: Instant = now,
        categoryId: String = "food",
        subCategoryId: String? = null,
        direction: Direction = Direction.Expense,
        source: TransactionSource = TransactionSource.Gemini,
        filedAt: Instant = at,
    ) = Transaction(
        id = id,
        occurredAtEpochMillis = at.toEpochMilliseconds(),
        amount = baht(baht),
        direction = direction,
        categoryId = categoryId,
        subCategoryId = subCategoryId,
        counterparty = null,
        source = source,
        memo = memo,
        filedAt = filedAt.toEpochMilliseconds(),
    )
}
