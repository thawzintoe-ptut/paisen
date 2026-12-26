package com.ptut.expense.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.ptut.expense.design.PtutIcon
import com.ptut.expense.design.Spacing
import com.ptut.expense.domain.backup.SealedBackup
import com.ptut.expense.locale.LocalCopy
import com.ptut.expense.locale.backupPasswordCopy
import com.ptut.expense.ui.BackupPasswordSheet
import com.ptut.expense.ui.NewPasswordFields
import com.ptut.expense.ui.sky.SkyBottomSheet
import com.ptut.expense.ui.sky.SkyButton
import com.ptut.expense.ui.sky.SkyButtonKind
import com.ptut.expense.ui.sky.SkyIntro
import com.ptut.expense.ui.sky.SkyListScreen
import com.ptut.expense.ui.sky.SkyNoticeCard
import com.ptut.expense.ui.sky.SkyTextAction

/**
 * FR-22 out: the whole ledger as one file the reader keeps.
 *
 * It says what is going into the file before it opens the picker. An export is the one action in
 * the app that produces something the reader has to look after themselves, and a count is what
 * tells them whether the file they end up with is the one they wanted.
 *
 * Save a copy locks the file with a password. Saving without one is a smaller action that asks first.
 */
@Composable
fun ExportDataView(
    uiState: LedgerBackupUiState,
    onBack: () -> Unit,
    onExport: (password: String?) -> Unit,
    modifier: Modifier = Modifier,
    /** #112: the way to Import from the Backup row. Null draws no second button. */
    onImport: (() -> Unit)? = null,
) {
    val text = LocalCopy.current.settings
    val lockText = backupPasswordCopy()
    // Not saveable: saved state is written to disk.
    var password by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    var shown by remember { mutableStateOf(false) }
    var skipping by remember { mutableStateOf(false) }
    val free = uiState.exportable && !uiState.busy
    val ready = free && SealedBackup.accepts(password, again)
    BackupScreen(
        title = text.exportLedger,
        intro = text.exportIntro,
        cardTitle = uiState.holding,
        // No file name over a ledger with nothing in it: there is no file until there is something to write.
        cardText = if (uiState.exportable) text.savedAs(uiState.fileName) else text.exportEmpty,
        cardIcon = PtutIcon.Download,
        action = text.saveACopy,
        onAction = { onExport(password) },
        // An empty file is worse than no file: it imports back as nothing and looks like a bug.
        enabled = ready,
        secondaryEnabled = !uiState.busy,
        footnote = text.exportFootnote,
        onBack = onBack,
        modifier = modifier,
        secondary = onImport?.let { text.importInstead },
        onSecondary = onImport ?: {},
    ) {
        if (!uiState.exportable) return@BackupScreen
        item {
            NewPasswordFields(
                password = password,
                onPassword = { password = it },
                again = again,
                onAgain = { again = it },
                shown = shown,
                onShown = { shown = it },
                enabled = free,
                locking = uiState.locking,
                onDone = { if (ready) onExport(password) },
                modifier = Modifier.padding(horizontal = Spacing.sm),
                color = MaterialTheme.colorScheme.tertiaryContainer,
            )
        }
        item {
            SkyNoticeCard(
                title = lockText.keepTitle,
                text = lockText.keepText,
                icon = PtutIcon.Lock.image,
                modifier = Modifier.padding(horizontal = Spacing.sm),
            )
        }
        item {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                SkyTextAction(label = lockText.saveWithout, onClick = { skipping = true }, enabled = free)
            }
        }
    }
    if (skipping) {
        PlainFileSheet(
            onSave = {
                skipping = false
                onExport(null)
            },
            onCancel = { skipping = false },
        )
    }
}

/** Asked before a file anyone can read is saved. */
@Composable
private fun PlainFileSheet(onSave: () -> Unit, onCancel: () -> Unit) {
    val text = backupPasswordCopy()
    SkyBottomSheet(onDismissRequest = onCancel) { sheet ->
        Text(text.saveWithout, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(top = Spacing.sm))
        Text(text.withoutText, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = Spacing.xs))
        SkyButton(label = text.saveWithout, onClick = { sheet.close(onSave) }, modifier = Modifier.fillMaxWidth().padding(top = Spacing.lg))
        SkyButton(label = LocalCopy.current.common.cancel, onClick = { sheet.close(onCancel) }, kind = SkyButtonKind.Second, modifier = Modifier.fillMaxWidth().padding(top = Spacing.s12))
    }
}

