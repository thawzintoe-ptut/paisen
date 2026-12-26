package com.ptut.expense.domain.shared

import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.today.GetHomeTodayUseCase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

class PeopleOverviewTest {

    private val now = Instant.parse("2026-11-20T12:00:00Z")
    private val getPeople = GetPeopleBalancesUseCase(
        GetHomeTodayUseCase(
            object : Clock {
                override fun now(): Instant = this@PeopleOverviewTest.now
            },
        ),
    )

    private fun daysAgo(days: Int): Long = (now - days.days).toEpochMilliseconds()

    /** I am "`<id>-me`" in it, and it is a year old. */
    private fun group(id: String, vararg others: Member, currency: String = "THB") = SharedGroup(
        id = id,
        name = id,
        type = GroupType.Trip,
        icon = "work",
        simplifyDebts = false,
        createdAtEpochMillis = daysAgo(365),
        meMemberId = "$id-me",
        members = listOf(Member("$id-me", id, "Me", personId = null)) + others,
        currency = currency,
    )

    private fun member(id: String, groupId: String, name: String, personId: String? = null, uid: String? = null, archived: Boolean = false, joinedDaysAgo: Int = 365) =
        Member(id, groupId, name, personId, archived = archived, claimedByUid = uid, createdAtEpochMillis = daysAgo(joinedDaysAgo))

    /** I paid for [memberId] alone, [days] ago; below zero they paid for me. */
    private fun lent(groupId: String, memberId: String, satang: Long, days: Int): SharedExpense {
        val (payer, sharer) = if (satang > 0) "$groupId-me" to memberId else memberId to "$groupId-me"
        val whole = if (satang > 0) satang else -satang
        return SharedExpense(
            id = "$groupId-$memberId-$days",
            versionId = "$groupId-$memberId-$days-v1",
            version = 1,
            groupId = groupId,
            description = "Taxi",
            occurredAtEpochMillis = daysAgo(days),
            categoryId = null,
            subCategoryId = null,
            note = null,
            currency = "THB",
            amountMinor = whole,
            rate = null,
            satang = Satang(whole),
            payerMemberId = payer,
            splitMode = SplitMode.Exact,
            shares = listOf(Share(sharer, whole, whole, Satang(whole))),
            authorMemberId = payer,
            createdAtEpochMillis = daysAgo(days),
            removed = false,
        )
    }

    private fun paidBack(groupId: String, memberId: String, satang: Long, days: Int) =
        SharedPayment("pay-$memberId", groupId, memberId, "$groupId-me", Satang(satang), PaymentMethod.Cash, daysAgo(days), memberId, daysAgo(days))

    private fun people(
        groups: List<SharedGroup>,
        expenses: List<SharedExpense> = emptyList(),
        payments: List<SharedPayment> = emptyList(),
        people: List<Person> = emptyList(),
        query: String = "",
        matches: List<PersonMatch> = emptyList(),
        hidden: Map<String, Long> = emptyMap(),
    ) = getPeople(SharedSnapshot(groups, people, expenses, payments, links = emptyMap(), personMatches = matches, hiddenPeople = hidden), query)

    private fun PeopleOverview.names() = rows.map { it.name } to inactive.map { it.name }

    @Test
    fun `someone settled is quiet once their last bill or payment is over ninety days old`() {
        val trip = group("trip", member("a", "trip", "Aye"), member("b", "trip", "Bo"))

        val found = people(
            listOf(trip),
            expenses = listOf(lent("trip", "a", 5_000, days = 200), lent("trip", "b", 5_000, days = 200)),
            payments = listOf(paidBack("trip", "a", 5_000, days = 90), paidBack("trip", "b", 5_000, days = 91)),
        )

        assertEquals(listOf("Aye") to listOf("Bo"), found.names())
    }

    @Test
    fun `open money keeps a person in the list however old it is and even out of the group`() {
        val trip = group("trip", member("a", "trip", "Aye"), member("b", "trip", "Bo", archived = true))

        val found = people(listOf(trip), expenses = listOf(lent("trip", "a", 5_000, days = 300), lent("trip", "b", -5_000, days = 300)))

        assertEquals(listOf("Aye", "Bo") to emptyList(), found.names())
    }

