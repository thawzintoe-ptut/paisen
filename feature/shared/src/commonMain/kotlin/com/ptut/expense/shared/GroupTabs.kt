package com.ptut.expense.shared

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.ptut.expense.design.CardPart
import com.ptut.expense.design.PtutIcon
import com.ptut.expense.design.PtutRadii
import com.ptut.expense.design.Sizes
import com.ptut.expense.design.SkySizes
import com.ptut.expense.design.Spacing
import com.ptut.expense.design.ptut
import com.ptut.expense.design.tappable
import com.ptut.expense.locale.LocalCopy
import com.ptut.expense.ui.sky.CappedFontScale
import com.ptut.expense.ui.sky.SkyButton
import com.ptut.expense.ui.sky.SkyButtonKind
import com.ptut.expense.ui.sky.SkyCardPiece
import com.ptut.expense.ui.sky.SkyKeyValueRow
import com.ptut.expense.ui.sky.SkyName
import com.ptut.expense.ui.sky.SkyPageSheet
import com.ptut.expense.ui.sky.SkySectionHeader
import com.ptut.expense.ui.sky.SkyTab
import com.ptut.expense.ui.sky.SkyTextAction
import com.ptut.expense.ui.sky.SkyTurningIcon
import com.ptut.expense.ui.sky.skyItem

/** #64: what the shell hands the group screen's tabs, read from Who pays whom's and Activity's own view models. */
data class GroupTabsState(
    val selected: GroupTab = GroupTab.Expenses,
    val onSelect: (GroupTab) -> Unit = {},
    val balances: WhoPaysWhomUiState = WhoPaysWhomUiState.Loading,
    val onSimplify: (Boolean) -> Unit = {},
    /** #93: "Settle my part", with the plan's amount. */
    val onSettleMine: (from: String, to: String, amount: String) -> Unit = { _, _, _ -> },
    val activity: SharedActivityUiState? = null,
    /** Null offers no ask on Balances. */
    val ask: PayAskActions? = null,
)

/** #62 and #63: the balance in words and in figures, who is in it, the one main action and the sync line. */
@Composable
internal fun GroupHeader(
    state: GroupDetailUiState.Loaded,
    onSignIn: () -> Unit,
    onSettleUp: (String, String) -> Unit,
    modifier: Modifier = Modifier,
    refreshing: Boolean = false,
    onRetrySync: () -> Unit = {},
    onAddAgain: (amount: String, description: String) -> Unit = { _, _ -> },
    /** False while the "All square" card under it says the same. */
    showChip: Boolean = true,
) {
    val text = LocalCopy.current.shared
    val on = MaterialTheme.colorScheme.onSurface
    Column(modifier.fillMaxWidth().padding(horizontal = Spacing.sm), horizontalAlignment = Alignment.CenterHorizontally) {
        if (state.balanceChip == null) {
            SharedHero(
                label = state.balanceLabel,
                amount = state.balance,
                tint = state.tone.ink(),
                money = state.money,
                modifier = Modifier.padding(top = Spacing.xs),
            )
        } else if (showChip) {
            BalanceChip(state.balanceChip, Modifier.padding(top = Spacing.sm))
        }
        GroupPeople(state, Modifier.padding(top = Spacing.sm))
        // #201: the fade is said in words too, so it never depends on contrast alone.
        state.notJoinedLine?.let {
            Text(it, style = MaterialTheme.typography.labelMedium, color = on, textAlign = TextAlign.Center, modifier = Modifier.padding(top = Spacing.xs))
        }
        state.settleUp?.let { settle ->
            SkyButton(
                text.detail.settleUp,
                onClick = { onSettleUp(settle.fromId, settle.toId) },
                icon = PtutIcon.Check,
                modifier = Modifier.fillMaxWidth().padding(top = Spacing.sm),
            )
            Text(settle.line, style = MaterialTheme.typography.bodyMedium, color = on, textAlign = TextAlign.Center, modifier = Modifier.padding(top = Spacing.s12))
        }
        state.syncLine?.let { line ->
            Row(
                Modifier.padding(top = Spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.xxs),
            ) {
                // Turns while the group syncs, so a pull or Try again shows it is working.
                SkyTurningIcon(PtutIcon.Sync.image, turning = refreshing, tint = on, modifier = Modifier.size(Sizes.statusGlyph))
                Text(line, style = MaterialTheme.typography.labelMedium, color = on, modifier = Modifier.weight(1f, fill = false))
                if (state.canRetrySync) {
                    SkyTextAction(label = LocalCopy.current.common.tryAgain, onClick = onRetrySync, enabled = !refreshing, ink = on)
                }
            }
        }
        state.addAgain?.let { again ->
            SkyTextAction(label = text.home.addAgain, onClick = { onAddAgain(again.amount, again.description) }, enabled = true, ink = on)
        }
        if (state.signedOut) SkyTextAction(label = text.signIn, onClick = onSignIn, enabled = true, ink = on)
    }
}

