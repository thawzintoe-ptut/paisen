package com.ptut.expense.review

import app.cash.turbine.test
import com.ptut.expense.ViewModelTest
import com.ptut.expense.domain.BangkokTime
import com.ptut.expense.domain.Category
import com.ptut.expense.domain.Direction
import com.ptut.expense.domain.ImportRun
import com.ptut.expense.domain.QueuedSlip
import com.ptut.expense.domain.ReviewReason
import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.Transaction
import com.ptut.expense.domain.TransactionDraft
import com.ptut.expense.domain.TransactionEdit
import com.ptut.expense.domain.TransactionSource
import com.ptut.expense.domain.ledger.LedgerRepository
import com.ptut.expense.domain.ledger.LedgerSnapshot
import com.ptut.expense.domain.ledger.ObserveTransactionsUseCase
import com.ptut.expense.domain.play.FakePlayBook
import com.ptut.expense.domain.play.ObservePlayOnUseCase
import com.ptut.expense.domain.play.ObserveTodayPlayUseCase
import com.ptut.expense.domain.play.PlayGate
import com.ptut.expense.domain.play.StampKind
import com.ptut.expense.domain.settings.AppChoices
import com.ptut.expense.domain.settings.ObserveAppChoicesUseCase
import com.ptut.expense.domain.settings.appSettings
import com.ptut.expense.domain.shared.SlipDebt
import com.ptut.expense.domain.slip.ConfirmSlipUseCase
import com.ptut.expense.domain.slip.ConfirmUndo
import com.ptut.expense.domain.slip.ConfirmedSlip
import com.ptut.expense.domain.slip.DiscardSlipWithUndoUseCase
import com.ptut.expense.domain.slip.FindSlipDebtsUseCase
import com.ptut.expense.domain.slip.ImportStore
import com.ptut.expense.domain.slip.ObserveQueuedSlipsUseCase
import com.ptut.expense.domain.slip.QueuedSlipEntry
import com.ptut.expense.domain.slip.UndoConfirmSlipUseCase
import com.ptut.expense.domain.today.GetHomeTodayUseCase
import com.ptut.expense.importer.FakeSlipSource
import com.ptut.expense.importer.FakeSlipTextReader
import com.ptut.expense.importer.InMemoryImportStore
import com.ptut.expense.importer.SlipDiscards
import com.ptut.expense.importer.SlipImporter
import com.ptut.expense.ui.DisplayAmount
import com.ptut.expense.ui.ToastMessages
import com.ptut.expense.ui.ToastTone
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

class ReviewViewModelTest : ViewModelTest() {

    private val now = LocalDateTime(2026, 8, 14, 19, 41).toInstant(BangkokTime)

    @Test
    fun `an unread amount reads not counted and never a number and never a zero`() = runTest {
        val viewModel = viewModel(listOf(slip("q1", amount = null)))

        viewModel.uiState.test {
            val state = awaitItem().takeIf { it.slips.isNotEmpty() } ?: awaitItem()

            assertEquals(DisplayAmount.NotCounted, state.slips.single().amount)
        }
    }

    @Test
    fun `a slip the reader could count carries the exact amount`() = runTest {
        val viewModel = viewModel(listOf(slip("q1", amount = Satang(48_500))))

        viewModel.uiState.test {
            val state = awaitItem().takeIf { it.slips.isNotEmpty() } ?: awaitItem()

            assertEquals(DisplayAmount.Exact(Satang(48_500)), state.slips.single().amount)
        }
    }

    @Test
    fun `the card carries no domain object and only the strings the screen can draw`() = runTest {
        val viewModel = viewModel(listOf(slip("q1", amount = null, merchant = "SHOPEEPAY")))

        viewModel.uiState.test {
            val card = (awaitItem().takeIf { it.slips.isNotEmpty() } ?: awaitItem()).slips.single()

            assertEquals("q1", card.id)
            assertEquals("SHOPEEPAY", card.merchant)
            assertEquals("14 Aug 19:41 · ref 0142K9", card.meta)
            assertEquals(ReviewReason.AmountUnclear, card.reason)
        }
    }

    // NFR-4

