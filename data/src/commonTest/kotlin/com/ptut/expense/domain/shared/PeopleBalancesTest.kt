package com.ptut.expense.domain.shared

import com.ptut.expense.domain.Satang
import kotlin.test.Test
import kotlin.test.assertEquals

class PeopleBalancesTest {

    private fun group(id: String, vararg others: Member, currency: String = "THB") = SharedGroup(
        id = id,
        name = id,
        type = GroupType.Trip,
        icon = "work",
        simplifyDebts = true,
        createdAtEpochMillis = 0,
        meMemberId = "$id-me",
        members = listOf(Member("$id-me", id, "Me", personId = null)) + others,
        currency = currency,
    )

    /** I paid [satang] for [memberId] alone. */
    private fun lent(groupId: String, memberId: String, satang: Long) = SharedExpense(
        id = "$groupId-$memberId",
        versionId = "$groupId-$memberId-v1",
        version = 1,
        groupId = groupId,
        description = "Taxi",
        occurredAtEpochMillis = 0,
        categoryId = null,
        subCategoryId = null,
        note = null,
        currency = "THB",
        amountMinor = satang,
        rate = null,
        satang = Satang(satang),
        payerMemberId = "$groupId-me",
        splitMode = SplitMode.Exact,
        shares = listOf(Share(memberId, satang, satang, Satang(satang))),
        authorMemberId = "$groupId-me",
        createdAtEpochMillis = 0,
        removed = false,
    )

    private fun snapshot(groups: List<SharedGroup>, people: List<Person> = emptyList(), vararg expenses: SharedExpense) =
        SharedSnapshot(groups = groups, people = people, expenseVersions = expenses.toList(), payments = emptyList(), links = emptyMap())

    @Test
    fun `an account is one person in my group and in one they made`() {
        val snapshot = snapshot(
            listOf(
                group("mine", Member("a", "mine", "Nilar", personId = "p1", claimedByUid = "uid-1")),
                group("theirs", Member("b", "theirs", "Nilar Win", personId = null, claimedByUid = "uid-1")),
            ),
            listOf(Person("p1", "Nilar")),
            lent("mine", "a", 5_000),
            lent("theirs", "b", 2_000),
        )

        assertEquals(listOf(Triple("p1", "Nilar", Satang(7_000))), snapshot.peopleBalances().map { Triple(it.key, it.name, it.amount) })
        assertEquals(listOf("mine", "theirs"), snapshot.peopleBalances().single().groupIds)
    }

    @Test
    fun `two names typed on this phone are one person once one account claims both`() {
        val snapshot = snapshot(
            listOf(
                group("flat", Member("a", "flat", "Nilar", personId = "p1", claimedByUid = "uid-1")),
                group("trip", Member("b", "trip", "Ma Nilar", personId = "p2", claimedByUid = "uid-1")),
            ),
        )

        assertEquals(listOf("p1"), snapshot.peopleBalances().map { it.key })
    }

    @Test
    fun `one name on two accounts stays two people`() {
        val snapshot = snapshot(
            listOf(
                group("flat", Member("a", "flat", "Nilar", personId = null, claimedByUid = "uid-1")),
                group("trip", Member("b", "trip", "Nilar", personId = null, claimedByUid = "uid-2")),
            ),
        )

        assertEquals(listOf("uid:uid-1", "uid:uid-2"), snapshot.peopleBalances().map { it.key }.sorted())
    }

    @Test
    fun `a person under two names in one group counts that group once`() {
        val snapshot = snapshot(
            listOf(
                group(
                    "flat",
                    Member("a", "flat", "Nilar", personId = "p1", archived = true, claimedByUid = "uid-1"),
                    Member("b", "flat", "Nilar Win", personId = null, claimedByUid = "uid-1"),
                ),
            ),
        )

        val person = snapshot.peopleBalances().single()
        assertEquals("Nilar Win" to listOf("flat"), person.name to person.groupIds)
    }
}
