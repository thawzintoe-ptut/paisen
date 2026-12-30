package com.ptut.expense.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.ptut.expense.design.Spacing
import com.ptut.expense.design.ptut
import com.ptut.expense.domain.backup.RestoreStep
import com.ptut.expense.locale.LocalCopy
import com.ptut.expense.locale.backupPasswordCopy
import com.ptut.expense.ui.sky.SkyBottomSheet
import com.ptut.expense.ui.sky.SkyButton
import com.ptut.expense.ui.sky.SkyButtonKind
import com.ptut.expense.ui.sky.SkyPasswordField

/** Asks for a locked file's password. Shared by Import my data and first run's RESTORE. */
@Composable
fun BackupPasswordSheet(asked: RestoreStep.NeedsPassword, working: Boolean, onOpen: (String) -> Unit, onCancel: () -> Unit) {
    val text = backupPasswordCopy()
    // Not saveable: saved state is written to disk.
    var password by remember { mutableStateOf("") }
    var shown by remember { mutableStateOf(false) }
    val ready = password.isNotEmpty() && !working
    SkyBottomSheet(onDismissRequest = onCancel) { sheet ->
        Text(text.neededTitle, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(top = Spacing.sm))
        Text(text.neededText, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = Spacing.xs))
        SkyPasswordField(
            password = password,
            onPassword = { password = it },
            label = text.password,
            shown = shown,
            onShown = { shown = it },
            enabled = !working,
            onImeAction = { if (ready) onOpen(password) },
            modifier = Modifier.padding(top = Spacing.md),
        )
        if (asked.refused) {
            Text(
                text = text.wrong,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.ptut.warnInk,
                modifier = Modifier.padding(top = Spacing.xs).semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        SkyButton(
            label = if (working) text.opening else text.open,
            onClick = { onOpen(password) },
            enabled = ready,
            modifier = Modifier.fillMaxWidth().padding(top = Spacing.lg),
        )
        SkyButton(
            label = LocalCopy.current.common.cancel,
            onClick = { sheet.close(onCancel) },
            kind = SkyButtonKind.Second,
            modifier = Modifier.fillMaxWidth().padding(top = Spacing.s12),
        )
    }
}
