package com.ptut.expense

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.ptut.expense.add.AddViewModel
import com.ptut.expense.add.TypedBill
import com.ptut.expense.agent.AgentInbox
import com.ptut.expense.agent.ProposedAction
import com.ptut.expense.design.LocalMoneyCrew
import com.ptut.expense.design.PtutTheme
import com.ptut.expense.design.SkySizes
import com.ptut.expense.design.Spacing
import com.ptut.expense.design.ptutCrewOn
import com.ptut.expense.design.systemAllowsFrost
import com.ptut.expense.di.ReleaseSwitches
import com.ptut.expense.domain.Home
import com.ptut.expense.domain.formatParts
import com.ptut.expense.domain.play.ObservePlayOnUseCase
import com.ptut.expense.domain.settings.AppSettings
import com.ptut.expense.domain.settings.ReviewAsks
import com.ptut.expense.domain.shared.Currencies
import com.ptut.expense.domain.shared.formatMinorCompact
import com.ptut.expense.domain.slip.SlipPictures
import com.ptut.expense.domain.usage.UsageEvent
import com.ptut.expense.domain.usage.UsageKey
import com.ptut.expense.domain.usage.UsageLog
import com.ptut.expense.domain.usage.UsageScreen
import com.ptut.expense.home.TodayLink
import com.ptut.expense.home.TodayLinks
import com.ptut.expense.importer.UnreadSlip
import com.ptut.expense.importer.UnreadSlips
import com.ptut.expense.locale.AppText
import com.ptut.expense.locale.LocalCopy
import com.ptut.expense.locale.appLockCopy
import com.ptut.expense.nav.BarDestination
import com.ptut.expense.nav.PtutNavHost
import com.ptut.expense.nav.PtutRoute
import com.ptut.expense.nav.PtutShell
import com.ptut.expense.nav.editTransaction
import com.ptut.expense.nav.isSameAs
import com.ptut.expense.nav.openProposed
import com.ptut.expense.nav.pillSlot
import com.ptut.expense.nav.playRoutes
import com.ptut.expense.nav.pushSingle
import com.ptut.expense.nav.recordRoutes
import com.ptut.expense.nav.selectTab
import com.ptut.expense.nav.settingsRoutes
import com.ptut.expense.nav.sharedRoutes
import com.ptut.expense.nav.switchTab
import com.ptut.expense.nav.toBill
import com.ptut.expense.nav.todayRoutes
import com.ptut.expense.nav.usageScreen
import com.ptut.expense.nav.waitsFor
import com.ptut.expense.notify.SummaryOnResume
import com.ptut.expense.onboarding.LockOfferView
import com.ptut.expense.onboarding.LockOfferViewModel
import com.ptut.expense.onboarding.Onboarding
import com.ptut.expense.onboarding.OnboardingView
import com.ptut.expense.onboarding.OnboardingViewModel
import com.ptut.expense.platform.lock.AppLock
import com.ptut.expense.platform.lock.DeviceAuth
import com.ptut.expense.platform.review.rememberReviewAsk
import com.ptut.expense.recovery.RestoreAfterRecovery
import com.ptut.expense.review.UnreadSlipSheet
import com.ptut.expense.shared.SignedOutElsewhereSheet
import com.ptut.expense.sync.InviteLinks
import com.ptut.expense.sync.SharedSync
import com.ptut.expense.sync.push.GroupLinks
import com.ptut.expense.ui.Celebration
import com.ptut.expense.ui.HapticEvent
import com.ptut.expense.ui.Haptics
import com.ptut.expense.ui.JarFullMoment
import com.ptut.expense.ui.JarFullWords
import com.ptut.expense.ui.LocalSlipPictures
import com.ptut.expense.ui.ToastHost
import com.ptut.expense.ui.ToastMessage
import com.ptut.expense.ui.ToastMessages
import com.ptut.expense.ui.ToastTone
import com.ptut.expense.ui.sky.CategoryManage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.koin.compose.getKoin
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import kotlin.time.Clock
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * What the app opens on, and the one branch above the navigation graph.
 *
 * First run is not a route. #8 hangs the navigation bar and the add action on the `Scaffold`
 * inside [PtutShell], so every destination in the graph draws both — and a screen that replaces
 * sign-in cannot offer four tabs and a Today total to somebody who has not agreed to anything yet.
 * So the choice is made here, above the shell, and the graph below it never learns of it.
 */
