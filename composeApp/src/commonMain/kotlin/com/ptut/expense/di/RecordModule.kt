package com.ptut.expense.di

import com.ptut.expense.add.AddViewModel
import com.ptut.expense.add.RecentAdd
import com.ptut.expense.add.recentAdds
import com.ptut.expense.add.recentGroup
import com.ptut.expense.agent.AgentLoop
import com.ptut.expense.agent.NormaliserSource
import com.ptut.expense.agent.SpeechInput
import com.ptut.expense.confirm.ConfirmSlipViewModel
import com.ptut.expense.detail.TransactionDetailViewModel
import com.ptut.expense.domain.agent.FindSavedRowUseCase
import com.ptut.expense.domain.agent.InterpretQuickAddUseCase
import com.ptut.expense.domain.agent.ReadSpokenSentenceUseCase
import com.ptut.expense.domain.agent.ReadTalkUseCase
import com.ptut.expense.domain.agent.SaveSpokenExpenseUseCase
import com.ptut.expense.domain.agent.UndoSpokenExpenseUseCase
import com.ptut.expense.domain.categories.CategoryRepository
import com.ptut.expense.domain.categories.categoryUsage
import com.ptut.expense.domain.forDirection
import com.ptut.expense.domain.ledger.LedgerRepository
import com.ptut.expense.domain.ledger.LedgerSnapshot
import com.ptut.expense.domain.rules.RuleRepository
import com.ptut.expense.domain.rules.forShop
import com.ptut.expense.domain.settings.ObserveAppChoicesUseCase
import com.ptut.expense.domain.shared.ObserveSharedSnapshotUseCase
import com.ptut.expense.domain.shared.SharedRepository
import com.ptut.expense.domain.slip.FindSlipDebtsUseCase
import com.ptut.expense.domain.slip.UndoConfirmSlipUseCase
import com.ptut.expense.domain.usage.UsageLog
import com.ptut.expense.edit.EditPrefill
import com.ptut.expense.edit.EditTransactionViewModel
import com.ptut.expense.onboarding.Onboarding
import com.ptut.expense.review.ReviewViewModel
import com.ptut.expense.shoprule.ShopRuleViewModel
import com.ptut.expense.sync.flags.Flag
import com.ptut.expense.talk.TalkViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.core.qualifier.named
import org.koin.core.scope.Scope
import org.koin.dsl.module
import kotlin.time.Clock

// Above the module: a top-level val is read in file order, and the module reads this one.
private val CATEGORY_USAGE = named("categoryUsage")
private val RECENT_ADDS = named("recentAdds")

