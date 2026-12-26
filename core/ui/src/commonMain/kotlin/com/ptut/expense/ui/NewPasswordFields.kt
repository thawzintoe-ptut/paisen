package com.ptut.expense.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import com.ptut.expense.design.Spacing
import com.ptut.expense.design.ptut
import com.ptut.expense.domain.backup.SealedBackup
import com.ptut.expense.locale.backupPasswordCopy
import com.ptut.expense.ui.sky.SkyPasswordField

/** The password that locks the file, typed twice. One Show covers both fields. Shared by Export and the recovery screen. */
@Composable
fun NewPasswordFields(
    password: String,
    onPassword: (String) -> Unit,
    again: String,
    onAgain: (String) -> Unit,
    shown: Boolean,
    onShown: (Boolean) -> Unit,
    enabled: Boolean,
    locking: Boolean,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    /** Has to stand out from what the fields sit on: a sheet by default. */
    color: Color = MaterialTheme.colorScheme.surface,
) {
    val text = backupPasswordCopy()
    val second = remember { FocusRequester() }
    // Quiet while the second still follows the first, so nobody is told off halfway through typing it.
    val differ = again.isNotEmpty() && !password.startsWith(again)
    val wrong = differ || !SealedBackup.typable(password)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        // Above the fields: below them the keyboard would cover it.
        Text(
            text = when {
                locking -> text.locking
                differ -> text.differ
                else -> text.rule
            },
            // The rule's height whatever it says, so the fields do not move under the finger.
            minLines = 2,
            style = MaterialTheme.typography.bodySmall,
            color = if (wrong) MaterialTheme.ptut.warnInk else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = Spacing.xs).semantics { liveRegion = LiveRegionMode.Polite },
        )
        SkyPasswordField(
            password = password,
            onPassword = onPassword,
            label = text.password,
            shown = shown,
            onShown = onShown,
            enabled = enabled,
            imeAction = ImeAction.Next,
            onImeAction = second::requestFocus,
            color = color,
        )
        SkyPasswordField(
            password = again,
            onPassword = onAgain,
            label = text.again,
            shown = shown,
            enabled = enabled,
            onImeAction = onDone,
            modifier = Modifier.focusRequester(second),
            color = color,
        )
    }
}
