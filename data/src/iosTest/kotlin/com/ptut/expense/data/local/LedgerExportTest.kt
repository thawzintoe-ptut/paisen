package com.ptut.expense.data.local

import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull

/** A real file that Room refuses, since only SQLite knows what the -wal beside it holds. */
class LedgerExportTest {

    private val disk = FileSystem.SYSTEM
    private val folder = FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "ledger-export-${Random.nextLong()}"
    private val ledger = folder / "ledger.db"

    @BeforeTest
    fun makeFolder() = disk.createDirectories(folder)

    @AfterTest
    fun deleteFolder() = disk.deleteRecursively(folder)

    @Test
    fun rowsThatAreOnlyInTheWalFileAreInTheExport() {
        leaveLedger()
        val gate = ledgerGate(ledger.toString(), now = { NOW }) { Room.databaseBuilder<PtutDatabase>(name = ledger.toString()) }
        assertIs<LedgerOpen.Unopened>(gate.state.value)
        val kept = disk.list(folder)

        val export = folder / "export.db"
        disk.write(export) { write(assertNotNull(gate.exportKeptCopy())) }

        assertEquals(listOf(85L, 120L, 40L), amounts(export))
        assertEquals(kept, disk.list(folder) - export)
    }

    /** What a phone keeps when the app dies: one row in the main file, two more only in the -wal. */
    private fun leaveLedger() {
        val live = folder / "live.db"
        val connection = BundledSQLiteDriver().open(live.toString())
        connection.execSQL("PRAGMA journal_mode=WAL")
        connection.execSQL("PRAGMA user_version=$NEWER_THAN_THIS_BUILD")
        connection.execSQL("CREATE TABLE spent (amount INTEGER)")
        connection.execSQL("INSERT INTO spent VALUES (85)")
        connection.execSQL("PRAGMA wal_checkpoint(TRUNCATE)")
        connection.execSQL("INSERT INTO spent VALUES (120)")
        connection.execSQL("INSERT INTO spent VALUES (40)")
        disk.copy(live, ledger)
        disk.copy("$live-wal".toPath(), "$ledger-wal".toPath())
        connection.close()
    }

    private fun amounts(file: Path): List<Long> {
        val connection = BundledSQLiteDriver().open(file.toString())
        val statement = connection.prepare("SELECT amount FROM spent ORDER BY rowid")
        return buildList { while (statement.step()) add(statement.getLong(0)) }.also {
            statement.close()
            connection.close()
        }
    }

    private companion object {
        const val NEWER_THAN_THIS_BUILD = 9_999
        const val NOW = 1_700_000_000_000L
    }
}
