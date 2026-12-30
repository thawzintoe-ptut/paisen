package com.ptut.expense.domain.agent

import com.ptut.expense.agent.NormaliserSource
import com.ptut.expense.agent.ProposedAction
import com.ptut.expense.agent.SpokenExpense
import com.ptut.expense.domain.Category
import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.SubCategory
import com.ptut.expense.domain.Transaction
import com.ptut.expense.domain.TransactionDraft
import com.ptut.expense.domain.TransactionSource
import com.ptut.expense.domain.categories.CategoryRepository
import com.ptut.expense.domain.categories.StoredCategories
import com.ptut.expense.domain.ledger.FakeLedger
import com.ptut.expense.domain.ledger.LedgerRepository
import com.ptut.expense.domain.ledger.LedgerSnapshot
import com.ptut.expense.domain.ledger.RecordTransactionUseCase
import com.ptut.expense.domain.ledger.UndoRecordTransactionUseCase
import com.ptut.expense.domain.shared.RecordingSharedRepository
import com.ptut.expense.domain.shared.SharedRepository
import com.ptut.expense.domain.usage.UsageEvent
import com.ptut.expense.domain.usage.UsageFlag
import com.ptut.expense.domain.usage.UsageKey
import com.ptut.expense.domain.usage.UsageLog
import com.ptut.expense.domain.usage.UsageSource
import com.ptut.expense.domain.usage.UsageValue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

class SpokenExpenseUseCasesTest {

    private val coffee = SpokenExpense(amount = "60", category = "coffee")
    private val ledger = SavingLedger()
    private val usage = CountedUsage()
    private var now = Instant.parse("2026-12-25T05:00:00Z")
    private var savesDirectly = true

    @Test
    fun aClearExpenseIsRecordedOnce() = runTest {
        val saved = assertIs<SpokenExpenseResult.Saved>(save()(coffee))

        val draft = ledger.recorded.single()
        assertEquals(Satang.ofMinorUnits(6_000), draft.amount)
        assertEquals("food", draft.categoryId)
        assertEquals("coffee", draft.memo)
        assertEquals(TransactionSource.Gemini, draft.source)
        assertEquals(SpokenExpenseResult.Saved("row1", Satang.ofMinorUnits(6_000), "Food & drink", noticeId = saved.noticeId), saved)
    }

    @Test
    fun theSameWordsWithinTenSecondsAreOneRow() = runTest {
        val save = save()
        val first = assertIs<SpokenExpenseResult.Saved>(save(coffee))

        now += 9.seconds
        assertEquals(first.copy(repeated = true), save(coffee))
        assertEquals(1, ledger.recorded.size)

        now += 2.seconds
        assertFalse(assertIs<SpokenExpenseResult.Saved>(save(coffee)).repeated)
        assertEquals(2, ledger.recorded.size)
    }

    @Test
    fun anotherAmountOrDayIsAnotherRow() = runTest {
        val save = save()

        save(coffee)
        save(coffee.copy(amount = "70"))
        save(coffee.copy(amount = "70", day = "2026-12-24"))

        assertEquals(3, ledger.recorded.size)
    }

    @Test
    fun todayByNameIsTheSameDayAsNone() = runTest {
        val save = save()

        save(coffee)
        save(coffee.copy(day = "2026-12-25"))

        assertEquals(1, ledger.recorded.size)
    }

    @Test
    fun theSameWordsInOtherCapitalsAreOneRow() = runTest {
        val save = save()

        save(coffee)
        save(coffee.copy(category = "Coffee"))

        assertEquals("coffee", ledger.recorded.single().memo)
    }

    @Test
    fun twoCallsAtOnceAreOneRow() = runTest {
        val gate = CompletableDeferred<Unit>()
        ledger.beforeWrite = { gate.await() }
        val save = save()

        val calls = List(2) { async { save(coffee) } }
        runCurrent()
        gate.complete(Unit)

        assertEquals(listOf(false, true), calls.map { assertIs<SpokenExpenseResult.Saved>(it.await()).repeated })
        assertEquals(1, ledger.recorded.size)
    }

    @Test
    fun twoExpensesSaidTwiceAreTwoRows() = runTest {
        val save = save()
        val taxi = SpokenExpense(amount = "100", category = "taxi")

        val answers = listOf(coffee, taxi, coffee, taxi).map { assertIs<SpokenExpenseResult.Saved>(save(it)) }

        assertEquals(listOf(false, false, true, true), answers.map { it.repeated })
        assertEquals(2, ledger.recorded.size)
    }

