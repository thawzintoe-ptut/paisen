package com.ptut.expense.domain.shared

import com.ptut.expense.domain.Direction
import com.ptut.expense.domain.Satang
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours

private val Half = Satang.ofMinorUnits(24_000)
private val Whole = Satang.ofMinorUnits(48_000)
private val SlipTime = 20.days.inWholeMilliseconds
private val Part = Satang.ofMinorUnits(20_000)

class SlipDebtMatchTest {

    @Test
    fun `a slip for exactly what I owe finds that debt`() {
        val debts = snapshot(flat(aye = "Aye")).debtsPaidBy(Half, payee = "AYE AYE MON")

        assertEquals(listOf(SlipDebt("flat", "Flat 12", "me", "aye", "Aye", Half, nameKnown = true)), debts)
    }

    @Test
    fun `a slip for another amount finds nothing`() {
        assertTrue(snapshot(flat(aye = "Aye")).debtsPaidBy(Satang.ofMinorUnits(24_001), payee = "AYE AYE MON").isEmpty())
    }

    /** Someone who owes me is not someone I pay: the slip is money going out. */
    @Test
    fun `a debt owed to me is never matched`() {
        val ayePaidMe = flat(aye = "Aye", payer = "me")

        assertTrue(snapshot(ayePaidMe).debtsPaidBy(Half, payee = "AYE AYE MON").isEmpty())
    }

    /** Equal debts in two groups are both offered; the one whose name is on the slip comes first. */
    @Test
    fun `the payee named on the slip comes first when two debts have the amount`() {
        val two = snapshot(flat(aye = "Aye"), flat(aye = "Ko Min", id = "trip", name = "Trip"))

        val debts = two.debtsPaidBy(Half, payee = "MR. KO MIN")

        assertEquals(listOf("Ko Min", "Aye"), debts.map { it.otherName })
    }

    @Test
    fun `a name the slip shares a word with is known`() {
        assertTrue(snapshot(flat(aye = "Aye")).debtsPaidBy(Half, payee = "AYE AYE MON").single().nameKnown)
    }

    /** Friends use nicknames and banks print legal names. */
    @Test
    fun `a name I said yes to before is known`() {
        val nan = snapshot(flat(aye = "Nan"))

        assertFalse(nan.debtsPaidBy(Half, payee = "MS. SANDAR W").single().nameKnown)
        assertTrue(nan.debtsPaidBy(Half, payee = "Ms.  Sandar W", links = listOf(link(payee = "MS. SANDAR W"))).single().nameKnown)
    }

    @Test
    fun `a yes in one group counts for the same person in another`() {
        val flat = flat(aye = "Nan", personId = "p1")
        val trip = flat(aye = "Nan", id = "trip", name = "Trip", friendId = "nan2", personId = "p1")

        val debts = snapshot(flat, trip).debtsPaidBy(Half, payee = "MS. SANDAR W", links = listOf(link(payee = "MS. SANDAR W")))

        assertEquals(listOf(true, true), debts.map { it.nameKnown })
    }

    @Test
    fun `a payee with no name is never known`() {
        assertFalse(snapshot(flat(aye = "Nan")).debtsPaidBy(Half, payee = "", links = listOf(link(payee = ""))).single().nameKnown)
    }

    @Test
    fun `a payment recorded by hand is offered first`() {
        val byHand = payment(at = SlipTime - 2.days.inWholeMilliseconds)

        val debt = snapshot(flat(aye = "Aye"), payments = listOf(byHand))
            .debtsPaidBy(Half, payee = "AYE AYE MON", slipAtEpochMillis = SlipTime).single()

        assertFalse(debt.open)
        assertEquals(byHand, debt.recorded)
        assertTrue(debt.nameKnown)
    }

    /** Paid twice, or two debts of one size: the entry that records nothing new comes first. */
    @Test
    fun `the recorded payment comes before a debt still open`() {
        val byHand = payment(at = SlipTime)
        val stillOwing = snapshot(flat(aye = "Aye"), flat(aye = "Aye", id = "trip", name = "Trip"), payments = listOf(byHand))

        val debts = stillOwing.debtsPaidBy(Half, payee = "AYE AYE MON", slipAtEpochMillis = SlipTime)

        assertEquals(listOf("Flat 12" to false, "Trip" to true), debts.map { it.groupName to it.open })
    }

