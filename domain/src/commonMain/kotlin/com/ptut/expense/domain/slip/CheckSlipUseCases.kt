package com.ptut.expense.domain.slip

import com.ptut.expense.domain.Direction
import com.ptut.expense.domain.Home
import com.ptut.expense.domain.HomeTime
import com.ptut.expense.domain.QueuedSlip
import com.ptut.expense.domain.ReviewReason
import com.ptut.expense.domain.Transaction
import com.ptut.expense.domain.dateIn
import com.ptut.expense.domain.ledger.LedgerRepository
import com.ptut.expense.domain.ledger.LedgerSnapshot
import com.ptut.expense.domain.runSuspendCatching
import com.ptut.expense.domain.shared.SharedPayment
import com.ptut.expense.domain.shared.SharedRepository
import com.ptut.expense.domain.shared.SharedSnapshot
import com.ptut.expense.domain.shared.SlipDebt
import com.ptut.expense.domain.shared.SlipPayment
import com.ptut.expense.domain.shared.SlipPayments
import com.ptut.expense.domain.shared.debtsPaidBy
import com.ptut.expense.domain.shared.isLike
import com.ptut.expense.domain.shared.nameToldApart
import com.ptut.expense.domain.shared.stands
import com.ptut.expense.importer.SlipDiscards
import com.ptut.expense.importer.SlipImporter
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** One queued slip as the queue holds it now, without waiting: null before Room has answered, or once it has gone. */
class GetQueuedSlipUseCase(private val ledger: LedgerRepository) {
    operator fun invoke(slipId: String): QueuedSlip? = ledger.queuedSlips.value.firstOrNull { it.id == slipId }
}

/**
 * #217: one queued slip as the queue changes, or null while it is not there, so a slip discarded
 * on another screen says it has gone. A slip whose discard waits on its Undo is still there.
 */
class ObserveSlipInQueueUseCase(private val ledger: LedgerRepository) {
    operator fun invoke(slipId: String): Flow<QueuedSlip?> =
        ledger.queuedSlips.map { queue -> queue.firstOrNull { it.id == slipId } }.distinctUntilChanged()
}

/** Why a slip looks like one already saved. */
enum class SavedCopy { SameReference, SameDay }

/**
 * A saved payment this slip may be a copy of. A short reference can be a biller's own number, and two copies can
 * read a long one a letter apart, so the same amount on the same day counts too.
 */
class FindSavedCopyUseCase(private val importer: SlipImporter, private val ledger: LedgerRepository) {
    suspend operator fun invoke(slip: QueuedSlip): SavedCopy? = runSuspendCatching {
        when {
            slip.note.length >= OWN_REFERENCE && importer.isReferenceSaved(slip.note) -> SavedCopy.SameReference
            ledger.allTransactions.filterIsInstance<LedgerSnapshot.Rows>().first().transactions.any { it.looksLike(slip) } -> SavedCopy.SameDay
            else -> null
        }
    }.getOrNull()

    /** An amount that did not read is null, which no row's is. */
    private fun Transaction.looksLike(slip: QueuedSlip): Boolean =
        amount == slip.amount && (direction == Direction.Income) == (slip.direction == Direction.Income) &&
            occurredAtEpochMillis.dateIn(HomeTime) == slip.occurredAtEpochMillis.dateIn(HomeTime)

    private companion object {
        const val OWN_REFERENCE = 12
    }
}

/**
 * "A slip closes the debt": the group debts a home-money slip could have paid. [enabled] is the switch for a slip I
 * paid, and [paidBack] the one for a slip a friend paid me with. Debts it pays only in part have a switch of their own.
 */
