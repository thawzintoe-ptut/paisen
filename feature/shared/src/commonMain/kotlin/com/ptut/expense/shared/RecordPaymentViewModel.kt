package com.ptut.expense.shared

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ptut.expense.domain.HomeTime
import com.ptut.expense.domain.SUBSCRIPTION_STOP_MILLIS
import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.dateIn
import com.ptut.expense.domain.dayAndMonth
import com.ptut.expense.domain.format
import com.ptut.expense.domain.formatCompact
import com.ptut.expense.domain.shared.ASK_SYNC_WAIT
import com.ptut.expense.domain.shared.Currency
import com.ptut.expense.domain.shared.GetPaymentBetweenUseCase
import com.ptut.expense.domain.shared.ObserveSharedSnapshotUseCase
import com.ptut.expense.domain.shared.ObserveSyncStatusUseCase
import com.ptut.expense.domain.shared.PaymentBetween
import com.ptut.expense.domain.shared.PaymentInput
import com.ptut.expense.domain.shared.PaymentMethod
import com.ptut.expense.domain.shared.PromptPay
import com.ptut.expense.domain.shared.RecordPaymentUseCase
import com.ptut.expense.domain.shared.RemovePaymentUseCase
import com.ptut.expense.domain.shared.SharedGroup
import com.ptut.expense.domain.shared.SharedSnapshot
import com.ptut.expense.domain.shared.SyncGroupNowUseCase
import com.ptut.expense.domain.shared.money
import com.ptut.expense.domain.shared.moneyFormat
import com.ptut.expense.domain.shared.nets
import com.ptut.expense.domain.shared.parseMinor
import com.ptut.expense.domain.shared.samePaymentAs
import com.ptut.expense.domain.shared.syncForAmounts
import com.ptut.expense.domain.shared.typedText
import com.ptut.expense.domain.usage.UsageAsk
import com.ptut.expense.domain.usage.UsageEvent
import com.ptut.expense.domain.usage.UsageKey
import com.ptut.expense.domain.usage.UsageLog
import com.ptut.expense.domain.usage.UsagePayment
import com.ptut.expense.locale.AppText
import com.ptut.expense.sync.SyncHealth
import com.ptut.expense.ui.Haptics
import com.ptut.expense.ui.ToastMessage
import com.ptut.expense.ui.ToastMessages
import com.ptut.expense.ui.ToastTone
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Clock

data class PaymentForm(
    val amountText: String = "",
    val method: PaymentMethod = PaymentMethod.BankTransfer,
    val occurredAtEpochMillis: Long? = null,
    val loaded: Boolean = false,
    /** #214: true from the tap until the screen leaves, so two fast taps record one payment. */
    val saving: Boolean = false,
    /** #76: the last save threw; what was typed stays, and the button retries. */
    val failed: Boolean = false,
) {
    /** What the person can change, so a close can tell whether anything would be lost (#6). */
    val content: PaymentForm get() = copy(saving = false, failed = false)
}

/** The share sheet's button and text when the money comes to you: "Ask Thaw to pay". */
data class AskToPayUiModel(val label: String, val message: String)

sealed interface RecordPaymentUiState {
    /** The groups are not read yet; "gone" waits for the real answer, as on the group's own screen. */
    data object Loading : RecordPaymentUiState

    data object Missing : RecordPaymentUiState

    data class Ready(
        val form: PaymentForm,
        val fromName: String,
        val fromAvatar: MemberFace,
        val toName: String,
        val toAvatar: MemberFace,
        val groupName: String,
        /** #48: the group's own money, drawn before the amount. */
        val symbol: String,
        val fullBalanceLine: String,
        val afterThis: String,
        val buttonLabel: String,
        val canSave: Boolean,
        /** #199: the PromptPay QR's text when you pay someone who added an ID, else null. */
        val promptPayQr: String? = null,
        /** "Pay Mali by PromptPay ••••••5678". */
        val promptPayLine: String? = null,
        /** The group is syncing, and the QR waits for it. */
        val checking: Boolean = false,
        /** The sync failed or is slow, so the amount may not be the one everybody sees. */
        val maybeOld: Boolean = false,
        val askToPay: AskToPayUiModel? = null,
        /** #6: something differs from how the screen opened, so leaving asks first. */
        val changed: Boolean = false,
        /** #76: why the last save didn't land, or null. */
        val failedTitle: String? = null,
        val failedBody: String? = null,
        /** "Already recorded on 14 Aug": the same payment is in the group, so this may be the second time. */
        val alreadyRecorded: String? = null,
    ) : RecordPaymentUiState
}

