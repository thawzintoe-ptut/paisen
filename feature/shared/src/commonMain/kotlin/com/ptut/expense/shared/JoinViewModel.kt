package com.ptut.expense.shared

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ptut.expense.domain.shared.GetSyncAccessUseCase
import com.ptut.expense.domain.shared.JoinGroupUseCase
import com.ptut.expense.domain.shared.OpenInviteUseCase
import com.ptut.expense.domain.shared.PreviewInviteUseCase
import com.ptut.expense.domain.shared.numbered
import com.ptut.expense.domain.usage.UsageEvent
import com.ptut.expense.domain.usage.UsageLog
import com.ptut.expense.locale.AppText
import com.ptut.expense.sync.JoinChoice
import com.ptut.expense.sync.syncMessage
import com.ptut.expense.ui.Haptics
import com.ptut.expense.ui.ToastMessage
import com.ptut.expense.ui.ToastMessages
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** [avatarName] is the stored name, so a "(2)" on [name] does not change the picture. */
data class JoinNameUiModel(val memberId: String, val name: String, val avatarName: String = name)

sealed interface JoinUiState {
    /** This build names no Firebase project, so there is nothing to join. */
    data object Unavailable : JoinUiState

    /** [groupName] is null until the invite's preview answers, and stays null when it has none. */
    data class NeedsSignIn(val groupName: String? = null) : JoinUiState

    data object Loading : JoinUiState

    data class Choose(val groupName: String, val names: List<JoinNameUiModel>, val joining: Boolean = false) : JoinUiState

    /** This account already holds [memberName] in the group: it opens it rather than joining twice. */
    data class AlreadyIn(val groupName: String, val memberName: String, val opening: Boolean = false) : JoinUiState

    data class Failed(val message: String) : JoinUiState

    data class Done(val groupId: String) : JoinUiState
}

/**
 * #190: someone opened an invite. They sign in, then pick the name the group already holds for
 * them, so the expenses already split to that name become theirs.
 */
class JoinViewModel(
    private val code: String,
    getSyncAccess: GetSyncAccessUseCase,
    private val openInvite: OpenInviteUseCase,
    private val joinGroup: JoinGroupUseCase,
    private val previewInvite: PreviewInviteUseCase = PreviewInviteUseCase(),
    private val toasts: ToastMessages = ToastMessages(),
    private val haptics: Haptics = Haptics(),
    private val usage: UsageLog = UsageLog.None,
) : ViewModel() {

    private val state = MutableStateFlow<JoinUiState>(JoinUiState.Loading)
    val uiState: StateFlow<JoinUiState> = state

    private val access = getSyncAccess()

    private var choice: JoinChoice? = null

    /** A join failed after its name was picked. The server may have taken it, which opening the invite again shows. */
    private var joinInDoubt = false

    init {
        when {
            !access.available -> state.value = JoinUiState.Unavailable

            access.signedInNow -> open()

            else -> {
                state.value = JoinUiState.NeedsSignIn()
                viewModelScope.launch {
                    val groupName = previewInvite(code) ?: return@launch
                    state.update { if (it is JoinUiState.NeedsSignIn) it.copy(groupName = groupName) else it }
                }
                viewModelScope.launch {
                    access.signedIn.first { it }
                    open()
                }
            }
        }
    }

    fun retry() = open()

    /** [memberId] null is "I'm not on the list": the account's own name joins the group. */
    fun pick(memberId: String?) {
        // A second tap before the button greys out would claim a second name.
        val current = (state.value as? JoinUiState.Choose)?.takeUnless { it.joining } ?: return
        state.value = current.copy(joining = true)
        join(memberId, joined = current.groupName)
    }

    /** Already in the group: claiming the same name again changes nothing and brings the group here. */
    fun openGroup() {
        val current = (state.value as? JoinUiState.AlreadyIn)?.takeUnless { it.opening } ?: return
        val mine = choice?.mine ?: return
        state.value = current.copy(opening = true)
        join(mine.first)
    }

    /** [joined] names the group for the toast; null opens one this account was in already. */
    private fun join(memberId: String?, joined: String? = null) {
        if (!access.available) return
        val choice = choice ?: return
        viewModelScope.launch {
            val result = joinGroup(choice, memberId)
            if (joined != null) joinInDoubt = result.isFailure
            if (joined != null && result.isSuccess) {
                usage.log(UsageEvent.GroupJoined)
                haptics.saved()
                toasts.show(ToastMessage(AppText.copy.shared.join.joined(joined)))
            }
            state.value = result.fold(
                onSuccess = { groupId -> JoinUiState.Done(groupId) },
                onFailure = { failure -> JoinUiState.Failed(failure.syncMessage()) },
            )
        }
    }

    private fun open() {
        if (!access.available) return
        state.value = JoinUiState.Loading
        viewModelScope.launch {
            state.value = openInvite(code).fold(
                onSuccess = { opened ->
                    choice = opened
                    if (joinInDoubt && opened.mine != null) {
                        joinInDoubt = false
                        usage.log(UsageEvent.GroupJoined)
                    }
                    opened.mine?.let { (_, name) -> JoinUiState.AlreadyIn(opened.groupName, name) }
                        ?: JoinUiState.Choose(opened.groupName, opened.names.toldApart())
                },
                onFailure = { failure -> JoinUiState.Failed(failure.syncMessage()) },
            )
        }
    }
}

/** Two names alike, numbered as [displayName] does once this phone is in the group. */
private fun List<Pair<String, String>>.toldApart(): List<JoinNameUiModel> =
    map { (id, name) -> JoinNameUiModel(id, name.numbered(id, alike = filter { it.second == name }.map { it.first }), avatarName = name) }