    @Test
    fun `the note names the days the oldest slip has left rather than the number in the spec`() = runTest {
        val viewModel = viewModel(
            listOf(
                slip("fresh", amount = null, capturedAt = now),
                slip("old", amount = null, capturedAt = now - 5.days),
            ),
        )

        viewModel.uiState.test {
            val state = awaitItem().takeIf { it.slips.isNotEmpty() } ?: awaitItem()

            assertTrue(
                "The oldest is removed in 2 days." in state.retentionNote,
                "the note quoted the wrong slip: ${state.retentionNote}",
            )
        }
    }

    @Test
    fun `a slip whose image goes today says so rather than counting down to zero`() = runTest {
        val viewModel = viewModel(listOf(slip("old", amount = null, capturedAt = now - 7.days)))

        viewModel.uiState.test {
            val state = awaitItem().takeIf { it.slips.isNotEmpty() } ?: awaitItem()

            assertTrue(
                "removed today" in state.retentionNote,
                "the note counted to zero instead: ${state.retentionNote}",
            )
        }
    }

    @Test
    fun `an empty queue promises nothing about days`() = runTest {
        val viewModel = viewModel(emptyList())

        viewModel.uiState.test {
            val state = awaitItem()

            assertEquals(emptyList(), state.slips)
            assertTrue("days" !in state.retentionNote)
            assertTrue("today" !in state.retentionNote)
        }
    }

    // FR-20 — the empty state has to prove the importer is alive

    @Test
    fun `an empty queue counts what was filed without asking`() = runTest {
        val viewModel = viewModel(
            queued = emptyList(),
            filed = listOf(scanned("t1"), scanned("t2"), scanned("t3")),
        )

        viewModel.uiState.test {
            val state = awaitItem().takeIf { it.filedAutomatically > 0 } ?: awaitItem()

            // The design's line is "Last 38 slips filed automatically" — the number is live, so a
            // bare queue still says the importer is working rather than just looking broken.
            assertEquals(3, state.filedAutomatically)
        }
    }

    @Test
    fun `a hand-typed row is not counted as filed automatically`() = runTest {
        val viewModel = viewModel(queued = emptyList(), filed = listOf(typed("t1"), scanned("t2")))

        viewModel.uiState.test {
            val state = awaitItem().takeIf { it.filedAutomatically > 0 } ?: awaitItem()

            assertEquals(1, state.filedAutomatically)
        }
    }

    @Test
    fun `a clear tray shows the run and the stamp it earned`() = runTest {
        val book = FakePlayBook()
        book.markCleared(LocalDate(2026, 8, 14), atEpochMillis = 1L, stamp = StampKind.Friday)
        val viewModel = viewModel(queued = emptyList(), play = book)

        viewModel.uiState.test {
            val state = awaitItem().takeIf { it.run != null } ?: awaitItem()

            val run = assertNotNull(state.run)
            assertEquals("Friday:2026-08-14", run.stampId)
            assertEquals("Tray clear today. A stamp is waiting.", run.nextLine)
        }
    }

    @Test
    fun `play left unbound draws no run card`() = runTest {
        val viewModel = viewModel(queued = emptyList())

        viewModel.uiState.test {
            assertNull(awaitItem().run)
        }
    }

    // FR-8

    @Test
    fun `discarding drops the row and the picture with it`() = runTest {
        val source = FakeSlipSource()
        val store = InMemoryImportStore()
        source.add("q1", "irrelevant", now.toEpochMilliseconds())
        store.queue(entry("q1"))

        viewModel(listOf(slip("q1", amount = null)), source, store).discard("q1")
        runCurrent()

        assertEquals(emptyList(), store.queued)
        assertTrue(source.remaining.isEmpty(), "the picture outlived the row that explained it")
    }

    @Test
    fun `files only the slips whose shop already has a category`() = runTest {
        val store = InMemoryImportStore()
        val vm = viewModel(
            queued = listOf(slip("q1", Satang(6_000), merchant = "Kopi Bar"), slip("q2", Satang(4_500), merchant = "Kopi Bar"), slip("q3", Satang(9_000)), slip("q4", null, merchant = "Kopi Bar")),
            store = store,
            knownShops = mapOf("Kopi Bar" to "food"),
        )
        backgroundScope.launch { vm.uiState.collect {} }
        runCurrent()

        assertEquals(2, vm.uiState.value.knownCount)

        vm.fileKnown()
        runCurrent()

        assertEquals(listOf("q1", "q2"), store.confirmed.map { it.queuedSlipId })
        assertTrue(store.confirmed.all { it.categoryId == "food" })
    }