    @Test
    fun `a payment to someone the slip does not name is not offered`() {
        val byHand = payment(at = SlipTime)

        assertTrue(snapshot(flat(aye = "Nan"), payments = listOf(byHand)).debtsPaidBy(Half, payee = "TOPS DAILY", slipAtEpochMillis = SlipTime).isEmpty())
    }

    @Test
    fun `a payment four days away is not the same one`() {
        val old = payment(at = SlipTime - 4.days.inWholeMilliseconds)

        assertTrue(snapshot(flat(aye = "Aye"), payments = listOf(old)).debtsPaidBy(Half, payee = "AYE AYE MON", slipAtEpochMillis = SlipTime).isEmpty())
    }

    @Test
    fun `a payment another slip made is not offered as this slip's`() {
        val made = payment(at = SlipTime)

        val debts = snapshot(flat(aye = "Aye"), payments = listOf(made))
            .debtsPaidBy(Half, payee = "AYE AYE MON", links = listOf(link(payee = "AYE AYE MON", paymentId = made.id)), slipAtEpochMillis = SlipTime)

        assertTrue(debts.isEmpty())
    }

    @Test
    fun `an open debt says when the same payment is already there`() {
        val yesterday = payment(at = SlipTime - 1.days.inWholeMilliseconds)
        val owedAgain = snapshot(flat(aye = "Nan"), flat(aye = "Nan", dinner = "flat-lunch"), payments = listOf(yesterday))

        val debt = owedAgain.debtsPaidBy(Half, payee = "MS. SANDAR W", slipAtEpochMillis = SlipTime).single()

        assertTrue(debt.open)
        assertEquals(yesterday, debt.recorded)
    }

    /** The slip can be used again, and the name stays known: only undoing the yes forgets it. */
    @Test
    fun `a payment a friend removed no longer stands`() {
        val paid = payment(at = SlipTime)
        val link = link(payee = "MS. SANDAR W", paymentId = paid.id)
        val standing = snapshot(flat(aye = "Nan"), payments = listOf(paid))
        val removed = standing.copy(paymentRemovals = listOf(PaymentRemoval("r1", "flat", paid.id, removed = true, authorMemberId = "aye", createdAtEpochMillis = 1)))

        assertTrue(standing.stands(link))
        assertFalse(removed.stands(link))
        assertTrue(removed.debtsPaidBy(Half, payee = "MS. SANDAR W", links = listOf(link)).single().nameKnown)
    }

    @Test
    fun `the same payment has the same two people and amount within three days`() {
        val paid = payment(at = SlipTime)
        val flat = snapshot(flat(aye = "Aye"), payments = listOf(paid))

        assertEquals(paid, flat.samePaymentAs("flat", "me", "aye", Half, SlipTime + 3.days.inWholeMilliseconds))
        assertNull(flat.samePaymentAs("flat", "me", "aye", Half, SlipTime + 3.days.inWholeMilliseconds + 1))
        assertNull(flat.samePaymentAs("flat", "aye", "me", Half, SlipTime))
        assertNull(flat.samePaymentAs("flat", "me", "aye", Whole, SlipTime))
        assertNull(flat.samePaymentAs("trip", "me", "aye", Half, SlipTime))
    }

    @Test
    fun `a slip for exactly what Aye owes me finds that debt`() {
        val debts = snapshot(flat(aye = "Aye", payer = "me")).debtsPaidBy(Half, payee = "MS. AYE C", direction = Direction.Income)

        assertEquals(listOf(SlipDebt("flat", "Flat 12", "aye", "me", "Aye", Half, nameKnown = true, owedToMe = true)), debts)
    }

