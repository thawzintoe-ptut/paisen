package com.ptut.expense.domain.agent

import com.ptut.expense.agent.AgentEntry
import com.ptut.expense.agent.AgentLoop
import com.ptut.expense.agent.AgentOutcome
import com.ptut.expense.agent.AskAboutIt
import com.ptut.expense.agent.HeardIn
import com.ptut.expense.agent.ProposedAction
import com.ptut.expense.agent.ReadCall
import com.ptut.expense.agent.withoutOtherMoney
import com.ptut.expense.domain.Transaction
import com.ptut.expense.domain.ledger.LedgerRepository
import kotlinx.coroutines.flow.first

/** What one sentence said to the talking panel came to. Nothing is written or opened here. */
sealed interface TalkReading {
    /**
     * A new row, whose amount or category may still be missing. [clear] saves without a question; [said] is all it was
     * read from. [inOtherMoney], the amount was in kyat or dollars and is left out. [isAnswer], it is the row the open
     * question was about, with what was missing or wrong put right.
     */
    data class Add(
        val row: ProposedAction.AddTransaction,
        val said: String,
        val clear: Boolean,
        val inOtherMoney: Boolean = false,
        val isAnswer: Boolean = false,
    ) : TalkReading

    /** Two or more new rows, each of them clear. Still asked about: the cut between them is a guess. */
    data class Several(val rows: List<ProposedAction.AddTransaction>) : TalkReading

    /** About saved rows: one choice for each row that fits, or none. */
    data class Saved(val choices: List<ProposedAction.AboutSaved>) : TalkReading

    data class Question(val call: ReadCall) : TalkReading

    /** Another screen's job. */
    data class Elsewhere(val action: ProposedAction) : TalkReading

    /** "Change it", with no new value, about the new row a question is open about. */
    data object ChangeNew : TalkReading

    /** "Delete it" about that row, which is not saved yet. */
    data object DropNew : TalkReading

    data object NotRead : TalkReading
}

/** One sentence, or one language's hearing of it, and what it asks for. */
data class ReadSentence(val said: String, val reading: TalkReading)

/** Enough to act on or to ask about, not only a piece such as "85". */
val TalkReading.isWhole: Boolean get() = weight >= WHOLE

private val TalkReading.weight: Int
    get() = when (this) {
        is TalkReading.Add -> when {
            // Another language may have heard only the number.
            inOtherMoney -> OTHER_MONEY

            clear -> CLEAR

            row.isWhole() -> WHOLE

            else -> PIECE
        }

        is TalkReading.Several -> SEVERAL

        is TalkReading.Saved -> if (choices.isEmpty()) PIECE else CLEAR

        is TalkReading.Question, TalkReading.ChangeNew, TalkReading.DropNew -> CLEAR

        is TalkReading.Elsewhere -> WHOLE

        TalkReading.NotRead -> 0
    }

private const val OTHER_MONEY = 5
private const val SEVERAL = 4
private const val CLEAR = 3
private const val WHOLE = 2
private const val PIECE = 1

private fun ProposedAction.AddTransaction.isWhole(): Boolean = amount != null && categoryId != null

/** What the last question was about, for an answer such as "85" that means nothing without it. */
sealed interface Unfinished {
    data class NewRow(val row: ProposedAction.AddTransaction, val said: String) : Unfinished

    data class NewValue(val transactionId: String) : Unfinished

    /** A new row the person says is wrong. What they say next takes the place of that part of it. */
    data class WrongRow(val row: ProposedAction.AddTransaction) : Unfinished

    data class WrongChange(val change: ProposedAction.EditTransaction) : Unfinished

    data class WrongRows(val rows: List<ProposedAction.AddTransaction>) : Unfinished

    /** One of several saved rows, and which one is not said yet. */
    data object SomeSaved : Unfinished
}

/**
 * The same readers Quick add and the tile use, one sentence after another. `open` is what "it" means while a question
 * is open: `unfinished`, or what a yes or no was asked about, to which "85" alone is no answer.
 */
class ReadTalkUseCase(private val entry: AgentEntry, private val readClear: ReadSpokenSentenceUseCase, private val loop: AgentLoop) {
    suspend operator fun invoke(sentence: String, unfinished: Unfinished? = null, open: Unfinished? = unfinished, mayAskModel: Boolean = true): TalkReading {
        open?.let { readAboutIt(sentence, it) }?.let { return it }
        entry.savedChoices(sentence)?.let { return TalkReading.Saved(it) }
        val alone = readOtherMoney(sentence, mayAskModel)
            ?: readClear.several(sentence)?.let { return TalkReading.Several(it) }
            ?: readClear(sentence)?.let { TalkReading.Add(it, sentence, clear = true) }
            ?: readDay(sentence, unfinished)
            ?: readAny(sentence, mayAskModel)
        return when (unfinished) {
            null, is Unfinished.WrongRows, Unfinished.SomeSaved -> alone

            is Unfinished.NewRow -> if (alone is TalkReading.Add && !alone.row.isWhole()) alone.after(unfinished) else alone

            is Unfinished.WrongRow -> if (alone is TalkReading.Add) alone.inPlaceOf(unfinished.row) else alone

            is Unfinished.WrongChange -> entry.newValue(unfinished.change.transactionId, sentence)?.let { TalkReading.Saved(listOf(it.over(unfinished.change))) } ?: alone

            is Unfinished.NewValue -> when (alone) {
                is TalkReading.Question, is TalkReading.Elsewhere -> alone
                else -> entry.newValue(unfinished.transactionId, sentence)?.let { TalkReading.Saved(listOf(it)) } ?: TalkReading.NotRead
            }
        }
    }

