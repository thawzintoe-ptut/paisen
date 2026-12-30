package com.ptut.expense.review

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.ptut.expense.design.CrewArt
import com.ptut.expense.design.CrewKind
import com.ptut.expense.design.CrewMood
import com.ptut.expense.design.MoneyCrew
import com.ptut.expense.design.PtutIcon
import com.ptut.expense.design.PtutRadii
import com.ptut.expense.design.Sizes
import com.ptut.expense.design.SkySizes
import com.ptut.expense.design.Spacing
import com.ptut.expense.design.glassCard
import com.ptut.expense.design.ptutCrewOn
import com.ptut.expense.design.ptutType
import com.ptut.expense.design.raised
import com.ptut.expense.design.skyGround
import com.ptut.expense.design.tappable
import com.ptut.expense.domain.ReviewReason
import com.ptut.expense.domain.format
import com.ptut.expense.locale.LocalCopy
import com.ptut.expense.locale.SlipsCopy
import com.ptut.expense.locale.currencyCopy
import com.ptut.expense.ui.DisplayAmount
import com.ptut.expense.ui.SlipPicture
import com.ptut.expense.ui.play.PlayRunCard
import com.ptut.expense.ui.sky.SkyAmount
import com.ptut.expense.ui.sky.SkyButton
import com.ptut.expense.ui.sky.SkyButtonKind
import com.ptut.expense.ui.sky.SkyEmptyState
import com.ptut.expense.ui.sky.SkyName
import com.ptut.expense.ui.sky.SkyStatusPill
import com.ptut.expense.ui.sky.SkyStatusPillTone
import com.ptut.expense.ui.sky.SkyTextAction
import com.ptut.expense.ui.sky.SkyTopBar
import com.ptut.expense.ui.sky.largeText
import com.ptut.expense.ui.sky.skyItem

/**
 * The review queue in Sky, "To check" (p12): a headline count, one line that says none of it is
 * counted yet and how long it stays (K11), and one card per slip with Check slip and a discard.
 *
 * Kept beyond the artboard (#146): the filled AMOUNT UNCLEAR pill (K12), the date, time and
 * reference line, and "Nothing needs you" when it is empty. An unread amount says "not counted",
 * never a guessed digit (#147, R1).
 */
@Composable
fun ReviewView(
    state: ReviewUiState,
    onOpenSlip: (String) -> Unit,
    onDiscard: (String) -> Unit,
    onOpenStamps: () -> Unit,
    onTurnStamp: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    /** Files every slip from a shop with a category; the card count says how many. */
    onFileKnown: () -> Unit = {},
) {
    val text = LocalCopy.current.slips
    val list = rememberLazyListState()
    Column(modifier = modifier.fillMaxSize().skyGround()) {
        SkyTopBar(title = text.reviewTitle, onBack = onBack)
        if (state.slips.isEmpty()) {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                SkyEmptyState(
                    headline = text.reviewEmptyHeadline,
                    body = text.reviewEmptyBody,
                    status = text.reviewEmptyStatus(state.filedAutomatically),
                    statusIcon = PtutIcon.Bolt.image,
                    illustration = if (ptutCrewOn) ({ CrewArt(CrewKind.Slip, CrewMood.Cheer) }) else null,
                    modifier = Modifier.padding(horizontal = Spacing.md).padding(top = Spacing.md),
                )
                // V2 C05: a clear tray is what keeps the run, so the run and its stamp show here too.
                state.run?.let { run ->
                    PlayRunCard(
                        strip = run,
                        onOpenStamps = onOpenStamps,
                        onTurnStamp = onTurnStamp,
                        modifier = Modifier.padding(horizontal = Spacing.sm).padding(top = Spacing.md),
                    )
                }
                SkyTextAction(
                    label = text.reviewBackToToday,
                    onClick = onBack,
                    enabled = true,
                    modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = Spacing.sm),
                )
                Box(Modifier.height(SkySizes.pillClearance))
            }
            return@Column
        }

        LazyColumn(state = list, verticalArrangement = Arrangement.spacedBy(Spacing.s12)) {
            item {
                Column(modifier = Modifier.padding(horizontal = Spacing.md).padding(top = Spacing.sm, bottom = Spacing.xs)) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = text.reviewHeadline(state.slips.size),
                            style = MaterialTheme.ptutType.pageTitle,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        // V2 C22: the slips wait in a line, and the one at the front steps forward.
                        if (ptutCrewOn) {
                            MoneyCrew(kind = CrewKind.Slip, mood = CrewMood.Walk, width = SkySizes.crewBeside)
                            MoneyCrew(kind = CrewKind.Slip, mood = CrewMood.Idle, width = SkySizes.crewSmall)
                        }
                    }
                    Text(
                        // NFR-4, with the days the oldest has left (K11).
                        text = "${text.reviewNotCounted} ${state.retentionNote}",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(top = Spacing.xxs),
                    )
                    // Two or more: one slip is quicker checked on its own screen.
                    if (state.knownCount >= 2) {
                        SkyButton(text.fileKnown(state.knownCount), onClick = onFileKnown, modifier = Modifier.fillMaxWidth().padding(top = Spacing.sm))
                    }
                }
            }

            items(state.slips, key = { it.id }) { slip ->
                QueuedSlipCard(
                    slip = slip,
                    onOpen = { onOpenSlip(slip.id) },
                    onDiscard = { onDiscard(slip.id) },
                    modifier = skyItem().padding(horizontal = Spacing.sm),
                )
            }

            item { Box(Modifier.height(SkySizes.pillClearance)) }
        }
    }
}

