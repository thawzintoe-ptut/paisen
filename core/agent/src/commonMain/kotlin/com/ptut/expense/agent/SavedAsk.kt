package com.ptut.expense.agent

import com.ptut.expense.domain.Category
import com.ptut.expense.domain.Direction
import com.ptut.expense.domain.Home
import com.ptut.expense.domain.SubCategory
import com.ptut.expense.domain.forDirection

/** What a sentence asks of an expense already saved, in the words an assistant would hand over. */
internal sealed interface SavedAsk {
    val which: SpokenExpense

    /** [to] is null for "change coffee 70". That may be a new expense, "change oil 500", which [asNew] would name. */
    data class Change(override val which: SpokenExpense, val to: SpokenExpense?, val asNew: String?) : SavedAsk

    data class Delete(override val which: SpokenExpense) : SavedAsk
}

/** "Change it to 70" or "delete it", which only an open question gives a meaning. */
sealed interface AskAboutIt {
    /** [to] is what it should be, in the person's words. Null for "change it" alone. */
    data class Change(val to: String?) : AskAboutIt

    data object Delete : AskAboutIt
}

/**
 * Finds the sentences that change or delete a saved expense. English and Thai start with the verb and Burmese ends with
 * it. Anywhere else the word is part of a name: "loose change".
 */
