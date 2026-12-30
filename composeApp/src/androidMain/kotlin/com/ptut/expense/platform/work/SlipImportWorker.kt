package com.ptut.expense.platform.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.ptut.expense.domain.categories.ObserveCategoriesUseCase
import com.ptut.expense.domain.folders.WatchedFolderRepository
import com.ptut.expense.domain.runSuspendCatching
import com.ptut.expense.domain.settings.AppSettings
import com.ptut.expense.domain.shared.RunDueRepeatsUseCase
import com.ptut.expense.domain.slip.ObserveQueuedSlipsUseCase
import com.ptut.expense.importer.SlipImporter
import com.ptut.expense.importer.needsAnotherRun
import com.ptut.expense.importer.readThrough
import com.ptut.expense.notify.PlanEveningSummaryUseCase
import com.ptut.expense.sync.SharedSync
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/**
 * FR-2: one import run, off the main thread and outside any screen's lifetime.
 *
 * It owns no rules. WorkManager builds it by reflection, so it takes the importer out of the graph
 * the Application started rather than through its constructor — the one place in the app that does,
 * and only because the framework leaves no other seam.
 */
class SlipImportWorker(context: Context, parameters: WorkerParameters) :
    CoroutineWorker(context, parameters), KoinComponent {

    private val importer: SlipImporter by inject()
    private val settings: AppSettings by inject()
    private val planSummary: PlanEveningSummaryUseCase by inject()
    private val categories: ObserveCategoriesUseCase by inject()
    private val toCheck: ObserveQueuedSlipsUseCase by inject()

    /** #182: repeats due today add themselves in the same background run. */
    private val runDueRepeats: RunDueRepeatsUseCase by inject()

    private val folders: WatchedFolderRepository by inject()

    /** Null in a graph without sync, as on the app's own start. */
    private val sync: SharedSync? by lazy { getKoin().getOrNull<SharedSync>() }

    /**
     * A run that could not scan, or broke off, is a success here too. The importer has already journalled why,
     * US-8's banner already says so, and the fifteen-minute cadence is the retry. A failure would take the run
     * appended behind this one down with it, and that one may hold a slip somebody just shared.
     */
    override suspend fun doWork(): Result {
        runSuspendCatching { importSlips() }
        // A one-off scan runs each time the app opens, so it keeps the hourly shared sync matched to the sign-in.
        applicationContext.matchSharedSyncTo(sync?.takeIf { it.available }?.isSignedIn == true)
        // Here too, not only after the shared pull: repeats in groups on this phone alone need no sign-in.
        runSuspendCatching { runDueRepeats() }
        // #142: the first slip in is what turns the evening summary on.
        runSuspendCatching { planSummary.invoke() }
        return Result.success()
    }

    private suspend fun importSlips() {
        val before = folders.readThrough()
        val summary = importer.run()
        // The fifteen-minute job carries no round: with nobody waiting, the next one goes on from here.
        val round = inputData.getInt(SCAN_ROUND, 0)
        if (round > 0 && summary.needsAnotherRun(before, folders.readThrough(), round)) applicationContext.scanForSlipsNow(round + 1)
        // #141: a notification is a nicety, so it comes last.
        if (settings.choices.value.slipNotices) applicationContext.postSlipNotices(summary, categories().value, waiting = toCheck())
    }
}
