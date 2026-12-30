package com.ptut.expense.domain.shared

import com.ptut.expense.domain.BangkokTime
import com.ptut.expense.domain.Direction
import com.ptut.expense.domain.Home
import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.dateIn
import com.ptut.expense.domain.startOfDayEpochMillis
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.plus
import kotlin.math.abs
import kotlin.time.Duration.Companion.days

/** A debt in one group between this phone's member and one other, which a slip may have paid, whole or in part. */
data class SlipDebt(
    val groupId: String,
    val groupName: String,
    val fromMemberId: String,
    val toMemberId: String,
    /** The other person's, whoever pays. */
    val otherName: String,
    /** What the slip paid. */
    val amount: Satang,
    /** The slip names this member, or named them on a slip I said yes to. */
    val nameKnown: Boolean = false,
    /** The same payment, already in the group: within three days, or typed in later than the slip. */
    val recorded: SharedPayment? = null,
    /** False when this entry means "it is [recorded]", not a debt still open. */
    val open: Boolean = true,
    /** The other person pays me, and not I them. */
    val owedToMe: Boolean = false,
    /** What is owed now: more than [amount] when the slip pays a part. */
    val owed: Satang = amount,
) {
    val left: Satang get() = owed - amount

    val isPart: Boolean get() = open && owed > amount
}

/**
 * Every debt of exactly [amount] that I owe, or that is owed to me when [direction] is money in, as Who pays whom shows
 * it, after any payment with a known name already recorded near [slipAtEpochMillis]. The amount decides; the [payee], the
 * other person's name on the slip, only orders the list, since K PLUS prints legal names.
 * [knownMemberId] is known whatever the slip prints: a yes to their debt has just been given.
 * With [parts], a larger debt too: only with someone known, and only if as much is left of what was owed on the slip's day.
 * #48: only groups counting in the slip's [currency], since K29,500 is not ฿29,500. The caller
 * passes the slip's currency; the home is only a stand-in for a call that has none.
 */
fun SharedSnapshot.debtsPaidBy(
    amount: Satang,
    payee: String?,
    currency: String = Home.money.code,
    links: List<SlipPayment> = emptyList(),
    slipAtEpochMillis: Long? = null,
    direction: Direction = Direction.Expense,
    knownMemberId: String? = null,
    parts: Boolean = false,
): List<SlipDebt> {
    val owedToMe = direction == Direction.Income
    val named = knownBy(payee, links)
    val known = { member: Member -> member.id == knownMemberId || named(member) }
    val linked = links.mapTo(mutableSetOf()) { it.paymentId }
    val bySlipDay = slipAtEpochMillis?.takeIf { parts }?.let(::datedBy)
    return groups.filter { it.currency == currency }.flatMap { group ->
        val me = group.meMemberId ?: return@flatMap emptyList()
        fun from(otherId: String) = if (owedToMe) otherId else me
        fun to(otherId: String) = if (owedToMe) me else otherId
        fun same(otherId: String) = slipAtEpochMillis?.let { samePayments(group.id, from(otherId), to(otherId), amount, it) }.orEmpty()
        fun debt(other: Member?, otherId: String) = SlipDebt(
            groupId = group.id,
            groupName = group.name,
            fromMemberId = from(otherId),
            toMemberId = to(otherId),
            otherName = group.nameToldApart(otherId).orEmpty(),
            amount = amount,
            nameKnown = other != null && known(other),
            owedToMe = owedToMe,
        )

        // Typed in days after the transfer. That debt is gone by then, but the same amount owed since, or more, still stands and would be paid twice.
        fun typedInLate(otherId: String) = slipAtEpochMillis?.let { slipAt ->
            paymentsLike(group.id, from(otherId), to(otherId), amount).filter { it.id !in linked && it.occurredAtEpochMillis > slipAt }.minByOrNull { it.occurredAtEpochMillis }
        }

        val open = whoPaysWhom(group.id).transfers
            .filter { (if (owedToMe) it.toMemberId else it.fromMemberId) == me && it.amount >= amount }
            .map { transfer ->
                val otherId = if (owedToMe) transfer.fromMemberId else transfer.toMemberId
                debt(group.member(otherId), otherId).copy(recorded = same(otherId).firstOrNull(), owed = transfer.amount)
            }
            .filter { !it.isPart || (it.nameKnown && bySlipDay != null && leftOf(it, bySlipDay) >= amount.toMinorUnits()) }
            .map { it.copy(recorded = it.recorded ?: typedInLate(it.otherId)) }
        val stillOwing = open.mapTo(mutableSetOf()) { it.otherId }
        val recorded = group.members.filter { it.id != me && known(it) }.mapNotNull { member ->
            val payment = same(member.id).firstOrNull { it.id !in linked } ?: if (member.id in stillOwing) typedInLate(member.id) else null
            payment?.let { debt(member, member.id).copy(recorded = it, open = false) }
        }
        recorded + open
    }.sortedWith(compareBy({ it.open }, { !it.nameKnown }, { it.isPart }))
}