    @Test
    fun theSameUnclearWordsAreOneNotice() = runTest {
        val save = save()
        val coffees = coffee.copy(amount = "1.5k")

        val first = assertIs<SpokenExpenseResult.NeedsSheet>(save(coffees))
        val again = assertIs<SpokenExpenseResult.NeedsSheet>(save(coffees))
        val other = assertIs<SpokenExpenseResult.NeedsSheet>(save(coffee.copy(amount = "2k")))

        assertEquals(first.copy(repeated = true), again)
        assertFalse(other.repeated)
        assertTrue(other.noticeId != first.noticeId)
    }

    @Test
    fun aSaveTakesTheNoticeOfTheSameWordsLeftUnfinished() = runTest {
        var ready = false
        val save = save(TestCategories { if (ready) StoredCategories(Category.seed(), emptyList()) else awaitCancellation() })

        val unfinished = assertIs<SpokenExpenseResult.NeedsSheet>(save(coffee))
        ready = true
        val saved = assertIs<SpokenExpenseResult.Saved>(save(coffee))

        assertFalse(saved.repeated)
        assertEquals(unfinished.noticeId, saved.noticeId)
    }

    @Test
    fun aSavedExpenseSaidAgainNeedsNoCategories() = runTest {
        var ready = true
        val save = save(TestCategories { if (ready) StoredCategories(Category.seed(), emptyList()) else awaitCancellation() })

        save(coffee)
        ready = false

        assertTrue(assertIs<SpokenExpenseResult.Saved>(save(coffee)).repeated)
    }

    @Test
    fun aSaveNamesTheDayUnlessItIsToday() = runTest {
        val save = save()

        assertNull(assertIs<SpokenExpenseResult.Saved>(save(coffee)).day)
        assertEquals(LocalDate(2026, 12, 24), assertIs<SpokenExpenseResult.Saved>(save(coffee.copy(day = "2026-12-24"))).day)
    }

    @Test
    fun anUndoneExpenseCanBeSaidAgainAtOnce() = runTest {
        val save = save()
        val first = assertIs<SpokenExpenseResult.Saved>(save(coffee))

        undo()(first.transactionId)
        now += 3.seconds

        assertFalse(assertIs<SpokenExpenseResult.Saved>(save(coffee)).repeated)
        assertEquals(2, ledger.recorded.size)
    }

    @Test
    fun anUnclearExpenseRecordsNothing() = runTest {
        assertIs<SpokenExpenseResult.NeedsSheet>(save()(coffee.copy(amount = "1.5k")))

        assertTrue(ledger.recorded.isEmpty())
    }

    @Test
    fun everySheetIsMarkedAsFilledByGemini() = runTest {
        assertEquals(UsageSource.GeminiSheet, sheet(save()(coffee.copy(amount = "1.5k"))).source)
    }

    @Test
    fun withTheSwitchOffAClearExpenseOnlyFillsTheSheet() = runTest {
        savesDirectly = false

        val action = sheet(save()(coffee))

        assertEquals("food", action.categoryId)
        assertEquals(Satang.ofMinorUnits(6_000), action.amount)
        assertTrue(ledger.recorded.isEmpty())
    }

    @Test
    fun categoriesThatDoNotAnswerInThreeSecondsOpenTheSheet() = runTest {
        val action = sheet(save(TestCategories { awaitCancellation() })(coffee))

        assertEquals(coffeeWithNoCategory, action)
        assertEquals(3_000, testScheduler.currentTime)
    }

    @Test
    fun categoriesThatCannotBeReadOpenTheSheet() = runTest {
        assertEquals(coffeeWithNoCategory, sheet(save(TestCategories { error("disk") })(coffee)))
    }

    @Test
    fun anEmptyCategoryTableOpensTheSheet() = runTest {
        assertEquals(coffeeWithNoCategory, sheet(save(TestCategories { StoredCategories(emptyList(), emptyList()) })(coffee)))
    }

    @Test
    fun aWriteThatFailsSaysSoAndIsTriedAgainNextTime() = runTest {
        val save = save()
        ledger.beforeWrite = { error("disk full") }

        assertTrue(assertIs<SpokenExpenseResult.NeedsSheet>(save(coffee)).writeFailed)

        ledger.beforeWrite = {}
        assertFalse(assertIs<SpokenExpenseResult.Saved>(save(coffee)).repeated)
    }

    @Test
    fun aSaveIsCountedOnceAsGeminis() = runTest {
        val save = save()

        save(coffee)
        save(coffee)

        assertEquals(listOf<Pair<UsageEvent, Map<UsageKey, UsageValue>>>(UsageEvent.ExpenseAdded to mapOf(UsageKey.Source to UsageSource.Gemini)), usage.logged)
    }

