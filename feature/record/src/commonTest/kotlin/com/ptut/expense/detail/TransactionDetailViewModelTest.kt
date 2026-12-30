package com.ptut.expense.detail

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import com.ptut.expense.ViewModelTest
import com.ptut.expense.domain.BangkokTime
import com.ptut.expense.domain.Direction
import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.SubCategory
import com.ptut.expense.domain.Transaction
import com.ptut.expense.domain.TransactionEdit
import com.ptut.expense.domain.TransactionSource
import com.ptut.expense.domain.ledger.DeleteTransactionUseCase
import com.ptut.expense.domain.ledger.FakeLedger
import com.ptut.expense.domain.ledger.LedgerRepository
import com.ptut.expense.domain.ledger.ObserveTransactionsUseCase
import com.ptut.expense.domain.ledger.UndoDeleteTransactionUseCase
import com.ptut.expense.domain.ledger.rows
import com.ptut.expense.domain.record.ObserveFilingRulesUseCase
import com.ptut.expense.domain.record.ObserveShareOptionsUseCase
import com.ptut.expense.domain.record.SetPlannedUseCase
import com.ptut.expense.domain.rules.RememberedMerchant
import com.ptut.expense.domain.rules.RuleRepository
import com.ptut.expense.domain.settings.AppSettings
import com.ptut.expense.domain.settings.appSettings
import com.ptut.expense.domain.shared.ExpenseDraft
import com.ptut.expense.domain.shared.GroupType
import com.ptut.expense.domain.shared.Member
import com.ptut.expense.domain.shared.NewMember
import com.ptut.expense.domain.shared.PaymentDraft
import com.ptut.expense.domain.shared.Rate
import com.ptut.expense.domain.shared.RepeatRule
import com.ptut.expense.domain.shared.Share
import com.ptut.expense.domain.shared.SharedExpense
import com.ptut.expense.domain.shared.SharedGroup
import com.ptut.expense.domain.shared.SharedRepository
import com.ptut.expense.domain.shared.SharedSnapshot
import com.ptut.expense.domain.shared.SplitMode
import com.ptut.expense.domain.shared.TitleChange
import com.ptut.expense.domain.shared.TransactionSeed
import com.ptut.expense.domain.today.OpenGeminiRowUseCase
import com.ptut.expense.ui.MetaField
import com.ptut.expense.ui.ToastMessages
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * A Wednesday. The fixture below falls on Friday 14 August, which puts it inside this month and
 * outside this week — the case #52 names as the trap in the copy.
 */
private val today = LocalDateTime(2026, 8, 19, 9, 0).toInstant(BangkokTime)

private val fixedClock = object : Clock {
    override fun now(): Instant = today
}

/** Builds the record over this file's fakes, as Koin builds it over the app's graph. */
private fun TransactionDetailViewModel(
    transactionId: String,
    ledger: LedgerRepository,
    toasts: ToastMessages,
    subCategories: List<SubCategory> = emptyList(),
    rules: RuleRepository? = null,
    offersPlanned: Boolean = false,
    clock: Clock = Clock.System,
    shared: SharedRepository? = null,
    settings: AppSettings? = null,
    asksToDelete: Boolean = false,
    savedState: SavedStateHandle = SavedStateHandle(),
): TransactionDetailViewModel = TransactionDetailViewModel(
    transactionId = transactionId,
    asksToDelete = asksToDelete,
    savedState = savedState,
    observeTransactions = ObserveTransactionsUseCase(ledger),
    toasts = toasts,
    subCategories = subCategories,
    filingRules = ObserveFilingRulesUseCase(rules),
    offersPlanned = offersPlanned,
    clock = clock,
    shareOptions = ObserveShareOptionsUseCase(shared),
    setPlannedUseCase = SetPlannedUseCase(ledger),
    deleteTransaction = DeleteTransactionUseCase(ledger, shared),
    undoDelete = UndoDeleteTransactionUseCase(ledger, shared),
    openGeminiRow = OpenGeminiRowUseCase(settings),
)

