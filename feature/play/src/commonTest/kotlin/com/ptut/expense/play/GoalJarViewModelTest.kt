package com.ptut.expense.play

import com.ptut.expense.ViewModelTest
import com.ptut.expense.domain.BangkokTime
import com.ptut.expense.domain.Category
import com.ptut.expense.domain.Direction
import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.Transaction
import com.ptut.expense.domain.TransactionDraft
import com.ptut.expense.domain.ledger.FakeLedger
import com.ptut.expense.domain.ledger.LedgerRepository
import com.ptut.expense.domain.ledger.ObserveTransactionsUseCase
import com.ptut.expense.domain.ledger.RecordTransactionUseCase
import com.ptut.expense.domain.ledger.UndoRecordTransactionUseCase
import com.ptut.expense.domain.play.ArchiveGoalUseCase
import com.ptut.expense.domain.play.CASH_ACCOUNT
import com.ptut.expense.domain.play.ChooseJarAccountUseCase
import com.ptut.expense.domain.play.DepositSource
import com.ptut.expense.domain.play.FakePlayBook
import com.ptut.expense.domain.play.Goal
import com.ptut.expense.domain.play.GoalDeposit
import com.ptut.expense.domain.play.ObserveGoalJarUseCase
import com.ptut.expense.domain.play.PutMoneyInUseCase
import com.ptut.expense.domain.play.RemoveSaidDepositUseCase
import com.ptut.expense.domain.play.SaveGoalUseCase
import com.ptut.expense.domain.today.GetHomeTodayUseCase
import com.ptut.expense.ui.ToastMessages
import com.ptut.expense.ui.ToastTone
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.minus
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.time.Clock
import kotlin.time.Instant

class GoalJarViewModelTest : ViewModelTest() {

    private val today = LocalDate(2026, 11, 25)
    private val goal = Goal("g1", "Chiang Mai", Satang(1_200_000), "THB", start = LocalDate(2026, 11, 1), createdAtEpochMillis = 0)

    private fun TestScope.jar(
        book: FakePlayBook,
        goalId: String? = "g1",
        name: String? = null,
        target: String? = null,
        rows: List<Transaction> = emptyList(),
        putIn: Boolean = false,
        recorder: Recorder = Recorder(FakeLedger(rows)),
        categories: List<Category> = Category.seed(),
        toasts: ToastMessages? = null,
        accounts: List<String>? = null,
    ): GoalJarViewModel {
        val ledger = ObserveTransactionsUseCase(recorder)
        val homeToday = GetHomeTodayUseCase(clockAt(today))
        val jar = GoalJarViewModel(
            goalId = goalId,
            name = name,
            target = target,
            observeJar = ObserveGoalJarUseCase(book, ledger, homeToday, evening),
            saveGoal = SaveGoalUseCase(book, homeToday, clockAt(today)),
            archiveGoal = ArchiveGoalUseCase(book, clockAt(today)),
            putMoneyIn = PutMoneyInUseCase(book, RecordTransactionUseCase(recorder)),
            undoRecord = UndoRecordTransactionUseCase(recorder),
            removeSaidDeposit = RemoveSaidDepositUseCase(book),
            categories = flowOf(categories),
            openPutIn = putIn,
            toasts = toasts,
            savingsAccounts = flowOf(accounts.orEmpty()),
            chooseAccount = accounts?.let { ChooseJarAccountUseCase(book) },
        )
        backgroundScope.launch { jar.uiState.collect {} }
        runCurrent()
        return jar
    }

    /** 20:00, after the hour the jar starts offering today's leftover. */
    private val evening = object : Clock {
        override fun now(): Instant = LocalDateTime(today.year, today.month, today.day, 20, 0).toInstant(BangkokTime)
    }

    private fun slipDeposit(id: String, day: LocalDate, minor: Long) = GoalDeposit(id, "g1", Satang(minor), day, atEpochMillis = minor, source = DepositSource.Slip, account = "••4821")

    @Test
    fun `a trip estimate opens the form filled and saving starts the jar today`() = runTest {
        val book = FakePlayBook()
        val jar = jar(book, goalId = null, name = "Chiang Mai", target = "1200.00")
        assertEquals(true, assertIs<GoalJarUiState.Editing>(jar.uiState.value).canSave)

        jar.save()
        runCurrent()

        val saved = book.goals.value.single()
        assertEquals(Satang(120_000), saved.target)
        assertEquals(today, saved.start)
        assertIs<GoalJarUiState.Jar>(jar.uiState.value)
    }

