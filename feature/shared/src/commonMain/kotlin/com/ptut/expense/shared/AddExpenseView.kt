package com.ptut.expense.shared

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.ptut.expense.design.PtutIcon
import com.ptut.expense.design.PtutRadii
import com.ptut.expense.design.Sizes
import com.ptut.expense.design.SkySizes
import com.ptut.expense.design.Spacing
import com.ptut.expense.design.glassCard
import com.ptut.expense.design.ptut
import com.ptut.expense.design.ptutType
import com.ptut.expense.design.skyGround
import com.ptut.expense.design.tappable
import com.ptut.expense.domain.categories.chips
import com.ptut.expense.domain.shared.Currency
import com.ptut.expense.domain.shared.QuickSplit
import com.ptut.expense.domain.shared.SplitMode
import com.ptut.expense.locale.LocalCopy
import com.ptut.expense.locale.inAppDigits
import com.ptut.expense.ui.AppDigits
import com.ptut.expense.ui.sky.AskBeforeLeaving
import com.ptut.expense.ui.sky.CategoryChipRow
import com.ptut.expense.ui.sky.SkyBarIconAction
import com.ptut.expense.ui.sky.SkyBottomSheet
import com.ptut.expense.ui.sky.SkyButton
import com.ptut.expense.ui.sky.SkyButtonKind
import com.ptut.expense.ui.sky.SkyCheckbox
import com.ptut.expense.ui.sky.SkyChip
import com.ptut.expense.ui.sky.SkyChoiceRow
import com.ptut.expense.ui.sky.SkyDateTimeRow
import com.ptut.expense.ui.sky.SkyDiscardSheet
import com.ptut.expense.ui.sky.SkyEmptyState
import com.ptut.expense.ui.sky.SkyHairline
import com.ptut.expense.ui.sky.SkySegmentedToggle
import com.ptut.expense.ui.sky.SkyTopBar
import com.ptut.expense.ui.sky.SkyWarningBanner
import com.ptut.expense.ui.sky.drawStripes
import com.ptut.expense.ui.sky.largeText

/** The actions Add expense and Split options send back to [AddExpenseViewModel]. */
data class AddExpenseActions(
    val onClose: () -> Unit,
    val onAmount: (String) -> Unit,
    val onRate: (String) -> Unit,
    val onCurrency: (Currency) -> Unit,
    val onDescription: (String) -> Unit,
    val onNote: (String) -> Unit,
    val onTime: (Long) -> Unit,
    val onCategory: (String) -> Unit,
    val onPayer: (String) -> Unit,
    val onQuickSplit: (String, QuickSplit) -> Unit,
    val onQuickPayer: (String) -> Unit,
    val onIncluded: (memberId: String, included: Boolean) -> Unit,
    val onOpenSplit: (Boolean) -> Unit,
    val onSplitMode: (SplitMode) -> Unit,
    val onWeight: (String, String) -> Unit,
    val onGiveLeft: () -> Unit,
    val onSave: () -> Unit,
    val onRemove: () -> Unit,
    /** Asks who with again, keeping what was typed. Null on an edit: an expense stays in its group. */
    val onChangeGroup: (() -> Unit)? = null,
)

/** #183 (p28), with #138's Split options (p29) over it while it is open. */
@Composable
fun AddExpenseView(
    uiState: AddExpenseUiState,
    actions: AddExpenseActions,
    modifier: Modifier = Modifier,
    /** #116: Split options (41) is v2; without it the quick sheet ends at its own rows. */
    offerSplitOptions: Boolean = true,
) {
    val text = LocalCopy.current
    when (uiState) {
        AddExpenseUiState.Missing -> Column(modifier.fillMaxSize().skyGround().imePadding()) {
            SkyTopBar(title = text.shared.expense.splitBill, onBack = actions.onClose, backIcon = PtutIcon.Close, backLabel = text.common.close)
            SkyEmptyState(
                headline = text.shared.thisGroupIsGone,
                body = text.shared.expense.goneBody,
                status = text.shared.expense.goneStatus,
                statusIcon = PtutIcon.Check.image,
                modifier = Modifier.padding(horizontal = Spacing.md).padding(top = Spacing.md),
            )
        }

        is AddExpenseUiState.Ready -> if (uiState.form.splitOpen) {
            SplitOptions(uiState, actions, modifier)
        } else {
            Form(uiState, actions, offerSplitOptions, modifier)
        }
    }
}

