package com.ptut.expense.nav

import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.toRoute
import com.ptut.expense.agent.AgentInbox
import com.ptut.expense.agent.ProposedAction
import com.ptut.expense.domain.Home
import com.ptut.expense.domain.HomeTime
import com.ptut.expense.domain.usage.UsageSource
import com.ptut.expense.ui.AmountEntry
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toLocalDateTime
import kotlin.reflect.KClass
import kotlin.time.Instant

/**
 * Taps on the bar move between tabs; they do not stack. Without this, tapping Today four times
 * would leave four Todays on the back stack and system back would walk through them.
 *
 * `saveState` and `restoreState` are what make a tab remember its scroll position, so switching
 * away and back is not the same as a fresh open.
 */
fun NavController.switchTab(route: PtutRoute) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

/**
 * A tap on the bar (#217). The lit tab, tapped again, goes back to its own first screen: History
 * lights Today and Activity lights Settings, so [switchTab]'s restore would only bring them back.
 */
fun NavController.selectTab(tab: BarDestination) {
    if (currentDestination.pillSlot() != tab) return switchTab(tab.route)
    if (currentDestination?.hasRoute(tab.route::class) == true) return
    // By type, so Settings opened at a row still matches.
    val popped = when (tab) {
        BarDestination.Today -> popBackStack<PtutRoute.Today>(inclusive = false)
        BarDestination.Reports -> popBackStack<PtutRoute.Reports>(inclusive = false)
        BarDestination.Shared -> popBackStack<PtutRoute.Shared>(inclusive = false)
        BarDestination.Settings -> popBackStack<PtutRoute.Settings>(inclusive = false)
    }
    // Not on the stack, which a tab reached another way can be: open it fresh instead.
    if (!popped) openTabAt(tab.route)
}

/**
 * A tab opened for a reason rather than resumed, so it still behaves as a tab — one entry, no
 * stack — but arrives carrying its argument.
 *
 * [switchTab]'s `restoreState` is what makes this a separate function: restoring the copy the
 * reader last left would put back the arguments saved with it and drop the ones asked for here.
 */
fun NavController.openTabAt(route: PtutRoute) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
    }
}

/**
 * Back from [from], once. A second tap lands after [from] has gone and would pop the screen under it;
 * from Today that empties the graph and leaves a blank screen.
 */
fun NavController.popFrom(from: NavBackStackEntry) {
    if (currentBackStackEntry?.id == from.id && previousBackStackEntry != null) popBackStack()
}

/**
 * `launchSingleTop` keeps the entry on top when only the arguments differ, and with it the old
 * view model, so group B would show group A. A different [route] of the same type replaces it.
 */
inline fun <reified T : PtutRoute> NavController.pushSingle(route: T) {
    val top = currentBackStackEntry
    val replaces = top?.destination?.hasRoute(T::class) == true && top.toRoute<T>() != route
    navigate(route) {
        if (replaces) popUpTo<T> { inclusive = true }
        launchSingleTop = true
    }
}

/**
 * FR-21's record, pushed. `launchSingleTop` guards the double tap: a list row is easy to hit
 * twice, and without it the reader would have to press back twice to leave one screen.
 */
fun NavController.openTransaction(transactionId: String) {
    pushSingle(PtutRoute.TransactionDetail(transactionId))
}

/**
 * FR-21's correction, pushed on top of the record it corrects. `launchSingleTop` guards the double
 * tap the same way [openTransaction] does — two edit screens over one row would let the second
 * save what the first had already changed.
 */
fun NavController.editTransaction(transactionId: String) {
    pushSingle(PtutRoute.EditTransaction(transactionId))
}

/**
 * #206: each [ProposedAction] opens the screen a person would have used by hand, and that screen
 * saves. The Add sheet is not a route, so the shell opens it itself. A recategorise opens the row's
 * Edit screen, where the category is picked again.
 */
fun NavController.openProposed(action: ProposedAction, offersRepeat: Boolean = true) {
    when (action) {
        is ProposedAction.AddTransaction, is ProposedAction.SayExpense -> Unit

        is ProposedAction.Recategorise -> editTransaction(action.transactionId)

        is ProposedAction.EditTransaction -> pushSingle(action.toEdit())

        is ProposedAction.DeleteTransaction -> pushSingle(action.toRecord())

        is ProposedAction.FindInHistory -> pushSingle(action.toHistory())

        is ProposedAction.AddGroupExpense -> if (action.groupId == null) switchTab(PtutRoute.Shared) else pushSingle(action.toBill())

        is ProposedAction.RecordPayment -> {
            val from = action.fromMemberId
            val to = action.toMemberId
            if (from != null && to != null) pushSingle(PtutRoute.RecordPayment(action.groupId, from, to)) else pushSingle(PtutRoute.SharedGroup(action.groupId))
        }

        // #116: repeats are v2; until then the assistant's repeat opens the group it named.
        is ProposedAction.AddRepeat ->
            if (offersRepeat) pushSingle(PtutRoute.RepeatExpense(action.groupId)) else pushSingle(PtutRoute.SharedGroup(action.groupId))

        ProposedAction.ScanSlips -> navigate(PtutRoute.Review) { launchSingleTop = true }
    }
}

