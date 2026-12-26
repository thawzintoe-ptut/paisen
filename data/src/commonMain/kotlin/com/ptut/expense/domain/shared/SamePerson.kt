package com.ptut.expense.domain.shared

/**
 * Who a name is across groups: the [Person] typed on this phone, else the account that claimed it, else the
 * name itself. One account is one person under any names, and so are two people joined here by hand,
 * unless [joinedByHand] is off.
 */
class SamePerson(snapshot: SharedSnapshot, joinedByHand: Boolean = true) {
    private val members = snapshot.groups.flatMap { it.members }.associateBy { it.id }
    private val into = mutableMapOf<String, String>()

    init {
        members.values.forEach { member -> member.claimedByUid?.let { join(member.ownKey(), accountKey(it)) } }
        if (joinedByHand) snapshot.personMatches.filter { it.same }.forEach { join(keyOf(it.one), keyOf(it.other)) }
    }

    fun keyOf(member: Member): String = root(member.ownKey())

    fun keyOf(person: Person): String = root(person.id)

    /** Who a saved [idOf] stands for now. */
    fun keyOf(id: String): String = members[id]?.let(::keyOf) ?: root(id)

    /** What to save about the person behind [members]: a bare name is saved by its member, so it still fits once claimed. */
    fun idOf(members: List<Member>): String =
        members.firstNotNullOfOrNull { it.personId } ?: members.firstNotNullOfOrNull { it.claimedByUid }?.let(::accountKey) ?: members.first().id

    private fun join(one: String, other: String) {
        val (kept, joined) = listOf(root(one), root(other)).sortedWith(BestKey)
        if (kept != joined) into[joined] = kept
    }

    private tailrec fun root(key: String): String {
        val next = into[key] ?: return key
        return root(next)
    }

    private fun Member.ownKey(): String = personId ?: claimedByUid?.let(::accountKey) ?: (NAME + name.lowercase())

    private fun accountKey(uid: String): String = ACCOUNT + uid

    private companion object {
        const val ACCOUNT = "uid:"
        const val NAME = "name:"

        /** A person on this phone names the row, so archiving them still finds it. */
        val BestKey: Comparator<String> = compareBy<String> { it.startsWith(ACCOUNT) || it.startsWith(NAME) }.thenBy { it }
    }
}

/** Who is archived, by [SamePerson.keyOf]. Joined by hand with someone who is not, they are active again. */
fun SharedSnapshot.archivedPeople(who: SamePerson, apart: SamePerson): Set<String> {
    val archived = people.groupBy(apart::keyOf).filterValues { same -> same.all { it.archived } }.keys
    val names = groups.flatMap { it.members }.map { who.keyOf(it) to apart.keyOf(it) } + people.map { who.keyOf(it) to apart.keyOf(it) }
    return names.groupBy({ it.first }, { it.second }).filterValues { archived.containsAll(it) }.keys
}

/** The people a new split can take, one for each person however many names they have here. */
fun SharedSnapshot.knownPeople(who: SamePerson = SamePerson(this)): List<Person> = people.filterNot { it.archived }.distinctBy(who::keyOf)