/** Whether what is owed is the figure everybody sees. */
private enum class AmountCheck { Checking, Fresh, MaybeOld }

/**
 * #139 (p31): a payment adds a record and never edits an expense. The full balance between the
 * two is filled in, so paying part of it takes one tap. No money moves through PaiSen.
 */
class RecordPaymentViewModel(
    private val groupId: String,
    private val fromMemberId: String,
    private val toMemberId: String,
    observeSnapshot: ObserveSharedSnapshotUseCase,
    private val getPaymentBetween: GetPaymentBetweenUseCase,
    private val recordPayment: RecordPaymentUseCase,
    private val removePayment: RemovePaymentUseCase,
    /** #197: a word, a haptic and Undo, as a v1 save gives. Null in a screen test's graph. */
    private val toasts: ToastMessages? = null,
    private val haptics: Haptics? = null,
    /** #115: a count per payment recorded, and per ask. */
    private val usage: UsageLog = UsageLog.None,
    /** #93: the settle plan's amount ("350.00"); it wins over what is owed. */
    private val prefillAmount: String? = null,
    /** The half-typed payment, kept through Android killing the process. */
    private val savedState: SavedStateHandle = SavedStateHandle(),
    /** #149: a payment that settles the group is a good moment to ask for a review. */
    private val goodMoment: () -> Unit = {},
    private val clock: Clock = Clock.System,
    /** The group syncs as the screen opens; without these it is a group only on this phone. */
    private val observeSyncStatus: ObserveSyncStatusUseCase = ObserveSyncStatusUseCase(),
    private val syncGroupNow: SyncGroupNowUseCase = SyncGroupNowUseCase(),
) : ViewModel() {

    private val snapshot = observeSnapshot()

    private val form = MutableStateFlow(PaymentForm())
    private val opened = MutableStateFlow<PaymentForm?>(null)
    private val saved = MutableStateFlow(false)

    /** True once the payment is recorded; the shell leaves on this. */
    val isSaved: StateFlow<Boolean> = saved.asStateFlow()

    /** Null until it is known whether this group syncs at all. */
    private val check = MutableStateFlow<AmountCheck?>(null)

    /** 44c: what was owed when the amount was filled in, so a failed save can tell a balance that moved. */
    private var owedAtOpen: Satang? = null

    init {
        viewModelScope.launch {
            val (group, owed) = between(snapshot.first { it.group(groupId) != null }) ?: return@launch
            owedAtOpen = owed
            // Restored by Android, the amount the button carried may be paid by now.
            val asked = prefillAmount.takeIf { savedState.get<Boolean>(key(OPENED)) == null }
            savedState[key(OPENED)] = true
            form.update { it.copy(amountText = asked?.let { cleanAmount(it, group.money) } ?: owedText(owed, group), loaded = true) }
            opened.value = form.value.content
            restoreDraft()
            launch { checkAmount() }
            launch { snapshot.collect(::followOwed) }
            combine(form, saved) { form, done -> form.content.takeUnless { done || it == opened.value } }.collect(::keepDraft)
        }
    }

    /** The other person may have recorded this payment already, so the QR waits for the group, [ASK_SYNC_WAIT] at most. */
    private suspend fun checkAmount() {
        val health = observeSyncStatus(groupId).map { it.health }.distinctUntilChanged()
        if (health.first() == SyncHealth.Local) {
            check.value = AmountCheck.Fresh
            return
        }
        check.value = AmountCheck.Checking
        while (!syncedForAmount()) {
            check.value = AmountCheck.MaybeOld
            // Each time the group is back, as once the phone is online again, one more look.
            health.drop(1).firstOrNull { it == SyncHealth.UpToDate || it == SyncHealth.Waiting } ?: return
        }
        check.value = AmountCheck.Fresh
    }

    private suspend fun syncedForAmount(): Boolean = coroutineScope {
        val synced = async { syncForAmounts(groupId, observeSyncStatus, syncGroupNow) }
        // A slow sync goes on past the wait, and its answer still counts.
        withTimeoutOrNull(ASK_SYNC_WAIT) { synced.await() } ?: run { check.value = AmountCheck.MaybeOld }
        synced.await()
    }

    /** The amount filled in goes with what is owed. One typed, or being saved, stays. */
    private fun followOwed(snapshot: SharedSnapshot) {
        val (group, owed) = between(snapshot) ?: return
        val filled = owedText(owedAtOpen ?: return, group)
        val current = form.value
        if (opened.value?.amountText != filled || current.amountText != filled || current.saving || current.failed) return
        owedAtOpen = owed
        opened.update { it?.copy(amountText = owedText(owed, group)) }
        form.update { it.copy(amountText = owedText(owed, group)) }
    }

    private fun key(field: String) = "payment.$groupId.$fromMemberId.$toMemberId.$field"

    /** After the owed amount is filled, so it never overwrites what was typed. */
    private fun restoreDraft() = form.update { current ->
        current.copy(
            amountText = savedState.get<String>(key(AMOUNT)) ?: current.amountText,
            method = PaymentMethod.entries.firstOrNull { it.name == savedState.get<String>(key(METHOD)) } ?: current.method,
            occurredAtEpochMillis = savedState.get<Long>(key(TIME)),
        )
    }

    private fun keepDraft(form: PaymentForm?) {
        if (form == null) {
            listOf(AMOUNT, METHOD, TIME).forEach { savedState.remove<Any>(key(it)) }
            return
        }
        // Only an amount typed: the one filled in is read again from what is owed.
        if (form.amountText == opened.value?.amountText) savedState.remove<String>(key(AMOUNT)) else savedState[key(AMOUNT)] = form.amountText
        savedState[key(METHOD)] = form.method.name
        savedState[key(TIME)] = form.occurredAtEpochMillis
    }

    val uiState: StateFlow<RecordPaymentUiState> = combine(snapshot, form, opened, check) { snapshot, form, opened, check ->
        val between = between(snapshot) ?: return@combine if (snapshot.read) RecordPaymentUiState.Missing else RecordPaymentUiState.Loading
        val (group, owed) = between
        val paying = amountOf(form, group)
        val fromName = group.displayName(fromMemberId)
        val toName = group.displayName(toMemberId)
        val left = owed - (paying ?: Satang.Zero)
        val money = group.moneyFormat()
        val text = AppText.copy.shared.payment
        RecordPaymentUiState.Ready(
            form = form,
            fromName = fromName,
            fromAvatar = group.face(fromMemberId),
            toName = toName,
            toAvatar = group.face(toMemberId),
            groupName = group.name,
            symbol = money.symbol,
            fullBalanceLine = if (owed > Satang.Zero) text.fullBalance else text.nothingOwed,
            afterThis = when {
                left == Satang.Zero -> if (group.isMe(fromMemberId)) text.youAreSettled else text.isSettled(fromName)
                left > Satang.Zero -> text.stillOwes(fromName, toName, left.formatCompact(money))
                else -> text.owes(toName, fromName, (-left).formatCompact(money))
            },
            // 44c: the button keeps its amount after a failure; Retry sits in the error itself.
            buttonLabel = text.record((paying ?: Satang.Zero).formatCompact(money)),
            canSave = form.loaded && !form.saving && paying != null && paying > Satang.Zero,
            promptPayQr = between.payeePromptPay?.takeIf { check != null && check != AmountCheck.Checking && paying != null && paying > Satang.Zero }?.let { PromptPay.payload(it, paying ?: Satang.Zero) },
            promptPayLine = between.payeePromptPay?.let { text.payBy(toName, PromptPay.masked(it)) },
            checking = check == AmountCheck.Checking,
            maybeOld = check == AmountCheck.MaybeOld,
            askToPay = askToPay(between, fromName),
            changed = opened != null && form.content != opened,
            failedTitle = if (form.failed) text.didntSave((paying ?: Satang.Zero).formatCompact(money)) else null,
            failedBody = if (form.failed) (if (owedAtOpen.let { it != null && it != owed }) text.balanceChanged else text.keptTyped) else null,
            // Not while saving: the payment being written would then look like its own double.
            alreadyRecorded = paying?.takeUnless { form.saving }?.let { snapshot.sameRecordedDay(it, form.occurredAtEpochMillis) }?.let(text.alreadyRecorded),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(SUBSCRIPTION_STOP_MILLIS), RecordPaymentUiState.Loading)

    fun setAmount(text: String) = form.update { it.copy(amountText = cleanAmount(text, currency())) }

    fun setMethod(method: PaymentMethod) = form.update { it.copy(method = method) }

    fun setTime(epochMillis: Long) = form.update { it.copy(occurredAtEpochMillis = epochMillis) }

    fun record(onDone: () -> Unit = {}) {
        val state = uiState.value as? RecordPaymentUiState.Ready ?: return
        // The form, not uiState: uiState catches up a frame later, and the second tap comes sooner.
        if (!state.canSave || form.value.saving) return
        val group = snapshot.value.group(groupId) ?: return
        val amount = amountOf(state.form, group) ?: return
        val removePayment = removePayment
        val settlesGroup = settlesGroup(amount)
        form.update { it.copy(saving = true, failed = false) }
        viewModelScope.launch {
            val input = PaymentInput(groupId, fromMemberId, toMemberId, amount, state.form.method, state.form.occurredAtEpochMillis)
            val id = recordPayment(input).getOrElse {
                form.update { it.copy(saving = false, failed = true) }
                return@launch
            }
            if (settlesGroup) haptics?.milestone() else haptics?.saved()
            usage.log(UsageEvent.PaymentRecorded, mapOf(UsageKey.Source to UsagePayment.Form))
            // #149: a group settled up is a good moment to ask for a review.
            if (settlesGroup) goodMoment()
            toasts?.show(
                ToastMessage(
                    text = if (settlesGroup) AppText.copy.shared.payment.allSquareIn(group.name) else AppText.copy.shared.payment.recorded,
                    tone = if (settlesGroup) ToastTone.Milestone else ToastTone.Success,
                    action = toasts.undo { removePayment(id) },
                ),
            )
            saved.value = true
            onDone()
        }
    }

    /** The share sheet opened with the words to send. */
    fun asked() = usage.log(UsageEvent.PaymentAsked, mapOf(UsageKey.Kind to UsageAsk.Text))

    /** Whether this payment brings every member's balance to zero, read before it is written. */
    private fun settlesGroup(amount: Satang): Boolean {
        val nets = snapshot.value.nets(groupId).toMutableMap()
        if (nets.values.all { it == Satang.Zero }) return false
        nets[fromMemberId] = (nets[fromMemberId] ?: Satang.Zero) + amount
        nets[toMemberId] = (nets[toMemberId] ?: Satang.Zero) - amount
        return nets.values.all { it == Satang.Zero }
    }

    /** Only when the money comes to you and something is still owed. */
    private fun askToPay(between: PaymentBetween, fromName: String): AskToPayUiModel? {
        if (!between.canAskToPay) return null
        val group = between.group
        val text = AppText.copy.shared.payment
        val promptPay = between.askPromptPay?.let { "\n" + text.askPromptPay(it) }.orEmpty()
        return AskToPayUiModel(label = AppText.copy.shared.settle.askToPayLabel(fromName), message = text.askMessage(group.name, fromName, between.owed.format(group.moneyFormat())) + promptPay)
    }

    private fun SharedSnapshot.sameRecordedDay(amount: Satang, pickedAtEpochMillis: Long?): String? =
        samePaymentAs(groupId, fromMemberId, toMemberId, amount, pickedAtEpochMillis ?: clock.now().toEpochMilliseconds())
            ?.occurredAtEpochMillis?.dateIn(HomeTime)?.dayAndMonth()

    private fun currency(): Currency? = snapshot.value.group(groupId)?.money

    private fun between(snapshot: SharedSnapshot): PaymentBetween? = getPaymentBetween(snapshot, groupId, fromMemberId, toMemberId)

    private fun amountOf(form: PaymentForm, group: SharedGroup): Satang? = parseMinor(form.amountText, group.money)?.let { Satang.ofMinorUnits(it) }

    private fun owedText(owed: Satang, group: SharedGroup): String = if (owed > Satang.Zero) group.money.typedText(owed.toMinorUnits()) else ""

    private companion object {
        const val OPENED = "opened"
        const val AMOUNT = "amount"
        const val METHOD = "method"
        const val TIME = "time"
    }
}
