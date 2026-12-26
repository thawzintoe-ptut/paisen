package com.ptut.expense.domain.shared

import com.ptut.expense.domain.HomeTime
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.minus

/**
 * Who still matters day to day: money is open, or they are in a group and a bill, a payment or their
 * joining is at most [QUIET_DAYS] old. Everyone else is quiet, never deleted, and back with the next bill.
 */
class ActivePeople(snapshot: SharedSnapshot, today: LocalDate, who: SamePerson = SamePerson(snapshot)) {
    private val newestRow = snapshot.newestRowByMember()
    private val hiddenAt = snapshot.hiddenPeople.entries.groupBy({ who.keyOf(it.key) }, { it.value }).mapValues { (_, times) -> times.max() }
    private val since = today.minus(QUIET_DAYS, DateTimeUnit.DAY).atStartOfDayIn(HomeTime).toEpochMilliseconds()

    operator fun contains(person: PersonBalance): Boolean =
        person.open || (person.members.any { !it.archived } && person.lastSeen() >= since && !isHidden(person))

    /** Hidden by hand, until open money or anything newer brings them back. */
    fun isHidden(person: PersonBalance): Boolean = !person.open && (hiddenAt[person.key] ?: return false) >= person.lastSeen()

    private fun PersonBalance.lastSeen(): Long = members.maxOf { maxOf(it.createdAtEpochMillis, newestRow[it.id] ?: 0) }

    companion object {
        const val QUIET_DAYS = 90
    }
}
