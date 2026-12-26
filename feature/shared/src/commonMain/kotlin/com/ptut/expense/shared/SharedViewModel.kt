package com.ptut.expense.shared

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ptut.expense.domain.HomeMoney
import com.ptut.expense.domain.SUBSCRIPTION_STOP_MILLIS
import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.Separators
import com.ptut.expense.domain.format
import com.ptut.expense.domain.runSuspendCatching
import com.ptut.expense.domain.shared.CreateGroupUseCase
import com.ptut.expense.domain.shared.CreatePersonGroupUseCase
import com.ptut.expense.domain.shared.Currencies
import com.ptut.expense.domain.shared.DismissRefusedChangeUseCase
import com.ptut.expense.domain.shared.GetSharedHomeUseCase
import com.ptut.expense.domain.shared.GroupType
import com.ptut.expense.domain.shared.NewMember
import com.ptut.expense.domain.shared.ObserveRefusedChangesUseCase
import com.ptut.expense.domain.shared.ObserveSharedSnapshotUseCase
import com.ptut.expense.domain.shared.ObserveSyncStatusUseCase
import com.ptut.expense.domain.shared.Overall
import com.ptut.expense.domain.shared.Person
import com.ptut.expense.domain.shared.PersonBalance
import com.ptut.expense.domain.shared.PollSyncUseCase
import com.ptut.expense.domain.shared.RepeatFrequency
import com.ptut.expense.domain.shared.RepeatRule
import com.ptut.expense.domain.shared.SharedHome
import com.ptut.expense.domain.shared.SharedSnapshot
import com.ptut.expense.domain.shared.balanceKey
import com.ptut.expense.domain.shared.formatMinor
import com.ptut.expense.domain.shared.money
import com.ptut.expense.domain.shared.moneyFormat
import com.ptut.expense.domain.shared.typedText
import com.ptut.expense.domain.shared.withMe
import com.ptut.expense.domain.usage.UsageEvent
import com.ptut.expense.domain.usage.UsageLog
import com.ptut.expense.locale.AppText
import com.ptut.expense.sync.GroupSyncStatus
import com.ptut.expense.sync.RefusedChange
import com.ptut.expense.sync.SyncHealth
import com.ptut.expense.ui.ToastMessage
import com.ptut.expense.ui.ToastMessages
import com.ptut.expense.ui.ToastTone
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SharedGroupRowUiModel(
    val id: String,
    val name: String,
    val icon: String,
    val detail: String,
    val word: String,
    val amount: String,
    val tone: BalanceTone,
    /** The green label: there are bills here, and no payment left is yours. */
    val settled: Boolean,
    /** "Mali added 2": what others wrote since this phone last opened the group (research finding 5). */
    val news: String? = null,
)

/**
 * p26's top for one money: the net, what it counts in (#48), and its two halves as one line,
 * "You're owed ฿1,800 · you owe ฿250". [oweLine] is null while you owe nobody in this money.
 * [showHalves] is false when one half is zero: the line would only repeat the net above it.
 */
data class OverallUiModel(
    val label: String,
    val amount: Satang,
    val money: HomeMoney,
    val tone: BalanceTone,
    val owedLine: String,
    val oweLine: String?,
    val showHalves: Boolean = oweLine != null,
)

/** One person on the People card: one face per money you share with them (#48). */
data class SharedPersonUiModel(
    val name: String,
    val word: String,
    val amount: String,
    val tone: BalanceTone,
    /** The green tick: you have shared something, and nothing of it is open. */
    val settled: Boolean,
)

/** The one payment to make next: the largest you owe, and the record-payment screen it opens. */
data class PayNextUiModel(
    val title: String,
    /** "and 2 more you owe"; null when this is the only payment. */
    val line: String?,
    val groupId: String,
    val fromMemberId: String,
    val toMemberId: String,
    /** Record payment's prefill, as the routes carry amounts ("350.00"): the same figure as [title]. */
    val amount: String,
)

/** #194: one change a group refused and that group has since left this phone, as "QA4 didn't accept: Dinner ฿80.00". */
data class LostChangeUiModel(val id: String, val line: String)