/** Who is in the group, their circles overlapping a little, beside how many they are and what was spent. */
@Composable
private fun GroupPeople(state: GroupDetailUiState.Loaded, modifier: Modifier = Modifier) {
    val text = LocalCopy.current.shared
    val on = MaterialTheme.colorScheme.onSurface
    val ring = Modifier.background(MaterialTheme.ptut.barTrack, CircleShape).padding(SkySizes.cardRim)
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(Spacing.s12), verticalAlignment = Alignment.CenterVertically) {
        Row(horizontalArrangement = Arrangement.spacedBy(-Spacing.xxs)) {
            state.headerMembers.forEach { member ->
                MemberAvatar(
                    face = member.face,
                    size = SkySizes.chip,
                    modifier = ring
                        .semantics { contentDescription = if (member.joined) member.name else text.detail.notJoined(member.name) }
                        .then(if (member.joined) Modifier else Modifier.alpha(NOT_JOINED_ALPHA)),
                )
            }
            state.moreMembers?.let { more ->
                MoreMembers(more, ring)
            }
        }
        Column(Modifier.weight(1f, fill = false)) {
            Text(state.memberLine, style = MaterialTheme.typography.titleSmall, color = on)
            Text(state.spendLine, style = MaterialTheme.typography.bodySmall, color = on)
        }
    }
}

/** "+9" at the end of the header's faces, on white. */
@Composable
private fun MoreMembers(more: MoreMembersUiModel, modifier: Modifier = Modifier) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .semantics { contentDescription = more.description }
            .size(SkySizes.chip)
            .clip(CircleShape)
            .background(MaterialTheme.ptut.raised),
    ) {
        // The circle does not grow, so "+၁၂" at a large font setting would be cut by it.
        CappedFontScale(max = 1f) {
            Text(more.label, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, modifier = Modifier.clearAndSetSemantics {})
        }
    }
}

