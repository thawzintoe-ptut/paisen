package com.ptut.expense.shared

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ptut.expense.domain.Home
import com.ptut.expense.domain.SUBSCRIPTION_STOP_MILLIS
import com.ptut.expense.domain.runSuspendCatching
import com.ptut.expense.domain.shared.CreateGroupUseCase
import com.ptut.expense.domain.shared.CreatePersonGroupUseCase
import com.ptut.expense.domain.shared.GroupType
import com.ptut.expense.domain.shared.Member
import com.ptut.expense.domain.shared.NewMember
import com.ptut.expense.domain.shared.ObserveSharedSnapshotUseCase
import com.ptut.expense.domain.shared.Person
import com.ptut.expense.domain.shared.SamePerson
import com.ptut.expense.domain.shared.SharedGroup
import com.ptut.expense.domain.shared.SharedSnapshot
import com.ptut.expense.domain.shared.archivedPeople
import com.ptut.expense.domain.shared.knownPeople
import com.ptut.expense.domain.shared.newestRowAt
import com.ptut.expense.domain.usage.UsageEvent
import com.ptut.expense.domain.usage.UsageLog
import com.ptut.expense.locale.AppText
import com.ptut.expense.ui.ToastMessage
import com.ptut.expense.ui.ToastMessages
import com.ptut.expense.ui.ToastTone
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** [faces] are the first few others in it. */
data class SplitGroupUiModel(val id: String, val name: String, val type: GroupType, val detail: String, val faces: List<MemberFace>)

/** Someone to split with alone. [groupId] is the group of two you already share; null until their first bill makes one. */
data class SplitPersonUiModel(val name: String, val face: MemberFace, val personId: String?, val groupId: String?)

data class SplitWithUiState(
    val loading: Boolean = true,
    val groups: List<SplitGroupUiModel> = emptyList(),
    val people: List<SplitPersonUiModel> = emptyList(),
    /** The names a new group can take without typing them again. */
    val known: List<Person> = emptyList(),
    /** A group is being made, so a second tap waits. */
    val busy: Boolean = false,
) {
    /** Nobody to pick yet, so the sheet opens on typing a name. */
    val nobodyYet: Boolean get() = !loading && groups.isEmpty() && people.isEmpty()
}

/** Who a bill is split with: a group, a person, or names that become a group here. */
class SplitWithViewModel(
    observeSnapshot: ObserveSharedSnapshotUseCase,
    private val createGroup: CreateGroupUseCase,
    private val createPersonGroup: CreatePersonGroupUseCase,
    private val toasts: ToastMessages? = null,
    /** #115: a count per group made here. */
    private val usage: UsageLog = UsageLog.None,
) : ViewModel() {

    private val snapshot = observeSnapshot()

    private val busy = MutableStateFlow(false)

    val uiState: StateFlow<SplitWithUiState> = combine(snapshot, busy) { snapshot, busy ->
        if (snapshot.read) snapshot.choices().copy(busy = busy) else SplitWithUiState()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(SUBSCRIPTION_STOP_MILLIS), SplitWithUiState())

    /** The group of two is made on the first bill, so picking a name never leaves an empty group behind by itself. */
    fun splitWith(person: SplitPersonUiModel, onReady: (groupId: String) -> Unit) {
        person.groupId?.let(onReady) ?: make(onReady) { createPersonGroup(person.name, person.personId, GroupType.Other.defaultIcon()) }
    }

    /** One name is a group of two named after them; more are a group called [name]. */
    fun splitWithNew(members: List<NewMember>, name: String, onReady: (groupId: String) -> Unit) {
        val only = members.singleOrNull()
        val met = only?.let { one ->
            // A typed name has no id, and is still someone already here.
            uiState.value.people.firstOrNull { if (one.personId != null) it.personId == one.personId else it.name.equals(one.name.trim(), ignoreCase = true) }
        }
        when {
            members.isEmpty() -> Unit
            met != null -> splitWith(met, onReady)
            only != null -> make(onReady) { createPersonGroup(only.name, only.personId, GroupType.Other.defaultIcon()) }
            else -> make(onReady) { createGroup(name, GroupType.Other, GroupType.Other.defaultIcon(), members, Home.money.code) }
        }
    }

    private fun make(onReady: (String) -> Unit, create: suspend () -> String) {
        if (busy.value) return
        busy.value = true
        viewModelScope.launch {
            try {
                runSuspendCatching { create().also { snapshot.awaitGroup(it) } }
                    .onSuccess { usage.log(UsageEvent.GroupCreated) }
                    .onSuccess(onReady)
                    .onFailure { toasts?.show(ToastMessage(AppText.copy.common.notDone, tone = ToastTone.Error)) }
            } finally {
                busy.value = false
            }
        }
    }

    private fun SharedSnapshot.choices(): SplitWithUiState {
        val text = AppText.copy.shared.home
        // Trips that ended stay reachable, under the ones still running.
        val recent = groups.sortedWith(compareBy<SharedGroup> { it.endedOn != null }.thenByDescending { maxOf(newestRowAt(it.id) ?: 0L, it.createdAtEpochMillis) })
        val pairs = recent.mapNotNull { group -> group.onlyOther()?.let { group to it } }
        val who = SamePerson(this)
        val known = knownPeople(who).associateBy(who::keyOf)
        val archived = archivedPeople(who, apart = SamePerson(this, joinedByHand = false))
        val inPairs = pairs.map { (group, other) -> Triple(who.keyOf(other), other, group.id) }.distinctBy { (key) -> key }.filterNot { (key) -> key in archived }
        val met = inPairs.mapTo(mutableSetOf()) { (key) -> key }
        val faces = faces()
        return SplitWithUiState(
            loading = false,
            groups = (recent - pairs.mapTo(mutableSetOf()) { it.first }).map { group ->
                val others = group.activeMembers.filterNot { group.isMe(it.id) }
                SplitGroupUiModel(group.id, group.name, group.type, detail = text.peopleCount(group.activeMembers.size), faces = others.take(FACES_SHOWN).map { group.face(it.id) })
            },
            people = inPairs.map { (key, other, groupId) -> SplitPersonUiModel(other.name, faces(other.name), known[key]?.id ?: other.personId, groupId) } +
                (known - met).values.map { SplitPersonUiModel(it.name, faces(it.name), it.id, groupId = null) },
            known = known.values.toList(),
        )
    }

    /** The other person of a group of two made for bills with them alone, which carries their name. */
    private fun SharedGroup.onlyOther(): Member? =
        activeMembers.filterNot { isMe(it.id) }.singleOrNull()?.takeIf { type == GroupType.Other && activeMembers.size == 2 && it.name == name }
}

private const val FACES_SHOWN = 3
