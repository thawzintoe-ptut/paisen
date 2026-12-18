package com.ptut.expense.notify

import com.ptut.expense.domain.BangkokTime
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals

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
}
