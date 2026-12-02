package com.ptut.expense.add

import com.ptut.expense.domain.Direction
import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.Transaction
import com.ptut.expense.domain.TransactionSource
import com.ptut.expense.domain.shared.SharedSnapshot

/** One spend typed by hand before, offered again so a usual coffee is a tap and SAVE. */
data class RecentAdd(val amount: Satang, val categoryId: String, val subCategoryId: String?, val memo: String?)

/** The sheet's chip for a [RecentAdd]: "Kopi Bar ฿60", or the category's name when nothing was written. */
data class RecentAddUiModel(val label: String, val add: RecentAdd)

/** The last [limit] different spends typed by hand, newest first. Slips are left out: they file themselves. */
fun List<Transaction>.recentAdds(limit: Int = RECENT_ADDS): List<RecentAdd> = asSequence()
    .filter { it.source == TransactionSource.Manual && it.direction == Direction.Expense && it.categoryId != null }
    // When it was saved, not when the money moved: a row typed in now for last week is still the newest.
    .sortedByDescending { it.filedAt ?: it.occurredAtEpochMillis }
    .map { RecentAdd(it.amount, checkNotNull(it.categoryId), it.subCategoryId, it.memo?.takeIf(String::isNotBlank)) }
    .distinct()
    .take(limit)
    .toList()

private const val RECENT_ADDS = 3

/** The group I last added to, offered on the sheet so a shared spend skips Shared, the group and its +. */
data class RecentGroup(val id: String, val name: String, val currency: String, val addedAtEpochMillis: Long)

/** The group of my newest expense within [withinMillis] of [nowMillis], or null; an ended trip is left out. */
fun SharedSnapshot.recentGroup(nowMillis: Long, withinMillis: Long = RECENT_GROUP_MILLIS): RecentGroup? = expenseVersions
    .asSequence()
    .filter { !it.removed && nowMillis - it.createdAtEpochMillis <= withinMillis }
    .sortedByDescending { it.createdAtEpochMillis }
    .mapNotNull { expense ->
        group(expense.groupId)
            ?.takeIf { g -> g.endedOn == null && expense.authorMemberId?.let(g::isMe) == true }
            ?.let { RecentGroup(it.id, it.name, it.currency, expense.createdAtEpochMillis) }
    }
    .firstOrNull()

const val RECENT_GROUP_MILLIS = 7L * 24 * 60 * 60 * 1000
