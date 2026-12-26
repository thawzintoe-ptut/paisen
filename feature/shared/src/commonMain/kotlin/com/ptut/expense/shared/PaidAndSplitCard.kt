package com.ptut.expense.shared

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import com.ptut.expense.design.PtutIcon
import com.ptut.expense.design.PtutRadii
import com.ptut.expense.design.Sizes
import com.ptut.expense.design.SkySizes
import com.ptut.expense.design.Spacing
import com.ptut.expense.design.glassCard
import com.ptut.expense.design.ptut
import com.ptut.expense.design.tappable
import com.ptut.expense.domain.shared.SplitMode
import com.ptut.expense.locale.LocalCopy
import com.ptut.expense.ui.sky.SkySegmentedToggle

/** Who paid, how it splits, and what that means for you. A group of two picks in a sheet; three or more on the card. */
@Composable
internal fun PaidAndSplitCard(
    state: AddExpenseUiState.Ready,
    actions: AddExpenseActions,
    offerSplitOptions: Boolean,
    onOpenRows: () -> Unit,
    onOpenPayer: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (val quick = state.quick) {
        is QuickSplitUiModel.Rows -> RowsCard(state, quick, onOpenRows, modifier)
        is QuickSplitUiModel.Faces -> FacesCard(state, quick, actions, offerSplitOptions, onOpenPayer, modifier)
    }
}

@Composable
private fun RowsCard(state: AddExpenseUiState.Ready, quick: QuickSplitUiModel.Rows, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .glassCard()
            .tappable(PtutRadii.card, Role.Button, onClick = onClick)
            .padding(horizontal = Spacing.sm, vertical = Spacing.s12),
    ) {
        Text(LocalCopy.current.shared.expense.paidAndSplit, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            FacePile(state.payers.map { it.avatarName })
            Text(quick.summary, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
            Icon(PtutIcon.ChevronRight.image, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(SkySizes.cardGlyph))
        }
        Result(state)
    }
}

@Composable
private fun FacesCard(
    state: AddExpenseUiState.Ready,
    quick: QuickSplitUiModel.Faces,
    actions: AddExpenseActions,
    offerSplitOptions: Boolean,
    onOpenPayer: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val byHand = quick.mode != SplitMode.Equally
    // Without Split options, a split someone else set by hand can still go back to equal.
    val modes = if (offerSplitOptions) SplitMode.entries else listOf(SplitMode.Equally, quick.mode).distinct()
    val edges = Modifier.padding(horizontal = Spacing.sm)
    Column(modifier.fillMaxWidth().glassCard().padding(vertical = Spacing.xs)) {
        PayerRow(state.payerName, quick.payerAvatar, onClick = onOpenPayer.takeUnless { state.form.payerLocked }, modifier = edges)
        if (state.form.payerLocked) {
            Text(LocalCopy.current.shared.expense.payerLocked, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = edges.padding(bottom = Spacing.xs))
        }
        if (modes.size > 1) {
            SkySegmentedToggle(
                options = modes.map { it.label() },
                selected = modes.indexOf(quick.mode),
                onSelect = { index -> modes[index].takeIf { offerSplitOptions || it == SplitMode.Equally }?.let(actions.onPickMode) },
                modifier = edges,
            )
        }
        FaceRow(Modifier.padding(top = Spacing.xs)) {
            quick.people.forEach { person ->
                SplitFace(
                    person = person,
                    modifier = if (byHand) {
                        // The parts were typed in, so a tap goes to where they can be changed.
                        Modifier.tappable(PtutRadii.r12, Role.Button, enabled = offerSplitOptions) { actions.onOpenSplit(true) }
                    } else {
                        Modifier
                            .semantics(mergeDescendants = true) { toggleableState = ToggleableState(person.included) }
                            .tappable(PtutRadii.r12, Role.Checkbox, enabled = person.canChange) { actions.onIncluded(person.memberId, !person.included) }
                    },
                )
            }
        }
        Result(state, edges.padding(bottom = Spacing.xs))
    }
}

@Composable
private fun PayerRow(name: String, avatarName: String, onClick: (() -> Unit)?, modifier: Modifier = Modifier) {
    val ink = MaterialTheme.colorScheme.onSurface
    Row(
        modifier = Modifier
            .then(if (onClick != null) Modifier.tappable(PtutRadii.r12, Role.Button, onClick = onClick) else Modifier)
            .then(modifier)
            .fillMaxWidth()
            .heightIn(min = Sizes.minTouchTarget),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Text(LocalCopy.current.shared.paidBy, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        MemberAvatar(avatarName, size = SkySizes.faceSmall)
        Text(name, style = MaterialTheme.typography.titleMedium, color = ink)
        if (onClick != null) Icon(PtutIcon.ChevronRight.image, contentDescription = null, tint = ink, modifier = Modifier.size(SkySizes.cardGlyph))
    }
}

/** One person and their part under them. */
@Composable
private fun SplitFace(person: QuickPersonUiModel, modifier: Modifier = Modifier) {
    PersonFace(name = person.name, modifier = modifier, avatarName = person.avatarName, ticked = person.included, faded = !person.included) {
        val detail = if (person.included) person.amount else LocalCopy.current.shared.expense.notInThisOne
        detail?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1) }
    }
}

/** "฿300 each · you are owed ฿900", on green when money comes to you. */
@Composable
private fun Result(state: AddExpenseUiState.Ready, modifier: Modifier = Modifier) {
    val line = state.resultLine ?: return
    val colors = MaterialTheme.ptut
    val owed = state.resultTone == BalanceTone.Owed
    Text(
        line,
        style = MaterialTheme.typography.titleSmall,
        color = if (owed) colors.ok else colors.infoInk,
        modifier = modifier
            .padding(top = Spacing.xs)
            .fillMaxWidth()
            .background(if (owed) colors.okBg else colors.infoBg, PtutRadii.r12)
            .padding(horizontal = Spacing.s12, vertical = Spacing.s10),
    )
}