/** "✓ All settled up": a statement, never a control. */
@Composable
private fun BalanceChip(label: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .heightIn(min = SkySizes.chip)
            .clip(CircleShape)
            .background(MaterialTheme.ptut.raised)
            .padding(horizontal = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Icon(PtutIcon.Check.image, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(SkySizes.chipGlyph))
        Text(label, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
    }
}

/** Expenses, Balances and Activity, a chip each across the page; Activity carries its count. */
@Composable
internal fun GroupTabRow(selected: GroupTab, activityCount: Int, onSelect: (GroupTab) -> Unit, modifier: Modifier = Modifier) {
    val copy = LocalCopy.current.shared
    // Three words share the width, so larger text would cut them; a screen reader has the whole word.
    CappedFontScale(max = TAB_FONT_SCALE) {
        Row(
            modifier.fillMaxWidth().padding(horizontal = Spacing.sm, vertical = Spacing.xxs).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.s6),
        ) {
            GroupTab.entries.forEach { tab ->
                val label = when (tab) {
                    GroupTab.Expenses -> copy.detail.expenses
                    GroupTab.Balances -> copy.detail.balances
                    GroupTab.Activity -> copy.activity
                }
                val count = if (tab == GroupTab.Activity) activityCount else 0
                SkyTab(
                    label = label,
                    spoken = if (count > 0) "$label, ${copy.detail.newActivity(count)}" else label,
                    selected = tab == selected,
                    onClick = { onSelect(tab) },
                    wide = true,
                    end = { if (count > 0) CountBadge(count, onNavy = tab == selected) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

private const val TAB_FONT_SCALE = 1.3f

/** How many are new: white on navy, and the other way round on the chosen tab, which is navy itself. */
@Composable
private fun CountBadge(count: Int, onNavy: Boolean) {
    val scheme = MaterialTheme.colorScheme
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .sizeIn(minWidth = SkySizes.statusPill, minHeight = SkySizes.statusPill)
            .clip(CircleShape)
            .background(if (onNavy) scheme.onPrimary else scheme.primary)
            .padding(horizontal = Spacing.xxs)
            .clearAndSetSemantics {},
    ) {
        Text(LocalCopy.current.shared.detail.badgeCount(count), style = MaterialTheme.typography.labelMedium, color = if (onNavy) scheme.primary else scheme.onPrimary)
    }
}

/** #65: a group with nothing in it says what an expense does here, then the two ways forward. */
internal fun LazyListScope.expensesTab(
    state: GroupDetailUiState.Loaded,
    /** Null shows a repeat without opening it: its screen is switched off (#116). */
    onOpenRepeat: ((String) -> Unit)?,
    onOpenExpense: (String) -> Unit,
    onOpenPayment: (String) -> Unit,
    onAddExpense: () -> Unit,
    onInvite: () -> Unit,
) {
    if (state.repeats.isNotEmpty()) {
        item(key = "repeats") {
            SkyPageSheet(skyItem().padding(top = Spacing.xs)) {
                SkySectionHeader(text = LocalCopy.current.shared.detail.repeats)
                state.repeats.forEach { repeat ->
                    SkyKeyValueRow(
                        label = repeat.name,
                        value = repeat.line,
                        modifier = onOpenRepeat?.let { open -> Modifier.tappable(PtutRadii.r12, Role.Button) { open(repeat.id) } } ?: Modifier,
                    )
                }
            }
        }
    }
    if (state.days.isEmpty()) {
        item(key = "empty") { NoExpensesYet(canInvite = state.canInvite, onAddExpense = onAddExpense, onInvite = onInvite, modifier = skyItem()) }
    }
    state.days.forEachIndexed { index, day ->
        item(key = "day-${day.date}") {
            SkyCardPiece(CardPart.of(first = index == 0, last = false), skyItem().padding(top = if (index == 0) Spacing.xs else Spacing.none)) {
                DayLabel(day.label)
            }
        }
        items(day.rows, key = { it.id }) { row ->
            SkyCardPiece(CardPart.of(first = false, last = index == state.days.lastIndex && row.id == day.rows.last().id), skyItem()) {
                when (row) {
                    is GroupFeedRow.Expense -> ExpenseRow(row, onClick = { onOpenExpense(row.id) })
                    is GroupFeedRow.Payment -> PaymentRow(row, onClick = { onOpenPayment(row.id) })
                }
            }
        }
    }
}

/** A day's name, or what a stretch of the list holds, inside the card. */
@Composable
internal fun DayLabel(text: String) {
    Text(text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = Spacing.s12, bottom = Spacing.xxs))
}

@Composable
private fun NoExpensesYet(canInvite: Boolean, onAddExpense: () -> Unit, onInvite: () -> Unit, modifier: Modifier = Modifier) {
    val text = LocalCopy.current.shared
    Column(modifier.padding(horizontal = Spacing.md).padding(top = Spacing.md)) {
        Text(text.detail.noExpensesTitle, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
        Text(text.detail.noExpensesBody, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = Spacing.xs))
        SkyButton(text.detail.addAnExpense, onClick = onAddExpense, modifier = Modifier.fillMaxWidth().padding(top = Spacing.lg))
        if (canInvite) {
            SkyButton(text.invitePeople, onClick = onInvite, kind = SkyButtonKind.Second, modifier = Modifier.fillMaxWidth().padding(top = Spacing.s12))
        }
    }
}

/** #64: Who pays whom in place; with nobody to settle with, who is in the group. The header says they are square. */
internal fun LazyListScope.balancesTab(
    state: GroupDetailUiState.Loaded,
    balances: WhoPaysWhomUiState,
    onSimplify: (Boolean) -> Unit,
    onSettle: (String, String) -> Unit,
    onSettleMine: (from: String, to: String, amount: String) -> Unit,
    ask: PayAskActions?,
) {
    val loaded = balances as? WhoPaysWhomUiState.Loaded ?: return
    if (loaded.cards.isNotEmpty()) {
        item(key = "balances") {
            WhoPaysWhomContent(loaded, onSimplify = onSimplify, onSettle = onSettle, onSettleMine = onSettleMine, namesGroup = false, modifier = skyItem().padding(top = Spacing.sm)) { card ->
                AskToPayButton(card, ask)
            }
        }
        return
    }
    item(key = "square") {
        SkyCardPiece(CardPart.of(first = true, last = state.members.isEmpty()), skyItem().padding(top = Spacing.xs)) { DayLabel(LocalCopy.current.shared.detail.whoIsIn) }
    }
    items(state.members, key = { "member-${it.id}" }) { member ->
        SkyCardPiece(CardPart.of(first = false, last = member.id == state.members.last().id), skyItem()) {
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = SkySizes.transactionRow),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.s12),
            ) {
                MemberAvatar(member.face)
                SkyName(member.name, maxLines = Int.MAX_VALUE)
            }
        }
    }
}

/** #64: unseen changes first under their own heading, then the rest by day. */
internal fun LazyListScope.activityTab(activity: SharedActivityUiState?, onOpenExpense: (String) -> Unit, onOpenPayment: (String) -> Unit) {
    val state = activity ?: return
    fun open(entry: SharedEntryUiModel): (() -> Unit)? = entry.expenseId?.let { id -> { onOpenExpense(id) } }
        ?: entry.paymentId?.let { id -> { onOpenPayment(id) } }
    if (state.fresh.isEmpty() && state.days.isEmpty()) {
        item(key = "activity-empty") {
            Text(
                LocalCopy.current.shared.detail.activityEmpty,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = skyItem().padding(horizontal = Spacing.md).padding(top = Spacing.md),
            )
        }
        return
    }
    if (state.fresh.isNotEmpty()) {
        item(key = "activity-new") {
            SkyCardPiece(CardPart.Top, skyItem().padding(top = Spacing.xs)) { DayLabel(LocalCopy.current.shared.detail.newSinceLooked) }
        }
        items(state.fresh, key = { "new-${it.id}" }) { entry ->
            SkyCardPiece(CardPart.of(first = false, last = entry.id == state.fresh.last().id), skyItem()) { ActivityEntryRow(entry, isNew = true, onClick = open(entry)) }
        }
        // 33c: the rest sits under its own heading, so the line between new and seen is said.
        if (state.days.isNotEmpty()) item(key = "activity-earlier") { ActivityHeading(LocalCopy.current.shared.detail.earlier, skyItem()) }
    }
    activityDays(state.days, itemModifier = { skyItem() }, open = ::open)
}
