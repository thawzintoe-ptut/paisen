package com.ptut.expense.home

import com.ptut.expense.domain.Category
import com.ptut.expense.domain.Direction
import com.ptut.expense.domain.HomeTime
import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.Transaction
import com.ptut.expense.domain.dateIn
import com.ptut.expense.domain.formatCompact
import com.ptut.expense.domain.usualDay
import com.ptut.expense.domain.weeklyCheckIn
import com.ptut.expense.locale.AppText
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus

/** #142, #148: one summary notification's words. */
data class SummaryWords(val title: String, val body: String)

/**
 * The evening summary for [today], with the numbers Today's card shows; on a Sunday, the week
 * Monday to today beside a usual week (#148), the same sums as Monday's check-in card.
 */
fun List<Transaction>.eveningSummary(today: LocalDate, categories: List<Category>): SummaryWords {
    val text = AppText.copy.home
    if (today.dayOfWeek == DayOfWeek.SUNDAY) weekSummary(today, categories)?.let { return it }
    val spent = filter { it.direction == Direction.Expense && it.occurredAtEpochMillis.dateIn(HomeTime) == today }
        .fold(Satang.Zero) { sum, row -> sum + row.amount }
    if (spent <= Satang.Zero) return SummaryWords(text.summaryDayTitle, text.summaryNoSpend)
    return SummaryWords(text.summaryDayTitle, text.summaryDay(spent.formatCompact(), usualDay(today)?.differencePhrase()))
}

/** The words iOS schedules ahead, when nothing can be added up at the time (#142), and Android's while App lock is on. */
fun summaryLater(day: LocalDate): SummaryWords {
    val text = AppText.copy.home
    return if (day.dayOfWeek == DayOfWeek.SUNDAY) {
        SummaryWords(text.summaryWeekTitle, text.summaryWeekLater)
    } else {
        SummaryWords(text.summaryDayTitle, text.summaryDayLater)
    }
}

private fun List<Transaction>.weekSummary(sunday: LocalDate, categories: List<Category>): SummaryWords? {
    val text = AppText.copy.home
    // The check-in looks back from a Monday, so asking from tomorrow gives the week ending today.
    val week = weeklyCheckIn(sunday.plus(1, DateTimeUnit.DAY)) ?: return null
    val monday = sunday.minus(6, DateTimeUnit.DAY)
    val top = filter { it.direction == Direction.Expense && it.occurredAtEpochMillis.dateIn(HomeTime) in monday..sunday }
        .groupBy { it.categoryId }
        .filterKeys { it != null }
        .maxByOrNull { (_, rows) -> rows.fold(Satang.Zero) { sum, row -> sum + row.amount } }
        ?.key
        ?.let { id -> categories.firstOrNull { it.id == id }?.name }
    val compared = week.difference?.let { difference ->
        when {
            difference < Satang.Zero -> text.summaryWeekUnder((-difference).formatCompact())
            difference > Satang.Zero -> text.summaryWeekOver(difference.formatCompact())
            else -> text.summaryWeekSame
        }
    }
    return SummaryWords(text.summaryWeekTitle, text.summaryWeek(week.spent.formatCompact(), top, compared))
}
