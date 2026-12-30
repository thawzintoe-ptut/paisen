package com.ptut.expense.confirm

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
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
import com.ptut.expense.domain.Category
import com.ptut.expense.domain.Direction
import com.ptut.expense.domain.HomeTime
import com.ptut.expense.domain.Separators
import com.ptut.expense.domain.SubCategory
import com.ptut.expense.domain.slip.SavedCopy
import com.ptut.expense.domain.slip.SlipField
import com.ptut.expense.locale.LocalCopy
import com.ptut.expense.locale.SlipsCopy
import com.ptut.expense.locale.incomeSlipCopy
import com.ptut.expense.locale.noteCopy
import com.ptut.expense.ui.AmountEntry
import com.ptut.expense.ui.KeyboardAmountField
import com.ptut.expense.ui.SlipPicture
import com.ptut.expense.ui.SlipPictureViewer
import com.ptut.expense.ui.sky.CategoryChipRow
import com.ptut.expense.ui.sky.SkyBarIconAction
import com.ptut.expense.ui.sky.SkyButton
import com.ptut.expense.ui.sky.SkyButtonKind
import com.ptut.expense.ui.sky.SkyButtonPair
import com.ptut.expense.ui.sky.SkyChip
import com.ptut.expense.ui.sky.SkyDateTimePicker
import com.ptut.expense.ui.sky.SkyEditableKeyValueRow
import com.ptut.expense.ui.sky.SkyEmptyState
import com.ptut.expense.ui.sky.SkyHairline
import com.ptut.expense.ui.sky.SkyKeyValueRow
import com.ptut.expense.ui.sky.SkyNoticeCard
import com.ptut.expense.ui.sky.SkyPill
import com.ptut.expense.ui.sky.SkyRateRow
import com.ptut.expense.ui.sky.SkySegmentedToggle
import com.ptut.expense.ui.sky.SkySubChipBox
import com.ptut.expense.ui.sky.SkySwitchRow
import com.ptut.expense.ui.sky.SkyTextAction
import com.ptut.expense.ui.sky.SkyTopBar

