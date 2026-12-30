package com.ptut.expense.settings

import app.cash.turbine.test
import com.ptut.expense.ViewModelTest
import com.ptut.expense.domain.Category
import com.ptut.expense.domain.Direction
import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.SubCategory
import com.ptut.expense.domain.Transaction
import com.ptut.expense.domain.categories.CategoryRepository
import com.ptut.expense.domain.categories.ObserveCategoryCountsUseCase
import com.ptut.expense.domain.folders.FakeFolders
import com.ptut.expense.domain.folders.ObserveWatchedFoldersUseCase
import com.ptut.expense.domain.folders.WatchedFolder
import com.ptut.expense.domain.ledger.FakeLedger
import com.ptut.expense.domain.ledger.LedgerSnapshot
import com.ptut.expense.domain.ledger.ObserveLastImportUseCase
import com.ptut.expense.domain.play.Goal
import com.ptut.expense.domain.settings.AppChoices
import com.ptut.expense.domain.settings.AppSettings
import com.ptut.expense.domain.settings.DisableAppLockUseCase
import com.ptut.expense.domain.settings.EnableAppLockUseCase
import com.ptut.expense.domain.settings.ObserveAppChoicesUseCase
import com.ptut.expense.domain.settings.PlayChoices
import com.ptut.expense.domain.settings.SetEveningSummaryUseCase
import com.ptut.expense.domain.settings.SetMoodByTimeOfDayUseCase
import com.ptut.expense.domain.settings.SetSlipNoticesUseCase
import com.ptut.expense.domain.settings.SetSlipOwnerUseCase
import com.ptut.expense.domain.settings.SetTransparencyUseCase
import com.ptut.expense.domain.settings.SetWeeklyCheckInUseCase
import com.ptut.expense.domain.settings.SwitchNoteToneUseCase
import com.ptut.expense.domain.settings.appSettings
import com.ptut.expense.domain.today.GetHomeTodayUseCase
import com.ptut.expense.domain.usage.UsageEvent
import com.ptut.expense.domain.usage.UsageFlag
import com.ptut.expense.domain.usage.UsageKey
import com.ptut.expense.domain.usage.UsageLog
import com.ptut.expense.domain.usage.UsageSetting
import com.ptut.expense.domain.usage.UsageValue
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

private const val DAY = 24L * 60 * 60 * 1000
private const val TWO_DAYS = 2 * DAY
private const val FOUR_DAYS = 4 * DAY

class SettingsViewModelTest : ViewModelTest() {

    @Test
    fun `settings is a short list of topics then you then advanced and help`() = runTest {
        val state = viewModel(showPlay = true).uiState.value

        assertEquals(
            listOf(
                listOf("Slips", "Notifications", "Money", "Goals and play", "Safety and privacy"),
                listOf("Language"),
                listOf("Advanced", "Help and feedback"),
            ),
            state.groups.map { group -> group.rows.map { it.name } },
        )
    }

    @Test
    fun `each topic opens the rows that belong to it`() = runTest {
        val state = loaded(viewModel(showPlay = true, canLock = true, showHomeCurrency = true, showNoteTone = true, showAssistant = true, showUsage = true, shopRules = 4))

        assertEquals(
            mapOf(
                SettingsAction.Slips to listOf(listOf("Photo folders", "Background import"), listOf("Unread slip pictures", "Your name on slips", "Import log")),
                SettingsAction.Notifications to listOf(listOf("Slip notifications", "Evening summary", "Summary time")),
                SettingsAction.Money to listOf(listOf("Categories", "Shop rules", "Home currency")),
                SettingsAction.Goals to listOf(listOf("Goal jar", "Play")),
                SettingsAction.Safety to listOf(listOf("Backup", "Restore from a backup"), listOf("App lock", "Share usage counts")),
                SettingsAction.Advanced to listOf(listOf("Weekly check-in", "Morning and evening cards", "Weekly note tone"), listOf("On-device assistant", "Frosted tab bar", "Timezone")),
            ),
            state.pages.mapValues { (_, groups) -> groups.map { group -> group.rows.map { it.name } } },
        )
        assertEquals(listOf("On Today", "This phone"), state.pages.getValue(SettingsAction.Advanced).map { it.title })
        assertEquals(listOf(SettingsAction.Feedback, SettingsAction.Licences), state.help.map { it.id })
    }

