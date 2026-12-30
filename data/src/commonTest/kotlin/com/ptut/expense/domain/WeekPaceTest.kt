package com.ptut.expense.domain

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class WeekPaceTest {

    private val wednesday = LocalDate(2026, 8, 12)

    @Test
    fun aWednesdayComparesMondayToWednesdayOfBothWeeks() {
        val rows = listOf(
            row(LocalDate(2026, 8, 10), 100),
            row(LocalDate(2026, 8, 11), 200),
            row(wednesday, 300),
            row(LocalDate(2026, 8, 4), 50),
            row(LocalDate(2026, 8, 6), 999),
        )

        val pace = rows.weekPace(wednesday)

        assertEquals(Satang(600), pace.spent)
        assertEquals(Satang(50), pace.lastWeek)
        assertEquals(Satang(550), pace.difference)
    }

    @Test
    fun noSpendingInTheSameDaysLastWeekGivesNoComparison() {
        val rows = listOf(row(wednesday, 300), row(LocalDate(2026, 8, 6), 999))

        val pace = rows.weekPace(wednesday)

        assertNull(pace.lastWeek)
        assertNull(pace.difference)
    }

    @Test
    fun aMondayComparesOneDayAndASundayComparesSeven() {
        val rows = listOf(
            row(LocalDate(2026, 8, 3), 10),
            row(LocalDate(2026, 8, 9), 70),
            row(LocalDate(2026, 8, 10), 100),
            row(LocalDate(2026, 8, 16), 400),
        )

        assertEquals(WeekPace(Satang(100), Satang(10)), rows.weekPace(LocalDate(2026, 8, 10)))
        assertEquals(WeekPace(Satang(500), Satang(80)), rows.weekPace(LocalDate(2026, 8, 16)))
    }

    @Test
    fun aWeekThatCrossesTheYearStillComparesTheSameDays() {
        val rows = listOf(
            row(LocalDate(2026, 12, 28), 100),
            row(LocalDate(2027, 1, 1), 20),
            row(LocalDate(2026, 12, 25), 30),
            row(LocalDate(2026, 12, 26), 999),
        )

        assertEquals(WeekPace(Satang(120), Satang(30)), rows.weekPace(LocalDate(2027, 1, 1)))
    }

    @Test
    fun incomeAndDaysAfterTodayAreNotCounted() {
        val rows = listOf(
            row(wednesday, 300),
            row(wednesday, 5_000, Direction.Income),
            row(LocalDate(2026, 8, 13), 999),
            row(LocalDate(2026, 8, 5), 5_000, Direction.Income),
        )

        assertEquals(WeekPace(Satang(300), null), rows.weekPace(wednesday))
    }

    private fun row(day: LocalDate, satang: Long, direction: Direction = Direction.Expense) = Transaction(
        id = "$day-$satang-$direction",
        amount = Satang(satang),
        direction = direction,
        occurredAtEpochMillis = LocalDateTime(day.year, day.month, day.day, 12, 0).toInstant(BangkokTime).toEpochMilliseconds(),
        categoryId = "food",
        counterparty = "Somewhere",
    )
}
