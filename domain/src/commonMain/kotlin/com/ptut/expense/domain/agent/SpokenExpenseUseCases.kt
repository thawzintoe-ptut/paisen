package com.ptut.expense.domain.agent

import com.ptut.expense.agent.NormaliserSource
import com.ptut.expense.agent.ProposedAction
import com.ptut.expense.agent.SpokenExpense
import com.ptut.expense.agent.SpokenExpenseReader
import com.ptut.expense.agent.SpokenReading
import com.ptut.expense.domain.HomeTime
import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.TransactionDraft
import com.ptut.expense.domain.TransactionSource
import com.ptut.expense.domain.categories.CategoryRepository
import com.ptut.expense.domain.categories.StoredCategories
import com.ptut.expense.domain.isEdited
import com.ptut.expense.domain.ledger.LedgerRepository
import com.ptut.expense.domain.ledger.RecordTransactionUseCase
import com.ptut.expense.domain.ledger.UndoRecordTransactionUseCase
import com.ptut.expense.domain.runSuspendCatching
import com.ptut.expense.domain.shared.SharedRepository
import com.ptut.expense.domain.usage.UsageEvent
import com.ptut.expense.domain.usage.UsageKey
import com.ptut.expense.domain.usage.UsageLog
import com.ptut.expense.domain.usage.UsageSource
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

sealed interface SpokenExpenseResult {
    /** One per expense: said again within the same seconds, it keeps its notice, and a save takes the place of "finish this". */
    val noticeId: Int

    /** The same words had just been answered this way, so there is nothing new to tell. */
    val repeated: Boolean

    /** The row is written, on [day] when that is not today. */
    data class Saved(
        val transactionId: String,
        val amount: Satang,
        val categoryName: String,
        val day: LocalDate? = null,
        override val noticeId: Int,
        override val repeated: Boolean = false,
    ) : SpokenExpenseResult

    /** Nothing was written. [action] fills the Add sheet, whose SAVE writes it. */
    data class NeedsSheet(
        val action: ProposedAction.AddTransaction,
        override val noticeId: Int,
        override val repeated: Boolean = false,
        val writeFailed: Boolean = false,
    ) : SpokenExpenseResult
}

/**
 * An expense said to an assistant, saved with nobody looking when [SpokenExpenseReader] finds it clear. One holder for
 * the app: an assistant that heard no answer asks again, and the same words within [REPEAT_WITHIN] are one row.
 */