/**
 * Check slip (ZIXO look, Dec 2026): the amount read off the slip on the sky with how sure the
 * reader was, its three rows in a card, the category chips, then Not mine beside Confirm.
 *
 * The slip's own picture opens from the top bar, and stands on the page when anything on the slip
 * needs a second look (#118). The number keyboard opens when the amount did not read or the amount
 * is tapped (#147 R3, #204), so an unread slip can still be saved. The rule note shows before the
 * rule exists (FR-13, K13), and no account number is ever shown.
 *
 * Stateless: [ConfirmSlipViewModel] holds what is typed, so a rotation does not lose the amount
 * someone read off a slip they may no longer have in front of them.
 *
 * #217, #72: a reading bar with Confirm waiting while the slip is awaited, and a message with a way
 * back once it has gone.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ConfirmSlipView(
    uiState: ConfirmSlipUiState,
    onType: (AmountEntry) -> Unit,
    onCategory: (Category) -> Unit,
    onSubCategory: (SubCategory) -> Unit,
    onSave: () -> Unit,
    onNotMine: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    onShopName: (String) -> Unit = {},
    onChooseDebt: (Int) -> Unit = {},
    onPayDebt: (keepInSpending: Boolean) -> Unit = {},
    onNotThisDebt: () -> Unit = {},
    onPlanned: (Boolean) -> Unit = {},
    onRate: (String) -> Unit = {},
    /** Saves the slip as Confirm does, then asks who to split it with. */
    onSplit: () -> Unit = {},
    /** Which way the money went, and when, on a new kind of slip. */
    onTurn: (Direction) -> Unit = {},
    onDate: (Long) -> Unit = {},
) {
    val text = LocalCopy.current.slips
    val common = LocalCopy.current.common
    var viewing by rememberSaveable { mutableStateOf(false) }
    if (viewing) SlipPictureViewer(id = uiState.slipId, onClose = { viewing = false })
    val focus = LocalFocusManager.current
    // #216: the keyboard goes, so the hint and the chips it points at can both be seen.
    LaunchedEffect(uiState.askForCategory) { if (uiState.askForCategory) focus.clearFocus() }
    val openLink = LocalUriHandler.current
    val scroll = rememberScrollState()
    Column(
        modifier = modifier
            .fillMaxSize()
            .skyGround()
            .navigationBarsPadding()
            // Confirm rides above the keyboard, so typing the amount needs no scroll (#204).
            .imePadding()
            // The iOS decimal pad has no Done key, so a tap anywhere else puts the keyboard away.
            .pointerInput(Unit) { detectTapGestures { focus.clearFocus() } },
    ) {
        SkyTopBar(
            title = text.checkSlip,
            onBack = onClose,
            backLabel = text.closeWithoutSaving,
            // Not while the picture stands on the page: a tap on it opens it.
            trailing = if (uiState.phase == ConfirmSlipPhase.Missing || (uiState.showsPicture && uiState.phase != ConfirmSlipPhase.Loading)) {
                null
            } else {
                { SkyBarIconAction(icon = PtutIcon.PhotoLibrary, label = LocalCopy.current.shell.openSlipPicture, onClick = { viewing = true }) }
            },
        )
        when (uiState.phase) {
            // 21b: the form keeps its shape while the slip is read, so nothing jumps when it arrives.
            ConfirmSlipPhase.Loading -> {
                Column(
                    modifier = Modifier.weight(1f).verticalScroll(scroll).padding(horizontal = Spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(Spacing.s12),
                ) {
                    ReadingSlip()
                    Column(Modifier.glassCard().padding(horizontal = Spacing.sm, vertical = Spacing.s2)) {
                        listOf(text.paidTo, uiState.whenLabel, text.reference).forEachIndexed { index, label ->
                            if (index > 0) SkyHairline()
                            UnreadRow(label)
                        }
                    }
                    CategoryTitle()
                    CategoryChipRow(chips = uiState.chips, all = uiState.categories, selectedId = uiState.category?.id, onPick = onCategory, icons = true)
                }
                ConfirmButtons(uiState, onSave = onSave, onNotMine = onNotMine)
                return@Column
            }

            ConfirmSlipPhase.Missing -> {
                SkyEmptyState(
                    headline = text.slipGoneHeadline,
                    body = text.slipGoneBody,
                    status = text.slipGoneStatus,
                    statusIcon = PtutIcon.Check.image,
                    cta = common.back,
                    onCta = onClose,
                    modifier = Modifier.padding(horizontal = Spacing.md).padding(top = Spacing.md),
                )
                return@Column
            }

            ConfirmSlipPhase.Ready, ConfirmSlipPhase.Saving, ConfirmSlipPhase.Saved, ConfirmSlipPhase.Dismissed -> Unit
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(scroll)
                .padding(horizontal = Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(Spacing.s12),
        ) {
            uiState.savedCopy?.let { SkyNoticeCard(text = if (it == SavedCopy.SameReference) text.alreadySaved else text.sameDaySaved, icon = PtutIcon.Info.image) }
            if (uiState.newKind) SkyNoticeCard(text = text.newKindNotice, icon = PtutIcon.Info.image)
            // Over the debt question, which is about one side only.
            if (uiState.canTurn) {
                SkySegmentedToggle(
                    options = listOf(common.expense, common.income),
                    selected = if (uiState.moneyIn) 1 else 0,
                    onSelect = { onTurn(if (it == 1) Direction.Income else Direction.Expense) },
                )
            }
            // Before the form, because the answer decides whether the rest of it is needed at all.
            uiState.debtMatch?.let { match ->
                DebtMatchCard(match, enabled = !uiState.saving, onChoose = onChooseDebt, onPay = onPayDebt, onNotThis = onNotThisDebt)
            }
            uiState.debtPaidNote?.let { SkyNoticeCard(text = it, icon = PtutIcon.CheckCircle.image) }
            SlipAmount(uiState, onType)
            // Something to check against: the slip itself, without a tap.
            if (uiState.showsPicture) {
                SlipPicture(
                    id = uiState.slipId,
                    shape = PtutRadii.r20,
                    maxSide = Sizes.slipPanelHeight,
                    caption = uiState.pictureCaption,
                    onOpen = { viewing = true },
                    modifier = Modifier.align(Alignment.CenterHorizontally).width(Sizes.slipPanelWidth).height(Sizes.slipPanelHeight),
                )
            }

            // #33: a kyat slip becomes baht at this rate. The link opens a money-transfer rate to copy from.
            if (uiState.asksRate) {
                SkyRateRow(uiState.rateText, uiState.rateUnit, uiState.homeLine, onRate, onTodaysRate = { openLink.openUri(TODAYS_RATE) })
            }

            Column(Modifier.glassCard().padding(horizontal = Spacing.sm, vertical = Spacing.s2)) {
                // The shop is named where it is shown: a read name can be put right in place, and
                // noise or a slip with no shop starts empty with what it was read as for a hint.
                SkyEditableKeyValueRow(
                    label = (if (uiState.moneyIn) incomeSlipCopy().moneyInFrom else text.paidTo).marked(SlipField.Counterparty in uiState.lowConfidence, text),
                    value = uiState.shopName,
                    onValueChange = onShopName,
                    placeholder = uiState.nameHint,
                )
                if (uiState.newKind) {
                    SkyDateTimePicker(epochMillis = uiState.occurredAtEpochMillis, onPick = onDate, zone = HomeTime) { _, open ->
                        SkyKeyValueRow(label = uiState.whenLabel, value = uiState.date, editable = true, modifier = Modifier.tappable(RectangleShape, Role.Button, onClick = open))
                    }
                } else {
                    SkyKeyValueRow(label = uiState.whenLabel, value = uiState.date)
                }
                SkyKeyValueRow(
                    label = text.reference.marked(SlipField.Reference in uiState.lowConfidence, text),
                    value = uiState.reference.ifBlank { "—" },
                    last = true,
                )
            }

            // Research finding 2: a Thai name the reader could not read is named once, in the row above.
            if (uiState.nameable) {
                Column {
                    Text(text.whatIsThisShop, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                    Text(
                        text.shopReadAsNoise,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = Spacing.xxs),
                    )
                }
            }

            CategoryTitle()
            CategoryChipRow(
                chips = uiState.chips,
                all = uiState.categories,
                selectedId = uiState.category?.id,
                onPick = onCategory,
                icons = true,
            )
            uiState.suggestionNote?.let { note ->
                Text(note, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            // Between the chips and the rule note: the note stays about the parent (R5 in #147).
            if (uiState.subCategories.isNotEmpty()) {
                SkySubChipBox(
                    options = uiState.subCategories,
                    name = SubCategory::name,
                    selected = uiState.subCategory,
                    onSelect = onSubCategory,
                )
            }

            // #22: money out only, and only in builds that offer the weekly note.
            if (uiState.offersPlanned) {
                val words = noteCopy()
                SkySwitchRow(label = words.planned, hint = words.plannedHint, checked = uiState.planned, onCheckedChange = onPlanned)
            }

            if (uiState.offersSplit) SplitSlipRow(enabled = uiState.canSave, onClick = onSplit)

            // FR-13, before the rule exists: a rule found out about afterwards was never agreed to.
            SkyNoticeCard(
                text = uiState.ruleNote,
                icon = if (uiState.shopRead) PtutIcon.Bolt.image else PtutIcon.Info.image,
            )
        }
        // #216: beside Confirm and above the keyboard, where a toast could not be seen.
        uiState.categoryHint?.let { hint ->
            Text(
                text = hint,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.ptut.warnInk,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.sm)
                    .padding(top = Spacing.xs)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        ConfirmButtons(uiState, onSave = onSave, onNotMine = onNotMine)
    }
}

/** The amount as large as Reports' total, typed in place, with what the reader made of it over and under it. */
@Composable
private fun SlipAmount(uiState: ConfirmSlipUiState, onType: (AmountEntry) -> Unit) {
    val text = LocalCopy.current.slips
    val lead = if (uiState.amountUnread) text.amountNotRead else text.readFromSlip
    val sure = !uiState.amountUnread && uiState.lowConfidence.isEmpty()
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = listOfNotNull(lead, uiState.left.takeIf { it > 1 }?.let(text.slipsLeft)).joinToString(Separators.DOT),
            style = MaterialTheme.ptutType.sectionTitle,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        KeyboardAmountField(
            entry = uiState.entry,
            onType = onType,
            label = uiState.amountLabel,
            openOnStart = uiState.amountUnread,
            symbol = uiState.currencySymbol,
            centred = true,
        )
        // "The amount was not read" stands above the field, so a pill would say it twice.
        if (!uiState.amountUnread) SkyPill(uiState.confidence, icon = if (sure) PtutIcon.Check.image else PtutIcon.Info.image)
    }
}

@Composable
private fun CategoryTitle() = Text(
    text = LocalCopy.current.common.category,
    style = MaterialTheme.typography.titleSmall,
    color = MaterialTheme.colorScheme.onSurface,
    modifier = Modifier.padding(start = Spacing.xxs, top = Spacing.xxs),
)

/** #72: a moving bar where the amount will stand while the slip is read; Confirm below waits. */
@Composable
private fun ReadingSlip(modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(vertical = Spacing.md), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Text(
            text = LocalCopy.current.slips.readingSlip,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        LinearProgressIndicator(
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.ptut.barTrack,
            modifier = Modifier.fillMaxWidth(UNREAD_VALUE_WIDTH),
        )
    }
}

/** 21b: a row whose value has not been read yet. The label stays, so a screen reader hears what is coming. */
@Composable
private fun UnreadRow(label: String) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = SkySizes.keyValueRow).padding(vertical = Spacing.s12),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.ptutType.meta, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Box(Modifier.fillMaxWidth(UNREAD_VALUE_WIDTH).height(Spacing.s12).background(MaterialTheme.ptut.barTrack, PtutRadii.r12))
    }
}

private const val UNREAD_VALUE_WIDTH = 0.5f

@Composable
private fun SplitSlipRow(enabled: Boolean, onClick: () -> Unit) {
    val copy = LocalCopy.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .glassCard()
            .tappable(PtutRadii.card, Role.Button, enabled = enabled, onClick = onClick)
            .semantics(mergeDescendants = true) {}
            .heightIn(min = SkySizes.transactionRow)
            .padding(horizontal = Spacing.sm, vertical = Spacing.xs),
        horizontalArrangement = Arrangement.spacedBy(Spacing.s12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(PtutIcon.Group.image, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(SkySizes.cardGlyph))
        Column(Modifier.weight(1f)) {
            Text(copy.add.splitThisBill, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Text(copy.slips.splitHint, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(PtutIcon.ChevronRight.image, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(SkySizes.cardGlyph))
    }
}

@Composable
private fun ConfirmButtons(uiState: ConfirmSlipUiState, onSave: () -> Unit, onNotMine: () -> Unit) {
    val text = LocalCopy.current.slips
    SkyButtonPair(
        second = {
            SkyButton(
                label = text.notMine,
                onClick = onNotMine,
                kind = SkyButtonKind.Second,
                icon = PtutIcon.Close,
                // 21b: a slip that is not mine can go before it is read.
                enabled = !uiState.saving,
            )
        },
        // Live without a category, so the press can say what is missing (FR-11).
        main = { SkyButton(label = text.confirm, onClick = onSave, icon = PtutIcon.Check, enabled = uiState.canSave) },
        modifier = Modifier.padding(start = Spacing.sm, end = Spacing.sm, top = Spacing.xs, bottom = Spacing.sm),
    )
}

/** The slip's amount is a debt I owe in a shared group: say which, and let the person decide. */
@Composable
private fun DebtMatchCard(
    match: DebtMatchUiModel,
    enabled: Boolean,
    onChoose: (Int) -> Unit,
    onPay: (keepInSpending: Boolean) -> Unit,
    onNotThis: () -> Unit,
) {
    val text = LocalCopy.current.slips
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .glassCard()
            .padding(Spacing.sm),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
            Icon(PtutIcon.Group.image, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(SkySizes.rowGlyph))
            Text(
                match.question,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        listOfNotNull(match.warning, match.left).forEach { line ->
            Text(line, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (match.maybeOld) {
            Text(
                LocalCopy.current.shared.settle.askMaybeOld,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        if (match.choices.size > 1) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                match.choices.forEachIndexed { index, choice ->
                    SkyChip(label = choice, selected = index == match.chosen, onClick = { onChoose(index) })
                }
            }
        }
        // Both answers white: Confirm at the bottom stays the screen's one ink button (UX pass, Nov 2026).
        SkyButton(
            text.debtOnly,
            onClick = { onPay(false) },
            kind = SkyButtonKind.Second,
            enabled = enabled,
            modifier = Modifier.fillMaxWidth().padding(top = Spacing.xxs),
        )
        SkyButton(match.keepLabel, onClick = { onPay(true) }, kind = SkyButtonKind.Second, enabled = enabled, modifier = Modifier.fillMaxWidth())
        // In the place of the third answer, so nothing on the card moves while the yes waits.
        if (match.checking) {
            Text(
                LocalCopy.current.shared.settle.askChecking,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .heightIn(min = Sizes.minTouchTarget)
                    .wrapContentHeight()
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
        } else {
            SkyTextAction(text.debtNotThis, onClick = onNotThis, enabled = enabled, modifier = Modifier.align(Alignment.CenterHorizontally))
        }
    }
}

/** A field the parser had to judge says so, so it is checked against the picture first. */
private fun String.marked(unsure: Boolean, text: SlipsCopy): String = if (unsure) text.checkIt(this) else this

/** TrueMoney Myanmar's transfer page shows the day's baht-to-kyat rate; there is no feed to fetch it from. */
private const val TODAYS_RATE = "https://truemoney.com.mm/en/services/irmoney-service/"
