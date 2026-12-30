package com.ptut.expense.data.local

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull

class LedgerGateTest {

    private class MemoryFiles(val disk: MutableMap<String, ByteArray> = mutableMapOf()) : LedgerFiles {
        override fun exists(path: String) = path in disk
        override fun namesBeside(path: String) = disk.keys.map { it.substringAfterLast('/') }.sorted()
        override fun copy(from: String, to: String) {
            disk[to] = disk.getValue(from).copyOf()
        }
        override fun move(from: String, to: String) {
            disk[to] = disk.remove(from)!!
        }
        override fun read(path: String) = disk.getValue(path)
        override fun delete(path: String) {
            disk.remove(path)
        }
    }

    private val files = MemoryFiles(mutableMapOf(DB to byteArrayOf(1), "$DB-wal" to byteArrayOf(2)))

    @Test
    fun aLedgerThatOpensGoesStraightToTheShellAndCopiesNothing() {
        val gate = LedgerGate(DB, files, now = { NOW }) { "database" }

        assertEquals(LedgerOpen.Ready("database"), gate.state.value)
        assertEquals("database", gate.database())
        assertEquals(setOf(DB, "$DB-wal"), files.disk.keys)
    }

    @Test
    fun aRefusedLedgerShowsRecoveryAndKeepsEveryFileWithACopyBeside() {
        val gate = LedgerGate<String>(DB, files, now = { NOW }) { error("identity mismatch") }

        assertEquals(LedgerOpen.Unopened("$DB.unopened-$NOW"), gate.state.value)
        assertEquals(setOf(DB, "$DB-wal", "$DB.unopened-$NOW", "$DB.unopened-$NOW-wal"), files.disk.keys)
        assertFailsWith<IllegalStateException> { gate.database() }
    }

    @Test
    fun startingFreshMovesTheRefusedFileAsideAndOpensAnEmptyLedger() {
        var refuse = true
        val gate = LedgerGate(DB, files, now = { NOW }) { if (refuse) error("downgrade") else "fresh" }
        refuse = false

        gate.startFresh()

        assertIs<LedgerOpen.Ready<String>>(gate.state.value)
        assertEquals(setOf("$DB.set-aside-$NOW", "$DB.set-aside-$NOW-wal"), files.disk.keys)
    }

    @Test
    fun anExportMergesTheNewestChangesIntoACopyOfTheKeptFile() {
        val gate = refusedGate { path -> files.disk[path] = files.disk.getValue(path) + files.disk.getValue("$path-wal") }
        val before = files.disk.mapValues { it.value.toList() }

        assertContentEquals(byteArrayOf(1, 2), gate.exportKeptCopy())
        assertEquals(before, files.disk.mapValues { it.value.toList() })
    }

    @Test
    fun aFileTooBrokenToMergeIsExportedAsItIs() {
        val gate = refusedGate { path ->
            files.disk[path] = byteArrayOf(9)
            error("file is not a database")
        }
        val before = files.disk.mapValues { it.value.toList() }

        assertContentEquals(byteArrayOf(1), gate.exportKeptCopy())
        assertEquals(before, files.disk.mapValues { it.value.toList() })
    }

    @Test
    fun aLedgerThatOpenedHasNothingToExport() {
        assertNull(LedgerGate(DB, files, now = { NOW }) { "database" }.exportKeptCopy())
    }

    private fun refusedGate(merge: (String) -> Unit) = LedgerGate<String>(DB, files, now = { NOW }, mergeChanges = merge) { error("downgrade") }

    private companion object {
        const val DB = "/data/ptut-expense.db"
        const val NOW = 1_700_000_000_000L
    }
}