    @Test
    fun undoTakesAnUntouchedRowOut() = runTest {
        val id = assertIs<SpokenExpenseResult.Saved>(save()(coffee)).transactionId

        assertEquals(SpokenUndo.Removed, undo()(id))
        assertTrue(ledger.rows().isEmpty())
    }

    @Test
    fun undoLeavesAnEditedRow() = runTest {
        val id = assertIs<SpokenExpenseResult.Saved>(save()(coffee)).transactionId
        ledger.edit(id)

        assertEquals(SpokenUndo.Changed, undo()(id))
        assertEquals(1, ledger.rows().size)
    }

    @Test
    fun undoLeavesARowAGroupHolds() = runTest {
        val id = assertIs<SpokenExpenseResult.Saved>(save()(coffee)).transactionId
        val shared = object : SharedRepository by RecordingSharedRepository() {
            override suspend fun isShared(transactionId: String) = transactionId == id
        }

        assertEquals(SpokenUndo.Changed, undo(shared)(id))
        assertEquals(1, ledger.rows().size)
    }

    @Test
    fun undoOfARowAlreadyGoneDoesNothing() = runTest {
        assertEquals(SpokenUndo.Gone, undo()("row1"))
    }

    @Test
    fun undoOfSeveralTakesOutAllOrNone() = runTest {
        val ids = listOf(coffee, SpokenExpense(amount = "85", category = "taxi")).map { assertIs<SpokenExpenseResult.Saved>(save()(it)).transactionId }
        ledger.edit(ids.last())

        assertEquals(SpokenUndo.Changed, undo()(ids))
        assertEquals(2, ledger.rows().size)
    }

    private val coffeeWithNoCategory = ProposedAction.AddTransaction(amount = Satang.ofMinorUnits(6_000), memo = "coffee", source = UsageSource.GeminiSheet)

    private fun sheet(result: SpokenExpenseResult) = assertIs<SpokenExpenseResult.NeedsSheet>(result).action

    private fun save(categories: CategoryRepository = TestCategories { StoredCategories(Category.seed(), emptyList()) }) = SaveSpokenExpenseUseCase(
        normaliser = NormaliserSource { null },
        categories = categories,
        ledger = ledger,
        record = RecordTransactionUseCase(ledger),
        savesDirectly = { savesDirectly },
        usage = usage,
        now = { now },
    )

    private fun undo(shared: SharedRepository? = null) = UndoSpokenExpenseUseCase(ledger, shared, UndoRecordTransactionUseCase(ledger))
}

/** Keeps what it is given as rows, so an undo or an edit finds them. */
private class SavingLedger(private val base: FakeLedger = FakeLedger()) : LedgerRepository by base {
    val recorded = mutableListOf<TransactionDraft>()
    var beforeWrite: suspend () -> Unit = {}

    override suspend fun record(draft: TransactionDraft): String {
        beforeWrite()
        recorded += draft
        val id = "row${recorded.size}"
        base.rewrite(
            rows() + Transaction(
                id = id,
                occurredAtEpochMillis = draft.occurredAtEpochMillis ?: 0,
                amount = draft.amount,
                direction = draft.direction,
                categoryId = draft.categoryId,
                counterparty = null,
                memo = draft.memo,
            ),
        )
        return id
    }

    fun edit(id: String) = base.rewrite(rows().map { if (it.id == id) it.copy(editedAt = 1) else it })

    fun rows(): List<Transaction> = (base.allTransactions.value as LedgerSnapshot.Rows).transactions
}

private class CountedUsage : UsageLog {
    val logged = mutableListOf<Pair<UsageEvent, Map<UsageKey, UsageValue>>>()

    override fun log(event: UsageEvent, flags: Map<UsageFlag, Boolean>) = log(event, emptyMap(), flags)

    override fun log(event: UsageEvent, values: Map<UsageKey, UsageValue>, flags: Map<UsageFlag, Boolean>) {
        logged += event to values
    }
}

private class TestCategories(private val read: suspend () -> StoredCategories) : CategoryRepository {
    override val categories get() = error("A direct save waits for the table")
    override val subCategories get() = error("A direct save waits for the table")

    override suspend fun stored(): StoredCategories = read()

    override suspend fun save(category: Category, subCategories: List<SubCategory>, removedSubCategoryIds: List<String>) = error("Not expected")

    override suspend fun saveSubCategory(subCategory: SubCategory) = error("Not expected")

    override suspend fun reorder(ordered: List<Category>) = error("Not expected")

    override suspend fun removeSubCategory(id: String) = error("Not expected")

    override suspend fun transactionCount(categoryId: String): Int = error("Not expected")

    override suspend fun shopRuleCount(categoryId: String): Int = error("Not expected")

    override suspend fun delete(categoryId: String, moveTo: String) = error("Not expected")
}
