package com.ptut.expense.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ptut.expense.agent.ModelState
import com.ptut.expense.domain.Home
import com.ptut.expense.domain.SUBSCRIPTION_STOP_MILLIS
import com.ptut.expense.domain.categories.CategoryCounts
import com.ptut.expense.domain.categories.ObserveCategoryCountsUseCase
import com.ptut.expense.domain.dayLabel
import com.ptut.expense.domain.folders.ObserveWatchedFoldersUseCase
import com.ptut.expense.domain.folders.WatchedFolder
import com.ptut.expense.domain.folders.watched
import com.ptut.expense.domain.importFix
import com.ptut.expense.domain.ledger.ObserveLastImportUseCase
import com.ptut.expense.domain.play.Goal
import com.ptut.expense.domain.settings.AppChoices
import com.ptut.expense.domain.settings.DEFAULT_EVENING_MINUTES
import com.ptut.expense.domain.settings.DisableAppLockUseCase
import com.ptut.expense.domain.settings.EnableAppLockUseCase
import com.ptut.expense.domain.settings.ObserveAppChoicesUseCase
import com.ptut.expense.domain.settings.ObserveAssistantModelUseCase
import com.ptut.expense.domain.settings.SetEveningSummaryUseCase
import com.ptut.expense.domain.settings.SetMoodByTimeOfDayUseCase
import com.ptut.expense.domain.settings.SetShareUsageUseCase
import com.ptut.expense.domain.settings.SetSlipNoticesUseCase
import com.ptut.expense.domain.settings.SetSlipOwnerUseCase
import com.ptut.expense.domain.settings.SetTransparencyUseCase
import com.ptut.expense.domain.settings.SetWeeklyCheckInUseCase
import com.ptut.expense.domain.settings.SwitchNoteToneUseCase
import com.ptut.expense.domain.usage.UsageEvent
import com.ptut.expense.domain.usage.UsageFlag
import com.ptut.expense.domain.usage.UsageKey
import com.ptut.expense.domain.usage.UsageLog
import com.ptut.expense.domain.usage.UsageSetting
import com.ptut.expense.locale.AppText
import com.ptut.expense.locale.NoteTone
import com.ptut.expense.locale.SettingsCopy
import com.ptut.expense.locale.currencyCopy
import com.ptut.expense.locale.incomeSlipCopy
import com.ptut.expense.locale.noteCopy
import com.ptut.expense.ui.elapsedPhrase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

/** Which row. It is the row's identity as well as the destination it opens. */
enum class SettingsAction { GoalJar, Advanced, SlipSource, BackgroundImport, KeepFailedSlips, SlipOwner, Activity, Categories, ShopRules, MoodByTimeOfDay, WeeklyCheckIn, SlipNotices, EveningSummary, EveningTime, NoteTone, Transparency, AppLock, ShareUsage, Language, ExportLedger, ImportLedger, Timezone, HomeCurrency, Assistant, Feedback, RateApp, ShareApp, Licences, Play, SharedAccount, Help }

/** Where Send feedback writes to. The same address PRIVACY.md and SECURITY.md give. */
const val FEEDBACK_ADDRESS = "developer.ptut@gmail.com"

/**
 * [id] is the row's identity as well as its destination. It is a field of its own rather than the
 * row's name, because the stale-import notice points at a row and copy is not an address.
 *
 * There is no "this row opens nothing". `SettingsAction.destination` is exhaustive, so a row that
 * reaches this screen has somewhere to go — and a row that answers a tap with nothing reads as the
 * app having failed rather than as a fixed value.
 */
data class SettingsRowUiModel(
    val id: SettingsAction,
    val name: String,
    val value: String,
    val icon: String,
    /**
     * This row owns the fix a silent importer needs. Derived on every emission rather than carried
     * in from whatever sent the reader here, so a lever that has started working again stops being
     * marked without anyone having to navigate away from the screen.
     */
    val needsAttention: Boolean = false,
    /** Background import's switch where the platform has a schedule to switch (C-4), or null. */
    val switchedOn: Boolean? = null,
)

