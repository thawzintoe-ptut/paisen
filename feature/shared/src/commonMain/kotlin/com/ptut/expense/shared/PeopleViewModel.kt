package com.ptut.expense.shared

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ptut.expense.domain.Home
import com.ptut.expense.domain.SUBSCRIPTION_STOP_MILLIS
import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.format
import com.ptut.expense.domain.runSuspendCatching
import com.ptut.expense.domain.shared.AnswerSamePersonUseCase
import com.ptut.expense.domain.shared.CreatePersonGroupUseCase
import com.ptut.expense.domain.shared.Currencies
import com.ptut.expense.domain.shared.GetPeopleBalancesUseCase
import com.ptut.expense.domain.shared.GroupType
import com.ptut.expense.domain.shared.ObserveSharedSnapshotUseCase
import com.ptut.expense.domain.shared.Person
import com.ptut.expense.domain.shared.PersonSummary
import com.ptut.expense.domain.shared.SamePersonQuestion
import com.ptut.expense.domain.shared.SeparatePersonUseCase
import com.ptut.expense.domain.shared.SetPersonArchivedUseCase
import com.ptut.expense.domain.shared.SetPersonHiddenUseCase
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
 * One person (Sky p31): their groups and one balance across them, one row per money still open (#48).
 * [person] is who they are and [id] what a join or a hide is saved under. [personIds] are those Archive,
 * or Bring back, would change: none for a name this phone only knows from a group.
 */
data class PeopleRowUiModel(
    val key: String,
    val person: String,
    val id: String,
    val personIds: List<String>,
    val name: String,
    val face: MemberFace,
    val detail: String,
    val word: String,
    val amount: String,
    val tone: BalanceTone,
    val archived: Boolean,
    /** "Joined here: Aye, Snow", for a row that can be separated again. */
    val joined: String?,
    val hidden: Boolean,
    /** Nobody with money open is hidden, and a quiet row is out of the way already. */
    val canHide: Boolean,
)

/** Someone a row can be joined with. */
data class SamePersonChoiceUiModel(val person: String, val id: String, val name: String, val face: MemberFace, val detail: String)

/** "Two people are called Aye. Same person?" and where the two are. */
data class SamePersonQuestionUiModel(val title: String, val line: String, val one: String, val other: String)

data class PeopleUiState(
    /** The balances are still being worked out, so an empty list is not "nobody" yet. */
    val loading: Boolean = true,
    val rows: List<PeopleRowUiModel> = emptyList(),
    /** Settled and quiet for a while: folded away under the others. */
    val inactive: List<PeopleRowUiModel> = emptyList(),
    /** Each person once, whatever is searched for. */
    val everyone: List<SamePersonChoiceUiModel> = emptyList(),
    val question: SamePersonQuestionUiModel? = null,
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
    private val answerSame: AnswerSamePersonUseCase,
    private val separatePerson: SeparatePersonUseCase,
    private val setPersonHidden: SetPersonHiddenUseCase,
    private val createPersonGroup: CreatePersonGroupUseCase,
    private val toasts: ToastMessages? = null,
    /** Where the snapshot is mapped; tests hand in their own. */
    private val work: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {

    private val snapshot = observeSnapshot()
    private val query = MutableStateFlow("")

    private val balances: StateFlow<PeopleUiState> = combine(snapshot, query) { snapshot, query ->
        val people = getPeopleBalances(snapshot, query)
        val faces = snapshot.faces()
        PeopleUiState(
            loading = !snapshot.read,
            rows = people.rows.map { it.row(faces(it.name), active = true) },
            inactive = people.inactive.map { it.row(faces(it.name), active = false) },
            everyone = people.everyone.map { SamePersonChoiceUiModel(it.key, it.id, it.name, faces(it.name), detail = it.detail()) },
            question = people.question?.toUiModel(),
            knownPeople = people.knownPeople,
        )
    }.flowOn(work).stateIn(viewModelScope, SharingStarted.WhileSubscribed(SUBSCRIPTION_STOP_MILLIS), PeopleUiState())

    // The typed text skips [work]: a field that waits for its own letters can lose some.
    val uiState: StateFlow<PeopleUiState> = combine(balances, query) { balances, query -> balances.copy(query = query) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(SUBSCRIPTION_STOP_MILLIS), PeopleUiState())

    fun search(text: String) {
        query.value = text
    }

    fun setArchived(personIds: List<String>, archived: Boolean) = write { personIds.forEach { setPersonArchived(it, archived) } }

    /** Joins two rows, or keeps them two for good. */
    fun answerSamePerson(one: String, other: String, same: Boolean) = write { answerSame(one, other, same) }

    fun separate(id: String) = write { separatePerson(id) }

    fun setHidden(id: String, hidden: Boolean) = write { setPersonHidden(id, hidden) }

    private fun write(change: suspend () -> Unit) {
        viewModelScope.launch {
            runSuspendCatching { change() }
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

    private fun PersonSummary.row(face: MemberFace, active: Boolean): PeopleRowUiModel {
        val balance = (this as? PersonSummary.InGroups)?.balance
        val amount = balance?.amount ?: Satang.Zero
        val money = balance?.let { Currencies.of(it.currency).toHomeMoney() } ?: Home.money
        return PeopleRowUiModel(
            key = "$key:${money.code}",
            person = key,
            id = id,
            // Archiving again changes nothing, so only the ones it can change are offered.
            personIds = people.filter { it.archived == archived }.map { it.id },
            name = name,
            face = face,
            detail = detail(),
            word = amount.tone().personWord(),
            amount = amount.magnitude().format(money),
            tone = amount.tone(),
            archived = archived,
            joined = joined.takeIf { it.isNotEmpty() }?.let { AppText.copy.shared.person.joinedHere(it.joinToString(", ")) },
            hidden = hidden,
            canHide = active && balance?.open == false,
        )
    }

    private fun PersonSummary.detail(): String {
        val text = AppText.copy.shared.person
        return when {
            archived -> text.archived
            hidden -> text.hidden
            else -> groups() ?: text.inNoGroup
        }
    }

    private fun PersonSummary.groups(): String? = (this as? PersonSummary.InGroups)?.groupNames?.joinToString(", ")

    private fun SamePersonQuestion.toUiModel(): SamePersonQuestionUiModel {
        val text = AppText.copy.shared.person
        val places = listOfNotNull(one.groups(), other.groups())
        return SamePersonQuestionUiModel(
            title = text.samePerson(name),
            line = when {
                places.isEmpty() -> text.neitherInGroup
                places.size == 1 -> text.oneInNoGroup(places.single())
                places.distinct().size == 1 -> text.bothIn(places.first())
                else -> text.inTwoGroups(places.first(), places.last())
            },
            one = one.id,
            other = other.id,
        )
    }
}
