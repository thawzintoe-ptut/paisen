package com.ptut.expense.home

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import com.ptut.expense.design.Spacing
import com.ptut.expense.design.glassCard
import com.ptut.expense.domain.today.NoSlips
import com.ptut.expense.locale.Copy
import com.ptut.expense.locale.LocalCopy
import com.ptut.expense.ui.sky.SkyButton
import com.ptut.expense.ui.sky.SkyTextAction

/** "No slips found yet": [body] says where PaiSeN looked. [hasHistory] is false until something was typed in. */
data class NoSlipsUiModel(val body: String, val hasHistory: Boolean)

/** Past this many folders the card counts them, so the sentence stays short. */
private const val FOLDERS_NAMED = 2

internal fun NoSlips.body(copy: Copy): String = when (this) {
    NoSlips.NoFolder -> copy.home.noSlipsNoFolder
    is NoSlips.Looked -> if (folders.size > FOLDERS_NAMED) copy.home.noSlipsLookedMany(folders.size) else copy.home.noSlipsLooked(folders.joinToString(copy.phrases.listAnd))
}

/** Why Today is empty for someone still waiting for a first slip, and the two ways to get one in. */
@Composable
internal fun NoSlipsCard(
    card: NoSlipsUiModel,
    onChooseFolder: () -> Unit,
    onPickPicture: () -> Unit,
    onNotNow: () -> Unit,
    onShown: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LaunchedEffect(Unit) { onShown() }
    val text = LocalCopy.current.home
    Column(modifier = modifier.fillMaxWidth().glassCard().padding(Spacing.sm)) {
        Text(text.noSlipsTitle, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        Text(card.body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = Spacing.xs))
        SkyButton(label = text.noSlipsFolder, onClick = onChooseFolder, small = true, modifier = Modifier.fillMaxWidth().padding(top = Spacing.s12))
        SkyTextAction(label = text.noSlipsPicture, onClick = onPickPicture, enabled = true, modifier = Modifier.fillMaxWidth().padding(top = Spacing.xs))
        SkyTextAction(label = text.notNow, onClick = onNotNow, enabled = true, modifier = Modifier.fillMaxWidth())
    }
}