    /** Filing it would count money a friend owed me as income, unasked. */
    @Test
    fun `a slip that may be a friend paying me back is not filed with the rest`() = runTest {
        val fromAye = slip("q1", Satang(24_000), merchant = "MS. AYE C").copy(direction = Direction.Income)
        val owed = SlipDebt("flat", "Flat 12", "aye", "me", "Aye", Satang(24_000), owedToMe = true)
        val income = Category.seed().first { it.direction == Direction.Income }.id
        suspend fun knownCount(debts: List<SlipDebt>): Int {
            val vm = viewModel(
                queued = listOf(fromAye),
                knownShops = mapOf("MS. AYE C" to income),
                findDebts = FindSlipDebtsUseCase(enabled = true, paidBack = true, owed = { _, _ -> debts }),
            )
            backgroundScope.launch { vm.uiState.collect {} }
            runCurrent()
            return vm.uiState.value.knownCount
        }

        assertEquals(1, knownCount(emptyList()))
        assertEquals(0, knownCount(listOf(owed)))
    }

    @Test
    fun `a card says whether its slip brought money in`() = runTest {
        val vm = viewModel(listOf(slip("q1", Satang(24_000)).copy(direction = Direction.Income), slip("q2", Satang(24_000))))
        backgroundScope.launch { vm.uiState.collect {} }
        runCurrent()

        assertEquals(mapOf("q1" to true, "q2" to false), vm.uiState.value.slips.associate { it.id to it.moneyIn })
    }

    @Test
    fun `a new kind of slip is never filed with the known shops`() = runTest {
        val known = slip("q1", Satang(6_000), merchant = "Kopi Bar")
        suspend fun knownCount(slip: QueuedSlip): Int {
            val vm = viewModel(queued = listOf(slip), knownShops = mapOf("Kopi Bar" to "food"))
            backgroundScope.launch { vm.uiState.collect {} }
            runCurrent()
            return vm.uiState.value.knownCount
        }

        assertEquals(1, knownCount(known))
        assertEquals(0, knownCount(known.copy(reason = ReviewReason.NewKind)))
    }

    @Test
    fun `one Undo takes back every slip filed together`() = runTest {
        val store = InMemoryImportStore()
        val toasts = ToastMessages()
        val vm = viewModel(
            queued = listOf(slip("q1", Satang(6_000), merchant = "Kopi Bar"), slip("q2", Satang(4_500), merchant = "Kopi Bar")),
            store = store,
            knownShops = mapOf("Kopi Bar" to "food"),
            toasts = toasts,
        )
        backgroundScope.launch { vm.uiState.collect {} }
        runCurrent()

        vm.fileKnown()
        runCurrent()
        assertEquals(2, store.confirmed.size)
        toasts.messages.first().action!!.onAction()

        assertEquals(emptyList(), store.confirmed)
    }

    /** A second toast would replace the first and take its Undo with it. */
    @Test
    fun `a batch that filed only some says both in one toast with Undo`() = runTest {
        val store = InMemoryImportStore()
        val refusing = object : ImportStore by store {
            override suspend fun confirm(slip: ConfirmedSlip): ConfirmUndo =
                if (slip.queuedSlipId == "q2") error("disk full") else store.confirm(slip)
        }
        val toasts = ToastMessages()
        val vm = viewModel(
            queued = listOf(slip("q1", Satang(6_000), merchant = "Kopi Bar"), slip("q2", Satang(4_500), merchant = "Kopi Bar")),
            store = refusing,
            knownShops = mapOf("Kopi Bar" to "food"),
            toasts = toasts,
        )
        backgroundScope.launch { vm.uiState.collect {} }
        runCurrent()

        vm.fileKnown()
        runCurrent()

        val toast = toasts.messages.first()
        assertEquals("1 slip filed. Change any in History. 1 slip was not saved. They are still in the list.", toast.text)
        assertEquals(ToastTone.Error, toast.tone)
        toast.action!!.onAction()
        assertEquals(emptyList(), store.confirmed)
    }

