package com.ptut.expense.domain.app

import com.ptut.expense.domain.folders.FirstRunFolders
import com.ptut.expense.domain.runSuspendCatching
import com.ptut.expense.importer.SlipImporter
import com.ptut.expense.platform.work.ScanNow
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope

/**
 * What the shell starts with, neither waiting on the other: NFR-4's sweep on every start, so old evidence goes even
 * without imports, and US-1's folders. The first scan often starts before those are on the list it reads, so a
 * folder added here gets a scan of its own. [firstRun] and [scanNow] may be null.
 */
class RunStartupTasksUseCase(
    private val importer: SlipImporter,
    private val firstRun: FirstRunFolders? = null,
    private val scanNow: ScanNow? = null,
) {
    suspend operator fun invoke() {
        supervisorScope {
            // Each runs again on the next start, so a failed one must not end this one.
            launch { runSuspendCatching { importer.sweep() } }
            launch { runSuspendCatching { if (firstRun?.seed() == true) scanNow?.invoke() } }
        }
    }
}
