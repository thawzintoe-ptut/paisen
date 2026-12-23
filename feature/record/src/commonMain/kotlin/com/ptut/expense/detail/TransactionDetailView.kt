package com.ptut.expense.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.ptut.expense.design.PtutIcon
import com.ptut.expense.design.PtutRadii
import com.ptut.expense.design.SkySizes
import com.ptut.expense.design.SlipDropArt
import com.ptut.expense.design.Spacing
import com.ptut.expense.design.categoryTint
import com.ptut.expense.design.ptut
import com.ptut.expense.design.ptutIcon
import com.ptut.expense.design.ptutMotion
import com.ptut.expense.design.ptutType
import com.ptut.expense.design.tappable
import com.ptut.expense.locale.Copy
import com.ptut.expense.locale.LocalCopy
import com.ptut.expense.locale.currencyCopy
import com.ptut.expense.locale.noteCopy
import com.ptut.expense.ui.MetaField
import com.ptut.expense.ui.rememberScreenReader
import com.ptut.expense.ui.sky.SkyBarIconAction
import com.ptut.expense.ui.sky.SkyBottomSheet
import com.ptut.expense.ui.sky.SkyButton
import com.ptut.expense.ui.sky.SkyButtonKind
import com.ptut.expense.ui.sky.SkyCheckbox
import com.ptut.expense.ui.sky.SkyEmptyState
import com.ptut.expense.ui.sky.SkyHairline
import com.ptut.expense.ui.sky.SkyKeyValueRow
import com.ptut.expense.ui.sky.SkyLoadingRows
import com.ptut.expense.ui.sky.SkyNoticeCard
import com.ptut.expense.ui.sky.SkyRollingAmount
import com.ptut.expense.ui.sky.SkySharedKey
import com.ptut.expense.ui.sky.SkySwitchRow
import com.ptut.expense.ui.sky.SkyTopBar
import com.ptut.expense.ui.sky.skyShared

/**
 * The record in Sky (p16): the category in its circle, the shop and the signed amount, four rows,
 * the "Why" card, then DELETE beside EDIT. Delete asks on a sheet (p17, #147 R9), on both platforms.
 *
 * Kept beyond the artboard (#146): the notices that say the slip image is gone, which totals move and that
 * the shop rule stays (K16), the shop-rule screen behind the Why card (K15), the undo toast and the
 * pop after a delete, the Missing state and one spoken amount.
 */
@Composable
fun TransactionDetailView(
    uiState: TransactionDetailUiState,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onAskToDelete: () -> Unit,
    onKeepIt: () -> Unit,
    onConfirmDelete: () -> Unit,
    onOpenShopRule: ((String) -> Unit)?,
    modifier: Modifier = Modifier,
    /** #186: share into the picked group, open the group it is shared in, and the delete box. */
    onShare: (groupId: String) -> Unit = {},
    onOpenSharedGroup: (groupId: String) -> Unit = {},
    onSetAlsoRemove: (Boolean) -> Unit = {},
    onSetPlanned: (Boolean) -> Unit = {},
    /** The record's id, so the opened row's circle and amount grow into this card's. */
    sharedId: String? = null,
) {
    val text = LocalCopy.current.record
    Box(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.tertiaryContainer)) {
        when (uiState) {
            TransactionDetailUiState.Loading -> Column {
                SkyTopBar(title = "", onBack = onBack)
                SkyLoadingRows(loading = true, rows = RECORD_LOADING_ROWS, modifier = Modifier.padding(top = Spacing.md))
            }

            TransactionDetailUiState.Missing -> Column {
                SkyTopBar(title = "", onBack = onBack)
                SkyEmptyState(
                    headline = text.gone,
                    body = text.goneBody,
                    status = text.goneStatus,
                    statusIcon = PtutIcon.Check.image,
                    modifier = Modifier.padding(horizontal = Spacing.md).padding(top = Spacing.md),
                )
            }

            is TransactionDetailUiState.Loaded -> {
                var picking by rememberSaveable { mutableStateOf(false) }
                Record(uiState, onBack, onEdit, onAskToDelete, onOpenShopRule, onShare = { picking = true }, onOpenSharedGroup = onOpenSharedGroup, onSetPlanned = onSetPlanned, sharedId = sharedId)
                if (uiState.confirmingDelete) {
                    DeleteSheet(state = uiState, onKeepIt = onKeepIt, onConfirmDelete = onConfirmDelete, onSetAlsoRemove = onSetAlsoRemove)
                }
                if (picking) {
                    ShareGroupSheet(
                        groups = uiState.shareGroups,
                        onPick = {
                            picking = false
                            onShare(it)
                        },
                        onDismiss = { picking = false },
                    )
                }
            }
        }
    }
}

