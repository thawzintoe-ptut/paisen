package com.ptut.expense.confirm

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ptut.expense.domain.Category
import com.ptut.expense.domain.Direction
import com.ptut.expense.domain.ForeignAmount
import com.ptut.expense.domain.Home
import com.ptut.expense.domain.HomeTime
import com.ptut.expense.domain.QueuedSlip
import com.ptut.expense.domain.ReviewReason
import com.ptut.expense.domain.Separators
import com.ptut.expense.domain.SubCategory
import com.ptut.expense.domain.dateIn
import com.ptut.expense.domain.dayAndMonth
import com.ptut.expense.domain.dayLabel
import com.ptut.expense.domain.filedUnder
import com.ptut.expense.domain.forDirection
import com.ptut.expense.domain.format
import com.ptut.expense.domain.formatCompact
import com.ptut.expense.domain.ledger.GetLastRateUseCase
import com.ptut.expense.domain.record.priceForeignAmount
import com.ptut.expense.domain.rules.ShopNames
import com.ptut.expense.domain.runSuspendCatching
import com.ptut.expense.domain.shared.ASK_SYNC_WAIT
import com.ptut.expense.domain.shared.Currencies
import com.ptut.expense.domain.shared.SlipDebt
import com.ptut.expense.domain.shared.SyncForAmountsUseCase
import com.ptut.expense.domain.shared.isBetweenTheSame
import com.ptut.expense.domain.shared.isSameAs
import com.ptut.expense.domain.shared.rateUnitLabel
import com.ptut.expense.domain.slip.ConfirmSlipUseCase
import com.ptut.expense.domain.slip.DiscardSlipWithUndoUseCase
import com.ptut.expense.domain.slip.FindSavedCopyUseCase
import com.ptut.expense.domain.slip.FindSlipDebtsUseCase
import com.ptut.expense.domain.slip.GetQueuedSlipUseCase
import com.ptut.expense.domain.slip.ObserveQueuedSlipsUseCase
import com.ptut.expense.domain.slip.ObserveSlipInQueueUseCase
import com.ptut.expense.domain.slip.PaySlipDebtUseCase
import com.ptut.expense.domain.slip.SlipConfirmation
import com.ptut.expense.domain.slip.SlipField
import com.ptut.expense.domain.slip.UndoConfirmSlipUseCase
import com.ptut.expense.domain.slip.UndoSlipDebtUseCase
import com.ptut.expense.domain.slip.isReaderNoise
import com.ptut.expense.domain.slip.shownShop
import com.ptut.expense.domain.under
import com.ptut.expense.domain.usage.UsageEvent
import com.ptut.expense.domain.usage.UsageFlag
import com.ptut.expense.domain.usage.UsageKey
import com.ptut.expense.domain.usage.UsageLog
import com.ptut.expense.domain.usage.UsagePayment
import com.ptut.expense.domain.yearLabel
import com.ptut.expense.locale.AppText
import com.ptut.expense.locale.currencyCopy
import com.ptut.expense.ui.AmountEntry
import com.ptut.expense.ui.Haptics
import com.ptut.expense.ui.ToastMessage
import com.ptut.expense.ui.ToastMessages
import com.ptut.expense.ui.ToastTone
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/**
 * The confirm screen's state holder: type the amount against the slip, pick a category once, and
 * the merchant is remembered.
 *
 * It watches the slip in the queue the ledger already exposes rather than querying for one, so
 * a slip discarded from another screen says it has gone instead of staying stale (#217).
 */