class SaveSpokenExpenseUseCase(
    private val normaliser: NormaliserSource,
    private val categories: CategoryRepository,
    private val ledger: LedgerRepository,
    private val record: RecordTransactionUseCase,
    /** The switch is on and first run is over. */
    private val savesDirectly: () -> Boolean,
    private val usage: UsageLog = UsageLog.None,
    private val now: () -> Instant = Clock.System::now,
    private val reader: SpokenExpenseReader = SpokenExpenseReader(),
) {
    private val lock = Mutex()
    private var answered = emptyList<Answered>()

    suspend operator fun invoke(spoken: SpokenExpense): SpokenExpenseResult = lock.withLock {
        answered = answered.filter { now() - it.at in Duration.ZERO..<REPEAT_WITHIN }
        val before = answered.lastOrNull { it.spoken == spoken }
        before?.savedAgain()?.let { return it }
        val noticeId = before?.result?.noticeId ?: newNoticeId()
        answer(spoken, noticeId, askedBefore = before?.result is SpokenExpenseResult.NeedsSheet)
    }

    private suspend fun answer(spoken: SpokenExpense, noticeId: Int, askedBefore: Boolean): SpokenExpenseResult {
        val stored = withTimeoutOrNull(CATEGORIES_WAIT) { runSuspendCatching { categories.stored() }.getOrNull() }
        val reading = reader.read(spoken, normaliser.get(), stored?.categories.orEmpty(), stored?.subCategories.orEmpty(), now())
        val action = reading.action.copy(source = UsageSource.GeminiSheet)
        val amount = action.amount
        val sheet = SpokenExpenseResult.NeedsSheet(action, noticeId, repeated = askedBefore)
        if (reading !is SpokenReading.Clear || amount == null || !savesDirectly()) return sheet.also { remember(spoken, it) }

        val said = action.said()
        answered.lastOrNull { it.said == said }?.savedAgain()?.let { return it }
        val draft = TransactionDraft(
            amount = amount,
            direction = action.direction,
            categoryId = reading.category.id,
            subCategoryId = action.subCategoryId,
            source = TransactionSource.Gemini,
            occurredAtEpochMillis = action.occurredAtEpochMillis,
            memo = action.memo,
        )
        val id = runSuspendCatching { record(draft) }.getOrElse { return sheet.copy(writeFailed = true).also { remember(spoken, it) } }
        usage.log(UsageEvent.ExpenseAdded, mapOf(UsageKey.Source to UsageSource.Gemini))
        return SpokenExpenseResult.Saved(id, amount, reading.category.name, said.day, noticeId).also { remember(spoken, it, said) }
    }

    private fun remember(spoken: SpokenExpense, result: SpokenExpenseResult, said: Said? = null) {
        answered = answered.filterNot { it.result.noticeId == result.noticeId } + Answered(spoken, said, result, now())
    }

    /** Null once the row is gone: an expense undone or deleted can be said again at once. */
    private suspend fun Answered.savedAgain(): SpokenExpenseResult.Saved? = (result as? SpokenExpenseResult.Saved)
        ?.takeIf { ledger.observeTransaction(it.transactionId).first() != null }
        ?.copy(repeated = true)

    /** The clock, so a later process gives out others, moved past one just given out. */
    private fun newNoticeId(): Int = generateSequence(now().toEpochMilliseconds().toInt()) { it + 1 }
        .first { id -> answered.none { it.result.noticeId == id } }

    /** An earlier day's row carries the time it was said, so the day alone is compared. "Coffee" is "coffee" said again. */
    private fun ProposedAction.AddTransaction.said() = Said(
        row = copy(occurredAtEpochMillis = null, memo = memo?.lowercase()),
        day = occurredAtEpochMillis?.let { Instant.fromEpochMilliseconds(it).toLocalDateTime(HomeTime).date },
    )

    private data class Said(val row: ProposedAction.AddTransaction, val day: LocalDate?)

    /** [said] only for a saved row: two unclear expenses can read the same and still be two. */
    private class Answered(val spoken: SpokenExpense, val said: Said?, val result: SpokenExpenseResult, val at: Instant)

    private companion object {
        val REPEAT_WITHIN = 10.seconds
    }
}

/** A sentence said to the quick settings tile, as the row to save. Null when a person should see it in the sheet first. */
class ReadSpokenSentenceUseCase(
    private val normaliser: NormaliserSource,
    private val stored: suspend () -> StoredCategories,
    private val savesDirectly: () -> Boolean,
    private val now: () -> Instant = Clock.System::now,
    private val reader: SpokenExpenseReader = SpokenExpenseReader(),
) {
    suspend operator fun invoke(sentence: String): ProposedAction.AddTransaction? {
        if (!savesDirectly()) return null
        val mine = categories() ?: return null
        return reader.readSentence(sentence, normaliser.get(), mine.categories, mine.subCategories, now())
    }

    /** Several expenses in one sentence. A person is always asked about these, so the switch for saving directly has no say. */
    suspend fun several(sentence: String): List<ProposedAction.AddTransaction>? {
        val mine = categories() ?: return null
        return reader.readSeveral(sentence, normaliser.get(), mine.categories, mine.subCategories, now())
    }

    private suspend fun categories(): StoredCategories? = withTimeoutOrNull(CATEGORIES_WAIT) { runSuspendCatching { stored() }.getOrNull() }
}

/** A process that has only just started may still be opening the table. */
private val CATEGORIES_WAIT = 3.seconds

enum class SpokenUndo {
    Removed,

    /** Edited or put in a group since, so it was left as it is. */
    Changed,
    Gone,
}

/** Undo from a notification, which can be tapped minutes later: [UndoRecordTransactionUseCase] for a row nobody has touched. */
class UndoSpokenExpenseUseCase(
    private val ledger: LedgerRepository,
    private val shared: SharedRepository?,
    private val undo: UndoRecordTransactionUseCase,
) {
    suspend operator fun invoke(transactionId: String): SpokenUndo = invoke(listOf(transactionId))

    /** Rows saved together: with one of them [SpokenUndo.Changed], all of them stay. */
    suspend operator fun invoke(transactionIds: List<String>): SpokenUndo {
        val rows = transactionIds.mapNotNull { ledger.observeTransaction(it).first() }
        if (rows.any { it.isEdited || shared?.isShared(it.id) == true }) return SpokenUndo.Changed
        rows.forEach { undo(it.id) }
        return if (rows.isEmpty()) SpokenUndo.Gone else SpokenUndo.Removed
    }
}
