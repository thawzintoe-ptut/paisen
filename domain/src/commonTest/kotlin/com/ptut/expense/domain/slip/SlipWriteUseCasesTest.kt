package com.ptut.expense.domain.slip

import com.ptut.expense.domain.Direction
import com.ptut.expense.domain.ForeignAmount
import com.ptut.expense.domain.QueuedSlip
import com.ptut.expense.domain.ReviewReason
import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.rules.MerchantRule
import com.ptut.expense.domain.shared.FakeSlipPayments
import com.ptut.expense.domain.shared.PaymentDraft
import com.ptut.expense.domain.shared.PaymentMethod
import com.ptut.expense.domain.shared.Rate
import com.ptut.expense.domain.shared.SharedPayment
import com.ptut.expense.domain.shared.SlipDebt
import com.ptut.expense.importer.FakeSlipSource
import com.ptut.expense.importer.FakeSlipTextReader
import com.ptut.expense.importer.InMemoryImportStore
import com.ptut.expense.importer.SlipImporter
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant

class SlipWriteUseCasesTest {

    private val now = Instant.parse("2026-11-20T12:00:00Z")
    private val clock = object : Clock {
        override fun now(): Instant = this@SlipWriteUseCasesTest.now
    }

    private val store = InMemoryImportStore()
    private val importer = SlipImporter(FakeSlipSource(), FakeSlipTextReader(), store)
    private var ids = 0
    private val confirm = ConfirmSlipUseCase(importer, clock) { "id${++ids}" }

    private val slip = QueuedSlip(
        id = "q1",
        merchant = "MK Restaurant",
        occurredAtEpochMillis = 1_000,
        note = "ref 0142K9",
        amount = Satang(48_500),
        reason = ReviewReason.NewMerchant,
        capturedAtEpochMillis = 1_000,
    )

    private fun confirmation(
        slip: QueuedSlip = this.slip,
        typedShop: String = "MK Restaurant",
        shopRead: Boolean = true,
        planned: Boolean = false,
        foreign: ForeignAmount? = null,
    ) = SlipConfirmation(slip, categoryId = "food", subCategoryId = null, amount = Satang(48_500), foreign = foreign, typedShop = typedShop, shopRead = shopRead, planned = planned)

    @Test
    fun aReadShopIsTheRulesKeyAndAFiledSlipLeavesTheQueue() = runTest {
        val filed = confirm(confirmation()).getOrThrow()

        assertEquals("MK Restaurant", filed.counterparty)
        assertNull(filed.displayName)
        assertEquals("ref 0142K9", filed.reference)
        assertEquals(now.toEpochMilliseconds(), filed.confirmedAtEpochMillis)
        assertEquals(listOf(filed), store.confirmed)
    }

    /** Check slip says a new kind may be saved already, and Confirm is the reader's answer that it is a second payment. */
    @Test
    fun aSecondPaymentThatReadsLikeTheFirstIsSavedWithoutTheReference() = runTest {
        val first = slip.copy(reason = ReviewReason.NewKind)

        val filed = listOf(first, first.copy(id = "q2"), first.copy(id = "q3", occurredAtEpochMillis = 2_000)).map { confirm(confirmation(it)).getOrThrow() }

        assertEquals(listOf(slip.note, null, slip.note), filed.map { it.reference })
        assertEquals(filed, store.confirmed)
    }

    /** No line said it was saved already, so counting it again would be this app's mistake. */
    @Test
    fun aCopyTheReaderWasNotToldAboutIsNotSavedTwice() = runTest {
        confirm(confirmation()).getOrThrow()

        assertTrue(confirm(confirmation(slip.copy(id = "q2"))).isFailure)
        assertEquals(1, store.confirmed.size)
    }