    @Test
    fun `money in never finds what I owe and money out never finds what I am owed`() {
        val both = snapshot(flat(aye = "Aye", payer = "me"), flat(aye = "Ko Min", id = "trip", name = "Trip"))

        assertEquals(listOf("Aye"), both.debtsPaidBy(Half, payee = "", direction = Direction.Income).map { it.otherName })
        assertEquals(listOf("Ko Min"), both.debtsPaidBy(Half, payee = "", direction = Direction.Expense).map { it.otherName })
    }

    @Test
    fun `a payment the friend recorded is offered first`() {
        val hers = payment(at = SlipTime - 2.days.inWholeMilliseconds).copy(fromMemberId = "aye", toMemberId = "me", authorMemberId = "aye")

        val debt = snapshot(flat(aye = "Aye", payer = "me"), payments = listOf(hers))
            .debtsPaidBy(Half, payee = "MS. AYE C", slipAtEpochMillis = SlipTime, direction = Direction.Income).single()

        assertFalse(debt.open)
        assertEquals(hers, debt.recorded)
        assertTrue(debt.owedToMe)
    }

    /** The slip prints a legal name, and the yes came before the sync brought the friend's own entry. */
    @Test
    fun `the member of a debt I said yes to is known whatever the slip prints`() {
        val hers = payment(at = SlipTime).copy(fromMemberId = "aye", toMemberId = "me", authorMemberId = "aye")
        val closed = snapshot(flat(aye = "Nan", payer = "me"), payments = listOf(hers))

        assertTrue(closed.debtsPaidBy(Half, payee = "MS. SANDAR W", slipAtEpochMillis = SlipTime, direction = Direction.Income).isEmpty())
        val debt = closed.debtsPaidBy(Half, payee = "MS. SANDAR W", slipAtEpochMillis = SlipTime, direction = Direction.Income, knownMemberId = "aye").single()
        assertEquals(hers to false, debt.recorded to debt.open)
    }

    @Test
    fun `a payment the other way is not the same one`() {
        val mine = payment(at = SlipTime)
        val stillOwing = snapshot(flat(aye = "Aye", payer = "me"), flat(aye = "Aye", dinner = "flat-lunch"), payments = listOf(mine))

        val debt = stillOwing.debtsPaidBy(Half, payee = "MS. AYE C", slipAtEpochMillis = SlipTime, direction = Direction.Income).single()

        assertNull(debt.recorded)
    }

    @Test
    fun `a name I said yes to for money in is known`() {
        val nan = snapshot(flat(aye = "Nan", payer = "me"))

        assertTrue(nan.debtsPaidBy(Half, payee = "MS. SANDAR W", links = listOf(link(payee = "MS. SANDAR W")), direction = Direction.Income).single().nameKnown)
    }

    @Test
    fun `a smaller slip from a known friend pays part of what they owe`() {
        val debt = snapshot(flat(aye = "Aye", payer = "me")).partsPaidBy(Part, "MS. AYE C", Direction.Income).single()

        assertEquals(SlipDebt("flat", "Flat 12", "aye", "me", "Aye", Part, nameKnown = true, owedToMe = true, owed = Half), debt)
        assertTrue(debt.isPart)
        assertEquals(Satang.ofMinorUnits(4_000), debt.left)
    }

    @Test
    fun `a smaller slip to a known friend pays part of what I owe`() {
        val debt = snapshot(flat(aye = "Aye")).partsPaidBy(Part, "MS. AYE C").single()

        assertEquals(SlipDebt("flat", "Flat 12", "me", "aye", "Aye", Part, nameKnown = true, owed = Half), debt)
    }

    @Test
    fun `an exact amount is not a part`() {
        val debt = snapshot(flat(aye = "Aye")).partsPaidBy(Half, "MS. AYE C").single()

        assertFalse(debt.isPart)
        assertEquals(Satang.Zero, debt.left)
    }

    /** A smaller amount alone says nothing, so any lunch would ask. */
    @Test
    fun `a part needs a name the app knows`() {
        val nan = snapshot(flat(aye = "Nan"))

        assertTrue(nan.partsPaidBy(Part, "MS. SANDAR W").isEmpty())
        assertEquals("Nan", nan.partsPaidBy(Part, "MS. SANDAR W", knownMemberId = "aye").single().otherName)
        assertEquals("Nan", nan.partsPaidBy(Part, "MS. SANDAR W", links = listOf(link(payee = "MS. SANDAR W"))).single().otherName)
    }

