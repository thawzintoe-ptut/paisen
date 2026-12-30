package com.ptut.expense.nav

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.dropUnlessResumed
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.ptut.expense.SplitDraft
import com.ptut.expense.confirm.ConfirmSlipView
import com.ptut.expense.confirm.ConfirmSlipViewModel
import com.ptut.expense.detail.TransactionDetailUiState
import com.ptut.expense.detail.TransactionDetailView
import com.ptut.expense.detail.TransactionDetailViewModel
import com.ptut.expense.di.ReleaseSwitches
import com.ptut.expense.edit.EditPrefill
import com.ptut.expense.edit.EditTransactionView
import com.ptut.expense.edit.EditTransactionViewModel
import com.ptut.expense.review.ReviewView
import com.ptut.expense.review.ReviewViewModel
import com.ptut.expense.shoprule.ShopRuleView
import com.ptut.expense.shoprule.ShopRuleViewModel
import com.ptut.expense.ui.AmountEntry
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** The slip queue, one slip, one record, its shop rule and its edit. */
internal fun NavGraphBuilder.recordRoutes(nav: NavHostController, onSplit: (SplitDraft) -> Unit) {
    composable<PtutRoute.Review> { entry ->
        val review = koinViewModel<ReviewViewModel>()
        val state by review.uiState.collectAsStateWithLifecycle()
        ReviewView(
            state = state,
            onOpenSlip = { nav.navigate(PtutRoute.ConfirmSlip(it)) { launchSingleTop = true } },
            onDiscard = review::discard,
            onFileKnown = review::fileKnown,
            onOpenStamps = { nav.navigate(PtutRoute.StampBook) { launchSingleTop = true } },
            onTurnStamp = { nav.navigate(PtutRoute.StampReveal(it)) { launchSingleTop = true } },
            onBack = { nav.popFrom(entry) },
        )
    }

    composable<PtutRoute.ConfirmSlip> { entry ->
        val slipId = entry.toRoute<PtutRoute.ConfirmSlip>().slipId
        val confirm = koinViewModel<ConfirmSlipViewModel> { parametersOf(slipId) }
        val state by confirm.uiState.collectAsStateWithLifecycle()

        // The row is durable, or the slip gone, before the screen goes, so leaving cannot cancel it.
        // A save goes on to the next slip in To check, and after the last one lands on Today, where
        // the row it made shows; Not mine goes back to the list.
        LaunchedEffect(state.saved, state.dismissed) {
            val next = state.nextSlipId
            when {
                state.saved && next != null -> nav.navigate(PtutRoute.ConfirmSlip(next)) {
                    popUpTo<PtutRoute.ConfirmSlip> { inclusive = true }
                }

                state.saved -> if (!nav.popBackStack<PtutRoute.Today>(inclusive = false)) {
                    nav.openTabAt(PtutRoute.Today)
                }

                state.dismissed -> nav.popBackStack()
            }
            // After the move, so the bill opens over the next slip or Today and closes back to it.
            state.toSplit?.let { onSplit(SplitDraft(PtutRoute.AddSharedExpense(groupId = "", transactionId = it.transactionId), amount = it.amount)) }
        }

        ConfirmSlipView(
            uiState = state,
            onType = confirm::type,
            onCategory = confirm::choose,
            onSubCategory = confirm::chooseSubCategory,
            // The next slip slides in under the same button, so a double tap must not file it unread.
            onSave = dropUnlessResumed { confirm.save() },
            onNotMine = confirm::notMine,
            onClose = { nav.popFrom(entry) },
            onShopName = confirm::nameShop,
            onChooseDebt = confirm::chooseDebt,
            onPayDebt = confirm::payDebt,
            onNotThisDebt = confirm::notThisDebt,
            onPlanned = confirm::markPlanned,
            onRate = confirm::typeRate,
            onSplit = dropUnlessResumed { confirm.save(thenSplit = true) },
            onTurn = confirm::turn,
            onDate = confirm::pickDate,
        )
    }

    sharedComposable<PtutRoute.TransactionDetail> { entry ->
        val route = entry.toRoute<PtutRoute.TransactionDetail>()
        val id = route.transactionId
        // Keyed by where the row was, so Home and History rows never fly to each other on their own push.
        val sharedId = remember(entry) {
            nav.previousBackStackEntry?.destination?.let { from ->
                when {
                    from.hasRoute(PtutRoute.Today::class) -> "today:$id"
                    from.hasRoute(PtutRoute.Ledger::class) || from.hasRoute(PtutRoute.LedgerSlice::class) -> "ledger:$id"
                    else -> null
                }
            }
        }
        val detail =
            koinViewModel<TransactionDetailViewModel> { parametersOf(id, route.asksToDelete) }
        val state by detail.uiState.collectAsStateWithLifecycle()
        val deleted by detail.isDeleted.collectAsStateWithLifecycle()

        // The row is out of the ledger before the screen goes, so leaving cannot
        // cancel the delete — the same order the confirm slip screen saves in.
        LaunchedEffect(deleted) { if (deleted) nav.popBackStack() }

        TransactionDetailView(
            uiState = state,
            onBack = { nav.popFrom(entry) },
            onEdit = { nav.editTransaction(id) },
            onAskToDelete = detail::askToDelete,
            onKeepIt = {
                detail.keepIt()
                // Opened only for the question, so its answer leaves too.
                if (route.asksToDelete) nav.popFrom(entry)
            },
            onConfirmDelete = detail::confirmDelete,
            // #116: the shop rule screen is v2, so the Why card is text alone without it.
            onOpenShopRule = { shop: String -> nav.navigate(PtutRoute.ShopRule(shop)) { launchSingleTop = true } }.takeIf { koinInject<ReleaseSwitches>().v2 },
            onSplit = {
                val amount = (state as? TransactionDetailUiState.Loaded)?.amount?.run { "$symbol$whole$fraction" }
                onSplit(SplitDraft(PtutRoute.AddSharedExpense(groupId = "", transactionId = id), amount = amount))
            },
            onOpenSharedGroup = { nav.navigate(PtutRoute.SharedGroup(it)) { launchSingleTop = true } },
            onSetAlsoRemove = detail::setAlsoRemove,
            onSetPlanned = detail::setPlanned,
            sharedId = sharedId,
        )
    }

    composable<PtutRoute.ShopRule> { entry ->
        val shop = entry.toRoute<PtutRoute.ShopRule>().shop
        val rule = koinViewModel<ShopRuleViewModel> { parametersOf(shop) }
        val state by rule.uiState.collectAsStateWithLifecycle()
        val forgotten by rule.isForgotten.collectAsStateWithLifecycle()

        // The rule is gone before the screen is, so leaving cannot cancel it.
        LaunchedEffect(forgotten) { if (forgotten) nav.popBackStack() }

        ShopRuleView(
            uiState = state,
            onBack = { nav.popFrom(entry) },
            onCategory = { rule.recategorise(it) },
            onForget = { rule.forget() },
            onRename = { rule.rename(it) },
        )
    }

    composable<PtutRoute.EditTransaction> { entry ->
        val route = entry.toRoute<PtutRoute.EditTransaction>()
        val edit = koinViewModel<EditTransactionViewModel> { parametersOf(route.transactionId, route.prefill()) }
        val state by edit.uiState.collectAsStateWithLifecycle()
        val saved by edit.isSaved.collectAsStateWithLifecycle()

        // The correction is durable before the screen goes, so leaving cannot
        // cancel it — the same order the record screen deletes in.
        LaunchedEffect(saved) { if (saved) nav.popBackStack() }

        EditTransactionView(
            uiState = state,
            onClose = { nav.popFrom(entry) },
            onType = edit::type,
            onCategory = edit::choose,
            onSubCategory = edit::chooseSubCategory,
            onTime = edit::setTime,
            onOpenMemo = edit::openMemo,
            onMemo = edit::setMemo,
            onCloseMemo = edit::closeMemo,
            onSave = edit::save,
        )
    }
}

private fun PtutRoute.EditTransaction.prefill() = EditPrefill(
    amount = amount?.let(::AmountEntry),
    categoryId = categoryId,
    subCategoryId = subCategoryId,
    memo = memo,
    occurredAtEpochMillis = occurredAt?.toLongOrNull(),
)
