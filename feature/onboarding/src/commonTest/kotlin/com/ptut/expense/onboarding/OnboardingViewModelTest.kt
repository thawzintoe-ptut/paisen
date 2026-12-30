package com.ptut.expense.onboarding

import com.ptut.expense.ViewModelTest
import com.ptut.expense.domain.Home
import com.ptut.expense.domain.HomeChoice
import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.backup.BackupPreview
import com.ptut.expense.domain.backup.BackupProblem
import com.ptut.expense.domain.backup.BackupUnreadable
import com.ptut.expense.domain.backup.LedgerArchive
import com.ptut.expense.domain.backup.MergeReport
import com.ptut.expense.domain.backup.RestoreDriver
import com.ptut.expense.domain.backup.RestoreStep
import com.ptut.expense.domain.backup.SealedBackup
import com.ptut.expense.domain.folders.ApplyWatchedFoldersUseCase
import com.ptut.expense.domain.folders.DeviceFolder
import com.ptut.expense.domain.folders.FakeFolders
import com.ptut.expense.domain.folders.FolderCatalog
import com.ptut.expense.domain.folders.RefreshFolderCatalogUseCase
import com.ptut.expense.domain.home.ChooseHomeUseCase
import com.ptut.expense.domain.home.FakeHomeBook
import com.ptut.expense.domain.play.FakePlayBook
import com.ptut.expense.domain.play.MarkWelcomedUseCase
import com.ptut.expense.domain.play.SaveGoalUseCase
import com.ptut.expense.domain.settings.appSettings
import com.ptut.expense.domain.shared.Currencies
import com.ptut.expense.domain.today.GetHomeTodayUseCase
import com.ptut.expense.domain.usage.UsageAnswer
import com.ptut.expense.domain.usage.UsageEvent
import com.ptut.expense.domain.usage.UsageFlag
import com.ptut.expense.domain.usage.UsageKey
import com.ptut.expense.domain.usage.UsageLog
import com.ptut.expense.domain.usage.UsageStep
import com.ptut.expense.domain.usage.UsageValue
import com.ptut.expense.locale.AppText
import com.ptut.expense.locale.Language
import com.ptut.expense.platform.files.LedgerFileStore
import com.ptut.expense.platform.photos.PhotoAccessRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant

class OnboardingViewModelTest : ViewModelTest() {

    private val flag = FakeOnboardingFlag()
    private val onboarding = Onboarding(flag)
    private val photoAccess = FakePhotoAccessRequest()

    /**
     * The exit the issue names. §4 has no accounts to create, so first run's only job is to be
     * answered — and NFR-2's manual path does not need the folder, so declining is a whole answer.
     */
    @Test
    fun `skipping photos still reaches the end of first run`() = runTest {
        val viewModel = viewModel()
        viewModel.next()
        viewModel.skip()
        viewModel.finish()
        runCurrent()

        assertTrue(onboarding.isFinished.value)
        assertEquals(0, photoAccess.asks, "skipping raised the photo dialog anyway")
    }

    @Test
    fun `allowing photos ends first run on Today and skipping them opens the add sheet`() = runTest {
        val allowed = viewModel()
        allowed.requestPhotoAccess()
        runCurrent()
        allowed.finish()
        runCurrent()
        assertFalse(onboarding.takeFirstEntryDue())

        val skippedRun = Onboarding(FakeOnboardingFlag())
        OnboardingViewModel(onboarding = skippedRun, photoAccess = photoAccess).finish()
        runCurrent()
        assertTrue(skippedRun.takeFirstEntryDue())
    }