@Composable
fun PtutApp() {
    PtutTheme {
        val onboarding = koinInject<Onboarding>()
        val firstRunAnswered by onboarding.isFinished.collectAsStateWithLifecycle()
        val offersLock by onboarding.offersLock.collectAsStateWithLifecycle()

        // The money crew is play: one switch, read here, hides it on every screen.
        val playOn = koinInject<ObservePlayOnUseCase>()
        val crewOn by remember(playOn) { playOn.crew() }.collectAsStateWithLifecycle(initialValue = false)

        CompositionLocalProvider(LocalSlipPictures provides koinInject<SlipPictures>(), LocalMoneyCrew provides crewOn) {
            when {
                !firstRunAnswered -> FirstRun()
                offersLock -> LockOffer()
                else -> AppLockGate { LedgerShell() }
            }
        }
    }
}

@Composable
private fun FirstRun() {
    val viewModel = koinViewModel<OnboardingViewModel>()
    val restoring by viewModel.isRestoring.collectAsStateWithLifecycle()
    val problem by viewModel.restoreProblem.collectAsStateWithLifecycle()
    val preview by viewModel.restorePreview.collectAsStateWithLifecycle()
    val needsPassword by viewModel.needsPassword.collectAsStateWithLifecycle()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // Access granted in the phone's settings shows when the reader comes back.
    LifecycleResumeEffect(Unit) {
        viewModel.refreshAccess()
        onPauseOrDispose { }
    }
    OnboardingView(
        state = state,
        onAllowPhotoAccess = viewModel::requestPhotoAccess,
        onChooseFolder = viewModel::chooseFolder,
        onSkip = viewModel::skip,
        onFinish = viewModel::finish,
        onByHand = viewModel::byHand,
        onOpenSettings = viewModel::openPhoneSettings.takeIf { viewModel.canOpenSettings },
        onRestore = viewModel::restore,
        restoring = restoring,
        restoreProblem = problem,
        restorePreview = preview,
        onConfirmRestore = viewModel::confirmRestore,
        needsPassword = needsPassword,
        onUnlockRestore = viewModel::unlockRestore,
        onCancelRestore = viewModel::cancelRestore,
        onBack = viewModel::back,
        onChooseGoal = viewModel::chooseGoal,
        onGoalAmount = viewModel::setGoalAmount,
        onGoalName = viewModel::setGoalName,
        onStartJar = viewModel::startJar,
    )
}

/** App lock, offered once between first run and the ledger. */
@Composable
private fun LockOffer() {
    val viewModel = koinViewModel<LockOfferViewModel>()
    val auth = koinInject<DeviceAuth>()
    val lock = koinInject<AppLock>()
    LockOfferView(
        onTurnOn = { viewModel.turnOn(authenticate = { auth.authenticate(appLockCopy().offerTurnOn) }, onTurnedOn = lock::unlock) },
        onNotNow = viewModel::notNow,
    )
}

/** Takes what waits in an inbox once [ready] for it, consumes it, then hands it to [onTake]. */
@Composable
private fun <T : Any> TakeFromInbox(
    pending: StateFlow<T?>,
    ready: Boolean,
    consume: (T) -> Unit,
    onTake: (T) -> Unit,
) {
    val offered by pending.collectAsStateWithLifecycle()
    TakeOnce(offered, ready, consume, onTake)
}

@Composable
private fun <T : Any> TakeOnce(waiting: T?, ready: Boolean, consume: (T) -> Unit, onTake: (T) -> Unit) {
    LaunchedEffect(waiting, ready) {
        val value = waiting ?: return@LaunchedEffect
        if (!ready) return@LaunchedEffect
        consume(value)
        onTake(value)
    }
}