/** The groups by the end of the day [epochMillis] is in, by the day each row is about. [asOf] goes by when it was written. */
private fun SharedSnapshot.datedBy(epochMillis: Long): SharedSnapshot {
    val dayAfter = epochMillis.dateIn(BangkokTime).plus(1, DateTimeUnit.DAY).startOfDayEpochMillis(BangkokTime)
    return copy(
        expenseVersions = currentExpenses().filter { it.occurredAtEpochMillis < dayAfter },
        payments = payments.filter { it.occurredAtEpochMillis < dayAfter },
    )
}

/** Minor units left of what [debt]'s payer owed on [day], less what they paid since: today's debt may be for something newer. */
private fun SharedSnapshot.leftOf(debt: SlipDebt, day: SharedSnapshot): Long {
    fun SharedSnapshot.paid() = paymentsBetween(debt.groupId, debt.fromMemberId, debt.toMemberId).sumOf { it.amount.toMinorUnits() }
    return day.whoPaysWhom(debt.groupId).owed(debt.fromMemberId, debt.toMemberId).toMinorUnits() - (paid() - day.paid())
}

private val SlipDebt.otherId: String get() = if (owedToMe) fromMemberId else toMemberId

/** The same question between the same two people. A new name meanwhile changes nothing, nor does a larger debt. */
fun SlipDebt.isSameAs(other: SlipDebt): Boolean =
    isBetweenTheSame(other) && amount == other.amount && open == other.open && recorded?.id == other.recorded?.id

/** One group and the same two people, whatever became of the debt. */
fun SlipDebt.isBetweenTheSame(other: SlipDebt): Boolean =
    groupId == other.groupId && fromMemberId == other.fromMemberId && toMemberId == other.toMemberId

/** The payment [link] names is in its group and nobody has removed it. */
fun SharedSnapshot.stands(link: SlipPayment): Boolean =
    payments.any { it.id == link.paymentId } && link.paymentId !in removedPaymentIds()

/** A payment between the same two people, of the same amount, within three days of [atEpochMillis]. */
fun SharedSnapshot.samePaymentAs(groupId: String, fromMemberId: String, toMemberId: String, amount: Satang, atEpochMillis: Long): SharedPayment? =
    samePayments(groupId, fromMemberId, toMemberId, amount, atEpochMillis).firstOrNull()

/** Of this amount and within three days of [atEpochMillis]. */
fun SharedPayment.isLike(amount: Satang?, atEpochMillis: Long): Boolean =
    this.amount == amount && abs(occurredAtEpochMillis - atEpochMillis) <= SAME_PAYMENT_WINDOW.inWholeMilliseconds

private fun SharedSnapshot.samePayments(groupId: String, fromMemberId: String, toMemberId: String, amount: Satang, atEpochMillis: Long): List<SharedPayment> =
    paymentsBetween(groupId, fromMemberId, toMemberId)
        .filter { it.isLike(amount, atEpochMillis) }
        .sortedBy { abs(it.occurredAtEpochMillis - atEpochMillis) }

private fun SharedSnapshot.paymentsLike(groupId: String, fromMemberId: String, toMemberId: String, amount: Satang): List<SharedPayment> =
    paymentsBetween(groupId, fromMemberId, toMemberId).filter { it.amount == amount }

private fun SharedSnapshot.paymentsBetween(groupId: String, fromMemberId: String, toMemberId: String): List<SharedPayment> =
    paymentsIn(groupId).filter { it.fromMemberId == fromMemberId && it.toMemberId == toMemberId }

/** Whether a slip to [payee] names a member: a shared word, or a yes to that name before, for them or the same person. */
private fun SharedSnapshot.knownBy(payee: String?, links: List<SlipPayment>): (Member) -> Boolean {
    val slipWords = payee.words()
    val slipName = payee.spelled()
    val saidYes = links.filter { slipName.isNotEmpty() && it.payee.spelled() == slipName }.mapTo(mutableSetOf()) { it.memberId }
    val people = groups.flatMap { it.members }.filter { it.id in saidYes }.mapNotNullTo(mutableSetOf()) { it.personId }
    return { member -> member.id in saidYes || member.personId in people || member.name.words().any { it in slipWords } }
}

private fun String?.spelled(): String = orEmpty().lowercase().split(' ').filter { it.isNotEmpty() }.joinToString(" ")

private fun String?.words(): Set<String> =
    orEmpty().lowercase().split(' ', '.', ',').filter { it.length >= MIN_WORD }.toSet()

/** "Mr" and single initials say nothing about who was paid. */
private const val MIN_WORD = 3

private val SAME_PAYMENT_WINDOW = 3.days
