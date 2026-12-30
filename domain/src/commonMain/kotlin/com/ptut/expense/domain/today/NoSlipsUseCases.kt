package com.ptut.expense.domain.today

import com.ptut.expense.domain.ImportFreshness
import com.ptut.expense.domain.ImportOutcome
import com.ptut.expense.domain.ImportRun
import com.ptut.expense.domain.QueuedSlip
import com.ptut.expense.domain.Transaction
import com.ptut.expense.domain.folders.WatchedFolder
import com.ptut.expense.domain.folders.WatchedFolderRepository
import com.ptut.expense.domain.folders.watched
import com.ptut.expense.domain.isAutomatic
import com.ptut.expense.domain.readEverything
import com.ptut.expense.domain.settings.AppSettings
import com.ptut.expense.domain.settings.NO_SLIPS_SEEN
import com.ptut.expense.domain.settings.ObserveAppChoicesUseCase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map

/** Why no slip has ever come in, for the reader who allowed photos and is still waiting for the first. */
sealed interface NoSlips {
    data object NoFolder : NoSlips

    /** Read to the end, and no slip in any of them. */
    data class Looked(val folders: List<String>) : NoSlips
}

/** Null once any slip came from a folder or is kept, while pictures are still to be read, and under an import problem, which has its own banner. */
class GetNoSlipsUseCase {
    operator fun invoke(
        health: ImportHealth,
        runs: List<ImportRun>,
        lastWithSlips: ImportRun?,
        ledger: List<Transaction>,
        queued: List<QueuedSlip>,
        folders: List<WatchedFolder>,
        reading: Boolean,
    ): NoSlips? {
        if ((health as? ImportHealth.Ran)?.freshness != ImportFreshness.Fresh) return null
        // With neither a folder nor a Thai slip, the run only kept a picture picked by hand, which may have been no slip.
        if (lastWithSlips != null && (lastWithSlips.folders.isNotEmpty() || lastWithSlips.thaiSlips > 0)) return null
        if (folders.any { it.slipsRead > 0 }) return null
        if (queued.isNotEmpty() || ledger.any { it.source.isAutomatic }) return null
        val watched = folders.watched()
        if (watched.isEmpty()) return NoSlips.NoFolder
        val finished = runs.firstOrNull { it.outcome == ImportOutcome.Success } ?: return null
        if (reading || watched.any { !it.checked } || !finished.readEverything(watched.size)) return null
        return NoSlips.Looked(watched.map { it.name })
    }
}

/** Not now on the card for [NoSlips], once each install. */
class NoSlipsHelpUseCase(
    private val choices: ObserveAppChoicesUseCase,
    private val settings: AppSettings,
    private val folders: WatchedFolderRepository,
) {
    /** Silent until the folder list is read: it starts empty as the app opens, which would say no folder is chosen. */
    fun due(): Flow<Boolean> = flow {
        val known = folders.known().size
        folders.folders.first { it.size >= known }
        emitAll(choices().map { NO_SLIPS_SEEN !in it.play.seenTips }.distinctUntilChanged())
    }

    fun dismiss() = settings.setPlay(settings.choices.value.play.let { it.copy(seenTips = it.seenTips + NO_SLIPS_SEEN) })
}
