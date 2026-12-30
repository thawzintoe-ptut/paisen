package com.ptut.expense.shared

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.ptut.expense.design.PtutRadii
import com.ptut.expense.design.Spacing
import com.ptut.expense.domain.usage.UsageAsk
import com.ptut.expense.locale.LocalCopy
import com.ptut.expense.locale.SharedSettleCopy
import com.ptut.expense.platform.share.encodePngOffMain
import com.ptut.expense.ui.sky.SkyBottomSheet
import com.ptut.expense.ui.sky.SkyButton
import com.ptut.expense.ui.sky.SkyButtonKind
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.seconds

/** What a screen needs to ask for money. A screen that holds none of these offers no ask. */
data class PayAskActions(
    val asking: PayAskUiState? = null,
    val onAsk: (fromId: String) -> Unit = {},
    val onPromptPay: (String) -> Boolean = { false },
    val onSent: (UsageAsk) -> Unit = {},
    val onClose: () -> Unit = {},
)

/** [SharedSettleCopy.askToPay] for a button, which has one line: a long name is cut, never what the button does. */
internal fun SharedSettleCopy.askToPayLabel(name: String): String = askToPay(name.shortened())

private fun String.shortened(): String {
    if (length <= LONGEST_NAME) return this
    var end = LONGEST_NAME - 1
    // A sign goes with the letter it sits on, and a stacked Burmese letter with the one above it.
    while (end > 0 && (this[end].joinsTheOneBefore() || this[end - 1] == BURMESE_STACKER)) end--
    return take(end).trimEnd() + "…"
}

private fun Char.joinsTheOneBefore(): Boolean =
    category == CharCategory.NON_SPACING_MARK || category == CharCategory.COMBINING_SPACING_MARK || isLowSurrogate()

private const val LONGEST_NAME = 14
private const val BURMESE_STACKER = '\u1039'

/** How long a share sheet may take to cover the button that opened it. */
internal val SHARE_COVERS = 1.seconds

/** Runs one send at a time, so a double tap opens one share sheet. */
@Composable
private fun rememberSendOnce(): (suspend () -> Unit) -> Unit {
    val scope = rememberCoroutineScope()
    var sending by remember { mutableStateOf(false) }
    return { send ->
        if (!sending) {
            sending = true
            scope.launch {
                try {
                    send()
                    delay(SHARE_COVERS)
                } finally {
                    sending = false
                }
            }
        }
    }
}

/** "Ask Aye to pay", under a debt that is owed to me, and when I last did. */
@Composable
internal fun AskToPayButton(card: PaymentCardUiModel, ask: PayAskActions?, modifier: Modifier = Modifier) {
    if (ask == null || card.ask == null) return
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        SkyButton(LocalCopy.current.shared.settle.askToPayLabel(card.fromName), onClick = { ask.onAsk(card.fromId) }, kind = SkyButtonKind.Second, modifier = Modifier.fillMaxWidth())
        card.asked?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.padding(top = Spacing.xs))
        }
    }
}

/** The open ask, read from [cards] each time, so a saved ID turns the ID sheet into the card. */
@Composable
internal fun PayAskSheet(
    cards: List<PaymentCardUiModel>,
    ask: PayAskActions?,
    banks: BankApps = rememberBankApps(),
    shareText: (String) -> Unit = rememberShareText(),
) {
    val open = ask?.asking ?: return
    val debt = cards.firstOrNull { it.fromId == open.fromId && it.ask != null } ?: return
    var inWords by rememberSaveable(open.fromId) { mutableStateOf(false) }
    when (val sends = debt.ask) {
        is PayAsk.Card -> SkyBottomSheet(onDismissRequest = ask.onClose) {
            CardAsk(if (open.linkEnded) sends.card.copy(inviteLink = null) else sends.card, open, banks, ask.onSent)
        }

        is PayAsk.Text -> SkyBottomSheet(onDismissRequest = ask.onClose) { TextAsk(debt.fromName, sends.message, open, shareText, ask.onSent) }

        is PayAsk.NeedsPromptPay -> if (inWords) {
            SkyBottomSheet(onDismissRequest = ask.onClose) { TextAsk(debt.fromName, sends.message, open, shareText, ask.onSent) }
        } else {
            PromptPaySheet(current = null, onSave = ask.onPromptPay, onDismiss = ask.onClose, onMessageInstead = { inWords = true }, notSaved = open.idNotSaved)
        }

        null -> Unit
    }
}

/** The card as it will arrive, then the share sheet. What is drawn here is the picture that is sent. */
@Composable
private fun ColumnScope.CardAsk(card: PayMeCard, open: PayAskUiState, banks: BankApps, onSent: (UsageAsk) -> Unit) {
    val text = LocalCopy.current.shared.settle
    val layer = rememberGraphicsLayer()
    val sendOnce = rememberSendOnce()
    // Scrolls on a short phone or with large text, so Send and what the card gives away stay on screen.
    Column(Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState())) {
        PayMeCardPicture(
            card,
            modifier = Modifier
                .padding(top = Spacing.sm)
                .align(Alignment.CenterHorizontally)
                .clip(PtutRadii.r22)
                .drawWithContent {
                    layer.record { this@drawWithContent.drawContent() }
                    drawLayer(layer)
                },
        )
    }
    Text(
        if (card.inviteLink != null) text.cardHoldsIdAndLink else text.cardHoldsId,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = Spacing.sm),
    )
    AskStatus(open)
    SkyButton(
        text.sendCard,
        onClick = {
            sendOnce {
                banks.sharePng(layer.toImageBitmap().encodePngOffMain(), card.shareText)
                onSent(UsageAsk.Card)
            }
        },
        enabled = !open.checking,
        modifier = Modifier.fillMaxWidth().padding(top = Spacing.md),
    )
}

@Composable
private fun ColumnScope.TextAsk(fromName: String, message: String, open: PayAskUiState, share: (String) -> Unit, onSent: (UsageAsk) -> Unit) {
    val text = LocalCopy.current.shared.settle
    val sendOnce = rememberSendOnce()
    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
        Text(text.askToPay(fromName), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(top = Spacing.sm))
        Text(message, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(top = Spacing.xs))
    }
    AskStatus(open)
    SkyButton(
        text.sendMessage,
        onClick = {
            sendOnce {
                share(message)
                onSent(UsageAsk.Text)
            }
        },
        enabled = !open.checking,
        modifier = Modifier.fillMaxWidth().padding(top = Spacing.md),
    )
}

@Composable
private fun AskStatus(open: PayAskUiState) = AmountCheckLine(open.checking, open.maybeOld, Modifier.padding(top = Spacing.sm))

/** Whether the amount is being checked with the group, or could not be. Nothing once it is the one everybody sees. */
@Composable
internal fun AmountCheckLine(checking: Boolean, maybeOld: Boolean, modifier: Modifier = Modifier) {
    val text = LocalCopy.current.shared.settle
    val line = when {
        checking -> text.askChecking
        maybeOld -> text.askMaybeOld
        else -> return
    }
    Text(
        line,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}