    @Test
    fun `an empty jar asks for the first money and lists nothing`() = runTest {
        val state = assertIs<GoalJarUiState.Jar>(jar(FakePlayBook(goals = listOf(goal))).uiState.value)

        assertEquals("Put the first money in and PaiSeN works out a weekly pace.", state.plan)
        assertEquals("0%", state.percent)
        assertEquals(emptyList(), state.deposits)
        assertNull(state.savesTo)
        assertNull(state.sheet)
    }

    @Test
    fun `deposits fill the jar and set the plan and list newest first`() = runTest {
        val book = FakePlayBook(
            goals = listOf(goal.copy(savingsAccount = "••4821")),
            deposits = listOf(slipDeposit("a", LocalDate(2026, 11, 1), 50_000), slipDeposit("b", LocalDate(2026, 11, 22), 22_000)),
        )

        val state = assertIs<GoalJarUiState.Jar>(jar(book).uiState.value)

        assertEquals("6%", state.percent)
        assertEquals("฿720 saved of ฿12,000", state.savedOf)
        assertEquals("฿11,280 to go. Save ฿180 a week and you're there by February.", state.plan)
        assertEquals(listOf("b", "a"), state.deposits.map { it.id })
        assertEquals("Moved to Savings ••4821", state.deposits.first().name)
        assertEquals("+฿220", state.deposits.first().amount)
        assertNull(state.savesTo)
    }

    /** A cash jar filled by I moved it is the same milestone as a saving that fills it from Add. */
    @Test
    fun `the move that fills the jar is a milestone`() = runTest {
        val toasts = ToastMessages()
        val almost = listOf(spendOn("s1", today, 1_150_000, category = "savings", direction = Direction.Saving))
        val jar = jar(FakePlayBook(goals = listOf(goal.copy(categoryId = "savings"))), rows = almost, putIn = true, toasts = toasts)

        jar.pick(Satang(50_000))
        jar.moved()
        runCurrent()

        val toast = toasts.messages.first()
        assertEquals(ToastTone.Milestone, toast.tone)
        assertEquals("Your jar is full: Chiang Mai", toast.text)
    }

    @Test
    fun `put money in saves a saving row in the jar's category and asks nothing about a bank`() = runTest {
        val recorder = Recorder(FakeLedger(emptyList()))
        val jar = jar(FakePlayBook(goals = listOf(goal.copy(categoryId = "savings"))), putIn = true, recorder = recorder)

        val sheet = assertIs<JarSheetUiModel.PutMoneyIn>(assertIs<GoalJarUiState.Jar>(jar.uiState.value).sheet)
        assertNull(sheet.openBank)
        assertEquals(listOf("It goes in your ledger under Savings. A slip you file there fills the jar too."), sheet.steps)
        assertEquals("Save ฿500 to Savings", sheet.moved)

        jar.moved()
        runCurrent()

        val draft = recorder.drafts.single()
        assertEquals(Direction.Saving, draft.direction)
        assertEquals("savings", draft.categoryId)
        assertEquals(Satang(50_000), draft.amount)
        assertEquals("Chiang Mai", draft.memo)
        assertNull(assertIs<GoalJarUiState.Jar>(jar.uiState.value).sheet)
    }

    @Test
    fun `money put in is said with an Undo that takes the row out`() = runTest {
        val recorder = Recorder(FakeLedger(emptyList()))
        val toasts = ToastMessages()
        val jar = jar(FakePlayBook(goals = listOf(goal.copy(categoryId = "savings"))), putIn = true, recorder = recorder, toasts = toasts)

        jar.moved()
        runCurrent()

        val toast = toasts.messages.first()
        assertEquals("฿500 went into your Chiang Mai jar", toast.text)
        toast.action!!.onAction()
        assertEquals(listOf("row1"), recorder.deleted)
    }

    @Test
    fun `a jar made before categories takes savings with its first money`() = runTest {
        val book = FakePlayBook(goals = listOf(goal))
        val jar = jar(book, putIn = true)

        jar.moved()
        runCurrent()

        assertEquals("savings", book.goals.value.single().categoryId)
    }

