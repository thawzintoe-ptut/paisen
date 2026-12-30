package com.ptut.expense.recovery

import com.ptut.expense.ViewModelTest
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RecoveryExportViewModelTest : ViewModelTest() {

    private val ledger = "SQLite format 3 and every amount".encodeToByteArray()
    private val shared = mutableListOf<ByteArray>()
    private var reads = 0

    @Test
    fun `the file that is shared is locked`() = runTest {
        val viewModel = viewModel()

        viewModel.export(PASSWORD, shared::add)
        runCurrent()

        val file = shared.single()
        assertContentEquals("Salted__".encodeToByteArray(), file.copyOf(8))
        assertFalse("every amount" in file.decodeToString())
        assertEquals(RecoveryExportUiState(), viewModel.uiState.value)
    }

    @Test
    fun `a cancelled phone check reads and shares nothing`() = runTest {
        val viewModel = viewModel(ownerPresent = { false })

        viewModel.export(PASSWORD, shared::add)
        runCurrent()

        assertEquals(0, reads)
        assertTrue(shared.isEmpty())
        assertEquals(RecoveryExportUiState(), viewModel.uiState.value)
    }

    @Test
    fun `a second tap while the phone checks starts nothing`() = runTest {
        val check = CompletableDeferred<Boolean>()
        val viewModel = viewModel(ownerPresent = check::await)

        repeat(2) { viewModel.export(PASSWORD, shared::add) }
        runCurrent()
        assertTrue(viewModel.uiState.value.busy)
        check.complete(true)
        runCurrent()

        assertEquals(1, shared.size)
    }

    @Test
    fun `closing the sheet stops the export`() = runTest {
        val check = CompletableDeferred<Boolean>()
        val viewModel = viewModel(ownerPresent = check::await)
        viewModel.export(PASSWORD, shared::add)
        runCurrent()

        viewModel.cancel()
        check.complete(true)
        runCurrent()

        assertTrue(shared.isEmpty())
        assertEquals(RecoveryExportUiState(), viewModel.uiState.value)
    }

    @Test
    fun `a file that does not read says so and can be tried again`() = runTest {
        var broken = true
        val viewModel = viewModel(readLedger = { if (broken) error("disk") else ledger })

        viewModel.export(PASSWORD, shared::add)
        runCurrent()
        assertEquals(RecoveryExportUiState(failed = true), viewModel.uiState.value)

        broken = false
        viewModel.export(PASSWORD, shared::add)
        runCurrent()
        assertEquals(1, shared.size)
        assertEquals(RecoveryExportUiState(), viewModel.uiState.value)
    }

    private fun viewModel(
        readLedger: () -> ByteArray? = { ledger.also { reads++ } },
        ownerPresent: suspend () -> Boolean = { true },
    ) = RecoveryExportViewModel(readLedger, ownerPresent, work = Dispatchers.Main)

    private companion object {
        const val PASSWORD = "correct horse"
    }
}
