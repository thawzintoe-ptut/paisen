package com.ptut.expense.domain.backup

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/** #220: where one restore stands, from a chosen file to the merge. Import my data and first run's RESTORE share it. */
sealed interface RestoreStep {
    data object Idle : RestoreStep

    /** The chosen file is being read and checked. Nothing is merged yet. */
    data object Reading : RestoreStep

    /** The file is locked. [refused] once a password did not open it; the file still waits for the right one. */
    data class NeedsPassword(val refused: Boolean = false) : RestoreStep

    /** What the file holds, asked about before anything merges. */
    data class Preview(val holds: BackupPreview) : RestoreStep

    /** The file was refused, at the preview or at the merge; the ledger is as it was. */
    data class Refused(val reason: BackupProblem) : RestoreStep

    data object Importing : RestoreStep

    data class Done(val report: MergeReport) : RestoreStep
}

/**
 * Read, unlock when the file is locked, preview, then import or cancel, over one [LedgerArchive]. The picker stays with each screen,
 * so backing out of it never reaches here. A failure that is not a refusal goes back to
 * [RestoreStep.Idle] and is thrown for the screen to word.
 */
class RestoreDriver(
    private val archive: LedgerArchive,
    private val work: CoroutineDispatcher = Dispatchers.Default,
) {

    private val current = MutableStateFlow<RestoreStep>(RestoreStep.Idle)

    val step: StateFlow<RestoreStep> = current.asStateFlow()

    private var chosen: String? = null

    private var locked: SealedLedger? = null

    /** The text a picker returned: previewed, asked for its password, or refused. */
    suspend fun read(text: String) {
        chosen = null
        locked = null
        current.value = RestoreStep.Reading
        current.value = refusing {
            locked = SealedBackup.of(text)
            if (locked == null) previewing(text) else RestoreStep.NeedsPassword()
        }
    }

    /** Tries [password] on the locked file: previewed, refused, or asked again. The step stays put while it is tried. */
    suspend fun unlock(password: String) {
        val file = locked ?: return
        current.value = RestoreStep.NeedsPassword()
        val next = refusing {
            val text = withContext(work) { file.open(password) }
            if (text == null) RestoreStep.NeedsPassword(refused = true) else previewing(text)
        }
        // Trying takes a second or more, and Cancel may have come first.
        if (locked !== file) {
            chosen = null
            return
        }
        if (next !is RestoreStep.NeedsPassword) locked = null
        current.value = next
    }

    private suspend fun previewing(text: String): RestoreStep {
        val holds = archive.preview(text)
        chosen = text
        return RestoreStep.Preview(holds)
    }

    /**
     * Merges the previewed file; [around] wraps the merge for a screen that does work beside it.
     * Null when no file waits, or when the archive refused it.
     */
    suspend fun import(around: suspend (merge: suspend () -> MergeReport) -> MergeReport = { merge -> merge() }): MergeReport? {
        val text = chosen ?: return null
        chosen = null
        current.value = RestoreStep.Importing
        val done = refusing { RestoreStep.Done(around { archive.restore(text) }) }
        current.value = done
        return (done as? RestoreStep.Done)?.report
    }

    /** Cancel on the password or the preview, or a failure the screen has worded: the file is let go and nothing has changed. */
    fun cancel() {
        chosen = null
        locked = null
        current.value = RestoreStep.Idle
    }

    private inline fun refusing(work: () -> RestoreStep): RestoreStep = try {
        work()
    } catch (refusal: BackupUnreadable) {
        RestoreStep.Refused(refusal.problem)
    } catch (failure: Throwable) {
        cancel()
        throw failure
    }
}
