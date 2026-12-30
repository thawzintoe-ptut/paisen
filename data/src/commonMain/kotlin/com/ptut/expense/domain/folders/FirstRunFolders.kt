package com.ptut.expense.domain.folders

import kotlinx.coroutines.flow.first

/**
 * Names a banking app's own folder is likely to carry. Assumption 1 in the spec, still unverified,
 * which is why this matches loosely and in one place.
 *
 * Only used to pick a folder on a first run. Everything after that is the reader's choice, so a
 * miss here costs one switch on the Photo folders screen rather than an import that never happens.
 */
private val LIKELY_SLIP_FOLDERS = listOf("K PLUS", "KPLUS")

/**
 * US-1's promise on a fresh install: pay as usual, and the ledger fills itself. A reader who has
 * never opened Settings still has to be importing, so the folder every Thai K PLUS user has is
 * switched on without being asked.
 *
 * It runs once and never again — [WatchedFolderRepository.known] is non-empty from the first seed
 * onwards, and a row survives being switched off, so a reader who turns everything off is not
 * handed K PLUS back on the next launch.
 */
class FirstRunFolders(
    private val catalog: FolderCatalog,
    private val folders: WatchedFolderRepository,
) {

    /** True when it added a folder, once the shared list shows it too, so a scan started next reads it. */
    suspend fun seed(): Boolean {
        if (folders.known().isNotEmpty()) return false

        val added = catalog.available().filter { it.isKPlus }
        if (added.isEmpty()) return false
        added.forEach { folders.watch(it.id, it.name, it.path) }
        folders.folders.first { list -> list.map { it.id }.containsAll(added.map { it.id }) }
        return true
    }
}

/** K PLUS's own folder, the one watched without asking. */
val DeviceFolder.isKPlus: Boolean get() = LIKELY_SLIP_FOLDERS.any { name.contains(it, ignoreCase = true) }
