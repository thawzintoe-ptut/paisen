package com.ptut.expense.activity

import app.cash.turbine.test
import com.ptut.expense.ViewModelTest
import com.ptut.expense.domain.BangkokTime
import com.ptut.expense.domain.Direction
import com.ptut.expense.domain.ImportOutcome
import com.ptut.expense.domain.ImportRun
import com.ptut.expense.domain.QueuedSlip
import com.ptut.expense.domain.ReviewReason
import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.Transaction
import com.ptut.expense.domain.TransactionDraft
import com.ptut.expense.domain.TransactionEdit
import com.ptut.expense.domain.ledger.LedgerRepository
import com.ptut.expense.domain.ledger.LedgerSnapshot
import com.ptut.expense.domain.ledger.ObserveImportRunsUseCase
import com.ptut.expense.domain.ledger.ObserveTransactionsUseCase
import com.ptut.expense.domain.slip.ObserveQueuedSlipsUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant

class ActivityViewModelTest : ViewModelTest() {

    @Test
    fun `a run that scanned and found nothing reads as a success`() = runTest {
        entries(runs = listOf(run(id = "r1", outcome = ImportOutcome.Success, slipsFound = 0))) { entries ->
            val entry = entries.single()
            // US-8: the pipe worked. Only a run that could not scan is a failure.
            assertEquals("Checked, nothing new", entry.title)
            assertEquals(ActivityTone.Reported, entry.tone)
        }
    }

    @Test
    fun `a run that could not scan reads as a failure and carries the reason`() = runTest {
        entries(
            runs = listOf(
                run(
                    id = "r2",
                    outcome = ImportOutcome.Failure,
                    reason = "The slip source is not wired up on this platform yet",
                ),
            ),
        ) { entries ->
            val entry = entries.single()
            assertEquals("Could not read the folder", entry.title)
            assertEquals(ActivityTone.NeedsYou, entry.tone)
            assertTrue(entry.body.contains("not wired up"), entry.body)
        }
    }

    @Test
    fun `a run that filed slips counts them and one slip is not plural`() = runTest {
        entries(
            runs = listOf(
                run(id = "many", outcome = ImportOutcome.Success, slipsFound = 4, filed = 4),
                run(id = "one", outcome = ImportOutcome.Success, slipsFound = 1, filed = 1, hour = 8),
            ),
        ) { entries ->
            assertEquals(listOf("Imported 4 slips", "Imported 1 slip"), entries.map { it.title })
            // Slips that landed get their own tone, so the good news is findable at a glance.
            assertTrue(entries.all { it.tone == ActivityTone.Imported }, entries.toString())
        }
    }

    @Test
    fun `a slip whose amount could not be read is the one thing that takes the needs-you tone`() = runTest {
        entries(
            queued = listOf(queued(id = "q1", reason = ReviewReason.AmountUnclear, merchant = "PTT Station")),
        ) { entries ->
            val entry = entries.single()
            assertEquals("A slip needs an amount", entry.title)
            assertTrue(entry.body.startsWith("PTT Station · "), entry.body)
            assertEquals(ActivityTone.NeedsYou, entry.tone)
        }
    }

    @Test
    fun `a slip that may pay a friend back asks so`() = runTest {
        entries(
            queued = listOf(queued(id = "q1", reason = ReviewReason.GroupPayment, merchant = "MR. AUNG K")),
        ) { entries ->
            val entry = entries.single()
            assertEquals("Paying a friend back?", entry.title)
            assertTrue(entry.body.endsWith("added to To check"), entry.body)
            assertEquals(ActivityTone.Reported, entry.tone)
        }
    }

    @Test
    fun `a slip that may be a friend paying me back asks so`() = runTest {
        entries(
            queued = listOf(queued(id = "q1", reason = ReviewReason.GroupPayment, merchant = "MS. AYE C").copy(direction = Direction.Income)),
        ) { entries ->
            assertEquals("A friend paying you back?", entries.single().title)
        }
    }

    @Test
    fun `a new kind of slip says so and needs me only when its amount did not read`() = runTest {
        entries(queued = listOf(queued(id = "q1", reason = ReviewReason.NewKind, merchant = "KOPI BAR"))) { entries ->
            val entry = entries.single()
            assertEquals("New kind of slip", entry.title)
            assertTrue(entry.body.startsWith("KOPI BAR · ") && entry.body.endsWith("added to To check"), entry.body)
            assertEquals(ActivityTone.Reported, entry.tone)
        }
        entries(queued = listOf(queued(id = "q1", reason = ReviewReason.NewKind, merchant = "KOPI BAR").copy(amount = null))) { entries ->
            assertEquals(ActivityTone.NeedsYou, entries.single().tone)
        }
    }

    @Test
    fun `a new shop was asked once so it reports rather than warns`() = runTest {
        entries(
            queued = listOf(queued(id = "q1", reason = ReviewReason.NewMerchant, merchant = "MK Restaurant")),
        ) { entries ->
            val entry = entries.single()
            assertEquals("A slip needs a category", entry.title)
            assertTrue(entry.body.startsWith("MK Restaurant · "), entry.body)
            assertTrue(entry.body.endsWith("added to To check"), entry.body)
            // The design draws it neutral here and on the review queue. Waiting for a category is
            // not the same kind of work as a slip the reader has to unstick.
            assertEquals(ActivityTone.Reported, entry.tone)
        }
    }

    @Test
    fun `the journal and the queue read as one list newest first`() = runTest {
        entries(
            runs = listOf(
                run(id = "early", outcome = ImportOutcome.Success, slipsFound = 0, hour = 8),
                run(id = "late", outcome = ImportOutcome.Success, slipsFound = 2, hour = 20),
            ),
            queued = listOf(queued(id = "q1", reason = ReviewReason.AmountUnclear, hour = 14)),
        ) { entries ->
            assertEquals(listOf("late", "queued-q1", "early"), entries.map { it.id })
        }
    }

