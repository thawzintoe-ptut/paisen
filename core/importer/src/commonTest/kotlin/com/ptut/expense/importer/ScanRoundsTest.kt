package com.ptut.expense.importer

import com.ptut.expense.domain.ImportOutcome
import com.ptut.expense.domain.folders.FakeFolders
import com.ptut.expense.domain.folders.WatchedFolder
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ScanRoundsTest {

    @Test
    fun `a run that filled a folder's share runs again until the fifth`() {
        assertEquals(listOf(true, true, true, true, false), (1..5).map { full().movedOn(round = it) })
    }

    @Test
    fun `a run that read everything is the last`() {
        assertFalse(full().copy(found = 199).movedOn())
        assertFalse(full().copy(found = 0).movedOn())
    }

    @Test
    fun `two folders share a run so half of it can be a full one`() {
        val before = mapOf("a" to 0L, "b" to 0L)
        val after = mapOf("a" to 9L, "b" to 0L)

        assertTrue(full().copy(found = 100).needsAnotherRun(before, after, round = 1))
        assertFalse(full().copy(found = 99).needsAnotherRun(before, after, round = 1))
    }

    /** Under "Select photos" no floor moves, and the next run would list the same 200. */
    @Test
    fun `a run that got no further is not repeated`() {
        assertFalse(full().needsAnotherRun(before = mapOf("a" to 5L), after = mapOf("a" to 5L), round = 1))
    }

    /** Photo access taken away half-way: the next run would only fail again. */
    @Test
    fun `a failed run is not repeated`() {
        assertFalse(full().copy(outcome = ImportOutcome.Failure).movedOn())
    }

    @Test
    fun `shared pictures alone do not start another run`() {
        assertFalse(full().needsAnotherRun(before = emptyMap(), after = emptyMap(), round = 1))
    }

    @Test
    fun `only watched folders count as read through`() = runTest {
        val folders = FakeFolders(listOf(folder("a", watched = true), folder("b", watched = false)))
        folders.recordScan("a", throughSeconds = 7, checkedAtEpochMillis = 0)
        folders.recordScan("b", throughSeconds = 8, checkedAtEpochMillis = 0)

        assertEquals(mapOf("a" to 7L), folders.readThrough())
    }

    private fun ImportSummary.movedOn(round: Int = 1) = needsAnotherRun(before = mapOf("a" to 0L), after = mapOf("a" to 9L), round = round)

    private fun full() = ImportSummary(ImportOutcome.Success, found = 200, filed = 0, queued = 0, alreadySeen = 0, unreadable = 200)

    private fun folder(id: String, watched: Boolean) = WatchedFolder(id = id, name = id, path = id, slipsRead = 0, checked = true, watched = watched)
}