/**
 * #101: Settings keeps what people change in a normal week; Advanced sits in [Safe], and [Account]
 * holds the shared-groups account and the way to help. [Slips], [Ledger] and [Look] are the
 * Advanced screen's cards; [Help] is the small list behind the Help and feedback row.
 */
enum class SettingsGroup { Saving, You, Safe, Account, Slips, Ledger, Look, Help }

/** [title] sits above the card; null for the lone Advanced row. */
data class SettingsGroupUiModel(val group: SettingsGroup, val rows: List<SettingsRowUiModel>, val title: String? = null)

data class SettingsUiState(
    val groups: List<SettingsGroupUiModel>,
    /** The Advanced screen's cards, one tap behind [SettingsAction.Advanced]. */
    val advanced: List<SettingsGroupUiModel> = emptyList(),
    /** The rows behind Help and feedback: every help destination stays reachable, one tap further. */
    val help: List<SettingsRowUiModel> = emptyList(),
    /** The open goal the Goal jar row opens, or null to start one. */
    val goalId: String? = null,
    /** #142: the evening summary's time, for the time picker to open on. */
    val eveningMinutes: Int = DEFAULT_EVENING_MINUTES,
) {
    /** Every row on all three in screen order, for a reader that does not care which card holds it. */
    val rows: List<SettingsRowUiModel> get() = (groups + advanced).flatMap { it.rows } + help
}

/**
 * NFR-1, NFR-2, NFR-4, NFR-5. The levers that decide whether the ledger can be trusted.
 *
 * It holds no action of its own. Every row opens a screen that owns its own state, which is why
 * this took the archive and the file store out — an operation started here would report its
 * result over whichever screen the reader had moved to.
 *
 * Every value is read, not stored. The import line comes from the journal's own last successful
 * run rather than a `lastImportAt` scalar — F5's argument, and the same reason the freshness chip
 * on Today is derived: a stored copy drifts, and a drifted trust indicator is worse than none.
 */
