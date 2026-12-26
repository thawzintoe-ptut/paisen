package com.ptut.expense.recovery

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ptut.expense.data.local.LedgerGate
import com.ptut.expense.data.local.PtutDatabase
import com.ptut.expense.design.Spacing
import com.ptut.expense.design.ptut
import com.ptut.expense.domain.backup.SealedBackup
import com.ptut.expense.locale.LocalCopy
import com.ptut.expense.locale.recoveryCopy
import com.ptut.expense.platform.crash.CrashJournal
import com.ptut.expense.platform.share.ShareSheet
import com.ptut.expense.platform.share.rememberShareSheet
import com.ptut.expense.ui.NewPasswordFields
import com.ptut.expense.ui.sky.SkyBottomSheet
import com.ptut.expense.ui.sky.SkyButton
import com.ptut.expense.ui.sky.SkyButtonKind
import com.ptut.expense.ui.sky.SkyLargeTitle
import com.ptut.expense.ui.sky.skyDialogArrive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.koin.compose.viewmodel.koinViewModel

/** "Restore from a backup" opens the ledger fresh first; the shell then opens Import from this inbox. */
object RestoreAfterRecovery {
    private val pending = MutableStateFlow<Unit?>(null)
    val pendingRestore: StateFlow<Unit?> = pending.asStateFlow()

    fun offer() {
        pending.value = Unit
    }

    fun consume() {
        pending.value = null
    }
}

/** Shown instead of the shell when Room refused the ledger. Nothing here deletes the ledger itself. */
@Composable
fun LedgerRecoveryScreen(
    gate: LedgerGate<PtutDatabase>,
    export: RecoveryExportViewModel = koinViewModel(),
    share: ShareSheet = rememberShareSheet(),
) {
    val words = recoveryCopy()
    var asking by rememberSaveable { mutableStateOf(false) }
    Column(
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .padding(Spacing.md),
    ) {
        SkyLargeTitle(words.title)
        Text(words.body, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
        SkyButton(
            label = words.export,
            onClick = { asking = true },
            kind = SkyButtonKind.Second,
            modifier = Modifier.fillMaxWidth(),
        )
        SkyButton(label = words.startFresh, onClick = gate::startFresh, modifier = Modifier.fillMaxWidth())
        SkyButton(
            label = words.restore,
            onClick = {
                RestoreAfterRecovery.offer()
                gate.startFresh()
            },
            kind = SkyButtonKind.Second,
            modifier = Modifier.fillMaxWidth(),
        )
    }
    if (asking) ShareLedgerSheet(export, share, onClose = { asking = false })
}

/** Locks the ledger that [export] reads, then shares it. Closed early, it shares nothing. */
@Composable
internal fun ShareLedgerSheet(export: RecoveryExportViewModel, share: ShareSheet, onClose: () -> Unit) {
    val exporting by export.uiState.collectAsStateWithLifecycle()
    LockLedgerSheet(
        uiState = exporting,
        onShare = { password ->
            export.export(password) { file ->
                onClose()
                share.shareFile(file, UNOPENED_FILE, "application/octet-stream")
            }
        },
        onCancel = {
            onClose()
            export.cancel()
        },
    )
}

/** The raw ledger holds everything and Import cannot read it, so it never leaves without a password. */
@Composable
private fun LockLedgerSheet(uiState: RecoveryExportUiState, onShare: (String) -> Unit, onCancel: () -> Unit) {
    val words = recoveryCopy()
    // Not saveable: saved state is written to disk.
    var password by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    var shown by remember { mutableStateOf(false) }
    val ready = !uiState.busy && SealedBackup.accepts(password, again)
    SkyBottomSheet(onDismissRequest = onCancel) { sheet ->
        // Both buttons stay above the keyboard; the rest scrolls on a short phone.
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            Text(words.lockTitle, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(top = Spacing.sm))
            Text(words.lockText, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = Spacing.xs))
            NewPasswordFields(
                password = password,
                onPassword = { password = it },
                again = again,
                onAgain = { again = it },
                shown = shown,
                onShown = { shown = it },
                enabled = !uiState.busy,
                locking = uiState.locking,
                onDone = { if (ready) onShare(password) },
                modifier = Modifier.padding(top = Spacing.md),
            )
            if (uiState.failed) {
                Text(
                    text = LocalCopy.current.settings.didNotWork,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.ptut.warnInk,
                    modifier = Modifier.padding(top = Spacing.xs).semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        }
        SkyButton(label = words.share, onClick = { onShare(password) }, enabled = ready, modifier = Modifier.fillMaxWidth().padding(top = Spacing.lg))
        SkyButton(
            label = LocalCopy.current.common.cancel,
            onClick = { sheet.close(onCancel) },
            kind = SkyButtonKind.Second,
            modifier = Modifier.fillMaxWidth().padding(top = Spacing.s12),
        )
    }
}

/** Asks once about the last crash. Not now and Share both mark it seen. */
@Composable
fun CrashReportPrompt(journal: CrashJournal) {
    val words = recoveryCopy()
    val share = rememberShareSheet()
    var report by remember { mutableStateOf(journal.unseen()) }
    val waiting = report ?: return
    val answer: (Boolean) -> Unit = { send ->
        journal.markSeen()
        report = null
        if (send) share.shareText(waiting)
    }
    AlertDialog(
        onDismissRequest = { answer(false) },
        modifier = Modifier.skyDialogArrive(),
        title = { Text(words.crashTitle) },
        text = { Text(words.crashBody, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = { TextButton(onClick = { answer(true) }) { Text(words.share) } },
        dismissButton = { TextButton(onClick = { answer(false) }) { Text(words.notNow) } },
    )
}

private const val UNOPENED_FILE = "paisen-unopened.db.enc"