    @Test
    fun `finishing first run is counted once and a restore says so`() = runTest {
        val sent = mutableListOf<Pair<UsageEvent, Map<UsageFlag, Boolean>>>()
        val usage = object : UsageLog {
            override fun log(event: UsageEvent, flags: Map<UsageFlag, Boolean>) {
                sent += event to flags
            }
        }
        OnboardingViewModel(onboarding, photoAccess, usage = usage).finish()
        runCurrent()
        val restored = OnboardingViewModel(Onboarding(FakeOnboardingFlag()), photoAccess, restoreSteps = RestoreDriver(FakeArchive()), files = FakeFiles(), usage = usage)
        restored.restore()
        runCurrent()
        restored.confirmRestore()
        runCurrent()

        assertEquals(
            listOf(
                UsageEvent.OnboardingFinished to mapOf(UsageFlag.SlipsAllowed to false),
                UsageEvent.OnboardingFinished to mapOf(UsageFlag.Restored to true),
            ),
            sent.filter { it.first == UsageEvent.OnboardingFinished },
        )
    }

    @Test
    fun `each first-run step is counted once and skipping photos says so`() = runTest {
        val sent = mutableListOf<Pair<UsageEvent, Map<UsageKey, UsageValue>>>()
        val usage = object : UsageLog {
            override fun log(event: UsageEvent, flags: Map<UsageFlag, Boolean>) = Unit

            override fun log(event: UsageEvent, values: Map<UsageKey, UsageValue>, flags: Map<UsageFlag, Boolean>) {
                sent += event to values
            }
        }
        val vm = OnboardingViewModel(onboarding, photoAccess, usage = usage)
        runCurrent()
        vm.next()
        runCurrent()
        vm.back()
        vm.next()
        runCurrent()
        vm.skip()
        runCurrent()

        assertEquals(
            listOf<Pair<UsageEvent, Map<UsageKey, UsageValue>>>(
                UsageEvent.OnboardingStep to mapOf(UsageKey.Step to UsageStep.Promise),
                UsageEvent.OnboardingStep to mapOf(UsageKey.Step to UsageStep.Slips),
                UsageEvent.PhotoAccess to mapOf(UsageKey.Answer to UsageAnswer.Skipped),
                UsageEvent.OnboardingStep to mapOf(UsageKey.Step to UsageStep.Goal),
            ),
            sent,
        )
    }

    // #156

    @Test
    fun `by hand on step one counts photos as skipped and then finishes`() = runTest {
        val log = EventLog()
        val vm = OnboardingViewModel(onboarding, photoAccess, usage = log)

        vm.byHand()
        runCurrent()

        assertEquals(
            listOf(
                UsageEvent.PhotoAccess to mapOf(UsageKey.Answer to UsageAnswer.Skipped),
                UsageEvent.OnboardingFinished to emptyMap(),
            ),
            log.events.filter { it.first != UsageEvent.OnboardingStep },
        )
        assertTrue(onboarding.isFinished.value)
        assertEquals(0, photoAccess.asks)
    }

    @Test
    fun `two fast taps on by hand count one skip and finish once`() = runTest {
        val log = EventLog()
        val vm = OnboardingViewModel(onboarding, photoAccess, usage = log)

        vm.byHand()
        vm.byHand()
        runCurrent()

        assertEquals(1, log.count(UsageEvent.PhotoAccess))
        assertEquals(1, log.count(UsageEvent.OnboardingFinished))
    }

    @Test
    fun `by hand after skip on step two counts no second answer`() = runTest {
        val log = EventLog()
        val vm = OnboardingViewModel(onboarding, photoAccess, usage = log)
        vm.next()
        runCurrent()
        vm.skip()
        vm.back()
        vm.back()
        runCurrent()
        assertEquals(OnboardingStep.Promise, vm.uiState.value.step)

        vm.byHand()
        runCurrent()

        assertEquals(1, log.count(UsageEvent.PhotoAccess))
    }

    @Test
    fun `by hand after allowing photos counts no second answer`() = runTest {
        val log = EventLog()
        val vm = OnboardingViewModel(onboarding, photoAccess, usage = log)
        vm.requestPhotoAccess()
        runCurrent()
        vm.back()

        vm.byHand()
        runCurrent()

        assertEquals(
            listOf<Map<UsageKey, UsageValue>>(mapOf(UsageKey.Answer to UsageAnswer.Granted)),
            log.events.filter { it.first == UsageEvent.PhotoAccess }.map { it.second },
        )
    }

