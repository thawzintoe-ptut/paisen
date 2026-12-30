package com.ptut.expense.nav

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.ptut.expense.SplitDraft
import com.ptut.expense.di.ReleaseSwitches
import com.ptut.expense.domain.play.ObservePlayOnUseCase
import com.ptut.expense.domain.play.PlayPart
import com.ptut.expense.domain.play.PlayTip
import com.ptut.expense.newCategoryId
import com.ptut.expense.shared.AddExpenseActions
import com.ptut.expense.shared.AddExpenseView
import com.ptut.expense.shared.AddExpenseViewModel
import com.ptut.expense.shared.ExpensePrefill
import com.ptut.expense.shared.GroupAwardsView
import com.ptut.expense.shared.GroupAwardsViewModel
import com.ptut.expense.shared.GroupDetailView
import com.ptut.expense.shared.GroupDetailViewModel
import com.ptut.expense.shared.GroupInvite
import com.ptut.expense.shared.GroupManage
import com.ptut.expense.shared.GroupPlayEntries
import com.ptut.expense.shared.GroupPlayViewModel
import com.ptut.expense.shared.GroupSettingsViewModel
import com.ptut.expense.shared.GroupTab
import com.ptut.expense.shared.GroupTabsState
import com.ptut.expense.shared.JoinView
import com.ptut.expense.shared.JoinViewModel
import com.ptut.expense.shared.PayAskActions
import com.ptut.expense.shared.PeopleView
import com.ptut.expense.shared.PeopleViewModel
import com.ptut.expense.shared.PersonManage
import com.ptut.expense.shared.RecordPaymentView
import com.ptut.expense.shared.RecordPaymentViewModel
import com.ptut.expense.shared.RepeatExpenseActions
import com.ptut.expense.shared.RepeatExpenseView
import com.ptut.expense.shared.RepeatExpenseViewModel
import com.ptut.expense.shared.SharedActivityView
import com.ptut.expense.shared.SharedActivityViewModel
import com.ptut.expense.shared.SharedView
import com.ptut.expense.shared.SharedViewModel
import com.ptut.expense.shared.TripRecapView
import com.ptut.expense.shared.TripRecapViewModel
import com.ptut.expense.shared.WhoPaysWheelView
import com.ptut.expense.shared.WhoPaysWheelViewModel
import com.ptut.expense.shared.WhoPaysWhomUiState
import com.ptut.expense.shared.WhoPaysWhomView
import com.ptut.expense.shared.WhoPaysWhomViewModel
import com.ptut.expense.ui.play.TipPointer
import com.ptut.expense.ui.sky.CategoryManage
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** v2's shared groups: the list, one group, its expenses, repeats and payments. */
internal fun NavGraphBuilder.sharedRoutes(nav: NavHostController, onSplit: (SplitDraft) -> Unit) {
    sharedComposable<PtutRoute.Shared> {
        val shared = koinViewModel<SharedViewModel>()
        val switches = koinInject<ReleaseSwitches>()
        val state by shared.uiState.collectAsStateWithLifecycle()
        SharedView(
            uiState = state,
            onSearch = shared::search,
            onDismissLost = shared::dismissLost,
            onSplitBill = { onSplit(SplitDraft(PtutRoute.AddSharedExpense(groupId = ""))) },
            onPay = { groupId, from, to, amount -> nav.navigate(PtutRoute.RecordPayment(groupId, from, to, amount)) { launchSingleTop = true } },
            onCreateGroup = { name, type, icon, members, currency ->
                shared.createGroup(name, type, icon, members, currency) { nav.navigate(PtutRoute.SharedGroup(it, invite = true)) }
            },
            onAddPerson = { name, personId ->
                shared.addPerson(name, personId) { nav.navigate(PtutRoute.SharedGroup(it, invite = true)) }
            },
            onOpenGroup = { nav.navigate(PtutRoute.SharedGroup(it)) { launchSingleTop = true } },
            onOpenActivity = { nav.navigate(PtutRoute.SharedActivity) { launchSingleTop = true } },
            onJoinCode = { nav.navigate(PtutRoute.Join(it)) { launchSingleTop = true } },
            // #114: People is v1, one row under the groups (board 30).
            onOpenPeople = { nav.navigate(PtutRoute.People) { launchSingleTop = true } },
        )
    }

    composable<PtutRoute.RepeatExpense> { entry ->
        val route = entry.toRoute<PtutRoute.RepeatExpense>()
        val repeat = koinViewModel<RepeatExpenseViewModel> { parametersOf(route.groupId, route.ruleId.orEmpty()) }
        val state by repeat.uiState.collectAsStateWithLifecycle()
        val done by repeat.isDone.collectAsStateWithLifecycle()
        LaunchedEffect(done) { if (done) nav.popBackStack() }
        RepeatExpenseView(
            uiState = state,
            actions = RepeatExpenseActions(
                onBack = { nav.popFrom(entry) },
                onDescription = repeat::setDescription,
                onAmount = repeat::setAmount,
                onFrequency = repeat::setFrequency,
                onStart = repeat::setStart,
                onEnd = repeat::setEnd,
                onRemind = repeat::setRemind,
                onPayer = repeat::setPayer,
                onSave = repeat::save,
                onStop = repeat::stop,
            ),
        )
    }

    composable<PtutRoute.People> { entry ->
        val people = koinViewModel<PeopleViewModel>()
        val state by people.uiState.collectAsStateWithLifecycle()
        PeopleView(
            uiState = state,
            onBack = { nav.popFrom(entry) },
            onSearch = people::search,
            manage = PersonManage(
                onSetArchived = people::setArchived,
                onAnswerSame = people::answerSamePerson,
                onSeparate = people::separate,
                onSetHidden = people::setHidden,
            ),
            onAddPerson = { name, personId ->
                people.addPerson(name, personId) { nav.navigate(PtutRoute.SharedGroup(it, invite = true)) }
            },
        )
    }

    composable<PtutRoute.Join> { entry ->
        val code = entry.toRoute<PtutRoute.Join>().code
        val join = koinViewModel<JoinViewModel> { parametersOf(code) }
        val state by join.uiState.collectAsStateWithLifecycle()
        JoinView(
            uiState = state,
            onBack = { nav.popFrom(entry) },
            onPick = join::pick,
            onOpenGroup = join::openGroup,
            onRetry = join::retry,
            onJoined = { groupId ->
                nav.navigate(PtutRoute.SharedGroup(groupId)) {
                    popUpTo<PtutRoute.Join> { inclusive = true }
                    launchSingleTop = true
                }
            },
        )
    }

    sharedComposable<PtutRoute.SharedGroup> { entry ->
        val route = entry.toRoute<PtutRoute.SharedGroup>()
        val groupId = route.groupId
        val group = koinViewModel<GroupDetailViewModel> { parametersOf(groupId) }
        val groupSettings = koinViewModel<GroupSettingsViewModel> { parametersOf(groupId) }
        val state by group.uiState.collectAsStateWithLifecycle()
        val signedIn by group.signedIn.collectAsStateWithLifecycle()
        val inviteAction by groupSettings.inviteAction.collectAsStateWithLifecycle()
        val groupAction by groupSettings.groupActionState.collectAsStateWithLifecycle()
        val groupRemoved by groupSettings.isRemoved.collectAsStateWithLifecycle()
        val refreshing by group.isRefreshing.collectAsStateWithLifecycle()
        val tab by group.tab.collectAsStateWithLifecycle()
        val who = koinViewModel<WhoPaysWhomViewModel> { parametersOf(groupId) }
        // Mapped only while Balances shows. Activity stays on: its tab counts what is new.
        val balances = if (tab == GroupTab.Balances) who.uiState.collectAsStateWithLifecycle().value else WhoPaysWhomUiState.Loading
        val activity = koinViewModel<SharedActivityViewModel> { parametersOf(groupId) }
        val activityState by activity.uiState.collectAsStateWithLifecycle()
        val activitySince by group.activitySince.collectAsStateWithLifecycle()
        // #94–#97: read when the screen is built, as a flag is.
        val playOn = koinInject<ObservePlayOnUseCase>()
        val switches = koinInject<ReleaseSwitches>()
        val groupPlay = koinViewModel<GroupPlayViewModel> { parametersOf(groupId) }
        val playState by groupPlay.uiState.collectAsStateWithLifecycle()
        LaunchedEffect(activitySince) { activity.since(activitySince) }
        LaunchedEffect(groupRemoved) { if (groupRemoved) nav.popBackStack() }
        GroupDetailView(
            uiState = state,
            onBack = { nav.popFrom(entry) },
            onSettleUp = { from, to -> nav.navigate(PtutRoute.RecordPayment(groupId, from, to)) { launchSingleTop = true } },
            onBalances = { nav.navigate(PtutRoute.WhoPaysWhom(groupId)) { launchSingleTop = true } },
            onAddExpense = { nav.navigate(PtutRoute.AddSharedExpense(groupId)) { launchSingleTop = true } },
            onOpenExpense = { nav.navigate(PtutRoute.AddSharedExpense(groupId, it)) { launchSingleTop = true } },
            onAddAgain = { amount, description ->
                nav.navigate(PtutRoute.AddSharedExpense(groupId, amount = amount, description = description)) { launchSingleTop = true }
            },
            onRepeat = { nav.navigate(PtutRoute.RepeatExpense(groupId)) { launchSingleTop = true } }.takeIf { switches.v2 },
            onOpenRepeat = { id: String -> nav.navigate(PtutRoute.RepeatExpense(groupId, id)) { launchSingleTop = true } }.takeIf { switches.v2 },
            manage = GroupManage(
                action = groupAction,
                onSetPromptPay = group::setPromptPay,
                onEdit = groupSettings::editGroup,
                onRemove = groupSettings::removeGroup,
                onDismissError = groupSettings::dismissGroupError,
                onAddPeople = groupSettings::addPeople,
                onRemoveMember = groupSettings::removeMember,
                onRemovePayment = group::removePayment,
            ),
            invite = GroupInvite(
                openOnStart = route.invite,
                signedIn = signedIn,
                action = inviteAction,
                onInvite = groupSettings::invite,
                onNewLink = groupSettings::newLink,
                onSwitchOff = groupSettings::switchOff,
            ),
            refreshing = refreshing,
            onRefresh = group::refresh,
            play = GroupPlayEntries(
                onWheel = { nav.navigate(PtutRoute.WhoPaysWheel(groupId)) { launchSingleTop = true } }.takeIf { playOn.now(PlayPart.Wheel) },
                onAwards = { nav.navigate(PtutRoute.GroupAwards(groupId)) { launchSingleTop = true } }.takeIf { playOn.now(PlayPart.Awards) },
                onRecap = { nav.navigate(PtutRoute.TripRecap(groupId)) { launchSingleTop = true } }.takeIf { playState.tripEnded == true },
                tripEnded = playState.tripEnded,
                onTripEnded = groupPlay::endTrip,
                allSquare = playState.allSquare,
                reactions = playState.reactions,
                onReact = groupPlay::react,
            ),
            tabs = GroupTabsState(
                selected = tab,
                onSelect = group::showTab,
                balances = balances,
                onSimplify = who::setSimplify,
                onSettleMine = { from, to, amount -> nav.navigate(PtutRoute.RecordPayment(groupId, from, to, amount)) { launchSingleTop = true } },
                activity = activityState,
                ask = who.askActions(),
            ),
        )
    }

    composable<PtutRoute.AddSharedExpense> { entry ->
        val route = entry.toRoute<PtutRoute.AddSharedExpense>()
        // Koin's parameters do not carry a null, so a new expense travels as "".
        val add = koinViewModel<AddExpenseViewModel> {
            parametersOf(route.groupId, route.expenseId.orEmpty(), route.transactionId.orEmpty(), route.prefill())
        }
        val state by add.uiState.collectAsStateWithLifecycle()
        val saved by add.isSaved.collectAsStateWithLifecycle()
        val close: () -> Unit = { nav.popFrom(entry) }
        LaunchedEffect(saved) {
            if (!saved) return@LaunchedEffect
            close()
            // Someone else paid, so the purchase this was split from left History and its page would open empty.
            if (add.leftHistory && nav.currentBackStackEntry?.destination?.hasRoute<PtutRoute.TransactionDetail>() == true) nav.popBackStack()
        }
        val leaveForCategories: (PtutRoute) -> Unit = { categories ->
            add.leaveForCategories()
            nav.navigate(categories) { launchSingleTop = true }
        }
        AddExpenseView(
            uiState = state,
            actions = AddExpenseActions(
                onClose = close,
                onAmount = add::setAmount,
                onRate = add::setRate,
                onCurrency = add::setCurrency,
                onDescription = add::setDescription,
                onNote = add::setNote,
                onTime = add::setTime,
                onCategory = add::setCategory,
                onSubCategory = add::setSubCategory,
                onPayer = add::setPayer,
                onQuickSplit = add::setQuickSplit,
                onQuickPayer = add::setQuickPayer,
                onIncluded = add::setIncluded,
                onPickMode = add::pickMode,
                onOpenSplit = add::openSplit,
                onSplitMode = add::setSplitMode,
                onWeight = add::setWeight,
                onGiveLeft = add::giveLeftToLastEdited,
                onSave = add::save,
                onRemove = { add.remove(onRemoved = close) },
                onChangeGroup = { onSplit(SplitDraft(route.with(add.carried()), amount = add.amountShown())) },
                manageCategories = CategoryManage(
                    onNew = { leaveForCategories(PtutRoute.EditCategory(newCategoryId(), isNew = true, backAfterSave = true)) },
                    onEdit = { leaveForCategories(PtutRoute.Categories) },
                ),
            ),
            offerSplitOptions = koinInject<ReleaseSwitches>().v2,
        )
    }

    composable<PtutRoute.WhoPaysWhom> { entry ->
        val (groupId, askFrom) = entry.toRoute<PtutRoute.WhoPaysWhom>()
        val who = koinViewModel<WhoPaysWhomViewModel> { parametersOf(groupId) }
        val state by who.uiState.collectAsStateWithLifecycle()
        val ask = who.askActions()
        if (ask != null && askFrom != null) LaunchedEffect(who, askFrom) { who.askOnArrival(askFrom) }
        WhoPaysWhomView(
            uiState = state,
            onBack = { nav.popFrom(entry) },
            onSimplify = who::setSimplify,
            onSettle = { from, to -> nav.navigate(PtutRoute.RecordPayment(groupId, from, to)) { launchSingleTop = true } },
            onSettleMine = { from, to, amount -> nav.navigate(PtutRoute.RecordPayment(groupId, from, to, amount)) { launchSingleTop = true } },
            ask = ask,
        )
    }

    composable<PtutRoute.RecordPayment> { entry ->
        val route = entry.toRoute<PtutRoute.RecordPayment>()
        val payment = koinViewModel<RecordPaymentViewModel> { parametersOf(route.groupId, route.fromMemberId, route.toMemberId, route.amount.orEmpty()) }
        val state by payment.uiState.collectAsStateWithLifecycle()
        val saved by payment.isSaved.collectAsStateWithLifecycle()
        val who = koinViewModel<WhoPaysWhomViewModel> { parametersOf(route.groupId) }
        val ask = who.askActions()
        // Mapped only while there is an ask to show it in.
        val debts = if (ask == null) WhoPaysWhomUiState.Loading else who.uiState.collectAsStateWithLifecycle().value
        val close: () -> Unit = { nav.popFrom(entry) }
        LaunchedEffect(saved) { if (saved) close() }
        RecordPaymentView(
            uiState = state,
            onClose = close,
            onAmount = payment::setAmount,
            onMethod = payment::setMethod,
            onTime = payment::setTime,
            onRecord = payment::record,
            onAsked = payment::asked,
            ask = ask,
            askCard = (debts as? WhoPaysWhomUiState.Loaded)?.cards?.firstOrNull { it.fromId == route.fromMemberId && it.toId == route.toMemberId },
        )
    }

    composable<PtutRoute.WhoPaysWheel> { entry ->
        val groupId = entry.toRoute<PtutRoute.WhoPaysWheel>().groupId
        val wheel = koinViewModel<WhoPaysWheelViewModel> { parametersOf(groupId) }
        val state by wheel.uiState.collectAsStateWithLifecycle()
        WhoPaysWheelView(
            uiState = state,
            onSpin = wheel::spin,
            onFair = wheel::setFair,
            onAdd = { payer -> nav.navigate(PtutRoute.AddSharedExpense(groupId, payerMemberId = payer)) { launchSingleTop = true } },
            onBack = { nav.popFrom(entry) },
            tip = playTip(PlayTip.Wheel, TipPointer.Up),
        )
    }

    composable<PtutRoute.GroupAwards> { entry ->
        val groupId = entry.toRoute<PtutRoute.GroupAwards>().groupId
        val awards = koinViewModel<GroupAwardsViewModel> { parametersOf(groupId) }
        val state by awards.uiState.collectAsStateWithLifecycle()
        GroupAwardsView(uiState = state, onBack = { nav.popFrom(entry) })
    }

    composable<PtutRoute.TripRecap> { entry ->
        val groupId = entry.toRoute<PtutRoute.TripRecap>().groupId
        val recap = koinViewModel<TripRecapViewModel> { parametersOf(groupId) }
        val state by recap.uiState.collectAsStateWithLifecycle()
        TripRecapView(
            uiState = state,
            onStartJar = { name, target -> nav.navigate(PtutRoute.GoalJar(name = name, target = target)) { launchSingleTop = true } },
            onBack = { nav.popFrom(entry) },
        )
    }

    composable<PtutRoute.SharedActivity> { entry ->
        // Koin's parameters do not carry a null, so every group's timeline travels as "".
        val activity = koinViewModel<SharedActivityViewModel> { parametersOf("") }
        val state by activity.uiState.collectAsStateWithLifecycle()
        SharedActivityView(uiState = state, onBack = { nav.popFrom(entry) }, onFilter = activity::show)
    }
}