    /** A first import brings months of slips from the same friend. Only the slip's day counts, not its hour. */
    @Test
    fun `a slip from before the debt's day is not a part of it`() {
        val dinner = snapshot(flat(aye = "Aye", at = (10.days + 10.hours).inWholeMilliseconds))

        assertTrue(dinner.partsPaidBy(Part, "MS. AYE C", at = (10.days - 10.hours).inWholeMilliseconds).isEmpty())
        assertEquals(Part, dinner.partsPaidBy(Part, "MS. AYE C", at = (10.days + 3.hours).inWholeMilliseconds).single().amount)
        assertTrue(dinner.debtsPaidBy(Part, "MS. AYE C", parts = true).isEmpty(), "a slip with no time")
    }

    @Test
    fun `only what was owed by the slip's day counts`() {
        val two = snapshot(
            flat(aye = "Aye", dinner = "first", whole = Satang.ofMinorUnits(20_000)),
            flat(aye = "Aye", dinner = "second", whole = Satang.ofMinorUnits(28_000), at = 30.days.inWholeMilliseconds),
        )

        assertTrue(two.partsPaidBy(Part, "MS. AYE C").isEmpty())
        assertEquals(Half, two.partsPaidBy(Satang.ofMinorUnits(9_000), "MS. AYE C").single().owed)
    }

    /** Aye owed ฿500 on the slip's day and has paid it since. What she owes now is for a newer dinner. */
    @Test
    fun `a slip for a debt settled since is not a part of a newer one`() {
        val old = flat(aye = "Aye", payer = "me", dinner = "old", whole = Satang.ofMinorUnits(100_000))
        val new = flat(aye = "Aye", payer = "me", dinner = "new", at = 40.days.inWholeMilliseconds)
        fun paidSince(minor: Long) = snapshot(old, new, payments = listOf(fromAye(minor, at = 30.days)))

        assertTrue(paidSince(50_000).partsPaidBy(Part, "MS. AYE C", Direction.Income).isEmpty())
        assertEquals(Satang.ofMinorUnits(44_000), paidSince(30_000).partsPaidBy(Part, "MS. AYE C", Direction.Income).single().owed)
    }

    @Test
    fun `an expense moved to after the slip's day does not count`() {
        val (group, dinner) = flat(aye = "Aye")
        val moved = dinner.copy(versionId = "v2", version = 2, occurredAtEpochMillis = 30.days.inWholeMilliseconds, createdAtEpochMillis = 1)

        assertTrue(snapshot(group to dinner, group to moved).partsPaidBy(Part, "MS. AYE C").isEmpty())
    }

    @Test
    fun `another member's later payment takes nothing from what this one owed`() {
        val (two, dinner) = flat(aye = "Aye", payer = "me")
        val three = two.copy(members = two.members + Member(id = "ko", groupId = "flat", name = "Ko Min", personId = null))
        val split = dinner.copy(amountMinor = 72_000, satang = Satang.ofMinorUnits(72_000), shares = dinner.shares + Share("ko", 1, Half.toMinorUnits(), Half))
        val koPaid = fromAye(24_000, at = 25.days).copy(fromMemberId = "ko")

        val debt = snapshot(three to split, payments = listOf(koPaid)).partsPaidBy(Part, "MS. AYE C", Direction.Income).single()

        assertEquals("Aye" to Half, debt.otherName to debt.owed)
    }

    /** Typed in five days after the transfer, and dated that day: the slip must not record it a second time. */
    @Test
    fun `a part typed in late is offered first`() {
        val typedIn = fromAye(20_000, at = 25.days)
        val owing = snapshot(flat(aye = "Aye", payer = "me", whole = Whole + Whole), payments = listOf(typedIn))

        val debts = owing.partsPaidBy(Part, "MS. AYE C", Direction.Income)
        assertEquals(listOf(false to typedIn, true to typedIn), debts.map { it.open to it.recorded })

        val fromAnotherSlip = owing.partsPaidBy(Part, "MS. AYE C", Direction.Income, links = listOf(link(payee = "MS. AYE C", paymentId = typedIn.id)))
        assertEquals(listOf(true to null), fromAnotherSlip.map { it.open to it.recorded })
    }