/** Every way a row is written or changed: the Add sheet, the slip queue, one record and its edit. */
val recordModule: Module = module {
    // Counted once per ledger change, off the main thread, and shared by every category picker.
    single(CATEGORY_USAGE) {
        get<LedgerRepository>().allTransactions
            .map { snapshot -> (snapshot as? LedgerSnapshot.Rows)?.transactions.orEmpty().categoryUsage() }
            .distinctUntilChanged()
            .flowOn(Dispatchers.Default)
            .stateIn(appScope(), SharingStarted.WhileSubscribed(5_000), emptyMap())
    }

    single(RECENT_ADDS) {
        get<LedgerRepository>().allTransactions
            .map { snapshot -> (snapshot as? LedgerSnapshot.Rows)?.transactions.orEmpty().recentAdds() }
            .distinctUntilChanged()
            .flowOn(Dispatchers.Default)
            .stateIn(appScope(), SharingStarted.WhileSubscribed(5_000), emptyList())
    }

    // App scope: the toast that settles these outlives the screen that raised it.
    factory { UndoConfirmSlipUseCase(get(), appScope()) }

    // A single: it remembers the last save, so an assistant that asks twice writes one row.
    single {
        val saves = flagOn(Flag.GeminiSave)
        val onboarding = get<Onboarding>()
        SaveSpokenExpenseUseCase(
            normaliser = get(),
            categories = get(),
            ledger = get(),
            record = get(),
            savesDirectly = { saves && onboarding.isFinished.value },
            usage = getOrNull() ?: UsageLog.None,
        )
    }
    factory { UndoSpokenExpenseUseCase(ledger = get(), shared = getOrNull(), undo = get()) }

    // "A slip closes the debt", with one switch for a slip I paid and one for a friend's, until both are tried with real groups.
    factory {
        FindSlipDebtsUseCase(
            enabled = flagOn(Flag.SlipGroupDebt),
            shared = getOrNull(),
            payments = getOrNull(),
            paidBack = flagOn(Flag.SlipPaidBack),
            parts = flagOn(Flag.SlipPartPayment),
        )
    }

    // The retention is read when the screen is built, like the categories: a change made
    // while the queue is on top shows the next time it is opened, not under the reader's thumb.
    viewModel {
        // Resolved here, not inside the lambda: Koin's scope is gone by the time the list calls it.
        val rules = getOrNull<RuleRepository>()
        val stored = storedCategories()
        ReviewViewModel(
            observeQueuedSlips = get(),
            observeTransactions = get(),
            discardSlip = get(),
            retention = get<ObserveAppChoicesUseCase>().invoke().value.retention,
            haptics = get(),
            soonestExpiry = get(),
            observeTodayPlay = get(),
            suggestCategory = { shop -> rules?.rules?.value?.forShop(shop)?.let { rule -> stored.firstOrNull { it.id == rule.categoryId } } },
            categories = stored,
            findDebts = get(),
            confirmSlip = get(),
            undoConfirm = get(),
            toasts = get(),
            usageLog = getOrNull() ?: UsageLog.None,
        )
    }

    // Takes the slip it is confirming as a parameter: one screen per slip, and a holder that
    // outlived the wrong one would offer the reader a different slip's amount.
    viewModel { (slipId: String) ->
        ConfirmSlipViewModel(
            slipId = slipId,
            getSlip = get(),
            observeSlip = get(),
            toasts = get(),
            categories = storedCategories(),
            categoryUsage = categoryUsage(),
            suggestCategory = { shop -> get<RuleRepository>().rules.value.forShop(shop)?.let { rule -> storedCategories().firstOrNull { it.id == rule.categoryId } } },
            offersPlanned = flagOn(Flag.Planned),
            subCategories = storedSubCategories(),
            findDebts = get(),
            haptics = get(),
            getLastRate = get(),
            confirmSlip = get(),
            paySlipDebt = get(),
            undoSlipDebt = get(),
            discardWithUndo = get(),
            undoConfirm = get(),
            observeQueue = get(),
            findSavedCopy = get(),
            usageLog = getOrNull() ?: UsageLog.None,
            syncForAmounts = get(),
            outlives = appScope(),
        )
    }
    // Takes its row as a parameter for the same reason the confirm screen does: one screen per
    // record, and a holder that outlived the wrong one would offer the wrong row to delete.
    viewModel { (transactionId: String, asksToDelete: Boolean) ->
        TransactionDetailViewModel(
            transactionId = transactionId,
            observeTransactions = get(),
            toasts = get(),
            categories = storedCategories(),
            subCategories = storedSubCategories(),
            filingRules = get(),
            haptics = get(),
            shareOptions = get(),
            offersPlanned = flagOn(Flag.Planned),
            deleteImpact = get(),
            setPlannedUseCase = get(),
            deleteTransaction = get(),
            undoDelete = get(),
            openGeminiRow = get(),
            asksToDelete = asksToDelete,
            savedState = get(),
        )
    }
    viewModel { (transactionId: String, prefill: EditPrefill) ->
        EditTransactionViewModel(
            transactionId = transactionId,
            observeTransactions = get(),
            known = storedCategories(),
            subCategories = storedSubCategories(),
            haptics = get(),
            shareOptions = get(),
            toasts = get(),
            editTransaction = get(),
            sharedUsage = categoryUsage(),
            savedState = get(),
            prefill = prefill,
        )
    }

    viewModel {
        // A lambda, not a list: the sheet's Expense/Income toggle re-asks on every switch, and the
        // holder lives as long as the shell, so each ask reads the table as it is now (#115).
        val scope = this
        AddViewModel(
            toasts = get(),
            categories = { scope.storedCategories().forDirection(it) },
            categoryUsage = categoryUsage(),
            recentAdds = get<StateFlow<List<RecentAdd>>>(RECENT_ADDS),
            recentGroup = get<ObserveSharedSnapshotUseCase>().invoke()
                .map { it.recentGroup(Clock.System.now().toEpochMilliseconds()) }
                .distinctUntilChanged()
                .flowOn(Dispatchers.Default),
            subCategories = { scope.storedSubCategories() },
            haptics = get(),
            jarFilledBy = getOrNull(),
            nothingFiledYet = categoryUsage().let { counted -> { counted.value.isEmpty() } },
            // getOrNull, as before: a graph that binds no agent draws no Quick add.
            interpretQuickAdd = getOrNull<AgentLoop>()?.let { InterpretQuickAddUseCase(it, entry = getOrNull()) },
            answerQuestion = get(),
            // #116: voice add is v2; without a speech input the sheet draws no mic.
            speech = getOrNull<SpeechInput>().takeIf { v2On() },
            readSpoken = getOrNull<NormaliserSource>()?.let { normaliser ->
                val saves = flagOn(Flag.VoiceSave)
                ReadSpokenSentenceUseCase(normaliser, stored = get<CategoryRepository>()::stored, savesDirectly = { saves })
            },
            offersCurrencies = currenciesOn(),
            getLastRate = get(),
            recordTransaction = get(),
            undoRecord = get(),
            savedState = get(),
            usageLog = getOrNull() ?: UsageLog.None,
        )
    }

    // The panel the Say expense widget and tile open over the home screen.
    viewModel {
        val saves = flagOn(Flag.VoiceSave)
        val shared = getOrNull<SharedRepository>()
        val filed = get<CategoryRepository>()
        TalkViewModel(
            speech = get(),
            voice = get(),
            read = ReadTalkUseCase(
                entry = get(),
                readClear = ReadSpokenSentenceUseCase(get(), stored = filed::stored, savesDirectly = { saves }),
                loop = get(),
            ),
            answerQuestion = get(),
            findRow = FindSavedRowUseCase(get(), isShared = { shared?.isShared(it) == true }),
            recordTransaction = get(),
            undoRecord = get(),
            editTransaction = get(),
            deleteTransaction = get(),
            undoDelete = get(),
            categories = readCategories(),
            subCategories = { filed.subCategories.value },
            haptics = get(),
            usageLog = getOrNull() ?: UsageLog.None,
            screenReader = get(),
        )
    }

    viewModel { (shop: String) ->
        ShopRuleViewModel(
            shop = shop,
            observeRule = get(),
            recategoriseShop = get(),
            renameShop = get(),
            forgetShop = get(),
            undoForget = get(),
            toasts = get(),
            haptics = get(),
            categories = storedCategories(),
            categoryUsage = categoryUsage(),
        )
    }
}

/** How often each category was used, for the three chips a picker shows first (Hick's law pass). */
internal fun Scope.categoryUsage(): StateFlow<Map<String, Int>> = get(CATEGORY_USAGE)
