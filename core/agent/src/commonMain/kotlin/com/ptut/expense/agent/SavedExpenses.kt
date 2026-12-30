package com.ptut.expense.agent

import com.ptut.expense.domain.Category
import com.ptut.expense.domain.Direction
import com.ptut.expense.domain.Home
import com.ptut.expense.domain.HomeTime
import com.ptut.expense.domain.SubCategory
import com.ptut.expense.domain.Transaction
import com.ptut.expense.domain.TransactionSource
import com.ptut.expense.domain.dateIn
import com.ptut.expense.domain.forDirection
import com.ptut.expense.domain.matches
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/**
 * The expenses in the ledger, for a request to change or delete one, from another app's assistant or from Quick add.
 * Which one comes in words, as a [SpokenExpense] whose category is what the person called it. The person sees the row
 * before anything happens to it, and still it is never picked between two that fit.
 */
internal class SavedExpenses(
    rows: List<Transaction>,
    private val categories: List<Category>,
    private val subCategories: List<SubCategory>,
    private val text: TextNormaliser,
    private val now: Instant,
    private val grammar: CommandGrammar,
    /** Whose rows "the last one" is among: an assistant means its own, a person all they added. */
    private val lastFrom: Set<TransactionSource>,
) {
    private val rows = rows.filter { it.direction != Direction.Income }
    private val names = categories.map { it.name } + subCategories.map { it.name }

    /** Every row that fits, newest first. With no day said, the only one from today is meant. A detail that cannot be read fits no row. */
    private fun fitting(which: SpokenExpense): List<Transaction> {
        val words = which.words()
        if (words.isEmpty() && which.day.isNullOrBlank() && which.amount.isNullOrBlank()) return listOfNotNull(last())
        val dated = if (which.day.isNullOrBlank()) rows else grammar.saidDay(which.day, text, now)?.let(::on).orEmpty()
        val priced = if (which.amount.isNullOrBlank()) dated else grammar.saidAmount(which.amount, which.currency, Home.money, text)?.let { amount -> dated.filter { it.amount == amount } }.orEmpty()
        val named = if (words.isEmpty()) priced else priced.called(words)
        return named.singleOrNull { it.date() == now.toLocalDateTime(HomeTime).date }?.let(::listOf) ?: named
    }

    fun change(which: SpokenExpense, to: SpokenExpense): ProposedAction.AboutSaved = changes(which, to).orHistory(which)

    fun changes(which: SpokenExpense, to: SpokenExpense): List<ProposedAction.AboutSaved> = fitting(which).map { edit(it, to) }

    fun delete(which: SpokenExpense): ProposedAction.AboutSaved = deletes(which).orHistory(which)

    fun deletes(which: SpokenExpense): List<ProposedAction.AboutSaved> = fitting(which).map { ProposedAction.DeleteTransaction(it.id, asks = true) }

    /** Null for none or several, which History then shows. */
    private fun List<ProposedAction.AboutSaved>.orHistory(which: SpokenExpense) = singleOrNull() ?: ProposedAction.FindInHistory(searchFor(which))

    /**
     * "Change coffee 70": the ฿70 coffee, or else a coffee that is to cost ฿70. Null when no row has the name, or one is
     * called all of [asNew]: "change oil 500" is then a new expense.
     */
    fun changesOrNew(which: SpokenExpense, asNew: String?): List<ProposedAction.AboutSaved>? {
        if (which.amount == null) return changes(which, to = SpokenExpense())
        if (asNew != null && rows.any { it.ownWords().say(asNew) }) return null
        changes(which, to = SpokenExpense()).singleOrNull()?.let { return listOf(it) }
        val named = which.copy(amount = null)
        return if (rows.called(named.words()).isEmpty()) null else changes(named, to = SpokenExpense(amount = which.amount, currency = which.currency))
    }

    fun changeOrNew(which: SpokenExpense, asNew: String?): ProposedAction.AboutSaved? =
        changesOrNew(which, asNew)?.orHistory(which.copy(amount = null))

    /** One row, with the answer to what it should be. Null for a row that is gone and for words that say no value. */
    fun changeTo(transactionId: String, to: SpokenExpense): ProposedAction.EditTransaction? =
        rows.firstOrNull { it.id == transactionId }?.let { edit(it, to) }?.takeIf { it != ProposedAction.EditTransaction(transactionId) }

    /** What to type in History's search for [which]. Null when that would show nothing. */
    fun searchFor(which: SpokenExpense): String? =
        (which.words() + listOfNotNull(which.amount?.trim())).firstOrNull { words -> words.isNotEmpty() && rows.any { it.matches(words) } }

    /** [row] with what could be read of [to]. The day moves and the time of day stays. */
    fun edit(row: Transaction, to: SpokenExpense): ProposedAction.EditTransaction {
        val choice = to.category.unlessTheApp(names)
            ?.let { grammar.choicesIn(text.normalise(it), categories.forDirection(row.direction), subCategories) }?.singleOrNull()
        return ProposedAction.EditTransaction(
            transactionId = row.id,
            amount = grammar.saidAmount(to.amount, to.currency, Home.money, text),
            categoryId = choice?.category?.id,
            subCategoryId = choice?.subCategory?.id,
            memo = to.note?.trim()?.ifEmpty { null },
            occurredAtEpochMillis = to.day?.ifBlank { null }?.let { grammar.saidDay(it, text, now) }?.atTimeOf(row),
        )
    }

    /** As said, then without the words around it: "my coffee expense" is coffee. "The last one" and "the expense" name none. */
    private fun SpokenExpense.words(): List<String> {
        val said = grammar.withoutLast(text.normalise(category.unlessTheApp(names).orEmpty()))
        val thing = grammar.thingIn(said)
        // A shop can be all digits, 7-11.
        return if (thing == null && said.none(Char::isDigit)) emptyList() else listOfNotNull(said, thing).distinct()
    }

    /** The row's own words first. A category's name fits many rows, so it counts only when no note or shop has the words. */
    private fun List<Transaction>.called(words: List<String>): List<Transaction> =
        words.firstNotNullOfOrNull { word -> filter { it.ownWords().say(word) }.ifEmpty { filter { it.filedUnder().say(word) } }.ifEmpty { null } }.orEmpty()

    private fun List<String>.say(word: String): Boolean = any { grammar.mentions(grammar.spelled(it), grammar.spelled(word)) }

    private fun Transaction.ownWords() = listOfNotNull(memo, counterparty)

    private fun Transaction.filedUnder() =
        listOfNotNull(categories.firstOrNull { it.id == categoryId }?.name, subCategories.firstOrNull { it.id == subCategoryId }?.name)

    /** By when it was added: the last one may be yesterday's taxi. */
    private fun last(): Transaction? =
        rows.filter { it.source in lastFrom }.maxByOrNull { it.filedAt ?: it.occurredAtEpochMillis }

    private fun on(day: LocalDate) = rows.filter { it.date() == day }

    private fun Transaction.date(): LocalDate = occurredAtEpochMillis.dateIn(HomeTime)

    private fun LocalDate.atTimeOf(row: Transaction): Long {
        val time = Instant.fromEpochMilliseconds(row.occurredAtEpochMillis).toLocalDateTime(HomeTime).time
        return minOf(LocalDateTime(this, time).toInstant(HomeTime), now).toEpochMilliseconds()
    }
}