    @Test
    fun `not now on step three after skip on step two counts no second answer`() = runTest {
        val log = EventLog()
        val vm = OnboardingViewModel(onboarding, photoAccess, usage = log)
        vm.next()
        runCurrent()
        vm.skip()

        vm.finish()
        runCurrent()

        assertEquals(1, log.count(UsageEvent.PhotoAccess))
    }

    @Test
    fun `by hand while the photo dialog is open does nothing`() = runTest {
        val log = EventLog()
        val vm = OnboardingViewModel(onboarding, photoAccess, usage = log)
        photoAccess.holdOpen()
        vm.requestPhotoAccess()
        runCurrent()

        vm.byHand()
        runCurrent()

        assertEquals(0, log.count(UsageEvent.PhotoAccess))
        assertFalse(onboarding.isFinished.value)
    }

    @Test
    fun `only steps two and three offer skip`() = runTest {
        val vm = OnboardingViewModel(onboarding, photoAccess)
        assertFalse(vm.uiState.value.showsSkip)

        vm.next()
        assertTrue(vm.uiState.value.showsSkip)

        vm.next()
        assertTrue(vm.uiState.value.showsSkip)
    }

    /** Both [UsageLog] overloads, in the order they were called. */
    private class EventLog : UsageLog {
        val events = mutableListOf<Pair<UsageEvent, Map<UsageKey, UsageValue>>>()

        override fun log(event: UsageEvent, flags: Map<UsageFlag, Boolean>) {
            events += event to emptyMap()
        }

        override fun log(event: UsageEvent, values: Map<UsageKey, UsageValue>, flags: Map<UsageFlag, Boolean>) {
            events += event to values
        }

        fun count(event: UsageEvent): Int = events.count { it.first == event }
    }

    // #41

    /** What a phone set to Yangon time gets on first run: baht, in its own zone. */
    private val bahtInYangon = HomeChoice(Currencies.Thb.toHomeMoney(), "Asia/Yangon")

    @Test
    fun `first run sets the home it was given on the way out`() = runTest {
        val book = FakeHomeBook()
        val viewModel = OnboardingViewModel(onboarding, photoAccess, chooseHomeUseCase = ChooseHomeUseCase(book), firstRunHome = bahtInYangon)

        viewModel.finish()
        runCurrent()

        assertEquals(listOf(bahtInYangon), book.chosen)
        assertTrue(onboarding.isFinished.value)
    }

    @Test
    fun `a restore with the launch home as the suggestion writes no home`() = runTest {
        val book = FakeHomeBook()
        val viewModel = OnboardingViewModel(
            onboarding,
            photoAccess,
            restoreSteps = RestoreDriver(FakeArchive()),
            files = FakeFiles(),
            chooseHomeUseCase = ChooseHomeUseCase(book),
            firstRunHome = Home.choice.value,
        )

        viewModel.restore()
        runCurrent()
        viewModel.confirmRestore()
        runCurrent()

        assertTrue(book.chosen.isEmpty())
        assertTrue(onboarding.isFinished.value)
    }

    @Test
    fun `a restore with another home writes it before the file merges`() = runTest {
        val book = FakeHomeBook()
        val archive = FakeArchive()
        val viewModel = OnboardingViewModel(onboarding, photoAccess, restoreSteps = RestoreDriver(archive), files = FakeFiles(), chooseHomeUseCase = ChooseHomeUseCase(book), firstRunHome = bahtInYangon)

        viewModel.restore()
        runCurrent()
        viewModel.confirmRestore()
        runCurrent()

        assertEquals(listOf(bahtInYangon), book.chosen)
        assertEquals(bahtInYangon, archive.homeAtRestore)
    }