    /** #101: no setting may be lost, or sit further than a topic and then its row. */
    @Test
    fun `every setting is on exactly one page`() = runTest {
        val vm = viewModel(showPlay = true, canLock = true, showHomeCurrency = true, showNoteTone = true, showAssistant = true, showUsage = true, showStoreRows = true, shopRules = 4, oldLedger = true, offersWidget = true, offersTile = true)
        val state = loaded(vm).withAccount(account)

        assertEquals(SettingsAction.entries.sorted(), state.rows.map { it.id }.sorted())
    }

    @Test
    fun `a phone that can place the widget and the tile offers them first`() = runTest {
        val advanced = loaded(viewModel(offersWidget = true, offersTile = true)).pages.getValue(SettingsAction.Advanced).first()

        assertEquals("Say an expense", advanced.title)
        assertEquals(listOf("Home screen widget", "Quick settings button"), advanced.rows.map { it.name })
        assertTrue(advanced.rows.all { it.id.opensScreen() && it.switchedOn == null })
    }

    @Test
    fun `a phone that can place only one offers only that one`() = runTest {
        val rows = loaded(viewModel(offersWidget = true)).rows

        assertEquals(1, rows.count { it.id == SettingsAction.AddWidget })
        assertEquals(0, rows.count { it.id == SettingsAction.AddTile })
        assertTrue(loaded(viewModel()).rows.none { it.id == SettingsAction.AddWidget || it.id == SettingsAction.AddTile })
    }

    @Test
    fun `the account sits under language`() = runTest {
        val you = viewModel().uiState.value.withAccount(account).groups.single { group -> group.rows.any { it.id == SettingsAction.Language } }

        assertEquals(listOf(SettingsAction.Language, SettingsAction.SharedAccount), you.rows.map { it.id })
    }

    @Test
    fun `a build with no account draws no account row`() = runTest {
        val state = viewModel().uiState.value

        assertEquals(state, state.withAccount(null))
    }

    @Test
    fun `each topic says how it is set now`() = runTest {
        val goal = Goal(id = "g1", name = "A trip", target = Satang(500_000L), currency = "THB", start = LocalDate(2026, 11, 1), createdAtEpochMillis = 0L)
        val rows = loaded(viewModel(showPlay = true, canLock = true, showHomeCurrency = true, goals = flowOf(listOf(goal)), folders = listOf("K PLUS", "Screenshots"))).rows

        assertEquals("K PLUS, Screenshots · import is on", rows.row(SettingsAction.Slips).value)
        assertEquals("Slips, evening summary at 20:00", rows.row(SettingsAction.Notifications).value)
        assertEquals("THB · 0 categories", rows.row(SettingsAction.Money).value)
        assertEquals("A trip · Play is on", rows.row(SettingsAction.Goals).value)
        assertEquals("Never backed up · app lock is off", rows.row(SettingsAction.Safety).value)
    }

    @Test
    fun `a topic says what the reader switched off`() = runTest {
        val choices = AppChoices(backgroundImport = false, slipNotices = false, eveningSummary = false, play = PlayChoices(on = false), appLock = true, lastExportOn = "2026-11-01")
        val rows = loaded(viewModel(settings = appSettings(choices), showPlay = true, canLock = true, folders = listOf("K PLUS"))).rows

        assertEquals("K PLUS · import is off", rows.row(SettingsAction.Slips).value)
        assertEquals("All off", rows.row(SettingsAction.Notifications).value)
        assertEquals("Set a saving goal · Play is off", rows.row(SettingsAction.Goals).value)
        assertEquals("Last copy Sun 1 Nov · app lock is on", rows.row(SettingsAction.Safety).value)
    }

