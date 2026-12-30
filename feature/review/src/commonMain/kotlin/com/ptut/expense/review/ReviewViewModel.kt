package com.ptut.expense.review

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ptut.expense.domain.Category
import com.ptut.expense.domain.Direction
import com.ptut.expense.domain.EvidenceRetention
import com.ptut.expense.domain.Home
import com.ptut.expense.domain.QueuedSlip
import com.ptut.expense.domain.ReviewReason
import com.ptut.expense.domain.SUBSCRIPTION_STOP_MILLIS
import com.ptut.expense.domain.Transaction
import com.ptut.expense.domain.filedUnder
import com.ptut.expense.domain.forDirection
import com.ptut.expense.domain.isAutomatic
import com.ptut.expense.domain.ledger.LedgerSnapshot
import com.ptut.expense.domain.ledger.LedgerSpan
import com.ptut.expense.domain.ledger.ObserveTransactionsUseCase
import com.ptut.expense.domain.metaLine
import com.ptut.expense.domain.play.ObserveTodayPlayUseCase
import com.ptut.expense.domain.play.TodayPlay
import com.ptut.expense.domain.runSuspendCatching
import com.ptut.expense.domain.shared.Currencies
import com.ptut.expense.domain.shared.formatMinor
import com.ptut.expense.domain.slip.ConfirmSlipUseCase
import com.ptut.expense.domain.slip.DiscardSlipWithUndoUseCase
import com.ptut.expense.domain.slip.FindSlipDebtsUseCase
import com.ptut.expense.domain.slip.GetSoonestEvidenceExpiryUseCase
import com.ptut.expense.domain.slip.ObserveQueuedSlipsUseCase
import com.ptut.expense.domain.slip.SlipConfirmation
import com.ptut.expense.domain.slip.UndoConfirmSlipUseCase
import com.ptut.expense.domain.slip.isReaderNoise
import com.ptut.expense.domain.slip.shownShop
import com.ptut.expense.domain.usage.UsageCount
import com.ptut.expense.domain.usage.UsageEvent
import com.ptut.expense.domain.usage.UsageFlag
import com.ptut.expense.domain.usage.UsageKey
import com.ptut.expense.domain.usage.UsageLog
import com.ptut.expense.locale.AppText
import com.ptut.expense.ui.DisplayAmount
import com.ptut.expense.ui.Haptics
import com.ptut.expense.ui.ToastMessage
import com.ptut.expense.ui.ToastMessages
import com.ptut.expense.ui.ToastTone
import com.ptut.expense.ui.play.strip
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.time.Clock
import kotlin.time.Duration

/**
 * The review queue's state holder. It turns queued slips into cards and owns the one action the
 * screen offers on its own: discarding, which waits out an Undo before it runs (#219).
 *
 * FR-7 is the whole point of the screen, so the amount crosses as a [DisplayAmount]: nothing here
 * can hand a composable a null and let it decide what a missing number looks like.
 */
