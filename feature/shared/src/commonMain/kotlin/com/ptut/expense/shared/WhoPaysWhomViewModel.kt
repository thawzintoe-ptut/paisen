package com.ptut.expense.shared

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ptut.expense.domain.SUBSCRIPTION_STOP_MILLIS
import com.ptut.expense.domain.format
import com.ptut.expense.domain.runSuspendCatching
import com.ptut.expense.domain.shared.ASK_SYNC_WAIT
import com.ptut.expense.domain.shared.GetSettlementUseCase
import com.ptut.expense.domain.shared.InviteStillOpenUseCase
import com.ptut.expense.domain.shared.ObserveSharedSnapshotUseCase
import com.ptut.expense.domain.shared.ObserveSyncStatusUseCase
import com.ptut.expense.domain.shared.PaymentAsksUseCase
import com.ptut.expense.domain.shared.PromptPay
import com.ptut.expense.domain.shared.SavePromptPayUseCase
import com.ptut.expense.domain.shared.SetSimplifyDebtsUseCase
import com.ptut.expense.domain.shared.SyncGroupNowUseCase
import com.ptut.expense.domain.shared.askStands
import com.ptut.expense.domain.shared.money
import com.ptut.expense.domain.shared.moneyFormat
import com.ptut.expense.domain.shared.syncForAmounts
import com.ptut.expense.domain.shared.typedText
import com.ptut.expense.domain.usage.UsageAsk
import com.ptut.expense.domain.usage.UsageEvent
import com.ptut.expense.domain.usage.UsageKey
import com.ptut.expense.domain.usage.UsageLog
import com.ptut.expense.locale.AppText
import com.ptut.expense.ui.ToastMessage
import com.ptut.expense.ui.ToastMessages
import com.ptut.expense.ui.ToastTone
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

data class PaymentCardUiModel(
    val fromId: String,
    val toId: String,
    val fromAvatar: MemberFace,
    val fromIsMe: Boolean,
    val toAvatar: MemberFace,
    val toIsMe: Boolean,
    val sentence: String,
    val amount: String,
    val tone: BalanceTone,
    /** The payer's name, for "Ask Aye to pay" on a debt owed to me. */
    val fromName: String = "",
    /** What "Ask Aye to pay" sends. Null on a debt that is not owed to me. */
    val ask: PayAsk? = null,
    /** "Asked 2 days ago". Null when I never asked for this debt. */
    val asked: String? = null,
)

/** An open ask. [checking] while the group syncs; [maybeOld] when it could not, or took longer than [ASK_SYNC_WAIT]. */
data class PayAskUiState(
    val fromId: String,
    val checking: Boolean,
    val maybeOld: Boolean = false,
    /** The PromptPay ID typed for this ask did not save. The sheet says so: a toast would rise behind it. */
    val idNotSaved: Boolean = false,
    /** The group's invite link has stopped working, so the card goes without it. */
    val linkEnded: Boolean = false,
)

sealed interface WhoPaysWhomUiState {
    /** The groups are not read yet; "gone" waits for the real answer, as on the group's own screen. */
    data object Loading : WhoPaysWhomUiState

    data object Missing : WhoPaysWhomUiState

    data class Loaded(
        val groupName: String,
        val headline: String,
        val pairwiseCount: Int,
        val simplifiedCount: Int,
        val simplify: Boolean,
        val cards: List<PaymentCardUiModel>,
        /** p30's note, when the group used more than its own money. */
        val currencyNote: String?,
        /** SETTLE A PAYMENT opens the first card that involves you. */
        val firstMine: PaymentCardUiModel?,
        /** #93: the plan, while Simplify debts is on and this phone is up to date (D7). */
        val plan: SettlePlanUiModel? = null,
    ) : WhoPaysWhomUiState
}

/**
 * #93 (p14): how few payments settle everyone. My part first with its badge, the rest neutral in the
 * order the group settles them; nobody is ranked (R7).
 */
data class SettlePlanUiModel(
    val savesLine: String,
    val badge: String,
    val cards: List<PaymentCardUiModel>,
    /** What I pay, or null when I pay nothing. */
    val myPart: PaymentCardUiModel?,
    /** Record payment's prefill, as the routes carry amounts ("350.00"). */
    val myAmount: String?,
    val settleMyPart: String,
)