@Composable
private fun Form(state: AddExpenseUiState.Ready, actions: AddExpenseActions, offerSplitOptions: Boolean, modifier: Modifier = Modifier) {
    val text = LocalCopy.current
    val words = text.shared.expense
    var sheet by rememberSaveable { mutableStateOf<String?>(null) }
    val form = state.form
    val asksFirst = state.changed && !form.saving
    // #214: back, the iOS swipe and ✕ ask before a changed form is lost.
    AskBeforeLeaving(changed = asksFirst, onAsk = { sheet = SHEET_DISCARD })
    // As Record payment and Join: the keyboard pushes Save and its hint up instead of covering them.
    val scroll = rememberScrollState()
    Column(modifier.fillMaxSize().skyGround().imePadding()) {
        SkyTopBar(
            title = if (state.isEdit) words.editExpense else words.splitBill,
            onBack = { if (asksFirst) sheet = SHEET_DISCARD else actions.onClose() },
            backIcon = PtutIcon.Close,
            backLabel = text.common.close,
            trailing = if (state.isEdit) {
                { SkyBarIconAction(icon = PtutIcon.Delete, label = words.removeThis, onClick = { sheet = SHEET_REMOVE }) }
            } else {
                null
            },
        )
        Column(
            modifier = Modifier.weight(1f).verticalScroll(scroll).padding(horizontal = Spacing.md),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Pill(text = state.groupLine, icon = PtutIcon.Group, onClick = actions.onChangeGroup.takeUnless { state.isEdit })
            Pill(
                text = "${form.currency.code} ${form.currency.symbol}",
                icon = null,
                onClick = if (form.locked) null else ({ sheet = SHEET_CURRENCY }),
                sky = true,
                modifier = Modifier.padding(top = Spacing.md),
            )
            AmountField(
                symbol = form.currency.symbol,
                text = form.amountText,
                onText = actions.onAmount,
                readOnly = form.locked,
                focusFirst = !form.locked && !state.isEdit,
                modifier = Modifier.padding(top = Spacing.sm),
            )
            state.lockedLine?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.padding(top = Spacing.xs))
            }
            if (state.rateUnitLabel != null) {
                Row(
                    modifier = Modifier.padding(top = Spacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                ) {
                    Text(state.rateUnitLabel, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    NumberField(text = form.rateText, onText = actions.onRate, label = state.rateUnitLabel, modifier = Modifier.width(SkySizes.rateField))
                }
            }
            state.groupMoneyLine?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.padding(top = Spacing.xs))
            }
            Spacer(Modifier.height(Spacing.md))
            SkyHairline()
            IconRow(icon = PtutIcon.Edit) {
                SharedTextField(value = form.description, onValueChange = actions.onDescription, label = words.whatFor, placeholder = state.categoryName ?: words.whatForHint)
            }
            // #186: a locked date still shows; it only stops opening the picker.
            SkyDateTimeRow(epochMillis = form.occurredAtEpochMillis, onPick = actions.onTime, enabled = !form.locked)
            if (form.categoryLocked) {
                IconRow(icon = state.categoryIcon?.let { PtutIcon.named(it) } ?: PtutIcon.ReceiptLong) {
                    Text(state.categoryName ?: words.pickCategory, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                }
            } else {
                // Chips in place of a row and its sheet: changing the picked category is one tap, not two.
                CategoryChipRow(
                    chips = state.categories.chips(state.categories.firstOrNull { it.id == form.categoryId }, emptyMap()),
                    all = state.categories,
                    selectedId = form.categoryId,
                    onPick = { actions.onCategory(it.id) },
                    icons = true,
                    modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.xs),
                )
            }
            IconRow(icon = PtutIcon.ListAlt) {
                SharedTextField(value = form.note, onValueChange = actions.onNote, label = text.common.note, placeholder = words.addNote)
            }
            PaidAndSplit(state, onClick = { sheet = SHEET_QUICK }, modifier = Modifier.padding(top = Spacing.md))
            Spacer(Modifier.height(Spacing.lg))
        }
        // Before the tap, so the full amount in History is no surprise next to your part here.
        state.historyLine?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.md).padding(bottom = Spacing.xs),
            )
        }
        SkyButton(
            words.saveExpense,
            onClick = actions.onSave,
            enabled = state.canSave,
            modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.md).padding(bottom = if (state.hint != null) Spacing.xs else Spacing.md),
        )
        // #216: a dark Save says what it still needs.
        state.hint?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.md).padding(bottom = Spacing.md).semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }

    when (sheet) {
        SHEET_DISCARD -> SkyDiscardSheet(
            onKeep = { sheet = null },
            onDiscard = {
                sheet = null
                actions.onClose()
            },
        )

        SHEET_CURRENCY -> SkyBottomSheet(onDismissRequest = { sheet = null }) { skySheet ->
            Text(words.currency, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(top = Spacing.sm))
            Column(Modifier.verticalScroll(rememberScrollState())) {
                state.currencies.forEach { currency ->
                    SkyChoiceRow(
                        label = "${currency.code}  ${currency.symbol}",
                        selected = currency == form.currency,
                        onClick = {
                            skySheet.close {
                                sheet = null
                                actions.onCurrency(currency)
                            }
                        },
                    )
                }
            }
        }

        SHEET_QUICK -> SkyBottomSheet(onDismissRequest = { sheet = null }) { skySheet ->
            QuickSplitSheet(
                state = state,
                onPayer = actions.onQuickPayer,
                onIncluded = actions.onIncluded,
                onDone = { skySheet.close { sheet = null } },
                onChoice = { payerId, choice ->
                    skySheet.close {
                        sheet = null
                        actions.onQuickSplit(payerId, choice)
                    }
                },
                onMore = {
                    skySheet.close {
                        sheet = null
                        actions.onOpenSplit(true)
                    }
                }.takeIf { offerSplitOptions },
            )
        }

        SHEET_REMOVE -> SkyBottomSheet(onDismissRequest = { sheet = null }) { skySheet ->
            Text(words.removeAsk, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(top = Spacing.sm))
            Text(
                words.removeBody,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = Spacing.xs),
            )
            SkyButton(
                words.remove,
                onClick = {
                    skySheet.close {
                        sheet = null
                        actions.onRemove()
                    }
                },
                kind = SkyButtonKind.Danger,
                modifier = Modifier.fillMaxWidth().padding(top = Spacing.md),
            )
        }
    }
}