    /** A line may only name what the reader finds behind it. */
    @Test
    fun `a topic says nothing about a switch this phone or build does not have`() = runTest {
        val rows = loaded(viewModel(cadence = foregroundOnly(), showPlay = false, showJar = true, folders = listOf("K PLUS"))).rows

        assertEquals("K PLUS", rows.row(SettingsAction.Slips).value)
        assertEquals("Evening summary at 20:00", rows.row(SettingsAction.Notifications).value)
        assertEquals("0 categories", rows.row(SettingsAction.Money).value)
        assertEquals("Set a saving goal", rows.row(SettingsAction.Goals).value)
        assertEquals("Never backed up", rows.row(SettingsAction.Safety).value)
    }

    @Test
    fun `a topic with no rows is not drawn`() = runTest {
        val state = viewModel(showPlay = false, showJar = false).uiState.value

        assertTrue(state.rows.none { it.id == SettingsAction.Goals })
        assertTrue(SettingsAction.Goals !in state.pages)
    }

    @Test
    fun `ten entries with no backup are due one and nine are not`() = runTest {
        assertEquals("10 entries live only on this phone", loaded(viewModel(rowDays = entries(10))).backupDue)
        assertEquals(null, loaded(viewModel(rowDays = entries(9))).backupDue)
    }

    @Test
    fun `a backup is due again after thirty days`() = runTest {
        fun due(lastExport: String) = loaded(viewModel(settings = appSettings(AppChoices(lastExportOn = lastExport)), rowDays = entries(24))).backupDue

        assertEquals("24 entries since your last copy", due("2026-11-24"))
        assertEquals(null, due("2026-11-25"))
        // The phone's clock moved back since the copy was made.
        assertEquals(null, due("2027-01-01"))
    }

    /** An old slip brought in after a copy is in no file, whatever day it was paid. */
    @Test
    fun `an entry counts for the backup from the day it was added`() {
        fun row(paid: String, filed: String?) = Transaction(
            id = paid,
            occurredAtEpochMillis = Instant.parse(paid).toEpochMilliseconds(),
            amount = Satang(4_000),
            direction = Direction.Expense,
            categoryId = "food",
            counterparty = "7-Eleven",
            filedAt = filed?.let { Instant.parse(it).toEpochMilliseconds() },
        )
        val rows = listOf(row(paid = "2026-07-31T05:00:00Z", filed = "2026-12-24T05:00:00Z"), row(paid = "2026-07-30T05:00:00Z", filed = null))

        assertEquals(listOf(LocalDate(2026, 12, 24), LocalDate(2026, 7, 30)), LedgerSnapshot.Rows(rows).filedDays())
        assertEquals(emptyList(), LedgerSnapshot.Unanswered.filedDays())
    }

    @Test
    fun `a phone that blocks notifications shows them off until they are allowed`() = runTest {
        val vm = viewModel()
        vm.setNoticesAllowed(false)

        val blocked = loaded(vm)

        assertEquals("Off until you allow notifications", blocked.rows.row(SettingsAction.Notifications).value)
        assertEquals(
            listOf(SettingsAction.SlipNotices to false, SettingsAction.EveningSummary to false),
            blocked.pages.getValue(SettingsAction.Notifications).single().rows.map { it.id to it.switchedOn },
        )

        vm.setNoticesAllowed(true)
        runCurrent()

        assertEquals("Slips, evening summary at 20:00", vm.uiState.value.rows.row(SettingsAction.Notifications).value)
    }

    @Test
    fun `notifications the reader turned off are off whatever the phone allows`() = runTest {
        val vm = viewModel(settings = appSettings(AppChoices(slipNotices = false, eveningSummary = false)))
        vm.setNoticesAllowed(false)

        assertEquals("All off", loaded(vm).rows.row(SettingsAction.Notifications).value)
    }

    @Test
    fun `a build with a store page offers rate and share between feedback and licences`() = runTest {
        val help = viewModel(showStoreRows = true).uiState.value.help

        assertEquals(
            listOf(SettingsAction.Feedback, SettingsAction.RateApp, SettingsAction.ShareApp, SettingsAction.Licences),
            help.map { it.id },
        )
        assertEquals(listOf("Rate PaiSeN", "Share PaiSeN"), help.drop(1).take(2).map { it.name })
    }

