package com.ptut.expense.agent

import com.ptut.expense.domain.Category
import com.ptut.expense.domain.SubCategory

/**
 * Takes a sentence apart into words that are all known, for a save nobody confirms. One word it does not know could
 * turn the sentence around ("paid me back", "budget", "15 K"), so then it has no answer.
 */
internal class KnownWords(categories: List<Category>, subCategories: List<SubCategory>, words: GrammarWords = GrammarWords) {

    /** The one category the words file under, those words as they were said, and how many days ago, null where no day was said. */
    class Said(val categoryId: String, val named: String, val daysBack: Int?)

    private sealed interface Meaning {
        data object Plain : Meaning
        data class Day(val back: Int) : Meaning
        data class Files(val categoryIds: Set<String>) : Meaning
    }

    /** A person's own names come last, so theirs replace the words this app came with. */
    private val meanings: Map<String, Meaning> = buildMap {
        words.plain.forEach { put(it, Meaning.Plain) }
        listOf(words.today, words.yesterday, words.twoDaysAgo).forEachIndexed { back, names -> names.forEach { put(it, Meaning.Day(back)) } }
        putAll(files(categories.flatMap { category -> words.categories[category.id].orEmpty().map { it to category.id } }))
        putAll(files(subCategories.filter { sub -> categories.any { it.id == sub.categoryId } }.map { it.name to it.categoryId }))
        putAll(files(categories.map { it.name to it.id }))
    }

    private fun files(names: List<Pair<String, String>>): Map<String, Meaning> = names
        .filter { (name, _) -> name.length > 1 }
        .groupBy({ (name, _) -> name.lowercase() }, { (_, id) -> id })
        .mapValues { (_, ids) -> Meaning.Files(ids.toSet()) }

    /** One way to read the text from some point to its end. */
    private data class Way(val words: Int = 0, val filed: Set<String> = emptySet(), val days: Set<Int> = emptySet(), val named: List<String> = emptyList()) {
        fun after(word: String, meaning: Meaning): Way = when (meaning) {
            Meaning.Plain -> copy(words = words + 1)
            is Meaning.Day -> copy(words = words + 1, days = days + meaning.back)
            is Meaning.Files -> copy(words = words + 1, filed = filed + meaning.categoryIds, named = listOf(word) + named)
        }
    }

    /**
     * Thai and Burmese have no spaces, so every split is tried and the one with the fewest, longest words counts:
     * ค่าน้ำมัน is the cost of fuel, since มัน after ค่าน้ำ, the water bill, is no word here.
     */
    fun read(text: String): Said? {
        val ways = MutableList(text.length + 1) { emptyList<Way>() }
        ways[text.length] = listOf(Way())
        for (at in text.indices.reversed()) {
            val found = if (text[at] in BETWEEN_WORDS) {
                ways[at + 1]
            } else {
                meanings.filter { (word, _) -> text.hasWordAt(at, word) }.flatMap { (word, meaning) ->
                    ways[at + word.length].map { it.after(text.substring(at, at + word.length), meaning) }
                }
            }
            val fewest = found.minOfOrNull { it.words }
            ways[at] = found.filter { it.words == fewest }.distinctBy { it.filed to it.days }
        }
        val way = ways.first().singleOrNull() ?: return null
        if (way.days.size > 1) return null
        return Said(way.filed.singleOrNull() ?: return null, way.named.joinToString(" "), way.days.singleOrNull())
    }

    private fun String.hasWordAt(at: Int, word: String): Boolean = regionMatches(at, word, 0, word.length, ignoreCase = true) &&
        !(word.first().isAsciiWordChar() && getOrNull(at - 1).isAsciiWordChar()) &&
        !(word.last().isAsciiWordChar() && getOrNull(at + word.length).isAsciiWordChar())

    private companion object {
        const val BETWEEN_WORDS = " ,.!?"
    }
}
