package com.ptut.expense.domain.backup

import com.ptut.expense.domain.today.GetHomeTodayUseCase
import com.ptut.expense.platform.files.MAX_BACKUP_BYTES
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate

/** FR-22's file: its name and what goes in it. */
data class LedgerExport(val fileName: String, val contents: String)

/** The home date in the name, so two exports on the same evening in two zones do not disagree. */
fun ledgerFileName(today: LocalDate): String = "ptut-ledger-$today.json"

/** FR-22 out: the whole ledger as the archive writes it, named for today. Where it is saved is the reader's pick. */
class BuildLedgerExportUseCase(
    private val archive: LedgerArchive,
    private val homeToday: GetHomeTodayUseCase = GetHomeTodayUseCase(),
    private val work: CoroutineDispatcher = Dispatchers.Default,
    private val mostBytes: Int = MAX_BACKUP_BYTES,
) {
    /** @param password locks the file; null writes it for anyone to read, which the reader has to have asked for. */
    suspend operator fun invoke(password: String?): LedgerExport {
        val ledger = archive.export()
        val contents = if (password == null) ledger else withContext(work) { SealedBackup.seal(ledger, password) }
        // Locked, it is a third bigger than the ledger inside and all one-byte letters.
        check(password == null || contents.length <= mostBytes) { "The locked file is too big to import" }
        return LedgerExport(ledgerFileName(homeToday()), contents)
    }
}
