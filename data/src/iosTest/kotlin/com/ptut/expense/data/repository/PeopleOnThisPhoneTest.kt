package com.ptut.expense.data.repository

import androidx.room.Room
import com.ptut.expense.data.local.PtutDatabase
import com.ptut.expense.data.local.entity.PersonMatchEntity
import com.ptut.expense.data.local.openPtutDatabase
import com.ptut.expense.domain.shared.PersonMatch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** Who is joined or hidden, against a real engine: kept over a restart and in a backup. */
class PeopleOnThisPhoneTest {

    @Test
    fun aPairAnsweredTheOtherWayRoundTakesTheNewAnswer() = withDatabase { database ->
        val people = shared(database)
        people.savePersonMatches(listOf(PersonMatch("snow", "aye", same = true)))
        people.savePersonMatches(listOf(PersonMatch("aye", "snow", same = false)))

        val read = shared(database).snapshot.first { it.personMatches.isNotEmpty() }
        assertEquals(listOf(PersonMatch("aye", "snow", same = false)), read.personMatches)
    }

    @Test
    fun aHiddenPersonStaysHiddenUntilShownAgain() = withDatabase { database ->
        val people = shared(database)
        people.hidePerson("aye")
        people.hidePerson("snow")
        assertEquals(setOf("aye", "snow"), shared(database).snapshot.first { it.hiddenPeople.size == 2 }.hiddenPeople.keys)

        people.showPeople(listOf("aye"))

        assertEquals(setOf("snow"), shared(database).snapshot.first { it.read && it.hiddenPeople.size < 2 }.hiddenPeople.keys)
    }

    @Test
    fun aBackupBringsJoinedAndHiddenPeopleBackAndKeepsThisPhonesOwnAnswer() = withDatabase { database ->
        val people = shared(database)
        people.savePersonMatches(listOf(PersonMatch("aye", "snow", same = true), PersonMatch("bo", "bob", same = true)))
        people.hidePerson("aye")
        val file = archive(database).export()

        val other = Room.inMemoryDatabaseBuilder<PtutDatabase>().openPtutDatabase()
        try {
            other.sharedDao().savePersonMatches(listOf(PersonMatchEntity("bo", "bob", same = false)))
            archive(other).restore(file)

            assertEquals(mapOf("aye" to true, "bo" to false), other.sharedDao().personMatches().associate { it.one to it.same })
            assertEquals(database.sharedDao().hiddenPeople(), other.sharedDao().hiddenPeople())
        } finally {
            other.close()
        }
    }

    private fun archive(database: PtutDatabase) = RoomLedgerArchive(
        transactionDao = database.transactionDao(),
        categoryDao = database.categoryDao(),
        mergeDao = database.ledgerMergeDao(),
        sharedDao = database.sharedDao(),
    )

    private lateinit var reads: CoroutineScope

    private fun shared(database: PtutDatabase): RoomSharedRepository {
        val ledger = RoomLedgerRepository(
            transactionDao = database.transactionDao(),
            queuedSlipDao = database.queuedSlipDao(),
            importRunDao = database.importRunDao(),
            scope = reads,
        )
        return RoomSharedRepository(dao = database.sharedDao(), transactionDao = database.transactionDao(), ledger = ledger, scope = reads)
    }

    private fun withDatabase(test: suspend TestScope.(PtutDatabase) -> Unit): TestResult = runTest {
        val database = Room.inMemoryDatabaseBuilder<PtutDatabase>().openPtutDatabase()
        // Its own scope, stopped before the close: a query on a closed database is a segfault on iOS.
        reads = CoroutineScope(backgroundScope.coroutineContext + Job())
        try {
            test(database)
        } finally {
            reads.coroutineContext.job.cancelAndJoin()
            database.close()
        }
    }
}
