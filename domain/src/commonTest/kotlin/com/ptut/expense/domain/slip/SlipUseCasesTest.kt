package com.ptut.expense.domain.slip

import com.ptut.expense.domain.Direction
import com.ptut.expense.domain.QueuedSlip
import com.ptut.expense.domain.ReviewReason
import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.ledger.FakeLedger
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

class SlipUseCasesTest {

    private val now = Instant.parse("2026-11-20T12:00:00Z")

    private val clock = object : Clock {
        override fun now(): Instant = this@SlipUseCasesTest.now
    }

    private fun slip(id: String, capturedAt: Instant, amount: Satang = Satang(48_500)) = QueuedSlip(
        id = id,
        merchant = "MK Restaurant",
        occurredAtEpochMillis = capturedAt.toEpochMilliseconds(),
        note = "",
        amount = amount,
        reason = ReviewReason.NewMerchant,
        capturedAtEpochMillis = capturedAt.toEpochMilliseconds(),
    )

    @Test
    fun aSlipWaitingOnItsDiscardIsLeftOut() = runTest {
        val pending = MutableStateFlow(setOf("q2"))
        val observe = ObserveQueuedSlipsUseCase(FakeLedger(queued = listOf(slip("q1", now), slip("q2", now))), pending)

        assertEquals(listOf("q1"), observe().first().map { it.id })

        pending.value = emptySet()
        assertEquals(listOf("q1", "q2"), observe().first().map { it.id })
    }

    @Test
    fun theSoonestDeadlineIsTheOldestSlips() {
        val soonest = GetSoonestEvidenceExpiryUseCase(clock)
        val slips = listOf(slip("new", now - 1.hours), slip("old", now - 5.days - 1.hours))

        assertEquals(2, soonest(slips, retention = 7.days))
    }

    @Test
    fun noSlipsWaitingMeansNoDeadline() {
        assertNull(GetSoonestEvidenceExpiryUseCase(clock)(emptyList(), retention = 7.days))
    }

    @Test
    fun aSlipPastItsWindowHasNoDaysLeft() {
        assertEquals(0, GetSoonestEvidenceExpiryUseCase(clock)(listOf(slip("gone", now - 8.days)), retention = 7.days))
    }

    @Test
    fun aSlipForWhatIOweFindsThatDebtInTheGroupsOnThisPhone() {
        val find = FindSlipDebtsUseCase(enabled = true, shared = RecordingSharedRepository(ayePaidDinner()))

        assertEquals(listOf("Aye"), find(slip("q1", now, amount = HALF)).map { it.otherName })
    }

    @Test
    fun noDebtIsOfferedWhileTheSwitchIsOff() {
        val find = FindSlipDebtsUseCase(enabled = false, shared = RecordingSharedRepository(ayePaidDinner()))

        assertTrue(find(slip("q1", now, amount = HALF)).isEmpty())
    }

    /** A misread ฿120 can look like ฿20 of the debt, and a yes would write ฿20 in the group. */
    @Test
    fun anAmountTheReaderWasUnsureOfIsNoPart() {
        val find = FindSlipDebtsUseCase(enabled = true, shared = RecordingSharedRepository(ayePaidDinner()), parts = true)
        val part = slip("q1", now, amount = Satang.ofMinorUnits(20_000))

        assertEquals(listOf(true), find(part, knownMemberId = "aye").map { it.isPart })
        assertTrue(find(part.copy(lowConfidence = setOf(SlipField.Amount)), knownMemberId = "aye").isEmpty())
        assertEquals(1, find(slip("q1", now, amount = HALF).copy(lowConfidence = setOf(SlipField.Amount))).size, "the exact amount")
    }

    @Test
    fun aBuildWithNoGroupsOffersNoDebt() {
        assertTrue(FindSlipDebtsUseCase(enabled = true, shared = null)(slip("q1", now, amount = HALF)).isEmpty())
    }

    @Test
    fun aSlipThatPaidAFriendFindsThatPaymentAndNoDebt() {
        val payment = SharedPayment("pay1", "flat", "me", "aye", HALF, PaymentMethod.BankTransfer, 0, "me", 0)
        val link = SlipPayment(paymentId = "pay1", memberId = "aye", payee = "AYE", slipId = "q1", slipHash = "h1", reference = null, made = true)
        // Another dinner like the first, so ฿240 is owed again.
        val dinners = ayePaidDinner().let { it.copy(expenseVersions = it.expenseVersions + it.expenseVersions.map { again -> again.copy(id = "lunch", versionId = "lunch-v1") }) }
        val find = FindSlipDebtsUseCase(
            enabled = true,
            shared = RecordingSharedRepository(dinners.copy(payments = listOf(payment))),
            payments = FakeSlipPayments(listOf(link)),
        )

        assertEquals("Aye" to payment, find.paid(slip("q1", now, amount = HALF))?.let { it.otherName to it.recorded })
        assertTrue(find(slip("q1", now, amount = HALF)).isEmpty())
        assertNull(find.paid(slip("q2", now, amount = HALF)))
        assertTrue(find(slip("q2", now, amount = HALF)).isNotEmpty())
    }

