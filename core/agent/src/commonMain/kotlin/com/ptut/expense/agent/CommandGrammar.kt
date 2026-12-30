package com.ptut.expense.agent

import com.ptut.expense.domain.Category
import com.ptut.expense.domain.Direction
import com.ptut.expense.domain.Home
import com.ptut.expense.domain.HomeTime
import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.SubCategory
import com.ptut.expense.domain.forDirection
import com.ptut.expense.domain.pow10
import com.ptut.expense.domain.shared.SharedGroup
import com.ptut.expense.domain.shared.money
import com.ptut.expense.domain.under
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.minus
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/** How much of a sentence [CommandGrammar] understood. The eval report counts these three (#205). */
sealed interface GrammarReading {
    data class Full(val call: ToolCall) : GrammarReading

    /** A call with [missing] parameters still to fill, by [ToolParameter.name]. The sheet asks for them. */
    data class Partial(val call: ToolCall, val missing: Set<String>) : GrammarReading

    data object Missed : GrammarReading
}

/** A category, and the sub-category under it when the words named one (#111). */
data class CategoryChoice(val category: Category, val subCategory: SubCategory? = null)

/**
 * #205: reads a short command without a model. Amount, income or expense, today or yesterday, a
 * category, and the words left over as the row's note. Text arrives through [TextNormaliser].
 *
 * Money never meets a float: the digits become [Satang] one group at a time.
 */
class CommandGrammar(private val words: GrammarWords = GrammarWords) {
    private val burmese = BurmeseNames(words)

    fun read(
        text: String,
        categories: List<Category>,
        groups: List<SharedGroup>,
        now: Instant,
        subCategories: List<SubCategory> = emptyList(),
    ): GrammarReading {
        val amount = amountIn(text, year = now.toLocalDateTime(HomeTime).year)
        if (amount == null && words.howMuch.any { text.has(it) }) {
            return GrammarReading.Full(ReadCall.SpendSummary(windowIn(text) ?: SpendWindow.Today))
        }
        if (words.share.any { text.has(it) }) return readGroupExpense(text, groups)

        val direction = if (words.income.any { text.has(it) }) Direction.Income else Direction.Expense
        val offered = categories.forDirection(direction)
        val choice = choiceIn(text, offered, subCategories)
        // Income has one category on most phones, so naming none still files it there.
        val category = choice?.category ?: offered.singleOrNull()?.takeIf { direction == Direction.Income }
        if (amount == null && category == null) return GrammarReading.Missed

        val call = ProposedAction.AddTransaction(
            amount = amount?.value,
            direction = direction,
            categoryId = category?.id,
            subCategoryId = choice?.subCategory?.id,
            memo = noteIn(text, amount?.range ?: refusedIn(text), drop = listOfNotNull(category?.name, choice?.subCategory?.name))?.let(burmese::spelled),
            occurredAtEpochMillis = daysBack(text)?.let { now.minus(it, DateTimeUnit.DAY, HomeTime).toEpochMilliseconds() },
        )
        val missing = buildSet {
            if (amount == null) add("amount")
            if (category == null) add("category")
        }
        return if (missing.isEmpty()) GrammarReading.Full(call) else GrammarReading.Partial(call, missing)
    }

    /**
     * The reader's own names first, so a category called Coffee wins over the seed's food words.
     * Then the seed's words in three languages, in the reader's order, for a seed id they still have.
     */
    fun categoryIn(text: String, categories: List<Category>): Category? = choiceIn(text, categories, emptyList())?.category

    /**
     * [categoryIn] with the reader's sub-categories between the two: a category's own name, then a
     * sub-category's, which brings its parent, then the seed's words. So "coffee 60" files under
     * Coffee's parent even where the seed's words say Food & drink. A sub-category under a category
     * the words named otherwise is left unpicked.
     */
    fun choiceIn(text: String, categories: List<Category>, subCategories: List<SubCategory>): CategoryChoice? {
        val named = categories.firstOrNull { text.names(it.name) }
        val subCategory = subCategories
            .filter { sub -> if (named != null) sub.categoryId == named.id else categories.any { it.id == sub.categoryId } }
            .firstOrNull { text.names(it.name) }
        val category = named
            ?: subCategory?.let { sub -> categories.first { it.id == sub.categoryId } }
            ?: categories.firstOrNull { category -> words.categories[category.id].orEmpty().any { text.has(it) } }
            ?: return null
        return CategoryChoice(category, subCategory)
    }

