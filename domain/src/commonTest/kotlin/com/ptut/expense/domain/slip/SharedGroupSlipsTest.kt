package com.ptut.expense.domain.slip

import com.ptut.expense.domain.Direction
import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.shared.Currencies
import com.ptut.expense.domain.shared.FakeSlipPayments
import com.ptut.expense.domain.shared.GroupType
import com.ptut.expense.domain.shared.Member
import com.ptut.expense.domain.shared.PaymentMethod
import com.ptut.expense.domain.shared.PaymentRemoval
import com.ptut.expense.domain.shared.RecordingSharedRepository
import com.ptut.expense.domain.shared.Share
import com.ptut.expense.domain.shared.SharedExpense
import com.ptut.expense.domain.shared.SharedGroup
import com.ptut.expense.domain.shared.SharedPayment
import com.ptut.expense.domain.shared.SharedSnapshot
import com.ptut.expense.domain.shared.SlipPayment
import com.ptut.expense.domain.shared.SplitMode
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private val Half = Satang.ofMinorUnits(24_000)
private val Part = Satang.ofMinorUnits(20_000)
private const val SLIP_AT = 1_700_000_000_000L

class SharedGroupSlipsTest {

    @Test
    fun aSlipForWhatIOweSomeoneItNamesIsAskedAbout() = runTest {
        assertTrue(groupSlips(iOweAye()).asksAbout(slip("AYE AYE MON"), Direction.Expense))
    }

    /** A ฿240 lunch is not held because I owe someone ฿240. */
    @Test
    fun anAmountIOweToSomeoneTheSlipDoesNotNameIsNotAskedAbout() = runTest {
        assertFalse(groupSlips(iOweAye()).asksAbout(slip("TOPS DAILY"), Direction.Expense))
    }

    @Test
    fun aNameISaidYesToBeforeIsAskedAbout() = runTest {
        assertTrue(groupSlips(iOweAye(), links = listOf(link("MS. SANDAR W"))).asksAbout(slip("MS. SANDAR W"), Direction.Expense))
    }

    /** A background import starts in a fresh process, before Room has answered. */
    @Test
    fun itWaitsUntilTheGroupsAreRead() = runTest {
        val shared = RecordingSharedRepository(SharedSnapshot.Empty)
        val payments = FakeSlipPayments(null)
        val answer = async { SharedGroupSlips(enabled = true, paidBack = true, shared = shared, payments = payments).asksAbout(slip("AYE AYE MON"), Direction.Expense) }
        runCurrent()
        assertFalse(answer.isCompleted)

        shared.snapshot.value = iOweAye()
        runCurrent()
        assertFalse(answer.isCompleted, "the remembered names were not read yet")

        payments.links.value = emptyList()
        assertTrue(answer.await())
    }

    @Test
    fun switchedOffItNeverAsksAndNeverWaits() = runTest {
        val off = SharedGroupSlips(enabled = false, paidBack = false, shared = RecordingSharedRepository(SharedSnapshot.Empty), payments = FakeSlipPayments(null))

        assertFalse(off.asksAbout(slip("AYE AYE MON"), Direction.Expense))
        assertFalse(off.isPaid("h1", "r1"))
    }

    @Test
    fun aBuildWithNoGroupsNeverAsks() = runTest {
        val none = SharedGroupSlips(enabled = true, paidBack = true, shared = null, payments = null)

        assertFalse(none.asksAbout(slip("AYE AYE MON"), Direction.Expense))
        assertFalse(none.isPaid("h1", "r1"))
    }

    @Test
    fun aSlipIsPaidByItsPictureOrItsReferenceWhileThePaymentStands() = runTest {
        val paid = iOweAye().copy(payments = listOf(payment()))
        val slips = groupSlips(paid, links = listOf(link("AYE AYE MON")))

        assertTrue(slips.isPaid("h1", null))
        assertTrue(slips.isPaid("another picture", "r1"))
        assertFalse(slips.isPaid("another picture", "r2"))
        assertFalse(slips.isPaid("another picture", null))
    }

    @Test
    fun aSlipWhosePaymentWasRemovedCanBeUsedAgain() = runTest {
        val removed = iOweAye().copy(
            payments = listOf(payment()),
            paymentRemovals = listOf(PaymentRemoval("x", "flat", "pay1", removed = true, authorMemberId = "aye", createdAtEpochMillis = 1)),
        )
        val slips = groupSlips(removed, links = listOf(link("MS. SANDAR W")))

        assertFalse(slips.isPaid("h1", "r1"))
        assertTrue(slips.asksAbout(slip("MS. SANDAR W"), Direction.Expense))
    }

    @Test
    fun aSlipFromSomeoneWhoOwesMeThatMuchIsAskedAbout() = runTest {
        assertTrue(groupSlips(owesMe()).asksAbout(slip("MS. SANDAR W"), Direction.Income))
        assertFalse(groupSlips(owesMe()).asksAbout(slip("MR. SOMCHAI J"), Direction.Income))
    }

