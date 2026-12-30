package com.ptut.expense.domain

import com.ptut.expense.locale.AppText
import com.ptut.expense.locale.Language
import com.ptut.expense.locale.inAppDigits
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.Month
import kotlinx.datetime.TimeZone
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/**
 * Written out from the app's own day and month names rather than a locale formatter: a
 * locale-driven label would reorder the day and month on some devices, which moves the one
 * date the reader checks against their bank slips.
 */
fun LocalDate.dayLabel(): String = "${dayOfWeek.short()} ${dayAndMonth()}"

/** Without the weekday, for rows that already sit under a date heading. */
fun LocalDate.dayAndMonth(): String = "${day.inCalendarDigits()} ${month.short()}"

/** Without the month, for both ends of a range that stays inside one. */
fun LocalDate.weekdayAndDay(): String = "${dayOfWeek.short()} ${day.inCalendarDigits()}"

/** "Wed": the weekday alone, for a week's bars. */
fun LocalDate.weekdayShort(): String = dayOfWeek.short()

/** A day in the app's language: ၁၆ in Burmese, the way its counts are written. */
fun Int.inCalendarDigits(): String = toString().inAppDigits()

/** The year as the reader counts it: Buddhist Era in Thai (2569 for 2026), as Thai banks print it. */
fun LocalDate.yearLabel(): String =
    if (AppText.language.value == Language.Thai) (year + BUDDHIST_ERA_OFFSET).toString() else year.inCalendarDigits()

private const val BUDDHIST_ERA_OFFSET = 543

/** "Oct": the month alone, for a year's bars. */
fun LocalDate.monthShort(): String = month.short()

/** History's month rail: [monthShort], or a narrower form where the language has one. */
fun LocalDate.monthRail(): String = AppText.copy.calendar.let { it.monthsRail ?: it.monthsShort }[month.number - 1]

fun Long.timeOfDayIn(zone: TimeZone): String {
    val local = Instant.fromEpochMilliseconds(this).toLocalDateTime(zone)
    return "${local.hour.pad()}:${local.minute.pad()}"
}

fun Long.dateIn(zone: TimeZone): LocalDate =
    Instant.fromEpochMilliseconds(this).dateIn(zone)

fun Instant.dateIn(zone: TimeZone): LocalDate = toLocalDateTime(zone).date

/** ISO `yyyy-MM`, the key play and History use for a month. */
fun LocalDate.isoMonth(): String = toString().take(ISO_MONTH_LENGTH)

private const val ISO_MONTH_LENGTH = 7

private fun Int.pad(): String = toString().padStart(2, '0')

/** "Friday", for "฿180 less than a usual Friday" (#119). */
fun DayOfWeek.longName(): String = AppText.copy.calendar.weekdays[isoDayNumber - 1]

/** "August", for History's "Go to August 2026". */
fun Month.longName(): String = AppText.copy.calendar.months[number - 1]

private fun DayOfWeek.short(): String = AppText.copy.calendar.weekdaysShort[isoDayNumber - 1]

private fun Month.short(): String = AppText.copy.calendar.monthsShort[number - 1]