    /**
     * Every category the words could mean, for a save nobody confirms. A category's or sub-category's exact name
     * is the only answer. Otherwise the names inside the words, and any category the words beside them fit:
     * "grocery shopping" is Shopping and Groceries both.
     */
    fun choicesIn(text: String, categories: List<Category>, subCategories: List<SubCategory>): List<CategoryChoice> {
        val said = text.trim()
        val named = subCategories.filter { said.saysName(it.name) }
        val exact = categories.filter { it.name.equals(said, ignoreCase = true) }
            .ifEmpty { categories.filter { category -> named.under(category.id).any { it.name.equals(said, ignoreCase = true) } } }
        val byName = categories.filter { said.saysName(it.name) }.ifEmpty { categories.filter { named.under(it.id).isNotEmpty() } }
        val names = byName.map { it.name } + byName.flatMap { named.under(it.id) }.map { it.name }
        val beside = names.fold(said) { left, name -> left.without(name) }
        val besideThem = (categories - byName.toSet()).filter { category ->
            val own = subCategories.under(category.id).map { it.name } + category.name
            own.any { beside.saysName(it) } || words.categories[category.id].orEmpty().any { beside.says(it) }
        }
        return exact.ifEmpty { byName + besideThem }.map { category ->
            val own = named.under(category.id)
            CategoryChoice(category, own.firstOrNull { it.name.equals(said, ignoreCase = true) } ?: own.singleOrNull())
        }
    }

    /** Money coming in, "coffee refund", which a save nobody confirms must not take for spending. */
    fun saysIncome(text: String): Boolean = words.income.any { text.has(it) }

    /**
     * The one number of a sentence from a mic, for a save nobody confirms, and the words around it. Null when it may
     * not be a price: "2 coffee 120", "lunch for 12", "12:30". [MONEY_MARK] stands where home money was named.
     */
    fun priceIn(text: String): HeardPrice? {
        val searched = text.withoutNumberedNames()
        val number = NUMBER.findAll(searched).singleOrNull()?.takeIf { searched.isPriceAt(it.range) } ?: return null
        return HeardPrice(number.value, rest = text.replaceRange(number.range, " ").replace(MONEY_MARK, ' '))
    }

    private fun String.isPriceAt(range: IntRange): Boolean {
        if (joinsNumberAt(range)) return false
        val before = take(range.first).trimEnd()
        val saysMoney = before.endsWith(MONEY_MARK) || drop(range.last + 1).trimStart().startsWith(MONEY_MARK)
        // Money named away from the number belongs to a price said in words: "2 cups sixty baht".
        if (count { it == MONEY_MARK } != if (saysMoney) 1 else 0) return false
        // With no money named, "2" may be a count, "12.30" a time and "for 12" the people at the table.
        val large = range.count() > 1 && '.' !in substring(range)
        return saysMoney || (large && !before.endsWith(" for", ignoreCase = true))
    }

    private fun String.joinsNumberAt(range: IntRange): Boolean =
        getOrNull(range.first - 1).joinsNumber() || getOrNull(range.last + 1)?.takeUnless { it in SENTENCE_MARKS }.joinsNumber()

    /** Blanks in their place, so every other number stays where it stood. */
    private fun String.withoutNumberedNames(): String =
        words.numberedNames.fold(this) { left, name -> left.replace(name, " ".repeat(name.length), ignoreCase = true) }

    /** Thai and Burmese put no space beside a number, so only their letters may touch it. */
    private fun Char?.joinsNumber(): Boolean = this != null && code < ASCII_LIMIT && this != ' '

    /** The amount as Siri or a form typed it, "120" or "1,250.50", in a currency with [digits] decimals. */
    fun amountOf(text: String, digits: Int = Home.money.digits): Satang? = amountIn(text, digits)?.value

    /** [amountOf] where the whole text must be the number: "60.555", "1.5k" and "1,50" are refused, not read as less. */
    fun strictAmountOf(text: String, digits: Int = Home.money.digits): Satang? = text.trim().takeIf(NUMBER::matches)?.let { amountOf(it, digits) }