/**
 * The shell: chrome, an add sheet and a [PtutNavHost]. It owns neither the destinations nor the
 * chrome — those live in [PtutRoute] and [PtutShell] — so adding a screen means one route and one
 * `composable` block in its area's routes, such as [settingsRoutes].
 *
 * The transitions live in [PtutNavHost], which is where the two platforms are allowed to
 * disagree about how a screen arrives — see its own note for why iOS keeps the platform's.
 */
@Composable
private fun LedgerShell() {
    val navController = rememberNavController()

    // A new language or home (#41) rebuilt the shell from a Settings screen, so go back to Settings.
    LaunchedEffect(Unit) {
        if (AppText.reopenSettings || Home.reopenSettings) {
            AppText.settingsReopened()
            Home.settingsReopened()
            navController.switchTab(PtutRoute.Settings())
        }
    }

    val app = koinViewModel<AppViewModel>()
    val toast by app.toast.collectAsStateWithLifecycle()
    // A full jar gets the whole screen while the crew shows; it outlives its toast until closed.
    val crewOn = ptutCrewOn
    var celebrating by remember { mutableStateOf<ToastMessage?>(null) }
    LaunchedEffect(toast, crewOn) {
        toast?.takeIf { crewOn && it.celebration != null }?.let { celebrating = it }
    }
    (celebrating?.celebration as? Celebration.JarFull)?.let { won ->
        val copy = LocalCopy.current
        JarFullMoment(
            jar = won.jar,
            amount = won.target.formatParts(),
            words = JarFullWords(headline = copy.play.extras.jarFull, done = copy.common.done, startJar = copy.play.group.startJar),
            onDone = { celebrating = null },
            onStartJar = {
                celebrating = null
                navController.navigate(PtutRoute.GoalJar()) { launchSingleTop = true }
            },
        )
    }

    // #114: Confirm for a save, Reject for a delete. Compose plays them through the platform's
    // own haptics (View on Android, UINotificationFeedbackGenerator on iOS) and its system setting.
    val haptics = koinInject<Haptics>()
    val switches = koinInject<ReleaseSwitches>()
    val hapticFeedback = LocalHapticFeedback.current
    LaunchedEffect(haptics) {
        haptics.events.collect { event ->
            hapticFeedback.performHapticFeedback(
                when (event) {
                    HapticEvent.Saved -> HapticFeedbackType.Confirm
                    HapticEvent.Deleted -> HapticFeedbackType.Reject
                    HapticEvent.Milestone -> HapticFeedbackType.LongPress
                },
            )
        }
    }

    // The add flow is a sheet over whatever is on screen, not a place you can navigate
    // back to, so it stays local state rather than becoming a route.
    var addOpen by rememberSaveable { mutableStateOf(false) }
    // A bill on its way to a group, from Quick add, a purchase, a slip or Shared, until someone is picked.
    var splitDraft by rememberSaveable(stateSaver = SplitDraftSaver) { mutableStateOf<SplitDraft?>(null) }
    // Resolved here rather than inside the sheet: the write outlives the sheet that started
    // it, so closing on save cannot cancel the row half-written.
    val addViewModel = koinViewModel<AddViewModel>()

    // The design opens the sheet cleared every time, and this holder outlives it, so the
    // clearing is said out loud rather than left to whoever calls next.
    // The screen the sheet stepped aside from to visit Categories; back there, it opens again.
    var addAwayFrom by rememberSaveable { mutableStateOf<String?>(null) }
    // Not in every graph: the iOS UI tests build the app without a sync module.
    val koin = getKoin()
    val usage = remember(koin) { koin.getOrNull<UsageLog>() ?: UsageLog.None }
    val showAddSheet = {
        usage.log(UsageEvent.ScreenViewed, mapOf(UsageKey.Screen to UsageScreen.Add))
        addAwayFrom = null
        addOpen = true
    }
    val openAddSheet: () -> Unit = {
        addViewModel.reset()
        showAddSheet()
    }
    val addSheetInUse = { addOpen || addAwayFrom != null || splitDraft?.fromAdd == true }
    // The tile's sheet. A row half filled in stays as it is, also while its sheet has stepped aside.
    val openListeningSheet: () -> Unit = {
        if (!addSheetInUse() || !addViewModel.uiState.value.filled) {
            splitDraft = null
            addViewModel.sayExpense()
            showAddSheet()
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { addViewModel.leftTheScreen() }
    val onboarding = koinInject<Onboarding>()
    LaunchedEffect(Unit) { if (onboarding.takeFirstEntryDue()) openAddSheet() }
    LaunchedEffect(addViewModel) { addViewModel.addAnotherAsked.collect { openAddSheet() } }

    val currentEntry by navController.currentBackStackEntryAsState()
    val currentDestination = currentEntry?.destination
    // Research finding 8: an Undo stays until the reader moves to another screen.
    LaunchedEffect(currentEntry?.id) { app.screenChanged() }
    LaunchedEffect(currentDestination?.id) {
        currentDestination?.let { usage.log(UsageEvent.ScreenViewed, mapOf(UsageKey.Screen to it.usageScreen())) }
    }

    // More's sheet in Add goes on to Categories. What was typed stays in the view model, and the
    // sheet comes back with a category made there already picked. Going anywhere else lets it go.
    val leaveAddFor: (PtutRoute) -> Unit = { route ->
        addViewModel.leaveForCategories()
        addAwayFrom = currentEntry?.id
        addOpen = false
        navController.navigate(route) { launchSingleTop = true }
    }
    val manageCategories = remember(addViewModel, navController) {
        CategoryManage(
            onNew = { leaveAddFor(PtutRoute.EditCategory(newCategoryId(), isNew = true, backAfterSave = true)) },
            onEdit = { leaveAddFor(PtutRoute.Categories) },
        )
    }
    LaunchedEffect(currentEntry?.id) {
        val away = addAwayFrom ?: return@LaunchedEffect
        val here = currentEntry ?: return@LaunchedEffect
        when {
            here.id == away -> {
                addAwayFrom = null
                addViewModel.backFromCategories()
                addOpen = true
            }

            here.destination.hasRoute(PtutRoute.Categories::class) || here.destination.hasRoute(PtutRoute.EditCategory::class) -> Unit

            else -> addAwayFrom = null
        }
    }

    val graphReady = currentEntry != null
    // #190: an invite link can arrive before the graph exists, so it waits in InviteLinks.
    TakeFromInbox(InviteLinks.pendingCode, graphReady, { InviteLinks.consume() }) { code ->
        navController.navigate(PtutRoute.Join(code)) {
            // A Join already open holds its own code; a new link replaces it rather than reusing it.
            popUpTo<PtutRoute.Join> { inclusive = true }
            launchSingleTop = true
        }
    }

    val toasts = koinInject<ToastMessages>()
    val scope = rememberCoroutineScope()
    val noSuchCode = LocalCopy.current.shared.sync.noSuchCode
    TakeFromInbox(InviteLinks.pendingBroken, graphReady, { InviteLinks.consumeBroken() }) {
        scope.launch { toasts.show(ToastMessage(noSuchCode, tone = ToastTone.Error)) }
    }

    // "Restore from a backup" on the recovery screen opened an empty ledger first; Import follows.
    TakeFromInbox(RestoreAfterRecovery.pendingRestore, graphReady, { RestoreAfterRecovery.consume() }) {
        navController.navigate(PtutRoute.ImportData) { launchSingleTop = true }
    }

    // A tapped push opens its group; like an invite link it can arrive before the graph exists.
    TakeFromInbox(GroupLinks.pendingGroupId, graphReady, { GroupLinks.consume() }) { groupId ->
        navController.pushSingle(PtutRoute.SharedGroup(groupId))
    }

    // A Today toast's Change or See opens now, over whichever screen the toast showed on.
    TakeFromInbox(TodayLinks.pendingLink, graphReady, { TodayLinks.consume() }) { link ->
        when (link) {
            is TodayLink.Edit -> navController.editTransaction(link.transactionId)
            is TodayLink.Jar -> navController.pushSingle(PtutRoute.GoalJar(goalId = link.goalId))
            TodayLink.Review -> navController.pushSingle(PtutRoute.Review)
            TodayLink.Today -> navController.selectTab(BarDestination.Today)
        }
    }

    // #205: what Siri, a Shortcut, the Android icon or Quick add left, waiting the same way. A row
    // to add opens this sheet filled; anything else closes it and opens the screen that saves it.
    val openBill = splitDraft?.bill
        ?: currentEntry?.takeIf { it.destination.hasRoute<PtutRoute.AddSharedExpense>() }?.toRoute<PtutRoute.AddSharedExpense>()
    val openRecord: PtutRoute? = currentEntry?.run {
        when {
            destination.hasRoute<PtutRoute.EditTransaction>() -> toRoute<PtutRoute.EditTransaction>()
            destination.hasRoute<PtutRoute.TransactionDetail>() -> toRoute<PtutRoute.TransactionDetail>().takeIf { it.asksToDelete }
            else -> null
        }
    }

    // A shared slip that did not read offers to be typed in, but never over something half filled in.
    // It waits for the add sheet, which would cover a toast. On a form's screen a toast says where it is.
    var unreadSlip by rememberSaveable(stateSaver = UnreadSlipSaver) { mutableStateOf<UnreadSlip?>(null) }
    val slipCopy = LocalCopy.current.slips
    TakeFromInbox(UnreadSlips.pendingSlip, graphReady && !addSheetInUse() && splitDraft == null, { UnreadSlips.consume() }) { slip ->
        val checking = currentDestination?.hasRoute(PtutRoute.ConfirmSlip::class) == true
        if (openBill != null || openRecord != null || checking) {
            scope.launch { toasts.show(ToastMessage(slipCopy.shareLanded(slipCopy.shareWaiting))) }
        } else {
            unreadSlip = slip
        }
    }

    val asked by AgentInbox.pending.collectAsStateWithLifecycle()
    // One that waits holds back those behind it, so they open in the order they were said.
    val next = asked.firstOrNull()?.takeUnless { it.waitsFor(addSheetInUse(), openBill, openRecord) }
    TakeOnce(next, graphReady, AgentInbox::consume) { waiting ->
        if (!waiting.isWanted(Clock.System.now())) return@TakeOnce
        when (val action = waiting.action) {
            is ProposedAction.AddTransaction -> {
                addViewModel.prefill(action)
                addOpen = true
            }

            is ProposedAction.SayExpense -> if (action.isWanted(Clock.System.now())) openListeningSheet()

            is ProposedAction.AddGroupExpense -> {
                addOpen = false
                val bill = action.toBill()
                when {
                    openBill?.isSameAs(bill) == true -> Unit

                    // With no such group it asks who the bill is with, as Split a bill does, so what was said is kept.
                    action.groupId == null && (bill.amount != null || bill.description != null) ->
                        splitDraft = SplitDraft(bill, amount = action.amountShown(bill))

                    else -> navController.openProposed(action)
                }
            }

            else -> {
                addOpen = false
                navController.openProposed(action, offersRepeat = switches.v2)
            }
        }
    }

    // Not in every graph: the iOS UI tests build the app without a sync module.
    val sharedSync = remember(koin) { koin.getOrNull<SharedSync>() }
    SyncOnResume(sharedSync)
    PlayOnResume()
    SummaryOnResume()

    // #149: a good moment asked for a review; the dialog needs the screen, so it is raised here.
    val askForReview = rememberReviewAsk()
    val reviewDue by ReviewAsks.due.collectAsStateWithLifecycle()
    LaunchedEffect(reviewDue) {
        if (reviewDue) {
            ReviewAsks.consume()
            askForReview()
        }
    }

    // #123: the reader's Transparency switch, and whether this device can blur at all.
    val choices by koinInject<AppSettings>().choices.collectAsStateWithLifecycle()
    val frosted = choices.transparency && systemAllowsFrost()

    PtutShell(
        // Before the graph has drawn its first entry it is on its start destination, so the pill
        // shows from the first frame rather than sliding in.
        slot = if (currentEntry == null) BarDestination.Today else currentDestination.pillSlot(),
        onSelect = { navController.selectTab(it) },
        onAdd = openAddSheet,
        // Handed to the shell, which floats it above the pill.
        toast = {
            ToastHost(
                // The moment already says it, so its toast stays out of the way.
                message = toast.takeUnless { it === celebrating },
                onAction = app::runToastAction,
                // Check slip opens under the last slip's Undo, which must not sit on Confirm.
                modifier = Modifier.padding(horizontal = Spacing.sm)
                    .padding(bottom = if (currentDestination?.hasRoute(PtutRoute.ConfirmSlip::class) == true) SkySizes.button + Spacing.md * 2 else Spacing.none),
            )
        },
        frosted = frosted,
        // #107: with Play off the bar moves as it does under reduce motion.
        lively = choices.play.on,
    ) { padding ->
        PtutNavHost(
            navController = navController,
            startDestination = PtutRoute.Today,
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            todayRoutes(navController, openAddSheet)
            sharedRoutes(navController, onSplit = { splitDraft = it })
            settingsRoutes(navController)
            playRoutes(navController)
            recordRoutes(navController, onSplit = { splitDraft = it })
        }
    }

    AddSheetHost(
        addViewModel = addViewModel,
        open = addOpen,
        onClose = { addOpen = false },
        manage = manageCategories,
        onGroup = { group ->
            val typed = addViewModel.bill()
            addOpen = false
            navController.pushSingle(typed.route(group.id))
        },
        onSplit = {
            val typed = addViewModel.bill()
            addOpen = false
            splitDraft = SplitDraft(typed.route(groupId = ""), amount = typed.amountShown, fromAdd = true)
        },
    )

    splitDraft?.let { draft ->
        SplitWithHost(
            draft = draft,
            onOpen = { bill ->
                splitDraft = null
                // Picking the group it is already in changes nothing.
                if (bill.groupId != draft.bill.groupId) navController.pushSingle(bill)
            },
            onJoinCode = { code ->
                splitDraft = null
                navController.pushSingle(PtutRoute.Join(code))
            },
            onDismiss = {
                splitDraft = null
                // What was typed is still in its view model.
                if (draft.fromAdd) addOpen = true
            },
        )
    }

    unreadSlip?.let { slip ->
        UnreadSlipSheet(
            slip = slip,
            onTypeItIn = {
                unreadSlip = null
                navController.pushSingle(PtutRoute.ConfirmSlip(slip.slipId))
            },
            onLater = { unreadSlip = null },
        )
    }

    // One phone at a time: a newer sign-in on another phone signed this one out at the last sync.
    val signedOutElsewhere by remember(sharedSync) { sharedSync?.signedOutElsewhere ?: MutableStateFlow(false) }.collectAsStateWithLifecycle()
    if (signedOutElsewhere) {
        SignedOutElsewhereSheet(onDismiss = { sharedSync?.acknowledgeSignedOutElsewhere() })
    }
}

/** The sheet outlives a rotation, as [SplitDraftSaver]'s does. */
private val UnreadSlipSaver: Saver<UnreadSlip?, Any> = listSaver(
    save = { slip -> slip?.run { listOf(slipId, inThai) }.orEmpty() },
    restore = { (slipId, inThai) -> UnreadSlip(slipId as String, inThai as Boolean) },
)

/** "$50" or "฿300", for the "who with" sheet's title. */
private fun ProposedAction.AddGroupExpense.amountShown(bill: PtutRoute.AddSharedExpense): String? =
    amount?.let { formatMinorCompact(it.toMinorUnits(), Currencies.of(bill.currency ?: Home.money.code)) }

/** What Quick add holds, as Split a bill opens with it. */
private fun TypedBill.route(groupId: String) = PtutRoute.AddSharedExpense(
    groupId = groupId,
    amount = amount,
    description = description,
    currency = currency,
    occurredAt = occurredAtEpochMillis?.toString(),
    categoryId = categoryId,
    subCategoryId = subCategoryId,
    rate = rate,
)

/** The id a category made from a picker takes; nothing is stored under it until Save. */
@OptIn(ExperimentalUuidApi::class)
internal fun newCategoryId(): String = Uuid.random().toString()
