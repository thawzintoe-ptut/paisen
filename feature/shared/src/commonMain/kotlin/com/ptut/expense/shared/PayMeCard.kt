package com.ptut.expense.shared

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.ptut.expense.design.PtutTheme
import com.ptut.expense.design.QrPaper
import com.ptut.expense.design.SkySizes
import com.ptut.expense.design.Spacing
import com.ptut.expense.design.ptutType
import com.ptut.expense.domain.format
import com.ptut.expense.domain.shared.Currencies
import com.ptut.expense.domain.shared.PromptPay
import com.ptut.expense.domain.shared.SharedGroup
import com.ptut.expense.domain.shared.Transfer
import com.ptut.expense.domain.shared.moneyFormat
import com.ptut.expense.locale.AppText
import com.ptut.expense.locale.LocalCopy
import com.ptut.expense.locale.SharedSettleCopy
import com.ptut.expense.sync.InviteLinks
import io.github.alexzhirkevich.qrose.rememberQrCodePainter

/** What a "Pay me" card says. Built on the phone and shared as a picture; nothing is uploaded. */
data class PayMeCard(
    val payerName: String,
    val groupName: String,
    val amount: String,
    val maskedId: String,
    /** The PromptPay QR for exactly this amount. It holds my ID in full, as every PromptPay QR does. */
    val qrPayload: String,
    /** What the message beside the picture says, before [inviteLink]. */
    val words: String,
    val inviteLink: String?,
) {
    val shareText: String get() = listOfNotNull(words, inviteLink).joinToString("\n")
}

/** What asking for one debt sends. */
sealed interface PayAsk {
    data class Card(val card: PayMeCard) : PayAsk

    /** A baht debt, but no PromptPay ID is saved that a QR can be made from. [message] asks without one. */
    data class NeedsPromptPay(val message: String) : PayAsk

    /** Words only: PromptPay moves baht, and this group counts in another money (#48). */
    data class Text(val message: String) : PayAsk
}

/** Null when [transfer] is not owed to me. */
fun payAsk(group: SharedGroup, transfer: Transfer): PayAsk? {
    if (!group.isMe(transfer.toMemberId)) return null
    val message = AppText.copy.shared.payment.askMessage(group.name, group.displayName(transfer.fromMemberId), transfer.amount.format(group.moneyFormat()))
    if (group.currency != Currencies.Thb.code) return PayAsk.Text(message)
    return payMeCard(group, transfer)?.let(PayAsk::Card) ?: PayAsk.NeedsPromptPay(message)
}

/**
 * Null unless [transfer] is owed to me and my PromptPay ID is saved: the QR is the card. PromptPay
 * moves baht only, so a group in another money has no card (#48).
 */
fun payMeCard(group: SharedGroup, transfer: Transfer, text: SharedSettleCopy = AppText.copy.shared.settle): PayMeCard? {
    if (!group.isMe(transfer.toMemberId) || group.currency != Currencies.Thb.code) return null
    val myId = group.member(transfer.toMemberId)?.promptPayId ?: return null
    val qr = PromptPay.payload(myId, transfer.amount) ?: return null
    val payer = group.displayName(transfer.fromMemberId)
    val amount = transfer.amount.format(group.moneyFormat())
    // Removing someone changes the link to keep them out, so what they still owe must not bring it to them.
    val removed = group.member(transfer.fromMemberId)?.archived == true
    val link = group.inviteCode?.takeIf { group.inviteActive && !removed }?.let(InviteLinks::link)
    return PayMeCard(
        payerName = payer,
        groupName = group.name,
        amount = amount,
        maskedId = PromptPay.masked(myId),
        qrPayload = qr,
        words = text.payMeText(payer, amount, group.name),
        inviteLink = link,
    )
}

/**
 * The picture that is shared, on white paper: anything darker hides the code from a bank app's camera.
 */
@Composable
fun PayMeCardPicture(card: PayMeCard, modifier: Modifier = Modifier) {
    val text = LocalCopy.current.shared.settle
    val qrDescription = LocalCopy.current.shared.payment.qrDescription
    PtutTheme {
        Column(
            modifier = modifier.width(SkySizes.payMeCard).background(QrPaper).padding(Spacing.md),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(text.payMeFor(card.groupName), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                card.amount,
                style = MaterialTheme.ptutType.pageTitle,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(top = Spacing.xs),
            )
            Text(text.payMeFrom(card.payerName), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Image(
                painter = rememberQrCodePainter(card.qrPayload),
                contentDescription = null,
                modifier = Modifier.padding(top = Spacing.md).size(SkySizes.inviteQr).semantics { contentDescription = qrDescription },
            )
            Text(
                text.payMeScan(card.maskedId),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = Spacing.sm),
            )
        }
    }
}
