package com.ptut.expense.domain.shared

/** "Two people are called Aye. Same person?", asked where only the name matches. */
data class SamePersonQuestion(val name: String, val one: PersonSummary, val other: PersonSummary)

/** The first two of [people] with one name that nobody has answered for. */
internal fun SharedSnapshot.samePersonQuestion(people: List<PersonSummary>, who: SamePerson): SamePersonQuestion? {
    val answered = personMatches.map { setOf(who.keyOf(it.one), who.keyOf(it.other)) }.toSet()
    val named = people.flatMap { person -> person.names().distinctBy { it.lowercase() }.map { it to person } }
    return named.groupBy({ (name, _) -> name.lowercase() }).values.firstNotNullOfOrNull { it.firstOpenPair(answered) }
}

private fun List<Pair<String, PersonSummary>>.firstOpenPair(answered: Set<Set<String>>): SamePersonQuestion? {
    forEachIndexed { index, (name, one) ->
        drop(index + 1).forEach { (_, other) ->
            if (setOf(one.key, other.key) !in answered && !typedSideBySide(one, other)) return SamePersonQuestion(name, one, other)
        }
    }
    return null
}

/** Two names nobody claimed, both still in one group: whoever typed the second one meant someone else. */
private fun typedSideBySide(one: PersonSummary, other: PersonSummary): Boolean {
    fun PersonSummary.typedIn() = members.filter { !it.archived && it.claimedByUid == null }.map { it.groupId }.toSet()
    return one.typedIn().any { it in other.typedIn() }
}

private fun PersonSummary.names(): List<String> = (members.map { it.name } + people.map { it.name }).map { it.trim() }
