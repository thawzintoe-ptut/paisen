package com.ptut.expense.data.repository

import androidx.room.Room
import com.ptut.expense.data.local.PtutDatabase
import com.ptut.expense.data.local.entity.RuleEntity
import com.ptut.expense.data.local.openPtutDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class RoomRuleRepositoryTest {

    private val rule = RuleEntity("r1", "NOISE 7", "savings", createdAtEpochMillis = 5, displayName = "Gold shop", direction = "Saving")

    @Test
    fun aForgottenRuleComesBackWholeUnderItsOwnId() = withRules { rules, database ->
        val held = rules.rules.first { it.isNotEmpty() }.single()

        rules.forget("r1")
        rules.restore(held)

        assertEquals(listOf(rule), database.ruleDao().all())
    }

    @Test
    fun aRuleMadeSinceKeepsItsPlace() = withRules { rules, database ->
        val held = rules.rules.first { it.isNotEmpty() }.single()
        val newer = rule.copy(id = "r2", createdAtEpochMillis = 9)

        rules.forget("r1")
        database.ruleDao().insert(newer)
        rules.restore(held)

        assertEquals(listOf(newer), database.ruleDao().all())
    }

    private fun withRules(test: suspend (RoomRuleRepository, PtutDatabase) -> Unit) = runTest {
        val database = Room.inMemoryDatabaseBuilder<PtutDatabase>().openPtutDatabase()
        // Stopped before the close, as in SharedExpenseWriteTest: the always-on read must not query a closed database.
        val reads = CoroutineScope(backgroundScope.coroutineContext + Job())
        try {
            database.ruleDao().insert(rule)
            test(RoomRuleRepository(database.ruleDao(), reads), database)
        } finally {
            reads.coroutineContext.job.cancelAndJoin()
            database.close()
        }
    }
}
