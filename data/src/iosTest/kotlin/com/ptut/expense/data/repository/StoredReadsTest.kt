package com.ptut.expense.data.repository

import androidx.room.Room
import com.ptut.expense.data.local.PtutDatabase
import com.ptut.expense.data.local.entity.SubCategoryEntity
import com.ptut.expense.data.local.openPtutDatabase
import com.ptut.expense.domain.shared.ExpenseDraft
import com.ptut.expense.domain.shared.GroupType
import com.ptut.expense.domain.shared.NewMember
import com.ptut.expense.domain.shared.SplitMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.job
import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Reads asked for in a process that has only just started, before any StateFlow holds a row. */
class StoredReadsTest {

    @Test
    fun storedCategoriesAreReadBeforeTheFlowsAnswer() = withDatabase { database, reads ->
        database.subCategoryDao().upsert(SubCategoryEntity(id = "coffee", categoryId = "food", name = "Coffee"))
        val repository = RoomCategoryRepository(
            categoryDao = database.categoryDao(),
            subCategoryDao = database.subCategoryDao(),
            scope = reads,
            language = flowOf(Unit),
            seedNames = { mapOf("food" to "Food & drink") },
        )

        val stored = repository.stored()

        assertEquals("Food & drink", stored.categories.single { it.id == "food" }.name)
        assertEquals(listOf("Coffee"), stored.subCategories.filter { it.id == "coffee" }.map { it.name })
    }

    @Test
    fun aSharedRowIsKnownBeforeTheSnapshotAnswers() = withDatabase { database, reads ->
        val writer = shared(database, reads)
        val expenseId = writer.saveExpense(writer.youPaidDinner())
        val row = database.transactionDao().all().single().id

        assertTrue(shared(database, reads).isShared(row))
        assertFalse(shared(database, reads).isShared("another row"))

        writer.removeExpense(expenseId)
        assertFalse(shared(database, reads).isShared(row), "a removed bill no longer holds the row")
    }

    private suspend fun RoomSharedRepository.youPaidDinner(): ExpenseDraft {
        val groupId = createGroup("Flat 12", GroupType.Flat, "home", listOf(NewMember("Aye")), currency = "THB")
        val group = snapshot.first { it.group(groupId)?.members?.size == 2 }.group(groupId)!!
        return ExpenseDraft(
            expenseId = null,
            groupId = groupId,
            description = "Dinner",
            occurredAtEpochMillis = 0,
            categoryId = "food",
            subCategoryId = null,
            note = null,
            currency = group.currency,
            amountMinor = 9_000,
            rate = null,
            payerMemberId = group.meMemberId!!,
            splitMode = SplitMode.Equally,
            weights = group.members.associate { it.id to 1L },
        )
    }

    private fun shared(database: PtutDatabase, reads: CoroutineScope) = RoomSharedRepository(
        dao = database.sharedDao(),
        transactionDao = database.transactionDao(),
        ledger = RoomLedgerRepository(
            transactionDao = database.transactionDao(),
            queuedSlipDao = database.queuedSlipDao(),
            importRunDao = database.importRunDao(),
            scope = reads,
        ),
        scope = reads,
    )

    private fun withDatabase(test: suspend (PtutDatabase, CoroutineScope) -> Unit): TestResult = runTest {
        val database = Room.inMemoryDatabaseBuilder<PtutDatabase>().openPtutDatabase()
        // Stopped before the close, as in SharedExpenseWriteTest: a closed database is a segfault on iOS.
        val reads = CoroutineScope(backgroundScope.coroutineContext + Job())
        try {
            test(database, reads)
        } finally {
            reads.coroutineContext.job.cancelAndJoin()
            database.close()
        }
    }
}
