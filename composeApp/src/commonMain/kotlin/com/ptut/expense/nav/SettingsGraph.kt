package com.ptut.expense.nav

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.ptut.expense.categories.CategoriesView
import com.ptut.expense.categories.CategoriesViewModel
import com.ptut.expense.categories.EditCategoryView
import com.ptut.expense.categories.EditCategoryViewModel
import com.ptut.expense.debug.DebugSlipPanel
import com.ptut.expense.debug.DebugSlipViewModel
import com.ptut.expense.design.Spacing
import com.ptut.expense.di.AppBuild
import com.ptut.expense.domain.settings.AppSettings
import com.ptut.expense.folders.PhotoFoldersView
import com.ptut.expense.folders.PhotoFoldersViewModel
import com.ptut.expense.locale.LocalCopy
import com.ptut.expense.locale.appLockCopy
import com.ptut.expense.platform.lock.AppLock
import com.ptut.expense.platform.lock.DeviceAuth
import com.ptut.expense.platform.lock.passes
import com.ptut.expense.platform.notify.rememberNotificationAsk
import com.ptut.expense.platform.share.rememberShareSheet
import com.ptut.expense.recovery.OldLedgersScreen
import com.ptut.expense.settings.AssistantModelView
import com.ptut.expense.settings.AssistantModelViewModel
import com.ptut.expense.settings.BackgroundImportView
import com.ptut.expense.settings.BackgroundImportViewModel
import com.ptut.expense.settings.ExportDataView
import com.ptut.expense.settings.FEEDBACK_ADDRESS
import com.ptut.expense.settings.HomeCurrencyView
import com.ptut.expense.settings.HomeCurrencyViewModel
import com.ptut.expense.settings.ImportDataView
import com.ptut.expense.settings.KeepFailedSlipsView
import com.ptut.expense.settings.KeepFailedSlipsViewModel
import com.ptut.expense.settings.LanguageView
import com.ptut.expense.settings.LanguageViewModel
import com.ptut.expense.settings.LedgerBackupViewModel
import com.ptut.expense.settings.LicencesView
import com.ptut.expense.settings.LicencesViewModel
import com.ptut.expense.settings.NoVoiceShortcuts
import com.ptut.expense.settings.SettingsAction
import com.ptut.expense.settings.SettingsCard
import com.ptut.expense.settings.SettingsRowUiModel
import com.ptut.expense.settings.SettingsTopicView
import com.ptut.expense.settings.SettingsView
import com.ptut.expense.settings.SettingsViewModel
import com.ptut.expense.settings.SlipOwnerDialog
import com.ptut.expense.settings.TimezoneView
import com.ptut.expense.settings.TimezoneViewModel
import com.ptut.expense.settings.VoiceShortcuts
import com.ptut.expense.settings.destination
import com.ptut.expense.settings.feedbackForm
import com.ptut.expense.settings.feedbackMail
import com.ptut.expense.settings.focusedRow
import com.ptut.expense.settings.openTopic
import com.ptut.expense.settings.storeAppPage
import com.ptut.expense.settings.storeWebPage
import com.ptut.expense.settings.topicRoute
import com.ptut.expense.shared.AccountCard
import com.ptut.expense.shared.AccountUiState
import com.ptut.expense.shared.AccountViewModel
import com.ptut.expense.shared.SignInSheet
import com.ptut.expense.ui.ToastMessage
import com.ptut.expense.ui.ToastMessages
import com.ptut.expense.ui.ToastTone
import com.ptut.expense.ui.sky.SkyBottomSheet
import com.ptut.expense.ui.sky.SkyClockTimeDialog
import kotlinx.coroutines.launch
import org.koin.compose.getKoin
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** Settings and every screen a Settings row opens. */
internal fun NavGraphBuilder.settingsRoutes(nav: NavHostController) {
    composable<PtutRoute.Settings> { entry ->
        SettingsHost(nav, entry, focus = entry.toRoute<PtutRoute.Settings>().focusedRow())
    }

    composable<PtutRoute.SettingsTopic> { entry ->
        val route = entry.toRoute<PtutRoute.SettingsTopic>()
        SettingsHost(nav, entry, focus = route.focusedRow(), topic = route.openTopic())
    }

    composable<PtutRoute.SettingsAdvanced> { entry ->
        SettingsHost(nav, entry, focus = entry.toRoute<PtutRoute.SettingsAdvanced>().focusedRow(), topic = SettingsAction.Advanced)
    }

    composable<PtutRoute.BackgroundImport> { entry ->
        val background = koinViewModel<BackgroundImportViewModel>()
        val state by background.uiState.collectAsStateWithLifecycle()
        BackgroundImportView(
            uiState = state,
            onBack = { nav.popFrom(entry) },
            onSetRunning = background::setRunning,
            onCheckNow = background::checkNow,
        )
    }

    composable<PtutRoute.KeepFailedSlips> { entry ->
        val keep = koinViewModel<KeepFailedSlipsViewModel>()
        val state by keep.uiState.collectAsStateWithLifecycle()
        KeepFailedSlipsView(
            uiState = state,
            onBack = { nav.popFrom(entry) },
            onChoose = keep::choose,
        )
    }

    // One class for both ends of FR-22. Each screen resolves its own instance,
    // which is fine — they are separate destinations, so only one is ever on top.
    composable<PtutRoute.ExportData> { entry ->
        val backup = koinViewModel<LedgerBackupViewModel>()
        val state by backup.uiState.collectAsStateWithLifecycle()
        ExportDataView(
            uiState = state,
            onBack = { nav.popFrom(entry) },
            onExport = backup::export,
            // #112: a restore is two taps from Settings, Backup then Import a backup.
            onImport = { nav.navigate(PtutRoute.ImportData) { launchSingleTop = true } },
        )
    }

    composable<PtutRoute.ImportData> { entry ->
        val backup = koinViewModel<LedgerBackupViewModel>()
        val state by backup.uiState.collectAsStateWithLifecycle()
        ImportDataView(
            uiState = state,
            onBack = { nav.popFrom(entry) },
            onChooseFile = backup::chooseFile,
            onUnlock = backup::unlock,
            onImport = backup::restore,
            onCancel = backup::cancelRestore,
        )
    }

    composable<PtutRoute.OldLedgers> { entry -> OldLedgersScreen(onBack = { nav.popFrom(entry) }) }

    composable<PtutRoute.Language> { entry ->
        val language = koinViewModel<LanguageViewModel>()
        val state by language.uiState.collectAsStateWithLifecycle()
        LanguageView(
            uiState = state,
            onBack = { nav.popFrom(entry) },
            onChoose = language::choose,
        )
    }

    composable<PtutRoute.HomeCurrency> { entry ->
        val homeCurrency = koinViewModel<HomeCurrencyViewModel>()
        val state by homeCurrency.uiState.collectAsStateWithLifecycle()
        HomeCurrencyView(
            uiState = state,
            onBack = { nav.popFrom(entry) },
            onChoose = homeCurrency::choose,
            onRate = homeCurrency::typeRate,
            onConfirmConvert = homeCurrency::confirmConvert,
            onCancelConvert = homeCurrency::cancelConvert,
            onExport = { nav.navigate(PtutRoute.ExportData) { launchSingleTop = true } },
        )
    }

    composable<PtutRoute.Timezone> { entry ->
        TimezoneView(
            uiState = koinViewModel<TimezoneViewModel>().uiState,
            onBack = { nav.popFrom(entry) },
        )
    }

    composable<PtutRoute.AssistantModel> { entry ->
        val assistant = koinViewModel<AssistantModelViewModel>()
        val state by assistant.uiState.collectAsStateWithLifecycle()
        AssistantModelView(
            uiState = state,
            onAct = assistant::act,
            onBack = { nav.popFrom(entry) },
        )
    }

    composable<PtutRoute.Licences> { entry ->
        val licences = koinViewModel<LicencesViewModel>()
        val state by licences.uiState.collectAsStateWithLifecycle()
        LicencesView(
            uiState = state,
            onToggle = licences::toggle,
            onBack = { nav.popFrom(entry) },
        )
    }

    composable<PtutRoute.Categories> { entry ->
        val categories = koinViewModel<CategoriesViewModel>()
        val state by categories.uiState.collectAsStateWithLifecycle()
        val created by categories.justCreated.collectAsStateWithLifecycle()

        // A new category is opened for editing at once: naming it is the first thing
        // screen 12a is for, so asking in a dialog first would ask twice.
        LaunchedEffect(created) {
            created?.let {
                categories.openedCreated()
                nav.navigate(PtutRoute.EditCategory(it, isNew = true))
            }
        }

        CategoriesView(
            uiState = state,
            onBack = { nav.popFrom(entry) },
            onOpen = { nav.navigate(PtutRoute.EditCategory(it)) { launchSingleTop = true } },
            onNew = { categories.newCategory() },
            onMove = { id, by -> categories.move(id, by) },
        )
    }

    composable<PtutRoute.EditCategory> { entry ->
        val route = entry.toRoute<PtutRoute.EditCategory>()
        val edit = koinViewModel<EditCategoryViewModel> { parametersOf(route.categoryId, route.isNew) }
        val state by edit.uiState.collectAsStateWithLifecycle()
        val deleted by edit.isDeleted.collectAsStateWithLifecycle()

        // The category is gone before the screen is, so leaving cannot cancel the
        // delete — the order the record screen already uses.
        LaunchedEffect(deleted) { if (deleted) nav.popBackStack() }

        val saved by edit.isSaved.collectAsStateWithLifecycle()
        LaunchedEffect(saved) { if (saved && route.backAfterSave) nav.popFrom(entry) }

        EditCategoryView(
            uiState = state,
            onBack = { nav.popFrom(entry) },
            onRename = edit::rename,
            onIcon = edit::chooseIcon,
            onDirection = edit::chooseDirection,
            onColor = edit::chooseColor,
            onSave = { edit.save() },
            onAddSubCategory = { edit.addSubCategory(it) },
            onRenameSubCategory = { id, name -> edit.renameSubCategory(id, name) },
            onRemoveSubCategory = { edit.removeSubCategory(it) },
            onDelete = { edit.delete(it) },
            onTarget = edit::typeTarget,
        )
    }

    composable<PtutRoute.PhotoFolders> { entry ->
        val folders = koinViewModel<PhotoFoldersViewModel>()
        val state by folders.uiState.collectAsStateWithLifecycle()

        PhotoFoldersView(
            uiState = state,
            onBack = { nav.popFrom(entry) },
            onToggle = folders::onToggle,
            onSave = { folders.save() },
            onChooseAnother = { folders.chooseMore() },
        )
        // Access granted in the system settings shows on return, not after a restart (#217).
        LifecycleResumeEffect(folders) {
            folders.refresh()
            onPauseOrDispose { }
        }
    }
}