    @Test
    fun `saving rows in the jar's category from its start fill it and nothing else does`() = runTest {
        val rows = listOf(
            spendOn("s1", today, 30_000, category = "savings", direction = Direction.Saving),
            spendOn("early", LocalDate(2026, 10, 30), 10_000, category = "savings", direction = Direction.Saving),
            spendOn("food", today, 9_000),
        )
        val state = assertIs<GoalJarUiState.Jar>(jar(FakePlayBook(goals = listOf(goal.copy(categoryId = "savings"))), rows = rows).uiState.value)

        assertEquals("฿300 saved of ฿12,000", state.savedOf)
        val row = state.deposits.single()
        assertEquals("Saved to Savings", row.name)
        assertNull(row.remove)
    }

    @Test
    fun `the newest open jar takes a shared category and an archived one gives it back`() = runTest {
        val rows = listOf(spendOn("s1", today, 30_000, category = "savings", direction = Direction.Saving))
        val older = goal.copy(categoryId = "savings")
        val newer = goal.copy(id = "g2", name = "Phone", createdAtEpochMillis = 1, categoryId = "savings")

        val shared = assertIs<GoalJarUiState.Jar>(jar(FakePlayBook(goals = listOf(older, newer)), rows = rows).uiState.value)
        assertEquals("0%", shared.percent)

        val alone = assertIs<GoalJarUiState.Jar>(jar(FakePlayBook(goals = listOf(older, newer.copy(archivedAtEpochMillis = 2))), rows = rows).uiState.value)
        assertEquals("฿300 saved of ฿12,000", alone.savedOf)
    }

    @Test
    fun `a newer jar on the same category leaves the older jar what it already held`() = runTest {
        val rows = listOf(
            spendOn("before", LocalDate(2026, 11, 10), 30_000, category = "savings", direction = Direction.Saving),
            spendOn("after", today, 20_000, category = "savings", direction = Direction.Saving),
        )
        val older = goal.copy(categoryId = "savings")
        val newer = goal.copy(id = "g2", name = "Phone", start = LocalDate(2026, 11, 20), createdAtEpochMillis = 1, categoryId = "savings")
        val book = FakePlayBook(goals = listOf(older, newer))

        assertEquals("฿300 saved of ฿12,000", assertIs<GoalJarUiState.Jar>(jar(book, rows = rows).uiState.value).savedOf)
        assertEquals("฿200 saved of ฿12,000", assertIs<GoalJarUiState.Jar>(jar(book, goalId = "g2", rows = rows).uiState.value).savedOf)
    }

    @Test
    fun `a new jar fills from the saving category picked under fill from`() = runTest {
        val book = FakePlayBook()
        val phone = Category("phone", "Phone fund", "account_balance", Direction.Saving)
        val jar = jar(book, goalId = null, name = "Phone", target = "300", categories = Category.seed() + phone)

        val form = assertIs<GoalJarUiState.Editing>(jar.uiState.value)
        assertEquals(listOf("Savings", "Phone fund"), form.fillFrom.map { it.name })
        assertEquals(listOf(true, false), form.fillFrom.map { it.selected })

        jar.fillFrom("phone")
        jar.save()
        runCurrent()

        assertEquals("phone", book.goals.value.single().categoryId)
    }

    @Test
    fun `the leftover of today comes first among the amounts and a pick changes the step`() = runTest {
        val book = FakePlayBook(goals = listOf(goal.copy(savingsAccount = "••4821")))
        val fridays = (1..3).map { week -> spendOn("f$week", today.minus(week, DateTimeUnit.WEEK), 30_000) } + spendOn("today", today, 8_000)
        val jar = jar(book, rows = fridays, putIn = true)

        val sheet = assertIs<JarSheetUiModel.PutMoneyIn>(assertIs<GoalJarUiState.Jar>(jar.uiState.value).sheet)
        assertEquals(listOf("฿220 · today's leftover", "฿500"), sheet.choices.map { it.label })
        assertEquals("220", sheet.amount.whole)

        jar.pick(Satang(50_000))
        runCurrent()

        assertEquals("Save ฿500 to Savings", assertIs<JarSheetUiModel.PutMoneyIn>(assertIs<GoalJarUiState.Jar>(jar.uiState.value).sheet).moved)
    }

