package com.ptut.expense.agent

import com.ptut.expense.domain.Category
import com.ptut.expense.domain.Direction
import com.ptut.expense.domain.Home
import com.ptut.expense.domain.HomeTime
import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.SubCategory
import com.ptut.expense.domain.forDirection
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.minus
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/** An expense as another app's assistant heard it. Every field is its guess, in words. */
data class SpokenExpense(
    val amount: String? = null,
    val category: String? = null,
    val note: String? = null,
    /** yyyy-MM-dd, or null for today. */
    val day: String? = null,
    /** The ISO code, when the person named a currency. */
    val currency: String? = null,
)

sealed interface SpokenReading {
    val action: ProposedAction.AddTransaction

    /** Safe to save with nobody looking. */
    data class Clear(override val action: ProposedAction.AddTransaction, val category: Category) : SpokenReading

    /** What could be read, for the Add sheet to ask for the rest. */
    data class Unclear(override val action: ProposedAction.AddTransaction) : SpokenReading
}

/**
 * Decides whether a [SpokenExpense] can be saved as it was said. Quick add may guess, since the person sees the
 * sheet before SAVE. Here nobody looks first, so anything with two meanings is [SpokenReading.Unclear].
 */
class SpokenExpenseReader(private val grammar: CommandGrammar = CommandGrammar()) {

    fun read(
        spoken: SpokenExpense,
        text: TextNormaliser,
        categories: List<Category>,
        subCategories: List<SubCategory>,
        now: Instant,
    ): SpokenReading {
        val offered = categories.forDirection(Direction.Expense)
        val names = offered.map { it.name } + subCategories.map { it.name }
        val said = spoken.category.unlessTheApp(names)
        val note = spoken.note.unlessTheApp(names)
        val choice = (said ?: note)?.let { grammar.choicesIn(text.normalise(it), offered, subCategories) }?.singleOrNull()
        val day = dayOf(spoken.day, now)
        val action = ProposedAction.AddTransaction(
            amount = amountOf(spoken, text),
            categoryId = choice?.category?.id,
            subCategoryId = choice?.subCategory?.id,
            memo = (note ?: said)?.takeUnless { it.equals(choice?.category?.name, ignoreCase = true) || it.equals(choice?.subCategory?.name, ignoreCase = true) },
            occurredAtEpochMillis = day?.asRowTime(now),
        )
        val income = listOfNotNull(said, note).any { grammar.saysIncome(text.normalise(it)) }
        val clear = action.amount != null && choice?.category?.direction == Direction.Expense && day != null && !income
        return if (clear) SpokenReading.Clear(action, choice.category) else SpokenReading.Unclear(action)
    }

    /**
     * A whole sentence from a mic, "coffee 60", as the row to save. Null unless every word in it is known and it can
     * only mean one thing; Quick add then reads it for the sheet.
     */
    fun readSentence(
        sentence: String,
        text: TextNormaliser,
        categories: List<Category>,
        subCategories: List<SubCategory>,
        now: Instant,
    ): ProposedAction.AddTransaction? {
        if (sentence.namesOtherMoney()) return null
        val heard = grammar.priceIn(text.normalise(homeMoney().replace(sentence, " ${CommandGrammar.MONEY_MARK} "))) ?: return null
        val said = KnownWords(categories.forDirection(Direction.Expense), subCategories).read(heard.rest) ?: return null
        val day = now.toLocalDateTime(HomeTime).date.minus(said.daysBack, DateTimeUnit.DAY)
        val reading = read(SpokenExpense(heard.amount, said.named, day = day.toString()), text, categories, subCategories, now)
        return reading.action.takeIf { reading is SpokenReading.Clear && it.categoryId == said.categoryId }
    }

    /** A letter for a sign is left out: 5000 K may be five million in a kyat ledger. */
    private fun homeMoney(): Regex = MONEY_WORDS[Home.money.code] ?: Home.money.let { money ->
        val sign = money.symbol.takeIf { it.none(Char::isLetter) }?.let { "|" + Regex.escape(it) }.orEmpty()
        Regex("""\b${money.code}\b$sign""", RegexOption.IGNORE_CASE)
    }

    private fun String.namesOtherMoney(): Boolean = MONEY_WORDS.any { (code, words) -> code != Home.money.code && words.containsMatchIn(this) }

    /** Null for another currency, named beside the amount or inside it: K60 is not what "60 baht" cost. */
    private fun amountOf(spoken: SpokenExpense, text: TextNormaliser): Satang? {
        val home = Home.money.code
        val currency = spoken.currency?.trim().orEmpty()
        if (currency.isNotEmpty() && !currency.equals(home, ignoreCase = true)) return null
        val amount = spoken.amount ?: return null
        if (amount.namesOtherMoney()) return null
        return grammar.strictAmountOf(text.normalise(amount))
    }

    /** Today when no day was named. Null for a day ahead, one that is not a date, or one so old that the year is likely wrong. */
    private fun dayOf(day: String?, now: Instant): LocalDate? {
        val today = now.toLocalDateTime(HomeTime).date
        if (day.isNullOrBlank()) return today
        return runCatching { LocalDate.parse(day.trim()) }.getOrNull()?.takeIf { it.daysUntil(today) in 0..OLDEST_DAYS }
    }

    /** "Money, add coffee 60" calls the app. Only a category with exactly that name makes it a word about the expense. */
    private fun String?.unlessTheApp(names: List<String>): String? {
        val word = this?.trim()?.ifEmpty { null } ?: return null
        val callsTheApp = APP_NAMES.any { it.equals(word, ignoreCase = true) }
        return word.takeUnless { callsTheApp && names.none { it.equals(word, ignoreCase = true) } }
    }

    private companion object {
        val APP_NAMES = listOf("PaiSeN", "money")
        const val OLDEST_DAYS = 90

        /** The words [TextNormaliser] takes out of an amount, by the currency they name. */
        val MONEY_WORDS = mapOf(
            "THB" to Regex("""฿|บาท|ဘတ်(?!စ်)|baht|\bTHB\b""", RegexOption.IGNORE_CASE),
            "MMK" to Regex("""ကျပ်|kyat|\bKs\b|MMK""", RegexOption.IGNORE_CASE),
        )
    }
}
