package com.ptut.expense.data.repository

import androidx.room.Room
import com.ptut.expense.data.local.PtutDatabase
import com.ptut.expense.data.local.entity.RuleEntity
import com.ptut.expense.data.local.entity.SubCategoryEntity
import com.ptut.expense.data.local.openPtutDatabase
import com.ptut.expense.domain.ImportOutcome
import com.ptut.expense.domain.ImportRun
import com.ptut.expense.domain.ReviewReason
import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.shared.Rate
import com.ptut.expense.domain.slip.ConfirmedSlip
import com.ptut.expense.domain.slip.FiledSlip
import com.ptut.expense.domain.slip.QueuedSlipEntry
import com.ptut.expense.domain.slip.SlipRead
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The confirm and file writes against the real schema. The host suite drives a fake store that
 * only mirrors these DAOs, so this is the check on the DAOs themselves.
 */
class RoomImportStoreTest {

    @Test
    fun aConfirmedSlipIsKnownByItsPictureSoTheNextScanSkipsIt() = withStore { store, _ ->
        store.queue(queued())
        store.confirm(confirmed())

        assertTrue(store.isImported("hash-1"), "the next scan would read the confirmed slip again")
        assertNull(store.queuedPictureFor("hash-1"))
    }

    @Test
    fun aConfirmedSlipIsFiledAtTheMomentItWasConfirmed() = withStore { store, database ->
        store.queue(queued())
        store.confirm(confirmed())

        assertEquals(CONFIRMED_AT, database.transactionDao().all().single().filedAt)
    }

    @Test
    fun aSlipTheImporterFilesIsFiledAtTheTimeOfItsRun() = withStore { store, database ->
        store.file(
            FiledSlip(
                id = "row-2",
                hash = "hash-2",
                read = SlipRead.Complete(
                    counterparty = MERCHANT,
                    amount = Satang(6_500),
                    occurredAtEpochMillis = SLIP_AT,
                    reference = "016230195028BQR06235",
                ),
                categoryId = "food",
                filedAtEpochMillis = RUN_AT,
            ),
        )

        assertEquals(RUN_AT, database.transactionDao().all().single().filedAt)
    }

    @Test
    fun aPaymentIsKnownByItsReferenceAmountAndTimeTogether() = withStore { store, _ ->
        store.queue(queued())
        store.confirm(confirmed().copy(reference = REFERENCE))

        assertTrue(store.isPaymentFiled(REFERENCE, Satang(15_500), SLIP_AT))
        assertFalse(store.isPaymentFiled(REFERENCE, Satang(15_600), SLIP_AT))
        assertFalse(store.isPaymentFiled(REFERENCE, Satang(15_500), SLIP_AT + 1))
    }

    @Test
    fun aConfirmedSlipKeepsTheSubCategoryTheReaderPicked() = withStore { store, database ->
        database.subCategoryDao().upsert(SubCategoryEntity(id = "coffee", categoryId = "food", name = "Coffee"))
        store.queue(queued())
        store.confirm(confirmed().copy(subCategoryId = "coffee"))

        assertEquals("coffee", database.transactionDao().all().single().subCategoryId)
    }

    @Test
    fun aConfirmedSlipDropsASubCategoryFromAnotherCategory() = withStore { store, database ->
        database.subCategoryDao().upsert(SubCategoryEntity(id = "bts", categoryId = "transport", name = "BTS"))
        store.queue(queued())
        store.confirm(confirmed().copy(subCategoryId = "bts"))

        val saved = database.transactionDao().all().single()
        assertEquals("food", saved.categoryId)
        assertNull(saved.subCategoryId)
    }

    @Test
    fun anUndoneConfirmPutsTheSlipAndTheRuleItReplacedBack() = withStore { store, database ->
        val old = RuleEntity(id = "rule-0", counterparty = MERCHANT, categoryId = "groceries", createdAtEpochMillis = 1, displayName = "Lawson")
        database.ruleDao().insert(old)
        store.queue(queued())
        val waiting = database.queuedSlipDao().observeAll().first()

        val undo = store.confirm(confirmed())
        assertEquals("food", database.ruleDao().all().single().categoryId)
        undo()

        assertTrue(database.transactionDao().all().isEmpty())
        assertEquals(waiting, database.queuedSlipDao().observeAll().first())
        assertEquals(listOf(old), database.ruleDao().all())
        assertFalse(store.isImported("hash-1"))
    }

    @Test
    fun undoingTwoSlipsFromOneShopNewestFirstBringsTheFirstRuleBack() = withStore { store, database ->
        val old = RuleEntity(id = "rule-0", counterparty = MERCHANT, categoryId = "groceries", createdAtEpochMillis = 1)
        database.ruleDao().insert(old)
        store.queue(queued())
        store.queue(queued().copy(id = "picture-2", hash = "hash-2"))

        val first = store.confirm(confirmed())
        val second = store.confirm(confirmed().copy(transactionId = "row-2", ruleId = "rule-2", queuedSlipId = "picture-2"))
        second()
        first()

        assertEquals(listOf(old), database.ruleDao().all())
        assertEquals(2, database.queuedSlipDao().observeAll().first().size)
    }