internal class SavedAskReader(
    categories: List<Category>,
    private val subCategories: List<SubCategory>,
    private val text: TextNormaliser,
    private val grammar: CommandGrammar,
    private val words: GrammarWords = GrammarWords,
) {
    private val spending = categories.forDirection(Direction.Expense)

    private enum class Verb { Change, Move, Delete }

    /** The sentence without its verb, cut where the new value starts. */
    private class Command(val verb: Verb, val which: String, val to: String? = null)

    fun read(sentence: String): SavedAsk? {
        val said = text.normalise(sentence).trim(*MARKS).withoutEndings(words.asking)
        val command = startsWithVerb(said) ?: endsWithVerb(said) ?: return null
        val otherMoney = sentence.moneyOtherThan(Home.money)
        // "Delete" alone names nothing, and "move to a new flat 5000" is rent.
        if (command.which.isBlank() && (command.to == null || command.verb == Verb.Move)) return null
        val which = whichIn(command.which, otherMoney)
        if (command.verb == Verb.Delete) return SavedAsk.Delete(which)
        return SavedAsk.Change(
            which = which,
            to = command.to?.let { newValue(it, moves = command.verb == Verb.Move, otherMoney) },
            asNew = whichIn(said, otherMoney).category?.let(grammar::thingIn),
        )
    }

    /** Null where the words name an expense of their own, "the last one" too. "Move to a new flat 5000" is rent. */
    fun readAboutIt(sentence: String): AskAboutIt? {
        val said = text.normalise(sentence).trim(*MARKS).withoutEndings(words.asking)
        val command = startsWithVerb(said) ?: endsWithVerb(said) ?: return null
        if (command.verb == Verb.Move && command.which.isBlank()) return null
        if (!whichIn(command.which, otherMoney = null).namesNothing()) return null
        return if (command.verb == Verb.Delete) AskAboutIt.Delete else AskAboutIt.Change(command.to?.ifBlank { null })
    }

    /** "The price" and "the expense" name none either. A shop can be all digits, 7-11. */
    private fun SpokenExpense.namesNothing(): Boolean =
        amount == null && day == null && category.orEmpty().let { grammar.thingIn(it) == null && it.none(Char::isDigit) }

    /** The answer to "What should it be?": "to 70", เป็น 70, or 70 alone. */
    fun readValue(sentence: String): SpokenExpense {
        val said = text.normalise(sentence).trim(*MARKS).withoutEndings(words.asking)
        val value = listOf(ENGLISH_TO, THAI_TO).firstNotNullOfOrNull { to -> to.find(said)?.takeIf { it.range.first == 0 } }?.let { said.drop(it.range.last + 1).trim() } ?: said
        return newValue(value, moves = false, sentence.moneyOtherThan(Home.money))
    }

    private fun startsWithVerb(said: String): Command? {
        val asked = said.withoutStarts(words.askingFirst)
        if (CUP.containsMatchIn(asked)) return null
        val (verb, word) = verbs().firstOrNull { (_, word) -> !word.isBurmese() && asked.startsWithWord(word) } ?: return null
        val rest = asked.drop(word.length)
        val cut = when {
            verb == Verb.Delete -> null
            word.isAscii() -> ENGLISH_TO.findAll(rest).lastOrNull()
            else -> (if (verb == Verb.Move) THAI_INTO else THAI_TO).findAll(rest).lastOrNull()
        }
        return rest.cutAt(cut, verb)
    }

    private fun endsWithVerb(said: String): Command? {
        val asked = said.withoutEndings(words.burmeseAsking)
        val (verb, word) = verbs().firstOrNull { (_, word) -> word.isBurmese() && asked.endsWith(word) && !asked.endsWith(OUTSIDE) } ?: return null
        val rest = asked.removeSuffix(word).trimEnd()
        if (verb == Verb.Delete) return Command(verb, rest.withoutEndings(words.burmeseInto))
        return rest.cutAt(BURMESE_TO.find(rest), verb)
    }

    private fun verbs(): List<Pair<Verb, String>> =
        words.change.map { Verb.Change to it } + words.move.map { Verb.Move to it } + words.delete.map { Verb.Delete to it }

    private fun String.cutAt(cut: MatchResult?, verb: Verb): Command =
        if (cut == null) Command(verb, trim()) else Command(verb, take(cut.range.first).trim(), drop(cut.range.last + 1).trim())

    private fun whichIn(said: String, otherMoney: String?): SpokenExpense {
        val numbers = grammar.numbersIn(said)
        val number = numbers?.singleOrNull()
        val day = grammar.dayIn(said)
        val named = (if (number != null) said.replaceRange(number, " ") else said).without(listOfNotNull(day))
            .replace(LEFT_OVER, " ").without(words.field.filter { it.isAscii() })
            .let { left -> words.field.filterNot { it.isAscii() }.fold(left.trim(), ::withoutField) }
        return SpokenExpense(
            // A number that cannot be read, 1.5k, goes on as it is, and then fits no row.
            amount = if (numbers == null) said else number?.let(said::substring),
            category = named.takeUnless { name -> words.it.any { it.equals(grammar.thingIn(name) ?: name, ignoreCase = true) } },
            day = day,
            currency = otherMoney,
        )
    }

    /** Nothing is filled in from words that can only be read in part: "5 dollars" is not ฿5. */
    private fun newValue(said: String, moves: Boolean, otherMoney: String?): SpokenExpense {
        val value = said.withoutEndings(words.burmeseInto)
        val number = (grammar.numbersIn(value) ?: return SpokenExpense()).also { if (it.size > 1) return SpokenExpense() }.singleOrNull()
        val day = grammar.dayIn(value)
        val name = grammar.thingIn((if (number != null) value.replaceRange(number, " ") else value).without(listOfNotNull(day)))
        val choice = name?.let { grammar.choicesIn(it, spending, subCategories) }?.singleOrNull()
        if (number != null && name != null && choice == null) return SpokenExpense()
        val onlyFiles = moves || listOfNotNull(choice?.category?.name, choice?.subCategory?.name).any { name.orEmpty().isPartOf(it) }
        return SpokenExpense(
            amount = number?.let(value::substring),
            category = name.takeIf { choice != null },
            note = name.takeUnless { onlyFiles }?.let(grammar::spelled),
            day = day,
            currency = otherMoney,
        )
    }

    /** Not when it is all there is: ဈေး is the price, and the market too. */
    private fun withoutField(name: String, field: String): String = name.removePrefix(field).removeSuffix(field).trim().ifEmpty { name }

    private fun String.without(all: List<String>): String = grammar.without(this, all)

    private fun String.withoutStarts(starts: List<String>): String {
        var left = this
        while (true) left = left.drop((starts.firstOrNull { left.startsWithWord(it) } ?: return left).length).trimStart(*MARKS)
    }

    private fun String.withoutEndings(endings: List<String>): String {
        var left = trimEnd()
        while (true) left = left.dropLast((endings.firstOrNull { left.endsWith(it, ignoreCase = true) } ?: return left).length).trimEnd(*MARKS)
    }

    private fun String.startsWithWord(word: String): Boolean =
        startsWith(word, ignoreCase = true) && !(word.isAscii() && getOrNull(word.length).isAsciiWordChar())

    private fun String.isAscii(): Boolean = all { it.code < CommandGrammar.ASCII_LIMIT }

    private fun String.isBurmese(): Boolean = first() in '\u1000'..'\u109F'

    private companion object {
        val MARKS = charArrayOf(' ', '.', ',', '!', '?')

        /** แก้ว is a cup or a glass, but แก้วัน is change the day. */
        val CUP = Regex("^แก้ว(?!ั)")

        /** အပြင်, outside, ends as ပြင်, change, does. */
        const val OUTSIDE = "အပြင်"

        /** A phone may write "to 70" down as "two 70". */
        val ENGLISH_TO = Regex("""(?:^|\s)(?:(?:to|into)(?=\s|$)|(?:two|too|2)(?=\s+\d))""", RegexOption.IGNORE_CASE)
        val THAI_TO = Regex("เป็น")
        val THAI_INTO = Regex("ไปที่|ไปยัง|ไป|เป็น")

        /** The first one, as ထဲကို follows a new category. Not the ကို of cola, of ကိုယ်, own, or of ကိုက်, bite. */
        val BURMESE_TO = Regex("ကို(?!ယ်|က်|လာ|ကာ)")

        /** What stood beside a number or a day: "from 88", "yesterday's". */
        val LEFT_OVER = Regex("""(?<![^\s])(?:from|['’]s)(?=\s|$)|จาก(?=\s|$)""", RegexOption.IGNORE_CASE)
    }
}