class FindSlipDebtsUseCase(
    private val enabled: Boolean = false,
    private val paidBack: Boolean = false,
    /** The debts this slip could pay, and the same payment already recorded with someone known. */
    private val owed: (QueuedSlip, knownMemberId: String?) -> List<SlipDebt> = { _, _ -> emptyList() },
    /** The payment this very slip made or was matched to. */
    private val paidBy: (QueuedSlip) -> SlipDebt? = { null },
    private val groupsRead: suspend () -> Unit = {},
) {
    /** Over the groups on this phone; none in a build without them. */
    constructor(enabled: Boolean, shared: SharedRepository?, payments: SlipPayments? = null, paidBack: Boolean = false, parts: Boolean = false) : this(
        enabled = enabled,
        paidBack = paidBack,
        owed = { slip, knownMemberId ->
            slip.amount?.let {
                shared?.snapshot?.value?.debtsPaidBy(
                    amount = it,
                    payee = slip.merchant,
                    links = payments.known(),
                    slipAtEpochMillis = slip.occurredAtEpochMillis,
                    direction = slip.direction,
                    knownMemberId = knownMemberId,
                    parts = parts && SlipField.Amount !in slip.lowConfidence,
                )
            }.orEmpty()
        },
        // A slip can hold an older link to a payment a friend has since removed, so the one that stands is taken.
        paidBy = { slip -> payments.known().firstNotNullOfOrNull { shared?.snapshot?.value?.paymentOf(it, slip) } },
        groupsRead = {
            shared?.snapshot?.first { it.read }
            payments?.links?.first { it != null }
        },
    )

    /** None for a slip whose own payment stands: it has its answer. [knownMemberId] is known whatever name it prints. */
    operator fun invoke(slip: QueuedSlip, knownMemberId: String? = null): List<SlipDebt> {
        if (!asksFor(slip) || slip.amount == null || slip.currency != Home.money.code) return emptyList()
        return if (paidBy(slip) == null) owed(slip, knownMemberId) else emptyList()
    }

    /** The payment a slip kept for spending already made, in [SlipDebt.recorded]. */
    fun paid(slip: QueuedSlip): SlipDebt? = if (asksFor(slip)) paidBy(slip) else null

    /** Returns once the groups and the remembered names are read, so a second look can find what the first could not. */
    suspend fun awaitGroups() {
        if (enabled || paidBack) groupsRead()
    }

    private fun asksFor(slip: QueuedSlip): Boolean = if (slip.direction == Direction.Income) paidBack else enabled
}

private fun SlipPayments?.known(): List<SlipPayment> = this?.links?.value.orEmpty()

/** This very slip made it, or another picture of the same payment. Only the bank's own id says so, and a new kind of bank can repeat one. */
private fun SlipPayment.isFrom(slip: QueuedSlip, payment: SharedPayment): Boolean = when {
    slipId == slip.id -> true
    !slip.note.isPaymentId() || reference != slip.note -> false
    else -> slip.reason != ReviewReason.NewKind || payment.isLike(slip.amount, slip.occurredAtEpochMillis)
}

private fun SharedSnapshot.paymentOf(link: SlipPayment, slip: QueuedSlip): SlipDebt? {
    val payment = payments.firstOrNull { it.id == link.paymentId }?.takeIf { stands(link) && link.isFrom(slip, it) } ?: return null
    val group = group(payment.groupId) ?: return null
    val owedToMe = payment.toMemberId == group.meMemberId
    return SlipDebt(
        groupId = group.id,
        groupName = group.name,
        fromMemberId = payment.fromMemberId,
        toMemberId = payment.toMemberId,
        otherName = group.nameToldApart(if (owedToMe) payment.fromMemberId else payment.toMemberId).orEmpty(),
        amount = payment.amount,
        recorded = payment,
        open = false,
        owedToMe = owedToMe,
    )
}

/**
 * #219: Discard and Not mine. The slip leaves the screen at once and the toast offers Undo; the row
 * and its picture go only once that Undo has left the screen.
 */
class DiscardSlipWithUndoUseCase(private val discards: SlipDiscards) {
    suspend operator fun invoke(slipId: String) = discards.discard(slipId)
}
