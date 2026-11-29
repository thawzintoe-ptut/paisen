package com.ptut.expense.domain.play

import com.ptut.expense.domain.BangkokTime
import com.ptut.expense.domain.Direction
import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.Transaction
import com.ptut.expense.domain.ledger.FakeLedger
import com.ptut.expense.domain.ledger.ObserveTransactionsUseCase
import com.ptut.expense.domain.today.GetHomeTodayUseCase
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Clock
import kotlin.time.Instant

class JarFilledByUseCaseTest {

    private val today = LocalDate(2026, 11, 20)
    private val clock = object : Clock {
        override fun now(): Instant = LocalDateTime(2026, 11, 20, 12, 0).toInstant(BangkokTime)
    }
    private val jar = Goal("g1", "Chiang Mai", Satang(100_000), "THB", start = LocalDate(2026, 11, 1), createdAtEpochMillis = 0, categoryId = "savings")
    private val halfIn = listOf(saving("s1", 60_000))

    private fun filledBy(rows: List<Transaction>, goals: List<Goal> = listOf(jar)): JarFilledByUseCase {
        val book = FakePlayBook(goals = goals)
        val ledger = ObserveTransactionsUseCase(FakeLedger(rows))
        return JarFilledByUseCase(book, ObserveGoalJarUseCase(book, ledger, GetHomeTodayUseCase(clock), clock))
    }

    @Test
    fun `the saving that reaches the target fills the jar`() = runTest {
        assertEquals("Chiang Mai", filledBy(halfIn)(Direction.Saving, "savings", Satang(40_000))?.name)
    }

    @Test
    fun `a saving still under the target fills nothing`() = runTest {
        assertNull(filledBy(halfIn)(Direction.Saving, "savings", Satang(39_999)))
    }

    @Test
    fun `a jar already full is not filled again`() = runTest {
        assertNull(filledBy(listOf(saving("s1", 100_000)))(Direction.Saving, "savings", Satang(1_000)))
    }

    @Test
    fun `spending in the category fills nothing`() = runTest {
        assertNull(filledBy(halfIn)(Direction.Expense, "savings", Satang(40_000)))
    }

    @Test
    fun `a put-away jar is never filled`() = runTest {
        assertNull(filledBy(halfIn, listOf(jar.copy(archivedAtEpochMillis = 1)))(Direction.Saving, "savings", Satang(40_000)))
    }

    private fun saving(id: String, minor: Long) = Transaction(
        id = id,
        occurredAtEpochMillis = LocalDateTime(today.year, today.month, today.day, 9, 0).toInstant(BangkokTime).toEpochMilliseconds(),
        amount = Satang(minor),
        direction = Direction.Saving,
        categoryId = "savings",
        counterparty = null,
    )
}
