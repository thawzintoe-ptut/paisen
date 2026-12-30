package com.ptut.expense.domain.slip

import com.ptut.expense.domain.Direction
import com.ptut.expense.domain.shared.SharedRepository
import com.ptut.expense.domain.shared.SharedSnapshot
import com.ptut.expense.domain.shared.SlipPayments
import com.ptut.expense.domain.shared.debtsPaidBy
import com.ptut.expense.domain.shared.stands
import com.ptut.expense.importer.GroupSlips
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first

/**
 * [GroupSlips] over the groups on this phone. [enabled] is the switch for a slip I paid, [paidBack] for one a friend
 * paid me, and [parts] for either when it pays only part of a debt.
 */
class SharedGroupSlips(
    private val enabled: Boolean,
    private val paidBack: Boolean,
    private val shared: SharedRepository?,
    private val payments: SlipPayments?,
    private val parts: Boolean = false,
) : GroupSlips {

    override suspend fun isPaid(hash: String, reference: String?): Boolean {
        val payments = payments?.takeIf { enabled || paidBack } ?: return false
        val own = payments.links.filterNotNull().first().filter { it.slipHash == hash || (reference != null && it.reference == reference) }
        if (own.isEmpty()) return false
        val groups = groups() ?: return false
        return own.any(groups::stands)
    }

    override suspend fun asksAbout(read: SlipRead.Complete, direction: Direction): Boolean {
        val payments = payments?.takeIf { if (direction == Direction.Income) paidBack else enabled } ?: return false
        val groups = groups() ?: return false
        return groups
            .debtsPaidBy(
                amount = read.amount,
                payee = read.counterparty,
                currency = read.currency,
                links = payments.links.filterNotNull().first(),
                slipAtEpochMillis = read.occurredAtEpochMillis,
                direction = direction,
                parts = parts,
            )
            .any { it.nameKnown }
    }

    private suspend fun groups(): SharedSnapshot? = shared?.snapshot?.first { it.read }
}
