package com.ptut.expense.agent

import com.ptut.expense.domain.Category
import com.ptut.expense.domain.Direction
import com.ptut.expense.domain.Home
import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.SubCategory
import com.ptut.expense.domain.TransactionSource
import com.ptut.expense.domain.forDirection
import com.ptut.expense.domain.shared.Currencies
import com.ptut.expense.domain.shared.SharedGroup
import com.ptut.expense.domain.shared.moneyFormat
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * #206: what Siri and the Shortcuts app hand over. Their arguments are words, so
 * they go through the same normaliser and grammar a typed sentence does, and each one ends as a
 * [ProposedAction] in [AgentInbox]. Nothing saves here: the sheet that opens does, after Confirm.
 *
 * [categories], [subCategories], [groups] and [hidesTotals] are read on each call, because a Shortcut can run long
 * after launch.
 */
class AgentEntry(
    private val normaliser: NormaliserSource,
    private val reader: AgentReader,
    private val categories: () -> List<Category>,
    private val subCategories: () -> List<SubCategory>,
    private val groups: suspend () -> List<SharedGroup>,
    /** True while App lock is on: whoever holds the open phone could ask for the total. */
    private val hidesTotals: () -> Boolean,
    private val now: () -> Instant = Clock.System::now,
    private val grammar: CommandGrammar = CommandGrammar(),
) {

    /**
     * Siri's "Add expense": an amount as Swift formatted it, and a category and note as spoken. The
     * category word may name a sub-category, which brings its parent.
     */
    suspend fun addExpense(amount: String?, category: String?, note: String?) {
        val text = normaliser.get()
        val spending = categories().forDirection(Direction.Expense)
        val choice = category?.let(text::normalise)?.let { grammar.choiceIn(it, spending, subCategories()) }
        AgentInbox.offer(
            ProposedAction.AddTransaction(
                amount = amount?.let(grammar::amountOf),
                categoryId = choice?.category?.id,
                subCategoryId = choice?.subCategory?.id,
                memo = note?.let(text::normalise)?.let(grammar::nameOf),
            ),
        )
    }

    /** "Add shared expense": a group by its name, which Siri hears as words, not as an id. */
    suspend fun addSharedExpense(group: String?, amount: String?, description: String?) =
        AgentInbox.offer(sharedExpense(SpokenGroupExpense(group, amount, description)))

    /** The same, only read: Gemini's needs its notification up before the sheet can open and take it down. */
    suspend fun sharedExpense(spoken: SpokenGroupExpense): ProposedAction.AddGroupExpense {
        val text = normaliser.get()
        val name = spoken.group?.let(text::normalise).orEmpty()
        val all = groups()
        val match = all.firstOrNull { it.name.equals(name, ignoreCase = true) }
            ?: all.firstOrNull { name.isNotEmpty() && it.name.contains(name, ignoreCase = true) }
        val own = match?.moneyFormat() ?: Home.money
        val money = Currencies.all.firstOrNull { it.code.equals(spoken.currency?.trim(), ignoreCase = true) }?.toHomeMoney() ?: own
        val amount = grammar.saidAmount(spoken.amount, spoken.currency, money, text)
        val at = now()
        return ProposedAction.AddGroupExpense(
            groupId = match?.id,
            amount = amount,
            description = spoken.description?.let(text::normalise)?.let(grammar::nameOf),
            amountDigits = money.digits,
            currency = money.code.takeIf { amount != null && it != own.code },
            occurredAtEpochMillis = grammar.saidDay(spoken.day, text, at)?.asRowTime(at),
        )
    }

    /** Gemini's "change the coffee to 70". [which] is the saved expense in the person's words; History opens when it may be none or several. */
    suspend fun changeExpense(which: SpokenExpense, to: SpokenExpense): ProposedAction.AboutSaved =
        saved(lastFrom = setOf(TransactionSource.Gemini)).change(which, to)

    /** The same for "delete the coffee". The record asks, and only a tap there deletes. */
    suspend fun deleteExpense(which: SpokenExpense): ProposedAction.AboutSaved =
        saved(lastFrom = setOf(TransactionSource.Gemini)).delete(which)

    /** Quick add's sentence about an expense already saved. Null when it is about anything else. */
    suspend fun aboutSaved(sentence: String): ProposedAction.AboutSaved? {
        val ask = askIn(sentence) ?: return null
        val saved = saved(lastFrom = ADDED_BY_THE_PERSON)
        return when (ask) {
            is SavedAsk.Delete -> saved.delete(ask.which)
            is SavedAsk.Change -> if (ask.to != null) saved.change(ask.which, ask.to) else saved.changeOrNew(ask.which, ask.asNew)
        }
    }

    /** The same for the talking panel, which asks about each row itself: every row that fits, newest first, or none. */
    suspend fun savedChoices(sentence: String): List<ProposedAction.AboutSaved>? {
        val ask = askIn(sentence) ?: return null
        val saved = saved(lastFrom = ADDED_BY_THE_PERSON)
        return when (ask) {
            is SavedAsk.Delete -> saved.deletes(ask.which)
            is SavedAsk.Change -> if (ask.to != null) saved.changes(ask.which, ask.to) else saved.changesOrNew(ask.which, ask.asNew)
        }
    }

    /** The answer to "What should it be?" about one row. Null when nothing in it can be read. */
    suspend fun newValue(transactionId: String, sentence: String): ProposedAction.EditTransaction? =
        saved(lastFrom = ADDED_BY_THE_PERSON).changeTo(transactionId, asks().readValue(sentence))

    /** The same words with no expense named, while a question is open about one. */
    suspend fun aboutIt(sentence: String): AskAboutIt? = asks().readAboutIt(sentence)

    /** "Yesterday" and nothing else, for a row not saved yet. Today is said to take another day back, so it is now. */
    suspend fun dayAlone(sentence: String): Long? {
        val said = asks().readValue(grammar.without(sentence, GrammarWords.itWas))
        if (said.day == null || said != SpokenExpense(day = said.day)) return null
        val at = now()
        return grammar.saidDay(said.day, normaliser.get(), at)?.let { it.asRowTime(at) ?: at.toEpochMilliseconds() }
    }

    private suspend fun askIn(sentence: String): SavedAsk? = asks().read(sentence)

    private suspend fun asks() = SavedAskReader(categories(), subCategories(), normaliser.get(), grammar)

    private suspend fun saved(lastFrom: Set<TransactionSource>) =
        SavedExpenses(reader.all(), categories(), subCategories(), normaliser.get(), now(), grammar, lastFrom)

    /**
     * "How much did I spend": answered in place, read only, with no sheet. [period] is what Siri and Gemini say:
     * `today`, `week` or `month`, and anything else is today. Null while App lock hides it.
     */
    suspend fun spent(period: String): Satang? =
        if (hidesTotals()) null else reader.spent(SpendWindow.entries.firstOrNull { it.name.equals(period, ignoreCase = true) } ?: SpendWindow.Today)

    private companion object {
        val ADDED_BY_THE_PERSON = setOf(TransactionSource.Manual, TransactionSource.Gemini)
    }
}