    /** Rent: paid, typed in five days late, and the same amount owed again the month after. */
    @Test
    fun `an exact amount typed in late is offered before the new debt`() {
        val typedIn = fromAye(24_000, at = 25.days)
        val next = flat(aye = "Aye", payer = "me", dinner = "next", at = 50.days.inWholeMilliseconds)
        val owing = snapshot(flat(aye = "Aye", payer = "me"), next, payments = listOf(typedIn))

        val debts = owing.debtsPaidBy(Half, "MS. AYE C", slipAtEpochMillis = SlipTime, direction = Direction.Income)
        assertEquals(listOf(false to typedIn, true to typedIn), debts.map { it.open to it.recorded })

        val fromAnotherSlip = owing.debtsPaidBy(
            Half,
            "MS. AYE C",
            links = listOf(link(payee = "MS. AYE C", paymentId = typedIn.id)),
            slipAtEpochMillis = SlipTime,
            direction = Direction.Income,
        )
        assertEquals(listOf(true to null), fromAnotherSlip.map { it.open to it.recorded })
    }

    @Test
    fun `a payment from before the slip is not the slip's`() {
        val owing = snapshot(flat(aye = "Aye", payer = "me", whole = Whole + Whole), payments = listOf(fromAye(24_000, at = 1.days)))

        assertEquals(listOf(true to null), owing.debtsPaidBy(Half, "MS. AYE C", slipAtEpochMillis = SlipTime, direction = Direction.Income).map { it.open to it.recorded })
    }

    @Test
    fun `two friends with one name are told apart`() {
        val (group, dinner) = flat(aye = "Aye", payer = "me")
        val three = group.copy(members = group.members + Member(id = "aye2", groupId = "flat", name = "Aye", personId = null))
        val split = dinner.copy(amountMinor = 72_000, satang = Satang.ofMinorUnits(72_000), shares = dinner.shares + Share("aye2", 1, Half.toMinorUnits(), Half))

        val debts = snapshot(three to split).debtsPaidBy(Half, "MS. AYE C", direction = Direction.Income)

        assertEquals(mapOf("aye" to "Aye", "aye2" to "Aye (2)"), debts.associate { it.fromMemberId to it.otherName })
    }

    private fun fromAye(minor: Long, at: Duration) =
        payment(at = at.inWholeMilliseconds, id = "hers").copy(fromMemberId = "aye", toMemberId = "me", amount = Satang.ofMinorUnits(minor), authorMemberId = "aye")

    @Test
    fun `a slip larger than the debt is not a part`() {
        assertTrue(snapshot(flat(aye = "Aye")).partsPaidBy(Satang.ofMinorUnits(25_000), "MS. AYE C").isEmpty())
    }

    @Test
    fun `a known part comes before an exact debt to someone unknown`() {
        val two = snapshot(flat(aye = "Ko Min", id = "trip", name = "Trip", whole = Part + Part), flat(aye = "Aye"))

        assertEquals(listOf("Aye", "Ko Min"), two.partsPaidBy(Part, "MS. AYE C").map { it.otherName })
    }

    /** ฿480 was owed: she typed in ฿200 of it, so ฿280 is left and the slip could be a second ฿200. */
    @Test
    fun `a part the friend already recorded is offered first`() {
        val hers = payment(at = SlipTime - 1.days.inWholeMilliseconds).copy(fromMemberId = "aye", toMemberId = "me", amount = Part, authorMemberId = "aye")
        val debts = snapshot(flat(aye = "Aye", payer = "me", whole = Whole + Whole), payments = listOf(hers)).partsPaidBy(Part, "MS. AYE C", Direction.Income)

        assertEquals(listOf(false, true), debts.map { it.open })
        assertEquals(listOf(hers, hers), debts.map { it.recorded })
        assertEquals(Satang.ofMinorUnits(28_000), debts.last().owed)
    }