    /** "Change it to 70" is about [open], not about the last expense saved. */
    private suspend fun readAboutIt(sentence: String, open: Unfinished): TalkReading? {
        val ask = entry.aboutIt(sentence) ?: return null
        val to = (ask as? AskAboutIt.Change)?.to
        val saved = when (open) {
            is Unfinished.NewValue -> open.transactionId
            is Unfinished.WrongChange -> open.change.transactionId
            is Unfinished.NewRow, is Unfinished.WrongRow, is Unfinished.WrongRows, Unfinished.SomeSaved -> null
        }
        return when {
            open == Unfinished.SomeSaved -> TalkReading.NotRead
            ask == AskAboutIt.Delete -> saved?.let { TalkReading.Saved(listOf(ProposedAction.DeleteTransaction(it, asks = true))) } ?: TalkReading.DropNew
            to == null -> saved?.let { TalkReading.Saved(listOf(ProposedAction.EditTransaction(it))) } ?: TalkReading.ChangeNew
            open is Unfinished.WrongRows -> TalkReading.NotRead
            else -> this(to, open, open = null, mayAskModel = false)
        }
    }

    /** "Yesterday" alone, which says something only about a row not saved yet. */
    private suspend fun readDay(sentence: String, unfinished: Unfinished?): TalkReading.Add? {
        if (unfinished !is Unfinished.NewRow && unfinished !is Unfinished.WrongRow) return null
        return entry.dayAlone(sentence)?.let { TalkReading.Add(ProposedAction.AddTransaction(occurredAtEpochMillis = it), sentence, clear = false) }
    }

    /** What "no, 70" makes of a question about [wrong], after its no. Null where that changes nothing in it. */
    suspend fun corrected(said: String, wrong: Unfinished): TalkReading? {
        val reading = this(said, wrong, mayAskModel = false)
        if (reading is TalkReading.Several) return reading.takeUnless { wrong is Unfinished.WrongRows && it.rows == wrong.rows }
        val changes = when (wrong) {
            is Unfinished.WrongRow -> reading is TalkReading.Add && reading.row != wrong.row

            // Any words could be a new note, "no, that is wrong", so only the rest counts.
            is Unfinished.WrongChange ->
                reading is TalkReading.Saved && reading.choices.singleOrNull().let { it is ProposedAction.EditTransaction && it.copy(memo = wrong.change.memo) != wrong.change }

            is Unfinished.WrongRows, is Unfinished.NewRow, is Unfinished.NewValue, Unfinished.SomeSaved -> false
        }
        return reading.takeIf { changes }
    }

    /** One sentence as several languages heard it, the surest first: the one that makes the most sense wins. */
    suspend fun best(heard: List<HeardIn>, unfinished: Unfinished? = null, open: Unfinished? = unfinished): ReadSentence {
        val read = heard.map { it to this(it.text, unfinished, open, mayAskModel = false) }
        val (hearing, reading) = read.maxBy { (_, reading) -> reading.weight }
        // The model is slow, and finds something to do in nonsense too: only the best hearing gets it.
        if (!reading.isWhole) return secondGuess(heard, reading, unfinished) ?: ReadSentence(hearing.text, this(hearing.text, unfinished, open))
        if (reading !is TalkReading.Add) return ReadSentence(hearing.text, reading)
        val others = read.filter { (other, _) -> other !== hearing }.map { (_, reading) -> reading }
        // "16" in one language and "60" or "delete it" in another: nothing may be saved without asking.
        val isDisputed = others.any { other -> if (other is TalkReading.Add) other.row.amount.let { it != null && it != reading.row.amount } else other.isWhole }
        val isAlone = others.none { it is TalkReading.Add && it.row.amount == reading.row.amount }
        val isSure = !isDisputed && !(isAlone && hearing.isInOtherLetters)
        return ReadSentence(hearing.text, if (isSure) reading else reading.copy(clear = false))
    }