/** The card: who paid and how it splits in one line, and what that means for you under it. */
@Composable
private fun PaidAndSplit(state: AddExpenseUiState.Ready, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val text = LocalCopy.current.shared.expense
    Column(
        modifier = modifier
            .fillMaxWidth()
            .glassCard()
            .tappable(PtutRadii.card, Role.Button, onClick = onClick)
            .padding(horizontal = Spacing.sm, vertical = Spacing.s12),
    ) {
        Text(text.paidAndSplit, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            Text(state.quick.summary, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
            Icon(PtutIcon.ChevronRight.image, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(SkySizes.cardGlyph))
        }
        state.quick.names?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = Spacing.xxs))
        }
        state.resultLine?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(top = Spacing.xs))
        }
    }
}

/** The quick choices: a chip per payer and a tick per person in a group of three or more, else the rows; then More options. */
@Composable
private fun ColumnScope.QuickSplitSheet(
    state: AddExpenseUiState.Ready,
    onPayer: (String) -> Unit,
    onIncluded: (String, Boolean) -> Unit,
    onChoice: (String, QuickSplit) -> Unit,
    onMore: (() -> Unit)?,
    onDone: () -> Unit,
) {
    val text = LocalCopy.current.shared
    val quick = state.quick
    val ticks = quick.people.isNotEmpty()
    Text(
        if (ticks) text.expense.whoIsIn else text.expense.paidAndSplit,
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(top = Spacing.sm),
    )
    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
        if (state.form.payerLocked) {
            Text(text.expense.payerLocked, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = Spacing.xs))
        }
        if (quick.chips.isNotEmpty()) {
            Text(text.paidBy, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = Spacing.sm))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            ) {
                quick.chips.forEach { chip -> SkyChip(label = chip.name, selected = chip.selected, onClick = { onPayer(chip.memberId) }) }
            }
        }
        if (ticks) {
            Text(text.expense.splitBetween, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = Spacing.sm))
            quick.people.forEach { person -> PersonTickRow(person, onChange = { onIncluded(person.memberId, it) }) }
        }
        quick.rows.forEach { row ->
            TwoLineChoiceRow(title = row.label, detail = row.result, owe = row.owe, selected = row.selected, onClick = { onChoice(row.payerId, row.choice) })
        }
        if (onMore != null) {
            SkyHairline()
            TwoLineChoiceRow(title = text.expense.moreOptions, detail = quick.moreHint, owe = false, selected = quick.moreSelected, onClick = onMore, chevron = true)
        }
    }
    // A row in a group of two closes the sheet itself; ticks can be several, so they need a way to say done.
    if (ticks) SkyButton(LocalCopy.current.common.done, onClick = onDone, modifier = Modifier.fillMaxWidth().padding(top = Spacing.md))
}