    @Test
    fun `a restore in another language puts it on and first run still ends on Today`() = runTest {
        val viewModel = OnboardingViewModel(onboarding, photoAccess, restoreSteps = RestoreDriver(FakeArchive(language = Language.Burmese)), files = FakeFiles())

        try {
            viewModel.restore()
            runCurrent()
            viewModel.confirmRestore()
            runCurrent()

            assertEquals(Language.Burmese, AppText.language.value)
            assertEquals(false, AppText.reopenSettings)
        } finally {
            AppText.use(Language.English)
        }
    }

    /** The platform's own text is English and says nothing the reader can act on. */
    @Test
    fun `a restore that fails shows the copy and not the exception text`() = runTest {
        val viewModel = OnboardingViewModel(onboarding, photoAccess, restoreSteps = RestoreDriver(FakeArchive(fails = IllegalStateException("database is locked"))), files = FakeFiles())

        viewModel.restore()
        runCurrent()

        assertEquals(AppText.copy.onboarding.restoreFailed, viewModel.restoreProblem.value)
        assertFalse(viewModel.isRestoring.value)
    }

    @Test
    fun `a file the archive refuses keeps the refusal copy`() = runTest {
        val refusal = BackupUnreadable(BackupProblem.NotReadable)
        val viewModel = OnboardingViewModel(onboarding, photoAccess, restoreSteps = RestoreDriver(FakeArchive(fails = refusal)), files = FakeFiles())

        viewModel.restore()
        runCurrent()

        assertEquals(AppText.copy.phrases.backupNotReadable, viewModel.restoreProblem.value)
    }

    @Test
    fun `a locked file asks for its password and the right one brings its preview`() = runTest {
        val viewModel = lockedRestore()
        viewModel.restore()
        runCurrent()
        assertEquals(RestoreStep.NeedsPassword(), viewModel.needsPassword.value)
        assertNull(viewModel.restorePreview.value)

        viewModel.unlockRestore("correct horse")
        runCurrent()

        assertNull(viewModel.needsPassword.value)
        assertEquals("No transactions", viewModel.restorePreview.value)
        assertFalse(onboarding.isFinished.value)
    }

    @Test
    fun `a wrong password asks again and leaves no line under the buttons`() = runTest {
        val viewModel = lockedRestore()
        viewModel.restore()
        runCurrent()

        viewModel.unlockRestore("not the password")
        runCurrent()

        assertEquals(RestoreStep.NeedsPassword(refused = true), viewModel.needsPassword.value)
        assertNull(viewModel.restoreProblem.value)
        assertFalse(viewModel.isRestoring.value)
    }

    @Test
    fun `cancel on the password goes back to first run`() = runTest {
        val viewModel = lockedRestore()
        viewModel.restore()
        runCurrent()

        viewModel.cancelRestore()
        runCurrent()

        assertNull(viewModel.needsPassword.value)
        assertFalse(onboarding.isFinished.value)
    }

    private fun lockedRestore() = OnboardingViewModel(
        onboarding,
        photoAccess,
        restoreSteps = RestoreDriver(FakeArchive(), work = Dispatchers.Main),
        files = FakeFiles(SealedBackup.seal("{}", "correct horse", rounds = 100_000)),
    )

    @Test
    fun `a photo dialog that throws says so and lets the reader tap again`() = runTest {
        val flaky = FlakyPhotoAccess()
        val viewModel = OnboardingViewModel(onboarding, flaky)

        viewModel.requestPhotoAccess()
        runCurrent()
        assertEquals(AppText.copy.settings.didNotWork, viewModel.restoreProblem.value)
        assertFalse(onboarding.isFinished.value)

        viewModel.requestPhotoAccess()
        runCurrent()
        assertEquals(2, flaky.asks)
        assertEquals(SlipAccess.Granted(emptyList()), viewModel.uiState.value.access)
    }

    /** Throws on the first ask, as a platform with no activity to show the dialog on would. */
    private class FlakyPhotoAccess : PhotoAccessRequest {
        var asks = 0
            private set

        override suspend fun ask() {
            asks++
            check(asks > 1) { "no activity" }
        }
    }