    @Test
    fun aSavedRateIsTheNextRateForItsCurrency() = withStore { store, _ ->
        store.saveRate("MMK", Rate(138, 5))

        assertEquals(Rate(138, 5), store.rateFor("MMK"))
        assertNull(store.rateFor("USD"))
    }

    @Test
    fun pruningDropsOldEmptyRunsButKeepsRunsWithSlipsAndTheNewestSuccess() = withStore { store, database ->
        fun run(id: String, finished: Long, filed: Int = 0, thai: Int = 0) =
            ImportRun(id, finished - 1, finished, ImportOutcome.Success, slipsFound = filed + thai, failureReason = null, filed = filed, thaiSlips = thai)
        listOf(run("old-empty", 100), run("old-thai", 200, thai = 2), run("old-filed", 300, filed = 1), run("newest-empty", 400)).forEach {
            store.startRun(it)
            store.finishRun(it)
        }

        store.pruneEmptyRuns(beforeEpochMillis = 1_000)

        val left = database.importRunDao().observeRecent(10).first().map { it.id }.toSet()
        assertEquals(setOf("old-thai", "old-filed", "newest-empty"), left)
    }

    @Test
    fun aReferenceIsFoundInTheLedgerAndInToCheckButNotUnderItsOwnPicture() = withStore { store, _ ->
        store.queue(queued().copy(reference = REFERENCE))

        assertTrue(store.isReferenceQueued(REFERENCE, hash = "another"))
        assertFalse(store.isReferenceQueued(REFERENCE, hash = "hash-1"))
        assertFalse(store.isReferenceFiled(REFERENCE))

        store.confirm(confirmed().copy(reference = REFERENCE))

        assertTrue(store.isReferenceFiled(REFERENCE))
        assertFalse(store.isReferenceQueued(REFERENCE, hash = "another"))
    }

    @Test
    fun aQueuedSlipWithNoAmountIsFoundByAnotherCopyOfItsPayment() = withStore { store, _ ->
        store.queue(queued().copy(id = "clear", hash = "hash-2", reference = REFERENCE, amount = Satang(15_500)))
        assertNull(store.queuedWithoutAmount(REFERENCE, hash = "another"), "this one read its amount")

        store.queue(queued().copy(reference = REFERENCE))

        assertEquals(queued().id, store.queuedWithoutAmount(REFERENCE, hash = "another"))
        assertNull(store.queuedWithoutAmount(REFERENCE, hash = "hash-1"))
    }

    @Test
    fun aSlipWithNoShopButAnAmountIsStillThereAfterSevenDays() = withStore { store, database ->
        store.queue(queued().copy(counterparty = "", reason = ReviewReason.NewMerchant))

        store.expireEvidenceOlderThan(Long.MAX_VALUE)

        assertEquals(1, database.queuedSlipDao().observeAll().first().size)
    }

    private fun withStore(test: suspend (RoomImportStore, PtutDatabase) -> Unit): TestResult = runTest {
        val database = Room.inMemoryDatabaseBuilder<PtutDatabase>().openPtutDatabase()
        val store = RoomImportStore(
            transactionDao = database.transactionDao(),
            importedSlipDao = database.importedSlipDao(),
            queuedSlipDao = database.queuedSlipDao(),
            importRunDao = database.importRunDao(),
            ruleDao = database.ruleDao(),
            slipConfirmationDao = database.slipConfirmationDao(),
            sharedDao = database.sharedDao(),
        )
        try {
            test(store, database)
        } finally {
            database.close()
        }
    }

    private fun queued() = QueuedSlipEntry(
        id = "picture-1",
        hash = "hash-1",
        counterparty = MERCHANT,
        amount = null,
        occurredAtEpochMillis = SLIP_AT,
        reference = null,
        capturedAtEpochMillis = SLIP_AT,
        reason = ReviewReason.AmountUnclear,
    )

    private fun confirmed() = ConfirmedSlip(
        transactionId = "row-1",
        ruleId = "rule-1",
        queuedSlipId = "picture-1",
        counterparty = MERCHANT,
        categoryId = "food",
        amount = Satang(15_500),
        occurredAtEpochMillis = SLIP_AT,
        reference = null,
        confirmedAtEpochMillis = CONFIRMED_AT,
    )

    private companion object {
        const val MERCHANT = "LAWSON108_P3793 THE LIVIN"
        const val REFERENCE = "016200000007AQR00007"
        const val SLIP_AT = 1_755_000_000_000L
        const val CONFIRMED_AT = 1_759_560_000_000L
        const val RUN_AT = 1_759_563_600_000L
    }
}