/** One person and their part. The whole row is the tick. */
@Composable
private fun PersonTickRow(person: QuickPersonUiModel, onChange: (Boolean) -> Unit) {
    val detail = if (person.included) person.amount else LocalCopy.current.shared.expense.notInThisOne
    val stacked = largeText
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = SkySizes.transactionRow)
            .semantics(mergeDescendants = true) { toggleableState = ToggleableState(person.included) }
            .tappable(PtutRadii.r12, Role.Checkbox, enabled = person.canChange) { onChange(!person.included) },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Column(Modifier.weight(1f)) {
            Text(person.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            if (stacked) detail?.let { PersonPart(it) }
        }
        if (!stacked) detail?.let { PersonPart(it) }
        SkyCheckbox(checked = person.included, onCheckedChange = null)
    }
}

@Composable
private fun PersonPart(text: String) = Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun TwoLineChoiceRow(title: String, detail: String?, owe: Boolean, selected: Boolean, onClick: () -> Unit, chevron: Boolean = false) {
    val chosen = LocalCopy.current.shared.chosen
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = SkySizes.transactionRow)
            .tappable(PtutRadii.r12, Role.Button, onClick = onClick)
            .semantics { this.selected = selected }
            .padding(vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            detail?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (owe) MaterialTheme.ptut.signatureInk else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = Spacing.xxs),
                )
            }
        }
        if (selected) Icon(PtutIcon.Check.image, contentDescription = chosen, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(SkySizes.cardGlyph))
        if (chevron) Icon(PtutIcon.ChevronRight.image, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(SkySizes.cardGlyph))
    }
}

