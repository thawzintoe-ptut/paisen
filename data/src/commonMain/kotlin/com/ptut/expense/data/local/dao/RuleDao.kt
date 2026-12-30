package com.ptut.expense.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.ptut.expense.data.local.entity.RuleEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface RuleDao {
    @Query("SELECT * FROM rule ORDER BY counterparty")
    fun observeAll(): Flow<List<RuleEntity>>

    /** The importer reads the table once per run rather than holding a subscription open. */
    @Query("SELECT * FROM rule")
    suspend fun all(): List<RuleEntity>

    /**
     * FR-12 with the count the screen needs, derived rather than stored — a counter column drifts
     * the first time a transaction is deleted, and this is the figure the reader uses to judge how
     * much filing a rule is doing.
     */
    @Query(
        """
        SELECT r.id AS id, r.counterparty AS counterparty, r.categoryId AS categoryId,
               (SELECT COUNT(*) FROM transactions t WHERE t.counterparty = r.counterparty) AS slipCount,
               r.createdAtEpochMillis AS createdAtEpochMillis,
               (SELECT COUNT(*) FROM transactions t WHERE t.ruleId = r.id) AS filedByRule,
               r.displayName AS displayName, r.direction AS direction
        FROM rule r
        ORDER BY r.counterparty
        """,
    )
    fun observeRemembered(): Flow<List<RememberedMerchantRow>>

    /**
     * FR-13: the category of later slips only. No transaction is touched. Money out follows the new
     * category into or out of saving; OR REPLACE drops the payee's other money-out rule it would clash with.
     */
    @Query(
        """
        UPDATE OR REPLACE rule SET categoryId = :categoryId,
            direction = CASE
                WHEN direction = 'Income' THEN 'Income'
                WHEN (SELECT direction FROM category WHERE id = :categoryId) = 'Saving' THEN 'Saving'
                ELSE 'Expense'
            END
        WHERE id = :id
        """,
    )
    suspend fun recategorise(id: String, categoryId: String)

    /** The merchant's history stays filed; it is simply asked about again next time. */
    @Query("DELETE FROM rule WHERE id = :id")
    suspend fun forget(id: String)

    /** #146: a rule the reader made by moving a row; IGNORE keeps a rule the shop already has. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(rule: RuleEntity)

    /** The shown name only. The key, and so which slips the rule files, stays as it was. */
    @Query("UPDATE rule SET displayName = :displayName WHERE id = :id")
    suspend fun rename(id: String, displayName: String?)
}

/** The shape [RuleDao.observeRemembered] projects. Not a table — the count has nowhere to live. */
data class RememberedMerchantRow(
    val id: String,
    val counterparty: String,
    val categoryId: String,
    val slipCount: Int,
    val createdAtEpochMillis: Long,
    val filedByRule: Int,
    val displayName: String? = null,
    val direction: String,
)
