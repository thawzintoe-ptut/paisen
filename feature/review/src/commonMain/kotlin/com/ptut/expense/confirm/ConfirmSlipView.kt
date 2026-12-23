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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import com.ptut.expense.design.PtutIcon
import com.ptut.expense.design.PtutRadii
import com.ptut.expense.design.Sizes
import com.ptut.expense.design.SkySizes
import com.ptut.expense.design.Spacing
import com.ptut.expense.design.ptut
import com.ptut.expense.design.ptutType
import com.ptut.expense.domain.Category
import com.ptut.expense.domain.SubCategory
import com.ptut.expense.domain.slip.SlipField
import com.ptut.expense.locale.LocalCopy
import com.ptut.expense.locale.SlipsCopy
import com.ptut.expense.locale.currencyCopy
import com.ptut.expense.locale.incomeSlipCopy
import com.ptut.expense.locale.noteCopy
import com.ptut.expense.ui.AmountEntry
import com.ptut.expense.ui.KeyboardAmountField
import com.ptut.expense.ui.SlipPicture
import com.ptut.expense.ui.SlipPictureViewer
import com.ptut.expense.ui.SlipPlaceholder
import com.ptut.expense.ui.sky.CategoryChipRow
import com.ptut.expense.ui.sky.SkyButton
import com.ptut.expense.ui.sky.SkyButtonKind
import com.ptut.expense.ui.sky.SkyChip
import com.ptut.expense.ui.sky.SkyConfidenceBadge
import com.ptut.expense.ui.sky.SkyEditableKeyValueRow
import com.ptut.expense.ui.sky.SkyEmptyState
import com.ptut.expense.ui.sky.SkyHairline
import com.ptut.expense.ui.sky.SkyKeyValueRow
import com.ptut.expense.ui.sky.SkyNoticeCard
import com.ptut.expense.ui.sky.SkyRateRow
import com.ptut.expense.ui.sky.SkySubChipBox
import com.ptut.expense.ui.sky.SkySwitchRow
import com.ptut.expense.ui.sky.SkyTextAction
import com.ptut.expense.ui.sky.SkyTopBar

