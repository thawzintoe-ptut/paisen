package com.ptut.expense.domain.shared

import com.ptut.expense.domain.slip.ConfirmUndo
import com.ptut.expense.importer.InMemoryImportStore
import kotlinx.coroutines.flow.MutableStateFlow

/** [SlipPayments] in memory. With a [store], a slip that is not kept leaves its queue and Undo puts it back. */
class FakeSlipPayments(
    links: List<SlipPayment>? = emptyList(),
    private val store: InMemoryImportStore? = null,
) : SlipPayments {
    override val links = MutableStateFlow(links)

    val paid = mutableListOf<PaymentDraft>()
    val matched = mutableListOf<SharedPayment>()
    val undone = mutableListOf<String>()

    /** Thrown by every write while it is set. */
    var failure: Exception? = null

    override suspend fun pay(slipId: String, draft: PaymentDraft, keepInQueue: Boolean): SlipPaid {
        failure?.let { throw it }
        paid += draft
        return leave(slipId, "payment-${paid.size}", keepInQueue)
    }

    override suspend fun match(slipId: String, payment: SharedPayment, keepInQueue: Boolean): SlipPaid {
        failure?.let { throw it }
        matched += payment
        return leave(slipId, payment.id, keepInQueue)
    }

    override suspend fun undo(paymentId: String) {
        undone += paymentId
    }

    private fun leave(slipId: String, paymentId: String, keepInQueue: Boolean): SlipPaid {
        val slip = store?.queued?.firstOrNull { it.id == slipId }
        if (!keepInQueue) store?.queued?.remove(slip)
        return SlipPaid(
            paymentId,
            ConfirmUndo {
                undo(paymentId)
                if (!keepInQueue && slip != null) store?.queued?.add(slip)
            },
        )
    }
}
