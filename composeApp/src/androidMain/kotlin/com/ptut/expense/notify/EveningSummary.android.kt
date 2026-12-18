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
import com.ptut.expense.data.local.PtutDatabaseContext
import com.ptut.expense.domain.HomeTime
import com.ptut.expense.domain.categories.ObserveCategoriesUseCase
import com.ptut.expense.domain.ledger.LedgerSnapshot
import com.ptut.expense.domain.ledger.LedgerSpan
import com.ptut.expense.domain.ledger.ObserveTransactionsUseCase
import com.ptut.expense.domain.runSuspendCatching
import com.ptut.expense.domain.settings.AppSettings
import com.ptut.expense.home.eveningSummary
import com.ptut.expense.locale.AppText
import com.ptut.expense.platform.notify.notificationsAllowed
import com.ptut.expense.platform.work.openTodayIntent
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.datetime.toLocalDateTime
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.util.concurrent.TimeUnit
import kotlin.time.Clock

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
                OneTimeWorkRequestBuilder<EveningSummaryWorker>().setInitialDelay(delay, TimeUnit.MILLISECONDS).build(),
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

    override suspend fun doWork(): Result {
        val context = applicationContext
        if (settings.choices.value.eveningSummary && context.notificationsAllowed()) {
            runSuspendCatching {
                val rows = transactions(LedgerSpan.All).filterIsInstance<LedgerSnapshot.Rows>().first().transactions
                val today = Clock.System.now().toLocalDateTime(HomeTime).date
                val words = rows.eveningSummary(today, categories().value)
                val manager = context.getSystemService(NotificationManager::class.java)
                manager.createNotificationChannel(NotificationChannel(CHANNEL, AppText.copy.home.summaryChannel, NotificationManager.IMPORTANCE_DEFAULT))
                val notification = NotificationCompat.Builder(context, CHANNEL)
                    .setSmallIcon(context.applicationInfo.icon)
                    .setContentTitle(words.title)
                    .setContentText(words.body)
                    .setContentIntent(context.openTodayIntent(NOTICE_ID))
                    .setAutoCancel(true)
                    .build()
                @Suppress("MissingPermission")
                NotificationManagerCompat.from(context).notify(NOTICE_ID, notification)
            }
        }
        runSuspendCatching { plan() }
        return Result.success()
    }
}

private const val WORK_NAME = "evening-summary"
private const val CHANNEL = "summary"
private const val NOTICE_ID = 1430