/**
 * Confirm in Sky, "Check slip" (p13): the slip beside the amount read off it and a confidence
 * badge, three rows, the category chips, then NOT MINE beside CONFIRM.
 *
 * The number keyboard opens when the amount did not read or the amount is tapped (#147 R3, #204),
 * so an unread slip can still be saved. Kept beyond the artboard (#161): the rule note before the rule exists (FR-13,
 * K13), the close X because this is a form, and no account number field. The slip is the real
 * picture under p13's "K PLUS · 14 Aug" caption, and a tap opens it full screen (#118).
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
) {
    val text = LocalCopy.current.slips
    val common = LocalCopy.current.common
    var viewing by rememberSaveable { mutableStateOf(false) }
    if (viewing) SlipPictureViewer(id = uiState.slipId, onClose = { viewing = false })
    val focus = LocalFocusManager.current
    // #216: the keyboard goes, so the hint and the chips it points at can both be seen.
    LaunchedEffect(uiState.askForCategory) { if (uiState.askForCategory) focus.clearFocus() }
    val openLink = LocalUriHandler.current
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.tertiaryContainer)
            .navigationBarsPadding()
            // Confirm rides above the keyboard, so typing the amount needs no scroll (#204).
            .imePadding()
            // The iOS decimal pad has no Done key, so a tap anywhere else puts the keyboard away.
            .pointerInput(Unit) { detectTapGestures { focus.clearFocus() } },
    ) {
        SkyTopBar(
            title = text.checkSlip,
            onBack = onClose,
            backIcon = PtutIcon.Close,
            backLabel = text.closeWithoutSaving,
            trailing = {
                if (uiState.left > 1) {
                    Text(
                        text.slipsLeft(uiState.left),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(end = Spacing.s12),
                    )
                }
            },
        )
        when (uiState.phase) {
            // 21b: the form keeps its shape while the slip is read, so nothing jumps when it arrives.
            ConfirmSlipPhase.Loading -> {
                Column(
                    modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = Spacing.md),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                ) {
                    ReadingSlip()
                    Column {
                        SkyHairline()
                        listOf(text.paidTo, uiState.whenLabel, text.reference).forEach { label -> UnreadRow(label) }
                    }
                    Text(common.category, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                    CategoryChipRow(chips = uiState.chips, all = uiState.categories, selectedId = uiState.category?.id, onPick = onCategory)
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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            // First, because the answer decides whether the rest of the form is needed at all.
            uiState.debtMatch?.let { match ->
                DebtMatchCard(match, enabled = !uiState.saving, onChoose = onChooseDebt, onPay = onPayDebt, onNotThis = onNotThisDebt)
            }
            uiState.debtPaidNote?.let { SkyNoticeCard(text = it, icon = PtutIcon.CheckCircle.image) }
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                SlipPicture(
                    id = uiState.slipId,
                    shape = PtutRadii.r20,
                    maxSide = Sizes.slipPanelHeight,
                    caption = uiState.pictureCaption,
                    onOpen = { viewing = true },
                    modifier = Modifier.width(Sizes.slipPanelWidth).height(Sizes.slipPanelHeight),
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    Text(
                        text = if (uiState.amountUnread) text.amountNotRead else text.readFromSlip,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(uiState.currencySymbol, style = MaterialTheme.ptutType.sheet, color = MaterialTheme.colorScheme.onSurface)
                        KeyboardAmountField(
                            entry = uiState.entry,
                            onType = onType,
                            label = uiState.amountLabel,
                            openOnStart = uiState.amountUnread,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    SkyConfidenceBadge(label = uiState.confidence)
                }
            }

            // #33: a kyat slip becomes baht at this rate. The link opens a money-transfer rate to copy from.
            if (uiState.asksRate) {
                SkyRateRow(uiState.rateText, uiState.rateUnit, uiState.homeLine, onRate, onTodaysRate = { openLink.openUri(TODAYS_RATE) })
            }

            Column {
                SkyHairline()
                // The shop is named where it is shown: a read name can be put right in place, and
                // noise or a slip with no shop starts empty with what it was read as for a hint.
                SkyEditableKeyValueRow(
                    label = (if (uiState.moneyIn) incomeSlipCopy().moneyInFrom else text.paidTo).marked(SlipField.Counterparty in uiState.lowConfidence, text),
                    value = uiState.shopName,
                    onValueChange = onShopName,
                    placeholder = uiState.merchant.ifBlank { text.shopNameExample },
                )
                SkyKeyValueRow(label = uiState.whenLabel, value = uiState.date)
                SkyKeyValueRow(
                    label = text.reference.marked(SlipField.Reference in uiState.lowConfidence, text),
                    value = uiState.reference.ifBlank { "—" },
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

            Text(common.category, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            CategoryChipRow(
                chips = uiState.chips,
                all = uiState.categories,
                selectedId = uiState.category?.id,
                onPick = onCategory,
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

            // FR-13, before the rule exists: a rule found out about afterwards was never agreed to.
            SkyNoticeCard(
                text = uiState.ruleNote,
                icon = if (uiState.shopRead) PtutIcon.AutoAwesome.image else PtutIcon.Info.image,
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
                    .padding(horizontal = Spacing.md)
                    .padding(top = Spacing.xs)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        ConfirmButtons(uiState, onSave = onSave, onNotMine = onNotMine)
    }
}

/** #72: the slip's place and a moving bar while it is read; Confirm below waits. */
@Composable
private fun ReadingSlip(modifier: Modifier = Modifier) {
    val text = LocalCopy.current.slips
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        SlipPlaceholder(
            shape = PtutRadii.r20,
            modifier = Modifier.width(Sizes.slipPanelWidth).height(Sizes.slipPanelHeight),
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Text(
                text = text.readingSlip,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
            LinearProgressIndicator(
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth().padding(top = Spacing.xs),
            )
        }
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
        Text(label, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Box(Modifier.fillMaxWidth(UNREAD_VALUE_WIDTH).height(Spacing.s12).clip(PtutRadii.r12).background(MaterialTheme.colorScheme.surface))
    }
}

private const val UNREAD_VALUE_WIDTH = 0.5f

@Composable
private fun ConfirmButtons(uiState: ConfirmSlipUiState, onSave: () -> Unit, onNotMine: () -> Unit) {
    val text = LocalCopy.current.slips
    Row(
        modifier = Modifier.fillMaxWidth().padding(Spacing.md),
        horizontalArrangement = Arrangement.spacedBy(Spacing.s12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SkyButton(
            label = text.notMine,
            onClick = onNotMine,
            kind = SkyButtonKind.Outline,
            // 21b: a slip that is not mine can go before it is read.
            enabled = !uiState.saving,
            modifier = Modifier.weight(1f),
        )
        // Live without a category, so the press can say what is missing (FR-11).
        SkyButton(
            label = text.confirm,
            onClick = onSave,
            enabled = uiState.canSave,
            modifier = Modifier.weight(1.6f),
        )
    }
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
            .clip(PtutRadii.r20)
            .background(MaterialTheme.colorScheme.surface)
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
        if (match.choices.size > 1) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                match.choices.forEachIndexed { index, choice ->
                    SkyChip(label = choice, selected = index == match.chosen, onClick = { onChoose(index) })
                }
            }
        }
        // Both answers outlined: Confirm at the bottom stays the screen's one ink button (UX pass, Nov 2026).
        SkyButton(
            text.debtOnly,
            onClick = { onPay(false) },
            kind = SkyButtonKind.Outline,
            enabled = enabled,
            modifier = Modifier.fillMaxWidth().padding(top = Spacing.xxs),
        )
        SkyButton(text.debtKeep, onClick = { onPay(true) }, kind = SkyButtonKind.Outline, enabled = enabled, modifier = Modifier.fillMaxWidth())
        SkyTextAction(text.debtNotThis, onClick = onNotThis, enabled = enabled, modifier = Modifier.align(Alignment.CenterHorizontally))
    }
}

/** A field the parser had to judge says so, so it is checked against the picture first. */
private fun String.marked(unsure: Boolean, text: SlipsCopy): String = if (unsure) text.checkIt(this) else this

/** TrueMoney Myanmar's transfer page shows the day's baht-to-kyat rate; there is no feed to fetch it from. */
private const val TODAYS_RATE = "https://truemoney.com.mm/en/services/irmoney-service/"
