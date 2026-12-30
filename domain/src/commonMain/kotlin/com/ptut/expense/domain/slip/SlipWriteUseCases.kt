package com.ptut.expense.domain.slip

import com.ptut.expense.domain.Direction
import com.ptut.expense.domain.ForeignAmount
import com.ptut.expense.domain.QueuedSlip
import com.ptut.expense.domain.ReviewReason
import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.runSuspendCatching
import com.ptut.expense.domain.shared.PaymentDraft
import com.ptut.expense.domain.shared.PaymentMethod
import com.ptut.expense.domain.shared.SlipDebt
import com.ptut.expense.domain.shared.SlipPaid
import com.ptut.expense.domain.shared.SlipPayments
import com.ptut.expense.importer.SlipImporter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.time.Clock
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/** What Check slip hands over: the slip, the reader's choices, and the amount already read into numbers. */
data class SlipConfirmation(
    val slip: QueuedSlip,
    val categoryId: String,
    val subCategoryId: String?,
    /** The home amount the ledger counts. */
    val amount: Satang,
    /** #33: a foreign slip's original amount and the rate typed for it; null for a home slip. */
    val foreign: ForeignAmount?,
    /** The shop name as the reader left it. */
    val typedShop: String,
    /** True when the slip read a shop, which then stays the rule's key whatever name is typed over it. */
    val shopRead: Boolean,
    val planned: Boolean,
    /** Saving when the chosen category is a saving one, so the row and its rule never count as spending. */
    val direction: Direction = slip.direction,
)

/**
 * FR-7: a slip becomes a row, its shop a rule, and it leaves the queue. A read shop stays the rule's key so its next
 * slip matches, a typed name is what rows show (or the shop when none was read), and only spending can be planned (#22).
 */
@OptIn(ExperimentalUuidApi::class)
class ConfirmSlipUseCase(
    private val importer: SlipImporter,
    private val clock: Clock = Clock.System,
    private val newId: () -> String = { Uuid.random().toString() },
) {
    /** The slip as filed, or the failure that kept it in the queue. */
    suspend operator fun invoke(confirmation: SlipConfirmation): Result<ConfirmedSlip> = runSuspendCatching {
        val slip = confirmation.slip
        val typed = confirmation.typedShop.trim()
        val foreign = confirmation.foreign
        val confirmed = ConfirmedSlip(
            transactionId = newId(),
            ruleId = newId(),
            queuedSlipId = slip.id,
            counterparty = if (confirmation.shopRead) slip.merchant else typed.ifEmpty { null },
            categoryId = confirmation.categoryId,
            subCategoryId = confirmation.subCategoryId,
            amount = confirmation.amount,
            occurredAtEpochMillis = slip.occurredAtEpochMillis,
            reference = slip.note.takeIf { it.isNotBlank() && !confirmation.isSaidToBeSecond() },
            confirmedAtEpochMillis = clock.now().toEpochMilliseconds(),
            // What the parser read, not what the reader typed over it, at the typed rate for a foreign slip.
            // FR-7 kept this null when the figure did not read, and null is what screen 11c wants too.
            readAmount = if (foreign == null) slip.amount else slip.amount?.let { ForeignAmount(slip.currency, it.toMinorUnits(), foreign.rate).inHome },
            folder = slip.sourceFolder,
            displayName = typed.takeIf { confirmation.shopRead && it.isNotEmpty() && it != slip.merchant },
            direction = confirmation.direction,
            planned = confirmation.planned && confirmation.direction == Direction.Expense,
            foreign = foreign,
        )
        importer.confirmUndoable(confirmed)
        confirmed
    }

    /**
     * Another bank's slip that matches a saved row in full. Check slip said so, and Confirm says it is a second payment.
     * The ledger takes a reference once for one amount and time, so this row goes without.
     */
    private suspend fun SlipConfirmation.isSaidToBeSecond(): Boolean =
        slip.reason == ReviewReason.NewKind && importer.isPaymentSaved(slip.note, amount, slip.occurredAtEpochMillis)
}

/**
 * Undo on a saved toast, for one slip or a whole batch: the rows go and the slips are back in To check.
 * [scope] outlives the screen, since the toast does.
 */
class UndoConfirmSlipUseCase(private val importer: SlipImporter, private val scope: CoroutineScope) {
    /** Newest first: each confirm replaced the rule the one before it made. Every slip is tried before a failure is thrown. */
    suspend operator fun invoke(slipIds: List<String>) {
        slipIds.asReversed().map { runSuspendCatching { importer.undoConfirm(it) } }.forEach { it.getOrThrow() }
    }

    /** The Undo has left the screen, so the pictures can go. */
    fun settle(slipIds: List<String>) {
        scope.launch { slipIds.forEach { importer.settleConfirm(it) } }
    }
}

/**
 * "A slip closes the debt": the debt is recorded as paid by bank transfer at the slip's own time, or the slip is
 * matched to the payment already recorded. Gives that payment's id; null in a build with no shared groups.
 */
class PaySlipDebtUseCase(private val importer: SlipImporter, private val payments: SlipPayments?) {
    /** A slip not kept leaves To check with its picture held, so [UndoConfirmSlipUseCase] takes all of it back. */
    suspend operator fun invoke(slip: QueuedSlip, debt: SlipDebt, keepInSpending: Boolean): Result<String?> = runSuspendCatching {
        val payments = payments ?: return@runSuspendCatching null
        if (keepInSpending) return@runSuspendCatching payments.settle(slip, debt, keepInQueue = true).paymentId
        var paymentId: String? = null
        importer.leaveUndoable(slip.id) { payments.settle(slip, debt, keepInQueue = false).also { paymentId = it.paymentId }.undo }
        paymentId
    }

    private suspend fun SlipPayments.settle(slip: QueuedSlip, debt: SlipDebt, keepInQueue: Boolean): SlipPaid {
        val recorded = debt.recorded.takeUnless { debt.open }
        if (recorded != null) return match(slip.id, recorded, keepInQueue)
        val draft = PaymentDraft(debt.groupId, debt.fromMemberId, debt.toMemberId, debt.amount, PaymentMethod.BankTransfer, slip.occurredAtEpochMillis)
        return pay(slip.id, draft, keepInQueue)
    }
}

/** Undo of [PaySlipDebtUseCase] for a slip that was kept: a payment it made goes, and one it was matched to stays. */
class UndoSlipDebtUseCase(private val payments: SlipPayments?) {
    suspend operator fun invoke(paymentId: String) {
        payments?.undo(paymentId)
    }
}
