package com.ptut.expense.domain.shared

import com.ptut.expense.domain.Home
import com.ptut.expense.domain.HomeTime
import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.dateIn
import com.ptut.expense.domain.matchesQuery
import com.ptut.expense.domain.sum
import com.ptut.expense.domain.today.GetHomeTodayUseCase
import kotlinx.datetime.LocalDate

/** One group on the Shared tab (#136). */
data class GroupSummary(
    val group: SharedGroup,
    /** Mine: above zero I am owed. */
    val net: Satang,
    /** What I still pay while [net] is zero: others owe me as much, with Simplify debts off. Zero otherwise. */
    val hiddenDebt: Satang,
    /** Nothing is shared here yet, so nothing is settled either. */
    val isEmpty: Boolean,
    /** Everyone still in the group but me. */
    val others: List<Member>,
    /** The moneys the group has used, its own first (#48). */
    val currencies: List<String>,
    /** p26's "rent repeats 1st": the first repeat still running (#185). */
    val repeat: RepeatRule?,
    /** Research finding 5: who wrote each row since my last visit, other members only. */
    val newFrom: List<String>,
)

/** p26: the Shared tab, every figure derived from the log (p36). */
data class SharedHome(
    val groups: List<GroupSummary>,
    /** Whoever is active, money first; a search finds the quiet ones too. */
    val people: List<PersonBalance>,
    /** One line per money, the home's first; one settled line in the home's money while nobody owes anybody (#48). */
    val overall: List<Overall>,
    /** The people a new group can take: archived ones join no new split. */
    val knownPeople: List<Person>,
)

/** #136: groups and people whose names match [query], and where I stand overall. */
class GetSharedHomeUseCase(private val homeToday: GetHomeTodayUseCase) {
    operator fun invoke(snapshot: SharedSnapshot, query: String): SharedHome {
        val today = homeToday()
        val people = snapshot.peopleBalances().openFirst()
        val active = ActivePeople(snapshot, today)
        return SharedHome(
            groups = snapshot.groups.filter { it.name.matchesQuery(query) }.map { group ->
                val net = snapshot.myNet(group.id)
                GroupSummary(
                    group = group,
                    net = net,
                    hiddenDebt = if (net == Satang.Zero) -snapshot.withMe(group.id).values.filter { it < Satang.Zero }.sum() else Satang.Zero,
                    isEmpty = snapshot.currentExpenses(group.id).isEmpty() && snapshot.paymentsIn(group.id).isEmpty(),
                    others = group.activeMembers.filterNot { group.isMe(it.id) },
                    currencies = snapshot.currenciesOf(group.id),
                    repeat = snapshot.repeats.firstOrNull { it.groupId == group.id && it.running(today) },
                    newFrom = snapshot.newFromOthers(group),
                )
            },
            people = people.filter { person -> if (query.isBlank()) person in active else person.members.any { it.name.matchesQuery(query) } },
            overall = snapshot.overall().ifEmpty { listOf(Overall(Home.money.code, Satang.Zero, Satang.Zero, Satang.Zero)) },
            knownPeople = snapshot.knownPeople(),
        )
    }
}

/** A row of People (#141). */
sealed interface PersonSummary {
    val name: String
    val archived: Boolean

    /** The people of this phone behind the row: two of them once one account claims both names. */
    val people: List<Person>

    /** The same on both rows of a person with two moneys open, see [SamePerson.keyOf]. */
    val key: String

    /** What a [PersonMatch] or a hide is saved under. */
    val id: String

    /** The names joined here by hand, this one's first; empty when nothing was. */
    val joined: List<String> get() = emptyList()

    val hidden: Boolean get() = false

    val members: List<Member> get() = emptyList()

    /** Found under any of the names they go by. */
    fun matches(query: String): Boolean = (members.map { it.name } + people.map { it.name }).any { it.matchesQuery(query) }

    /** One balance in one money, matched as [peopleBalances] does, and the names of the groups behind it. */
    data class InGroups(
        val balance: PersonBalance,
        override val people: List<Person>,
        override val archived: Boolean,
        override val id: String,
        val groupNames: List<String>,
        override val joined: List<String> = emptyList(),
        override val hidden: Boolean = false,
    ) : PersonSummary {
        override val name: String get() = balance.name
        override val key: String get() = balance.key
        override val members: List<Member> get() = balance.members
    }