/**
 * FR-22 in: a file the reader saved, read back into the ledger.
 *
 * The merge promise is on the screen rather than in a toast afterwards, because it is the answer
 * to the question that stops people tapping — whether this replaces what they already have.
 * Once a file is chosen the card says what it holds, and nothing merges until Import (#220).
 * A locked file asks for its password first. A refused file says why, that the ledger is untouched, and
 * offers the picker again (#73).
 */
@Composable
fun ImportDataView(
    uiState: LedgerBackupUiState,
    onBack: () -> Unit,
    onChooseFile: () -> Unit,
    onUnlock: (password: String) -> Unit,
    onImport: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val copy = LocalCopy.current
    val text = copy.settings
    val preview = uiState.preview
    val refused = uiState.refused
    if (refused != null) {
        BackupScreen(
            title = text.importLedger,
            intro = text.importIntro,
            cardTitle = text.fileRefused,
            // 27c: why, then that nothing changed, in one card.
            cardText = "$refused ${text.ledgerUntouched}",
            cardIcon = PtutIcon.Error,
            action = text.chooseAnotherFile,
            onAction = onChooseFile,
            enabled = !uiState.busy,
            onBack = onBack,
            modifier = modifier,
            secondary = copy.common.cancel,
            onSecondary = onBack,
        )
        return
    }
    BackupScreen(
        title = text.importLedger,
        intro = text.importIntro,
        cardTitle = if (preview == null) text.nothingDeleted else text.inThisFile,
        cardText = preview ?: text.importCardText,
        cardIcon = if (preview == null) PtutIcon.VerifiedUser else PtutIcon.ListAlt,
        action = if (preview == null) text.chooseAFile else text.importLedger,
        onAction = if (preview == null) onChooseFile else onImport,
        // Offered whatever the ledger holds. Restoring into an empty one is the whole point.
        enabled = !uiState.busy,
        onBack = onBack,
        modifier = modifier,
        secondary = if (preview == null) null else copy.common.cancel,
        onSecondary = onCancel,
        noteTitle = uiState.merged?.let { text.lastMerged },
        noteText = uiState.merged.orEmpty(),
    )
    uiState.needsPassword?.let { asked -> BackupPasswordSheet(asked, working = uiState.busy, onOpen = onUnlock, onCancel = onCancel) }
}

/**
 * The shape both ends of FR-22 share: a paragraph, one card stating what will happen, one button.
 *
 * They are one scaffold and one file because they are one seam read twice. Two copies would be
 * two places for the button height and the busy guard to drift apart.
 */
@Composable
private fun BackupScreen(
    title: String,
    intro: String,
    cardTitle: String,
    cardText: String,
    cardIcon: PtutIcon,
    action: String,
    onAction: () -> Unit,
    enabled: Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    footnote: String? = null,
    secondary: String? = null,
    onSecondary: () -> Unit = {},
    noteTitle: String? = null,
    noteText: String = "",
    secondaryEnabled: Boolean = enabled,
    extra: LazyListScope.() -> Unit = {},
) {
    SkyListScreen(
        title = title,
        onBack = onBack,
        modifier = modifier,
        // The one action at the bottom, in reach of the thumb; with a file chosen, Cancel beside it,
        // the way Not mine sits beside Confirm (UX pass, Nov 2026).
        bottomBar = {
            Row(
                modifier = Modifier.fillMaxWidth().padding(Spacing.md),
                horizontalArrangement = Arrangement.spacedBy(Spacing.s12),
            ) {
                // Cancel takes the width its own word needs (Burmese's is the longest) and the action the rest,
                // so neither is cut off in any of the three languages.
                if (secondary != null) {
                    SkyButton(
                        label = secondary,
                        onClick = onSecondary,
                        kind = SkyButtonKind.Second,
                        enabled = secondaryEnabled,
                    )
                }
                SkyButton(
                    label = action,
                    onClick = onAction,
                    enabled = enabled,
                    modifier = Modifier.weight(1f),
                )
            }
        },
    ) {
        item { SkyIntro(intro) }
        item {
            SkyNoticeCard(
                title = cardTitle,
                text = cardText,
                icon = cardIcon.image,
                modifier = Modifier.padding(horizontal = Spacing.sm),
            )
        }
        if (noteTitle != null) {
            item {
                SkyNoticeCard(
                    title = noteTitle,
                    text = noteText,
                    icon = PtutIcon.VerifiedUser.image,
                    modifier = Modifier.padding(horizontal = Spacing.sm),
                )
            }
        }
        extra()
        footnote?.let {
            item {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = Spacing.md),
                )
            }
        }
    }
}
