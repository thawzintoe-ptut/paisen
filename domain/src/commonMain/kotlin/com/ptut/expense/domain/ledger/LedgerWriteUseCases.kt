package com.ptut.expense.domain.ledger

import com.ptut.expense.domain.Category
import com.ptut.expense.domain.Direction
import com.ptut.expense.domain.Transaction
import com.ptut.expense.domain.TransactionDraft
import com.ptut.expense.domain.TransactionEdit
import com.ptut.expense.domain.asEdit
import com.ptut.expense.domain.filedUnder
import com.ptut.expense.domain.rules.BuiltInShops
import com.ptut.expense.domain.rules.RuleRepository
import com.ptut.expense.domain.runSuspendCatching
import com.ptut.expense.domain.shared.Rate
import com.ptut.expense.domain.shared.SharedRepository
import com.ptut.expense.domain.shared.TitleChange
import com.ptut.expense.domain.shared.groupHolding
import com.ptut.expense.domain.shared.sharedExpenseOf
import com.ptut.expense.domain.usage.UsageEvent
import com.ptut.expense.domain.usage.UsageLog
import kotlin.time.Clock

/** #33: the rate a currency was last saved at, or null with none saved or no book in this build. */
class GetLastRateUseCase(private val rates: RateBook? = null) {
    suspend operator fun invoke(currency: String): Rate? = rates?.lastRate(currency)
}

/**
 * FR-14: a typed row; a foreign amount's rate then becomes the currency's last rate, and a failed rate save costs only
 * the next guess. A row that fails to write throws, since every reason is a bug or a disk failure.
 */
class RecordTransactionUseCase(
    private val ledger: LedgerRepository,
    private val rates: RateBook? = null,
) {
    /** The new row's id, for [UndoRecordTransactionUseCase]. */
    suspend operator fun invoke(draft: TransactionDraft): String {
        val id = ledger.record(draft)
        draft.foreign?.let { foreign -> runSuspendCatching { rates?.saveRate(foreign.currency, foreign.rate) } }
        return id
    }
}

/** Undo on a save just made. The row is seconds old, so no shared group can hold it yet. */
class UndoRecordTransactionUseCase(private val ledger: LedgerRepository) {
    suspend operator fun invoke(transactionId: String) = ledger.delete(transactionId)
}

/**
 * A corrected row. O4: the change flows one way, from History to its shared copy; the edit is
 * already durable, so a copy that cannot follow now does not undo it.
 */
class EditTransactionUseCase(
    private val ledger: LedgerRepository,
    private val shared: SharedRepository? = null,
    private val rules: RuleRepository? = null,
    private val clock: Clock = Clock.System,
    private val usage: UsageLog = UsageLog.None,
) {
    /** [categories] in the table's language, so a shared copy named after its old category takes the new one's name. */
    suspend operator fun invoke(record: Transaction, edit: TransactionEdit, categories: List<Category>) {
        val filed = record.direction.filedUnder(categories.firstOrNull { it.id == edit.categoryId })
        if (filed != record.direction) ledger.applyEdit(record.id, edit, filed) else ledger.applyEdit(record.id, edit)
        runSuspendCatching { shared?.followTransaction(record.id, before = record.asEdit(), titleChange = titleChange(record.categoryId, edit.categoryId, categories)) }
        teachShop(record, edit, filed)
    }

    /** #146: a row the built-in shop list filed, moved to another category, makes the move the shop's rule. */
    private suspend fun teachShop(record: Transaction, edit: TransactionEdit, filed: Direction) {
        val shop = record.counterparty ?: return
        val category = edit.categoryId ?: return
        if (record.ruleId?.startsWith(BuiltInShops.ID_PREFIX) != true || category == record.categoryId || filed != Direction.Expense) return
        runSuspendCatching { rules?.remember(shop, category, clock.now().toEpochMilliseconds()) }
        usage.log(UsageEvent.ListedShopRefiled)
    }

    /** The old and new category names, for a shared copy whose title was only the old name. Null when the category stayed. */
    private fun titleChange(before: String?, after: String?, categories: List<Category>): TitleChange? {
        if (before == after) return null
        val from = categories.firstOrNull { it.id == before }?.name ?: return null
        val to = categories.firstOrNull { it.id == after }?.name ?: return null
        return TitleChange(from, to)
    }
}

/** What a delete did, so its Undo can put back exactly that: the row, and the group copy and its link. */
data class DeleteReceipt(
    val row: Transaction,
    /** The shared expense this row was, or null when it was not shared. */
    val sharedExpenseId: String?,
    /** True when the group's copy went too. */
    val removedShared: Boolean,
    val groupName: String?,
)

/**
 * FR-21: deletes now and offers the row back. #186: [alsoRemoveShared] removes the group's copy too, else only the
 * link goes; a copy that will not go does not fail the delete, since the row is already gone.
 */
class DeleteTransactionUseCase(
    private val ledger: LedgerRepository,
    private val shared: SharedRepository? = null,
) {
    suspend operator fun invoke(row: Transaction, alsoRemoveShared: Boolean): DeleteReceipt {
        // One read, so the expense and its group come from the same snapshot.
        val groups = shared?.snapshot?.value
        val expense = groups?.sharedExpenseOf(row.id)
        val group = groups?.groupHolding(row.id)
        ledger.delete(row.id)
        val removed = shared != null && expense != null && alsoRemoveShared && runSuspendCatching { shared.removeExpense(expense.id) }.isSuccess
        return DeleteReceipt(row, expense?.id, removed, group?.name)
    }
}

/** What a swipe on a list row did. */
sealed interface ListDelete {
    data class Deleted(val receipt: DeleteReceipt) : ListDelete

    /** The row is in a shared group: whether its copy goes too is asked on the record (#186). */
    data object AskOnRecord : ListDelete

    /** Already gone; nothing was deleted. */
    data object Gone : ListDelete
}

/**
 * A swipe on a History or Home row. A row of its own goes at once and Undo brings it back; a shared
 * row is never deleted from the list, because only the record asks about the group's copy.
 */
class DeleteFromListUseCase(
    private val ledger: LedgerRepository,
    private val shared: SharedRepository? = null,
    private val delete: DeleteTransactionUseCase,
) {
    suspend operator fun invoke(transactionId: String): ListDelete {
        val row = ledger.allTransactions.value.rowWithId(transactionId) ?: return ListDelete.Gone
        if (shared?.snapshot?.value?.sharedExpenseOf(transactionId) != null) return ListDelete.AskOnRecord
        return ListDelete.Deleted(delete(row, alsoRemoveShared = false))
    }
}

/** Undo of [DeleteTransactionUseCase]: the row comes back, then the group copy it removed and the link. */
class UndoDeleteTransactionUseCase(
    private val ledger: LedgerRepository,
    private val shared: SharedRepository? = null,
) {
    suspend operator fun invoke(receipt: DeleteReceipt) {
        ledger.restore(receipt.row)
        val expenseId = receipt.sharedExpenseId ?: return
        if (receipt.removedShared) shared?.restoreExpense(expenseId)
        shared?.relink(expenseId, receipt.row.id)
    }
}
