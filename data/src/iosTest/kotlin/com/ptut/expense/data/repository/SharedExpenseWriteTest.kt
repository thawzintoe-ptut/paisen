package com.ptut.expense.data.repository

import androidx.room.Room
import com.ptut.expense.data.local.PtutDatabase
import com.ptut.expense.data.local.openPtutDatabase
import com.ptut.expense.domain.shared.ExpenseDraft
import com.ptut.expense.domain.shared.GroupType
import com.ptut.expense.domain.shared.NewMember
import com.ptut.expense.domain.shared.SplitMode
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

/**
 * #48 against a real engine: "you paid" writes your own transaction only when the group counts in
 * the ledger's home. The home stays baht here, so a kyat group writes none: K9,000 is not ฿9,000.
 */
class SharedExpenseWriteTest {

    @Test
    fun youPaidInAKyatGroupWithABahtHomeWritesNoOwnTransaction() = withShared { shared, database ->
        val groupId = shared.createGroup("Yangon trip", GroupType.Trip, "work", listOf(NewMember("Aye")), currency = "MMK")

        shared.saveExpense(shared.youPaidDinner(groupId))

        assertTrue(database.transactionDao().all().isEmpty(), "a kyat amount reached the baht ledger")
    }

    @Test
    fun youPaidInABahtGroupWritesYourOwnTransaction() = withShared { shared, database ->
        val groupId = shared.createGroup("Flat 12", GroupType.Flat, "home", listOf(NewMember("Aye")), currency = "THB")

        shared.saveExpense(shared.youPaidDinner(groupId))

        assertEquals(9_000L, database.transactionDao().all().single().amountMinor)
    }

    @Test
    fun editingABillLeavesTheTransactionYouDeletedDeleted() = withShared { shared, database ->
        val groupId = shared.createGroup("Flat 12", GroupType.Flat, "home", listOf(NewMember("Aye")), currency = "THB")
        val dinner = shared.youPaidDinner(groupId)
        val expenseId = shared.saveExpense(dinner)
        database.transactionDao().deleteById(database.transactionDao().all().single().id)

        shared.saveExpense(dinner.copy(expenseId = expenseId, description = "Late dinner"))

        assertTrue(database.transactionDao().all().isEmpty(), "the deleted purchase came back")
    }

    @Test
    fun aBillAFriendPaidWritesYourTransactionOnceYouAreThePayer() = withShared { shared, database ->
        val groupId = shared.createGroup("Flat 12", GroupType.Flat, "home", listOf(NewMember("Aye")), currency = "THB")
        val dinner = shared.youPaidDinner(groupId)
        val aye = dinner.weights.keys.first { it != dinner.payerMemberId }
        val expenseId = shared.saveExpense(dinner.copy(payerMemberId = aye))

        shared.saveExpense(dinner.copy(expenseId = expenseId))

        assertEquals(9_000L, database.transactionDao().all().single().amountMinor)
    }

    @Test
    fun aBillSavedWithNoCategoryWritesYourTransactionOnceItHasOne() = withShared { shared, database ->
        val groupId = shared.createGroup("Flat 12", GroupType.Flat, "home", listOf(NewMember("Aye")), currency = "THB")
        val dinner = shared.youPaidDinner(groupId)
        val expenseId = shared.saveExpense(dinner.copy(categoryId = null))

        shared.saveExpense(dinner.copy(expenseId = expenseId))

        assertEquals(9_000L, database.transactionDao().all().single().amountMinor)
    }

    /** Aye's phone says you paid, so nothing was written here for you to delete. */
    @Test
    fun aBillAnotherPhoneSaysYouPaidWritesYourTransactionWhenYouEditIt() = withShared { shared, database ->
        val groupId = shared.createGroup("Flat 12", GroupType.Flat, "home", listOf(NewMember("Aye")), currency = "THB")
        val dinner = shared.youPaidDinner(groupId)
        val aye = dinner.weights.keys.first { it != dinner.payerMemberId }
        val expenseId = shared.saveExpense(dinner.copy(payerMemberId = aye))
        val dao = database.sharedDao()
        val first = dao.latestVersion(expenseId)!!
        dao.receiveVersion(
            first.copy(versionId = "aye-v2", version = 2, payerMemberId = dinner.payerMemberId, authorMemberId = aye, createdAtEpochMillis = first.createdAtEpochMillis + 1),
            dao.sharesOf(first.versionId).map { it.copy(versionId = "aye-v2") },
        )

        shared.saveExpense(dinner.copy(expenseId = expenseId))

        assertEquals(9_000L, database.transactionDao().all().single().amountMinor)
    }

    @Test
    fun aNameTypedAgainIsThePersonYouAlreadyHave() = withShared { shared, database ->
        shared.createGroup("Flat 12", GroupType.Flat, "home", listOf(NewMember("Tom")), currency = "THB")

        shared.createGroup("Yangon trip", GroupType.Trip, "work", listOf(NewMember(" tom ")), currency = "THB")

        val tom = database.sharedDao().people().single()
        assertEquals("Tom", tom.name)
        assertEquals(2, database.sharedDao().membersOfPerson(tom.id).size)
    }

    /** Someone taken off the People list stays off it, so the name starts again. */
    @Test
    fun aNameOnlyAnArchivedPersonHadIsSomeoneNew() = withShared { shared, database ->
        shared.createGroup("Flat 12", GroupType.Flat, "home", listOf(NewMember("Tom")), currency = "THB")
        database.sharedDao().setPersonArchived(database.sharedDao().people().single().id, archived = true)

        shared.createGroup("Yangon trip", GroupType.Trip, "work", listOf(NewMember("Tom")), currency = "THB")

        assertEquals(listOf(false, true), database.sharedDao().people().map { it.archived }.sorted())
    }

    @Test
    fun aSecondTomAddedToTomsOwnGroupIsSomeoneElse() = withShared { shared, database ->
        val groupId = shared.createGroup("Flat 12", GroupType.Flat, "home", listOf(NewMember("Tom")), currency = "THB")

        shared.addMembers(groupId, listOf(NewMember("Tom")))

        assertEquals(2, database.sharedDao().membersOf(groupId).mapNotNull { it.personId }.distinct().size)
    }

    /** A dinner in the group's own money, paid by this phone's member and split equally. */
    private suspend fun RoomSharedRepository.youPaidDinner(groupId: String): ExpenseDraft {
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

    private fun withShared(test: suspend (RoomSharedRepository, PtutDatabase) -> Unit): TestResult = runTest {
        val database = Room.inMemoryDatabaseBuilder<PtutDatabase>().openPtutDatabase()
        // Its own scope, stopped before the close: the always-on reads must not query a closed
        // database, which on iOS is a segfault rather than an exception.
        val reads = CoroutineScope(backgroundScope.coroutineContext + Job())
        val ledger = RoomLedgerRepository(
            transactionDao = database.transactionDao(),
            queuedSlipDao = database.queuedSlipDao(),
            importRunDao = database.importRunDao(),
            scope = reads,
        )
        val shared = RoomSharedRepository(dao = database.sharedDao(), transactionDao = database.transactionDao(), ledger = ledger, scope = reads)
        try {
            test(shared, database)
        } finally {
            reads.coroutineContext.job.cancelAndJoin()
            database.close()
        }
    }
}