private const val RECORD_LOADING_ROWS = 4

@Composable
private fun Record(
    state: TransactionDetailUiState.Loaded,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onOpenShopRule: ((String) -> Unit)?,
    onShare: () -> Unit,
    onOpenSharedGroup: (String) -> Unit,
    onSetPlanned: (Boolean) -> Unit = {},
    sharedId: String? = null,
) {
    val copy = LocalCopy.current
    val text = copy.record
    Column(modifier = Modifier.fillMaxSize().navigationBarsPadding()) {
        SkyTopBar(
            title = if (state.isIncome) copy.common.income else text.purchase,
            onBack = onBack,
            trailing = { SkyBarIconAction(icon = PtutIcon.Edit, label = copy.common.edit, onClick = onEdit) },
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.md),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val tint = categoryTint(state.categoryColor)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .padding(top = Spacing.md)
                    .skyShared(sharedId?.let { SkySharedKey(it, SkySharedKey.Part.Circle) })
                    .size(DETAIL_CIRCLE)
                    .clip(CircleShape)
                    .background(tint.fill),
            ) {
                Icon(ptutIcon(state.categoryIcon), contentDescription = null, tint = tint.on, modifier = Modifier.size(SkySizes.barGlyph))
            }
            Text(
                text = state.merchant,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                // #71: a long name takes two lines at most, so the amount below keeps its place.
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = Spacing.s12),
            )
            SignedAmount(state)

            Column(modifier = Modifier.fillMaxWidth().padding(top = Spacing.md)) {
                SkyHairline()
                state.rows.forEach { row -> SkyKeyValueRow(label = row.field.skyLabel(copy), value = row.value) }
                if (state.offersPlanned) {
                    val words = noteCopy()
                    SkySwitchRow(label = words.planned, hint = words.plannedHint, checked = state.planned, onCheckedChange = onSetPlanned)
                }
            }

            // #186 (D5): a purchase already in History goes to a group from here, once.
            val sharedIn = state.sharedGroupId
            when {
                sharedIn != null -> ShareRow(label = text.sharedIn(state.sharedGroupName.orEmpty()), onClick = { onOpenSharedGroup(sharedIn) })
                state.canShare -> ShareRow(label = text.shareThisCost, onClick = onShare)
            }

            // The Why card (p16), and the only way to the shop-rule screen (#146, K15). Text alone without it (#116).
            state.shopRule?.let { rule ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = Spacing.md)
                        .clip(PtutRadii.r16)
                        .then(onOpenShopRule?.let { open -> Modifier.tappable(PtutRadii.r16, Role.Button) { open(rule.shop) } } ?: Modifier),
                ) {
                    SkyNoticeCard(
                        title = text.whyFiled(rule.filesUnder),
                        text = rule.why,
                        icon = PtutIcon.AutoAwesome.image,
                    )
                }
            }

            // What a delete does, said before the button rather than after (K16).
            SkyNoticeCard(
                text = state.consequence,
                icon = PtutIcon.Info.image,
                modifier = Modifier.padding(top = Spacing.s12),
            )
            // Beside the other notice, on pale sky (K16): a delete never undoes the shop's sorting.
            SkyNoticeCard(
                text = state.ruleFooter,
                icon = PtutIcon.AutoAwesome.image,
                modifier = Modifier.padding(top = Spacing.s12, bottom = Spacing.md),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(Spacing.md),
            horizontalArrangement = Arrangement.spacedBy(Spacing.s12),
        ) {
            SkyButton(label = copy.common.delete, onClick = onDelete, kind = SkyButtonKind.DangerOutline, modifier = Modifier.weight(1f))
            SkyButton(label = copy.common.edit, onClick = onEdit, modifier = Modifier.weight(1.6f))
        }
    }
}

/** "฿642.50": the symbol smaller, the satang in grey only when there are some, ruby or green by direction. */
@Composable
private fun SignedAmount(state: TransactionDetailUiState.Loaded) {
    SkyRollingAmount(
        symbol = state.amount.symbol,
        whole = state.amount.whole,
        fraction = state.amount.fraction,
        color = if (state.isIncome) MaterialTheme.ptut.ok else MaterialTheme.ptut.signatureInk,
        fractionColor = MaterialTheme.colorScheme.onSurfaceVariant,
        // The record slides in with its circle growing from the row; a counting figure on top read as a glitch.
        rollIn = false,
        // #71: measured at its own width, so the figure never shrinks or breaks onto a second line.
        modifier = Modifier
            .padding(top = Spacing.xs)
            .wrapContentWidth(unbounded = true)
            .clearAndSetSemantics { contentDescription = state.spoken },
    )
}

