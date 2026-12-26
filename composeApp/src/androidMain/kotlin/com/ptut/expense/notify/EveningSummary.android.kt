package com.ptut.expense.notify

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.ptut.expense.data.local.PtutDatabaseContext
import com.ptut.expense.domain.HomeTime
import com.ptut.expense.domain.categories.ObserveCategoriesUseCase
import com.ptut.expense.domain.ledger.LedgerSnapshot
import com.ptut.expense.domain.ledger.LedgerSpan
import com.ptut.expense.domain.ledger.ObserveTransactionsUseCase
import com.ptut.expense.domain.runSuspendCatching
import com.ptut.expense.domain.settings.AppSettings
import com.ptut.expense.domain.usage.UsageEvent
import com.ptut.expense.domain.usage.UsageKey
import com.ptut.expense.domain.usage.UsageNotice
import com.ptut.expense.home.eveningSummary
import com.ptut.expense.home.summaryLater
import com.ptut.expense.locale.AppText
import com.ptut.expense.platform.lock.AppLock
import com.ptut.expense.platform.notify.hideDetailsWhenLocked
import com.ptut.expense.platform.notify.notificationsAllowed
import com.ptut.expense.platform.work.openTodayIntent
import com.ptut.expense.platform.work.usageLog
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.datetime.toLocalDateTime
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.util.concurrent.TimeUnit
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours

/** #142 on Android: one job for the next summary. Its numbers are added up when it runs, not before. */
actual fun eveningSummarySchedule(context: PtutDatabaseContext): EveningSummarySchedule {
    val app = context.applicationContext
    return EveningSummarySchedule { times ->
        val work = WorkManager.getInstance(app)
        val next = times.firstOrNull()
        if (next == null) {
            work.cancelUniqueWork(WORK_NAME)
        } else {
            val delay = (next - Clock.System.now()).inWholeMilliseconds.coerceAtLeast(0L)
            work.enqueueUniqueWork(
                WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                OneTimeWorkRequestBuilder<EveningSummaryWorker>()
                    .setInitialDelay(delay, TimeUnit.MILLISECONDS)
                    .setInputData(workDataOf(KEY_AT to next.toEpochMilliseconds()))
                    .build(),
            )
        }
    }
}

/** Posts the day's (or on Sunday, the week's) summary, then plans the next one. */
class EveningSummaryWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters), KoinComponent {

    private val settings: AppSettings by inject()
    private val transactions: ObserveTransactionsUseCase by inject()
    private val categories: ObserveCategoriesUseCase by inject()
    private val plan: PlanEveningSummaryUseCase by inject()
    private val appLock: AppLock by inject()

    override suspend fun doWork(): Result {
        val context = applicationContext
        // A phone that was off or asleep runs the job late; by then "today" is another day, so skip it.
        val plannedAt = inputData.getLong(KEY_AT, 0L)
        val late = plannedAt > 0L && Clock.System.now().toEpochMilliseconds() - plannedAt > LATE_AFTER.inWholeMilliseconds
        if (!late && settings.choices.value.eveningSummary && context.notificationsAllowed()) {
            runSuspendCatching {
                val rows = transactions(LedgerSpan.All).filterIsInstance<LedgerSnapshot.Rows>().first().transactions
                val today = Clock.System.now().toLocalDateTime(HomeTime).date
                val words = if (appLock.isOn) summaryLater(today) else rows.eveningSummary(today, categories().value)
                // A Sunday with no week to tell falls back to the day, so the title says which one went out.
                val kind = if (words.title == AppText.copy.home.summaryWeekTitle) UsageNotice.Week else UsageNotice.Evening
                val manager = context.getSystemService(NotificationManager::class.java)
                manager.createNotificationChannel(NotificationChannel(CHANNEL, AppText.copy.home.summaryChannel, NotificationManager.IMPORTANCE_DEFAULT))
                val notification = NotificationCompat.Builder(context, CHANNEL)
                    .setSmallIcon(context.applicationInfo.icon)
                    .setContentTitle(words.title)
                    .setContentText(words.body)
                    .setContentIntent(context.openTodayIntent(NOTICE_ID, kind))
                    .setAutoCancel(true)
                    .hideDetailsWhenLocked(context, CHANNEL, words.title)
                    .build()
                @Suppress("MissingPermission")
                NotificationManagerCompat.from(context).notify(NOTICE_ID, notification)
                usageLog().log(UsageEvent.NoticeShown, mapOf(UsageKey.Kind to kind))
            }
        }
        runSuspendCatching { plan() }
        return Result.success()
    }
}

private const val WORK_NAME = "evening-summary"
private const val CHANNEL = "summary"
private const val NOTICE_ID = 1430
private const val KEY_AT = "planned-at"
private val LATE_AFTER = 3.hours
