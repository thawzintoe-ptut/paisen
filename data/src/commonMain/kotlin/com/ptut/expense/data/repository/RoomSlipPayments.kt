package com.ptut.expense.data.repository

import com.ptut.expense.data.local.WriteTransaction
import com.ptut.expense.data.local.dao.SlipPaymentDao
import com.ptut.expense.data.local.entity.QueuedSlipEntity
import com.ptut.expense.data.local.entity.SlipPaymentEntity
import com.ptut.expense.data.local.entity.toDomain
import com.ptut.expense.domain.Direction
import com.ptut.expense.domain.shared.PaymentDraft
import com.ptut.expense.domain.shared.SharedPayment
import com.ptut.expense.domain.shared.SharedRepository
import com.ptut.expense.domain.shared.SlipPaid
import com.ptut.expense.domain.shared.SlipPayment
import com.ptut.expense.domain.shared.SlipPayments
import com.ptut.expense.domain.slip.ConfirmUndo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlin.time.Clock

/** [SlipPayments] over Room. [writes] holds the payment, its link and the queue row in one transaction. */
class RoomSlipPayments(
    private val dao: SlipPaymentDao,
    private val shared: SharedRepository,
    private val writes: WriteTransaction,
    scope: CoroutineScope,
    private val clock: Clock = Clock.System,
) : SlipPayments {

    override val links: StateFlow<List<SlipPayment>?> =
        dao.observeAll().map { rows -> rows.map { it.toDomain() } }.stateIn(scope, SharingStarted.Eagerly, null)

    override suspend fun pay(slipId: String, draft: PaymentDraft, keepInQueue: Boolean): SlipPaid = writes.run {
        val slip = queued(slipId)
        link(slip, shared.recordPayment(draft), slip.names(draft.fromMemberId, draft.toMemberId), made = true, keepInQueue)
    }

    override suspend fun match(slipId: String, payment: SharedPayment, keepInQueue: Boolean): SlipPaid = writes.run {
        val slip = queued(slipId)
        link(slip, payment.id, slip.names(payment.fromMemberId, payment.toMemberId), made = false, keepInQueue)
    }

    override suspend fun undo(paymentId: String) = writes.run { takeBack(paymentId) }

    private suspend fun queued(slipId: String): QueuedSlipEntity = checkNotNull(dao.queuedSlip(slipId)) { "The slip has left To check" }

    private suspend fun link(slip: QueuedSlipEntity, paymentId: String, memberId: String, made: Boolean, keepInQueue: Boolean): SlipPaid {
        dao.link(
            SlipPaymentEntity(
                paymentId = paymentId,
                toMemberId = memberId,
                payee = slip.merchant,
                slipId = slip.id,
                slipHash = slip.slipHash,
                reference = slip.note.takeIf { it.isNotBlank() },
                made = made,
                createdAtEpochMillis = clock.now().toEpochMilliseconds(),
            ),
        )
        if (!keepInQueue) dao.removeFromQueue(slip.id)
        val undo = ConfirmUndo {
            writes.run {
                takeBack(paymentId)
                dao.putBackInQueue(slip)
            }
        }
        return SlipPaid(paymentId, undo)
    }

    /** Money in prints who paid, and money out who was paid. */
    private fun QueuedSlipEntity.names(fromMemberId: String, toMemberId: String): String =
        if (direction == Direction.Income.name) fromMemberId else toMemberId

    private suspend fun takeBack(paymentId: String) {
        val link = dao.linkOf(paymentId) ?: return
        if (link.made) shared.removePayment(paymentId)
        dao.unlink(paymentId)
    }
}