class ReviewViewModel(
    observeQueuedSlips: ObserveQueuedSlipsUseCase,
    observeTransactions: ObserveTransactionsUseCase,
    private val discardSlip: DiscardSlipWithUndoUseCase,
    /**
     * NFR-4's window as the reader set it. Read when the screen is built rather than observed: a
     * note that changed the deadline under the reader's thumb would be harder to trust, not easier.
     */
    private val retention: Duration = EvidenceRetention,
    clock: Clock = Clock.System,
    /** #114: a haptic on every save and delete, played by the shell. */
    private val haptics: Haptics = Haptics(),
    private val soonestExpiry: GetSoonestEvidenceExpiryUseCase = GetSoonestEvidenceExpiryUseCase(clock),
    /** V2 C05: the run, for the card under an empty tray. None where nothing binds it. */
    observeTodayPlay: ObserveTodayPlayUseCase? = null,
    /** The category a shop's rule files it under, or null for a shop with no rule. */
    private val suggestCategory: (String) -> Category? = { null },
    private val categories: List<Category> = Category.seed(),
    private val findDebts: FindSlipDebtsUseCase = FindSlipDebtsUseCase(),
    private val confirmSlip: ConfirmSlipUseCase? = null,
    private val undoConfirm: UndoConfirmSlipUseCase? = null,
    private val toasts: ToastMessages = ToastMessages(),
    private val usageLog: UsageLog = UsageLog.None,
) : ViewModel() {

    private var queued: List<QueuedSlip> = emptyList()
    private var filing = false

    init {
        viewModelScope.launch {
            runSuspendCatching { observeQueuedSlips().first().size }
                .onSuccess { usageLog.log(UsageEvent.ToCheckOpened, mapOf(UsageKey.Waiting to UsageCount(it))) }
        }
    }

    val uiState: StateFlow<ReviewUiState> = combine(
        observeQueuedSlips(),
        observeTransactions(LedgerSpan.Recent),
        observeTodayPlay?.invoke() ?: flowOf(TodayPlay.Off),
    ) { slips, snapshot, play ->
        queued = slips
        slips.toUiState(snapshot.filedRows()).copy(run = play.run?.strip(play.stampWaiting, slips.size))
    }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(SUBSCRIPTION_STOP_MILLIS),
            initialValue = emptyList<QueuedSlip>().toUiState(emptyList()),
        )

    /**
     * FR-8. The card leaves at once and comes back on Undo. The row and its picture go when the
     * Undo window closes, and [discardSlip] does that, not this class.
     */
    fun discard(id: String) {
        viewModelScope.launch {
            runSuspendCatching { discardSlip(id) }
                .onSuccess { haptics.deleted() }
                .onFailure { toasts.show(ToastMessage(AppText.copy.common.notDone, tone = ToastTone.Error)) }
        }
    }

    /**
     * One tap for every slip whose shop already has a category: a read amount in home money, no doubt
     * on any field, and no group debt it might be paying. Each row can still be changed in History.
     */
    fun fileKnown() {
        val confirm = confirmSlip ?: return
        if (filing) return
        val known = queued.mapNotNull { slip -> slip.knownCategory()?.let { slip to it } }
        if (known.isEmpty()) return
        filing = true
        viewModelScope.launch {
            val filed = mutableListOf<String>()
            known.forEach { (slip, category) ->
                val amount = slip.amount ?: return@forEach
                val done = confirm(
                    SlipConfirmation(
                        slip = slip,
                        categoryId = category.id,
                        subCategoryId = null,
                        amount = amount,
                        foreign = null,
                        typedShop = "",
                        shopRead = true,
                        planned = false,
                        direction = slip.direction.filedUnder(category),
                    ),
                )
                if (done.isSuccess) {
                    filed += slip.id
                    usageLog.log(UsageEvent.SlipFiled, mapOf(UsageFlag.Checked to false))
                }
            }
            filing = false
            if (filed.isNotEmpty()) haptics.saved()
            toasts.show(filedToast(filed, failed = known.size - filed.size))
        }
    }

    /** One line for both halves: a second toast would replace the first and take its Undo with it. */
    private fun filedToast(filed: List<String>, failed: Int): ToastMessage {
        val text = AppText.copy.slips
        val undo = undoConfirm?.takeIf { filed.isNotEmpty() }
        return ToastMessage(
            text = listOfNotNull(
                text.filedKnown(filed.size).takeIf { filed.isNotEmpty() },
                text.knownNotFiled(failed).takeIf { failed > 0 },
            ).joinToString(" "),
            tone = if (failed > 0) ToastTone.Error else ToastTone.Success,
            action = undo?.let { toasts.undo { it(filed) } },
            onGone = undo?.let { { it.settle(filed) } },
        )
    }

    private fun QueuedSlip.knownCategory(): Category? {
        if (reason != ReviewReason.NewMerchant || amount == null || currency != Home.money.code || lowConfidence.isNotEmpty()) return null
        if (merchant.isBlank() || merchant.isReaderNoise() || findDebts(this).isNotEmpty()) return null
        return suggestCategory(merchant)?.takeIf { it in categories.forDirection(direction) }
    }

    /**
     * This screen has no loading state and does not need one: the ledger feeds a single count,
     * and a queue card is worth drawing before that number arrives. Nothing is claimed while the
     * query is out — zero filed is what an unanswered ledger honestly supports, and it corrects
     * itself on the first emission.
     */
    private fun LedgerSnapshot.filedRows(): List<Transaction> = when (this) {
        LedgerSnapshot.Unanswered -> emptyList()
        is LedgerSnapshot.Rows -> transactions
    }

    private fun List<QueuedSlip>.toUiState(transactions: List<Transaction>) = ReviewUiState(
        slips = map { slip ->
            QueuedSlipUi(
                id = slip.id,
                // p12 names a slip with no shop read this way.
                merchant = slip.merchant.takeUnless { it.isBlank() }?.let { shownShop(it, AppText.copy.slips.unknownShop) }
                    ?: AppText.copy.slips.unknownShop,
                meta = slip.metaLine(),
                amount = DisplayAmount.of(slip.amount),
                reason = slip.reason,
                foreignAmount = slip.amount?.takeIf { slip.currency != Home.money.code }
                    ?.let { formatMinor(it.toMinorUnits(), Currencies.of(slip.currency)) },
                moneyIn = slip.direction == Direction.Income,
            )
        },
        retentionNote = retentionNote(),
        filedAutomatically = transactions.count { it.source.isAutomatic },
        knownCount = if (confirmSlip == null) 0 else count { it.knownCategory() != null },
    )

    /**
     * NFR-4, said with the number that applies to this queue rather than the number in the spec.
     *
     * The soonest to expire is the one worth naming: it is the deadline the reader actually has,
     * and quoting the newest slip's would promise time the oldest does not have.
     */
    private fun List<QueuedSlip>.retentionNote(): String =
        AppText.copy.slips.retentionNote(soonestExpiry(this, retention))
}
