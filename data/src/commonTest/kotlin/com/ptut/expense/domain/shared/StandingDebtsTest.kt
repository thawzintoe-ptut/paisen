package com.ptut.expense.domain.shared

import com.ptut.expense.domain.Satang
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds

private val Now = 100.days

class StandingDebtsTest {

    @Test
    fun `a debt that stood for four days is found`() {
        val debts = flat(aye(240_00, ago = 4.days)).standing()

        assertEquals(listOf(StandingDebt("flat", "Flat 12", "me", "aye", "Aye", "Aye", listOf("Ko"), baht(240_00))), debts)
    }

    @Test
    fun `three days to the millisecond is long enough and one less is not`() {
        assertEquals(1, flat(aye(240_00, ago = 3.days)).standing().size)
        assertTrue(flat(aye(240_00, ago = 3.days - 1.milliseconds)).standing().isEmpty())
    }

    @Test
    fun `twenty baht counts and a satang less does not`() {
        assertEquals(1, flat(aye(20_00, ago = 4.days)).standing().size)
        assertTrue(flat(aye(19_99, ago = 4.days)).standing().isEmpty())
    }

    @Test
    fun `a debt that grew yesterday shows what is owed now`() {
        val debts = flat(aye(30_00, ago = 4.days), aye(210_00, ago = 1.days, id = "taxi")).standing()

        assertEquals(baht(240_00), debts.single().amount)
    }

    @Test
    fun `a part payment leaves the rest standing`() {
        val debts = flat(aye(240_00, ago = 4.days), payments = listOf(paidAye(100_00, ago = 1.days))).standing()

        assertEquals(baht(140_00), debts.single().amount)
    }

    /** Short of the floor for a day in between, the three days start again. */
    @Test
    fun `a debt that dipped under twenty baht starts its three days again`() {
        val dipped = flat(
            aye(240_00, ago = 9.days),
            aye(200_00, ago = 1.days, id = "taxi"),
            payments = listOf(paidAye(230_00, ago = 2.days)),
        )

        assertTrue(dipped.standing().isEmpty())
    }

    @Test
    fun `a payment removed yesterday opens the debt yesterday`() {
        val reopened = flat(aye(240_00, ago = 9.days), payments = listOf(paidAye(240_00, ago = 4.days)))
            .copy(paymentRemovals = listOf(PaymentRemoval("r1", "flat", "pay", removed = true, authorMemberId = "aye", createdAtEpochMillis = at(1.days))))

        assertEquals(baht(240_00), reopened.whoPaysWhom("flat").owed("me", "aye"))
        assertTrue(reopened.standing().isEmpty())
    }

    /** As on every Shared screen, so the line and the payment it opens name the same person. */
    @Test
    fun `two members with one name are told apart`() {
        val owing = flat(aye(240_00, ago = 4.days))
        val group = owing.groups.single()
        val twoAyes = owing.copy(groups = listOf(group.copy(members = group.members.map { if (it.id == "ko") it.copy(id = "also", name = "Aye") else it })))

        val debt = twoAyes.standing().single()
        assertEquals("Aye (2)" to "Aye", debt.shownName to debt.otherName)
    }

    @Test
    fun `a debt to someone this phone does not know has no name to show`() {
        val owing = flat(aye(240_00, ago = 4.days))
        val group = owing.groups.single()
        val gone = owing.copy(groups = listOf(group.copy(members = group.members.filterNot { it.id == "aye" })))

        assertNull(gone.standing().single().shownName)
    }

    /** I first hear of last week's dinner when it is written. */
    @Test
    fun `the day it was written counts and not the day it was for`() {
        assertTrue(flat(aye(240_00, ago = Duration.ZERO, occurred = 7.days)).standing().isEmpty())
    }

    @Test
    fun `an expense edited yesterday keeps the days it had`() {
        val edited = flat(aye(240_00, ago = 4.days), aye(180_00, ago = 1.days, version = 2))

        assertEquals(baht(180_00), edited.standing().single().amount)
    }

    @Test
    fun `kyat groups and groups with no name of mine are left out`() {
        val debt = aye(240_00, ago = 4.days)

        assertTrue(flat(debt, currency = "MMK").standing().isEmpty())
        assertTrue(flat(debt, me = null).standing().isEmpty())
        assertTrue(flat(owedByAye(240_00, ago = 4.days), currency = "MMK").standing().isEmpty())
    }

    @Test
    fun `money owed to me for four days is found and says so`() {
        val debts = flat(owedByAye(240_00, ago = 4.days)).standing()

        assertEquals(listOf(StandingDebt("flat", "Flat 12", "aye", "me", "Aye", "Aye", listOf("Ko"), baht(240_00), owedToMe = true)), debts)
        assertEquals("aye", debts.single().otherMemberId)
    }

    @Test
    fun `money owed to me waits the same three days and twenty baht`() {
        assertTrue(flat(owedByAye(240_00, ago = 2.days)).standing().isEmpty())
        assertTrue(flat(owedByAye(19_99, ago = 4.days)).standing().isEmpty())
    }

    @Test
    fun `what I owe comes before what I am owed however small`() {
        val both = flat(owedByAye(500_00, ago = 4.days), aye(50_00, ago = 4.days, id = "rent").copy(payerMemberId = "ko"))

        assertEquals(listOf("Ko" to false, "Aye" to true), both.standing().map { it.otherName to it.owedToMe })
    }