class SettingsViewModel(
    observeLastImport: ObserveLastImportUseCase,
    observeChoices: ObserveAppChoicesUseCase,
    private val cadence: SlipImportCadence,
    private val saveMoodByTimeOfDay: SetMoodByTimeOfDayUseCase,
    private val saveTransparency: SetTransparencyUseCase,
    private val saveWeeklyCheckIn: SetWeeklyCheckInUseCase,
    /** #115: the Share usage counts switch; null where no settings write is bound. */
    private val saveShareUsage: SetShareUsageUseCase? = null,
    /** #141: the slip notification switch; null where no settings write is bound. */
    private val saveSlipNotices: SetSlipNoticesUseCase? = null,
    /** #142, #148: the evening summary switch and its time; null where no settings write is bound. */
    private val saveEveningSummary: SetEveningSummaryUseCase? = null,
    private val saveSlipOwner: SetSlipOwnerUseCase,
    private val enableAppLock: EnableAppLockUseCase,
    private val disableAppLock: DisableAppLockUseCase,
    private val switchNoteToneUseCase: SwitchNoteToneUseCase,
    /** The watched folders, named on the Photo folders row (#124, #168). None where nothing is bound. */
    observeFolders: ObserveWatchedFoldersUseCase = ObserveWatchedFoldersUseCase(),
    /** The reader's categories and sub-categories, counted on the Categories row (#168). */
    observeCategoryCounts: ObserveCategoryCountsUseCase = ObserveCategoryCountsUseCase(),
    /** #207: the model's state, for its row. */
    observeAssistant: ObserveAssistantModelUseCase = ObserveAssistantModelUseCase(),
    /** A debug build shows the assistant row before any build can offer the model. */
    private val showAssistant: Boolean = false,
    /** #25: the phone can ask for a fingerprint, face or PIN. Android 8 cannot, so it draws no row. */
    private val canLock: Boolean = false,
    /** #22: the weekly note's tone row, in debug builds until the note has been tried. */
    private val showNoteTone: Boolean = false,
    /** #41: the home currency row, in builds that offer other currencies. */
    private val showHomeCurrency: Boolean = false,
    /** #83: Settings › Play, while Remote Config's play switch is on. */
    private val showPlay: Boolean = false,
    /** The Rate and Share rows, in a build with a store page to send people to. */
    private val showStoreRows: Boolean = false,
    /** #116: the Goal jar row. The jar is v1, so it shows without the play row beside it. */
    private val showJar: Boolean = false,
    /** #115: the switch shows only in a build that sends counts. */
    private val showUsage: Boolean = false,
    /** #116: photo folders, background import, kept slips and the import log. */
    private val showV2: Boolean = false,
    /** #101: the goals behind the Goal jar row. None where play binds no book. */
    observeGoals: Flow<List<Goal>> = flowOf(emptyList()),
    /** The day of every row in the ledger, so the Backup row can say how many no file holds. */
    observeRowDays: Flow<List<LocalDate>> = flowOf(emptyList()),
    private val usage: UsageLog = UsageLog.None,
) : ViewModel() {

    private fun counted(setting: UsageSetting, on: Boolean) =
        usage.log(UsageEvent.SettingChanged, mapOf(UsageKey.Setting to setting), mapOf(UsageFlag.On to on))

    fun setMoodByTimeOfDay(on: Boolean) = saveMoodByTimeOfDay(on)

    fun setTransparency(on: Boolean) = saveTransparency(on)

    /**
     * #25: on only after the phone's own check passes, so a failed check cannot lock anyone out.
     * [onTurnedOn] runs once the lock is on, so the open session is not locked straight away.
     */
    fun setAppLock(on: Boolean, authenticate: suspend () -> Boolean, onTurnedOn: () -> Unit = {}) {
        if (!on) {
            disableAppLock()
            counted(UsageSetting.AppLock, on = false)
            return
        }
        viewModelScope.launch {
            if (enableAppLock(authenticate)) {
                counted(UsageSetting.AppLock, on = true)
                onTurnedOn()
            }
        }
    }

    fun setWeeklyCheckIn(on: Boolean) {
        saveWeeklyCheckIn(on)
        counted(UsageSetting.WeeklyCheckIn, on)
    }

    fun setSlipNotices(on: Boolean) {
        saveSlipNotices?.invoke(on) ?: return
        counted(UsageSetting.SlipNotices, on)
    }

    fun setEveningSummary(on: Boolean) {
        saveEveningSummary?.invoke(on) ?: return
        counted(UsageSetting.EveningSummary, on)
    }

    /** #142: minutes after midnight, home time. */
    fun setEveningTime(minutes: Int) {
        saveEveningSummary?.at(minutes)
    }

    fun setShareUsage(on: Boolean) {
        saveShareUsage?.invoke(on)
    }

    /** #22: Plain and Playful, one tap each way. */
    fun switchNoteTone() = switchNoteToneUseCase()

    /** #26: your name as slips print it; empty starts learning again. */
    fun setSlipOwner(name: String?) = saveSlipOwner(name)

    val uiState: StateFlow<SettingsUiState> = combine(
        observeLastImport(),
        observeChoices(),
        observeFolders(),
        observeCategoryCounts(),
        observeAssistant(),
        ::Inputs,
    ).combine(observeGoals) { inputs, goals -> inputs to goals.firstOrNull { it.archivedAtEpochMillis == null } }
        .combine(observeRowDays) { (inputs, goal), days -> state(inputs, goal, days) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(SUBSCRIPTION_STOP_MILLIS),
            initialValue = state(
                Inputs(since = null, choices = observeChoices().value, watched = emptyList(), counts = CategoryCounts(), model = ModelState.NotOffered),
                goal = null,
                rowDays = emptyList(),
            ),
        )

    private data class Inputs(val since: Long?, val choices: AppChoices, val watched: List<WatchedFolder>, val counts: CategoryCounts, val model: ModelState)

    private fun state(inputs: Inputs, goal: Goal?, rowDays: List<LocalDate>, text: SettingsCopy = AppText.copy.settings): SettingsUiState {
        val (since, choices, watched, counts, model) = inputs
        val advanced = listOf(
            SettingsGroupUiModel(SettingsGroup.Slips, slipRows(since, choices, watched, text), text.groupSlips),
            SettingsGroupUiModel(SettingsGroup.Ledger, ledgerRows(since, choices, counts, model, text), text.groupLedger),
            SettingsGroupUiModel(SettingsGroup.Look, lookRows(choices, text), text.groupLook),
        ).filter { it.rows.isNotEmpty() }
        val advancedRow = SettingsRowUiModel(
            id = SettingsAction.Advanced,
            name = text.advanced,
            value = text.advancedValue,
            icon = "tune",
            // A stale import's fix sits behind this row, so the row says so too.
            needsAttention = advanced.any { group -> group.rows.any { it.needsAttention } },
        )
        val main = listOf(
            SettingsGroupUiModel(SettingsGroup.Saving, savingRows(choices, goal, text), text.groupSaving),
            SettingsGroupUiModel(SettingsGroup.You, youRows(text), text.groupYou),
            SettingsGroupUiModel(SettingsGroup.Safe, safeRows(choices, rowDays, text) + advancedRow, text.groupSafe),
            // The account row joins this card in the shell, which is the layer that knows the account.
            SettingsGroupUiModel(
                SettingsGroup.Account,
                listOf(SettingsRowUiModel(id = SettingsAction.Help, name = text.helpRow, value = text.helpValue, icon = "help")),
                text.groupAccount,
            ),
        ).filter { it.rows.isNotEmpty() }
        return SettingsUiState(groups = main, advanced = advanced, help = helpRows(text), goalId = goal?.id, eveningMinutes = choices.eveningSummaryMinutes)
    }

    private fun savingRows(choices: AppChoices, goal: Goal?, text: SettingsCopy) = listOfNotNull(
        SettingsRowUiModel(
            id = SettingsAction.GoalJar,
            name = AppText.copy.play.extras.jarTitle,
            value = goal?.name ?: text.goalJarNone,
            icon = "cash",
        ).takeIf { showJar },
        // #83: a screen of its own (p22), so its master switch sits there and not on this row.
        AppText.copy.play.settings.let { play ->
            SettingsRowUiModel(
                id = SettingsAction.Play,
                name = play.title,
                value = if (choices.play.on) play.masterOn else play.masterOff,
                icon = "local_activity",
            ).takeIf { showPlay }
        },
    )

    private fun youRows(text: SettingsCopy) = listOf(
        SettingsRowUiModel(
            id = SettingsAction.Language,
            name = AppText.copy.language.title,
            value = AppText.language.value.label,
            icon = "translate",
        ),
    )

    private fun safeRows(choices: AppChoices, rowDays: List<LocalDate>, text: SettingsCopy) = listOfNotNull(
        // "Backup file", not "CSV or backup file": export is JSON only in v1 (#147, S7).
        SettingsRowUiModel(
            id = SettingsAction.ExportLedger,
            name = text.backupRow,
            value = backupValue(choices.lastExportOn?.let(LocalDate::parse), rowDays, text),
            icon = "download",
        ),
        // #25: turning it on asks for the fingerprint, face or PIN first, so a failed check cannot lock anyone out.
        SettingsRowUiModel(
            id = SettingsAction.AppLock,
            name = text.appLock,
            value = text.appLockValue,
            icon = "lock",
            switchedOn = choices.appLock,
        ).takeIf { canLock },
        // #115: counts like slips filed, never amounts or names; on until the reader turns it off.
        SettingsRowUiModel(
            id = SettingsAction.ShareUsage,
            name = text.shareUsage,
            value = text.shareUsageValue,
            icon = "insights",
            switchedOn = choices.shareUsage,
        ).takeIf { showUsage },
    )

    private fun slipRows(since: Long?, choices: AppChoices, watched: List<WatchedFolder>, text: SettingsCopy) = listOfNotNull(
        SettingsRowUiModel(
            id = SettingsAction.SlipSource,
            name = text.photoFolders,
            // The folders by name, "Screenshots, K PLUS" (p21), once any is watched.
            value = watched.watched().joinToString(", ") { it.name }.ifEmpty { cadence.slipSource },
            icon = "folder",
            needsAttention = ownsTheFix(since, SettingsAction.SlipSource),
        ).takeIf { offers(since, SettingsAction.SlipSource) },
        SettingsRowUiModel(
            id = SettingsAction.BackgroundImport,
            name = text.backgroundImport,
            value = importLine(text, since, choices),
            icon = "sync",
            needsAttention = ownsTheFix(since, SettingsAction.BackgroundImport),
            // C-4: only a platform with a schedule draws a switch; iOS keeps its explanation.
            switchedOn = choices.backgroundImport.takeIf { cadence.importIsAdjustable },
        ).takeIf { offers(since, SettingsAction.BackgroundImport) },
        SettingsRowUiModel(
            id = SettingsAction.KeepFailedSlips,
            name = text.keepUnreadSlips,
            value = text.thenDeleted(retentionPhrase(choices.retention)),
            icon = "auto_delete",
        ).takeIf { showV2 },
        // #26: whose name marks a slip as money in. Learned from your own slips, correctable here.
        SettingsRowUiModel(
            id = SettingsAction.SlipOwner,
            name = incomeSlipCopy().ownerRow,
            value = choices.slipOwner.name ?: incomeSlipCopy().ownerUnknown,
            icon = "call_received",
        ),
    )

    private fun ledgerRows(since: Long?, choices: AppChoices, counts: CategoryCounts, model: ModelState, text: SettingsCopy) = listOfNotNull(
        SettingsRowUiModel(
            id = SettingsAction.Categories,
            name = AppText.copy.categories.title,
            value = text.categoryCounts(counts.categories, counts.subCategories),
            icon = "label",
        ),
        // S06: shop rules live under their categories; the row says how many shops file themselves.
        SettingsRowUiModel(
            id = SettingsAction.ShopRules,
            name = text.shopRules,
            value = text.shopsFiled(counts.shopRules),
            icon = "store",
        ).takeIf { counts.shopRules > 0 },
        SettingsRowUiModel(
            id = SettingsAction.HomeCurrency,
            name = currencyCopy().homeTitle,
            value = Home.choice.value.let { currencyCopy().homeRowValue(it.money.code, it.zoneId) },
            icon = "payments",
        ).takeIf { showHomeCurrency },
        SettingsRowUiModel(
            id = SettingsAction.Timezone,
            name = text.timezone,
            value = text.timezoneValue(Home.choice.value.zoneId),
            icon = "schedule",
        ),
        // Activity's way in, now Home has no bell (#144, N2).
        SettingsRowUiModel(
            id = SettingsAction.Activity,
            name = text.importLog,
            value = since?.let { text.lastImport(elapsedPhrase(it)) } ?: text.noImportYet,
            icon = "notifications",
        ).takeIf { showV2 },
        SettingsRowUiModel(
            id = SettingsAction.ImportLedger,
            name = text.restoreBackup,
            value = text.importValue,
            icon = "upload",
        ),
        // #20: Monday's look back at last week on Today.
        SettingsRowUiModel(
            id = SettingsAction.WeeklyCheckIn,
            name = text.weeklyCheckIn,
            value = text.weeklyCheckInValue,
            icon = "calendar_month",
            switchedOn = choices.weeklyCheckIn,
        ),
        // #141: only a phone that imports in the background has a filed slip to tell about.
        SettingsRowUiModel(
            id = SettingsAction.SlipNotices,
            name = text.slipNotices,
            value = text.slipNoticesValue,
            icon = "notifications",
            switchedOn = choices.slipNotices,
        ).takeIf { cadence.importIsAdjustable && saveSlipNotices != null },
        // #142, #148: one switch for the evening summary and Sunday's week.
        SettingsRowUiModel(
            id = SettingsAction.EveningSummary,
            name = text.eveningSummary,
            value = text.eveningSummaryValue,
            icon = "insights",
            switchedOn = choices.eveningSummary,
        ).takeIf { saveEveningSummary != null },
        SettingsRowUiModel(
            id = SettingsAction.EveningTime,
            name = text.eveningTime,
            value = choices.eveningSummaryMinutes.clockTime(),
            icon = "schedule",
        ).takeIf { saveEveningSummary != null && choices.eveningSummary },
        SettingsRowUiModel(
            id = SettingsAction.NoteTone,
            name = noteCopy().toneTitle,
            value = if (choices.noteTone == NoteTone.Playful) noteCopy().tonePlayful else noteCopy().tonePlain,
            icon = "tune",
        ).takeIf { showNoteTone },
        // #207: absent until a build can offer the model, so the screen is unchanged without one.
        SettingsRowUiModel(
            id = SettingsAction.Assistant,
            name = text.assistant,
            value = model.statusLine(),
            icon = "auto_awesome",
        ).takeIf { showAssistant || model != ModelState.NotOffered },
    )

    private fun lookRows(choices: AppChoices, text: SettingsCopy) = listOf(
        // Off draws the pill solid. iOS Reduce Transparency does the same without asking (#123).
        SettingsRowUiModel(
            id = SettingsAction.Transparency,
            name = text.transparency,
            value = text.transparencyValue,
            icon = "tune",
            switchedOn = choices.transparency,
        ),
        // The morning recap and evening receipt, off with one switch (#121).
        SettingsRowUiModel(
            id = SettingsAction.MoodByTimeOfDay,
            name = text.moodByTimeOfDay,
            value = text.moodValue,
            icon = "wb_twilight",
            switchedOn = choices.moodByTimeOfDay,
        ),
    )

    private fun helpRows(text: SettingsCopy) = listOf(
        // The address is the value, so a phone with no mail app still shows where to write.
        SettingsRowUiModel(
            id = SettingsAction.Feedback,
            name = text.feedback,
            value = FEEDBACK_ADDRESS,
            icon = "help",
        ),
    ) + storeRows(text) + listOf(
        SettingsRowUiModel(
            id = SettingsAction.Licences,
            name = text.licences,
            value = text.licencesValue,
            icon = "menu_book",
        ),
    )

    private fun storeRows(text: SettingsCopy) = if (!showStoreRows) {
        emptyList()
    } else {
        listOf(
            SettingsRowUiModel(id = SettingsAction.RateApp, name = text.rateApp, value = text.rateAppValue, icon = "store"),
            SettingsRowUiModel(id = SettingsAction.ShareApp, name = text.shareApp, value = text.shareAppValue, icon = "upload"),
        )
    }

    /**
     * Three states, and the wrong one is worse than no line. "Off" is said only where the reader
     * switched it off; "no run yet" rather than "off" when nothing has happened, because the
     * importer is running and the ledger is simply new — saying off would blame a setting for that.
     *
     * A platform with no schedule to switch cannot be off, so its rhythm is read straight through.
     */
    private fun importLine(text: SettingsCopy, since: Long?, choices: AppChoices): String {
        if (cadence.importIsAdjustable && !choices.backgroundImport) {
            return text.importOff
        }
        val lastRun = since?.let { text.lastRunInRow(elapsedPhrase(it)) } ?: text.noRunYet
        return "${cadence.importRhythm} · $lastRun"
    }

    /**
     * Asked of the row's identity. A lever explains a silent importer whatever the platform can do
     * about it, so a row that can only describe its schedule is still the one the notice points at.
     */
    private fun ownsTheFix(since: Long?, row: SettingsAction) = importFix(since)?.owningRow() == row

    /** #116: a v2 row still shows while it owns a stopped import's fix, or Today's notice would lead nowhere. */
    private fun offers(since: Long?, row: SettingsAction) = showV2 || ownsTheFix(since, row)
}

/**
 * The Backup row says what no file holds once that is worth a copy: every row before the first
 * export, then the rows dated after the last one. Under the floor it keeps its plain value.
 */
internal fun backupValue(lastExport: LocalDate?, rowDays: List<LocalDate>, text: SettingsCopy): String {
    val unsaved = if (lastExport == null) rowDays.size else rowDays.count { it > lastExport }
    return when {
        unsaved < UNSAVED_FLOOR -> lastExport?.let { text.lastCopy(it.dayLabel()) } ?: text.exportValue
        lastExport == null -> text.onlyOnThisPhone(unsaved)
        else -> text.sinceLastCopy(unsaved)
    }
}

private const val UNSAVED_FLOOR = 10

/** 1200 → "20:00". */
internal fun Int.clockTime(): String = "${(this / 60).toString().padStart(2, '0')}:${(this % 60).toString().padStart(2, '0')}"
