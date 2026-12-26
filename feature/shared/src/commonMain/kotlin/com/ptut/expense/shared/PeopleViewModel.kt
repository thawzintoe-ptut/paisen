package com.ptut.expense.shared

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ptut.expense.domain.Home
import com.ptut.expense.domain.SUBSCRIPTION_STOP_MILLIS
import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.format
import com.ptut.expense.domain.runSuspendCatching
import com.ptut.expense.domain.shared.CreatePersonGroupUseCase
import com.ptut.expense.domain.shared.Currencies
import com.ptut.expense.domain.shared.GetPeopleBalancesUseCase
import com.ptut.expense.domain.shared.GroupType
import com.ptut.expense.domain.shared.ObserveSharedSnapshotUseCase
import com.ptut.expense.domain.shared.Person
import com.ptut.expense.domain.shared.PersonSummary
import com.ptut.expense.domain.shared.SetPersonArchivedUseCase
import com.ptut.expense.locale.AppText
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

/**
 * One person (Sky p31): their groups and one balance across them, one row per money those groups
 * count in (#48). [personId] null is a name only.
 */
data class PeopleRowUiModel(
    val key: String,
    val personId: String?,
    val name: String,
    val detail: String,
    val word: String,
    val amount: String,
    val tone: BalanceTone,
    val archived: Boolean,
)

data class PeopleUiState(
    /** The balances are still being worked out, so an empty list is not "nobody" yet. */
    val loading: Boolean = true,
    val rows: List<PeopleRowUiModel> = emptyList(),
    val knownPeople: List<Person> = emptyList(),
    val query: String = "",
)

/**
 * #141: everyone you split with, behind "People >" on Shared. A person with history is archived,
 * never deleted: they fade, keep their past splits, and join no new one (#56, #133).
 */
class PeopleViewModel(
    observeSnapshot: ObserveSharedSnapshotUseCase,
    private val getPeopleBalances: GetPeopleBalancesUseCase,
    private val setPersonArchived: SetPersonArchivedUseCase,
    private val createPersonGroup: CreatePersonGroupUseCase,
    private val toasts: ToastMessages? = null,
    /** Where the snapshot is mapped; tests hand in their own. */
    private val work: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {

    private val snapshot = observeSnapshot()
    private val query = MutableStateFlow("")

    private val balances: StateFlow<PeopleUiState> = combine(snapshot, query) { snapshot, query ->
        val people = getPeopleBalances(snapshot, query)
        PeopleUiState(loading = !snapshot.read, rows = people.rows.map { it.row() }, knownPeople = people.knownPeople)
    }.flowOn(work).stateIn(viewModelScope, SharingStarted.WhileSubscribed(SUBSCRIPTION_STOP_MILLIS), PeopleUiState())

    // The typed text skips [work]: a field that waits for its own letters can lose some.
    val uiState: StateFlow<PeopleUiState> = combine(balances, query) { balances, query -> balances.copy(query = query) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(SUBSCRIPTION_STOP_MILLIS), PeopleUiState())

    fun search(text: String) {
        query.value = text
    }

    fun setArchived(personId: String, archived: Boolean) {
        viewModelScope.launch {
            runSuspendCatching { setPersonArchived(personId, archived) }
                .onFailure { toasts?.show(ToastMessage(AppText.copy.common.notDone, tone = ToastTone.Error)) }
        }
    }

    /** The dashed ADD PERSON row: a one-off bill, a group of two named after them, like Shared's. */
    fun addPerson(name: String, personId: String?, onCreated: (String) -> Unit) {
        // A second tap while the first is saving would make a second group.
        if (adding) return
        adding = true
        viewModelScope.launch {
            try {
                runSuspendCatching { createPersonGroup(name, personId, GroupType.Other.defaultIcon()).also { snapshot.awaitGroup(it) } }
                    .onSuccess(onCreated)
                    .onFailure { toasts?.show(ToastMessage(AppText.copy.common.notDone, tone = ToastTone.Error)) }
            } finally {
                adding = false
            }
        }
    }

    private var adding = false

    private fun PersonSummary.row(): PeopleRowUiModel {
        val text = AppText.copy.shared
        return when (this) {
            is PersonSummary.InGroups -> PeopleRowUiModel(
                key = "${balance.key}:${balance.currency}",
                personId = person?.id,
                name = balance.name,
                detail = if (archived) text.person.archived else groupNames.joinToString(", "),
                word = balance.amount.tone().personWord(),
                amount = balance.amount.magnitude().format(Currencies.of(balance.currency).toHomeMoney()),
                tone = balance.amount.tone(),
                archived = archived,
            )

            is PersonSummary.InNoGroup -> PeopleRowUiModel(
                key = person.id,
                personId = person.id,
                name = person.name,
                detail = if (person.archived) text.person.archived else text.person.inNoGroup,
                word = BalanceTone.Settled.personWord(),
                amount = Satang.Zero.format(Home.money),
                tone = BalanceTone.Settled,
                archived = person.archived,
            )
        }
    }
}
