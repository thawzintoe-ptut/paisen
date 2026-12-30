package com.ptut.expense.importer

import com.ptut.expense.domain.ImportOutcome
import com.ptut.expense.domain.folders.WatchedFolderRepository
import com.ptut.expense.domain.folders.watched
import com.ptut.expense.domain.picturesPerFolder

/** Runs back to back while someone waits, so a folder of a thousand pictures is not five quarter-hours. */
private const val SCAN_ROUNDS = 5

/** How far each watched folder has been read, in the seconds its floor is kept in. */
suspend fun WatchedFolderRepository.readThrough(): Map<String, Long> =
    folders.value.watched().associate { it.id to scannedThroughSeconds(it.id) }

/**
 * A run that filled a folder's share left pictures behind it. Not the last [round] in a row, nor one that moved
 * no folder on: the next run would list the same ones, as under "Select photos".
 */
fun ImportSummary.needsAnotherRun(before: Map<String, Long>, after: Map<String, Long>, round: Int): Boolean =
    outcome == ImportOutcome.Success && round < SCAN_ROUNDS && after != before && found >= picturesPerFolder(after.size)
