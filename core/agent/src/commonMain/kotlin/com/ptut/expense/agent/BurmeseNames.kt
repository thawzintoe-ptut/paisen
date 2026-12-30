package com.ptut.expense.agent

/**
 * The name of an expense as a dictionary has it: "ကော်ဖီသောက်လိုက်တယ်", drank a coffee, is ကော်ဖီ. Burmese puts the
 * verb and its particles last and leaves no space, so they come off the end one at a time.
 */
internal class BurmeseNames(private val words: GrammarWords = GrammarWords) {

    private val verbs = (words.burmeseVerbs + words.burmeseVerbsBeforeEnding).sortedByDescending { it.length }
    private val verbEndings = words.burmeseClosings + words.burmeseEndings + words.burmeseAfterVerb
    private val beforeEndings = verbs + words.burmeseVerbsInNames + verbEndings

    /** [isStart] is false where something stood before [text], an amount: "၆၀ ပဲ" is only 60, and "ပဲ ၆၀" is beans. */
    fun nameIn(text: String, isStart: Boolean = true): String {
        if (text.none { it in BURMESE }) return text
        val said = text.split(' ').filterNot { it in words.burmeseFiller }
        val name = said.foldIndexed(if (isStart) "" else " ") { at, before, word ->
            val whole = before + if (at == said.lastIndex) word else word.withoutObjectMarker()
            (if (words.burmeseClosings.any(word::endsWith)) whole.withoutEndings() else whole) + " "
        }
        return name.withoutEndings().trim()
    }

    fun spelled(name: String): String = words.burmeseSpelling.entries.fold(name) { left, (wrong, right) -> left.replace(wrong, right) }

    private fun String.withoutEndings(): String {
        var left = trimEnd()
        var isAfterVerb = false
        while (words.burmeseNouns.none(left::endsWith)) {
            val ending = left.endingOrNull(isAfterVerb) ?: break
            left = left.dropLast(ending.length).trimEnd()
            isAfterVerb = ending in verbEndings
        }
        return left
    }

    /** [isAfterVerb] is whether what came off last can only follow a verb. */
    private fun String.endingOrNull(isAfterVerb: Boolean): String? {
        val text = this
        fun last(endings: List<String>, fits: (before: String) -> Boolean) = endings.firstOrNull { text.endsWith(it) && fits(text.dropLast(it.length)) }
        return last(words.burmeseClosings + words.burmeseEndings) { it.isNotEmpty() }
            ?: last(words.burmeseAfterVerb) { it.endsInVerb() }
            ?: last(words.burmeseLastWords) { it.endsWith(' ') || it.endsInVerb() }
            ?: last(words.burmeseAfterNoun) { it.isNotEmpty() && !it.trimEnd().endsWith(CREAKY) }
            ?: last(verbs) { !it.endsWith(NOUN_PREFIX) && !it.endsWith(NOT) }?.takeIf { isAfterVerb || it in words.burmeseVerbs }
    }

    private fun String.endsInVerb(): Boolean = trimEnd().let { before -> beforeEndings.any(before::endsWith) }

    /** ကို marks what was bought, and stands in the middle too: ရန်ကုန်ကို ကားခ. */
    private fun String.withoutObjectMarker(): String {
        val noun = removeSuffix(OBJECT)
        return if (noun.isEmpty() || noun.endsWith(CREAKY) || words.burmeseNouns.any(::endsWith)) this else noun
    }

    private companion object {
        val BURMESE = '\u1000'..'\u109F'
        const val OBJECT = "ကို"

        /** The tone of "mother's" in အမေ့အတွက်, for mother. Without what follows it is no word. */
        const val CREAKY = '့'

        /** Makes a noun of the verb after it: အသုံး, use. */
        const val NOUN_PREFIX = 'အ'
        const val NOT = 'မ'
    }
}