    private class FakeArchive(private val fails: Exception? = null, private val language: Language? = null) : LedgerArchive {
        var homeAtRestore: HomeChoice? = null

        override suspend fun export(): String = ""

        override suspend fun preview(json: String): BackupPreview = fails?.let { throw it } ?: BackupPreview(transactions = 1, oldestEpochMillis = null, groups = 0, categories = 0, subCategories = 0, shopRules = 0)

        override suspend fun restore(json: String): MergeReport {
            homeAtRestore = Home.choice.value
            return MergeReport(added = 1, alreadyHeld = 0, language = language)
        }
    }

    private class FakeFiles(private val reads: String = "{}") : LedgerFileStore {
        override suspend fun write(suggestedName: String, contents: String): String? = null

        override suspend fun read(): String = reads
    }

    @Test
    fun `a build with no home to offer sets nothing`() = runTest {
        val book = FakeHomeBook()
        val viewModel = OnboardingViewModel(onboarding, photoAccess, chooseHomeUseCase = ChooseHomeUseCase(book))

        viewModel.finish()

        assertTrue(book.chosen.isEmpty())
    }

    @Test
    fun `allowing photo access raises the dialog and does not end first run`() = runTest {
        val viewModel = viewModel()
        viewModel.requestPhotoAccess()
        runCurrent()

        assertEquals(1, photoAccess.asks)
        assertFalse(onboarding.isFinished.value)
        assertEquals(SlipAccess.Granted(emptyList()), viewModel.uiState.value.access)
    }

    /** The answer has to be in before Today is, or the first scan runs against a live dialog. */
    @Test
    fun `first run stays up while the dialog is open`() = runTest {
        photoAccess.holdOpen()

        val viewModel = viewModel()
        viewModel.requestPhotoAccess()
        runCurrent()

        assertEquals(SlipAccess.Unasked, viewModel.uiState.value.access, "the folders were read before the dialog was answered")
    }

    /**
     * A double tap on the primary button. Without the guard the second ask resolves at once against
     * the dialog already showing, which finishes first run under the reader's finger.
     */
    @Test
    fun `a second tap while the dialog is up does not raise it twice`() = runTest {
        photoAccess.holdOpen()
        val viewModel = viewModel()

        viewModel.requestPhotoAccess()
        runCurrent()
        viewModel.requestPhotoAccess()
        runCurrent()

        assertEquals(1, photoAccess.asks)

        photoAccess.answer()
        runCurrent()

        assertEquals(SlipAccess.Granted(emptyList()), viewModel.uiState.value.access)
    }

    @Test
    fun `the steps run promise then slips then goal`() = runTest {
        val viewModel = viewModel()
        assertEquals(OnboardingStep.Promise, viewModel.uiState.value.step)

        viewModel.next()
        assertEquals(OnboardingStep.Slips, viewModel.uiState.value.step)

        viewModel.skip()
        assertEquals(OnboardingStep.Goal, viewModel.uiState.value.step)
        assertFalse(onboarding.isFinished.value, "first run ended before the goal step was answered")

        viewModel.finish()
        runCurrent()
        assertTrue(onboarding.isFinished.value)
    }

    // #102

    private val book = FakePlayBook()
    private val settings = appSettings()
    private val homeToday = GetHomeTodayUseCase(FixedClock(LocalDateTime(2026, 11, 21, 12, 0).toInstant(TimeZone.of("Asia/Bangkok"))))

    private class FixedClock(private val at: Instant) : Clock {
        override fun now(): Instant = at
    }

    private fun goalViewModel() = OnboardingViewModel(
        onboarding,
        photoAccess,
        saveGoal = SaveGoalUseCase(book, homeToday),
        markWelcomed = MarkWelcomedUseCase(settings, homeToday),
    )

    @Test
    fun `allow photos on step one asks and then shows step two`() = runTest {
        val viewModel = viewModel()

        viewModel.requestPhotoAccess()
        photoAccess.answer()
        runCurrent()

        assertEquals(OnboardingStep.Slips, viewModel.uiState.value.step)
        assertEquals(2, viewModel.uiState.value.stepNumber)
    }

