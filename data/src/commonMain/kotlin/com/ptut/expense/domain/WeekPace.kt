package com.ptut.expense.domain

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus

/**
 * This week's spending so far beside the same days of last week, so a Wednesday never reads as a
 * quiet week. [lastWeek] is null when nothing was spent in those days.
 */
data class WeekPace(val spent: Satang, val lastWeek: Satang?) {
    val difference: Satang? get() = lastWeek?.let { spent - it }
}

/** Monday to [today], and last week's Monday to the same weekday. */
fun List<Transaction>.weekPace(today: LocalDate, zone: TimeZone = HomeTime): WeekPace {
    val soFar = DateRange(ReportPeriod.Week.rangeContaining(today).start, today)
    val before = DateRange(soFar.start.minus(1, DateTimeUnit.WEEK), today.minus(1, DateTimeUnit.WEEK))
    return WeekPace(
        spent = inside(soFar, zone).summarise().expense,
        lastWeek = inside(before, zone).summarise().expense.takeIf { it > Satang.Zero },
    )
}
