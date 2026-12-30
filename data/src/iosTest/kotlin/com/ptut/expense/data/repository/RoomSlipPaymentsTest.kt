package com.ptut.expense.data.repository

import androidx.room.Room
import com.ptut.expense.data.local.PtutDatabase
import com.ptut.expense.data.local.RoomWriteTransaction
import com.ptut.expense.data.local.entity.QueuedSlipEntity
import com.ptut.expense.data.local.entity.SlipPaymentEntity
import com.ptut.expense.data.local.openPtutDatabase
import com.ptut.expense.domain.Direction
import com.ptut.expense.domain.ReviewReason
import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.shared.GroupType
import com.ptut.expense.domain.shared.NewMember
import com.ptut.expense.domain.shared.PaymentDraft
import com.ptut.expense.domain.shared.PaymentMethod
import com.ptut.expense.domain.shared.SlipPayment
import com.ptut.expense.domain.shared.SlipPayments
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** "A slip closes the debt" against a real engine: the payment, its link and the slip leaving To check are one write. */
class RoomSlipPaymentsTest {

    @Test
    fun payingFromASlipIsOneWrite() = withPayments {
        val paid = payments.pay(SLIP, draft(), keepInQueue = false)

        assertEquals(paid.paymentId, database.sharedDao().paymentsIn(listOf(groupId)).single().id)
        assertEquals(
            SlipPayment(paid.paymentId, aye, "MS. SANDAR W", SLIP, "hash-1", "ref-1", made = true),
            payments.links.first { !it.isNullOrEmpty() }?.single(),
        )
        assertTrue(queue().isEmpty())
    }

    @Test
    fun keepingItLeavesTheSlipInToCheck() = withPayments {
        payments.pay(SLIP, draft(), keepInQueue = true)

        assertEquals(listOf(SLIP), queue().map { it.id })
        assertEquals(1, links().size)
    }

    @Test
    fun aSlipThatIsGoneRecordsNothing() = withPayments {
        assertTrue(runCatching { payments.pay("gone", draft(), keepInQueue = false) }.isFailure)

        assertTrue(database.sharedDao().paymentsIn(listOf(groupId)).isEmpty(), "a payment was left behind")
        assertTrue(links().isEmpty())
    }

    @Test
    fun undoPutsBackTheSlipAndForgetsTheName() = withPayments {
        val before = queue().single()

        payments.pay(SLIP, draft(), keepInQueue = false).undo()

        assertEquals(before, queue().single())
        assertTrue(database.sharedDao().paymentsIn(listOf(groupId)).isEmpty())
        assertTrue(links().isEmpty())
    }

    /** The slip stayed for spending, and the screen that paid has gone. */
    @Test
    fun undoByThePaymentAloneTakesItBack() = withPayments {
        val paid = payments.pay(SLIP, draft(), keepInQueue = true)

        payments.undo(paid.paymentId)

        assertTrue(database.sharedDao().paymentsIn(listOf(groupId)).isEmpty())
        assertTrue(links().isEmpty())
        assertEquals(listOf(SLIP), queue().map { it.id })
    }

    @Test
    fun undoOfAMatchKeepsThePayment() = withPayments {
        val byHand = shared.recordPayment(draft())
        val payment = shared.snapshot.first { it.payments.isNotEmpty() }.payments.single()

        val matched = payments.match(SLIP, payment, keepInQueue = false)

        assertEquals(byHand, matched.paymentId)
        assertEquals(listOf(false), links().map { it.made })
        assertTrue(queue().isEmpty())

        matched.undo()

        assertEquals(listOf(byHand), database.sharedDao().paymentsIn(listOf(groupId)).map { it.id })
        assertTrue(links().isEmpty())
        assertEquals(listOf(SLIP), queue().map { it.id })
    }

    @Test
    fun aSlipOfMoneyInRemembersWhoPaid() = withPayments(slip().copy(direction = Direction.Income.name)) {
        payments.pay(SLIP, draft(from = aye, to = me), keepInQueue = false)

        assertEquals(listOf(aye), payments.links.first { !it.isNullOrEmpty() }?.map { it.memberId })
    }

