package com.ptut.expense.domain.play

import com.ptut.expense.domain.Direction
import com.ptut.expense.domain.HomeTime
import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.Transaction
import com.ptut.expense.domain.ledger.FakeLedger
import com.ptut.expense.domain.ledger.ObserveTransactionsUseCase
import com.ptut.expense.domain.settings.ObserveAppChoicesUseCase
import com.ptut.expense.domain.settings.appSettings
import com.ptut.expense.domain.today.GetHomeTodayUseCase
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.atStartOfDayIn
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant

class SettleFirstEntryUseCaseTest {

    private val today = LocalDate(2026, 12, 9)

    private fun settle(book: FakePlayBook, rows: List<Transaction>) = SettleFirstEntryUseCase(
        book = book,
        transactions = ObserveTransactionsUseCase(FakeLedger(rows)),
        homeToday = GetHomeTodayUseCase(
            object : Clock {
                override fun now(): Instant = today.atStartOfDayIn(HomeTime)
            },
        ),
        playOn = ObservePlayOnUseCase(ObserveAppChoicesUseCase(appSettings()), PlayGate(flagOn = true, debug = true)),
    )

    private val row = Transaction(
        id = "t1",
        occurredAtEpochMillis = today.atStartOfDayIn(HomeTime).toEpochMilliseconds(),
        amount = Satang(6_000),
        direction = Direction.Expense,
        categoryId = "food",
        counterparty = null,
    )

    @Test
    fun `an empty ledger earns nothing`() = runTest {
        val book = FakePlayBook()

        settle(book, rows = emptyList())()

        assertTrue(book.stamps.value.isEmpty())
    }

    @Test
    fun `the first row earns one stamp however often the app opens`() = runTest {
        val book = FakePlayBook()
        val settle = settle(book, rows = listOf(row))

        settle()
        settle()

        assertEquals(listOf(StampKind.FirstEntry), book.stamps.value.map { it.kind })
    }
}
