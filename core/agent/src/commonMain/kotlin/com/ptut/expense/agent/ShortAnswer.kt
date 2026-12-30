package com.ptut.expense.agent

/** A whole sentence that only answers the talking panel. */
enum class ShortAnswer {
    Yes,
    No,
    Undo,
    Stop,

    /** "Save it", "change it", "delete it": a yes to that one question. "Save it" must never answer "Delete it?". */
    Save,
    Change,
    Delete,
    ;

    companion object {
        /** A no may go on, "no, don't", since it changes nothing. Any other answer is the whole sentence or none. */
        fun of(said: String): ShortAnswer? {
            val answer = said.lowercase().replace('’', '\'').map { if (it in MARKS) ' ' else it }.joinToString("").split(' ').filter(String::isNotEmpty).joinToString(" ")
            val words = GrammarWords
            if (words.no.any { answer.startsWithWord(it) }) return No
            whole(answer)?.let { return it }
            // "Yes, delete it".
            val yes = words.yes.firstOrNull { answer.startsWith("$it ") } ?: return null
            return of(answer.drop(yes.length)).takeIf { it == Yes || it == Save || it == Change || it == Delete }
        }

        /** What "no, 70" says it should have been. Null for a no that only refuses, "don't save 70". */
        fun afterNo(said: String): String? =
            leadingNo.find(said)?.let { said.drop(it.value.length) }?.takeUnless { it.isBlank() || of(it) == No }

        private fun whole(answer: String): ShortAnswer? {
            var left = answer
            while (left.isNotEmpty()) {
                meanings.firstOrNull { (_, all) -> left in all }?.let { (meaning, _) -> return meaning }
                left = left.dropLast((endings.firstOrNull { left.endsWith(it) } ?: return null).length).trimEnd()
            }
            return null
        }

        /** Thai puts no space after its no: ไม่ลบ. */
        private fun String.startsWithWord(no: String): Boolean = startsWith(no) && (no == THAI_NO || length == no.length || this[no.length] == ' ')

        private val meanings: List<Pair<ShortAnswer, Set<String>>> = with(GrammarWords) {
            listOf(
                Yes to yes.toSet(),
                Undo to undo.toSet(),
                Stop to stop.toSet(),
                Save to save.withIt(),
                Change to change.withIt(),
                Delete to delete.withIt(),
            )
        }

        private val endings = GrammarWords.asking + GrammarWords.burmeseAsking + "เลย"

        private fun List<String>.withIt(): Set<String> = flatMap { listOf(it, "$it it", "$it that", "$it this") }.toSet()

        /** Thai and Burmese put no space before a number, and ไม่ alone also starts ไม่เอา, "don't want". */
        private val leadingNo =
            Regex("""^\s*(?:(?:${GrammarWords.notThat.joinToString("|")})(?:${GrammarWords.asking.joinToString("|")})?(?=[$MARKS\s0-9๐-๙၀-၉]|$)[$MARKS\s]*)+""", RegexOption.IGNORE_CASE)

        private const val MARKS = ".,!?။၊"
        private const val THAI_NO = "ไม่"
    }
}
