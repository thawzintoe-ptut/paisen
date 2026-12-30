package com.ptut.expense.domain.backup

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class RestoreDriverTest {

    private val holds = BackupPreview(transactions = 2, oldestEpochMillis = null, groups = 0, categories = 0, subCategories = 0, shopRules = 0)
    private val report = MergeReport(added = 2, alreadyHeld = 0)

    @Test
    fun `a file that reads waits on its preview and merges on import`() = runTest {
        val archive = FakeArchive()
        val driver = RestoreDriver(archive)

        driver.read("a file")
        assertEquals(RestoreStep.Preview(holds), driver.step.value)

        assertEquals(report, driver.import())
        assertEquals(RestoreStep.Done(report), driver.step.value)
        assertEquals(listOf("a file"), archive.restored)
    }

    @Test
    fun `a refused preview names the problem and leaves nothing to import`() = runTest {
        val archive = FakeArchive(previewFails = BackupUnreadable(BackupProblem.OtherVersion(9)))
        val driver = RestoreDriver(archive)

        driver.read("a newer file")

        assertEquals(RestoreStep.Refused(BackupProblem.OtherVersion(9)), driver.step.value)
        assertNull(driver.import())
        assertEquals(emptyList(), archive.restored)
    }

    @Test
    fun `a file refused at the merge is refused and not done`() = runTest {
        val driver = RestoreDriver(FakeArchive(restoreFails = BackupUnreadable(BackupProblem.OtherHome("MMK", "THB"))))

        driver.read("a kyat file")

        assertNull(driver.import())
        assertEquals(RestoreStep.Refused(BackupProblem.OtherHome("MMK", "THB")), driver.step.value)
    }

    @Test
    fun `a failure that is not a refusal goes back to idle and is thrown`() = runTest {
        val driver = RestoreDriver(FakeArchive(previewFails = IllegalStateException("disk")))

        assertFailsWith<IllegalStateException> { driver.read("a file") }

        assertEquals(RestoreStep.Idle, driver.step.value)
    }

    @Test
    fun `cancel lets the file go`() = runTest {
        val archive = FakeArchive()
        val driver = RestoreDriver(archive)
        driver.read("a file")

        driver.cancel()

        assertEquals(RestoreStep.Idle, driver.step.value)
        assertNull(driver.import())
        assertEquals(emptyList(), archive.restored)
    }

    @Test
    fun `the wrapper runs around the merge`() = runTest {
        val order = mutableListOf<String>()
        val driver = RestoreDriver(FakeArchive(onRestore = { order += "merge" }))
        driver.read("a file")

        driver.import { merge ->
            order += "before"
            merge()
        }

        assertEquals(listOf("before", "merge"), order)
    }

    @Test
    fun `a locked file asks for its password and nothing is read yet`() = runTest {
        val archive = FakeArchive()
        val driver = lockedDriver(archive)

        driver.read(locked)

        assertEquals(RestoreStep.NeedsPassword(), driver.step.value)
        assertEquals(emptyList(), archive.previewed)
        assertNull(driver.import())
    }

    @Test
    fun `the right password previews what is inside and import merges it`() = runTest {
        val archive = FakeArchive()
        val driver = lockedDriver(archive)
        driver.read(locked)

        driver.unlock(PASSWORD)

        assertEquals(RestoreStep.Preview(holds), driver.step.value)
        assertEquals(report, driver.import())
        assertEquals(listOf("a file"), archive.restored)
    }

    @Test
    fun `a wrong password asks again and the right one then works on the same file`() = runTest {
        val driver = lockedDriver(FakeArchive())
        driver.read(locked)

        driver.unlock("not the password")
        assertEquals(RestoreStep.NeedsPassword(refused = true), driver.step.value)

        driver.unlock(PASSWORD)
        assertEquals(RestoreStep.Preview(holds), driver.step.value)
    }

    @Test
    fun `cancel on the password lets the file go`() = runTest {
        val driver = lockedDriver(FakeArchive())
        driver.read(locked)

        driver.cancel()
        driver.unlock(PASSWORD)

        assertEquals(RestoreStep.Idle, driver.step.value)
    }

    @Test
    fun `cancel while the password is being tried stays cancelled`() = runTest {
        val archive = FakeArchive()
        val held = CompletableDeferred<Unit>()
        val driver = lockedDriver(object : LedgerArchive by archive {
            override suspend fun preview(json: String): BackupPreview {
                held.await()
                return archive.preview(json)
            }
        })
        driver.read(locked)

        val trying = launch { driver.unlock(PASSWORD) }
        runCurrent()
        driver.cancel()
        held.complete(Unit)
        trying.join()

        assertEquals(RestoreStep.Idle, driver.step.value)
        assertNull(driver.import())
        assertEquals(emptyList(), archive.restored)
    }

    @Test
    fun `a file refused once it is open says why and drops the lock`() = runTest {
        val driver = lockedDriver(FakeArchive(previewFails = BackupUnreadable(BackupProblem.OtherVersion(11))))
        driver.read(locked)

        driver.unlock(PASSWORD)

        assertEquals(RestoreStep.Refused(BackupProblem.OtherVersion(11)), driver.step.value)
    }

    @Test
    fun `a lock no password can open is refused before it asks`() = runTest {
        val driver = lockedDriver(FakeArchive())

        driver.read(locked.replace("\"rounds\":100000", "\"rounds\":1"))

        assertEquals(RestoreStep.Refused(BackupProblem.NotReadable), driver.step.value)
    }

    @Test
    fun `a plain file chosen after a locked one never asks`() = runTest {
        val archive = FakeArchive()
        val driver = lockedDriver(archive)
        driver.read(locked)

        driver.read("a plain file")

        assertEquals(RestoreStep.Preview(holds), driver.step.value)
        assertEquals(listOf("a plain file"), archive.previewed)
    }

    private fun TestScope.lockedDriver(archive: LedgerArchive) = RestoreDriver(archive, work = StandardTestDispatcher(testScheduler))

    private inner class FakeArchive(
        private val previewFails: Exception? = null,
        private val restoreFails: Exception? = null,
        private val onRestore: () -> Unit = {},
    ) : LedgerArchive {
        val previewed = mutableListOf<String>()
        val restored = mutableListOf<String>()

        override suspend fun export(): String = ""

        override suspend fun preview(json: String): BackupPreview {
            previewFails?.let { throw it }
            previewed += json
            return holds
        }

        override suspend fun restore(json: String): MergeReport {
            restoreFails?.let { throw it }
            onRestore()
            restored += json
            return report
        }
    }

    private companion object {
        const val PASSWORD = "correct horse"
        val locked = SealedBackup.seal("a file", PASSWORD, rounds = 100_000)
    }
}