/** Null while the Pay me card is switched off, so the screens offer no ask. */
@Composable
private fun WhoPaysWhomViewModel.askActions(): PayAskActions? {
    if (!koinInject<ReleaseSwitches>().payMe) return null
    val open by asking.collectAsStateWithLifecycle()
    return PayAskActions(asking = open, onAsk = ::ask, onPromptPay = ::setPromptPay, onSent = ::askSent, onClose = ::closeAsk)
}

private fun PtutRoute.AddSharedExpense.prefill() = ExpensePrefill(
    amount = amount,
    description = description,
    payerMemberId = payerMemberId,
    currency = currency,
    occurredAtEpochMillis = occurredAt?.toLongOrNull(),
    categoryId = categoryId,
    subCategoryId = subCategoryId,
    note = note,
    rate = rate,
)

/** The same bill, still in its group, with what the form holds now. */
private fun PtutRoute.AddSharedExpense.with(typed: ExpensePrefill) = PtutRoute.AddSharedExpense(
    groupId = groupId,
    transactionId = transactionId,
    amount = typed.amount,
    description = typed.description,
    currency = typed.currency,
    occurredAt = typed.occurredAtEpochMillis?.toString(),
    categoryId = typed.categoryId,
    subCategoryId = typed.subCategoryId,
    note = typed.note,
    rate = typed.rate,
)