    /** #187: a person made in a group that was later forgotten still belongs in the list, settled. */
    data class InNoGroup(
        override val key: String,
        override val people: List<Person>,
        override val archived: Boolean,
        override val joined: List<String> = emptyList(),
    ) : PersonSummary {
        override val name: String get() = people.first().name
        override val id: String get() = people.first().id
    }
}

data class PeopleOverview(
    /** Money first, archived people last (#56). */
    val rows: List<PersonSummary>,
    /** Settled and quiet, see [ActivePeople]: kept for their old bills, out of the way. */
    val inactive: List<PersonSummary>,
    /** Each person once, whatever the search: who a row can be joined with. */
    val everyone: List<PersonSummary>,
    /** The people a new split can take. */
    val knownPeople: List<Person>,
    /** Two rows with one name nobody has answered for yet. */
    val question: SamePersonQuestion? = null,
)

/** #141: everyone I split with whose name matches [query], one row per money still open with them (#48). */
class GetPeopleBalancesUseCase(private val homeToday: GetHomeTodayUseCase) {
    operator fun invoke(snapshot: SharedSnapshot, query: String): PeopleOverview {
        val who = SamePerson(snapshot)
        // The same people before anything was joined by hand, for the names behind a joined row.
        val apart = SamePerson(snapshot, joinedByHand = false)
        val archived = snapshot.archivedPeople(who, apart)
        val people = snapshot.people.groupBy(who::keyOf)
        val balances = snapshot.peopleBalances(who).openFirst()
        val active = ActivePeople(snapshot, homeToday(), who)
        val inGroups = balances.map { balance ->
            val known = people[balance.key].orEmpty()
            PersonSummary.InGroups(
                balance = balance,
                people = known,
                archived = balance.key in archived,
                id = who.idOf(balance.members),
                groupNames = balance.groupIds.mapNotNull { snapshot.group(it)?.name }.distinct(),
                joined = joinedNames(balance.members, known, apart),
                hidden = active.isHidden(balance),
            )
        }
        val alone = (people - balances.map { it.key }.toSet()).map { (key, known) -> PersonSummary.InNoGroup(key, known, archived = key in archived, joined = joinedNames(emptyList(), known, apart)) }
        // Two moneys give a person two rows, never two people.
        val everyone = inGroups.groupBy { it.key }.values.map { it.oneRow() } + alone
        val (rows, quiet) = inGroups.filter { it.matches(query) }.partition { it.balance in active && (it.balance.open || !it.archived) }
        return PeopleOverview(
            rows = rows.sortedBy { it.archived },
            inactive = (quiet + alone.filter { it.matches(query) }).sortedBy { it.archived },
            everyone = everyone,
            knownPeople = snapshot.knownPeople(who),
            question = if (query.isBlank()) snapshot.samePersonQuestion(everyone, who) else null,
        )
    }

    private fun List<PersonSummary.InGroups>.oneRow(): PersonSummary.InGroups =
        first().copy(balance = first().balance.copy(members = flatMap { it.members }), groupNames = flatMap { it.groupNames }.distinct())

    private fun joinedNames(members: List<Member>, people: List<Person>, apart: SamePerson): List<String> {
        val names = members.map { apart.keyOf(it) to it.name } + people.map { apart.keyOf(it) to it.name }
        return names.distinctBy { it.first }.map { it.second }.takeIf { it.size > 1 }.orEmpty()
    }
}

/** #184: the payments that settle a group, and p30's note when it used more than its own money. */
data class GroupSettlement(
    val group: SharedGroup,
    val settlement: Settlement,
    /** The moneys other than the group's own that its expenses used. */
    val otherCurrencies: List<String>,
)

/** #135: who pays whom in [groupId]; null once the group has gone from this phone. */
class GetSettlementUseCase {
    operator fun invoke(snapshot: SharedSnapshot, groupId: String): GroupSettlement? {
        val group = snapshot.group(groupId) ?: return null
        return GroupSettlement(group, snapshot.whoPaysWhom(groupId), snapshot.currenciesOf(groupId).filter { it != group.currency })
    }
}

