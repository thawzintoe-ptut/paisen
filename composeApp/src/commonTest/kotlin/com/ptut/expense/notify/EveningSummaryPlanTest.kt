package com.ptut.expense.notify

import com.ptut.expense.domain.BangkokTime
import com.ptut.expense.domain.Direction
import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.Transaction
import com.ptut.expense.domain.TransactionSource
import com.ptut.expense.domain.ledger.FakeLedger
import com.ptut.expense.domain.ledger.ObserveTransactionsUseCase
import com.ptut.expense.domain.settings.AppSettings
import com.ptut.expense.domain.settings.FakeAppSettingsStore
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

class EveningSummaryPlanTest {

    private fun at(day: Int, hour: Int, minute: Int = 0) = LocalDateTime(2026, 12, day, hour, minute).toInstant(BangkokTime)

    private fun firstOf(now: kotlin.time.Instant, minutes: Int = 20 * 60) =
        nextSummaryTimes(now, minutes, zone = BangkokTime).first().toLocalDateTime(BangkokTime)

    @Test
    fun anOpenInTheAfternoonKeepsTonightsSummary() {
        assertEquals(LocalDateTime(2026, 12, 15, 20, 0), firstOf(at(15, 14)))
    }

    @Test
    fun anOpenAfterSixSkipsTonight() {
        assertEquals(LocalDateTime(2026, 12, 16, 20, 0), firstOf(at(15, 18, 30)))
    }

    @Test
    fun aTimeAlreadyPassedTodayMovesToTomorrow() {
        assertEquals(LocalDateTime(2026, 12, 16, 9, 0), firstOf(at(15, 10), minutes = 9 * 60))
    }

    @Test
    fun aWeekIsPlannedOneADay() {
        val times = nextSummaryTimes(at(15, 14), 20 * 60, zone = BangkokTime)
        assertEquals(7, times.size)
        assertEquals(LocalDateTime(2026, 12, 21, 20, 0), times.last().toLocalDateTime(BangkokTime))
    }

    @Test
    fun onlyASlipTurnsTheSummaryOn() = runTest {
        assertEquals(0, plannedFor(TransactionSource.Manual, TransactionSource.Gemini).size)
        assertEquals(7, plannedFor(TransactionSource.Gemini, TransactionSource.Scan).size)
    }

    private suspend fun plannedFor(vararg sources: TransactionSource): List<Instant> {
        var planned = emptyList<Instant>()
        val rows = sources.map { source ->
            Transaction(id = source.name, occurredAtEpochMillis = 0, amount = Satang(6_000), direction = Direction.Expense, categoryId = "food", counterparty = null, source = source)
        }
        PlanEveningSummaryUseCase({ planned = it }, AppSettings(FakeAppSettingsStore()), ObserveTransactionsUseCase(FakeLedger(rows)))()
        return planned
    }
}
