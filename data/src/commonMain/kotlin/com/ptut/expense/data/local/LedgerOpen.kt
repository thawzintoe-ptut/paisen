package com.ptut.expense.data.local

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** What opening the ledger at launch gave: the database, or a copy kept beside a file Room refused. */
sealed interface LedgerOpen<out D> {
    data class Ready<D>(val database: D) : LedgerOpen<D>

    /** [keptCopy] is the path of the copied main file; its -wal and -shm sit beside it when they existed. */
    data class Unopened(val keptCopy: String) : LedgerOpen<Nothing>
}

/** A ledger Room refused, still on the phone. [path] is its main file, as in [LedgerOpen.Unopened]. */
data class OldLedger(val path: String, val keptAtEpochMillis: Long)

/** The few file moves recovery needs, so the decision is testable without a disk. */
interface LedgerFiles {
    fun exists(path: String): Boolean

    /** The names of the files in [path]'s folder. Empty when the folder cannot be read. */
    fun namesBeside(path: String): List<String>
    fun copy(from: String, to: String)
    fun move(from: String, to: String)
    fun read(path: String): ByteArray
    fun delete(path: String)
}

/**
 * Opens the ledger once at launch. A file Room refuses (an identity mismatch, a downgrade, a corrupt
 * page) is copied aside first, so whatever the person picks next, the original bytes survive. Only an
 * exact copy of a ledger that stays is deleted unasked; [deleteOld] is the person's own choice.
 */
class LedgerGate<D>(
    private val path: String,
    private val files: LedgerFiles,
    private val now: () -> Long,
    /** Folds the -wal beside a ledger file into it. It only ever gets a copy. */
    private val mergeChanges: (path: String) -> Unit = {},
    private val open: () -> D,
) {
    private val current = MutableStateFlow(tryOpen())
    val state: StateFlow<LedgerOpen<D>> = current.asStateFlow()

    private val old = MutableStateFlow(keptLedgers())

    /** Every refused ledger still on the phone, newest first. */
    val oldLedgers: StateFlow<List<OldLedger>> = old.asStateFlow()

    /** The open database. Only the shell asks for it, and only after [state] said Ready. */
    fun database(): D = (current.value as? LedgerOpen.Ready)?.database ?: error("The ledger did not open.")

    /** The ledger refused at this launch as one file, or null when it opened. */
    fun exportKeptCopy(): ByteArray? = (current.value as? LedgerOpen.Unopened)?.let { export(it.keptCopy) }

    fun exportOld(ledger: OldLedger): ByteArray = export(ledger.path)

    /** False when the phone would not delete it. It is then still listed. */
    fun deleteOld(ledger: OldLedger): Boolean {
        val deleted = ledger in keptLedgers() && delete(ledger.path)
        old.value = keptLedgers()
        return deleted
    }

    /** Deletes each exact copy of a ledger that is kept anyway. Older versions made one at every refused start. */
    fun dropSpares() {
        val unique = mutableListOf<OldLedger>()
        keptLedgers().forEach { ledger ->
            val dropped = unique.any { same(it.path, ledger.path) } && delete(ledger.path)
            if (!dropped) unique += ledger
        }
        old.value = unique
    }

    /**
     * The newest rows can be only in the -wal, so they are merged into a copy first. A file too broken to
     * merge comes back as it is.
     */
    private fun export(kept: String): ByteArray {
        val whole = kept + EXPORT
        return try {
            deleteAll(whole)
            // Not the -shm: SQLite makes its own from the -wal.
            listOf("", "-wal").forEach { suffix -> if (files.exists(kept + suffix)) files.copy(kept + suffix, whole + suffix) }
            mergeChanges(whole)
            files.read(whole)
        } catch (broken: Exception) {
            files.read(kept)
        } finally {
            deleteAll(whole)
        }
    }

    /** Moves the refused file aside, drops the copy it no longer needs, and opens an empty ledger. */
    fun startFresh() {
        if (current.value is LedgerOpen.Ready) return
        val aside = path + SET_ASIDE + now()
        SIDE_FILES.forEach { suffix -> if (files.exists(path + suffix)) files.move(path + suffix, aside + suffix) }
        dropSpares()
        current.value = tryOpen()
    }

    private fun tryOpen(): LedgerOpen<D> = try {
        LedgerOpen.Ready(open())
    } catch (refused: Exception) {
        LedgerOpen.Unopened(keepUnopened())
    }

    private fun keepUnopened(): String {
        keptLedgers().firstOrNull { same(it.path, path) }?.let { return it.path }
        val kept = path + UNOPENED + now()
        SIDE_FILES.forEach { suffix -> if (files.exists(path + suffix)) files.copy(path + suffix, kept + suffix) }
        return kept
    }

    private fun keptLedgers(): List<OldLedger> {
        val live = path.substringAfterLast('/')
        return files.namesBeside(path).mapNotNull { name ->
            val mark = listOf(SET_ASIDE, UNOPENED).firstOrNull { name.startsWith(live + it) } ?: return@mapNotNull null
            // A side file ends in "-wal" or "-shm", so only a main file reads as a time.
            val keptAt = name.removePrefix(live + mark).toLongOrNull() ?: return@mapNotNull null
            OldLedger(path + mark + keptAt, keptAt)
        }.sortedByDescending { it.keptAtEpochMillis }
    }

    /** A file that cannot be read counts as different, so it is never deleted as a copy. */
    private fun same(one: String, other: String): Boolean = try {
        listOf("", "-wal").all { suffix ->
            val both = files.exists(one + suffix) && files.exists(other + suffix)
            if (both) files.read(one + suffix).contentEquals(files.read(other + suffix)) else files.exists(one + suffix) == files.exists(other + suffix)
        }
    } catch (unreadable: Exception) {
        false
    }

    private fun delete(kept: String): Boolean = try {
        // Left behind when the app died during an export.
        deleteAll(kept + EXPORT)
        deleteAll(kept)
        true
    } catch (refused: Exception) {
        false
    }

    /** The main file last: while it is there, the ledger is still listed and can be deleted again. */
    private fun deleteAll(path: String) = SIDE_FILES.reversed().forEach { suffix -> if (files.exists(path + suffix)) files.delete(path + suffix) }

    private companion object {
        const val UNOPENED = ".unopened-"
        const val SET_ASIDE = ".set-aside-"
        const val EXPORT = ".export"
        val SIDE_FILES = listOf("", "-wal", "-shm")
    }
}
