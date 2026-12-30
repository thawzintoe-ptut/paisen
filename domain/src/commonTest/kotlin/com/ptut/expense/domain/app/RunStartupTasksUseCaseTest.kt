package com.ptut.expense.domain.app

import com.ptut.expense.domain.folders.DeviceFolder
import com.ptut.expense.domain.folders.FakeFolders
import com.ptut.expense.domain.folders.FirstRunFolders
import com.ptut.expense.domain.folders.WatchedFolderRepository
import com.ptut.expense.importer.FakeSlipSource
import com.ptut.expense.importer.FakeSlipTextReader
import com.ptut.expense.importer.InMemoryImportStore
import com.ptut.expense.importer.SlipImporter
import com.ptut.expense.platform.work.ScanNow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class RunStartupTasksUseCaseTest {

    /** The first scan starts as first run ends, often before K PLUS is on the list it reads. */
    @Test
    fun `the K PLUS folder added on first run is read at once and only that time`() = runTest {
        val folders = LateFolders(backgroundScope)
        val watchedAtScan = mutableListOf<List<String>>()
        val startup = startup(folders, "K PLUS") { watchedAtScan += folders.folders.value.map { it.name } }

        startup()
        startup()

        assertEquals(listOf(listOf("K PLUS")), watchedAtScan)
    }

    @Test
    fun `a phone with no K PLUS folder starts no scan`() = runTest {
        var scans = 0

        startup(FakeFolders(), "Camera") { scans++ }()

        assertEquals(0, scans)
    }

    private fun startup(folders: WatchedFolderRepository, offered: String, scanNow: ScanNow) = RunStartupTasksUseCase(
        importer = SlipImporter(FakeSlipSource(), FakeSlipTextReader(), InMemoryImportStore()),
        firstRun = FirstRunFolders(catalog = { listOf(DeviceFolder(id = offered, name = offered, path = "Pictures/$offered")) }, folders = folders),
        scanNow = scanNow,
    )

    /** Room's shape: the table has the folder first, the shared list a moment later. */
    private class LateFolders(private val scope: CoroutineScope, private val held: FakeFolders = FakeFolders()) :
        WatchedFolderRepository by held {
        override suspend fun watch(id: String, name: String, path: String) {
            scope.launch {
                delay(50)
                held.watch(id, name, path)
            }
        }
    }
}
