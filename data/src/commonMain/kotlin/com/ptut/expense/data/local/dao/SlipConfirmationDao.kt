package com.ptut.expense.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.ptut.expense.data.local.entity.ImportedSlipEntity
import com.ptut.expense.data.local.entity.QueuedSlipEntity
import com.ptut.expense.data.local.entity.RuleEntity
import com.ptut.expense.data.local.entity.TransactionEntity

/**
 * The one operation that spans four tables: confirming a queued slip writes the transaction,
 * remembers the merchant, records the picture as read, and takes the slip off the queue.
 *
 * It is its own DAO because it is its own transaction. Split across the table DAOs, a
 * failure between two of them would leave a rule for a slip that was never filed, or a queue
 * entry for money already in the ledger — and the reader would have no way to tell which.
 */
@Dao
abstract class SlipConfirmationDao {

    /**
     * Aborts on a clash rather than ignoring. Both keys are ones this app mints, so a collision is
     * a bug — and an IGNORE here would drop the transaction while still clearing the queue row,
     * which reads to the person confirming as their money disappearing.
     */
    @Insert
    protected abstract suspend fun insertTransaction(row: TransactionEntity)

    /**
     * FR-12: one rule per merchant. Replacing rather than ignoring, because the category just
     * chosen is the reader's latest answer — an ignored insert would leave the rule filing
     * somewhere the note on screen promised it would not.
     */
    // #26: only the rule of the same direction; a person you pay keeps that rule when they pay you.
    // Money out and saving are one side: a payee keeps one rule across them.
    @Query(
        """
        DELETE FROM rule WHERE counterparty = :counterparty AND (
            direction = :direction OR (:direction IN ('Expense', 'Saving') AND direction IN ('Expense', 'Saving'))
        )
        """,
    )
    protected abstract suspend fun clearRuleFor(counterparty: String, direction: String)

    /** The rules [clearRuleFor] is about to replace, kept for Undo. */
    @Query(
        """
        SELECT * FROM rule WHERE counterparty = :counterparty AND (
            direction = :direction OR (:direction IN ('Expense', 'Saving') AND direction IN ('Expense', 'Saving'))
        )
        """,
    )
    protected abstract suspend fun rulesFor(counterparty: String, direction: String): List<RuleEntity>

    @Insert
    protected abstract suspend fun insertRule(row: RuleEntity)

    @Query("SELECT * FROM queued_slip WHERE id = :id")
    protected abstract suspend fun queuedSlip(id: String): QueuedSlipEntity?

    /**
     * Neither platform may delete a picture K PLUS wrote, so the next scan meets this one again,
     * and the hash is the only thing that tells it the reader already answered.
     */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    protected abstract suspend fun recordAsRead(row: ImportedSlipEntity): Long

    @Query("DELETE FROM queued_slip WHERE id = :id")
    protected abstract suspend fun removeFromQueue(id: String)

    @Query("DELETE FROM transactions WHERE id = :id")
    protected abstract suspend fun removeTransaction(id: String)

    @Query("DELETE FROM rule WHERE id = :id")
    protected abstract suspend fun removeRule(id: String)

    @Query("DELETE FROM imported_slip WHERE hash = :hash")
    protected abstract suspend fun forgetAsRead(hash: String)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    protected abstract suspend fun putBackInQueue(row: QueuedSlipEntity)

    /** [rule] is null for a slip that read no shop: there is nothing to remember it by (#113). */
    @Transaction
    open suspend fun confirm(
        transaction: TransactionEntity,
        rule: RuleEntity?,
        queuedSlipId: String,
    ): SlipConfirmationReceipt {
        insertTransaction(transaction)
        val replaced = if (rule != null) rulesFor(rule.counterparty, rule.direction) else emptyList()
        if (rule != null) {
            clearRuleFor(rule.counterparty, rule.direction)
            insertRule(rule)
        }
        val slip = queuedSlip(queuedSlipId)
        val newHash = slip?.slipHash?.takeIf { hash ->
            recordAsRead(
                ImportedSlipEntity(
                    hash = hash,
                    importedAtEpochMillis = transaction.occurredAtEpochMillis,
                ),
            ) != IGNORED
        }
        removeFromQueue(queuedSlipId)
        return SlipConfirmationReceipt(transaction.id, rule?.id, replaced, slip, newHash)
    }

    /** Undo of [confirm]. A clash with a rule made since rolls all of it back, so the slip stays filed. */
    @Transaction
    open suspend fun undo(receipt: SlipConfirmationReceipt) {
        removeTransaction(receipt.transactionId)
        receipt.ruleId?.let { removeRule(it) }
        receipt.replacedRules.forEach { insertRule(it) }
        receipt.newHash?.let { forgetAsRead(it) }
        receipt.slip?.let { putBackInQueue(it) }
    }

    private companion object {
        /** What Room returns from an IGNORE insert that hit the index. */
        const val IGNORED = -1L
    }
}

/** What one confirm wrote and what it replaced, so [SlipConfirmationDao.undo] puts back exactly that. */
data class SlipConfirmationReceipt(
    val transactionId: String,
    val ruleId: String?,
    val replacedRules: List<RuleEntity>,
    val slip: QueuedSlipEntity?,
    /** Null when the picture was already known before this confirm, so Undo leaves it known. */
    val newHash: String?,
)
