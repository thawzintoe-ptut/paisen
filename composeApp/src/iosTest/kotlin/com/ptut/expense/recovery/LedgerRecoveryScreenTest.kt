package com.ptut.expense.recovery

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runComposeUiTest
import com.ptut.expense.data.local.LedgerFiles
import com.ptut.expense.data.local.LedgerGate
import com.ptut.expense.data.local.PtutDatabase
import com.ptut.expense.design.PtutTheme
import com.ptut.expense.platform.share.ShareSheet
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class LedgerRecoveryScreenTest {

    private val shared = mutableListOf<String>()

    @Test
    fun theLedgerIsSharedOnlyWithAPasswordOnIt() = runComposeUiTest {
        openSheet(ownerPresent = true)
        onNodeWithContentDescription("Share").assertIsNotEnabled()

        typePassword()
        onNodeWithContentDescription("Share").assertIsEnabled().performClick()

        waitUntil(timeoutMillis = LOCKING) { shared.isNotEmpty() }
        assertEquals(listOf("paisen-unopened.db.enc"), shared)
        waitUntil { onAllNodes(hasText("Lock the file, then share it")).fetchSemanticsNodes().isEmpty() }
    }

    @Test
    fun aCancelledCheckSharesNothingAndKeepsTheSheet() = runComposeUiTest {
        openSheet(ownerPresent = false)
        typePassword()

        onNodeWithContentDescription("Share").performClick()
        waitForIdle()

        assertTrue(shared.isEmpty())
        onNodeWithContentDescription("Share").assertIsEnabled()
    }

    private fun ComposeUiTest.openSheet(ownerPresent: Boolean) {
        val gate = LedgerGate<PtutDatabase>("ledger.db", OneFile, now = { 1L }) { error("downgrade") }
        val export = RecoveryExportViewModel(gate::exportKeptCopy, ownerPresent = { ownerPresent })
        val sheet = object : ShareSheet {
            override fun sharePng(png: ByteArray, text: String?) = Unit
            override fun shareFile(bytes: ByteArray, fileName: String, mimeType: String) {
                shared += fileName
            }
        }
        setContent { PtutTheme { LedgerRecoveryScreen(gate, export, sheet) } }
        onNodeWithContentDescription("Export the file").performClick()
        waitForIdle()
        assertTrue(shared.isEmpty())
    }

    private fun ComposeUiTest.typePassword() {
        listOf("Password", "Type it again").forEach { onNodeWithContentDescription(it).performTextInput("correct horse") }
        waitForIdle()
    }

    private object OneFile : LedgerFiles {
        override fun exists(path: String) = true
        override fun namesBeside(path: String) = emptyList<String>()
        override fun copy(from: String, to: String) = Unit
        override fun move(from: String, to: String) = Unit
        override fun read(path: String) = byteArrayOf(1)
        override fun delete(path: String) = Unit
    }

    private companion object {
        const val LOCKING = 20_000L
    }
}