    @Test
    fun `by hand on step one opens Today without asking for photos`() = runTest {
        val viewModel = goalViewModel()

        viewModel.byHand()
        runCurrent()

        assertTrue(onboarding.isFinished.value)
        assertEquals(0, photoAccess.asks)
        assertTrue(book.goals.value.isEmpty())
    }

    @Test
    fun `back goes one step back and stops at the first`() = runTest {
        val viewModel = viewModel()
        viewModel.next()
        viewModel.next()
        assertEquals(OnboardingStep.Goal, viewModel.uiState.value.step)

        viewModel.back()
        assertEquals(OnboardingStep.Slips, viewModel.uiState.value.step)
        viewModel.back()
        viewModel.back()
        assertEquals(OnboardingStep.Promise, viewModel.uiState.value.step)
    }

    @Test
    fun `start my jar saves the picked goal and opens Today`() = runTest {
        val viewModel = goalViewModel()
        viewModel.next()
        viewModel.skip()
        viewModel.chooseGoal(GoalPreset.Trip)
        viewModel.setGoalAmount("฿5,000")
        assertTrue(viewModel.uiState.value.canStartJar)

        viewModel.startJar()
        runCurrent()

        val goal = book.goals.value.single()
        assertEquals(AppText.copy.onboarding.goalTrip, goal.name)
        assertEquals(Satang(500_000), goal.target)
        assertTrue(onboarding.isFinished.value)
    }

    @Test
    fun `a goal with no amount cannot start a jar`() = runTest {
        val viewModel = goalViewModel()
        viewModel.chooseGoal(GoalPreset.Cushion)
        viewModel.setGoalAmount("")

        viewModel.startJar()
        runCurrent()

        assertFalse(viewModel.uiState.value.canStartJar)
        assertFalse(onboarding.isFinished.value)
        assertTrue(book.goals.value.isEmpty())
    }

    @Test
    fun `a trip is picked from the start and a second tap keeps the pick`() = runTest {
        val viewModel = viewModel()
        assertEquals(GoalPreset.Trip, viewModel.uiState.value.goal)

        viewModel.chooseGoal(GoalPreset.SomethingNew)
        viewModel.chooseGoal(GoalPreset.SomethingNew)

        assertEquals(GoalPreset.SomethingNew, viewModel.uiState.value.goal)
    }

    @Test
    fun `a home money with a suggested goal starts on it and any other starts empty`() = runTest {
        assertEquals("12000", viewModel().uiState.value.goalAmount)

        val kyat = OnboardingViewModel(onboarding = onboarding, photoAccess = photoAccess, firstRunHome = HomeChoice(Currencies.of("MMK").toHomeMoney(), "Asia/Yangon"))
        val yen = OnboardingViewModel(onboarding = onboarding, photoAccess = photoAccess, firstRunHome = HomeChoice(Currencies.of("JPY").toHomeMoney(), "Asia/Tokyo"))

        assertEquals("1000000", kyat.uiState.value.goalAmount)
        assertEquals("", yen.uiState.value.goalAmount)
    }

    @Test
    fun `a typed jar name is what the goal saves under`() = runTest {
        val viewModel = goalViewModel()
        viewModel.chooseGoal(GoalPreset.Trip)
        viewModel.setGoalAmount("200")
        viewModel.setGoalName("  Bagan  ")

        viewModel.startJar()
        runCurrent()

        assertEquals("Bagan", book.goals.value.single().name)
    }

    @Test
    fun `skipping the goal leaves no jar and marks the day first run ended`() = runTest {
        val viewModel = goalViewModel()
        viewModel.chooseGoal(GoalPreset.Trip)
        viewModel.setGoalAmount("200")

        viewModel.finish()
        runCurrent()

        assertTrue(book.goals.value.isEmpty())
        assertEquals("2026-11-21", settings.choices.value.play.welcomedOn)
    }

