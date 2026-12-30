package com.ptut.expense.domain.today

import com.ptut.expense.domain.Direction
import com.ptut.expense.domain.ImportFreshness
import com.ptut.expense.domain.ImportOutcome
import com.ptut.expense.domain.ImportRun
import com.ptut.expense.domain.ImportStopReason
import com.ptut.expense.domain.QueuedSlip
import com.ptut.expense.domain.ReviewReason
import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.Transaction
import com.ptut.expense.domain.TransactionSource
import com.ptut.expense.domain.folders.FakeFolders
import com.ptut.expense.domain.folders.WatchedFolder
import com.ptut.expense.domain.folders.WatchedFolderRepository
import com.ptut.expense.domain.settings.FIRST_FIND_SEEN
import com.ptut.expense.domain.settings.ObserveAppChoicesUseCase
import com.ptut.expense.domain.settings.appSettings
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NoSlipsUseCasesTest {

    @Test
    fun `a checked folder with nothing in it is named`() {
        assertEquals(NoSlips.Looked(listOf("K PLUS")), noSlips())
    }

    @Test
    fun `every folder read is named and one no longer watched is not`() {
        val folders = listOf(folder("K PLUS"), folder("Old album", watched = false), folder("Screenshots"))

        assertEquals(NoSlips.Looked(listOf("K PLUS", "Screenshots")), noSlips(folders = folders))
    }

    @Test
    fun `no folder watched is said apart from an empty one`() {
        assertEquals(NoSlips.NoFolder, noSlips(folders = emptyList()))
        assertEquals(NoSlips.NoFolder, noSlips(folders = listOf(folder("K PLUS", watched = false))))
    }

    @Test
    fun `a slip that ever came from a folder ends it`() {
        assertNull(noSlips(lastWithSlips = run().copy(queued = 1, folders = listOf("K PLUS"))))
        assertNull(noSlips(folders = listOf(folder("K PLUS").copy(slipsRead = 1))))
        assertNull(noSlips(folders = listOf(folder("K PLUS"), folder("Old album", watched = false).copy(slipsRead = 1))))
    }

    /** Dropped for their language, so the run names no folder. They have a card of their own. */
    @Test
    fun `slips saved in Thai end it`() {
        assertNull(noSlips(lastWithSlips = run().copy(thaiSlips = 2)))
    }

    /** Picked by hand, read as nothing and discarded: the folder is still the wrong one. */
    @Test
    fun `a picked picture that was no slip does not end it`() {
        assertEquals(NoSlips.Looked(listOf("K PLUS")), noSlips(lastWithSlips = run().copy(queued = 1)))
    }

    @Test
    fun `a slip in the ledger ends it and a typed purchase does not`() {
        assertNull(noSlips(ledger = listOf(row(TransactionSource.Scan))))
        assertNull(noSlips(ledger = listOf(row(TransactionSource.Share))))
        assertEquals(NoSlips.Looked(listOf("K PLUS")), noSlips(ledger = listOf(row(TransactionSource.Manual), row(TransactionSource.Gemini))))
    }

    @Test
    fun `a slip waiting in To check ends it`() {
        assertNull(noSlips(queued = listOf(slip())))
    }

    @Test
    fun `a folder nobody has looked in yet waits`() {
        assertNull(noSlips(folders = listOf(folder("K PLUS"), folder("Screenshots", checked = false))))
    }

    /** One run reads 200 pictures, so a full one may have left the slip for the next. */
    @Test
    fun `a folder read only in part waits`() {
        assertNull(noSlips(runs = listOf(run(pictures = 200))))
        assertEquals(NoSlips.Looked(listOf("K PLUS")), noSlips(runs = listOf(run(pictures = 199))))
    }

    @Test
    fun `two folders share a run so half of it can be a full one`() {
        val two = listOf(folder("K PLUS"), folder("Screenshots"))

        assertNull(noSlips(folders = two, runs = listOf(run(pictures = 100))))
        assertEquals(NoSlips.Looked(listOf("K PLUS", "Screenshots")), noSlips(folders = two, runs = listOf(run(pictures = 99))))
    }

    @Test
    fun `the newest finished run decides and not one still going`() {
        val going = run(pictures = 0).copy(finishedAtEpochMillis = null, outcome = ImportOutcome.Running)

        assertNull(noSlips(runs = listOf(going, run(pictures = 200), run(pictures = 0))))
        assertEquals(NoSlips.Looked(listOf("K PLUS")), noSlips(runs = listOf(going, run(pictures = 0), run(pictures = 200))))
    }

    @Test
    fun `pictures still being read wait`() {
        assertNull(noSlips(reading = true))
    }

    /** Each of these has a banner of its own on Today. */
    @Test
    fun `an import problem speaks alone`() {
        val problems = listOf(
            ImportHealth.Stopped(ImportStopReason.PhotoAccessOff),
            ImportHealth.OnlyPicked,
            ImportHealth.NeverRun,
            ImportHealth.PhotosOff,
            ImportHealth.Ran(0, ImportFreshness.Stale),
            ImportHealth.Ran(0, ImportFreshness.Broken),
        )

        problems.forEach { assertNull(noSlips(health = it), "$it") }
    }

    @Test
    fun `not now is kept and leaves the other tips`() = runTest {
        val settings = appSettings()
        settings.setPlay(settings.choices.value.play.copy(seenTips = setOf(FIRST_FIND_SEEN)))
        assertTrue(NoSlipsHelpUseCase(ObserveAppChoicesUseCase(settings), settings, FakeFolders()).due().first())

        NoSlipsHelpUseCase(ObserveAppChoicesUseCase(settings), settings, FakeFolders()).dismiss()

        assertFalse(NoSlipsHelpUseCase(ObserveAppChoicesUseCase(settings), settings, FakeFolders()).due().first())
        assertTrue(FIRST_FIND_SEEN in settings.choices.value.play.seenTips)
    }

    /** The shared list starts empty while the app opens, and "No folder is chosen" would flash. */
    @Test
    fun `help waits until the folder list has been read`() = runTest {
        val held = FakeFolders()
        val opening = object : WatchedFolderRepository by held {
            override suspend fun known() = listOf(folder("K PLUS"))
        }
        val settings = appSettings()
        val due = mutableListOf<Boolean>()
        backgroundScope.launch { NoSlipsHelpUseCase(ObserveAppChoicesUseCase(settings), settings, opening).due().collect { due += it } }
        runCurrent()
        assertEquals(emptyList(), due)

        held.folders.value = listOf(folder("K PLUS"))
        runCurrent()

        assertEquals(listOf(true), due)
    }

    private fun noSlips(
        health: ImportHealth = ImportHealth.Ran(0, ImportFreshness.Fresh),
        runs: List<ImportRun> = listOf(run()),
        lastWithSlips: ImportRun? = null,
        ledger: List<Transaction> = emptyList(),
        queued: List<QueuedSlip> = emptyList(),
        folders: List<WatchedFolder> = listOf(folder("K PLUS")),
        reading: Boolean = false,
    ) = GetNoSlipsUseCase()(health, runs, lastWithSlips, ledger, queued, folders, reading)

    private fun folder(name: String, watched: Boolean = true, checked: Boolean = true) =
        WatchedFolder(id = name, name = name, path = "DCIM/$name", slipsRead = 0, checked = checked, watched = watched)

    private fun run(pictures: Int = 0) = ImportRun(
        id = "run",
        startedAtEpochMillis = 0,
        finishedAtEpochMillis = 1,
        outcome = ImportOutcome.Success,
        slipsFound = pictures,
        failureReason = null,
    )

    private fun row(source: TransactionSource) = Transaction(
        id = source.name,
        occurredAtEpochMillis = 0,
        amount = Satang.Zero,
        direction = Direction.Expense,
        categoryId = null,
        counterparty = null,
        source = source,
    )

    private fun slip() = QueuedSlip(
        id = "slip",
        merchant = "",
        occurredAtEpochMillis = 0,
        note = "",
        amount = null,
        reason = ReviewReason.Unreadable,
        capturedAtEpochMillis = 0,
    )
}