    /**
     * "Coughy 60" may have been "coffee 60": the first other guess that is a whole new expense, to be asked about. A
     * change or a delete is never guessed at, and "taxi" with no amount is what people do say.
     */
    private suspend fun secondGuess(heard: List<HeardIn>, best: TalkReading, unfinished: Unfinished?): ReadSentence? {
        val mayBeMisheard = best == TalkReading.NotRead || (best is TalkReading.Add && best.row.amount != null)
        if (!mayBeMisheard) return null
        return heard.flatMap { it.others }.distinct().firstNotNullOfOrNull { guess ->
            when (val reading = this(guess, unfinished, mayAskModel = false)) {
                is TalkReading.Several -> ReadSentence(guess, reading)
                is TalkReading.Add -> reading.takeIf { it.isWhole }?.let { ReadSentence(guess, it.copy(clear = false)) }
                else -> null
            }
        }
    }

    /** A new row named in kyat or dollars, whose number is not the ledger's money. Null where the sentence is no such thing. */
    private suspend fun readOtherMoney(sentence: String, mayAskModel: Boolean): TalkReading.Add? {
        val added = sentence.withoutOtherMoney()?.let { readAny(it, mayAskModel) } as? TalkReading.Add ?: return null
        return added.copy(row = added.row.copy(amount = null), said = sentence, inOtherMoney = true)
    }

    private suspend fun readAny(sentence: String, mayAskModel: Boolean): TalkReading {
        val call = when (val outcome = loop.run(sentence, mayAskModel)) {
            is AgentOutcome.Understood -> outcome.call
            is AgentOutcome.Partly -> outcome.call
            AgentOutcome.NotUnderstood -> return TalkReading.NotRead
        }
        return when (call) {
            is ProposedAction.AddTransaction -> TalkReading.Add(call, sentence, clear = false)
            is ProposedAction.AboutSaved -> TalkReading.Saved(listOf(call))
            is ProposedAction -> TalkReading.Elsewhere(call)
            is ReadCall -> TalkReading.Question(call)
        }
    }

    /** [wrong] with what this one names. Always asked about again: the last hearing of it was wrong too. */
    private fun TalkReading.Add.inPlaceOf(wrong: ProposedAction.AddTransaction): TalkReading.Add {
        val filed = if (row.categoryId == null) wrong else wrong.copy(direction = row.direction, categoryId = row.categoryId, subCategoryId = row.subCategoryId, memo = row.memo ?: wrong.memo)
        val fixed = filed.copy(
            amount = if (inOtherMoney) null else row.amount ?: wrong.amount,
            occurredAtEpochMillis = row.occurredAtEpochMillis ?: wrong.occurredAtEpochMillis,
        )
        return copy(row = fixed, clear = false, isAnswer = true)
    }

    /** "taxi", then "85": one row, clear when the two make a clear sentence. */
    private suspend fun TalkReading.Add.after(first: Unfinished.NewRow): TalkReading.Add {
        val both = "${first.said} $said"
        readClear(both)?.let { return TalkReading.Add(it, both, clear = true, isAnswer = true) }
        val merged = first.row.copy(
            amount = row.amount ?: first.row.amount,
            direction = if (row.categoryId != null) row.direction else first.row.direction,
            categoryId = row.categoryId ?: first.row.categoryId,
            subCategoryId = if (row.categoryId != null) row.subCategoryId else first.row.subCategoryId,
            memo = first.row.memo ?: row.memo,
            occurredAtEpochMillis = row.occurredAtEpochMillis ?: first.row.occurredAtEpochMillis,
        )
        return TalkReading.Add(merged, both, clear = false, inOtherMoney, isAnswer = true)
    }
}

/** A saved row as it is now, and whether a shared group holds it too. */
data class SavedRow(val row: Transaction, val isShared: Boolean)

class FindSavedRowUseCase(private val ledger: LedgerRepository, private val isShared: suspend (transactionId: String) -> Boolean = { false }) {
    /** Null once the row is gone. */
    suspend operator fun invoke(transactionId: String): SavedRow? =
        ledger.observeTransaction(transactionId).first()?.let { SavedRow(it, isShared(transactionId)) }
}

/** This change with [before] for what it leaves out. */
private fun ProposedAction.EditTransaction.over(before: ProposedAction.EditTransaction) = copy(
    amount = amount ?: before.amount,
    categoryId = categoryId ?: before.categoryId,
    subCategoryId = if (categoryId == null) before.subCategoryId else subCategoryId,
    memo = memo ?: before.memo,
    occurredAtEpochMillis = occurredAtEpochMillis ?: before.occurredAtEpochMillis,
)

/** [row] once this change is made. A new category without a sub-category leaves none, as on the Edit screen. */
fun ProposedAction.EditTransaction.over(row: Transaction): Transaction {
    val category = categoryId ?: row.categoryId
    return row.copy(
        amount = amount ?: row.amount,
        categoryId = category,
        subCategoryId = subCategoryId ?: row.subCategoryId.takeIf { category == row.categoryId },
        memo = memo ?: row.memo,
        occurredAtEpochMillis = occurredAtEpochMillis ?: row.occurredAtEpochMillis,
    )
}