    @Test
    fun `an ask counts while some of the debt is still owed`() {
        assertTrue(flat(owedByAye(240_00, ago = 9.days)).asked(2.days))
        assertTrue(flat(owedByAye(240_00, ago = 9.days), payments = listOf(paidByAye(100_00, ago = 1.days))).asked(2.days))
        assertTrue(flat(owedByAye(240_00, ago = 9.days), currency = "MMK").asked(2.days))
    }

    /** Next month's rent is the same amount again, and last month's ask was not about it. */
    @Test
    fun `an ask ends with the debt it was about`() {
        val paid = listOf(paidByAye(240_00, ago = 1.days))

        assertFalse(flat(owedByAye(240_00, ago = 9.days), payments = paid).asked(2.days))
        assertFalse(flat(owedByAye(240_00, ago = 9.days), owedByAye(240_00, ago = Duration.ZERO, id = "rent"), payments = paid).asked(2.days))
    }

    /** Aye wrote her payment down with no network, I asked, and only then did it reach me. */
    @Test
    fun `an ask made after a payment I had not heard of says nothing about the next debt`() {
        val paid = listOf(paidByAye(240_00, ago = 31.days))

        assertFalse(flat(owedByAye(240_00, ago = 40.days), owedByAye(240_00, ago = 1.days, id = "rent"), payments = paid).asked(30.days))
    }

    /** Aye's clock runs an hour ahead, so the dinner reads as written after I asked for it. */
    @Test
    fun `an ask counts when the debt was written by a phone whose clock is ahead`() {
        assertTrue(flat(owedByAye(240_00, ago = 1.days)).asked(1.days + 1.hours))
    }

    @Test
    fun `the amount and the person are the ones Who pays whom shows`() {
        // I owe Aye, Aye owes Ko the same: simplified, I pay Ko and Aye pays nobody.
        val chain = listOf(aye(240_00, ago = 5.days), aye(240_00, ago = 5.days, id = "rent").copy(payerMemberId = "ko", shares = listOf(Share("aye", 1, 240_00, baht(240_00)))))

        assertEquals("ko" to baht(240_00), flat(*chain.toTypedArray(), simplify = true).standing().single().let { it.toMemberId to it.amount })
        assertEquals("aye" to baht(240_00), flat(*chain.toTypedArray()).standing().single().let { it.toMemberId to it.amount })
    }

    @Test
    fun `the largest debt comes first`() {
        val two = flat(aye(240_00, ago = 4.days), aye(500_00, ago = 4.days, id = "rent").copy(payerMemberId = "ko"))

        assertEquals(listOf("Ko", "Aye"), two.standing().map { it.otherName })
    }

    private fun SharedSnapshot.standing() = standingDebts(Now.inWholeMilliseconds)

    private fun SharedSnapshot.asked(ago: Duration) = askStands("flat", "aye", at(ago))

    private fun at(ago: Duration) = (Now - ago).inWholeMilliseconds

    private fun baht(satang: Long) = Satang.ofMinorUnits(satang)

    /** Aye paid [satang] that was all mine. */
    private fun aye(satang: Long, ago: Duration, id: String = "dinner", version: Int = 1, occurred: Duration = ago) = SharedExpense(
        id = id,
        versionId = "$id-v$version",
        version = version,
        groupId = "flat",
        description = id,
        occurredAtEpochMillis = at(occurred),
        categoryId = null,
        subCategoryId = null,
        note = null,
        currency = "THB",
        amountMinor = satang,
        rate = null,
        satang = baht(satang),
        payerMemberId = "aye",
        splitMode = SplitMode.Equally,
        shares = listOf(Share("me", 1, satang, baht(satang))),
        authorMemberId = "aye",
        createdAtEpochMillis = at(ago),
        removed = false,
    )

    /** I paid [satang] that was all Aye's. */
    private fun owedByAye(satang: Long, ago: Duration, id: String = "dinner") =
        aye(satang, ago, id).copy(payerMemberId = "me", shares = listOf(Share("aye", 1, satang, baht(satang))))

    private fun paidByAye(satang: Long, ago: Duration) = paidAye(satang, ago).copy(fromMemberId = "aye", toMemberId = "me")

    private fun paidAye(satang: Long, ago: Duration) = SharedPayment(
        id = "pay",
        groupId = "flat",
        fromMemberId = "me",
        toMemberId = "aye",
        amount = baht(satang),
        method = PaymentMethod.PromptPay,
        occurredAtEpochMillis = at(ago),
        authorMemberId = "me",
        createdAtEpochMillis = at(ago),
    )

    private fun flat(
        vararg expenses: SharedExpense,
        payments: List<SharedPayment> = emptyList(),
        currency: String = "THB",
        me: String? = "me",
        simplify: Boolean = false,
    ) = SharedSnapshot(
        groups = listOf(
            SharedGroup(
                id = "flat",
                name = "Flat 12",
                type = GroupType.Flat,
                icon = "home",
                simplifyDebts = simplify,
                createdAtEpochMillis = 0,
                meMemberId = me,
                members = listOf("me" to "Min", "aye" to "Aye", "ko" to "Ko").map { (id, name) -> Member(id = id, groupId = "flat", name = name, personId = null) },
                currency = currency,
            ),
        ),
        people = emptyList(),
        expenseVersions = expenses.toList(),
        payments = payments,
        links = emptyMap(),
    )
}