/** p29: four modes, one row per member, the live check, and DONE once it adds up. */
@Composable
private fun SplitOptions(state: AddExpenseUiState.Ready, actions: AddExpenseActions, modifier: Modifier = Modifier) {
    val text = LocalCopy.current
    val split = state.split
    val modes = SplitMode.entries
    var payerOpen by rememberSaveable { mutableStateOf(false) }
    CloseOnBack { actions.onOpenSplit(false) }
    val scroll = rememberScrollState()
    Column(modifier.fillMaxSize().skyGround()) {
        SkyTopBar(title = split.title, onBack = { actions.onOpenSplit(false) })
        Column(Modifier.weight(1f).verticalScroll(scroll).padding(horizontal = Spacing.md)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = SkySizes.transactionRow)
                    .then(if (state.form.payerLocked) Modifier else Modifier.tappable(PtutRadii.r12, Role.Button) { payerOpen = true }),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            ) {
                Text(text.shared.paidBy, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                Text(state.payerName, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                if (!state.form.payerLocked) Icon(PtutIcon.ChevronRight.image, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(SkySizes.cardGlyph))
            }
            SkySegmentedToggle(
                options = modes.map { it.label() },
                selected = modes.indexOf(split.mode),
                onSelect = { actions.onSplitMode(modes[it]) },
            )
            split.rows.forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth().heightIn(min = SkySizes.transactionRow).padding(top = Spacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.s12),
                ) {
                    MemberAvatar(label = row.name.take(1).uppercase(), isMe = row.isMe)
                    Text(row.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                    if (split.mode == SplitMode.Equally) {
                        Text(row.part, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    } else {
                        Column(horizontalAlignment = Alignment.End) {
                            WeightField(
                                text = row.text,
                                onText = { actions.onWeight(row.memberId, it) },
                                suffix = when (split.mode) {
                                    SplitMode.Percent -> "%"
                                    SplitMode.Shares -> "×"
                                    else -> ""
                                },
                                label = text.shared.expense.weightLabel(row.name, split.mode.label()),
                            )
                            // #218: what that person pays, under their field.
                            row.detail?.let {
                                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = Spacing.xxs))
                            }
                        }
                    }
                }
                SkyHairline()
            }
            if (split.leftTitle != null && split.leftBody != null) {
                SkyWarningBanner(
                    title = split.leftTitle,
                    body = split.leftBody,
                    actionLabel = split.giveToLabel,
                    onAction = if (split.giveToLabel != null) actions.onGiveLeft else null,
                    modifier = Modifier.padding(top = Spacing.md).semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            if (split.mode == SplitMode.Exact || split.mode == SplitMode.Percent) {
                Progress(split.progress, modifier = Modifier.padding(top = Spacing.md))
            }
            val help = when (split.mode) {
                SplitMode.Percent -> text.shared.expense.percentHelp
                SplitMode.Shares -> text.shared.expense.sharesHelp
                else -> null
            }
            help?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = Spacing.sm),
                )
            }
        }
        SkyButton(
            text.common.done,
            onClick = { actions.onOpenSplit(false) },
            enabled = split.complete,
            modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.md).padding(bottom = Spacing.md),
        )
    }
    if (payerOpen) {
        SkyBottomSheet(onDismissRequest = { payerOpen = false }) { sheet ->
            Text(text.shared.paidBy, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(top = Spacing.sm))
            state.payers.forEach { payer ->
                SkyChoiceRow(
                    label = payer.name,
                    selected = payer.name == state.payerName,
                    onClick = {
                        sheet.close {
                            payerOpen = false
                            actions.onPayer(payer.memberId)
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun Progress(fraction: Float, modifier: Modifier = Modifier) {
    val fill = MaterialTheme.colorScheme.onSurface
    val rest = MaterialTheme.ptut.meterRest
    Spacer(modifier.fillMaxWidth().height(SkySizes.shareBar).drawBehind { drawStripes(SkySizes.stripeSmall, SkySizes.stripeSmallGap, color = fill, rest = rest, share = fraction) })
}

/** p28's centre: the amount in its own currency, typed with the number keyboard. */
@Composable
private fun AmountField(
    symbol: String,
    text: String,
    onText: (String) -> Unit,
    modifier: Modifier = Modifier,
    readOnly: Boolean = false,
    focusFirst: Boolean = false,
) {
    val label = LocalCopy.current.common.amount
    val focus = remember { FocusRequester() }
    var focusedOnce by rememberSaveable { mutableStateOf(false) }
    // #66: once per screen, so a rotation or a closed sheet does not pull the keyboard back up.
    LaunchedEffect(focusFirst) {
        if (focusFirst && !focusedOnce) {
            focus.requestFocus()
            focusedOnce = true
        }
    }
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(symbol, style = MaterialTheme.ptutType.heroSymbol, color = MaterialTheme.colorScheme.onSurface)
        Box(contentAlignment = Alignment.CenterStart) {
            if (text.isEmpty()) Text("0".inAppDigits(), style = MaterialTheme.ptutType.hero, color = MaterialTheme.colorScheme.onSurfaceVariant)
            BasicTextField(
                value = text,
                onValueChange = onText,
                readOnly = readOnly,
                singleLine = true,
                textStyle = MaterialTheme.ptutType.hero.copy(color = MaterialTheme.colorScheme.onSurface),
                visualTransformation = AppDigits,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                modifier = Modifier.width(IntrinsicSize.Min).widthIn(min = Sizes.minTouchTarget).focusRequester(focus).semantics { contentDescription = label },
            )
        }
    }
}

@Composable
private fun NumberField(text: String, onText: (String) -> Unit, label: String, modifier: Modifier = Modifier) {
    BasicTextField(
        value = text,
        onValueChange = onText,
        singleLine = true,
        textStyle = MaterialTheme.typography.titleMedium.copy(color = MaterialTheme.colorScheme.onSurface),
        visualTransformation = AppDigits,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        modifier = modifier
            .heightIn(min = SkySizes.search)
            .clip(PtutRadii.r12)
            .background(MaterialTheme.ptut.raised)
            .padding(horizontal = Spacing.s12, vertical = Spacing.s10)
            .semantics { contentDescription = label },
    )
}

/** p29: a white field; the one being edited gets an ink outline. */
@Composable
private fun WeightField(text: String, onText: (String) -> Unit, suffix: String, label: String) {
    var focused by rememberSaveable { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .width(SkySizes.weightField)
            .heightIn(min = SkySizes.search)
            .clip(PtutRadii.r14)
            .background(MaterialTheme.ptut.raised)
            .then(if (focused) Modifier.border(SkySizes.focusEdge, MaterialTheme.colorScheme.onSurface, PtutRadii.r14) else Modifier)
            .padding(horizontal = Spacing.s12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicTextField(
            value = text,
            onValueChange = onText,
            singleLine = true,
            textStyle = MaterialTheme.typography.titleMedium.copy(color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.End),
            visualTransformation = AppDigits,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            modifier = Modifier
                .weight(1f)
                .onFocusChanged { focused = it.isFocused }
                .semantics { contentDescription = label },
        )
        if (suffix.isNotEmpty()) Text(suffix, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** A pill-shaped chip: the group line or the currency chip, with a chevron while it can change. */
@Composable
private fun Pill(
    text: String,
    icon: PtutIcon?,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    sky: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    val ink = if (sky) scheme.onPrimaryContainer else scheme.onSurface
    Row(
        modifier = modifier
            .heightIn(min = SkySizes.search)
            .clip(CircleShape)
            .background(if (sky) scheme.primaryContainer else MaterialTheme.ptut.raised)
            .then(if (onClick != null) Modifier.tappable(CircleShape, Role.Button, onClick = onClick) else Modifier)
            .padding(horizontal = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        icon?.let { Icon(it.image, contentDescription = null, tint = ink, modifier = Modifier.size(SkySizes.cardGlyph)) }
        Text(text, style = MaterialTheme.typography.titleSmall, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
        if (onClick != null) Icon(PtutIcon.ChevronDown.image, contentDescription = null, tint = ink, modifier = Modifier.size(SkySizes.cardGlyph))
    }
}

/** A plain row with its icon on the left, ruled underneath (p28). */
@Composable
private fun IconRow(icon: PtutIcon, onClick: (() -> Unit)? = null, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = SkySizes.transactionRow)
            .then(if (onClick != null) Modifier.tappable(PtutRadii.r12, Role.Button, onClick = onClick) else Modifier)
            .padding(vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Icon(icon.image, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(SkySizes.barGlyph))
        content()
    }
    SkyHairline()
}

/** #214: back and the iOS swipe close Split options and return to the form, not leave the screen. */
@Suppress("DEPRECATION")
@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun CloseOnBack(onBack: () -> Unit) {
    BackHandler(enabled = true, onBack = onBack)
}

private const val SHEET_CURRENCY = "currency"
private const val SHEET_QUICK = "quick"
private const val SHEET_REMOVE = "remove"
private const val SHEET_DISCARD = "discard"