    /** #48: the amount is read in the named group's money, so "share 5000 with Trip" is K5,000 in a kyat group. */
    private fun readGroupExpense(text: String, groups: List<SharedGroup>): GrammarReading {
        val group = groups.firstOrNull { text.names(it.name) }
        val digits = group?.money?.digits ?: Home.money.digits
        val amount = amountIn(text, digits)
        val call = ProposedAction.AddGroupExpense(
            groupId = group?.id,
            amount = amount?.value,
            description = noteIn(text, amount?.range ?: refusedIn(text), drop = listOfNotNull(group?.name) + words.share)?.let(burmese::spelled),
            amountDigits = digits,
        )
        val missing = buildSet {
            if (group == null) add("group")
            if (amount == null) add("amount")
        }
        return if (missing.isEmpty()) GrammarReading.Full(call) else GrammarReading.Partial(call, missing)
    }

    private fun windowIn(text: String): SpendWindow? = when {
        words.week.any { text.has(it) } -> SpendWindow.Week
        words.month.any { text.has(it) } -> SpendWindow.Month
        words.today.any { text.has(it) } -> SpendWindow.Today
        else -> null
    }

    /** A day said on its own: 0 for "today", 1 for "yesterday". Null for anything longer, which could mean two days. */
    fun daysAgo(text: String): Int? = listOf(words.today, words.yesterday, words.twoDaysAgo)
        .indexOfFirst { day -> day.any { it.equals(text.trim(), ignoreCase = true) } }
        .takeIf { it >= 0 }

    /** The words of a sentence that name a thing, "coffee" in "my coffee expense". Null when none do. */
    fun thingIn(text: String): String? = noteIn(text, amount = null, drop = emptyList())

    /** Words already told apart from the amount, as the name of a row: "ကော်ဖီ သောက်တယ်" is ကော်ဖီ. Null when they name nothing. */
    fun nameOf(said: String): String? = burmese.nameIn(said).let(burmese::spelled).ifBlank { null }

    /** A name in the spelling of the Burmese dictionary. */
    fun spelled(name: String): String = burmese.spelled(name)

    /** "last coffee" is coffee, and "last one" is nothing. */
    fun withoutLast(text: String): String = without(text, words.last).trim()

    fun without(text: String, all: List<String>): String = all.fold(text) { left, word -> left.without(word) }

    /** The words of a sentence that name today, yesterday or the day before, for [daysAgo]. */
    fun dayIn(text: String): String? = (words.twoDaysAgo + words.yesterday + words.today).firstOrNull { text.has(it) }

    /** Where the numbers stand. Null when one is not a plain number: 12:30, 1.5k, $5. A shop's own, 7-11, is none. */
    fun numbersIn(text: String): List<IntRange>? {
        val searched = text.withoutNumberedNames()
        return NUMBER.findAll(searched).map { it.range }.toList().takeIf { all -> all.none { searched.joinsNumberAt(it) } }
    }

    fun mentions(text: String, word: String): Boolean = text.has(word)

    /** Null for today, which is when a row with no time lands anyway. */
    private fun daysBack(text: String): Int? = when {
        words.twoDaysAgo.any { text.has(it) } -> 2
        words.yesterday.any { text.has(it) } -> 1
        else -> null
    }

    /**
     * When a sentence holds two numbers the larger is the amount: "2 coffees 120" is ฿120, not ฿2.
     * Digits inside a shop's name, 7-11, are not a number. Nor is this [year] beside another
     * number, in either calendar: "500 on 12 Dec 2026" is 500.
     */
    private fun amountIn(text: String, digits: Int = Home.money.digits, year: Int? = null): Found? {
        val searched = text.withoutNumberedNames()
        val years = year?.let { setOf(it.toString(), (it + BUDDHIST_ERA).toString()) }.orEmpty()
        val numbers = TYPED_NUMBER.findAll(searched).toList()
        val amounts = numbers.filter { it.value !in years }.ifEmpty { numbers }
        return amounts
            .mapNotNull { match -> minorOf(match.value, digits)?.let { Found(it, match.range) } }
            .filter { it.value > Satang.Zero }
            .maxByOrNull { it.value }
    }

    /** A price refused for its decimals. It is no part of the note: "coffee 1,250.555" is still coffee. */
    private fun refusedIn(text: String): IntRange? = TYPED_NUMBER.findAll(text.withoutNumberedNames()).firstOrNull { '.' in it.value }?.range