    @Test
    fun `the last of two parts is an exact amount`() {
        val first = payment(at = SlipTime).copy(fromMemberId = "aye", toMemberId = "me", amount = Satang.ofMinorUnits(10_000))
        val debt = snapshot(flat(aye = "Aye", payer = "me"), payments = listOf(first)).partsPaidBy(Satang.ofMinorUnits(14_000), "MS. AYE C", Direction.Income).single()

        assertFalse(debt.isPart)
    }

    @Test
    fun `parts are found only when asked for`() {
        assertTrue(snapshot(flat(aye = "Aye")).debtsPaidBy(Part, payee = "MS. AYE C", slipAtEpochMillis = SlipTime).isEmpty())
    }

    /** What is owed can grow between the question and the yes. The money on the slip is the same. */
    @Test
    fun `a debt that grew is still the same question`() {
        val debt = SlipDebt("flat", "Flat 12", "aye", "me", "Aye", Part, owedToMe = true, owed = Half)

        assertTrue(debt.isSameAs(debt.copy(owed = Whole)))
        assertFalse(debt.isSameAs(debt.copy(amount = Half)))
    }

    private fun SharedSnapshot.partsPaidBy(
        amount: Satang,
        payee: String,
        direction: Direction = Direction.Expense,
        at: Long = SlipTime,
        links: List<SlipPayment> = emptyList(),
        knownMemberId: String? = null,
    ) = debtsPaidBy(amount, payee, links = links, slipAtEpochMillis = at, direction = direction, knownMemberId = knownMemberId, parts = true)

    private fun link(payee: String, paymentId: String = "earlier") =
        SlipPayment(paymentId = paymentId, memberId = "aye", payee = payee, slipId = "s1", slipHash = "h1", reference = null, made = true)

    private fun payment(at: Long, id: String = "pay1") = SharedPayment(
        id = id,
        groupId = "flat",
        fromMemberId = "me",
        toMemberId = "aye",
        amount = Half,
        method = PaymentMethod.BankTransfer,
        occurredAtEpochMillis = at,
        authorMemberId = "me",
        createdAtEpochMillis = at,
    )

    private fun snapshot(vararg groups: Pair<SharedGroup, SharedExpense>, payments: List<SharedPayment> = emptyList()) = SharedSnapshot(
        groups = groups.map { it.first }.distinctBy { it.id },
        people = emptyList(),
        expenseVersions = groups.map { it.second },
        payments = payments,
        links = emptyMap(),
    )

    /** Two people split a ฿480 dinner equally, or [whole], so whoever did not pay owes half of it. */
    private fun flat(
        aye: String,
        payer: String? = null,
        id: String = "flat",
        name: String = "Flat 12",
        friendId: String = "aye",
        personId: String? = null,
        dinner: String = "$id-dinner",
        whole: Satang = Whole,
        at: Long = 0,
    ): Pair<SharedGroup, SharedExpense> {
        val half = Satang.ofMinorUnits(whole.toMinorUnits() / 2)
        val group = SharedGroup(
            id = id,
            name = name,
            type = GroupType.Flat,
            icon = "home",
            simplifyDebts = true,
            createdAtEpochMillis = 0,
            meMemberId = "me",
            members = listOf(
                Member(id = "me", groupId = id, name = "Ko Ko", personId = null),
                Member(id = friendId, groupId = id, name = aye, personId = personId),
            ),
        )
        val expense = SharedExpense(
            id = dinner,
            versionId = "$dinner-v1",
            version = 1,
            groupId = id,
            description = "Dinner",
            occurredAtEpochMillis = at,
            categoryId = null,
            subCategoryId = null,
            note = null,
            currency = Currencies.Thb.code,
            amountMinor = whole.toMinorUnits(),
            rate = null,
            satang = whole,
            payerMemberId = payer ?: friendId,
            splitMode = SplitMode.Equally,
            shares = listOf(Share("me", 1, half.toMinorUnits(), half), Share(friendId, 1, half.toMinorUnits(), half)),
            authorMemberId = payer ?: friendId,
            createdAtEpochMillis = 0,
            removed = false,
        )
        return group to expense
    }
}
