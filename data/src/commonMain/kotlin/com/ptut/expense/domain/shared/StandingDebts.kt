package com.ptut.expense.domain.shared

import com.ptut.expense.domain.Satang
import kotlin.time.Duration.Companion.days

/** What one person in a baht group and this phone's member have owed, one to the other, for [STANDS_AFTER] or longer. */
data class StandingDebt(
    val groupId: String,
    val groupName: String,
    val fromMemberId: String,
    val toMemberId: String,
    /** The other person's, as the group stores it, for the picture. */
    val otherName: String,
    /** As the Shared screens say it, "Aye (2)" beside another Aye. Null for one this phone does not know. */
    val shownName: String?,
    /** The rest of the group, which decides whether [otherName]'s picture takes one letter or two. */
    val groupNames: List<String>,
    val amount: Satang,
    /** The other person pays me, and not I them. */
    val owedToMe: Boolean = false,
) {
    val otherMemberId: String get() = if (owedToMe) fromMemberId else toMemberId
}

/** The log as it stood at [epochMillis], by when each row was written and not the day it is about. */
fun SharedSnapshot.asOf(epochMillis: Long): SharedSnapshot = copy(
    expenseVersions = expenseVersions.filter { it.createdAtEpochMillis <= epochMillis },
    payments = payments.filter { it.createdAtEpochMillis <= epochMillis },
    paymentRemovals = paymentRemovals.filter { it.createdAtEpochMillis <= epochMillis },
)

/** My debts that never fell under [FLOOR] in the last [STANDS_AFTER], as Who pays whom shows them: mine to pay first, then owed to me, each largest first. */
fun SharedSnapshot.standingDebts(nowEpochMillis: Long): List<StandingDebt> {
    val since = nowEpochMillis - STANDS_AFTER.inWholeMilliseconds
    return groups.filter { it.currency == Currencies.Thb.code }.flatMap { group ->
        val me = group.meMemberId ?: return@flatMap emptyList()
        val owed = whoPaysWhom(group.id).transfers.filter { (it.fromMemberId == me || it.toMemberId == me) && it.amount >= FLOOR }
        if (owed.isEmpty()) return@flatMap emptyList()
        // A balance only moves when a row is written, so these are all the moments it could have been lower.
        val moments = (listOf(since) + writtenIn(group.id).filter { it in since..nowEpochMillis }).distinct()
        val before = moments.map { asOf(it).whoPaysWhom(group.id) }
        owed.filter { debt -> before.all { it.owed(debt.fromMemberId, debt.toMemberId) >= FLOOR } }.map { debt ->
            val owedToMe = debt.toMemberId == me
            val other = if (owedToMe) debt.fromMemberId else debt.toMemberId
            StandingDebt(
                groupId = group.id,
                groupName = group.name,
                fromMemberId = debt.fromMemberId,
                toMemberId = debt.toMemberId,
                otherName = group.member(other)?.name.orEmpty(),
                shownName = group.nameToldApart(other),
                groupNames = group.activeMembers.filterNot { it.id == me || it.id == other }.map { it.name },
                amount = debt.amount,
                owedToMe = owedToMe,
            )
        }
    }.sortedWith(compareBy<StandingDebt> { it.owedToMe }.thenByDescending { it.amount }.thenBy { it.groupId }.thenBy { it.otherMemberId })
}

/** Whether [fromMemberId] has owed me something ever since I asked, so that ask is about this debt and not one paid off. */
fun SharedSnapshot.askStands(groupId: String, fromMemberId: String, askedAtEpochMillis: Long): Boolean {
    val me = group(groupId)?.meMemberId ?: return false
    fun SharedSnapshot.owes() = whoPaysWhom(groupId).owed(fromMemberId, me) > Satang.Zero
    val since = writtenIn(groupId).filter { it >= askedAtEpochMillis }.distinct().sorted()
    // Nothing owed at the ask is a payment that had not reached me, or the debt's own row off a clock that runs ahead.
    val aboutThisDebt = asOf(askedAtEpochMillis).owes() || since.firstOrNull()?.let { it - askedAtEpochMillis <= CLOCK_AHEAD.inWholeMilliseconds } == true
    return owes() && aboutThisDebt && since.all { asOf(it).owes() }
}

private fun SharedSnapshot.writtenIn(groupId: String): List<Long> =
    expenseVersions.filter { it.groupId == groupId }.map { it.createdAtEpochMillis } +
        payments.filter { it.groupId == groupId }.map { it.createdAtEpochMillis } +
        paymentRemovals.filter { it.groupId == groupId }.map { it.createdAtEpochMillis }

private val FLOOR = Satang.ofMinorUnits(2_000)
private val STANDS_AFTER = 3.days

/** How far ahead of mine another phone's clock may run. */
private val CLOCK_AHEAD = 1.days
