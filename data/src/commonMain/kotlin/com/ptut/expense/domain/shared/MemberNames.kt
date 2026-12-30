package com.ptut.expense.domain.shared

/** What to call [memberId] beside the others, me left out: "Thaw", then "Thaw (2)". Null for one this phone does not know. */
fun SharedGroup.nameToldApart(memberId: String): String? {
    val member = member(memberId) ?: return null
    // By id, which every phone holds the same, so the group agrees on who is which.
    return member.name.numbered(memberId, alike = members.filter { it.name == member.name && !isMe(it.id) }.map { it.id })
}

/** This name on [id], with its place among the ids that share it: "Thaw", then "Thaw (2)". */
fun String.numbered(id: String, alike: List<String>): String {
    val place = alike.sorted().indexOf(id)
    return if (place <= 0) this else "$this (${place + 1})"
}
