package com.ptut.expense.home

import com.ptut.expense.domain.BangkokTime
import com.ptut.expense.domain.Category
import com.ptut.expense.domain.Direction
import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.Transaction
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.atTime
import kotlinx.datetime.minus
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals

class EveningSummaryTest {

    private val food = Category("food", "Food & drink", "restaurant")

    /** Tuesday. */
    private val tuesday = LocalDate(2026, 12, 15)
    private val sunday = LocalDate(2026, 12, 20)

    private fun spend(day: LocalDate, baht: Long, id: String = "$day-$baht") = Transaction(
        id = id,
        occurredAtEpochMillis = day.atTime(12, 0).toInstant(BangkokTime).toEpochMilliseconds(),
        amount = Satang(baht * 100),
        direction = Direction.Expense,
        categoryId = "food",
        counterparty = "KOPI BAR",
    )

    @Test
    fun aDayWithNoSpendingSaysSo() {
        assertEquals("No spending today", emptyList<Transaction>().eveningSummary(tuesday, listOf(food)).body)
    }

    @Test
    fun aDayIsTodaysTotalBesideAUsualOne() {
        val history = (1..4).map { spend(tuesday.minus(it, DateTimeUnit.WEEK), 678) }
        val body = (history + spend(tuesday, 558)).eveningSummary(tuesday, listOf(food)).body

        assertEquals("Today ฿558 · ฿120 less than a usual Tuesday", body)
    }

    @Test
    fun sundayIsTheWeekWithItsTopCategory() {
        val earlier = (1..4).map { spend(sunday.minus(it, DateTimeUnit.WEEK), 4_510) }
        val words = (earlier + spend(sunday, 4_210)).eveningSummary(sunday, listOf(food))

        assertEquals("Your week", words.title)
        assertEquals("Your week: ฿4,210 · Food & drink most · ฿300 under your usual week", words.body)
    }

    @Test
    fun iosWordsPointToTheApp() {
        assertEquals("See how today went", summaryLater(tuesday).body)
        assertEquals("See how your week went", summaryLater(sunday).body)
    }
}