    private fun viewModel(
        queued: List<QueuedSlip>,
        source: FakeSlipSource = FakeSlipSource(),
        store: ImportStore = InMemoryImportStore(),
        filed: List<Transaction> = emptyList(),
        play: FakePlayBook? = null,
        knownShops: Map<String, String> = emptyMap(),
        toasts: ToastMessages = ToastMessages(),
        findDebts: FindSlipDebtsUseCase = FindSlipDebtsUseCase(),
    ): ReviewViewModel {
        val ledger = FakeLedger(queued, filed)
        val importer = SlipImporter(source, FakeSlipTextReader(), store)
        val discards = SlipDiscards(importer, ToastMessages(), CoroutineScope(Dispatchers.Main)) { Duration.ZERO }
        return ReviewViewModel(
            observeQueuedSlips = ObserveQueuedSlipsUseCase(ledger, discards.pending),
            observeTransactions = ObserveTransactionsUseCase(ledger),
            discardSlip = DiscardSlipWithUndoUseCase(discards),
            clock = fixedClock,
            suggestCategory = { shop -> knownShops[shop]?.let { id -> Category.seed().first { it.id == id } } },
            findDebts = findDebts,
            confirmSlip = ConfirmSlipUseCase(importer, fixedClock),
            undoConfirm = UndoConfirmSlipUseCase(importer, CoroutineScope(Dispatchers.Main)),
            toasts = toasts,
            observeTodayPlay = play?.let { book ->
                ObserveTodayPlayUseCase(
                    playOn = ObservePlayOnUseCase(ObserveAppChoicesUseCase(appSettings(AppChoices())), PlayGate(flagOn = true, debug = true)),
                    book = book,
                    homeToday = GetHomeTodayUseCase(fixedClock),
                    transactions = ObserveTransactionsUseCase(ledger),
                    clock = fixedClock,
                    work = Dispatchers.Unconfined,
                )
            },
        )
    }

    private val fixedClock = object : Clock {
        override fun now(): Instant = this@ReviewViewModelTest.now
    }

    private fun slip(
        id: String,
        amount: Satang?,
        merchant: String = "LAWSON108_P3793 THE LIVIN",
        capturedAt: Instant = now,
    ) = QueuedSlip(
        id = id,
        merchant = merchant,
        occurredAtEpochMillis = now.toEpochMilliseconds(),
        note = "ref 0142K9",
        amount = amount,
        reason = if (amount == null) ReviewReason.AmountUnclear else ReviewReason.NewMerchant,
        capturedAtEpochMillis = capturedAt.toEpochMilliseconds(),
    )

    private fun entry(id: String) = QueuedSlipEntry(
        id = id,
        hash = "hash-$id",
        counterparty = "LAWSON108_P3793 THE LIVIN",
        amount = null,
        occurredAtEpochMillis = now.toEpochMilliseconds(),
        reference = null,
        capturedAtEpochMillis = now.toEpochMilliseconds(),
        reason = ReviewReason.AmountUnclear,
    )

    private fun scanned(id: String) = transaction(id, TransactionSource.Scan)

    private fun typed(id: String) = transaction(id, TransactionSource.Manual)

    private fun transaction(id: String, source: TransactionSource) = Transaction(
        id = id,
        occurredAtEpochMillis = now.toEpochMilliseconds(),
        amount = Satang(1_000),
        direction = Direction.Expense,
        categoryId = "food",
        counterparty = "LAWSON108_P3793 THE LIVIN",
        source = source,
    )

    private class FakeLedger(queued: List<QueuedSlip>, filed: List<Transaction>) : LedgerRepository {
        override val todaysTransactions: StateFlow<LedgerSnapshot> = MutableStateFlow(LedgerSnapshot.Rows(filed))
        override val recentTransactions: StateFlow<LedgerSnapshot> = MutableStateFlow(LedgerSnapshot.Rows(filed))

        override val allTransactions: StateFlow<LedgerSnapshot> = MutableStateFlow(LedgerSnapshot.Rows(filed))
        override val sinceLastImportMillis: StateFlow<Long?> = MutableStateFlow(0L)
        override val importRuns: StateFlow<List<ImportRun>> = MutableStateFlow(emptyList())

        override val queuedSlips: StateFlow<List<QueuedSlip>> = MutableStateFlow(queued)

        /** The review queue never deletes, so a call here is a screen reaching past its job. */

        override suspend fun delete(transactionId: String): Unit = error("The review queue never deletes")

        override suspend fun restore(transaction: Transaction): Unit = error("The review queue never deletes")

        override suspend fun applyEdit(transactionId: String, edit: TransactionEdit): Unit =
            error("The review queue never edits")

        override suspend fun record(draft: TransactionDraft) = "row"
    }
}