    @Test
    fun matchingMoneyInRemembersWhoPaidToo() = withPayments(slip().copy(direction = Direction.Income.name)) {
        shared.recordPayment(draft(from = aye, to = me))
        val payment = shared.snapshot.first { it.payments.isNotEmpty() }.payments.single()

        payments.match(SLIP, payment, keepInQueue = false)

        assertEquals(listOf(aye), payments.links.first { !it.isNullOrEmpty() }?.map { it.memberId })
    }

    @Test
    fun undoPutsBackMoneyInAsMoneyIn() = withPayments(slip().copy(direction = Direction.Income.name)) {
        val before = queue().single()

        payments.pay(SLIP, draft(from = aye, to = me), keepInQueue = false).undo()

        assertEquals(before, queue().single())
        assertTrue(database.sharedDao().paymentsIn(listOf(groupId)).isEmpty())
        assertTrue(links().isEmpty())
    }

    /** Other phones learn of the payment as before, and never of the slip. */
    @Test
    fun aSharedGroupStillSendsThePaymentAndOnlyThat() = withPayments {
        val dao = database.sharedDao()
        dao.upsertGroup(dao.group(groupId)!!.copy(remote = true))

        val paid = payments.pay(SLIP, draft(), keepInQueue = false)

        assertEquals(listOf(paid.paymentId), dao.outbox().map { it.rowId })
    }

    private class Bench(
        val database: PtutDatabase,
        val shared: RoomSharedRepository,
        val payments: SlipPayments,
        val groupId: String,
        val me: String,
        val aye: String,
    ) {
        fun draft(from: String = me, to: String = aye) = PaymentDraft(groupId, from, to, Satang.ofMinorUnits(24_000), PaymentMethod.BankTransfer, SLIP_AT)

        suspend fun queue(): List<QueuedSlipEntity> = database.queuedSlipDao().observeAll().first()

        suspend fun links(): List<SlipPaymentEntity> = database.slipPaymentDao().observeAll().first()
    }

    private fun withPayments(queued: QueuedSlipEntity = slip(), test: suspend Bench.() -> Unit): TestResult = runTest {
        val database = Room.inMemoryDatabaseBuilder<PtutDatabase>().openPtutDatabase()
        // Its own scope, stopped before the close: on iOS a read of a closed database is a segfault.
        val reads = CoroutineScope(backgroundScope.coroutineContext + Job())
        val writes = RoomWriteTransaction(database)
        val ledger = RoomLedgerRepository(
            transactionDao = database.transactionDao(),
            queuedSlipDao = database.queuedSlipDao(),
            importRunDao = database.importRunDao(),
            scope = reads,
        )
        val shared = RoomSharedRepository(dao = database.sharedDao(), transactionDao = database.transactionDao(), ledger = ledger, scope = reads, writes = writes)
        try {
            val groupId = shared.createGroup("Flat 12", GroupType.Flat, "home", listOf(NewMember("Nan")), currency = "THB")
            val group = shared.snapshot.first { it.group(groupId)?.members?.size == 2 }.group(groupId)!!
            database.queuedSlipDao().queue(queued)
            Bench(
                database = database,
                shared = shared,
                payments = RoomSlipPayments(database.slipPaymentDao(), shared, writes, reads),
                groupId = groupId,
                me = group.meMemberId!!,
                aye = group.members.first { it.id != group.meMemberId }.id,
            ).test()
        } finally {
            reads.coroutineContext.job.cancelAndJoin()
            database.close()
        }
    }

    private fun slip() = QueuedSlipEntity(
        id = SLIP,
        slipHash = "hash-1",
        merchant = "MS. SANDAR W",
        occurredAtEpochMillis = SLIP_AT,
        note = "ref-1",
        amountMinor = 24_000,
        reason = ReviewReason.NewMerchant.name,
        capturedAtEpochMillis = SLIP_AT,
        evidenceExpired = false,
    )

    private companion object {
        const val SLIP = "picture-1"
        const val SLIP_AT = 1_700_000_000_000L
    }
}