/** #184: the payments that settle one group, from #135, and the switch back to the original pairings. */
class WhoPaysWhomViewModel(
    private val groupId: String,
    observeSnapshot: ObserveSharedSnapshotUseCase,
    private val getSettlement: GetSettlementUseCase,
    private val savePromptPay: SavePromptPayUseCase,
    private val setSimplifyDebts: SetSimplifyDebtsUseCase,
    /** Where the snapshot is mapped; tests hand in their own. */
    private val work: CoroutineDispatcher = Dispatchers.Default,
    /** #93: the group's sync health; a phone that is behind shows no plan. */
    private val observeSyncStatus: ObserveSyncStatusUseCase = ObserveSyncStatusUseCase(),
    /** #93: Play and its settle plan are on, read when the screen is built. */
    private val planOn: Boolean = false,
    /** A save that did not go through and a debt paid meanwhile say so. Null in a screen test's graph. */
    private val toasts: ToastMessages? = null,
    private val syncGroupNow: SyncGroupNowUseCase = SyncGroupNowUseCase(),
    private val inviteStillOpen: InviteStillOpenUseCase = InviteStillOpenUseCase(),
    private val usage: UsageLog = UsageLog.None,
    /** When I last asked each of them. Null in a graph that keeps none. */
    private val asks: PaymentAsksUseCase? = null,
    /** Remembers that the ask Today came for was opened, also after Android closes the app behind the screen. */
    private val savedState: SavedStateHandle = SavedStateHandle(),
) : ViewModel() {

    private val snapshot = observeSnapshot()

    private val openAsk = MutableStateFlow<PayAskUiState?>(null)
    val asking: StateFlow<PayAskUiState?> = openAsk.asStateFlow()
    private var askJob: Job? = null
    private var arrival: Job? = null

    val uiState: StateFlow<WhoPaysWhomUiState> = combine(snapshot, observeSyncStatus(groupId), asks?.invoke() ?: flowOf(emptyMap())) { snapshot, status, asked ->
        val (group, settlement, foreign) = getSettlement(snapshot, groupId) ?: return@combine if (snapshot.read) WhoPaysWhomUiState.Missing else WhoPaysWhomUiState.Loading
        val text = AppText.copy.shared.settle
        val money = group.moneyFormat()
        val cards = settlement.transfers.map { transfer ->
            val from = group.displayName(transfer.fromMemberId)
            val to = group.displayName(transfer.toMemberId)
            PaymentCardUiModel(
                fromId = transfer.fromMemberId,
                toId = transfer.toMemberId,
                fromAvatar = group.face(transfer.fromMemberId),
                fromIsMe = group.isMe(transfer.fromMemberId),
                toAvatar = group.face(transfer.toMemberId),
                toIsMe = group.isMe(transfer.toMemberId),
                sentence = when {
                    group.isMe(transfer.toMemberId) -> text.paysYou(from)
                    group.isMe(transfer.fromMemberId) -> text.youPay(to)
                    else -> text.pays(from, to)
                },
                amount = transfer.amount.format(money),
                fromName = from,
                ask = payAsk(group, transfer),
                asked = asked[groupId to transfer.fromMemberId]
                    ?.takeIf { group.isMe(transfer.toMemberId) && snapshot.askStands(groupId, transfer.fromMemberId, it.atEpochMillis) }
                    ?.let { text.asked(it.daysAgo) },
                tone = when {
                    group.isMe(transfer.toMemberId) -> BalanceTone.Owed
                    group.isMe(transfer.fromMemberId) -> BalanceTone.Owe
                    else -> BalanceTone.Settled
                },
            )
        }
        WhoPaysWhomUiState.Loaded(
            groupName = group.name,
            headline = when {
                cards.isNotEmpty() -> text.payments(cards.size)

                // Before a pull, a group just joined or long offline has no payments here yet; that is not settled.
                status.health in UP_TO_DATE -> text.allSettled

                else -> text.settledNotSynced
            },
            pairwiseCount = settlement.pairwiseCount,
            simplifiedCount = settlement.simplifiedCount,
            simplify = group.simplifyDebts,
            cards = cards,
            currencyNote = foreign.takeIf { it.isNotEmpty() }?.let { text.converted(it, group.currency) },
            firstMine = cards.firstOrNull { it.fromIsMe || it.toIsMe },
            plan = if (planOn && group.simplifyDebts && status.health in UP_TO_DATE) plan(cards, settlement.pairwiseCount, settlement.transfers.firstOrNull { group.isMe(it.fromMemberId) }?.amount?.let { group.money.typedText(it.toMinorUnits()) }) else null,
        )
    }.flowOn(work).stateIn(viewModelScope, SharingStarted.WhileSubscribed(SUBSCRIPTION_STOP_MILLIS), WhoPaysWhomUiState.Loading)

    /** True when [text] is a PromptPay ID, as on the group's own sheet; a save that fails says so on the open ask. */
    fun setPromptPay(text: String): Boolean {
        val id = PromptPay.normalize(text) ?: return false
        viewModelScope.launch {
            val saved = saveOwnPromptPay(snapshot.value, groupId, id, savePromptPay)
            openAsk.update { it?.copy(idNotSaved = saved.isFailure) }
            if (saved.isFailure && openAsk.value == null) sayNotDone()
        }
        return true
    }

    fun setSimplify(on: Boolean) {
        viewModelScope.launch {
            runSuspendCatching { setSimplifyDebts(groupId, on) }
                .onFailure { sayNotDone() }
        }
    }

    private suspend fun sayNotDone() {
        toasts?.show(ToastMessage(text = AppText.copy.common.notDone, tone = ToastTone.Error))
    }

    /** Opens the ask at once and checks the group behind it; a debt paid meanwhile closes it. */
    fun ask(fromId: String) {
        if (openAsk.value?.fromId == fromId) return
        val name = debtToMe(uiState.value, fromId)?.fromName ?: return
        askJob?.cancel()
        openAsk.value = PayAskUiState(fromId, checking = true)
        askJob = viewModelScope.launch {
            val check = launch {
                // Not a child of this wait: a slow sync goes on, or on a slow line it would never get through.
                val fresh = viewModelScope.async { syncForAmounts(groupId, observeSyncStatus, syncGroupNow) }
                withTimeoutOrNull(ASK_SYNC_WAIT) { if (fresh.await()) leaveOutDeadLink() }
                val inTime = fresh.isCompleted
                openAsk.update { it?.copy(checking = false, maybeOld = !inTime || !fresh.await()) }
                if (!inTime && fresh.await()) {
                    openAsk.update { it?.copy(maybeOld = false) }
                    leaveOutDeadLink()
                }
            }
            val paid = uiState.first { it != WhoPaysWhomUiState.Loading && debtToMe(it, fromId) == null }
            check.cancel()
            openAsk.value = null
            if (paid is WhoPaysWhomUiState.Loaded) toasts?.show(ToastMessage(text = AppText.copy.shared.settle.askSettled(name)))
        }
    }

    /** Today's "Aye owes you" lands here with the ask open. Once: coming back to this screen does not open it again. */
    fun askOnArrival(fromId: String) {
        if (arrival != null || savedState.get<Boolean>(ASKED_ON_ARRIVAL) == true) return
        arrival = viewModelScope.launch {
            val state = uiState.first { it != WhoPaysWhomUiState.Loading }
            savedState[ASKED_ON_ARRIVAL] = true
            if (debtToMe(state, fromId) != null) {
                ask(fromId)
            } else {
                snapshot.value.group(groupId)?.let { toasts?.show(ToastMessage(text = AppText.copy.shared.settle.askSettled(it.displayName(fromId)))) }
            }
        }
    }

    fun closeAsk() {
        askJob?.cancel()
        openAsk.value = null
    }

    /** The share sheet has opened. Whether anything was sent from it stays unknown. */
    fun askSent(kind: UsageAsk) {
        openAsk.value?.let { asks?.asked(groupId, it.fromId) }
        usage.log(UsageEvent.PaymentAsked, mapOf(UsageKey.Kind to kind))
    }

    private suspend fun leaveOutDeadLink() {
        if (!inviteStillOpen(groupId)) openAsk.update { it?.copy(linkEnded = true) }
    }

    private fun debtToMe(state: WhoPaysWhomUiState, fromId: String): PaymentCardUiModel? =
        (state as? WhoPaysWhomUiState.Loaded)?.cards?.firstOrNull { it.toIsMe && it.fromId == fromId }

    private fun plan(cards: List<PaymentCardUiModel>, pairwise: Int, myAmount: String?): SettlePlanUiModel? {
        if (cards.isEmpty()) return null
        val text = AppText.copy.play.group
        val mine = cards.firstOrNull { it.fromIsMe }
        return SettlePlanUiModel(
            savesLine = if (pairwise > cards.size) text.planSaves(pairwise) else text.planFewest,
            badge = text.yourPart,
            cards = listOfNotNull(mine) + cards.filterNot { it == mine },
            myPart = mine,
            myAmount = myAmount.takeIf { mine != null },
            settleMyPart = text.settleMyPart,
        )
    }
}

private const val ASKED_ON_ARRIVAL = "asked_on_arrival"

/** A group only on this phone is always up to date with itself. */