/** The bill a group's sheet opens with. With no group yet it names its money, as the group picked for it may count in another. */
internal fun ProposedAction.AddGroupExpense.toBill() = PtutRoute.AddSharedExpense(
    groupId = groupId.orEmpty(),
    amount = amount?.let { AmountEntry.of(it, amountDigits ?: Home.money.digits).typed },
    description = description,
    currency = currency ?: Home.money.code.takeIf { groupId == null && amount != null },
    occurredAt = occurredAtEpochMillis?.toString(),
)

/** The same bill asked for again. Only its day counts: "yesterday" takes the time it was said. */
internal fun PtutRoute.AddSharedExpense.isSameAs(other: PtutRoute.AddSharedExpense): Boolean =
    copy(occurredAt = null) == other.copy(occurredAt = null) && day() == other.day()

private fun PtutRoute.AddSharedExpense.day(): LocalDate? =
    occurredAt?.toLongOrNull()?.let { Instant.fromEpochMilliseconds(it).toLocalDateTime(HomeTime).date }

/**
 * True while opening this would lose what is typed in the Add sheet or in [openBill], the group expense on screen.
 * Only what Gemini sends waits. The bill already open, asked for again, does not: it would open twice.
 */
internal fun ProposedAction.waitsFor(sheetOpen: Boolean, openBill: PtutRoute.AddSharedExpense?): Boolean = when (this) {
    is ProposedAction.AddTransaction -> source == UsageSource.GeminiSheet && sheetOpen
    is ProposedAction.AddGroupExpense -> source == UsageSource.GeminiSheet && (sheetOpen || (openBill != null && !openBill.isSameAs(toBill())))
    else -> false
}

/**
 * The same for everything in the inbox. What Gemini asks about a saved expense waits for any form on screen, and for
 * [openRecord], the Edit screen or the delete question. The same one asked for again does not.
 */
internal fun AgentInbox.Waiting.waitsFor(sheetOpen: Boolean, openBill: PtutRoute.AddSharedExpense?, openRecord: PtutRoute?): Boolean {
    val about = action as? ProposedAction.AboutSaved
    // Left unsaved in the talking panel, it opens by itself, and there can be several.
    val kept = (action as? ProposedAction.AddTransaction)?.takeIf { saidAt != null && it.source != UsageSource.GeminiSheet }
    if (kept != null) return sheetOpen || openBill != null || openRecord != null
    // Quick add has no id: its own sheet is open, and closes for what it asks.
    if (id == null || about == null) return action.waitsFor(sheetOpen, openBill)
    return sheetOpen || openBill != null || (openRecord != null && openRecord != about.toRoute())
}

/** The screen that changes it, asks about it or finds it. */
internal fun ProposedAction.AboutSaved.toRoute(): PtutRoute = when (this) {
    is ProposedAction.EditTransaction -> toEdit()
    is ProposedAction.DeleteTransaction -> toRecord()
    is ProposedAction.FindInHistory -> toHistory()
}

private fun ProposedAction.EditTransaction.toEdit() = PtutRoute.EditTransaction(
    transactionId = transactionId,
    amount = amount?.let { AmountEntry.of(it).typed },
    categoryId = categoryId,
    subCategoryId = subCategoryId,
    memo = memo,
    occurredAt = occurredAtEpochMillis?.toString(),
)

private fun ProposedAction.DeleteTransaction.toRecord() = PtutRoute.TransactionDetail(transactionId, asksToDelete = asks)

private fun ProposedAction.FindInHistory.toHistory() = PtutRoute.Ledger(search)

/**
 * The pill's slot that owns each screen it shows over (#144, N4). Categories and Activity are
 * reached from Settings, so they light Settings. History is pushed from Home since Shared took its
 * slot (#33), so it lights Today; opened from Reports it lights Reports (#220). The shared timeline
 * lights Shared (#140). Every other pushed screen hides the pill (#155): a record, a form or a queue
 * is a task, and the pill would sit over the controls that finish it.
 */
internal val PillSlots: Map<KClass<out PtutRoute>, BarDestination> = mapOf(
    PtutRoute.Today::class to BarDestination.Today,
    PtutRoute.Reports::class to BarDestination.Reports,
    PtutRoute.Ledger::class to BarDestination.Today,
    PtutRoute.LedgerSlice::class to BarDestination.Reports,
    PtutRoute.Shared::class to BarDestination.Shared,
    PtutRoute.SharedActivity::class to BarDestination.Shared,
    PtutRoute.Settings::class to BarDestination.Settings,
    PtutRoute.Categories::class to BarDestination.Settings,
    PtutRoute.Activity::class to BarDestination.Settings,
)

/**
 * The slot to light for this screen, or null where the pill is hidden.
 *
 * It walks [hierarchy] — the graph's parents — rather than comparing the leaf, so it keeps working
 * if a tab ever becomes a nested graph.
 */
fun NavDestination?.pillSlot(): BarDestination? = PillSlots.entries
    .firstOrNull { (route, _) -> this?.hierarchy?.any { it.hasRoute(route) } == true }
    ?.value