    @Test
    fun whatIOweIsNotAskedAboutForMoneyIn() = runTest {
        assertFalse(groupSlips(iOweAye()).asksAbout(slip("AYE AYE MON"), Direction.Income))
    }

    @Test
    fun eachSwitchRulesItsOwnDirection() = runTest {
        assertFalse(groupSlips(owesMe(), paidBack = false).asksAbout(slip("MS. SANDAR W"), Direction.Income))
        assertTrue(groupSlips(owesMe(), enabled = false).asksAbout(slip("MS. SANDAR W"), Direction.Income))
        assertFalse(groupSlips(iOweAye(), enabled = false).asksAbout(slip("AYE AYE MON"), Direction.Expense))
        assertTrue(groupSlips(iOweAye(), paidBack = false).asksAbout(slip("AYE AYE MON"), Direction.Expense))
    }

    @Test
    fun aPartOfWhatAKnownFriendOwesIsAskedAboutWithItsSwitchOn() = runTest {
        assertTrue(groupSlips(owesMe()).asksAbout(slip("MS. SANDAR W", Part), Direction.Income))
        assertTrue(groupSlips(iOweAye()).asksAbout(slip("AYE AYE MON", Part), Direction.Expense))
        assertFalse(groupSlips(owesMe(), parts = false).asksAbout(slip("MS. SANDAR W", Part), Direction.Income))
        assertFalse(groupSlips(owesMe()).asksAbout(slip("MR. SOMCHAI J", Part), Direction.Income))
    }

    @Test
    fun aPartFollowsTheSwitchOfItsDirection() = runTest {
        assertFalse(groupSlips(owesMe(), paidBack = false).asksAbout(slip("MS. SANDAR W", Part), Direction.Income))
        assertFalse(groupSlips(iOweAye(), enabled = false).asksAbout(slip("AYE AYE MON", Part), Direction.Expense))
    }

    @Test
    fun aSlipThatClosedADebtIsKnownWhileEitherSwitchIsOn() = runTest {
        val paid = iOweAye().copy(payments = listOf(payment()))
        val links = listOf(link("AYE AYE MON"))

        assertTrue(groupSlips(paid, links, enabled = false).isPaid("h1", null))
        assertTrue(groupSlips(paid, links, paidBack = false).isPaid("h1", null))
        assertFalse(groupSlips(paid, links, enabled = false, paidBack = false).isPaid("h1", null))
    }

    private fun groupSlips(
        snapshot: SharedSnapshot,
        links: List<SlipPayment> = emptyList(),
        enabled: Boolean = true,
        paidBack: Boolean = true,
        parts: Boolean = true,
    ) = SharedGroupSlips(enabled = enabled, paidBack = paidBack, parts = parts, shared = RecordingSharedRepository(snapshot), payments = FakeSlipPayments(links))

    private fun slip(payee: String, amount: Satang = Half) = SlipRead.Complete(counterparty = payee, amount = amount, occurredAtEpochMillis = SLIP_AT, reference = "r9")

    private fun link(payee: String) =
        SlipPayment(paymentId = "pay1", memberId = "aye", payee = payee, slipId = "s1", slipHash = "h1", reference = "r1", made = true)

    private fun payment() = SharedPayment("pay1", "flat", "me", "aye", Half, PaymentMethod.BankTransfer, SLIP_AT, "me", SLIP_AT)

    /** Aye paid a ฿480 dinner split equally with me, so I owe Aye ฿240. */
    private fun iOweAye(): SharedSnapshot = dinnerPaidBy("aye")

    /** I paid it, so the friend owes me. */
    private fun owesMe(friend: String = "Sandar"): SharedSnapshot = dinnerPaidBy("me", friend)

    private fun dinnerPaidBy(payer: String, friend: String = "Aye"): SharedSnapshot {
        val group = SharedGroup(
            id = "flat",
            name = "Flat 12",
            type = GroupType.Flat,
            icon = "home",
            simplifyDebts = true,
            createdAtEpochMillis = 0,
            meMemberId = "me",
            members = listOf(Member(id = "me", groupId = "flat", name = "Ko Ko", personId = null), Member(id = "aye", groupId = "flat", name = friend, personId = null)),
        )
        val whole = Half + Half
        val dinner = SharedExpense(
            id = "dinner",
            versionId = "dinner-v1",
            version = 1,
            groupId = "flat",
            description = "Dinner",
            occurredAtEpochMillis = 0,
            categoryId = null,
            subCategoryId = null,
            note = null,
            currency = Currencies.Thb.code,
            amountMinor = whole.toMinorUnits(),
            rate = null,
            satang = whole,
            payerMemberId = payer,
            splitMode = SplitMode.Equally,
            shares = listOf(Share("me", 1, Half.toMinorUnits(), Half), Share("aye", 1, Half.toMinorUnits(), Half)),
            authorMemberId = "aye",
            createdAtEpochMillis = 0,
            removed = false,
        )
        return SharedSnapshot(groups = listOf(group), people = emptyList(), expenseVersions = listOf(dinner), payments = emptyList(), links = emptyMap())
    }
}