    @Test
    fun `the help row says what waits behind it and the advanced row says what it tunes`() = runTest {
        val rows = viewModel().uiState.value.rows

        assertEquals("Send feedback, licences", rows.row(SettingsAction.Help).value)
        assertEquals("Today's cards, timezone and more", rows.row(SettingsAction.Advanced).value)
    }

    @Test
    fun `the backup row says the day of the last copy once there is one`() = runTest {
        assertEquals("Backup file", rowsFor().row(SettingsAction.ExportLedger).value)

        val rows = rowsFor(settings = appSettings(AppChoices(lastExportOn = "2026-11-01")))

        assertEquals("Last copy Sun 1 Nov", rows.row(SettingsAction.ExportLedger).value)
    }

    @Test
    fun `the goal jar row stays while play is off`() = runTest {
        val settings = appSettings(AppChoices(play = PlayChoices(on = false)))

        val saving = viewModel(settings = settings, showPlay = true).uiState.value.pages.getValue(SettingsAction.Goals).single().rows

        assertEquals(listOf(SettingsAction.GoalJar, SettingsAction.Play), saving.map { it.id })
    }

    @Test
    fun `a build that holds play back keeps the goal jar row alone`() = runTest {
        val saving = viewModel(showPlay = false, showJar = true).uiState.value.pages.getValue(SettingsAction.Goals).single().rows

        assertEquals(listOf(SettingsAction.GoalJar), saving.map { it.id })
    }

    @Test
    fun `without v2 import control goes and categories stay`() = runTest {
        val hidden = setOf(SettingsAction.SlipSource, SettingsAction.BackgroundImport, SettingsAction.KeepFailedSlips, SettingsAction.Activity)

        val shown = rowsFor(sinceLastImport = TWO_DAYS, showV2 = false).map { it.id }

        assertEquals(emptyList(), shown.filter { it in hidden })
        assertTrue(SettingsAction.ImportLedger in shown)
        assertTrue(SettingsAction.Categories in shown)
    }

    @Test
    fun `without v2 the row that owns a stopped import's fix still shows`() = runTest {
        assertEquals(listOf("Slips", "Photo folders"), rowsFor(sinceLastImport = null, showV2 = false).filter { it.needsAttention }.map { it.name })
        assertEquals(listOf("Slips", "Background import"), rowsFor(sinceLastImport = FOUR_DAYS, showV2 = false).filter { it.needsAttention }.map { it.name })
    }

    @Test
    fun `the goal jar row names the open goal and opens it`() = runTest {
        val goal = Goal(id = "g1", name = "Chiang Mai", target = Satang(500_000L), currency = "THB", start = LocalDate(2026, 11, 1), createdAtEpochMillis = 0L)
        val uiState = viewModel(showPlay = true, goals = flowOf(listOf(goal))).uiState
        backgroundScope.launch { uiState.collect { } }
        runCurrent()

        assertEquals("Chiang Mai", uiState.value.rows.row(SettingsAction.GoalJar).value)
        assertEquals("g1", uiState.value.goalId)
    }

    @Test
    fun `turning a notification switch is counted with which one and where it now stands`() = runTest {
        val sent = mutableListOf<Triple<UsageEvent, Map<UsageKey, UsageValue>, Map<UsageFlag, Boolean>>>()
        val usage = object : UsageLog {
            override fun log(event: UsageEvent, flags: Map<UsageFlag, Boolean>) = Unit

            override fun log(event: UsageEvent, values: Map<UsageKey, UsageValue>, flags: Map<UsageFlag, Boolean>) {
                sent += Triple(event, values, flags)
            }
        }
        val vm = viewModel(usage = usage)

        vm.setEveningSummary(false)
        vm.setSlipNotices(true)

        assertEquals(
            listOf<Triple<UsageEvent, Map<UsageKey, UsageValue>, Map<UsageFlag, Boolean>>>(
                Triple(UsageEvent.SettingChanged, mapOf(UsageKey.Setting to UsageSetting.EveningSummary), mapOf(UsageFlag.On to false)),
                Triple(UsageEvent.SettingChanged, mapOf(UsageKey.Setting to UsageSetting.SlipNotices), mapOf(UsageFlag.On to true)),
            ),
            sent,
        )
    }