    @Test
    fun undoOfABatchPutsBackTheRuleFromBeforeItsFirstSlip() = runTest {
        val before = MerchantRule("MK Restaurant", "groceries")
        val store = InMemoryImportStore(rules = listOf(before))
        val importer = SlipImporter(FakeSlipSource(), FakeSlipTextReader(), store)
        val confirm = ConfirmSlipUseCase(importer, clock) { "id${++ids}" }
        confirm(confirmation()).getOrThrow()
        confirm(confirmation(slip.copy(id = "q2", note = "ref 0143K9"))).getOrThrow()

        UndoConfirmSlipUseCase(importer, backgroundScope)(listOf("q1", "q2"))

        assertEquals(emptyList(), store.confirmed)
        assertEquals(listOf(before), store.rules())
    }

    @Test
    fun aNameTypedOverAReadShopIsWhatRowsShow() = runTest {
        val filed = confirm(confirmation(typedShop = "  MK Rama 9  ")).getOrThrow()

        assertEquals("MK Restaurant", filed.counterparty)
        assertEquals("MK Rama 9", filed.displayName)
    }

    @Test
    fun aSlipThatReadNoShopTakesTheTypedNameOrNone() = runTest {
        val unread = slip.copy(merchant = "")

        assertEquals("Noodle stall", confirm(confirmation(unread, typedShop = "Noodle stall", shopRead = false)).getOrThrow().counterparty)
        assertNull(confirm(confirmation(unread.copy(note = "ref 0143K9"), typedShop = " ", shopRead = false)).getOrThrow().counterparty)
    }

    @Test
    fun onlySpendingCanBePlanned() = runTest {
        assertTrue(confirm(confirmation(planned = true)).getOrThrow().planned)
        assertEquals(false, confirm(confirmation(slip = slip.copy(note = "ref 0143K9", direction = Direction.Income), planned = true)).getOrThrow().planned)
    }

    @Test
    fun aForeignSlipKeepsWhatItReadAtTheTypedRate() = runTest {
        val kyat = slip.copy(currency = "MMK", amount = Satang.ofMinorUnits(12_500))
        val foreign = ForeignAmount("MMK", 12_500, Rate(8, 3))

        val filed = confirm(confirmation(kyat, foreign = foreign)).getOrThrow()

        assertEquals(ForeignAmount("MMK", 12_500, Rate(8, 3)).inHome, filed.readAmount)
        assertEquals(foreign, filed.foreign)
    }

    private val debt = SlipDebt("g1", "Flat 12", "me", "aye", "Aye", Satang(48_500))

    @Test
    fun aDebtIsPaidByBankTransferAtTheSlipsTime() = runTest {
        val payments = FakeSlipPayments()

        assertEquals("payment-1", PaySlipDebtUseCase(importer, payments)(slip, debt, keepInSpending = false).getOrThrow())
        assertEquals(listOf(PaymentDraft("g1", "me", "aye", Satang(48_500), PaymentMethod.BankTransfer, 1_000)), payments.paid.toList())
    }

    @Test
    fun aDebtAlreadyRecordedIsMatched() = runTest {
        val payments = FakeSlipPayments()
        val recorded = SharedPayment("hand", "g1", "me", "aye", Satang(48_500), PaymentMethod.Cash, 1_000, "me", 1_000)

        val done = PaySlipDebtUseCase(importer, payments)(slip, debt.copy(recorded = recorded, open = false), keepInSpending = false)

        assertEquals("hand", done.getOrThrow())
        assertEquals(listOf(recorded), payments.matched.toList())
        assertTrue(payments.paid.isEmpty())
    }

    @Test
    fun aDebtThatFailsToRecordIsAFailure() = runTest {
        val payments = FakeSlipPayments().apply { failure = IllegalStateException("offline") }

        assertTrue(PaySlipDebtUseCase(importer, payments)(slip, debt, keepInSpending = false).isFailure)
        assertTrue(PaySlipDebtUseCase(importer, payments)(slip, debt, keepInSpending = true).isFailure)
    }

    @Test
    fun undoTakesTheGroupPaymentBack() = runTest {
        val payments = FakeSlipPayments()

        UndoSlipDebtUseCase(payments)("payment-1")

        assertEquals(listOf("payment-1"), payments.undone.toList())
    }
}
