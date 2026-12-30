package com.ptut.expense.domain.shared

import com.ptut.expense.domain.slip.ConfirmUndo
import kotlinx.coroutines.flow.StateFlow

/** A group payment one of this phone's slips made ([made]) or was matched to. Never synced. */
data class SlipPayment(
    val paymentId: String,
    /** The member the slip names: who I paid, or who paid me. */
    val memberId: String,
    /** The name as the slip printed it, so the next slip with that name is known. */
    val payee: String,
    val slipId: String,
    val slipHash: String,
    val reference: String?,
    val made: Boolean,
)

/** A slip that closed a debt. [undo] takes that back and returns the slip to To check. */
class SlipPaid(val paymentId: String, val undo: ConfirmUndo)

/**
 * "A slip closes the debt": which slip made which group payment. On this phone only, and written with the payment
 * itself, so an app that dies halfway never records one twice.
 */
interface SlipPayments {

    /** Null until the table is read. */
    val links: StateFlow<List<SlipPayment>?>

    /** Records [draft] and takes the slip out of To check, unless [keepInQueue]. Fails when the slip is no longer there. */
    suspend fun pay(slipId: String, draft: PaymentDraft, keepInQueue: Boolean): SlipPaid

    /** The slip is a [payment] already in the group, which gets nothing new. */
    suspend fun match(slipId: String, payment: SharedPayment, keepInQueue: Boolean): SlipPaid

    /** The link and its remembered name go, and the payment too when the slip made it. */
    suspend fun undo(paymentId: String)
}