    @Test
    fun `every row on every page names an icon the app can draw`() = runTest {
        val goal = Goal(id = "g1", name = "Chiang Mai", target = Satang(500_000L), currency = "THB", start = LocalDate(2026, 11, 1), createdAtEpochMillis = 0L)
        val uiState = viewModel(showPlay = true, goals = flowOf(listOf(goal))).uiState
        backgroundScope.launch { uiState.collect { } }
        runCurrent()

        val unknown = uiState.value.rows.filter { com.ptut.expense.design.PtutIcon.find(it.icon) == null }
        assertEquals(emptyList(), unknown.map { "${it.id}: ${it.icon}" })
    }

    @Test
    fun `the play row says off when the master switch is off`() = runTest {
        val settings = appSettings(AppChoices(play = PlayChoices(on = false)))

        val play = viewModel(settings = settings, showPlay = true).uiState.value.rows.single { it.id == SettingsAction.Play }

        assertEquals("Off: PaiSeN shows money only", play.value)
    }

    /** The address is the row's value, so a phone with no mail app still shows where to write. */
    @Test
    fun `the feedback row shows the address it writes to`() = runTest {
        val row = viewModel().uiState.value.rows.first { it.id == SettingsAction.Feedback }

        assertEquals(FEEDBACK_ADDRESS, row.value)
    }

    @Test
    fun `a ledger with no import yet says so rather than reading as switched off`() = runTest {
        assertEquals("On · no run yet", viewModel(sinceLastImport = null).uiState.value.rows.row(SettingsAction.BackgroundImport).value)
    }

    @Test
    fun `a schedule the reader switched off says off and says what still runs`() = runTest {
        val rows = rowsFor(
            sinceLastImport = FOUR_DAYS,
            settings = appSettings(AppChoices(backgroundImport = false)),
        )

        assertEquals("Off · scans when you open the app", rows.row(SettingsAction.BackgroundImport).value)
    }

    /** C-4: a platform with no schedule cannot be off, so the choice must not reach its line. */
    @Test
    fun `a platform with no schedule reads its own rhythm whatever the choice says`() = runTest {
        val rows = rowsFor(
            sinceLastImport = null,
            cadence = foregroundOnly(),
            settings = appSettings(AppChoices(backgroundImport = false)),
        )

        assertEquals("On each app open · no run yet", rows.row(SettingsAction.BackgroundImport).value)
    }

    @Test
    fun `the retention row says the number the reader chose`() = runTest {
        val rows = rowsFor(settings = appSettings(AppChoices(retention = 30.days)))

        assertEquals("30 days, then removed from PaiSeN", rows.row(SettingsAction.KeepFailedSlips).value)
    }

    @Test
    fun `a ledger with no import yet marks the source rather than the schedule`() = runTest {
        assertEquals(listOf("Slips", "Photo folders"), marked(sinceLastImport = null))
    }

    @Test
    fun `an importer that ran and then stopped marks the schedule instead`() = runTest {
        assertEquals(listOf("Slips", "Background import"), marked(sinceLastImport = FOUR_DAYS))
    }

    @Test
    fun `a quiet stretch under three days marks no row at all`() = runTest {
        assertEquals(emptyList(), marked(sinceLastImport = TWO_DAYS))
    }

    @Test
    fun `the last run is reported whatever the platform's rhythm is called`() = runTest {
        viewModel(sinceLastImport = 120_000L, cadence = foregroundOnly()).uiState.test {
            assertEquals("On each app open · no run yet", awaitItem().rows.row(SettingsAction.BackgroundImport).value)
            assertEquals("On each app open · last run 2 min ago", awaitItem().rows.row(SettingsAction.BackgroundImport).value)
        }
    }

    @Test
    fun `a platform that only catches up on open still names where slips come from`() = runTest {
        val rows = viewModel(cadence = foregroundOnly()).uiState.value.rows

        assertEquals("K PLUS album · no background scan on iOS", rows.row(SettingsAction.SlipSource).value)
    }