    @Test
    fun `next on a later step does not go back to slips`() = runTest {
        val viewModel = viewModel()
        viewModel.next()
        viewModel.skip()
        viewModel.next()

        assertEquals(OnboardingStep.Goal, viewModel.uiState.value.step)
    }

    @Test
    fun `no folders after the dialog is a refusal with a way on`() = runTest {
        val settings = FakePhotoSettings()
        val viewModel = folderViewModel(offered = emptyList(), photoSettings = settings)
        viewModel.next()

        viewModel.requestPhotoAccess()
        runCurrent()
        assertEquals(SlipAccess.Denied, viewModel.uiState.value.access)
        assertTrue(viewModel.canOpenSettings)

        viewModel.openPhoneSettings()
        assertEquals(1, settings.opens)

        viewModel.skip()
        assertEquals(OnboardingStep.Goal, viewModel.uiState.value.step)
    }

    @Test
    fun `photos allowed on a phone with no pictures yet is not a refusal`() = runTest {
        val viewModel = folderViewModel(offered = emptyList(), photoSettings = FakePhotoSettings(photosAllowed = true))
        viewModel.next()

        viewModel.requestPhotoAccess()
        runCurrent()

        assertEquals(SlipAccess.Granted(emptyList()), viewModel.uiState.value.access)
    }

    @Test
    fun `access given in the phone settings shows on return`() = runTest {
        val catalog = FakeCatalog(emptyList())
        val viewModel = folderViewModel(catalog = catalog)
        viewModel.requestPhotoAccess()
        runCurrent()
        assertEquals(SlipAccess.Denied, viewModel.uiState.value.access)

        catalog.offers = listOf(kplus)
        viewModel.refreshAccess()
        runCurrent()

        assertEquals(SlipAccess.Granted(listOf(kplus)), viewModel.uiState.value.access)
    }

    @Test
    fun `a build without folder picking grants access and lists no folders`() = runTest {
        val viewModel = OnboardingViewModel(
            onboarding = onboarding,
            photoAccess = photoAccess,
            refreshCatalog = RefreshFolderCatalogUseCase(FakeCatalog(listOf(kplus, camera))),
            offersFolders = false,
        )

        viewModel.requestPhotoAccess()
        runCurrent()

        assertEquals(SlipAccess.Granted(emptyList()), viewModel.uiState.value.access)
        assertEquals(OnboardingStep.Slips, viewModel.uiState.value.step)
    }

    @Test
    fun `a chosen folder is watched and a second pick replaces it`() = runTest {
        val folders = FakeFolders()
        val viewModel = folderViewModel(offered = listOf(kplus, camera), folders = folders)
        viewModel.requestPhotoAccess()
        runCurrent()

        viewModel.chooseFolder(kplus.id)
        runCurrent()
        assertEquals(SlipAccess.Granted(listOf(kplus, camera), chosen = setOf(kplus.id)), viewModel.uiState.value.access)
        assertEquals(listOf(kplus.id), folders.folders.value.filter { it.watched }.map { it.id })

        viewModel.chooseFolder(camera.id)
        runCurrent()
        assertEquals(listOf(camera.id), folders.folders.value.filter { it.watched }.map { it.id })
    }

    @Test
    fun `a bank's folder is offered before the others and none is picked`() = runTest {
        val bank = DeviceFolder(id = "3", name = "SCB EASY", path = "Pictures/SCB EASY", imageCount = 2)
        val viewModel = folderViewModel(offered = listOf(camera, bank), readsOtherBanks = true)
        viewModel.requestPhotoAccess()
        runCurrent()

        assertEquals(SlipAccess.Granted(listOf(bank, camera)), viewModel.uiState.value.access)
        assertTrue(viewModel.uiState.value.readsOtherBanks)

        val switchedOff = folderViewModel(offered = listOf(camera, bank))
        switchedOff.requestPhotoAccess()
        runCurrent()
        assertFalse(switchedOff.uiState.value.readsOtherBanks)
        assertEquals(SlipAccess.Granted(listOf(camera, bank)), switchedOff.uiState.value.access)
    }