    /**
     * #45: "60" is ฿60 in a baht ledger and K60 in a kyat one, never K6,000. A fraction the currency
     * does not have ("60.5" in kyat) is not an amount, so it is refused rather than misread.
     */
    private fun minorOf(number: String, digits: Int): Satang? {
        val whole = number.substringBefore('.').replace(",", "")
        if (whole.length > MAX_WHOLE_DIGITS) return null
        val fraction = number.substringAfter('.', "")
        if (fraction.length > digits) return null
        val wholeValue = whole.toLongOrNull() ?: return null
        val fractionValue = fraction.padEnd(digits, '0').ifEmpty { "0" }.toLongOrNull() ?: return null
        return Satang.ofMinorUnits(wholeValue * pow10(digits) + fractionValue)
    }

    /**
     * What is left once the amount, the day and the filler are gone: "spent 60 on coffee today" is
     * "coffee". A note that only repeats the category name is no note.
     */
    private fun noteIn(text: String, amount: IntRange?, drop: List<String>): String? {
        var rest = if (amount != null) text.replaceRange(amount, " ") else text
        (words.twoDaysAgo + words.yesterday + words.today + drop).forEach { rest = rest.without(it) }
        val left = rest.split(' ').mapNotNull(::cleanToken).joinToString(" ").trim(*AROUND_A_NOTE)
        val note = burmese.nameIn(left, isStart = !rest.startsWith(' ')).trim(*AROUND_A_NOTE)
        return note.takeIf { it.any(Char::isLetter) && drop.none { name -> name.equals(it, ignoreCase = true) } }
    }

    private fun cleanToken(token: String): String? {
        if (token.lowercase() in words.englishFiller) return null
        var word = token
        words.thaiLeadingVerbs.firstOrNull { word.startsWith(it) }?.let { word = word.removePrefix(it) }
        words.thaiTrailingParticles.firstOrNull { word.endsWith(it) && word.length > it.length }?.let { word = word.removeSuffix(it) }
        return word.ifBlank { null }
    }

    /** A word of ASCII letters matches whole words without case; Thai and Burmese match anywhere. */
    private fun String.has(word: String): Boolean = indexOfWord(word) >= 0

    /** [has], but Thai and Burmese must match where a word starts: ကစားစရာ, toys, holds စား, to eat. */
    private fun String.says(word: String): Boolean =
        if (word.all { it.code < ASCII_LIMIT }) has(word) else startsWith(word) || contains(" $word")

    private fun String.saysName(name: String): Boolean = name.length >= MIN_NAME && says(name)

    /** A name the reader gave, long enough that one letter cannot match it by chance. */
    private fun String.names(name: String): Boolean = name.length >= MIN_NAME && has(name)

    private fun String.without(word: String): String {
        var result = this
        var at = result.indexOfWord(word)
        while (at >= 0) {
            result = result.replaceRange(at, at + word.length, " ")
            at = result.indexOfWord(word)
        }
        return result
    }

    private fun String.indexOfWord(word: String): Int {
        if (word.isEmpty()) return -1
        if (!word.all { it.code < ASCII_LIMIT }) return indexOf(word)
        var from = 0
        while (true) {
            val at = indexOf(word, from, ignoreCase = true)
            if (at < 0) return -1
            val before = getOrNull(at - 1)
            val after = getOrNull(at + word.length)
            if (!before.isAsciiWordChar() && !after.isAsciiWordChar()) return at
            from = at + 1
        }
    }

    private class Found(val value: Satang, val range: IntRange)

    companion object {
        /** Put where home money is named, since [TextNormaliser] takes its words out. */
        const val MONEY_MARK = '¤'
        private const val SENTENCE_MARKS = ".,!?"
        private val AROUND_A_NOTE = charArrayOf(' ', ',', '.', '-', ':', '!', '?')
        private val NUMBER = Regex("""\d{1,3}(?:,\d{3})+(?:\.\d{1,2})?|\d+(?:\.\d{1,2})?""")

        /** [NUMBER] with every decimal typed, so 1,250.555 is one number to refuse and not 1,250.55 and a 5. */
        private val TYPED_NUMBER = Regex("""\d{1,3}(?:,\d{3})+(?:\.\d+)?|\d+(?:\.\d+)?""")

        /** The Thai calendar's year is this many ahead. */
        private const val BUDDHIST_ERA = 543

        /** Ten digits of money is more than anyone types, and keeps the minor units inside a Long. */
        private const val MAX_WHOLE_DIGITS = 10
        private const val MIN_NAME = 2
        internal const val ASCII_LIMIT = 128
    }
}

class HeardPrice(val amount: String, val rest: String)

internal fun Char?.isAsciiWordChar(): Boolean = this != null && (this in 'a'..'z' || this in 'A'..'Z' || this in '0'..'9')