    /**
     * Both actuals, held to what every screen assumes of them: a row renders two lines of copy and
     * a blank one would draw an empty second line rather than fail anywhere a test could see it.
     */
    @Test
    fun `this platform's cadence says something in every line`() {
        val cadence = slipImportCadence()

        // Shown only when nothing is watched, so it names no folder (#124).
        assertTrue(cadence.slipSource.startsWith("No "), cadence.slipSource)
        assertTrue(cadence.importRhythm.isNotBlank(), "the import row would render a blank line")
        assertTrue(cadence.importExplanation.isNotBlank(), "the screen would open on nothing")
    }

    @Test
    fun `a phone that can ask for a fingerprint or PIN shows the app lock switch as stored`() = runTest {
        val settings = appSettings(AppChoices(appLock = true))
        val uiState = viewModel(settings = settings, canLock = true).uiState
        backgroundScope.launch { uiState.collect { } }
        runCurrent()

        assertEquals(true, uiState.value.rows.first { it.id == SettingsAction.AppLock }.switchedOn)
    }

    @Test
    fun `a phone that cannot ask draws no app lock row`() = runTest {
        assertTrue(rowsFor().none { it.id == SettingsAction.AppLock })
    }

    @Test
    fun `the app lock turns on only after the phone check passes and then unlocks this session`() = runTest {
        val settings = appSettings()
        var unlocked = false

        viewModel(settings = settings).setAppLock(on = true, authenticate = { true }, onTurnedOn = { unlocked = true })
        runCurrent()

        assertEquals(true, settings.choices.value.appLock)
        assertTrue(unlocked)
    }

    @Test
    fun `a failed check leaves the app lock off`() = runTest {
        val settings = appSettings()
        var unlocked = false

        viewModel(settings = settings).setAppLock(on = true, authenticate = { false }, onTurnedOn = { unlocked = true })
        runCurrent()

        assertEquals(false, settings.choices.value.appLock)
        assertEquals(false, unlocked)
    }

    @Test
    fun `the app lock turns off only after the phone check passes`() = runTest {
        val settings = appSettings(AppChoices(appLock = true))

        viewModel(settings = settings).setAppLock(on = false, authenticate = { false })
        runCurrent()
        assertEquals(true, settings.choices.value.appLock)

        viewModel(settings = settings).setAppLock(on = false, authenticate = { true })
        runCurrent()
        assertEquals(false, settings.choices.value.appLock)
    }

    /** Its screen lock was removed after the switch went on, and only this row can turn it off. */
    @Test
    fun `a phone that can no longer ask keeps the app lock row while the lock is on`() = runTest {
        val uiState = viewModel(settings = appSettings(AppChoices(appLock = true)), canLock = false).uiState
        backgroundScope.launch { uiState.collect { } }
        runCurrent()

        assertEquals(true, uiState.value.rows.first { it.id == SettingsAction.AppLock }.switchedOn)
    }

    private fun TestScope.marked(sinceLastImport: Long?): List<String> =
        rowsFor(sinceLastImport).filter { it.needsAttention }.map { it.name }

    /**
     * The rows are shared `WhileSubscribed`, so `uiState.value` is the initial value until
     * something collects. Reading it straight would answer for a null journal every time.
     */
    private fun TestScope.rowsFor(
        sinceLastImport: Long? = null,
        cadence: SlipImportCadence = scheduled(),
        settings: AppSettings = appSettings(),
        showV2: Boolean = true,
    ): List<SettingsRowUiModel> {
        val uiState = viewModel(sinceLastImport, cadence, settings, showV2 = showV2).uiState
        backgroundScope.launch { uiState.collect { } }
        runCurrent()
        return uiState.value.rows
    }

    private fun TestScope.loaded(vm: SettingsViewModel): SettingsUiState {
        backgroundScope.launch { vm.uiState.collect { } }
        runCurrent()
        return vm.uiState.value
    }

    /** [count] purchases on the test's own day, 25 December 2026. */
    private fun entries(count: Int): Flow<List<LocalDate>> = flowOf(List(count) { LocalDate(2026, 12, 25) })

    private val account = SettingsRowUiModel(id = SettingsAction.SharedAccount, name = "Shared groups account", value = "Not signed in", icon = "group")

    /** One category, with [rules] shops that file themselves under it. */
    private class ShopRuleCount(private val rules: Int) : CategoryRepository {
        override val categories = MutableStateFlow(Category.seed().take(1))
        override val subCategories = MutableStateFlow(emptyList<SubCategory>())