    @Test
    fun `a deposit you said you made can be taken out and a slip deposit cannot`() = runTest {
        val said = GoalDeposit("said:1", "g1", Satang(30_000), today, atEpochMillis = 2, source = DepositSource.Said)
        val book = FakePlayBook(goals = listOf(goal.copy(savingsAccount = CASH_ACCOUNT)), deposits = listOf(slipDeposit("slip:1", today, 50_000), said))
        val jar = jar(book)
        val rows = assertIs<GoalJarUiState.Jar>(jar.uiState.value).deposits
        assertEquals(listOf("Take out", null), rows.sortedBy { it.id }.map { it.remove })

        jar.remove("said:1")
        jar.remove("slip:1")
        runCurrent()

        assertEquals(listOf("slip:1"), book.deposits.value.map { it.id })
    }

    @Test
    fun `edit goal opens on the jar name and amount so Save works at once`() = runTest {
        val jar = jar(FakePlayBook(goals = listOf(goal)))

        jar.edit()
        runCurrent()

        val form = assertIs<GoalJarUiState.Editing>(jar.uiState.value)
        assertEquals("Chiang Mai", form.name)
        assertEquals("12000.00", form.target)
        assertEquals(true, form.canSave)
    }

    @Test
    fun `a jar already holding its amount says it is full`() = runTest {
        val book = FakePlayBook(goals = listOf(goal), deposits = listOf(slipDeposit("a", today, 1_200_000)))

        assertEquals("The jar is full.", assertIs<GoalJarUiState.Jar>(jar(book).uiState.value).plan)
    }

    @Test
    fun `a jar with no name or amount cannot be saved`() = runTest {
        val book = FakePlayBook()
        val jar = jar(book, goalId = null)
        jar.setName("Trip")
        runCurrent()

        assertEquals(false, assertIs<GoalJarUiState.Editing>(jar.uiState.value).canSave)
        jar.save()
        runCurrent()
        assertEquals(emptyList(), book.goals.value)
    }

    /** Reads like [FakeLedger] and keeps what Put money in records. */
    private class Recorder(private val inner: FakeLedger) : LedgerRepository by inner {
        val drafts = mutableListOf<TransactionDraft>()

        val deleted = mutableListOf<String>()

        override suspend fun record(draft: TransactionDraft): String {
            drafts += draft
            return "row${drafts.size}"
        }

        override suspend fun delete(transactionId: String) {
            deleted += transactionId
        }
    }

    @Test
    fun `put money in asks where you save first and only once`() = runTest {
        val book = FakePlayBook(goals = listOf(goal.copy(categoryId = "savings")))
        val jar = jar(book, putIn = true, accounts = listOf("Savings ••4821"))

        val where = assertIs<JarSheetUiModel.WhereSave>(assertIs<GoalJarUiState.Jar>(jar.uiState.value).sheet)
        assertEquals(listOf("Savings ••4821"), where.accounts.map { it.title })
        assertEquals(false, where.canUse)

        jar.pickAccount("Savings ••4821")
        jar.useAccount()
        runCurrent()

        assertEquals("Savings ••4821", book.goals.value.single().savingsAccount)
        val sheet = assertIs<JarSheetUiModel.PutMoneyIn>(assertIs<GoalJarUiState.Jar>(jar.uiState.value).sheet)
        assertEquals("Open K PLUS", sheet.openBank)
        assertEquals("I already moved it", sheet.moved)
        assertEquals("Move ฿500 to Savings ••4821 in K PLUS.", sheet.steps.first())
    }

    @Test
    fun `a jar kept as cash keeps the ledger save and no bank button`() = runTest {
        val book = FakePlayBook(goals = listOf(goal.copy(categoryId = "savings", savingsAccount = CASH_ACCOUNT)))
        val jar = jar(book, putIn = true, accounts = listOf("Savings ••4821"))

        val state = assertIs<GoalJarUiState.Jar>(jar.uiState.value)
        val sheet = assertIs<JarSheetUiModel.PutMoneyIn>(state.sheet)
        assertNull(sheet.openBank)
        assertEquals("Save ฿500 to Savings", sheet.moved)
        assertEquals("Saves as cash", state.savesTo)
    }
}
