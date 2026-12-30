package com.ptut.expense.recovery

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ptut.expense.data.local.OldLedger
import com.ptut.expense.design.Spacing
import com.ptut.expense.design.ptut
import com.ptut.expense.domain.HomeTime
import com.ptut.expense.domain.dateIn
import com.ptut.expense.domain.dayAndMonth
import com.ptut.expense.domain.yearLabel
import com.ptut.expense.locale.LocalCopy
import com.ptut.expense.locale.recoveryCopy
import com.ptut.expense.platform.share.rememberShareSheet
import com.ptut.expense.ui.sky.SkyBottomSheet
import com.ptut.expense.ui.sky.SkyButton
import com.ptut.expense.ui.sky.SkyButtonKind
import com.ptut.expense.ui.sky.SkyButtonPair
import com.ptut.expense.ui.sky.SkyIntro
import com.ptut.expense.ui.sky.SkyListScreen
import com.ptut.expense.ui.sky.SkyPageSheet
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** Settings › Safety and privacy › Old ledger. It closes itself once nothing is kept. */
@Composable
internal fun OldLedgersScreen(onBack: () -> Unit, viewModel: OldLedgersViewModel = koinViewModel()) {
    val words = recoveryCopy()
    val ledgers by viewModel.ledgers.collectAsStateWithLifecycle()
    val deleteFailed by viewModel.deleteFailed.collectAsStateWithLifecycle()
    val share = rememberShareSheet()
    // Paths, so an open sheet survives a rotation.
    var sharing by rememberSaveable { mutableStateOf<String?>(null) }
    var deleting by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(ledgers.isEmpty()) { if (ledgers.isEmpty()) onBack() }

    SkyListScreen(title = words.oldLedger, onBack = onBack) {
        item { SkyIntro(words.oldLedgerIntro) }
        if (deleteFailed) {
            item {
                Text(
                    text = LocalCopy.current.settings.didNotWork,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.ptut.warnInk,
                    modifier = Modifier.padding(horizontal = Spacing.md).semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        }
        items(ledgers, key = OldLedger::path) { ledger ->
            OldLedgerCard(ledger, onShare = { sharing = ledger.path }, onDelete = { deleting = ledger.path })
        }
    }
    ledgers.firstOrNull { it.path == sharing }?.let { ledger ->
        ShareLedgerSheet(koinViewModel(key = ledger.path) { parametersOf(ledger) }, share, onClose = { sharing = null })
    }
    ledgers.firstOrNull { it.path == deleting }?.let { ledger ->
        DeleteOldLedgerSheet(
            onKeep = { deleting = null },
            onDelete = {
                deleting = null
                viewModel.delete(ledger)
            },
        )
    }
}

@Composable
private fun OldLedgerCard(ledger: OldLedger, onShare: () -> Unit, onDelete: () -> Unit) {
    val words = recoveryCopy()
    val day = ledger.keptAtEpochMillis.dateIn(HomeTime)
    SkyPageSheet {
        Text(
            text = words.keptSince("${day.dayAndMonth()} ${day.yearLabel()}"),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(vertical = Spacing.xs),
        )
        SkyButtonPair(
            second = { SkyButton(LocalCopy.current.common.delete, onClick = onDelete, kind = SkyButtonKind.DangerSecond) },
            main = { SkyButton(words.share, onClick = onShare, kind = SkyButtonKind.Second) },
        )
    }
}

@Composable
private fun DeleteOldLedgerSheet(onKeep: () -> Unit, onDelete: () -> Unit) {
    val words = recoveryCopy()
    val common = LocalCopy.current.common
    SkyBottomSheet(onDismissRequest = onKeep) { sheet ->
        Text(words.deleteOldTitle, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(top = Spacing.sm))
        Text(
            text = words.deleteOldText,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = Spacing.xs),
        )
        SkyButton(common.delete, onClick = { sheet.close(onDelete) }, kind = SkyButtonKind.Danger, modifier = Modifier.fillMaxWidth().padding(top = Spacing.lg))
        SkyButton(common.cancel, onClick = { sheet.close(onKeep) }, kind = SkyButtonKind.Second, modifier = Modifier.fillMaxWidth().padding(top = Spacing.s12))
    }
}