class TransactionDetailViewModelTest : ViewModelTest() {

    @Test
    fun `opened to delete it asks at once and deletes nothing and does not ask again when restored`() = runTest {
        val savedState = SavedStateHandle()
        val ledger = FakeLedger(listOf(filedSlip))
        TransactionDetailViewModel(filedSlip.id, ledger, ToastMessages(), asksToDelete = true, savedState = savedState).uiState.test {
            runCurrent()
            assertTrue((expectMostRecentItem() as TransactionDetailUiState.Loaded).confirmingDelete)
            assertEquals(listOf(filedSlip), ledger.allTransactions.value.rows())
            cancelAndIgnoreRemainingEvents()
        }

        TransactionDetailViewModel(filedSlip.id, ledger, ToastMessages(), asksToDelete = true, savedState = savedState).uiState.test {
            runCurrent()
            assertFalse((expectMostRecentItem() as TransactionDetailUiState.Loaded).confirmingDelete)
            cancelAndIgnoreRemainingEvents()
        }
    }

    /**
     * The bug the seam was hiding. A ledger that has answered and holds nothing is not a ledger
     * that has not answered — delete the only transaction (#52), come back through a restored
     * back stack, and the record is genuinely gone rather than still loading.
     */
    @Test
    fun `an answered ledger holding nothing reads as missing rather than loading`() = runTest {
        val answeredAndEmpty = FakeLedger(emptyList())

        TransactionDetailViewModel("t1", answeredAndEmpty, ToastMessages()).uiState.test {
            assertEquals(TransactionDetailUiState.Loading, awaitItem())
            assertEquals(TransactionDetailUiState.Missing, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    /**
     * A cold open, before Room has produced a first result. The pair with the test above is the
     * whole point of the seam: this one must not say "gone", and that one must.
     */
    @Test
    fun `a ledger that has not answered yet stays loading`() = runTest {
        val neverAnswered = FakeLedger.unanswered()

        TransactionDetailViewModel("t1", neverAnswered, ToastMessages()).uiState.test {
            assertEquals(TransactionDetailUiState.Loading, awaitItem())
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
    }

    /**
     * A row tapped in Home or Ledger is already in the ledger, so the record draws on the first
     * frame. A Loading frame first would leave the row's circle nothing to grow into.
     */
    @Test
    fun `a row the ledger already holds is loaded from the first frame`() = runTest {
        TransactionDetailViewModel(filedSlip.id, FakeLedger(listOf(filedSlip)), ToastMessages()).uiState.test {
            assertTrue(awaitItem() is TransactionDetailUiState.Loaded)
            cancelAndIgnoreRemainingEvents()
        }
    }

    /**
     * A ledger with rows but not this one. Restoring a back stack after #52 deleted the row is
     * the real path here, and a blank record under a live Delete button would offer to delete
     * something that is already gone.
     */
    @Test
    fun `an id nothing answers to reads as missing`() = runTest {
        TransactionDetailViewModel("gone", FakeLedger(listOf(filedSlip)), ToastMessages()).uiState.test {
            assertEquals(TransactionDetailUiState.Loading, awaitItem())
            assertEquals(TransactionDetailUiState.Missing, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    /**
     * FR-12's correction had nowhere to live once rev 5 took the shops screen away. The record
     * names the rule that filed it and leads to the one screen that may change it.
     */
    @Test
    fun `a row a rule filed offers the way to correct that rule`() = runTest {
        val rule = RememberedMerchant("r1", "Foodland Rama IV", "groceries", slipCount = 12)

        loaded(filedSlip.copy(ruleId = "r1"), rules = listOf(rule)) { state ->
            assertEquals("Foodland Rama IV", state.shopRule?.shop)
            assertEquals("Groceries", state.shopRule?.filesUnder)
        }
    }

    /** A shop the app was never taught has no rule, so there is nothing to correct. */
    @Test
    fun `a row no rule filed offers nothing to correct`() = runTest {
        loaded(filedSlip, rules = emptyList()) { state ->
            assertNull(state.shopRule)
        }
    }

    /** The engine matches on a trimmed lowercase key, and so does the record. */
    @Test
    fun `the rule is found however the slip printed the name`() = runTest {
        val rule = RememberedMerchant("r1", "  foodland rama iv ", "groceries", slipCount = 3)

        loaded(filedSlip, rules = listOf(rule)) { state ->
            assertEquals("Foodland Rama IV stays sorted into Groceries. Only this one purchase is removed.", state.ruleFooter)
        }
    }

    @Test
    fun `the record maps to every line the screen draws`() = runTest {
        loaded(filedSlip) { state ->
            assertEquals("Foodland Rama IV", state.merchant)
            // No sign: the amount's colour says whether the money went out or came in.
            assertEquals("฿", state.amount.symbol)
            assertEquals("642", state.amount.whole)
            assertEquals(".50", state.amount.fraction)
            assertEquals("local_grocery_store", state.categoryIcon)

            assertEquals(
                listOf(MetaField.Category, MetaField.Date, MetaField.Source, MetaField.Reference),
                state.rows.map { it.field },
            )
            assertEquals(
                listOf("Groceries", "Fri 14 Aug, 18:30", "K PLUS slip", "0138K4"),
                state.rows.map { it.value },
            )
        }
    }

    @Test
    fun `the category row names the sub-category beside its parent`() = runTest {
        loaded(
            filedSlip.copy(subCategoryId = "supermarket"),
            subCategories = listOf(SubCategory("supermarket", "groceries", "Supermarket")),
        ) { state ->
            assertEquals("Groceries › Supermarket", state.rows.single { it.field == MetaField.Category }.value)
        }
    }

    /** An auto-filed row somebody later corrected is still auto-filed — two facts, two clauses. */
    @Test
    fun `an edited row keeps where it came from and names the correction`() = runTest {
        val corrected = filedSlip.copy(
            editedAt = LocalDateTime(2026, 8, 15, 9, 5).toInstant(BangkokTime).toEpochMilliseconds(),
        )

        loaded(corrected) { state ->
            assertEquals(
                "K PLUS slip · edited 15 Aug",
                state.rows.single { it.field == MetaField.Source }.value,
            )
        }
    }

    /**
     * The table drops a deleted category's link and keeps the spending, so a row really can
     * arrive here with none. Naming the absence beats an empty line where a word should be.
     */
    @Test
    fun `a category that is gone leaves the row uncategorised rather than blank`() = runTest {
        loaded(filedSlip.copy(categoryId = null)) { state ->
            assertEquals("Uncategorised", state.rows.single { it.field == MetaField.Category }.value)
            assertEquals("more_horiz", state.categoryIcon)
        }
    }

    /** NFR-4 deletes the picture once the row is durable, so the sheet has to say it before the tap. */
    @Test
    fun `the sheet names the slip image that is gone`() = runTest {
        loaded(filedSlip) { state ->
            assertEquals("The slip image for this transaction was already deleted.", state.imageNote)
        }
    }

    @Test
    fun `the sheet names the money and the totals it moves`() = runTest {
        loaded(filedSlip) { state ->
            assertEquals("฿642.50 comes off this month.", state.deleteMoves)
        }
    }

    @Test
    fun `the sheet names all three totals for a row filed today`() = runTest {
        loaded(filedSlip.on(2026, 8, 19)) { state ->
            assertEquals("฿642.50 comes off today, this week and this month.", state.deleteMoves)
        }
    }

    @Test
    fun `the sheet says so when no total moves`() = runTest {
        loaded(filedSlip.on(2026, 7, 30)) { state ->
            assertEquals(
                "฿642.50 comes off your history. Today, this week and this month do not change.",
                state.deleteMoves,
            )
        }
    }

    /** FR-12, and the reason the footer exists: people assume delete undoes the learning too. */
    @Test
    fun `the footer promises the shop rule outlives the row`() = runTest {
        val rule = RememberedMerchant("r1", "Foodland Rama IV", "groceries", slipCount = 12)

        loaded(filedSlip, rules = listOf(rule)) { state ->
            assertEquals("Foodland Rama IV stays sorted into Groceries. Only this one purchase is removed.", state.ruleFooter)
        }
    }

    /**
     * A row nobody imported has no slip and taught no rule, so both promises change. Claiming a
     * deleted picture or a surviving shop rule here would be a confident wrong answer about
     * the reader's own data — on the screen whose next action is destructive.
     */
    @Test
    fun `a row added by hand promises nothing about a slip or a rule`() = runTest {
        val byHand = filedSlip.copy(
            source = TransactionSource.Manual,
            counterparty = null,
            reference = null,
        )

        loaded(byHand) { state ->
            assertEquals("Groceries", state.merchant)
            assertEquals("Added by hand", state.rows.single { it.field == MetaField.Source }.value)
            assertEquals("—", state.rows.single { it.field == MetaField.Reference }.value)
            assertNull(state.imageNote)
            assertEquals("฿642.50 comes off this month.", state.deleteMoves)
            assertEquals(
                "Only this row goes. Nothing added by hand teaches a shop rule.",
                state.ruleFooter,
            )
        }
    }

    @Test
    fun `a row Gemini added says so and never says by hand`() = runTest {
        val fromGemini = filedSlip.copy(source = TransactionSource.Gemini, counterparty = null, reference = null)

        loaded(fromGemini) { state ->
            assertEquals("Added with Gemini", state.rows.single { it.field == MetaField.Source }.value)
            assertNull(state.imageNote)
            assertEquals("Only this one purchase is removed.", state.ruleFooter)
        }
    }

    @Test
    fun `a row Gemini added asks to be checked until it is corrected`() = runTest {
        val fromGemini = filedSlip.copy(source = TransactionSource.Gemini)

        loaded(fromGemini) { assertTrue(it.asksToCheck) }
        loaded(fromGemini.copy(editedAt = 1L)) { assertFalse(it.asksToCheck) }
        loaded(filedSlip) { assertFalse(it.asksToCheck) }
    }

    @Test
    fun `opening a row is remembered only when Gemini added it`() = runTest {
        val settings = appSettings()
        val rows = FakeLedger(listOf(filedSlip.copy(id = "gemini", source = TransactionSource.Gemini), filedSlip.copy(id = "slip")))

        TransactionDetailViewModel("gemini", rows, ToastMessages(), settings = settings)
        TransactionDetailViewModel("slip", rows, ToastMessages(), settings = settings)
        runCurrent()

        assertEquals(setOf("gemini"), settings.choices.value.openedGeminiRows)
    }

    /**
     * The screen observes rather than reads once, so #52 deleting the row from the step after
     * this one reaches it. A holder that had taken a snapshot would keep drawing a live Delete
     * button over a record that no longer exists.
     */
    @Test
    fun `a row that goes while the screen is open turns it to missing`() = runTest {
        val other = filedSlip.copy(id = "t2", counterparty = "Café Amazon")
        val ledger = FakeLedger(listOf(filedSlip, other))

        TransactionDetailViewModel(filedSlip.id, ledger, ToastMessages()).uiState.test {
            assertTrue(awaitLoaded() is TransactionDetailUiState.Loaded)

            ledger.rewrite(listOf(other))

            assertEquals(TransactionDetailUiState.Missing, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    /**
     * The card sets the amount in three sizes, so TalkBack would otherwise read it as three
     * separate figures — and "−" as "dash". One sentence carries the whole card instead.
     */
    @Test
    fun `the card is spoken as one sentence rather than three figures`() = runTest {
        loaded(filedSlip) { state ->
            assertEquals("Foodland Rama IV, 642.50 baht spent", state.spoken)
        }
    }

    private suspend fun loaded(
        transaction: Transaction,
        rules: List<RememberedMerchant> = emptyList(),
        subCategories: List<SubCategory> = emptyList(),
        assert: (TransactionDetailUiState.Loaded) -> Unit,
    ) = TransactionDetailViewModel(
        transactionId = transaction.id,
        ledger = FakeLedger(listOf(transaction)),
        toasts = ToastMessages(),
        subCategories = subCategories,
        clock = fixedClock,
        rules = StaticRules(rules),
    ).uiState.test {
        var state = awaitItem()
        while (state == TransactionDetailUiState.Loading) state = awaitItem()
        assertTrue(state is TransactionDetailUiState.Loaded, "still $state")
        assert(state)
        cancelAndIgnoreRemainingEvents()
    }

    /**
     * FR-21. Delete is one tap away from a total nobody can see is wrong, so the tap asks first
     * and the ledger is not touched until the answer comes back.
     */
    @Test
    fun `the Planned switch marks the row and shows it marked`() = runTest {
        val ledger = FakeLedger(listOf(filedSlip))
        val viewModel = TransactionDetailViewModel(transactionId = filedSlip.id, ledger = ledger, toasts = ToastMessages(), clock = fixedClock, offersPlanned = true)

        viewModel.uiState.test {
            val before = awaitLoaded()
            assertTrue(before.offersPlanned)
            assertFalse(before.planned)

            viewModel.setPlanned(true)

            assertTrue(awaitItem().loaded().planned)
            cancelAndIgnoreRemainingEvents()
        }
        assertTrue(ledger.allTransactions.value.rows().single().planned)
    }

    @Test
    fun `asking to delete raises the dialog and leaves the row alone`() = runTest {
        val ledger = FakeLedger(listOf(filedSlip))
        val viewModel = viewModel(ledger)

        viewModel.uiState.test {
            awaitLoaded()
            viewModel.askToDelete()
            assertTrue(awaitItem().loaded().confirmingDelete)
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(listOf(filedSlip), ledger.allTransactions.value.rows())
    }

    /** The calm option describes the outcome, and the outcome is that nothing happens. */
    @Test
    fun `keeping it closes the dialog and deletes nothing`() = runTest {
        val ledger = FakeLedger(listOf(filedSlip))
        val viewModel = viewModel(ledger)

        viewModel.uiState.test {
            awaitLoaded()
            viewModel.askToDelete()
            awaitItem()
            viewModel.keepIt()
            assertFalse(awaitItem().loaded().confirmingDelete)
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(listOf(filedSlip), ledger.allTransactions.value.rows())
    }

    @Test
    fun `confirming removes the row and offers it back`() = runTest {
        val ledger = FakeLedger(listOf(filedSlip))
        val toasts = ToastMessages()
        val viewModel = viewModel(ledger, toasts)

        toasts.messages.test {
            viewModel.uiState.test {
                awaitLoaded()
                cancelAndIgnoreRemainingEvents()
            }
            viewModel.confirmDelete()
            runCurrent()

            assertEquals(emptyList<Transaction>(), ledger.allTransactions.value.rows())
            val toast = awaitItem()
            assertEquals("Deleted Foodland Rama IV", toast.text)
            assertEquals("Undo", toast.action?.label)
        }
    }

    /**
     * The shell pops on this, so it must not be true before the row is actually gone and the undo
     * is actually offered. Popping first would destroy this holder and cancel both mid-flight.
     */
    @Test
    fun `the screen is told to leave only once the row is gone and the undo is out`() = runTest {
        val ledger = FakeLedger(listOf(filedSlip))
        val toasts = ToastMessages()
        val viewModel = viewModel(ledger, toasts)

        toasts.messages.test {
            viewModel.uiState.test {
                awaitLoaded()
                cancelAndIgnoreRemainingEvents()
            }
            assertFalse(viewModel.isDeleted.value, "the screen was told to leave before the tap")

            viewModel.confirmDelete()
            runCurrent()

            assertEquals(emptyList<Transaction>(), ledger.allTransactions.value.rows())
            assertEquals("Undo", awaitItem().action?.label)
            assertTrue(viewModel.isDeleted.value, "the screen was never told the row had gone")
        }
    }

    /** The whole point of the window: the record comes back, category and all, not a copy of it. */
    @Test
    fun `undo puts the same row back`() = runTest {
        val ledger = FakeLedger(listOf(filedSlip))
        val toasts = ToastMessages()
        val viewModel = viewModel(ledger, toasts)

        toasts.messages.test {
            viewModel.uiState.test {
                awaitLoaded()
                cancelAndIgnoreRemainingEvents()
            }
            viewModel.confirmDelete()
            runCurrent()

            awaitItem().action!!.onAction()
            runCurrent()

            assertEquals(listOf(filedSlip), ledger.allTransactions.value.rows())
        }
    }

    @Test
    fun `a group copy that cannot be removed still deletes the row and leaves the screen`() = runTest {
        val ledger = FakeLedger(listOf(filedSlip))
        val toasts = ToastMessages()
        val viewModel = TransactionDetailViewModel(
            transactionId = filedSlip.id,
            ledger = ledger,
            toasts = toasts,
            clock = fixedClock,
            shared = UnreachableGroup(linkedTo = filedSlip.id),
        )

        toasts.messages.test {
            viewModel.uiState.test {
                awaitLoaded()
                cancelAndIgnoreRemainingEvents()
            }
            viewModel.confirmDelete()
            runCurrent()

            assertEquals(emptyList<Transaction>(), ledger.allTransactions.value.rows())
            assertEquals("Deleted Foodland Rama IV", awaitItem().text)
            assertTrue(viewModel.isDeleted.value)
        }
    }

    @Test
    fun `unticking also remove keeps the ask open with the box clear`() = runTest {
        val viewModel = TransactionDetailViewModel(
            transactionId = filedSlip.id,
            ledger = FakeLedger(listOf(filedSlip)),
            toasts = ToastMessages(),
            clock = fixedClock,
        )

        viewModel.uiState.test {
            awaitLoaded()
            viewModel.askToDelete()
            viewModel.setAlsoRemove(false)
            var state = awaitItem().loaded()
            while (state.alsoRemoveFromGroup) state = awaitItem().loaded()
            assertTrue(state.confirmingDelete)
            cancelAndIgnoreRemainingEvents()
        }
    }

    private fun viewModel(ledger: FakeLedger, toasts: ToastMessages = ToastMessages()) =
        TransactionDetailViewModel(
            transactionId = filedSlip.id,
            ledger = ledger,
            toasts = toasts,
            clock = fixedClock,
        )

    private suspend fun ReceiveTurbine<TransactionDetailUiState>.awaitLoaded(): TransactionDetailUiState.Loaded {
        var state = awaitItem()
        while (state == TransactionDetailUiState.Loading) state = awaitItem()
        return state.loaded()
    }

    private fun TransactionDetailUiState.loaded(): TransactionDetailUiState.Loaded {
        assertTrue(this is TransactionDetailUiState.Loaded, "still $this")
        return this
    }

    private fun Transaction.on(year: Int, month: Int, day: Int) = copy(
        occurredAtEpochMillis = LocalDateTime(year, month, day, 18, 30)
            .toInstant(BangkokTime)
            .toEpochMilliseconds(),
    )

    private val filedSlip = Transaction(
        id = "t1",
        occurredAtEpochMillis = LocalDateTime(2026, 8, 14, 18, 30)
            .toInstant(BangkokTime)
            .toEpochMilliseconds(),
        amount = Satang(64_250),
        direction = Direction.Expense,
        categoryId = "groceries",
        counterparty = "Foodland Rama IV",
        source = TransactionSource.Scan,
        reference = "0138K4",
    )
}

/** The record only reads rules; a write from here would be the screen reaching past its job. */
private class StaticRules(held: List<RememberedMerchant>) : RuleRepository {
    override val rules: StateFlow<List<RememberedMerchant>> = MutableStateFlow(held)

    override suspend fun recategorise(id: String, categoryId: String): Unit =
        error("The record never changes a rule; the shop rule screen does")

    override suspend fun forget(id: String): Unit =
        error("The record never forgets a rule; the shop rule screen does")

    override suspend fun rename(id: String, displayName: String?): Unit =
        error("The record never names a rule; the shop rule screen does")
}

/** One group holding a copy of the row, which can be read but never removed, as offline. */
private class UnreachableGroup(linkedTo: String) : SharedRepository {
    private val group = SharedGroup(
        id = "g1",
        name = "Flat 12",
        type = GroupType.Flat,
        icon = "home",
        simplifyDebts = true,
        createdAtEpochMillis = 0,
        meMemberId = "me",
        members = listOf(Member("me", "g1", "Ko Ko", personId = null)),
    )
    private val expense = SharedExpense(
        id = "e1", versionId = "e1-v1", version = 1, groupId = "g1", description = "Groceries", occurredAtEpochMillis = 0,
        categoryId = null, subCategoryId = null, note = null, currency = "THB", amountMinor = 64_250, rate = null,
        satang = Satang(64_250), payerMemberId = "me", splitMode = SplitMode.Equally, shares = listOf(Share("me", 1, 64_250, Satang(64_250))),
        authorMemberId = "me", createdAtEpochMillis = 0, removed = false,
    )

    override val snapshot: StateFlow<SharedSnapshot> = MutableStateFlow(
        SharedSnapshot(groups = listOf(group), people = emptyList(), expenseVersions = listOf(expense), payments = emptyList(), links = mapOf("e1" to linkedTo)),
    )

    override suspend fun removeExpense(expenseId: String) = error("offline")

    override suspend fun followTransaction(transactionId: String, before: TransactionEdit, titleChange: TitleChange?) = unused()
    override suspend fun createGroup(name: String, type: GroupType, icon: String, members: List<NewMember>, currency: String): String = unused()
    override suspend fun addMembers(groupId: String, members: List<NewMember>) = unused()
    override suspend fun setSimplifyDebts(groupId: String, on: Boolean) = unused()
    override suspend fun setPromptPay(groupId: String, promptPayId: String?) = unused()
    override suspend fun editGroup(groupId: String, name: String, type: GroupType, icon: String) = unused()
    override suspend fun deleteGroup(groupId: String) = unused()
    override suspend fun setPersonArchived(personId: String, archived: Boolean) = unused()
    override suspend fun removeMember(groupId: String, memberId: String) = unused()
    override suspend fun saveExpense(draft: ExpenseDraft): String = unused()
    override suspend fun recordPayment(draft: PaymentDraft): String = unused()
    override suspend fun transactionSeed(transactionId: String): TransactionSeed? = unused()
    override suspend fun removePayment(paymentId: String) = unused()
    override suspend fun putBackPayment(paymentId: String) = unused()
    override suspend fun restoreExpense(expenseId: String) = unused()
    override suspend fun relink(expenseId: String, transactionId: String) = unused()
    override suspend fun saveRepeat(rule: RepeatRule): String = unused()
    override suspend fun stopRepeat(ruleId: String) = unused()
    override suspend fun setRepeatReminder(ruleId: String, on: Boolean) = unused()
    override suspend fun addDueRepeats(today: LocalDate): Int = unused()
    override suspend fun lastRate(currency: String, into: String): Rate? = unused()
    override suspend fun markSeen(groupId: String, atEpochMillis: Long) = unused()

    private fun unused(): Nothing = error("The record only removes a group copy")
}