    @Test
    fun `two groups that cancel out are still open money`() {
        val groups = listOf(group("flat", member("a", "flat", "Aye", personId = "p1")), group("trip", member("b", "trip", "Aye", personId = "p1")))

        val found = people(groups, expenses = listOf(lent("flat", "a", 5_000, days = 300), lent("trip", "b", -5_000, days = 300)))

        assertEquals(listOf("Aye") to emptyList(), found.names())
    }

    @Test
    fun `a settled person taken out of every group is quiet at once`() {
        val trip = group("trip", member("a", "trip", "Aye", archived = true))

        val found = people(listOf(trip), expenses = listOf(lent("trip", "a", 5_000, days = 3)), payments = listOf(paidBack("trip", "a", 5_000, days = 1)))

        assertEquals(emptyList<String>() to listOf("Aye"), found.names())
    }

    @Test
    fun `someone just added to an old group is not quiet`() {
        val trip = group("trip", member("a", "trip", "Aye", joinedDaysAgo = 2))

        assertEquals(listOf("Aye") to emptyList(), people(listOf(trip)).names())
    }

    @Test
    fun `an archived person is quiet once settled and one in no group always is`() {
        val trip = group("trip", member("a", "trip", "Aye", personId = "p1", joinedDaysAgo = 2), member("b", "trip", "Bo", personId = "p2", joinedDaysAgo = 2))

        val found = people(
            listOf(trip),
            expenses = listOf(lent("trip", "b", 5_000, days = 1)),
            people = listOf(Person("p1", "Aye", archived = true), Person("p2", "Bo", archived = true), Person("p3", "Chit")),
        )

        assertEquals(listOf("Bo") to listOf("Chit", "Aye"), found.names())
    }

    @Test
    fun `someone settled in baht and in kyat is one row that names both groups`() {
        val groups = listOf(
            group("flat", member("a", "flat", "Aye", personId = "p1", joinedDaysAgo = 2)),
            group("yangon", member("b", "yangon", "Aye", personId = "p1", joinedDaysAgo = 2), currency = "MMK"),
        )

        val row = people(groups).rows.single()

        assertEquals(setOf("flat", "yangon"), (row as PersonSummary.InGroups).groupNames.toSet())
    }

    @Test
    fun `whoever you owe comes before the settled ones`() {
        val trip = group("trip", member("a", "trip", "Aye", joinedDaysAgo = 2), member("b", "trip", "Bo", joinedDaysAgo = 2))

        assertEquals(listOf("Bo", "Aye"), people(listOf(trip), expenses = listOf(lent("trip", "b", -5_000, days = 1))).rows.map { it.name })
    }

    @Test
    fun `an account with two typed names is one row and one person to pick and archives as both`() {
        val groups = listOf(
            group("flat", member("a", "flat", "Aye", personId = "p1", uid = "uid-1", joinedDaysAgo = 2)),
            group("trip", member("b", "trip", "Ma Aye", personId = "p2", uid = "uid-1", joinedDaysAgo = 2)),
        )

        val found = people(groups, people = listOf(Person("p1", "Aye"), Person("p2", "Ma Aye")))

        assertEquals(listOf(listOf("p1", "p2")), found.rows.map { row -> row.people.map { it.id } })
        assertEquals(emptyList(), found.inactive)
        assertEquals(listOf("p1"), found.knownPeople.map { it.id })
    }

    @Test
    fun `a search finds a person by any of their names`() {
        val groups = listOf(
            group("flat", member("a", "flat", "Aye", uid = "uid-1", joinedDaysAgo = 2)),
            group("trip", member("b", "trip", "Snow", uid = "uid-1", joinedDaysAgo = 2)),
        )

        assertEquals(listOf("Aye"), people(groups, query = "sno").rows.map { it.name })
    }

    /** Aye typed here and Aye from an account: one name, nothing else to tell them by. */
    private val twoAyes = listOf(
        group("flat", member("a", "flat", "Aye", personId = "p1", joinedDaysAgo = 2)),
        group("trip", member("b", "trip", "aye", uid = "uid-1", joinedDaysAgo = 2)),
    )
    private val typedAye = listOf(Person("p1", "Aye"))

    private fun PeopleOverview.asked() = question?.let { setOf(it.one.id, it.other.id) }

    @Test
    fun `two people with one name are asked about once and by nothing but the name`() {
        val found = people(twoAyes, people = typedAye)

        assertEquals(setOf("p1", "uid:uid-1"), found.asked())
        assertEquals(null, people(listOf(group("flat", member("a", "flat", "Aye"), member("b", "flat", "Bo")))).asked())
    }