/**
 * p17: the illustration slot, the question, the money and the totals it moves, then KEEP IT beside
 * a filled DELETE. Dismissing the sheet is keeping the row.
 */
@Composable
private fun DeleteSheet(
    state: TransactionDetailUiState.Loaded,
    onKeepIt: () -> Unit,
    onConfirmDelete: () -> Unit,
    onSetAlsoRemove: (Boolean) -> Unit,
) {
    val copy = LocalCopy.current
    val text = copy.record
    SkyBottomSheet(onDismissRequest = onKeepIt) { sheet ->
        Box(
            Modifier
                .padding(top = Spacing.md)
                .fillMaxWidth()
                .aspectRatio(SkySizes.deleteIllustrationRatio)
                .clip(PtutRadii.r22)
                // p17 draws this slot paler than the empty state's: infoBg's #EEF7FD exactly.
                .background(MaterialTheme.ptut.infoBg),
        ) { SlipDropArt() }
        Text(
            text = if (state.isIncome) text.deleteIncome else text.deletePurchase,
            style = MaterialTheme.ptutType.sheetTitle,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(top = Spacing.md),
        )
        Text(
            text = "${state.deleteMoves} ${text.undoUntilNext}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = Spacing.xs),
        )
        // #186 (D9): ticked, the group's copy goes too; unticked, the group keeps it.
        state.sharedGroupName?.let { group ->
            // The whole row is the target, as in Photo folders, so the label is read once.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = Spacing.sm)
                    .semantics(mergeDescendants = true) {}
                    .semantics { toggleableState = ToggleableState(state.alsoRemoveFromGroup) }
                    .tappable(PtutRadii.r12, Role.Checkbox, onClick = { onSetAlsoRemove(!state.alsoRemoveFromGroup) }),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SkyCheckbox(checked = state.alsoRemoveFromGroup, onCheckedChange = null)
                Text(
                    text.alsoRemoveFrom(group),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(start = Spacing.xs),
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = Spacing.md),
            horizontalArrangement = Arrangement.spacedBy(Spacing.s12),
        ) {
            SkyButton(label = copy.common.keepIt, onClick = { sheet.close(onKeepIt) }, kind = SkyButtonKind.Outline, modifier = Modifier.weight(1f))
            SkyButton(label = copy.common.delete, onClick = { sheet.close(onConfirmDelete) }, kind = SkyButtonKind.Danger, modifier = Modifier.weight(1f))
        }
    }
}

/** #186: "Share this cost", or "Shared in Hanoi & Saigon >" once it is. */
@Composable
private fun ShareRow(label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = Spacing.md)
            .clip(PtutRadii.r16)
            .background(MaterialTheme.colorScheme.surface)
            .tappable(PtutRadii.r16, Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) {}
            .heightIn(min = SkySizes.transactionRow)
            .padding(horizontal = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.s12),
    ) {
        Icon(PtutIcon.Group.image, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(SkySizes.cardGlyph))
        Text(label, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
        Icon(PtutIcon.ChevronRight.image, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(SkySizes.cardGlyph))
    }
}

/** #186: which group the purchase goes to. Add expense then opens with it filled in and locked. */
@Composable
private fun ShareGroupSheet(groups: List<ShareGroupUiModel>, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val text = LocalCopy.current.record
    SkyBottomSheet(onDismissRequest = onDismiss) { sheet ->
        Text(text.shareThisCost, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(top = Spacing.sm))
        if (groups.isEmpty()) {
            Text(
                text.shareNoGroups,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = Spacing.xs),
            )
        }
        groups.forEach { group ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = Spacing.xs)
                    .tappable(PtutRadii.r12, Role.Button) { sheet.close { onPick(group.id) } }
                    .semantics(mergeDescendants = true) {}
                    .heightIn(min = SkySizes.transactionRow),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(group.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Text(group.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** A meta row's name as p16 and p18 write it. */
internal fun MetaField.skyLabel(copy: Copy): String = when (this) {
    MetaField.Merchant -> copy.record.shopLabel
    MetaField.Category -> copy.common.category
    MetaField.Paid -> currencyCopy().paidLabel
    MetaField.Note -> copy.common.note
    MetaField.Date -> copy.record.whenLabel
    MetaField.Source -> copy.record.fromLabel
    MetaField.Reference -> copy.record.referenceLabel
}

private val DETAIL_CIRCLE = SkySizes.rowCircle * 1.4f
