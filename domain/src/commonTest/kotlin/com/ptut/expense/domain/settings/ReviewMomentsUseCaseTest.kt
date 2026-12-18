package com.ptut.expense.domain.settings

import com.ptut.expense.domain.BangkokTime
import com.ptut.expense.domain.usage.UsageEvent
import com.ptut.expense.domain.usage.UsageFlag
import com.ptut.expense.domain.usage.UsageLog
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.toInstant
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

class ReviewMomentsUseCaseTest {

    private class StepClock(var now: Instant) : Clock {
        override fun now(): Instant = now
    }

    private class Counts : UsageLog {
        val events = mutableListOf<UsageEvent>()

        override fun log(event: UsageEvent, flags: Map<UsageFlag, Boolean>) {
            events += event
        }
    }

    private val clock = StepClock(LocalDateTime(2026, 12, 1, 9, 0).toInstant(BangkokTime))
    private val usage = Counts()
    private val moments = ReviewMomentsUseCase(appSettings(), usage, clock)

    private fun nextDay() {
        clock.now += 1.days
    }

    @AfterTest
    fun clear() = ReviewAsks.consume()

    @Test
    fun theFirstDayNeverAsks() {
        moments.todayOpened()
        moments.goodMoment()

        assertFalse(ReviewAsks.due.value)
    }

    @Test
    fun theSeventhDayWithTodayOpenedAsksOnceAndCountsIt() {
        repeat(6) {
            moments.todayOpened()
            moments.todayOpened()
            nextDay()
        }
        assertFalse(ReviewAsks.due.value)

        moments.todayOpened()

        assertTrue(ReviewAsks.due.value)
        assertEquals(listOf(UsageEvent.ReviewAsked), usage.events)
    }

    @Test
    fun aSecondGoodMomentWithinNinetyDaysDoesNotAskAgain() {
        moments.todayOpened()
        nextDay()
        moments.todayOpened()
        moments.goodMoment()
        ReviewAsks.consume()

        repeat(30) { nextDay() }
        moments.goodMoment()

        assertFalse(ReviewAsks.due.value)
        assertEquals(1, usage.events.size)
    }
}