sealed interface SharedUiState {
    /** What groups no longer here would not take; a member removed while offline reads theirs here. */
    val lost: List<LostChangeUiModel>

    /** The groups are not read yet; never shown as "nothing shared", which would be wrong for a frame. */
    data object Loading : SharedUiState {
        override val lost: List<LostChangeUiModel> = emptyList()
    }

    /** p34: before any group exists. */
    data class Empty(val people: List<Person>, override val lost: List<LostChangeUiModel> = emptyList()) : SharedUiState

    data class Ready(
        /** One per money the groups count in, the home's first; two moneys are never one figure (#48). */
        val overall: List<OverallUiModel>,
        val groups: List<SharedGroupRowUiModel>,
        val knownPeople: List<Person>,
        val people: List<SharedPersonUiModel> = emptyList(),
        /** Null while you owe nobody. */
        val payNext: PayNextUiModel? = null,
        val query: String,
        /** #196: "2 changes waiting to sync", or null when everything is up to date. */
        val syncLine: String? = null,
        /** #218: shared groups on a phone whose session ended. The line offers Sign in. */
        val signedOut: Boolean = false,
        override val lost: List<LostChangeUiModel> = emptyList(),
    ) : SharedUiState
}

/**
 * #136: the v2 home. One question first, "am I up or down overall", then groups, then people.
 * Every figure comes from the log through the derivations in `domain/shared` (p36).
 */