    @Test
    fun `a yes makes them one row with the names to separate again`() {
        val found = people(twoAyes, people = typedAye, expenses = listOf(lent("flat", "a", 5_000, days = 1), lent("trip", "b", 2_000, days = 1)), matches = listOf(PersonMatch("uid:uid-1", "p1", same = true)))

        val row = found.rows.single() as PersonSummary.InGroups
        assertEquals(Satang(7_000), row.balance.amount)
        assertEquals(listOf("Aye", "aye"), row.joined)
        assertEquals(null, found.asked())
    }

    @Test
    fun `a no is not asked again`() {
        val found = people(twoAyes, people = typedAye, matches = listOf(PersonMatch("p1", "uid:uid-1", same = false)))

        assertEquals(2, found.rows.size)
        assertEquals(null, found.asked())
    }

    @Test
    fun `a no between two of three leaves the third to ask about`() {
        val groups = twoAyes + group("work", member("c", "work", "Aye", uid = "uid-2", joinedDaysAgo = 2))

        val found = people(groups, people = typedAye, matches = listOf(PersonMatch("p1", "uid:uid-1", same = false)))

        assertEquals(true, "uid:uid-2" in found.asked().orEmpty())
    }

    @Test
    fun `two names typed side by side in one group are two people nobody asks about`() {
        val flat = group("flat", member("a", "flat", "Aye", personId = "p1"), member("b", "flat", "Aye", personId = "p2"))

        assertEquals(null, people(listOf(flat), people = listOf(Person("p1", "Aye"), Person("p2", "Aye"))).asked())
    }

    @Test
    fun `a name taken out of the group beside the account that replaced it is asked about`() {
        val flat = group("flat", member("a", "flat", "Aye", personId = "p1", archived = true), member("b", "flat", "Aye", uid = "uid-1"))

        assertEquals(setOf("p1", "uid:uid-1"), people(listOf(flat), people = typedAye).asked())
    }

    @Test
    fun `a name joined before its account claimed it stays joined after`() {
        val before = listOf(
            group("flat", member("a", "flat", "Aye", personId = "p1", joinedDaysAgo = 2)),
            group("trip", member("b", "trip", "Snow", joinedDaysAgo = 2)),
        )
        val snow = people(before, people = typedAye).rows.single { it.name == "Snow" }.id
        val claimed = before.dropLast(1) + group("trip", member("b", "trip", "Snow", uid = "uid-1", joinedDaysAgo = 2))

        assertEquals(1, people(claimed, people = typedAye, matches = listOf(PersonMatch("p1", snow, same = true))).rows.size)
    }

    @Test
    fun `an archived name joined with someone active is active`() {
        val archived = listOf(Person("p1", "Aye", archived = true))
        val joined = listOf(PersonMatch("p1", "uid:uid-1", same = true))

        assertEquals(listOf(false), people(twoAyes, people = archived, matches = joined).rows.map { it.archived })
        assertEquals(emptyList(), people(twoAyes.take(1), people = archived).rows)
    }

    @Test
    fun `a person in no group joins the one who is in a group`() {
        val found = people(twoAyes.drop(1), people = typedAye, matches = listOf(PersonMatch("p1", "uid:uid-1", same = true)))

        assertEquals(1 to 0, found.rows.size to found.inactive.size)
    }

    @Test
    fun `a hidden person is out of the way until a newer bill or a new group or open money`() {
        val flat = group("flat", member("a", "flat", "Aye", personId = "p1"))
        val lent = listOf(lent("flat", "a", 5_000, days = 7))
        fun found(groups: List<SharedGroup>, payments: List<SharedPayment>) =
            people(groups, expenses = lent, payments = payments, people = typedAye, hidden = mapOf("p1" to daysAgo(5)))

        val settled = listOf(paidBack("flat", "a", 5_000, days = 6))
        assertEquals(listOf(true), found(listOf(flat), settled).inactive.map { it.hidden })

        assertEquals(listOf(false), found(listOf(flat), listOf(paidBack("flat", "a", 5_000, days = 4))).rows.map { it.hidden })
        assertEquals(listOf(false), found(listOf(flat, group("trip", member("b", "trip", "Aye", personId = "p1", joinedDaysAgo = 1))), settled).rows.map { it.hidden })
        assertEquals(listOf("Aye") to emptyList(), found(listOf(flat), payments = emptyList()).names())
    }
}
