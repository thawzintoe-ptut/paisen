package com.ptut.expense.agent

import com.ptut.expense.domain.Category
import com.ptut.expense.domain.Direction
import com.ptut.expense.domain.Home
import com.ptut.expense.domain.HomeMoney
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
    /** yyyy-MM-dd or "yesterday", or null for today. */
    val day: String? = null,
    /** The ISO code, when the person named a currency. */
    val currency: String? = null,
)

/** The same for a bill in a group. */
data class SpokenGroupExpense(
    /** The group's name as said, not an id. */
    val group: String? = null,
    val amount: String? = null,
    val description: String? = null,
    val day: String? = null,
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
        val day = grammar.saidDay(spoken.day, text, now)
        val action = ProposedAction.AddTransaction(
            amount = grammar.saidAmount(spoken.amount, spoken.currency, Home.money, text),
            categoryId = choice?.category?.id,
            subCategoryId = choice?.subCategory?.id,
            memo = memoOf(said, note, listOfNotNull(choice?.category?.name, choice?.subCategory?.name)),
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
        if (sentence.namesMoneyOtherThan(Home.money)) return null
        val heard = grammar.priceIn(text.normalise(Home.money.words().replace(sentence, " ${CommandGrammar.MONEY_MARK} "))) ?: return null
        val said = KnownWords(categories.forDirection(Direction.Expense), subCategories).read(heard.rest) ?: return null
        val day = now.toLocalDateTime(HomeTime).date.minus(said.daysBack, DateTimeUnit.DAY)
        val reading = read(SpokenExpense(heard.amount, said.named, day = day.toString()), text, categories, subCategories, now)
        return reading.action.takeIf { reading is SpokenReading.Clear && it.categoryId == said.categoryId }
    }

    /** What was bought and the words beside it, "coffee with Mai". [names] are the row's own category, which it shows anyway. */
    private fun memoOf(said: String?, note: String?, names: List<String>): String? {
        val memo = when {
            said == null || note == null -> note ?: said
            names.any { said.isPartOf(it) } || grammar.mentions(note, said) -> note
            names.any { note.isPartOf(it) } || grammar.mentions(said, note) -> said
            else -> "$said $note"
        }
        return memo?.takeUnless { word -> names.any { it.equals(word, ignoreCase = true) } }
    }

    /** "Food" and "food and drink" say no more than Food & drink does. */
    private fun String.isPartOf(name: String): Boolean = name.nameWords().containsAll(nameWords())

    private fun String.nameWords(): Set<String> = lowercase().split(' ', '&', ',').filterNot { it.isEmpty() || it == "and" }.toSet()

    /** "Money, add coffee 60" calls the app. Only a category with exactly that name makes it a word about the expense. */
    private fun String?.unlessTheApp(names: List<String>): String? {
        val word = this?.trim()?.ifEmpty { null } ?: return null
        val callsTheApp = APP_NAMES.any { it.equals(word, ignoreCase = true) }
        return word.takeUnless { callsTheApp && names.none { it.equals(word, ignoreCase = true) } }
    }

    private companion object {
        val APP_NAMES = listOf("PaiSeN", "money")
    }
}

/** Null for a currency other than [money], named beside the amount or inside it: K60 is not what "60 baht" cost. */
internal fun CommandGrammar.saidAmount(amount: String?, currency: String?, money: HomeMoney, text: TextNormaliser): Satang? {
    val words = money.words()
    val named = currency?.trim().orEmpty()
    if (named.isNotEmpty() && !named.equals(money.code, ignoreCase = true) && !words.matches(named)) return null
    if (amount == null || amount.namesMoneyOtherThan(money)) return null
    return strictAmountOf(text.normalise(words.replace(amount, " ")), money.digits)
}

/** Today when no day was named. Null for a day ahead, one that is not a date, or one so old that the year is likely wrong. */
internal fun CommandGrammar.saidDay(day: String?, text: TextNormaliser, now: Instant): LocalDate? {
    val today = now.toLocalDateTime(HomeTime).date
    if (day.isNullOrBlank()) return today
    val named = daysAgo(text.normalise(day))?.let { today.minus(it, DateTimeUnit.DAY) }
    return (named ?: runCatching { LocalDate.parse(day.trim()) }.getOrNull())?.takeIf { it.daysUntil(today) in 0..OLDEST_DAYS }
}

/** A letter for a sign is left out: 5000 K may be five million in a kyat ledger. */
private fun HomeMoney.words(): Regex = MONEY_WORDS[code] ?: run {
    val sign = symbol.takeIf { it.none(Char::isLetter) }?.let { "|" + Regex.escape(it) }.orEmpty()
    Regex("""(?<![a-z])$code(?![a-z])$sign""", RegexOption.IGNORE_CASE)
}

private fun String.namesMoneyOtherThan(money: HomeMoney): Boolean = MONEY_WORDS.any { (code, words) -> code != money.code && words.containsMatchIn(this) }

private const val OLDEST_DAYS = 90

/** The words [TextNormaliser] takes out of an amount, by the currency they name. Speech often hears "60 baht" as "60 bot". */
private val MONEY_WORDS = mapOf(
    "THB" to Regex("""฿|บาท|ဘတ်(?!စ်)|bahts?|(?<=\d )bot\b|(?<![a-z])THB(?![a-z])""", RegexOption.IGNORE_CASE),
    "MMK" to Regex("""ကျပ်|kyats?|\bKs\b|MMK""", RegexOption.IGNORE_CASE),
)
