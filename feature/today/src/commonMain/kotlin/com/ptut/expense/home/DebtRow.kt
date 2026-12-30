package com.ptut.expense.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import com.ptut.expense.design.MonogramAvatar
import com.ptut.expense.design.PtutRadii
import com.ptut.expense.design.Sizes
import com.ptut.expense.design.SkySizes
import com.ptut.expense.design.Spacing
import com.ptut.expense.design.glassCard
import com.ptut.expense.design.tappable
import com.ptut.expense.locale.LocalCopy
import com.ptut.expense.ui.sky.SkyTextAction

/** What I owe one person or they owe me: the sentence opens the payment or the ask, with Not now beside it and not inside it. */
@Composable
internal fun DebtRow(debt: DebtLineUiModel, onOpen: () -> Unit, onNotNow: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth().glassCard().padding(end = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = Sizes.minTouchTarget)
                .tappable(PtutRadii.card, Role.Button, onClick = onOpen)
                .clearAndSetSemantics { contentDescription = listOfNotNull(debt.spoken, debt.groupName, debt.asked).joinToString(". ") }
                .padding(horizontal = Spacing.sm, vertical = Spacing.s10),
            horizontalArrangement = Arrangement.spacedBy(Spacing.s12),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MonogramAvatar(debt.name, debt.letters, SkySizes.rowCircle)
            Column {
                Text(debt.line, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                Text(listOfNotNull(debt.groupName, debt.asked).joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        SkyTextAction(label = LocalCopy.current.home.notNow, onClick = onNotNow, enabled = true)
    }
}
