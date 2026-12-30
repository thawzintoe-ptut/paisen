package com.ptut.expense.detail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ptut.expense.domain.Category
import com.ptut.expense.domain.Direction
import com.ptut.expense.domain.Home
import com.ptut.expense.domain.HomeTime
import com.ptut.expense.domain.SUBSCRIPTION_STOP_MILLIS
import com.ptut.expense.domain.Separators
import com.ptut.expense.domain.SubCategory
import com.ptut.expense.domain.Transaction
import com.ptut.expense.domain.TransactionSource
import com.ptut.expense.domain.asksToCheck
import com.ptut.expense.domain.colorName
import com.ptut.expense.domain.dateIn
import com.ptut.expense.domain.dayAndMonth
import com.ptut.expense.domain.dayLabel
import com.ptut.expense.domain.format
import com.ptut.expense.domain.formatCompactParts
import com.ptut.expense.domain.iconName
import com.ptut.expense.domain.isAutomatic
import com.ptut.expense.domain.ledger.DeleteTransactionUseCase
import com.ptut.expense.domain.ledger.LedgerSnapshot
import com.ptut.expense.domain.ledger.LedgerSpan
import com.ptut.expense.domain.ledger.ObserveTransactionsUseCase
import com.ptut.expense.domain.ledger.UndoDeleteTransactionUseCase
import com.ptut.expense.domain.ledger.rowWithId
import com.ptut.expense.domain.monthShort
import com.ptut.expense.domain.record.FilingRules
import com.ptut.expense.domain.record.GetDeleteImpactUseCase
import com.ptut.expense.domain.record.ObserveFilingRulesUseCase
import com.ptut.expense.domain.record.ObserveShareOptionsUseCase
import com.ptut.expense.domain.record.SetPlannedUseCase
import com.ptut.expense.domain.record.ShareOptions
import com.ptut.expense.domain.rules.RememberedMerchant
import com.ptut.expense.domain.runSuspendCatching
import com.ptut.expense.domain.shared.Currencies
import com.ptut.expense.domain.shared.formatMinor
import com.ptut.expense.domain.shared.rateUnitLabel
import com.ptut.expense.domain.slip.shownShop
import com.ptut.expense.domain.spoken
import com.ptut.expense.domain.timeOfDayIn
import com.ptut.expense.domain.today.OpenGeminiRowUseCase
import com.ptut.expense.locale.AppText
import com.ptut.expense.locale.currencyCopy
import com.ptut.expense.locale.inAppDigits
import com.ptut.expense.ui.Haptics
import com.ptut.expense.ui.MetaField
import com.ptut.expense.ui.MetaGlyph
import com.ptut.expense.ui.ToastMessage
import com.ptut.expense.ui.ToastMessages
import com.ptut.expense.ui.ToastTone
import com.ptut.expense.ui.TransactionMetaRow
import com.ptut.expense.ui.displayName
import com.ptut.expense.ui.filedAs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlin.time.Clock

/** A field the record does not carry. Never blank: an empty line reads as a rendering fault. */
private const val NOT_RECORDED = "—"

private const val ASKED = "asked"

/**
 * FR-21's record, on its own screen because the action it leads to is destructive.
 *
 * It observes every row ([LedgerSpan.All]) rather than asking for one row by id. That flow is
 * already hot — the Ledger holds it open — so this costs a `firstOrNull` per emission and no
 * new query, and it keeps the screen live: #53 corrects a row and this redraws, where a value
 * read once would keep showing the figure the reader has just changed.
 */