/** #139: what is owed between two members of a group, and where PromptPay fits (#199). */
data class PaymentBetween(
    val group: SharedGroup,
    /** What the payer owes the payee in the payments the group would settle with (#135). */
    val owed: Satang,
    /** The payee's PromptPay ID, only when I pay: a QR to pay myself is no use. PromptPay moves baht only (#48). */
    val payeePromptPay: String?,
    /** The money comes to me and something is still owed, so I may ask for it. */
    val canAskToPay: Boolean,
    /** My PromptPay ID, in full, for the ask, so they can pay from the chat. Baht only, as [payeePromptPay]. */
    val askPromptPay: String?,
)

/** #139: [fromMemberId] paying [toMemberId] in [groupId]; null once the group has gone from this phone. */
class GetPaymentBetweenUseCase {
    operator fun invoke(snapshot: SharedSnapshot, groupId: String, fromMemberId: String, toMemberId: String): PaymentBetween? {
        val group = snapshot.group(groupId) ?: return null
        val owed = snapshot.whoPaysWhom(groupId).owed(fromMemberId, toMemberId)
        val payee = group.member(toMemberId)
        val canAsk = group.isMe(toMemberId) && owed > Satang.Zero
        return PaymentBetween(
            group = group,
            owed = owed,
            payeePromptPay = payee?.promptPayId?.takeIf { group.isMe(fromMemberId) && group.currency == Currencies.Thb.code },
            canAskToPay = canAsk,
            askPromptPay = payee?.promptPayId?.takeIf { canAsk && group.currency == Currencies.Thb.code },
        )
    }
}

/** p32's filters. */
enum class ActivityFilter { All, Expenses, Payments, Edits }

/** One change on the timeline and the group it is in. [myEffect]: what an added or removed expense means for me, as [effectFor]. */
data class ActivityEntry(val event: SharedEvent, val group: SharedGroup, val myEffect: Satang)

/** The entries of one day in Bangkok. */
data class ActivityDay(val date: LocalDate, val entries: List<ActivityEntry>)

/** #140: one timeline of everything shared, newest first, on [today]. */
data class ActivityFeed(
    /** The group the timeline is about; null for every group, or once it has gone. */
    val group: SharedGroup?,
    val today: LocalDate,
    /** #64: "New since you last looked": others' changes after the mark, kept out of [days]. */
    val fresh: List<ActivityEntry>,
    val days: List<ActivityDay>,
)

/** #140: the changes in [groupId], or in every group when it is null, that [filter] keeps; [since] null makes nothing new. */
class GetActivityUseCase(private val homeToday: GetHomeTodayUseCase) {
    operator fun invoke(snapshot: SharedSnapshot, groupId: String?, filter: ActivityFilter, since: Long?): ActivityFeed {
        val entries = snapshot.events(groupId)
            .filter { it.kept(filter) }
            .mapNotNull { event -> snapshot.group(event.groupId)?.let { group -> ActivityEntry(event, group, event.myEffect(group.meMemberId)) } }
        val (fresh, earlier) = entries.partition { it.group.isNewToMe(it.event.authorMemberId, it.event.atEpochMillis, since) }
        return ActivityFeed(
            group = groupId?.let { snapshot.group(it) },
            today = homeToday(),
            fresh = fresh,
            days = earlier
                .groupBy { it.event.atEpochMillis.dateIn(HomeTime) }
                .map { (date, rows) -> ActivityDay(date, rows) },
        )
    }

    private fun SharedEvent.kept(filter: ActivityFilter): Boolean = when (filter) {
        ActivityFilter.All -> true
        ActivityFilter.Expenses -> this is SharedEvent.ExpenseAdded || this is SharedEvent.ExpenseRemoved
        ActivityFilter.Payments -> this is SharedEvent.PaymentMade || this is SharedEvent.PaymentRemovalChanged
        ActivityFilter.Edits -> this is SharedEvent.ExpenseEdited
    }

    private fun SharedEvent.myEffect(me: String?): Satang = when (this) {
        is SharedEvent.ExpenseAdded -> expense.effectFor(me)
        is SharedEvent.ExpenseRemoved -> last.effectFor(me)
        else -> Satang.Zero
    }
}