class ConfirmSlipViewModel(
    private val slipId: String,
    getSlip: GetQueuedSlipUseCase,
    observeSlip: ObserveSlipInQueueUseCase,
    private val toasts: ToastMessages,
    // #26: every category; the slip's own direction picks which are offered, so money in offers income.
    private val categories: List<Category> = Category.seed(),
    private val subCategories: List<SubCategory> = emptyList(),
    /** Rows filed per category id, counted once for the app; none offers the categories in their own order. */
    private val categoryUsage: Flow<Map<String, Int>> = flowOf(emptyMap()),
    /** The category a shop rule or a known shop name points at, or null to leave the pick to the reader. */
    private val suggestCategory: (shop: String) -> Category? = { null },
    /** The shared-group debts a slip could have paid. None in a build with no shared groups. */
    private val findDebts: FindSlipDebtsUseCase = FindSlipDebtsUseCase(),
    private val clock: Clock = Clock.System,
    /** #22: debug builds only until the weekly note has been tried. */
    private val offersPlanned: Boolean = false,
    /** #114: a haptic on every save and delete, played by the shell. */
    private val haptics: Haptics = Haptics(),
    /** The rate a foreign slip's currency was last saved at, so only the first slip in it asks. */
    private val getLastRate: GetLastRateUseCase = GetLastRateUseCase(),
    private val confirmSlip: ConfirmSlipUseCase,
    /** Records a group debt the slip paid. Does nothing in a build with no shared groups. */
    private val paySlipDebt: PaySlipDebtUseCase,
    private val undoSlipDebt: UndoSlipDebtUseCase,
    /** Not mine: the slip goes once its Undo has left the screen (#219). */
    private val discardWithUndo: DiscardSlipWithUndoUseCase,
    private val undoConfirm: UndoConfirmSlipUseCase,
    /** The rest of To check, so Confirm can go straight to the next slip. */
    observeQueue: ObserveQueuedSlipsUseCase,
    /** A copy of a payment already saved. Only a new kind of slip asks: any other copy is caught on the way in. */
    private val findSavedCopy: FindSavedCopyUseCase,
    /** #115: a count per slip confirmed, and whether its amount or shop was changed. */
    private val usageLog: UsageLog = UsageLog.None,
    /** Asks the group what other phones recorded, before a yes adds a payment to it. */
    private val syncForAmounts: SyncForAmountsUseCase = SyncForAmountsUseCase(),
    /** The app's own scope: a yes waits for the group, and leaving meanwhile must not lose it. */
    private val outlives: CoroutineScope? = null,
) : ViewModel() {

    private var usage: Map<String, Int> = emptyMap()

    /** The slip as the queue holds it. */
    private var read: QueuedSlip? = getSlip(slipId)

    /** What the reader put right on a new kind of slip, kept apart so a later look at the queue does not undo it. */
    private var turnedTo: Direction? = null
    private var pickedAt: Long? = null

    /** [read] put right. Turned around, the name on it was the other side's, so it goes. */
    private val slip: QueuedSlip?
        get() = read?.let { read ->
            val turned = turnedTo != null && turnedTo != read.direction
            read.copy(
                direction = turnedTo ?: read.direction,
                merchant = if (turned) "" else read.merchant,
                occurredAtEpochMillis = pickedAt ?: read.occurredAtEpochMillis,
            )
        }

    private var copySearch: Job? = null

    private var debts: List<SlipDebt> = emptyList()
    private var chosenDebt = 0

    /** Who the last yes was about. The slip may print a legal name the app has never seen. */
    private var saidYesTo: String? = null

    /** Answered here, so groups read later do not bring the question back. */
    private var debtAnswered = false

    /** The debt of a yes the group could not check. The friend may have recorded it, so it takes a second yes. */
    private var unchecked: SlipDebt? = null

    /** The group payment this slip made while it stayed in spending, so Undo takes both back. */
    private var debtPaymentId: String? = null

    private val state = MutableStateFlow(
        slip.toUiState().copy(phase = if (slip == null) ConfirmSlipPhase.Loading else ConfirmSlipPhase.Ready).withDebts(),
    )
    val uiState: StateFlow<ConfirmSlipUiState> = state.asStateFlow()

    init {
        slip?.let(::lookUp)
        viewModelScope.launch {
            findDebts.awaitGroups()
            if (!debtAnswered) state.value = state.value.withDebts()
            lookForCopy()
        }
        viewModelScope.launch {
            observeSlip(slipId).collectLatest { found -> if (found != null) arrive(found) else leave() }
        }
        viewModelScope.launch {
            observeQueue().collect { queue ->
                // Held from the tap on Confirm: once this slip leaves the queue, the one after it cannot be told.
                state.update { if (it.done) it else it.copy(nextSlipId = queue.after(slipId), left = queue.size) }
            }
        }
        // A cold start can open this before the ledger answered, so the chips reorder when it does.
        viewModelScope.launch {
            categoryUsage.collect { counted ->
                usage = counted
                state.update { it.copy(categoryUsage = counted) }
            }
        }
    }

    /** The next slip down the list, or the first one left when this is the last. */
    private fun List<QueuedSlip>.after(id: String): String? {
        val here = indexOfFirst { it.id == id }
        return (getOrNull(here + 1) ?: firstOrNull())?.id?.takeIf { it != id }
    }

    /** The first sight fills the form. A later one keeps what the reader has typed. */
    private fun arrive(found: QueuedSlip) {
        val first = read == null
        read = found
        if (first) {
            // 21b: a category picked while the slip was read is the reader's, so it stays.
            val picked = state.value.category
            val read = found.toUiState().copy(nextSlipId = state.value.nextSlipId, left = state.value.left).withDebts()
            state.value = if (picked == null) read else read.copy(category = picked, subCategories = subCategories.under(picked.id), suggestedFromShop = false)
            lookUp(found)
        } else {
            // A later sight never undoes a save in flight or one already done.
            state.update { if (it.done) it else it.copy(phase = ConfirmSlipPhase.Ready) }
        }
    }

    /** What the ledger knows about a slip, asked once it is seen. */
    private fun lookUp(found: QueuedSlip) {
        if (found.isForeign) viewModelScope.launch { loadRate(found.currency) }
        lookForCopy()
    }

    /** Asked again when the way or the day changes, since both say which payments could be the same one. */
    private fun lookForCopy() {
        val slip = slip?.takeIf { it.reason == ReviewReason.NewKind } ?: return
        copySearch?.cancel()
        copySearch = viewModelScope.launch {
            val saved = findSavedCopy(slip)
            state.update { it.copy(savedCopy = saved) }
        }
    }

    /** Gone by this screen's own Confirm or Not mine is expected. Gone any other way is said. */
    private suspend fun leave() {
        // Before Room answers the queue is empty too, so a slip not seen yet gets a moment first.
        if (slip == null) delay(MISSING_GRACE)
        state.update { if (it.done) it else it.copy(phase = ConfirmSlipPhase.Missing) }
    }

    fun type(entry: AmountEntry) {
        state.update { it.copy(entry = entry).withHome() }
        if (!debtAnswered) state.value = state.value.withDebts()
    }

    /** #33: home money for one rate unit of the slip's currency, typed. */
    fun typeRate(text: String) = state.update { it.copy(rateText = text, askForRate = false).withHome() }

    /** The last rate saved opens the field, so only the first slip in that money has to ask. */
    private suspend fun loadRate(currency: String) {
        val last = getLastRate(currency) ?: return
        state.update { if (it.rateText.isEmpty()) it.copy(rateText = last.typedFor(Currencies.of(currency).rateUnit)).withHome() else it }
    }

    /** What the typed amount at the typed rate saves as, or null while either is not a number. */
    private fun ConfirmSlipUiState.withHome(): ConfirmSlipUiState = copy(homeLine = foreignOf(this)?.let { currencyCopy().savedAs(it.inHome.format()) })

    private fun foreignOf(current: ConfirmSlipUiState): ForeignAmount? {
        val slip = slip ?: return null
        return priceForeignAmount(Currencies.of(slip.currency), current.entry.typed, current.rateText)
    }

    /** The way the money went. The name, the category and the group debts belonged to the other way, so they are read again. */
    fun turn(to: Direction) {
        val current = state.value
        if (!current.canTurn || current.saving || to == slip?.direction) return
        debtAnswered = false
        saidYesTo = null
        state.value = current.turned(to).withDebts()
        lookForCopy()
    }

    private fun ConfirmSlipUiState.turned(to: Direction): ConfirmSlipUiState {
        val before = slip.toUiState()
        turnedTo = to
        val fresh = slip.toUiState()
        return copy(
            merchant = fresh.merchant,
            shopName = if (shopName == before.shopName) fresh.shopName else shopName,
            shopRead = fresh.shopRead,
            nameable = fresh.nameable,
            category = fresh.category,
            categories = fresh.categories,
            suggestedFromShop = fresh.suggestedFromShop,
            subCategories = fresh.subCategories,
            subCategory = null,
            askForCategory = false,
            moneyIn = fresh.moneyIn,
            offersPlanned = fresh.offersPlanned,
            planned = false,
        )
    }

    /** The day and time on the slip, picked where they did not read or read wrong. */
    fun pickDate(epochMillis: Long) {
        if (!state.value.newKind || state.value.saving) return
        pickedAt = epochMillis
        state.update { it.copy(date = epochMillis.slipDate(), dateUnread = false, occurredAtEpochMillis = epochMillis) }
        // A part of a debt is only asked about when the debt is as old as the slip.
        if (!debtAnswered) state.value = state.value.withDebts()
        lookForCopy()
    }

    /** #22: held until Save, like the category. */
    fun markPlanned(on: Boolean) = state.update { it.copy(planned = on) }

    /** The reader's name for this shop; it goes onto the rule this save creates. */
    fun nameShop(name: String) = state.update { it.copy(shopName = name) }

    /**
     * Tapping the chosen chip again clears it, so a mis-tap is undone where it was made. Any pick
     * clears the sub-category: it belongs to one parent (p34).
     */
    fun choose(category: Category) = state.update {
        val chosen = if (it.category?.id == category.id) null else category
        it.copy(
            category = chosen,
            subCategories = subCategories.under(chosen?.id),
            subCategory = null,
            askForCategory = it.askForCategory && chosen == null,
            suggestedFromShop = false,
        )
    }

    /** Optional, so a second tap takes it off again. The shop rule never learns it (R5 in #147). */
    fun chooseSubCategory(subCategory: SubCategory) = state.update {
        it.copy(subCategory = if (it.subCategory == subCategory) null else subCategory)
    }

    /**
     * FR-11 and FR-13. Refuses out loud, in a line beside Confirm, rather than silently: the add
     * sheet falls back to `Other` when nothing is chosen, and a slip filed under a category nobody
     * picked is a rule nobody agreed to, which then files every later slip from that merchant the
     * same wrong way.
     *
     * [ConfirmSlipUiState.saving] is set before the launch, not inside it, so a second tap in the
     * same frame finds it already true rather than writing the row twice.
     */
    fun save(thenSplit: Boolean = false) {
        val current = state.value
        val slip = slip ?: return
        if (current.entry.isEmpty || current.saving) return

        val category = current.category
        if (category == null) {
            state.update { it.copy(askForCategory = true) }
            return
        }

        // #33: a foreign slip saves its home amount at the typed rate, and keeps the original and the rate beside it.
        val foreign = foreignOf(current)
        if (slip.isForeign && foreign == null) {
            state.update { it.copy(askForRate = true) }
            return
        }
        val amount = foreign?.inHome ?: current.entry.toSatang()
        val typed = current.shopName.trim()
        val confirmation = SlipConfirmation(
            slip = slip,
            categoryId = category.id,
            subCategoryId = current.subCategory?.id,
            amount = amount,
            foreign = foreign,
            typedShop = typed,
            shopRead = current.shopRead,
            planned = current.planned,
            direction = slip.direction.filedUnder(category),
        )
        state.update { it.copy(phase = ConfirmSlipPhase.Saving) }
        viewModelScope.launch {
            val filed = confirmSlip(confirmation)
            if (filed.isFailure) {
                // #76's shape: Confirm unlocks and the typed form stays, so a second tap can try again.
                toasts.show(ToastMessage(AppText.copy.slips.slipNotSaved, tone = ToastTone.Error))
                state.update { it.copy(phase = ConfirmSlipPhase.Ready) }
                return@launch
            }
            haptics.saved()
            val edited = (slip.amount != null && slip.amount != amount) || (typed.isNotEmpty() && typed != slip.merchant) ||
                turnedTo != null || pickedAt != null
            usageLog.log(UsageEvent.SlipChecked, mapOf(UsageFlag.Edited to edited, UsageFlag.NewKind to (slip.reason == ReviewReason.NewKind)))
            usageLog.log(UsageEvent.SlipFiled, mapOf(UsageFlag.Checked to true))
            val shown = typed.ifEmpty { null } ?: filed.getOrNull()?.counterparty?.let { shownShop(it, AppText.copy.slips.unknownShop) }
            val saved = AppText.copy.slips.saved(amount.formatCompact(), slip.occurredAtEpochMillis.filedDay(), category.name, shown)
            // Run by the shell after this screen has gone, so it holds only the ids.
            val filedIds = listOf(slip.id)
            val paymentId = debtPaymentId
            val undo = toasts.undo {
                undoConfirm(filedIds)
                paymentId?.let { undoSlipDebt(it) }
            }
            toasts.show(ToastMessage(saved, action = undo, onGone = { undoConfirm.settle(filedIds) }))
            val split = filed.getOrNull()?.takeIf { thenSplit }?.let { SlipToSplit(it.transactionId, amount.formatCompact()) }
            state.update { it.copy(phase = ConfirmSlipPhase.Saved, toSplit = split) }
        }
    }

    /**
     * NOT MINE (#161), which is today's discard (#147, R4): the row and the picture go and no hash
     * is kept, so a photo taken again of the same slip is read again (FR-8). They go when the Undo
     * window closes (#219), so the screen leaves at once and Undo brings the slip back to To check.
     */
    fun notMine() {
        if (state.value.saving) return
        state.update { it.copy(phase = ConfirmSlipPhase.Saving) }
        viewModelScope.launch {
            // By the id this screen was opened for, so a slip still being read can go too (21b).
            if (runSuspendCatching { discardWithUndo(slipId) }.isFailure) {
                toasts.show(ToastMessage(AppText.copy.common.notDone, tone = ToastTone.Error))
                state.update { it.copy(phase = ConfirmSlipPhase.Ready) }
                return@launch
            }
            haptics.deleted()
            state.update { it.copy(phase = ConfirmSlipPhase.Dismissed) }
        }
    }

    fun chooseDebt(index: Int) {
        // The yes being saved is about the debt picked then.
        if (index !in debts.indices || state.value.saving) return
        chosenDebt = index
        state.update { it.copy(debtMatch = debtMatch()) }
    }

    fun notThisDebt() {
        debtAnswered = true
        debts = emptyList()
        state.update { it.copy(debtMatch = null) }
    }

    /**
     * Records the picked debt as paid by bank transfer at the slip's own time. The person chose
     * whether the slip also stays as their own spending: kept, it is filed as usual below; not
     * kept, it leaves To check, since paying a friend back is not new spending, and Undo brings it back.
     * A new payment waits for the group first, [ASK_SYNC_WAIT] at most: the friend may have recorded it too. When
     * the group gives no answer the card says so, and the next yes is recorded without one.
     */
    fun payDebt(keepInSpending: Boolean) {
        val slip = state.value.slipAsTyped() ?: return
        val asked = debts.getOrNull(chosenDebt) ?: return
        if (state.value.saving) return
        saidYesTo = if (asked.owedToMe) asked.fromMemberId else asked.toMemberId
        val asksGroup = asked.open && !asked.isUnchecked()
        state.update { it.copy(phase = ConfirmSlipPhase.Saving, debtMatch = it.debtMatch?.copy(checking = asksGroup)) }
        val scope = outlives ?: viewModelScope
        scope.launch(Dispatchers.Main.immediate) {
            val checked = !asksGroup || run {
                // Not stopped at the wait: a slow sync goes on, and the next yes sees what it brings.
                val synced = scope.async(Dispatchers.Main.immediate) { syncForAmounts(asked.groupId) }
                withTimeoutOrNull(ASK_SYNC_WAIT) { synced.await() } ?: false
            }
            // With the screen gone there is nobody to ask again, so the yes counts and its message carries the doubt.
            if (!checked && viewModelScope.isActive) {
                unchecked = asked
                state.value = state.value.copy(phase = ConfirmSlipPhase.Ready).withDebts()
                return@launch
            }
            // A friend can record or remove this payment on their phone while the card is open.
            val debt = findDebts(slip, saidYesTo).firstOrNull { it.isSameAs(asked) }
            if (debt == null) {
                state.value = state.value.copy(phase = ConfirmSlipPhase.Ready).withDebts()
                toasts.show(ToastMessage(AppText.copy.shared.payment.balanceChanged, tone = ToastTone.Error))
                return@launch
            }
            debtPaymentId = paySlipDebt(slip, debt, keepInSpending).getOrElse {
                // As save: the debt card stays and unlocks, so a second tap can try again.
                toasts.show(ToastMessage(AppText.copy.shared.payment.didntSave(debt.amount.formatCompact()), tone = ToastTone.Error))
                state.update { it.copy(phase = ConfirmSlipPhase.Ready, debtMatch = debtMatch()) }
                return@launch
            }
            // Null when nothing was written, as in a build with no shared groups. A match adds no payment.
            if (debt.open && debtPaymentId != null) usageLog.log(UsageEvent.PaymentRecorded, mapOf(UsageKey.Source to UsagePayment.Slip))
            debtAnswered = true
            debts = emptyList()
            val done = listOfNotNull(debt.doneText(), if (checked) null else AppText.copy.shared.settle.askMaybeOld).joinToString(Separators.DOT)
            haptics.saved()
            if (keepInSpending) {
                toasts.show(ToastMessage(done))
                state.update { it.copy(phase = ConfirmSlipPhase.Ready, debtMatch = null, debtPaidNote = debt.keptNote()) }
            } else {
                // As save: run by the shell after this screen has gone, so it holds only the id.
                val left = listOf(slip.id)
                toasts.show(ToastMessage(done, action = toasts.undo { undoConfirm(left) }, onGone = { undoConfirm.settle(left) }))
                state.update { it.copy(phase = ConfirmSlipPhase.Dismissed, debtMatch = null) }
            }
        }
    }

    private fun debtMatch(): DebtMatchUiModel? {
        val chosen = debts.getOrNull(chosenDebt) ?: return null
        val text = AppText.copy.slips
        val amount = chosen.amount.format()
        val recordedOn = chosen.recordedDay()
        return DebtMatchUiModel(
            question = when {
                chosen.isPart -> (if (chosen.owedToMe) text.owedPartQuestion else text.debtPartQuestion)(amount, chosen.owed.format(), chosen.otherName, chosen.groupName)
                chosen.open || recordedOn == null -> (if (chosen.owedToMe) text.owedQuestion else text.debtQuestion)(amount, chosen.otherName, chosen.groupName)
                else -> (if (chosen.owedToMe) text.owedRecordedQuestion else text.recordedQuestion)(amount, chosen.otherName, chosen.groupName, recordedOn)
            },
            // A recorded payment names its day, since the same person can still be owed the same amount.
            choices = debts.map { debt ->
                listOfNotNull(text.debtChoice(debt.otherName, debt.groupName), debt.recordedDay().takeUnless { debt.open }).joinToString(Separators.DOT)
            },
            chosen = chosenDebt,
            keepLabel = if (chosen.owedToMe) text.owedKeep else text.debtKeep,
            warning = recordedOn?.takeIf { chosen.open }?.let { (if (chosen.owedToMe) text.owedSameRecorded else text.sameRecorded)(amount, chosen.otherName, it) },
            left = if (chosen.isPart) text.partLeft(chosen.left.format()) else null,
            maybeOld = chosen.isUnchecked(),
        )
    }

    private fun SlipDebt.isUnchecked(): Boolean = unchecked?.isSameAs(this) == true

    private fun SlipDebt.doneText(): String = with(AppText.copy.slips) {
        when {
            open -> listOfNotNull(
                (if (owedToMe) owedRecorded else debtRecorded)(amount.format(), otherName, groupName),
                if (isPart) stillOwed(left.format()) else null,
            ).joinToString(Separators.DOT)

            else -> (if (owedToMe) owedMatched else debtMatched)(otherName, groupName)
        }
    }

    private fun SlipDebt.keptNote(): String = with(AppText.copy.slips) { (if (owedToMe) owedKeepNote else debtKeepNote)(otherName) }

    private fun SlipDebt.recordedDay(): String? = recorded?.occurredAtEpochMillis?.dateIn(HomeTime)?.dayAndMonth()

    /** [slip] at the amount in the pad. The reader may have misread it as just what a friend is owed. */
    private fun ConfirmSlipUiState.slipAsTyped(): QueuedSlip? {
        val read = slip ?: return null
        val typed = if (entry.isEmpty) null else entry.toSatang()
        if (read.isForeign || typed == read.amount) return read
        return read.copy(amount = typed, lowConfidence = read.lowConfidence - SlipField.Amount)
    }

    /** What the groups say about the slip: the payment it already made, or the debts it could pay. */
    private fun ConfirmSlipUiState.withDebts(): ConfirmSlipUiState {
        val found = slipAsTyped()
        if (found == null || done) return this
        val paid = findDebts.paid(found)
        // The payment it made says which way the money went, though the queue still holds the slip as it was read.
        val way = paid?.let { if (it.owedToMe) Direction.Income else Direction.Expense }
        if (way != null && way != found.direction && newKind) return turned(way).withDebts()
        debtPaymentId = paid?.recorded?.id
        val picked = debts.getOrNull(chosenDebt)
        debts = findDebts(found, saidYesTo)
        // The very same one first: a payment already recorded can stand beside a new debt of the same two people.
        chosenDebt = debts.indexOfFirst { picked?.isSameAs(it) == true }.takeIf { it >= 0 }
            ?: debts.indexOfFirst { picked?.isBetweenTheSame(it) == true }.coerceAtLeast(0)
        return copy(debtMatch = debtMatch(), debtPaidNote = paid?.keptNote())
    }

    private fun QueuedSlip?.toUiState(): ConfirmSlipUiState {
        val offered = categories.forDirection(this?.direction ?: Direction.Expense)
        val suggested = this?.merchant?.takeUnless { it.isReaderNoise() }?.let(suggestCategory)?.takeIf { it in offered }
        return ConfirmSlipUiState(
            // Saving still hands the shop rule `slip.merchant`, noise and all; only the screen says "Unknown shop".
            merchant = this?.merchant?.takeUnless { it.isBlank() }?.let { shownShop(it, AppText.copy.slips.unknownShop) }.orEmpty(),
            date = this?.occurredAtEpochMillis?.slipDate().orEmpty(),
            reference = this?.note.orEmpty(),
            // An amount the parser lifted off the slip is what the reader is here to check. One it
            // could not read arrives null, and the pad stays empty rather than offering a figure.
            entry = this?.amount?.let { if (isForeign) AmountEntry.of(it, Currencies.of(currency).digits) else AmountEntry.of(it) } ?: AmountEntry(),
            currencySymbol = this?.let { Currencies.of(it.currency).symbol } ?: Home.money.symbol,
            asksRate = this?.isForeign == true,
            rateUnit = this?.let { Currencies.of(it.currency).rateUnitLabel() }.orEmpty(),
            lowConfidence = this?.lowConfidence.orEmpty(),
            amountUnread = this != null && amount == null,
            category = suggested,
            categories = offered,
            categoryUsage = usage,
            suggestedFromShop = suggested != null,
            subCategories = subCategories.under(suggested?.id),
            moneyIn = this?.direction == Direction.Income,
            offersPlanned = offersPlanned && (this?.direction ?: Direction.Expense) == Direction.Expense,
            shopRead = this == null || (reason != ReviewReason.Unreadable && merchant.isNotBlank()),
            slipRead = this?.reason != ReviewReason.Unreadable,
            nameable = this?.merchant?.isReaderNoise() == true,
            shopName = this?.merchant?.takeUnless { it.isReaderNoise() }?.let { ShopNames.of(it) ?: it }.orEmpty(),
            slipId = this?.id.orEmpty(),
            pictureCaption = this?.sourceFolder,
            newKind = this?.reason == ReviewReason.NewKind,
            dateUnread = pickedAt == null && SlipField.Date in this?.lowConfidence.orEmpty(),
            occurredAtEpochMillis = this?.occurredAtEpochMillis,
        )
    }

    /** FR-19: the slip's own Bangkok day and time, never the device's: "Fri 14 Aug, 18:30" (p13). */
    private fun Long.slipDate(): String {
        val at = Instant.fromEpochMilliseconds(this).toLocalDateTime(HomeTime)
        return AppText.copy.slips.slipWhen(at.date.label(), "${at.hour.toString().padStart(2, '0')}:${at.minute.toString().padStart(2, '0')}")
    }

    /** Today lists only today (FR-16), so a slip from another day says where it went. */
    private fun Long.filedDay(): String {
        val day = dateIn(HomeTime)
        return if (day == clock.now().dateIn(HomeTime)) AppText.copy.slips.savedToday else day.label()
    }

    /** With its year when that is not this one, so a year read wrong can be seen. */
    private fun LocalDate.label(): String =
        if (year == clock.now().dateIn(HomeTime).year) dayLabel() else "${dayLabel()} ${yearLabel()}"

    private val QueuedSlip.isForeign: Boolean get() = currency != Home.money.code

    private companion object {
        /** Long enough for a cold Room start, and not final: a slip that turns up after it shows. */
        val MISSING_GRACE = 3.seconds
    }
}