class SharedViewModel(
    observeSnapshot: ObserveSharedSnapshotUseCase,
    observeSyncStatus: ObserveSyncStatusUseCase,
    /** #196: the tab pulls while it is open, so its totals are never older than half a minute. */
    pollSync: PollSyncUseCase,
    private val getSharedHome: GetSharedHomeUseCase,
    private val createGroupUseCase: CreateGroupUseCase,
    private val createPersonGroup: CreatePersonGroupUseCase,
    observeRefused: ObserveRefusedChangesUseCase = ObserveRefusedChangesUseCase(),
    private val dismissRefused: DismissRefusedChangeUseCase = DismissRefusedChangeUseCase(),
    private val toasts: ToastMessages? = null,
    /** #115: a count per group made here. */
    private val usage: UsageLog = UsageLog.None,
    /** Where the snapshot is mapped; tests hand in their own. */
    private val work: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {

    private val snapshot = observeSnapshot()
    private val query = MutableStateFlow("")

    // Polling rides on the status flow, so the five-flow combine below stays typed.
    private val polledStatus = combine(observeSyncStatus(), pollSync()) { status, _ -> status }

    val uiState: StateFlow<SharedUiState> = combine(snapshot, query, polledStatus, observeRefused()) { snapshot, query, status, refused ->
        // A group still here shows its own refusals on its screen; only the ones left behind show here.
        val here = snapshot.groups.map { it.id }.toSet()
        val lost = refused.filterNot { it.groupId in here }.map { it.lostLine() }
        // The repository starts on Empty itself until Room answers; "Start a group" then would invite a stray one.
        if (snapshot === SharedSnapshot.Empty) {
            SharedUiState.Loading
        } else if (snapshot.groups.isEmpty()) {
            SharedUiState.Empty(snapshot.people, lost)
        } else {
            getSharedHome(snapshot, query).ready(snapshot, query).copy(syncLine = status.line(), signedOut = status.health == SyncHealth.SignedOut, lost = lost)
        }
    }.flowOn(work).stateIn(viewModelScope, SharingStarted.WhileSubscribed(SUBSCRIPTION_STOP_MILLIS), SharedUiState.Loading)

    fun dismissLost(id: String) {
        viewModelScope.launch {
            runSuspendCatching { dismissRefused(id) }
                .onFailure { toasts?.show(ToastMessage(AppText.copy.common.notDone, tone = ToastTone.Error)) }
        }
    }

    private fun RefusedChange.lostLine(): LostChangeUiModel {
        val text = AppText.copy.shared
        val group = groupName ?: text.group
        val amount = amountMinor?.let { minor -> currency?.let { formatMinor(minor, Currencies.of(it)) } }
        val what = listOfNotNull(title.takeIf { it.isNotBlank() }, amount).joinToString(" ")
        return LostChangeUiModel(id, if (what.isEmpty()) text.home.lostChange(group) else text.home.lost(group, what))
    }

    /** Quiet when all is sent: the line is there only while something waits or was refused. */
    private fun GroupSyncStatus.line(): String? {
        val text = AppText.copy.shared
        return when {
            health == SyncHealth.SignedOut -> text.sync.signedOutHome
            health == SyncHealth.EndingElsewhere -> text.sync.endingElsewhere(waiting)
            refused > 0 -> text.home.refused(refused)
            health == SyncHealth.Waiting -> text.changesWaiting(waiting)
            health == SyncHealth.Offline -> text.offlineWaiting(waiting)
            else -> null
        }
    }

    fun search(text: String) {
        query.value = text
    }

    /** #141: a group, then its detail. [onCreated] gets the new group's id. #48: [currency] stays the group's for good. */
    fun createGroup(name: String, type: GroupType, icon: String, members: List<NewMember>, currency: String, onCreated: (String) -> Unit) {
        // A second tap while the first is saving would make a second group.
        if (creating) return
        creating = true
        viewModelScope.launch {
            try {
                runSuspendCatching { createGroupUseCase(name, type, icon, members, currency).also { snapshot.awaitGroup(it) } }
                    .onSuccess { usage.log(UsageEvent.GroupCreated) }
                    .onSuccess(onCreated)
                    .onFailure { toasts?.show(ToastMessage(AppText.copy.common.notDone, tone = ToastTone.Error)) }
            } finally {
                creating = false
            }
        }
    }

    private var creating = false

    /** #141: a one-off bill with one person is a group of two behind the scenes, named after them. */
    fun addPerson(name: String, personId: String?, onCreated: (String) -> Unit) {
        if (adding) return
        adding = true
        viewModelScope.launch {
            try {
                runSuspendCatching { createPersonGroup(name, personId, GroupType.Other.defaultIcon()).also { snapshot.awaitGroup(it) } }
                    .onSuccess { usage.log(UsageEvent.GroupCreated) }
                    .onSuccess(onCreated)
                    .onFailure { toasts?.show(ToastMessage(AppText.copy.common.notDone, tone = ToastTone.Error)) }
            } finally {
                adding = false
            }
        }
    }

    private var adding = false

    private fun SharedHome.ready(snapshot: SharedSnapshot, query: String): SharedUiState.Ready {
        val text = AppText.copy.shared
        val emptyGroups = groups.filter { it.isEmpty }.map { it.group.id }.toSet()
        val sharedBefore = people.filterNot { emptyGroups.containsAll(it.groupIds) }.map { it.key }.toSet()
        val groupRows = groups.map { summary ->
            val group = summary.group
            // Never "settled up" over a payment still to make: a zero net shows the part I owe.
            val balance = summary.net - summary.hiddenDebt
            val detail = buildList {
                // A group named after its one other person would say that name twice.
                val other = summary.others.singleOrNull()?.name?.takeIf { it != group.name }
                add(other?.let(text.home.youAnd) ?: text.home.peopleCount(group.activeMembers.size))
                summary.currencies.takeIf { it.isNotEmpty() }?.let { add(it.joinToString(", ")) }
                // p26's "rent repeats 1st" (#136, #185).
                summary.repeat?.let { add(it.shortLine()) }
            }.joinToString(Separators.DOT)
            SharedGroupRowUiModel(
                id = group.id,
                name = group.name,
                icon = group.icon,
                detail = detail,
                word = when (balance.tone()) {
                    BalanceTone.Owed -> text.youAreOwed
                    BalanceTone.Owe -> text.youOwe
                    BalanceTone.Settled -> if (summary.isEmpty) text.detail.nothingToSettle else text.settledUp
                },
                amount = balance.magnitude().format(group.moneyFormat()),
                tone = balance.tone(),
                settled = balance == Satang.Zero && !summary.isEmpty,
                news = summary.newFrom.takeIf { it.isNotEmpty() }?.let { authors ->
                    authors.distinct().singleOrNull()?.let { text.home.addedSince(group.displayName(it), authors.size) }
                        ?: text.home.newSince(authors.size)
                },
            )
        }
        return SharedUiState.Ready(
            overall = overall.map { it.uiModel() },
            groups = groupRows,
            knownPeople = knownPeople,
            people = people.openFirst().map { it.uiModel(sharedBefore = it.key in sharedBefore) },
            payNext = payNext(snapshot),
            query = query,
        )
    }

    /**
     * The largest debt in the home's money, else in the first money you owe in; the line counts
     * everyone else you owe. Amounts in two moneys are never compared (#48).
     */
    private fun SharedHome.payNext(snapshot: SharedSnapshot): PayNextUiModel? {
        val owed = people.filter { it.amount < Satang.Zero }
        val homeCode = overall.firstOrNull()?.currency
        val first = owed.filter { it.currency == homeCode }.minByOrNull { it.amount } ?: owed.minByOrNull { it.amount } ?: return null
        // The group where this person's balance with you is most negative is where the payment goes.
        val (group, member, debt) = first.groupIds.mapNotNull { id -> snapshot.group(id)?.takeIf { it.meMemberId != null } }
            .flatMap { group ->
                val balances = snapshot.withMe(group.id)
                group.members.filter { it.balanceKey() == first.key && !group.isMe(it.id) && (balances[it.id] ?: Satang.Zero) < Satang.Zero }
                    .map { member -> Triple(group, member, balances.getValue(member.id)) }
            }
            .minByOrNull { it.third } ?: return null
        val text = AppText.copy.shared.home
        // One row per person per money, so count people, not rows.
        val others = owed.map { it.key }.distinct().count { it != first.key }
        return PayNextUiModel(
            title = text.pay(group.displayName(member.id), debt.magnitude().format(group.moneyFormat())),
            line = if (others == 0) null else text.andMore(others),
            groupId = group.id,
            fromMemberId = checkNotNull(group.meMemberId),
            toMemberId = member.id,
            amount = group.money.typedText(debt.magnitude().toMinorUnits()),
        )
    }
}

private fun PersonBalance.uiModel(sharedBefore: Boolean) = SharedPersonUiModel(
    name = name,
    word = amount.tone().personWord(),
    amount = amount.magnitude().format(Currencies.of(currency).toHomeMoney()),
    tone = amount.tone(),
    settled = sharedBefore && amount == Satang.Zero,
)

private fun Overall.uiModel(): OverallUiModel {
    val text = AppText.copy.shared.home
    val money = Currencies.of(currency).toHomeMoney()
    return OverallUiModel(
        label = when (net.tone()) {
            BalanceTone.Owed -> text.overallOwed
            BalanceTone.Owe -> text.overallOwe
            BalanceTone.Settled -> if (youOwe > Satang.Zero) AppText.copy.shared.evenOut else text.allSettledUp
        },
        amount = net.magnitude(),
        money = money,
        tone = net.tone(),
        owedLine = text.owedLine(owedToYou.format(money)),
        oweLine = text.oweLine(youOwe.format(money)).takeIf { youOwe > Satang.Zero },
        showHalves = owedToYou > Satang.Zero && youOwe > Satang.Zero,
    )
}

/** "rent repeats 1st" for a monthly repeat, "internet repeats weekly" for the rest. */
private fun RepeatRule.shortLine(): String {
    val name = description.lowercase()
    val text = AppText.copy.shared.home
    return when (frequency) {
        RepeatFrequency.Monthly -> text.repeatsMonthly(name, start.day.ordinal(), start.day)
        RepeatFrequency.Weekly -> text.repeatsWeekly(name)
        RepeatFrequency.TwoWeeks -> text.repeatsTwoWeeks(name)
        RepeatFrequency.Yearly -> text.repeatsYearly(name)
    }
}

/**
 * Whoever has money open, then the settled ones. "Settled up" names no money, so a person is there
 * once for it, and only when square in every money.
 */
private fun List<PersonBalance>.openFirst(): List<PersonBalance> {
    val open = filter { it.amount != Satang.Zero }
    val square = filter { it.amount == Satang.Zero && open.none { other -> other.key == it.key } }.distinctBy { it.key }
    return open + square
}