class TransactionDetailViewModel(
    private val transactionId: String,
    observeTransactions: ObserveTransactionsUseCase,
    private val toasts: ToastMessages,
    private val categories: List<Category> = Category.seed(),
    /** Read when the screen is built, like [categories]: the record names its sub-category (#112). */
    private val subCategories: List<SubCategory> = emptyList(),
    /**
     * The shops the app has been taught. Read so the record can say which rule filed it and lead
     * to the one screen that may change it — FR-12's correction had nowhere to live once rev 5
     * took the shops screen away.
     *
     * In a screen test's graph there are none. The record then draws without the row, which is
     * the same thing it does for a row no rule filed.
     */
    filingRules: ObserveFilingRulesUseCase = ObserveFilingRulesUseCase(),
    /** #22: debug builds only until the weekly note has been tried. */
    private val offersPlanned: Boolean = false,
    /** FR-19: the transaction's own Bangkok day and time, never the device's. */
    private val zone: TimeZone = HomeTime,
    /** Only to ask what today is. Which totals a delete moves depends on the day it happens. */
    clock: Clock = Clock.System,
    /** #114: a haptic on every save and delete, played by the shell. */
    private val haptics: Haptics = Haptics(),
    /** #186: v2's groups. None in a screen test's graph, and the record then draws as v1 does. */
    shareOptions: ObserveShareOptionsUseCase = ObserveShareOptionsUseCase(),
    private val deleteImpact: GetDeleteImpactUseCase = GetDeleteImpactUseCase(clock, zone),
    private val setPlannedUseCase: SetPlannedUseCase,
    private val deleteTransaction: DeleteTransactionUseCase,
    private val undoDelete: UndoDeleteTransactionUseCase,
    private val openGeminiRow: OpenGeminiRowUseCase = OpenGeminiRowUseCase(),
    /** Opened to delete the row, so the question is up at once. */
    asksToDelete: Boolean = false,
    savedState: SavedStateHandle = SavedStateHandle(),
) : ViewModel() {

    private val allRows = observeTransactions.one(transactionId, viewModelScope)

    private val rulesNow: () -> FilingRules = filingRules::now

    /** Once: a screen brought back later must not ask again by itself. */
    private val deleteAsk = MutableStateFlow(DeleteAsk(confirming = asksToDelete && savedState.get<Boolean>(ASKED) == null))

    private val gone = MutableStateFlow(false)

    init {
        savedState[ASKED] = true
        rememberOpened()
    }

    /**
     * True once the row is out of the ledger and the undo is on screen. The shell leaves on this
     * rather than on the tap: popping first destroys this holder, and a cancelled `viewModelScope`
     * would take the delete or the undo with it.
     */
    val isDeleted: StateFlow<Boolean> = gone.asStateFlow()

    val uiState: StateFlow<TransactionDetailUiState> =
        // Rules are observed too, so a rule changed elsewhere redraws the card (#117).
        combine(
            allRows,
            deleteAsk,
            filingRules(),
            shareOptions(transactionId),
        ) { rows, ask, known, groups ->
            when (val state = detailOf(rows, known)) {
                is TransactionDetailUiState.Loaded -> state.withShared(groups).copy(confirmingDelete = ask.confirming, alsoRemoveFromGroup = ask.alsoRemove)
                else -> state
            }
        }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(SUBSCRIPTION_STOP_MILLIS),
                initialValue = firstFrame(),
            )

    /**
     * A row opened from Home or Ledger is already in the ledger, so it draws on the first frame and
     * the row's circle has something to grow into. Groups follow a frame later. Only a found row is
     * seeded: "gone" waits for the observed answer, as before.
     */
    private fun firstFrame(): TransactionDetailUiState =
        detailOf(allRows.value, rulesNow()) as? TransactionDetailUiState.Loaded ?: TransactionDetailUiState.Loading

    /**
     * The seam now says which emptiness it means, so this asks it instead of guessing. It used to
     * read any empty ledger as still-loading to avoid flashing "gone" on a cold open, which cost
     * the opposite mistake: delete the only transaction and the record really was gone, but the
     * screen hung on a blank header saying nothing.
     */
    private fun detailOf(snapshot: LedgerSnapshot, known: FilingRules): TransactionDetailUiState = when (snapshot) {
        LedgerSnapshot.Unanswered -> TransactionDetailUiState.Loading

        is LedgerSnapshot.Rows ->
            snapshot.transactions
                .firstOrNull { it.id == transactionId }
                ?.toLoaded(known)
                ?: TransactionDetailUiState.Missing
    }

    /** Opening the record is the look Today asked for. */
    private fun rememberOpened() = viewModelScope.launch {
        val row = allRows.filterIsInstance<LedgerSnapshot.Rows>().first().transactions.firstOrNull { it.id == transactionId }
        if (row?.asksToCheck == true) openGeminiRow(transactionId)
    }

    private fun Transaction.toLoaded(known: FilingRules): TransactionDetailUiState.Loaded {
        val merchant = displayName(categories, subCategories)
        val moved = totalsMovedPhrase()
        val text = AppText.copy.record
        return TransactionDetailUiState.Loaded(
            merchant = merchant,
            amount = amount.formatCompactParts(),
            spoken = "$merchant, ${amount.spoken()} ${direction.spokenVerb()}",
            // The card is the only place the merchant's own category glyph appears, which is
            // why the CATEGORY row below carries the plain tag instead.
            categoryIcon = iconName(categories),
            categoryColor = colorName(categories),
            rows = metaRows(),
            asksToCheck = asksToCheck,
            imageNote = AppText.copy.record.slipImageGone.takeIf { source.isAutomatic },
            deleteMoves = moved?.let { text.comesOff(amount.format(), it) } ?: text.comesOffHistory(amount.format()),
            isIncome = direction == Direction.Income,
            isSaving = direction == Direction.Saving,
            planned = planned,
            offersPlanned = offersPlanned && direction == Direction.Expense,
            ruleFooter = ruleFooter(known),
            shopRule = shopRule(known),
        )
    }

    /**
     * The Why card (p16), only on a row a rule filed and still in that rule's category (#117). A
     * hand entry, a confirmed slip or an edited row has a different story than the card would tell.
     */
    private fun Transaction.shopRule(known: FilingRules): ShopRuleRowUiModel? {
        val shop = counterparty ?: return null
        val rule = known.filedBy(this) ?: return null

        val lands = categories.firstOrNull { it.id == rule.categoryId }?.name ?: return null
        return ShopRuleRowUiModel(shop = shop, filesUnder = lands, why = rule.why(shop, lands))
    }

    /** "You picked it for Foodland on 2 Aug. 11 slips since went the same way." (p16) */
    private fun RememberedMerchant.why(shop: String, category: String): String {
        val text = AppText.copy.record
        val picked = if (createdAtEpochMillis > 0) {
            val on = createdAtEpochMillis.dateIn(zone)
            text.pickedOn(shop, category, on.day, on.monthShort())
        } else {
            text.picked(shop, category)
        }
        val since = if (filedByRule > 1) text.slipsSince(filedByRule) else text.firstSlip
        return "$picked $since"
    }

    /**
     * "this month", or null when nothing moves. A row too old to touch any of the three still
     * leaves the ledger, and both sentences say so in their own words for that case.
     */
    private fun Transaction.totalsMovedPhrase(): String? {
        val moved = deleteImpact(occurredAtEpochMillis)
        return moved.takeIf { it.isNotEmpty() }?.phrase()
    }

    /**
     * FR-12, and required: without it people assume delete undoes the learning as well. A row
     * added by hand taught no rule, so it gets the true version of the same promise rather than
     * one about a merchant it never had.
     */
    private fun Transaction.ruleFooter(known: FilingRules): String {
        val text = AppText.copy.record
        val merchant = counterparty ?: return if (source == TransactionSource.Gemini) text.onlyThisOne else text.handFooter
        val rule = known.nextFor(this)
        val sortedInto = rule?.let { held -> categories.firstOrNull { it.id == held.categoryId }?.name }
            ?: return text.onlyThisOne
        return text.staysSorted(shownShop(merchant, AppText.copy.slips.unknownShop), sortedInto)
    }

    private fun Transaction.metaRows(): List<TransactionMetaRow> = listOfNotNull(
        TransactionMetaRow(MetaField.Category, filedAs(categories, subCategories), icon = MetaGlyph.Tag),
        // #33: what was paid in kyat and the rate that made it baht.
        foreign?.let { paid ->
            val currency = Currencies.of(paid.currency)
            TransactionMetaRow(MetaField.Paid, currencyCopy().atRate(formatMinor(paid.originalMinor, currency), Home.money.symbol, paid.rate.typedFor(currency.rateUnit).inAppDigits(), currency.rateUnitLabel()), icon = MetaGlyph.Tag)
        },
        // In full here: a row's name is only the note's first line, cut to fit (#210).
        memo?.let { TransactionMetaRow(MetaField.Note, it, icon = MetaGlyph.Note) },
        TransactionMetaRow(MetaField.Date, occurredAt(), icon = MetaGlyph.Time),
        TransactionMetaRow(MetaField.Source, provenance(), icon = MetaGlyph.Source),
        // The handoff asks for the reference in monospace "as on confirm slip". #20 moved
        // tabular figures onto every type slot, so confirm slip no longer marks it either and a
        // per-field flag here would be a switch that changes nothing.
        TransactionMetaRow(MetaField.Reference, reference ?: NOT_RECORDED, icon = MetaGlyph.Tag),
    )

    private fun Transaction.occurredAt(): String =
        AppText.copy.phrases.dateAndTime(occurredAtEpochMillis.dateIn(zone).dayLabel(), occurredAtEpochMillis.timeOfDayIn(zone))

    /**
     * Where the row came from, and when it was last corrected. Two facts, so two clauses —
     * which is why [Transaction.editedAt] is a field of its own rather than a fourth source.
     *
     * The handoff writes this as "K PLUS slip · filed by rule". The rule half is left off: a row
     * carries no rule id, so this cannot tell a slip a rule filed from one the reader categorised
     * in the review queue — and a confident wrong answer on the screen whose next action is
     * delete costs more than saying less.
     */
    private fun Transaction.provenance(): String {
        val origin = origin()
        val corrected = editedAt ?: return origin
        return "$origin${Separators.DOT}${AppText.copy.record.editedOn(corrected.dateIn(zone).dayAndMonth())}"
    }

    private fun Transaction.origin(): String = when (source) {
        // "K PLUS slip · Screenshots" once the folder is stored (#170).
        TransactionSource.Scan -> listOfNotNull(AppText.copy.record.kplusSlip, sourceFolder).joinToString(Separators.DOT)

        TransactionSource.Share -> AppText.copy.record.sharedSlip

        TransactionSource.Manual -> AppText.copy.record.addedByHand

        TransactionSource.Gemini -> AppText.copy.record.addedWithGemini
    }

    /** #186: which group holds this purchase, or that it can still go to one. */
    private fun TransactionDetailUiState.Loaded.withShared(options: ShareOptions?): TransactionDetailUiState.Loaded {
        if (options == null) return this
        val group = options.holding
        return copy(
            canShare = group == null && !isIncome && !isSaving,
            sharedGroupId = group?.id,
            sharedGroupName = group?.name,
        )
    }

    /** #22: planned on or off, written at once like a switch in Settings. */
    fun setPlanned(on: Boolean) {
        viewModelScope.launch { runSuspendCatching { setPlannedUseCase(transactionId, on) }.onFailure { toasts.show(ToastMessage(AppText.copy.common.notDone, tone = ToastTone.Error)) } }
    }

    fun setAlsoRemove(on: Boolean) {
        deleteAsk.update { it.copy(alsoRemove = on) }
    }

    /** FR-21: the tap asks, it does not delete. Nothing reaches the ledger until [confirmDelete]. */
    fun askToDelete() {
        deleteAsk.update { it.copy(confirming = true) }
    }

    /** The calm option. Named for its outcome, the way the button the reader taps is. */
    fun keepIt() {
        deleteAsk.update { it.copy(confirming = false) }
    }

    /**
     * Deletes now and offers the row back, rather than marking it and sweeping later.
     *
     * The alternative — a soft delete finalised when the window closes — would put a `deletedAt`
     * filter on every query in the app to buy six seconds, and both behave the same when the
     * process dies mid-window: the delete stands. Here the only thing at risk is the undo, which
     * is the thing the reader can already see is temporary.
     */
    fun confirmDelete() {
        val row = allRows.value.rowWithId(transactionId) ?: return
        val name = row.displayName(categories, subCategories)
        val ask = deleteAsk.value
        deleteAsk.value = ask.copy(confirming = false)
        val undoDelete = undoDelete
        val text = AppText.copy.record
        viewModelScope.launch {
            // #186: ticked removes the group's copy too; unticked keeps it and only the link goes.
            val receipt = runSuspendCatching { deleteTransaction(row, alsoRemoveShared = ask.alsoRemove) }.getOrElse {
                toasts.show(ToastMessage(AppText.copy.common.notDone, tone = ToastTone.Error))
                return@launch
            }
            haptics.deleted()
            val groupName = receipt.groupName?.takeIf { receipt.removedShared }
            toasts.show(
                ToastMessage(
                    text = if (groupName != null) text.deletedFromGroup(name, groupName) else text.deleted(name),
                    tone = ToastTone.Deleted,
                    // The action outlives this holder: the screen pops as soon as the row goes,
                    // so the shell runs it and the receipt travels in the lambda rather than in here.
                    action = toasts.undo { undoDelete(receipt) },
                ),
            )
            gone.value = true
        }
    }
}

/** The delete question: whether it is open, and whether the group's copy goes too (#186). */
private data class DeleteAsk(val confirming: Boolean = false, val alsoRemove: Boolean = true)

/** TalkBack reads "−" as "dash", so the direction is spoken as a word beside the figure. */
private fun Direction.spokenVerb(): String = when (this) {
    Direction.Income -> AppText.copy.record.received
    Direction.Expense -> AppText.copy.record.spent
    Direction.Saving -> AppText.copy.record.putAside
}
