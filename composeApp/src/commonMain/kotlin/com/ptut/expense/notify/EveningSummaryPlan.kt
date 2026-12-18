package com.ptut.expense.notify

import com.ptut.expense.data.local.PtutDatabaseContext
import com.ptut.expense.domain.HomeTime
import com.ptut.expense.domain.TransactionSource
import com.ptut.expense.domain.ledger.LedgerSnapshot
import com.ptut.expense.domain.ledger.LedgerSpan
import com.ptut.expense.domain.ledger.ObserveTransactionsUseCase
import com.ptut.expense.domain.settings.AppSettings
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Instant

/** #142: where the platform keeps the next summaries. An empty list cancels them. */
fun interface EveningSummarySchedule {
    suspend fun plan(times: List<Instant>)
}

expect fun eveningSummarySchedule(context: PtutDatabaseContext): EveningSummarySchedule

/**
 * #142: the summary times from [now], one a day for [days] days at [minutes] past midnight. An open
 * after 18:00, or after today's time, already saw the day, so today is skipped.
 */
fun nextSummaryTimes(now: Instant, minutes: Int, days: Int = PLANNED_DAYS, zone: TimeZone = HomeTime): List<Instant> {
    val local = now.toLocalDateTime(zone)
    val time = LocalTime(minutes / MINUTES_IN_HOUR, minutes % MINUTES_IN_HOUR)
    val todayAt = LocalDateTime(local.date, time).toInstant(zone)
    val seenToday = local.time >= LocalTime(SEEN_AFTER_HOUR, 0) || now >= todayAt
    val first = if (seenToday) local.date.plus(1, DateTimeUnit.DAY) else local.date
    return (0 until days).map { LocalDateTime(first.plus(it, DateTimeUnit.DAY), time).toInstant(zone) }
}

/**
 * #142, #148: plans the evening summaries again on each resume, after each import, and when the
 * switch or the time moves. On after the first slip is in, never before; a single, for its lock.
 */
class PlanEveningSummaryUseCase(
    private val schedule: EveningSummarySchedule,
    private val settings: AppSettings,
    private val transactions: ObserveTransactionsUseCase,
    private val clock: Clock = Clock.System,
) {
    private val planning = Mutex()
    private var planned: List<Instant>? = null

    suspend operator fun invoke() = planning.withLock {
        val choices = settings.choices.value
        val rows = transactions(LedgerSpan.All).filterIsInstance<LedgerSnapshot.Rows>().first().transactions
        val hasSlip = rows.any { it.source != TransactionSource.Manual }
        val times = if (choices.eveningSummary && hasSlip) nextSummaryTimes(clock.now(), choices.eveningSummaryMinutes) else emptyList()
        if (times == planned) return@withLock
        schedule.plan(times)
        planned = times
    }
}

private const val PLANNED_DAYS = 7
private const val SEEN_AFTER_HOUR = 18
private const val MINUTES_IN_HOUR = 60