/** Settings, or one [topic]'s page (#101): one set of row taps and switches for all of them. */
@Composable
private fun SettingsHost(nav: NavHostController, entry: NavBackStackEntry, focus: SettingsAction?, topic: SettingsAction? = null) {
    val settings = koinViewModel<SettingsViewModel>()
    val state by settings.uiState.collectAsStateWithLifecycle()
    // The switch in the background import row is that screen's own lever (#168).
    val background = koinViewModel<BackgroundImportViewModel>()
    val uriHandler = LocalUriHandler.current
    val build = koinInject<AppBuild>()
    val toasts = koinInject<ToastMessages>()
    val scope = rememberCoroutineScope()
    val noEmailApp = LocalCopy.current.settings.noEmailApp(FEEDBACK_ADDRESS)
    val shareAppText = LocalCopy.current.settings.shareAppText
    val tileIsThere = LocalCopy.current.settings.tileIsThere
    val koin = getKoin()
    val shortcuts = remember(koin) { koin.getOrNull<VoiceShortcuts>() ?: NoVoiceShortcuts }
    val shareSheet = rememberShareSheet()
    val ask = rememberNotificationAsk()
    val refused = LocalCopy.current.settings.notificationsRefused
    val deviceAuth = koinInject<DeviceAuth>()
    val appLock = koinInject<AppLock>()
    val unlockReason = LocalCopy.current.settings.unlockReason
    // #26: the one row that opens a dialog, not a screen.
    var editingOwner by rememberSaveable { mutableStateOf(false) }
    // The two rows that open a sheet over Settings: the account, and the small help list.
    var accountSheet by rememberSaveable { mutableStateOf(AccountSheet.None) }
    var helpOpen by rememberSaveable { mutableStateOf(false) }
    var pickingEveningTime by rememberSaveable { mutableStateOf(false) }
    val account = koinViewModel<AccountViewModel>()
    val accountState by account.uiState.collectAsStateWithLifecycle()
    // Picked once at the tap, so signing out inside the card closes it instead of swapping in the sign-in sheet.
    val openAccount = { accountSheet = if (accountState is AccountUiState.SignedIn) AccountSheet.Account else AccountSheet.SignIn }
    LaunchedEffect(accountState) {
        if (accountSheet == AccountSheet.Account && accountState !is AccountUiState.SignedIn) accountSheet = AccountSheet.None
    }
    // Read again on return, since the phone's own settings can change it.
    LifecycleResumeEffect(ask) {
        scope.launch { settings.setNoticesAllowed(ask.allowed()) }
        onPauseOrDispose { }
    }
    // D15: turning a notice on asks for notifications first, as the play reminder does.
    val setNotice: (Boolean, (Boolean) -> Unit) -> Unit = { on, save ->
        scope.launch {
            val allowed = !on || ask.request()
            if (on) settings.setNoticesAllowed(allowed)
            if (allowed) save(on) else toasts.show(ToastMessage(refused, ToastTone.Error))
        }
    }
    if (editingOwner) {
        SlipOwnerDialog(
            current = koinInject<AppSettings>().choices.value.slipOwner.name,
            onSave = {
                settings.setSlipOwner(it)
                editingOwner = false
            },
            onDismiss = { editingOwner = false },
        )
    }
    // Every row but a few is a destination, so the screen navigates and the state holder holds no
    // action — an operation started here would report its result over whichever screen the reader
    // had moved on to.
    val onAction: (SettingsAction) -> Unit = { action ->
        when (action) {
            // The form in the browser, else the phone's own mail app. Android throws when it has neither.
            SettingsAction.Feedback -> runCatching { uriHandler.openUri(feedbackForm(build)) }
                .recoverCatching { uriHandler.openUri(feedbackMail(build)) }
                .onFailure { scope.launch { toasts.show(ToastMessage(noEmailApp, ToastTone.Error)) } }

            // The store app, else the same page in the browser.
            SettingsAction.RateApp -> build.storeId?.let { id ->
                runCatching { uriHandler.openUri(storeAppPage(id)) }
                    .recoverCatching { uriHandler.openUri(storeWebPage(id)) }
            }

            SettingsAction.ShareApp -> build.storeId?.let { id -> shareSheet.shareText(shareAppText(storeWebPage(id))) }

            SettingsAction.AddWidget -> shortcuts.addWidget()

            SettingsAction.AddTile -> shortcuts.addTile { scope.launch { toasts.show(ToastMessage(tileIsThere)) } }

            SettingsAction.SlipOwner -> editingOwner = true

            SettingsAction.NoteTone -> settings.switchNoteTone()

            // #101: the fix the reader was sent for travels on, so its row is marked there too.
            SettingsAction.Slips, SettingsAction.Notifications, SettingsAction.Money,
            SettingsAction.Goals, SettingsAction.Safety, SettingsAction.Advanced,
            -> nav.navigate(action.topicRoute(focus)) { launchSingleTop = true }

            SettingsAction.GoalJar -> nav.navigate(PtutRoute.GoalJar(goalId = state.goalId)) { launchSingleTop = true }

            SettingsAction.SharedAccount -> openAccount()

            SettingsAction.Help -> helpOpen = true

            SettingsAction.EveningTime -> pickingEveningTime = true

            else -> action.destination()?.let { nav.navigate(it) { launchSingleTop = true } }
        }
    }
    if (pickingEveningTime) {
        SkyClockTimeDialog(
            minutes = state.eveningMinutes,
            onPick = { settings.setEveningTime(it) },
            onDismiss = { pickingEveningTime = false },
        )
    }
    if (helpOpen) {
        SkyBottomSheet(onDismissRequest = { helpOpen = false }) { sheet ->
            SettingsCard(
                rows = state.help,
                onAction = { action ->
                    sheet.close {
                        helpOpen = false
                        onAction(action)
                    }
                },
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.sm),
            )
        }
    }
    when (accountSheet) {
        AccountSheet.None -> Unit

        // Signed in: the card with sign out and delete. Signed out: straight to the sign-in sheet.
        AccountSheet.Account -> SkyBottomSheet(onDismissRequest = { accountSheet = AccountSheet.None }) {
            AccountCard(Modifier.padding(vertical = Spacing.sm))
        }

        AccountSheet.SignIn -> SignInSheet(
            reason = LocalCopy.current.shared.account.signInReason,
            onSignedIn = {
                accountSheet = AccountSheet.None
                account.syncNow()
            },
            onDismiss = { accountSheet = AccountSheet.None },
        )
    }
    val onSwitch: (SettingsAction, Boolean) -> Unit = { action, on ->
        when (action) {
            SettingsAction.MoodByTimeOfDay -> settings.setMoodByTimeOfDay(on)

            SettingsAction.WeeklyCheckIn -> settings.setWeeklyCheckIn(on)

            SettingsAction.SlipNotices -> setNotice(on, settings::setSlipNotices)

            SettingsAction.EveningSummary -> setNotice(on, settings::setEveningSummary)

            SettingsAction.ShareUsage -> settings.setShareUsage(on)

            SettingsAction.Transparency -> settings.setTransparency(on)

            SettingsAction.AppLock -> settings.setAppLock(
                on = on,
                authenticate = { if (on) deviceAuth.authenticate(unlockReason) else deviceAuth.passes(appLockCopy().turnOffReason) },
                onTurnedOn = appLock::unlock,
            )

            SettingsAction.BackgroundImport -> background.setRunning(on)

            // Rows with no switch.
            SettingsAction.SlipSource, SettingsAction.KeepFailedSlips, SettingsAction.SlipOwner,
            SettingsAction.Activity, SettingsAction.Categories, SettingsAction.ShopRules, SettingsAction.NoteTone,
            SettingsAction.EveningTime, SettingsAction.Language, SettingsAction.ExportLedger, SettingsAction.ImportLedger,
            SettingsAction.OldLedger, SettingsAction.Timezone, SettingsAction.HomeCurrency,
            SettingsAction.Assistant, SettingsAction.AddWidget, SettingsAction.AddTile, SettingsAction.Feedback, SettingsAction.RateApp,
            SettingsAction.ShareApp, SettingsAction.Licences,
            SettingsAction.Play, SettingsAction.GoalJar,
            SettingsAction.Slips, SettingsAction.Notifications, SettingsAction.Money,
            SettingsAction.Goals, SettingsAction.Safety, SettingsAction.Advanced,
            SettingsAction.SharedAccount, SettingsAction.Help,
            -> Unit
        }
    }
    if (topic != null) {
        SettingsTopicView(topic = topic, uiState = state, onAction = onAction, onBack = { nav.popFrom(entry) }, focusRow = focus, onSwitch = onSwitch)
        return
    }
    val accountRow = accountRow(accountState)
    SettingsView(
        uiState = remember(state, accountRow) { state.withAccount(accountRow) },
        onAction = onAction,
        focusRow = focus,
        onSwitch = onSwitch,
        footer = {
            Column {
                // Absent from a release build rather than hidden in one: the graph binds nothing
                // this needs unless the entry point said debug.
                if (koinInject<AppBuild>().debug) {
                    val debug = koinViewModel<DebugSlipViewModel>()
                    val summary by debug.summary.collectAsStateWithLifecycle()
                    DebugSlipPanel(
                        summary = summary,
                        onInjectReadable = debug::injectReadable,
                        onInjectSameMerchant = debug::injectSameMerchant,
                        onInjectUnreadable = debug::injectUnreadable,
                        modifier = Modifier.padding(Spacing.sm),
                    )
                }
            }
        },
    )
}

/** #187: the account as one Settings row; null when the build names no Firebase project. */
@Composable
private fun accountRow(state: AccountUiState): SettingsRowUiModel? {
    val words = LocalCopy.current.shared.account
    val value = when (state) {
        AccountUiState.Hidden -> return null
        is AccountUiState.SignedIn -> state.line
        AccountUiState.SignedOut -> words.signedOut
    }
    return SettingsRowUiModel(id = SettingsAction.SharedAccount, name = words.title, value = value, icon = "group")
}

/** Which account sheet the Account row opened, fixed at the tap. */
private enum class AccountSheet { None, Account, SignIn }