@Composable
private fun QueuedSlipCard(
    slip: QueuedSlipUi,
    onOpen: () -> Unit,
    onDiscard: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val text = LocalCopy.current.slips
    Column(
        modifier = modifier
            .fillMaxWidth()
            .glassCard()
            .padding(Spacing.sm),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            SlipPicture(
                id = slip.id,
                shape = PtutRadii.r16,
                maxSide = Sizes.slipThumb,
                modifier = Modifier.width(Sizes.slipThumbWidth).height(Sizes.slipThumb),
            )
            Column(modifier = Modifier.weight(1f)) {
                // Filled so it gets noticed before the button under it is pressed (K12).
                val unclear = slip.reason == ReviewReason.AmountUnclear ||
                    (slip.reason == ReviewReason.NewKind && slip.amount == DisplayAmount.NotCounted)
                if (largeText) {
                    // Under each other, or the name is cut to a letter or two.
                    if (unclear) Box(Modifier.padding(bottom = Spacing.xs)) { SkyStatusPill(text.amountUnclearPill, tone = SkyStatusPillTone.Loud) }
                    SkyName(slip.merchant, maxLines = 2)
                    SlipAmount(slip)
                } else if (unclear) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) { SkyStatusPill(text.amountUnclearPill, tone = SkyStatusPillTone.Loud) }
                        SlipAmount(slip, Modifier.padding(start = Spacing.xs))
                    }
                    SkyName(slip.merchant, maxLines = 2, modifier = Modifier.padding(top = Spacing.xs))
                } else {
                    Row {
                        SkyName(slip.merchant, maxLines = 2, modifier = Modifier.weight(1f))
                        SlipAmount(slip, Modifier.padding(start = Spacing.xs))
                    }
                }
                slip.reasonLine(text)?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(
                    text = slip.meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = Spacing.sm),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // White: one per slip, so an ink button repeated down the list would be every slip shouting at once.
            SkyButton(label = text.checkSlip, onClick = onOpen, kind = SkyButtonKind.Second, modifier = Modifier.weight(1f))
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(SkySizes.button)
                    .semantics { contentDescription = text.discardSlip }
                    .tappable(CircleShape, Role.Button, ground = Modifier.raised(), onClick = onDiscard),
            ) {
                Icon(
                    imageVector = PtutIcon.Delete.image,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(SkySizes.barGlyph),
                )
            }
        }
    }
}

/** The amount read, or "not counted" in its place: an unread one is never a zero (FR-7). */
@Composable
private fun SlipAmount(slip: QueuedSlipUi, modifier: Modifier = Modifier) {
    when (val amount = slip.amount) {
        is DisplayAmount.Exact -> SkyAmount(slip.foreignAmount ?: amount.amount.format(), modifier = modifier)
        DisplayAmount.NotCounted -> Text(LocalCopy.current.slips.notCounted, style = MaterialTheme.ptutType.meta, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier)
    }
}

/** p12's reason line, from fields the slip has: there is no bank field, so none is named. The unclear amount's pill has said it. */
private fun QueuedSlipUi.reasonLine(text: SlipsCopy): String? = when (reason) {
    ReviewReason.NewMerchant -> text.reasonNewShop
    ReviewReason.AmountUnclear -> null
    ReviewReason.Unreadable -> text.reasonUnreadable
    ReviewReason.RateNeeded -> currencyCopy().reasonRate
    ReviewReason.GroupPayment -> if (moneyIn) text.reasonPaidBack else text.reasonGroupPayment
    ReviewReason.NewKind -> text.reasonNewKind
}