    @Test
    fun `an unfinished run is stamped from when it started since it has no end yet`() = runTest {
        entries(
            runs = listOf(run(id = "r3", outcome = ImportOutcome.Running, hour = 9, finished = false)),
        ) { entries ->
            val entry = entries.single()
            assertEquals("Import in progress", entry.title)
            // p23: earlier today reads as the clock alone.
            assertEquals("09:00", entry.time)
        }
    }

    @Test
    fun `each finished week gets one wrap newest first and this week gets none`() = runTest {
        val rows = listOf(spend(2026, 8, 3, 10_000), spend(2026, 8, 12, 30_000), spend(2026, 8, 19, 5_000))
        entries(rows = rows) { entries ->
            assertEquals(listOf("week-2026-08-10", "week-2026-08-03"), entries.map { it.id })
            assertTrue(entries.first().body.startsWith("You spent ฿300 Mon–Sun"), entries.first().body)
        }
    }

    @Test
    fun `the week across New Year is one wrap holding both years`() = runTest {
        val rows = listOf(spend(2026, 12, 31, 20_000), spend(2027, 1, 2, 5_000))
        val wednesday = object : Clock {
            override fun now(): Instant = LocalDateTime(2027, 1, 6, 12, 0).toInstant(BangkokTime)
        }
        entries(rows = rows, clock = wednesday) { entries ->
            val wrap = entries.single()
            assertEquals("week-2026-12-28", wrap.id)
            assertEquals("Your week, 28 Dec to 3 Jan", wrap.title)
            assertTrue(wrap.body.startsWith("You spent ฿250 Mon–Sun"), wrap.body)
        }
    }

    private fun spend(year: Int, month: Int, day: Int, satang: Long) = Transaction(
        id = "s$year$month$day",
        occurredAtEpochMillis = LocalDateTime(year, month, day, 12, 0).toInstant(BangkokTime).toEpochMilliseconds(),
        amount = Satang(satang),
        direction = Direction.Expense,
        categoryId = "food",
        counterparty = "Somewhere",
    )

    private suspend fun entries(
        runs: List<ImportRun> = emptyList(),
        queued: List<QueuedSlip> = emptyList(),
        rows: List<Transaction> = emptyList(),
        clock: Clock = frozen,
        assert: (List<ActivityEntryUiModel>) -> Unit,
    ) = JournalLedger(runs, queued, rows).let { ledger ->
        ActivityViewModel(
            observeImportRuns = ObserveImportRunsUseCase(ledger),
            observeQueuedSlips = ObserveQueuedSlipsUseCase(ledger, flowOf(emptySet())),
            observeTransactions = ObserveTransactionsUseCase(ledger),
            clock = clock,
        )
    }.uiState.test {
        var state = awaitItem()
        while (state.entries.isEmpty()) state = awaitItem()
        assert(state.entries)
        cancelAndIgnoreRemainingEvents()
    }

    private fun run(
        id: String,
        outcome: ImportOutcome,
        slipsFound: Int = 0,
        filed: Int = 0,
        reason: String? = null,
        hour: Int = 12,
        finished: Boolean = true,
    ) = ImportRun(
        id = id,
        startedAtEpochMillis = at(hour),
        finishedAtEpochMillis = if (finished) at(hour) else null,
        outcome = outcome,
        slipsFound = slipsFound,
        failureReason = reason,
        filed = filed,
    )

    private fun queued(
        id: String,
        reason: ReviewReason,
        merchant: String = "Lawson 108",
        hour: Int = 12,
    ) = QueuedSlip(
        id = id,
        merchant = merchant,
        amount = Satang(2_825),
        occurredAtEpochMillis = at(hour),
        note = "",
        reason = reason,
        capturedAtEpochMillis = at(hour),
    )

    private companion object {
        /** Midday in Bangkok, so "Today" in the stamps is the same day the entries carry. */
        val frozen = object : Clock {
            override fun now(): Instant = Instant.fromEpochMilliseconds(at(23))
        }

        fun at(hour: Int): Long =
            LocalDateTime(2026, 8, 21, hour, 0).toInstant(BangkokTime).toEpochMilliseconds()
    }
}

private class JournalLedger(
    runs: List<ImportRun>,
    queued: List<QueuedSlip>,
    rows: List<Transaction> = emptyList(),
) : LedgerRepository {

    override val todaysTransactions: StateFlow<LedgerSnapshot> = MutableStateFlow(LedgerSnapshot.Rows(emptyList()))
    override val recentTransactions: StateFlow<LedgerSnapshot> = MutableStateFlow(LedgerSnapshot.Rows(emptyList()))
    override val allTransactions: StateFlow<LedgerSnapshot> = MutableStateFlow(LedgerSnapshot.Rows(rows))
    override val sinceLastImportMillis: StateFlow<Long?> = MutableStateFlow(null)
    override val importRuns: StateFlow<List<ImportRun>> = MutableStateFlow(runs)
    override val queuedSlips: StateFlow<List<QueuedSlip>> = MutableStateFlow(queued)

    /** Activity never deletes, so a call here is a screen reaching past its job. */

    override suspend fun delete(transactionId: String): Unit = error("Activity never deletes")

    override suspend fun restore(transaction: Transaction): Unit = error("Activity never deletes")

    override suspend fun applyEdit(transactionId: String, edit: TransactionEdit): Unit =
        error("Activity never edits")

    override suspend fun record(draft: TransactionDraft) = "row"
}
