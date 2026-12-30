package com.ptut.expense.add

import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.shared.GroupType
import com.ptut.expense.domain.shared.SharedExpense
import com.ptut.expense.domain.shared.SharedGroup
import com.ptut.expense.domain.shared.SharedSnapshot
import com.ptut.expense.domain.shared.SplitMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RecentGroupTest {
    private val day = 24L * 60 * 60 * 1000
    private val now = 100 * day

    @Test
    fun `offers the group of my newest expense this week`() {
        val snapshot = snapshot(expense("krabi", at = now - day), expense("flat", at = now - 2 * day))

        assertEquals("krabi", snapshot.recentGroup(now)?.id)
    }

    @Test
    fun `skips expenses others wrote and ones older than a week`() {
        val snapshot = snapshot(expense("krabi", at = now - day, author = "m-nok"), expense("flat", at = now - 8 * day))

        assertNull(snapshot.recentGroup(now))
    }

    private fun snapshot(vararg expenses: SharedExpense) = SharedSnapshot.Empty.copy(
        groups = listOf(group("krabi"), group("flat")),
        expenseVersions = expenses.toList(),
    )

    private fun group(id: String) = SharedGroup(
        id = id,
        name = id,
        type = GroupType.Trip,
        icon = "flight",
        simplifyDebts = true,
        createdAtEpochMillis = 0,
        meMemberId = "m-me",
        members = emptyList(),
    )

    private fun expense(groupId: String, at: Long, author: String = "m-me") = SharedExpense(
        id = "e-$groupId-$at",
        versionId = "v-$groupId-$at",
        version = 1,
        groupId = groupId,
        description = "Dinner",
        occurredAtEpochMillis = at,
        categoryId = "food",
        subCategoryId = null,
        note = null,
        currency = "THB",
        amountMinor = 10_000,
        rate = null,
        satang = Satang(10_000),
        payerMemberId = author,
        splitMode = SplitMode.Equally,
        shares = emptyList(),
        authorMemberId = author,
        createdAtEpochMillis = at,
        removed = false,
    )
}