    @Test
    fun `picking another bank's folder keeps K PLUS's own watched`() = runTest {
        val folders = FakeFolders()
        val bank = DeviceFolder(id = "3", name = "SCB EASY", path = "Pictures/SCB EASY", imageCount = 2)
        val viewModel = folderViewModel(offered = listOf(kplus, camera, bank), folders = folders, readsOtherBanks = true)
        fun watched() = folders.folders.value.filter { it.watched }.map { it.id }.toSet()
        fun ticked() = listOf(kplus, camera, bank).filter(viewModel.uiState.value::isTicked).map { it.id }.toSet()
        viewModel.requestPhotoAccess()
        runCurrent()
        assertEquals(emptySet(), ticked())

        viewModel.chooseFolder(bank.id)
        runCurrent()
        assertEquals(setOf(kplus.id, bank.id), watched())
        assertEquals(watched(), ticked())

        viewModel.chooseFolder(camera.id)
        runCurrent()
        assertEquals(setOf(kplus.id, camera.id), watched())
        assertEquals(watched(), ticked())
    }

    @Test
    fun `a second tap takes a tick off and leaves the other bank's folder alone`() = runTest {
        val folders = FakeFolders()
        val bank = DeviceFolder(id = "3", name = "SCB EASY", path = "Pictures/SCB EASY", imageCount = 2)
        val viewModel = folderViewModel(offered = listOf(kplus, camera, bank), folders = folders, readsOtherBanks = true)
        fun watched() = folders.folders.value.filter { it.watched }.map { it.id }.toSet()
        fun ticked() = listOf(kplus, camera, bank).filter(viewModel.uiState.value::isTicked).map { it.id }.toSet()
        suspend fun tap(folder: DeviceFolder, expected: Set<String>) {
            viewModel.chooseFolder(folder.id)
            runCurrent()
            assertEquals(expected, watched())
            assertEquals(expected, ticked())
        }
        viewModel.requestPhotoAccess()
        runCurrent()

        tap(bank, setOf(kplus.id, bank.id))
        tap(kplus, setOf(bank.id))
        // The last one stays: with none, no slip would ever come in.
        tap(bank, setOf(bank.id))
        // K PLUS was taken off by hand, so another pick does not bring it back.
        tap(camera, setOf(camera.id))
        tap(kplus, setOf(kplus.id, camera.id))
        tap(camera, setOf(kplus.id))
    }

    @Test
    fun `a folder the list does not hold is ignored`() = runTest {
        val folders = FakeFolders()
        val viewModel = folderViewModel(offered = listOf(kplus), folders = folders)
        viewModel.requestPhotoAccess()
        runCurrent()

        viewModel.chooseFolder("gone")
        runCurrent()

        assertTrue(folders.folders.value.isEmpty())
    }

    private val kplus = DeviceFolder(id = "1", name = "K PLUS", path = "Pictures/K PLUS", imageCount = 12)
    private val camera = DeviceFolder(id = "2", name = "Camera", path = "DCIM/Camera", imageCount = 300)

    private class FakeCatalog(var offers: List<DeviceFolder>) : FolderCatalog {
        override suspend fun available(): List<DeviceFolder> = offers
    }

    private fun folderViewModel(
        offered: List<DeviceFolder> = emptyList(),
        catalog: FakeCatalog = FakeCatalog(offered),
        folders: FakeFolders = FakeFolders(),
        photoSettings: FakePhotoSettings? = null,
        readsOtherBanks: Boolean = false,
    ) = OnboardingViewModel(
        onboarding = onboarding,
        photoAccess = photoAccess,
        refreshCatalog = RefreshFolderCatalogUseCase(catalog),
        applyWatchedFolders = ApplyWatchedFoldersUseCase(folders),
        photoSettings = photoSettings,
        readsOtherBanks = readsOtherBanks,
    )

    private fun viewModel() = OnboardingViewModel(onboarding = onboarding, photoAccess = photoAccess)
}