        override suspend fun save(category: Category, subCategories: List<SubCategory>, removedSubCategoryIds: List<String>) = Unit

        override suspend fun saveSubCategory(subCategory: SubCategory) = Unit

        override suspend fun reorder(ordered: List<Category>) = Unit

        override suspend fun removeSubCategory(id: String) = Unit

        override suspend fun transactionCount(categoryId: String): Int = 0

        override suspend fun shopRuleCount(categoryId: String): Int = rules

        override suspend fun delete(categoryId: String, moveTo: String) = Unit
    }

    private class FixedClock(private val at: Instant) : Clock {
        override fun now(): Instant = at
    }

    private fun scheduled() = SlipImportCadence(
        slipSource = "K PLUS folder · scanning every 15 min",
        importRhythm = "On",
        importIsAdjustable = true,
        importExplanation = "about every 15 minutes",
    )

    private fun foregroundOnly() = SlipImportCadence(
        slipSource = "K PLUS album · no background scan on iOS",
        importRhythm = "On each app open",
        importIsAdjustable = false,
        importExplanation = "no window while the app is closed",
    )

    private fun viewModel(
        sinceLastImport: Long? = null,
        cadence: SlipImportCadence = scheduled(),
        settings: AppSettings = appSettings(),
        canLock: Boolean = false,
        showPlay: Boolean = false,
        showJar: Boolean = showPlay,
        showV2: Boolean = true,
        showStoreRows: Boolean = false,
        goals: Flow<List<Goal>> = flowOf(emptyList()),
        usage: UsageLog = UsageLog.None,
        showHomeCurrency: Boolean = false,
        showNoteTone: Boolean = false,
        showAssistant: Boolean = false,
        showUsage: Boolean = false,
        shopRules: Int = 0,
        folders: List<String> = emptyList(),
        rowDays: Flow<List<LocalDate>> = flowOf(emptyList()),
        oldLedger: Boolean = false,
        offersWidget: Boolean = false,
        offersTile: Boolean = false,
    ) = SettingsViewModel(
        observeLastImport = ObserveLastImportUseCase(FakeLedger(sinceLastImport = sinceLastImport)),
        observeChoices = ObserveAppChoicesUseCase(settings),
        cadence = cadence,
        saveMoodByTimeOfDay = SetMoodByTimeOfDayUseCase(settings),
        saveTransparency = SetTransparencyUseCase(settings),
        saveWeeklyCheckIn = SetWeeklyCheckInUseCase(settings),
        // Bound, so the icon check below sees the #141 and #142 rows a real build shows.
        saveSlipNotices = SetSlipNoticesUseCase(settings),
        saveEveningSummary = SetEveningSummaryUseCase(settings),
        saveSlipOwner = SetSlipOwnerUseCase(settings),
        enableAppLock = EnableAppLockUseCase(settings),
        disableAppLock = DisableAppLockUseCase(settings),
        switchNoteToneUseCase = SwitchNoteToneUseCase(settings),
        canLock = canLock,
        showPlay = showPlay,
        showJar = showJar,
        showV2 = showV2,
        showStoreRows = showStoreRows,
        observeGoals = goals,
        usage = usage,
        showHomeCurrency = showHomeCurrency,
        showNoteTone = showNoteTone,
        showAssistant = showAssistant,
        showUsage = showUsage,
        offersWidget = offersWidget,
        offersTile = offersTile,
        observeRowDays = rowDays,
        observeOldLedger = flowOf(oldLedger),
        homeToday = GetHomeTodayUseCase(FixedClock(Instant.parse("2026-12-25T05:00:00Z"))),
        observeFolders = ObserveWatchedFoldersUseCase(FakeFolders(folders.map { WatchedFolder(id = it, name = it, path = it, slipsRead = 0, checked = false) })),
        observeCategoryCounts = ObserveCategoryCountsUseCase(ShopRuleCount(shopRules).takeIf { shopRules > 0 }),
    )

    private fun List<SettingsRowUiModel>.row(id: SettingsAction) = single { it.id == id }
}