    @Test
    fun aFriendsSlipFindsWhatTheyOweMeOnlyWithItsOwnSwitch() {
        val shared = RecordingSharedRepository(iPaidDinner())
        val hers = slip("q1", now, amount = HALF).copy(direction = Direction.Income)

        val debt = FindSlipDebtsUseCase(enabled = false, paidBack = true, shared = shared)(hers).single()
        assertEquals(Triple("Aye", "aye", "me"), Triple(debt.otherName, debt.fromMemberId, debt.toMemberId))
        assertTrue(debt.owedToMe)

        assertTrue(FindSlipDebtsUseCase(enabled = true, paidBack = false, shared = shared)(hers).isEmpty())
        assertTrue(FindSlipDebtsUseCase(enabled = true, paidBack = true, shared = shared)(hers.copy(direction = Direction.Expense)).isEmpty(), "money I paid")
    }

    @Test
    fun thePaymentAFriendsSlipMadeNamesTheFriend() {
        val payment = SharedPayment("pay1", "flat", "aye", "me", HALF, PaymentMethod.BankTransfer, 0, "me", 0)
        val link = SlipPayment(paymentId = "pay1", memberId = "aye", payee = "AYE", slipId = "q1", slipHash = "h1", reference = null, made = true)
        val find = FindSlipDebtsUseCase(
            enabled = false,
            paidBack = true,
            shared = RecordingSharedRepository(iPaidDinner().copy(payments = listOf(payment))),
            payments = FakeSlipPayments(listOf(link)),
        )

        val paid = assertNotNull(find.paid(slip("q1", now, amount = HALF).copy(direction = Direction.Income)))

        assertEquals("Aye" to payment, paid.otherName to paid.recorded)
        assertTrue(paid.owedToMe)
    }

    /** Kept, removed by Aye, and kept again: the first link is dead and the second stands. */
    @Test
    fun aSlipPaidASecondTimeFindsThePaymentThatStands() {
        fun payment(id: String) = SharedPayment(id, "flat", "me", "aye", HALF, PaymentMethod.BankTransfer, 0, "me", 0)
        fun link(id: String) = SlipPayment(paymentId = id, memberId = "aye", payee = "AYE", slipId = "q1", slipHash = "h1", reference = "016200000001AQR00001", made = true)
        val groups = ayePaidDinner().copy(
            payments = listOf(payment("first"), payment("second")),
            paymentRemovals = listOf(PaymentRemoval("x", "flat", "first", removed = true, authorMemberId = "aye", createdAtEpochMillis = 1)),
        )
        val find = FindSlipDebtsUseCase(enabled = true, shared = RecordingSharedRepository(groups), payments = FakeSlipPayments(listOf(link("first"), link("second"))))

        assertEquals("second", find.paid(slip("q1", now, amount = HALF))?.recorded?.id)
        assertEquals("second", find.paid(slip("another picture", now, amount = HALF).copy(note = "016200000001AQR00001"))?.recorded?.id)
        assertNull(find.paid(slip("another slip", now, amount = HALF).copy(note = "")))
    }

    /** Another bank can print one number on every slip. Only the same money about the same day is the same payment. */
    @Test
    fun aRepeatingBankNumberIsNotTheSamePayment() {
        val number = "2025" + "08150925" + "1234"
        val payment = SharedPayment("pay1", "flat", "me", "aye", HALF, PaymentMethod.BankTransfer, now.toEpochMilliseconds(), "me", 0)
        val link = SlipPayment(paymentId = "pay1", memberId = "aye", payee = "AYE", slipId = "q1", slipHash = "h1", reference = number, made = true)
        val find = FindSlipDebtsUseCase(enabled = true, shared = RecordingSharedRepository(ayePaidDinner().copy(payments = listOf(payment))), payments = FakeSlipPayments(listOf(link)))
        fun other(at: Instant, amount: Satang) = slip("q2", at, amount = amount).copy(note = number, reason = ReviewReason.NewKind)

        assertEquals(payment, find.paid(other(now + 1.days, HALF))?.recorded, "another picture of it")
        assertNull(find.paid(other(now + 30.days, HALF)), "next month")
        assertNull(find.paid(other(now + 1.days, Satang.ofMinorUnits(9_000))), "another amount")
        assertEquals(payment, find.paid(other(now + 30.days, HALF).copy(id = "q1"))?.recorded, "the slip itself")
    }

    /** Aye paid a ฿480 dinner split equally with me, so I owe Aye ฿240. */
    private fun ayePaidDinner(): SharedSnapshot = dinnerPaidBy("aye")

    /** I paid it, so Aye owes me ฿240. */
    private fun iPaidDinner(): SharedSnapshot = dinnerPaidBy("me")

    private fun dinnerPaidBy(payer: String): SharedSnapshot {
        val group = SharedGroup(
            id = "flat",
            name = "Flat 12",
            type = GroupType.Flat,
            icon = "home",
            simplifyDebts = true,
            createdAtEpochMillis = 0,
            meMemberId = "me",
            members = listOf(Member(id = "me", groupId = "flat", name = "Ko Ko", personId = null), Member(id = "aye", groupId = "flat", name = "Aye", personId = null)),
        )
        val whole = HALF + HALF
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
            shares = listOf(Share("me", 1, HALF.toMinorUnits(), HALF), Share("aye", 1, HALF.toMinorUnits(), HALF)),
            authorMemberId = "aye",
            createdAtEpochMillis = 0,
            removed = false,
        )
        return SharedSnapshot(groups = listOf(group), people = emptyList(), expenseVersions = listOf(dinner), payments = emptyList(), links = emptyMap())
    }

    private companion object {
        val HALF = Satang.ofMinorUnits(24_000)
    }
}
