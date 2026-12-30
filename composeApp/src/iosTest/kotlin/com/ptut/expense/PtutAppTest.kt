package com.ptut.expense

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runComposeUiTest
import com.ptut.expense.di.AppBuild
import com.ptut.expense.di.NoRules
import com.ptut.expense.di.ReleaseSwitches
import com.ptut.expense.di.viewModelModule
import com.ptut.expense.domain.backup.LedgerArchive
import com.ptut.expense.domain.backup.MergeReport
import com.ptut.expense.domain.domainModule
import com.ptut.expense.domain.folders.FakeFolders
import com.ptut.expense.domain.folders.WatchedFolderRepository
import com.ptut.expense.domain.ledger.LedgerRepository
import com.ptut.expense.domain.ledger.SampleLedgerRepository
import com.ptut.expense.domain.play.FakePlayBook
import com.ptut.expense.domain.play.PlayBook
import com.ptut.expense.domain.rules.RuleRepository
import com.ptut.expense.domain.settings.AppChoices
import com.ptut.expense.domain.settings.AppSettings
import com.ptut.expense.domain.settings.FakeAppSettingsStore
import com.ptut.expense.domain.slip.SlipPictures
import com.ptut.expense.importer.FakeSlipSource
import com.ptut.expense.importer.FakeSlipTextReader
import com.ptut.expense.importer.InMemoryImportStore
import com.ptut.expense.importer.SlipImporter
import com.ptut.expense.importer.UnreadSlip
import com.ptut.expense.importer.UnreadSlips
import com.ptut.expense.nav.BarDestination
import com.ptut.expense.nav.LocalBarHidesOnScroll
import com.ptut.expense.onboarding.FakeOnboardingFlag
import com.ptut.expense.onboarding.FakePhotoAccessRequest
import com.ptut.expense.onboarding.FakePhotoSettings
import com.ptut.expense.onboarding.OnboardingFlag
import com.ptut.expense.platform.files.LedgerFileStore
import com.ptut.expense.platform.lock.AppLock
import com.ptut.expense.platform.lock.DeviceAuth
import com.ptut.expense.platform.photos.PhotoAccessRequest
import com.ptut.expense.platform.photos.PhotoSettings
import com.ptut.expense.platform.share.SlipPicturePicker
import com.ptut.expense.settings.NEEDS_ATTENTION
import com.ptut.expense.sync.flags.FeatureFlags
import com.ptut.expense.sync.flags.Flag
import com.ptut.expense.ui.ScreenReader
import org.koin.compose.KoinApplication
import org.koin.dsl.koinConfiguration
import org.koin.dsl.module
import org.koin.mp.KoinPlatform
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.fail

/** Darker than this is ink, not glass or its shadow. */
private const val INK = 0.3f
private const val HEALTHY = 2 * 60 * 1000L
private const val FOUR_DAYS = 4 * 24 * 60 * 60 * 1000L

@OptIn(ExperimentalTestApi::class)
class PtutAppTest {

    /**
     * `KoinApplication` is not the isolated container it reads as. Its loader starts the *global*
     * context the first time and every later composition re-attaches to that one, modules and all
     * — so without this teardown every test after the first runs against the first test's graph,
     * including the ledger the add-sheet test wrote a row into.
     */
    @AfterTest
    fun stopKoinSoTheNextTestGetsItsOwnGraph() {
        if (KoinPlatform.getKoinOrNull() != null) KoinPlatform.stopKoin()
        UnreadSlips.consume()
    }

    private fun dayList() = hasScrollToNodeAction() and
        SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)

    /** The real ViewModel wiring over a populated fixture, one graph per test. */
    @Composable
    private fun TestApp(
        sinceLastImport: Long? = HEALTHY,
        firstRunAnswered: Boolean = true,
        debug: Boolean = false,
        v2: Boolean = debug,
        deviceAuth: DeviceAuth = NoDeviceAuth,
    ) = KoinApplication(
        configuration = koinConfiguration {
            modules(
                viewModelModule,
                // The ViewModels ask their use cases from here; the data underneath is this graph's own.
                domainModule,
                module {
                    single<LedgerRepository> { SampleLedgerRepository(sinceLastImport = sinceLastImport) }
                    // Settings resolves all three to draw its rows, and the release build is
                    // the one under test: a debug graph would add the slip panel below them.
                    single { AppBuild(debug = debug) }
                    single { FeatureFlags(mapOf(Flag.V2.key to v2.toString())) }
                    single { ReleaseSwitches(v2 = v2, later = debug, payMe = false) }
                    // Check slip asks which category a shop goes to.
                    single<RuleRepository> { NoRules }
                    single<WatchedFolderRepository> { FakeFolders() }
                    single<LedgerArchive> { UnusedArchive() }
                    single<LedgerFileStore> { UnusedFileStore() }
                    // Every screen but one is behind first run, so the graph answers by
                    // default for a phone that has already been through it.
                    // NFR-4 and FR-3's answers. The ledger module owns the live copy,
                    // and this graph does not load it.
                    // The evening card would put a different tree under the same test after 18:00.
                    single { AppSettings(FakeAppSettingsStore(AppChoices(moodByTimeOfDay = false))) }
                    single<OnboardingFlag> { FakeOnboardingFlag(finished = firstRunAnswered) }
                    single<PhotoAccessRequest> { FakePhotoAccessRequest() }
                    // Today's Fix reads its steps from here when photo access is limited.
                    single<PhotoSettings> { FakePhotoSettings() }
                    single<SlipPicturePicker> { SlipPicturePicker { } }
                    // The toast clock asks it; the data module that binds it is not loaded here.
                    single { ScreenReader { false } }
                    // #118: the shell provides slip pictures; these screens never load one.
                    single { SlipPictures { null } }
                    // #25: the shell asks for the lock. Off here, and no phone check to ask.
                    single<DeviceAuth> { deviceAuth }
                    single<PlayBook> { FakePlayBook() }
                    single { AppLock(enabled = { false }, nowMillis = { 0L }) }
                    // The shell sweeps evidence on start, so the graph has to answer for an
                    // importer even on a screen that never imports anything.
                    single {
                        SlipImporter(
                            source = FakeSlipSource(),
                            reader = FakeSlipTextReader(),
                            store = InMemoryImportStore(),
                        )
                    }
                },
            )
        },
    ) {
        CompositionLocalProvider(LocalBarHidesOnScroll provides false) { PtutApp() }
    }

    /**
     * #19: first run replaces sign-in, and it sits above the shell rather than inside it. The shell
     * draws the pill, so a first run that were one more destination would offer four tabs to
     * somebody who has not agreed to anything yet.
     */
    @Test
    fun firstRunDrawsNeitherThePillNorTheAddAction() = runComposeUiTest {
        setContent { TestApp(firstRunAnswered = false) }

        onNodeWithContentDescription("Allow photos").assertIsDisplayed()
        onNode(pillSlot("Reports")).assertDoesNotExist()
        onNodeWithContentDescription("Add an expense by hand").assertDoesNotExist()
    }

    /** Declining is a whole answer: NFR-2's manual path does not need the K PLUS folder. */
    @Test
    fun decliningPhotoAccessStillOpensTheLedger() = runComposeUiTest {
        setContent { TestApp(firstRunAnswered = false) }

        onNodeWithText("I'll add expenses by hand").performClick()

        onNode(pillSlot("Reports")).assertIsDisplayed()
        onNodeWithContentDescription("Add an expense by hand").assertIsDisplayed()
    }

    /** A phone with a screen lock is offered App lock once, between first run and the ledger. */
    @Test
    fun firstRunOffersAppLockAndNotNowOpensTheLedger() = runComposeUiTest {
        val phoneWithLock = object : DeviceAuth {
            override fun isAvailable() = true

            override suspend fun authenticate(reason: String) = false
        }
        setContent { TestApp(firstRunAnswered = false, deviceAuth = phoneWithLock) }

        onNodeWithText("I'll add expenses by hand").performClick()

        onNodeWithText("Lock PaiSeN?").assertIsDisplayed()
        onNode(pillSlot("Reports")).assertDoesNotExist()

        // A check that did not pass leaves the offer where it was.
        onNodeWithContentDescription("Turn on App lock").performClick()
        onNodeWithText("Lock PaiSeN?").assertIsDisplayed()

        onNodeWithText("Not now").performClick()

        onNode(pillSlot("Reports")).assertIsDisplayed()
    }

    /** #156: step one's only exit past the photo ask is by hand, and step two opens without a jump. */
    @Test
    fun stepOneHasNoSkipAndStepTwoKeepsTheBarWhereItWas() = runComposeUiTest {
        setContent { TestApp(firstRunAnswered = false) }
        onNodeWithText("Skip").assertDoesNotExist()
        val stepOneTop = onNodeWithContentDescription("Step 1 of 3").fetchSemanticsNode().boundsInRoot.top

        onNodeWithContentDescription("Allow photos").performClick()

        onNodeWithText("Skip").assertIsDisplayed()
        assertEquals(stepOneTop, onNodeWithContentDescription("Step 2 of 3").fetchSemanticsNode().boundsInRoot.top)
    }

    /** The bar draws icons only, so each tab still has to say its name and whether it is the open one. */
    @Test
    fun theBarDrawsNoNamesButReadsThemOut() = runComposeUiTest {
        setContent { TestApp() }

        listOf("Today", "Reports", "Shared", "Settings").forEach { name ->
            val tab = onNode(pillSlot(name)).assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))
            if (name == "Today") tab.assertIsSelected() else tab.assertIsNotSelected()
            val drawn = tab.captureToImage().toPixelMap()
            // Under the icon, where a name would be.
            val dark = (drawn.height * 3 / 4 until drawn.height).any { y -> (0 until drawn.width).any { x -> drawn[x, y].luminance() < INK } }
            assertFalse(dark, "$name draws its name under the icon")
        }
    }

    /**
     * The queue is deliberately not a bottom-bar destination: it is a job the app hands back
     * to the reader, so it is offered on Home where the totals it would change are visible.
     */
    @Test
    fun theQueueIsReachedFromHomeRatherThanFromTheBottomBar() = runComposeUiTest {
        setContent { TestApp() }

        val card = hasContentDescription("2 slips to check", substring = true)
        onNode(hasScrollToNodeAction()).performScrollToNode(card)
        // Through the click action: a scroll that stops as soon as the card shows leaves it under the
        // bar, which the content scrolls beneath (#155).
        onNode(card).performSemanticsAction(SemanticsActions.OnClick)

        onNodeWithText("MK Restaurant Rama 9").assertIsDisplayed()
    }

    /** A shared slip that did not read: one tap from the sheet to typing it in, with nothing lost by Later. */
    @Test
    fun aSharedSlipThatDidNotReadIsTypedInFromItsSheet() = runComposeUiTest {
        setContent { TestApp() }

        UnreadSlips.offer(UnreadSlip("q2", inThai = false))
        waitUntil { onAllNodesWithText("PaiSeN can't read this slip yet").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithContentDescription("Type it in").performClick()

        waitUntil { onAllNodesWithText("Amount not read", substring = true).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("PaiSeN can't read this slip yet").assertDoesNotExist()
    }

    @Test
    fun aSharedThaiSlipSaysHowToMakeNewOnesReadAndCanWait() = runComposeUiTest {
        setContent { TestApp() }

        UnreadSlips.offer(UnreadSlip("q2", inThai = true))
        waitUntil { onAllNodesWithText("This K PLUS slip is in Thai").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithContentDescription("Later").performClick()

        waitUntil { onAllNodesWithText("This K PLUS slip is in Thai").fetchSemanticsNodes().isEmpty() }
        onNodeWithContentDescription("Add an expense by hand").assertIsDisplayed()
    }

    /** What is half typed in Add stays in front, and the sheet comes once that is saved. */
    @Test
    fun aSharedSlipThatDidNotReadWaitsForTheAddSheet() = runComposeUiTest {
        setContent { TestApp() }

        onNodeWithContentDescription("Add an expense by hand").performClick()
        onNode(hasSetTextAction() and hasContentDescription("Amount")).performTextInput("485")
        UnreadSlips.offer(UnreadSlip("q2", inThai = false))
        waitForIdle()
        onNodeWithText("PaiSeN can't read this slip yet").assertDoesNotExist()

        onNode(hasText("Food & drink") and isSelectable()).performClick()
        onNodeWithContentDescription("Save ฿485").performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("PaiSeN can't read this slip yet").fetchSemanticsNodes().isNotEmpty() }
    }

    /** A slip being checked stays in front; the next one says it waits. */
    @Test
    fun aSecondUnreadSlipDoesNotCoverTheOneBeingTypedIn() = runComposeUiTest {
        setContent { TestApp() }

        UnreadSlips.offer(UnreadSlip("q2", inThai = false))
        waitUntil { onAllNodesWithText("PaiSeN can't read this slip yet").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithContentDescription("Type it in").performClick()
        waitUntil { onAllNodesWithText("Amount not read", substring = true).fetchSemanticsNodes().isNotEmpty() }

        UnreadSlips.offer(UnreadSlip("q1", inThai = false))
        waitUntil { onAllNodesWithText("Slip received · Waiting in To check").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("PaiSeN can't read this slip yet").assertDoesNotExist()
    }

    /**
     * FR-21: any row opens its record. Today is the first of the two entry points the spec names,
     * and the record is where the destructive step lives — nothing deletes from a list.
     */
    @Test
    fun aRowOnTodayOpensTheWholeRecord() = runComposeUiTest {
        setContent { TestApp() }

        openFirstRow()

        onNodeWithText("Purchase").assertIsDisplayed()
        onNodeWithText("From").assertIsDisplayed()
        onNodeWithContentDescription("Delete").assertIsDisplayed()
    }

    /**
     * The row's own click, not a tap: after 18:00 the evening card lands the first row under the
     * pill on this 768px window, and a tap there opened the add sheet instead.
     */
    private fun ComposeUiTest.openFirstRow() {
        onNodeWithText("Foodland Rama IV").performSemanticsAction(SemanticsActions.OnClick)
    }

    /** #155: a record is a task, so the pill steps aside for it and comes back on the list. */
    @Test
    fun thePillLeavesARecordAndComesBackOnTheList() = runComposeUiTest {
        setContent { TestApp() }

        openFirstRow()
        onNode(pillSlot("Today")).assertDoesNotExist()
        onNodeWithContentDescription("Add an expense by hand").assertDoesNotExist()

        onNodeWithContentDescription("Back").performClick()
        onNode(pillSlot("Today")).assertIsSelected()
    }

    /**
     * The second entry point the spec names, and the one #10 assumed existed. A row the reader
     * found by searching has to open the same record as a row they saw on Today.
     */
    @Test
    fun aRowOnTheLedgerOpensTheSameRecord() = runComposeUiTest {
        setContent { TestApp() }

        // History is pushed from Home's Purchases header since Shared took its pill slot (#33).
        onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Purchases"))
        // The header's own click: a tap can land on the pill, which the content scrolls beneath (#155).
        onNodeWithText("Purchases").performSemanticsAction(SemanticsActions.OnClick)
        // The Ledger has two scrollables — the day list and the filter chips — so the day list
        // is named by its axis rather than by "the one that scrolls".
        onNode(dayList()).performScrollToNode(hasText("Big C Extra"))
        onNodeWithText("Big C Extra").performClick()

        onNodeWithText("Purchase").assertIsDisplayed()
        onNodeWithText("Big C Extra").assertIsDisplayed()
        // FR-12, the line the spec calls required. This graph binds no rules, so no shop is sorted (#117).
        onNodeWithContentDescription("Delete").performClick()
        onNodeWithText("Only this one purchase is removed.", substring = true).assertIsDisplayed()
    }

    /**
     * Slice 5 end to end, the way a person meets it: FAB, amount, category, Save — and a row on
     * Today that was not there before.
     *
     * The toast is not asserted here. This harness runs `delay` on virtual time, so the 2600 ms
     * dwell elapses inside the first `waitForIdle` and the line is gone before anything can look
     * at it. `AppViewModelTest` holds that clock still, and `ToastHostTest` draws the line.
     */
    @Test
    fun savingFromTheAddSheetLeavesARowOnToday() = runComposeUiTest {
        setContent { TestApp() }

        onNodeWithContentDescription("Add an expense by hand").performClick()
        onNode(hasSetTextAction() and hasContentDescription("Amount")).performTextInput("485")
        // The chip, not Home's category tile behind the sheet, which carries the same name.
        onNode(hasText("Food & drink") and isSelectable()).performClick()
        // Named with the amount once it can save, so the key says what it writes.
        onNodeWithContentDescription("Save ฿485").performClick()

        // The sheet is gone, so the write finished: it closes on the save, not on the tap.
        onNodeWithContentDescription("Save ฿485").assertDoesNotExist()

        onNode(hasScrollToNodeAction()).performScrollToNode(hasContentDescription("฿485, spent"))
        onNodeWithContentDescription("฿485, spent").assertIsDisplayed()
        // Named by its category, so the line under it leaves the category out (#210).
        onNodeWithText("added by hand").assertIsDisplayed()
    }

    /**
     * Another currency end to end, through the shell's own wiring: the sign opens the list, a
     * currency with no rate opens the rate sheet, and the line under the amount says what it saves.
     */
    @Test
    fun aDollarAmountOnTheAddSheetSavesAtTheRateTypedInItsSheet() = runComposeUiTest {
        setContent { TestApp(debug = true) }

        onNodeWithContentDescription("Add an expense by hand").performClick()
        onNodeWithContentDescription("Currency, ฿").performClick()
        onNodeWithText("USD  $").performClick()
        onNodeWithText("Rate for USD").assertIsDisplayed()
        onNode(hasSetTextAction() and hasContentDescription("Rate, ฿ per $")).performTextInput("33.4")
        onNodeWithContentDescription("Done").performClick()

        onNode(hasSetTextAction() and hasContentDescription("Amount")).performTextInput("12.5")
        onNodeWithText("฿417.50 · ฿33.4 per $").assertIsDisplayed()
        onNode(hasText("Food & drink") and isSelectable()).performClick()
        onNodeWithContentDescription("Save ฿417.50").performClick()

        onNodeWithContentDescription("Save ฿417.50").assertDoesNotExist()
    }

    /** The save key stays lit, so a tap with no category writes nothing and says why (plan §G item 6). */
    @Test
    fun anAmountWithNoCategorySaysWhatIsMissingRatherThanRefusingSilently() = runComposeUiTest {
        setContent { TestApp() }

        onNodeWithContentDescription("Add an expense by hand").performClick()
        onNode(hasSetTextAction() and hasContentDescription("Amount")).performTextInput("485")
        // The sheet opens on the most used category; two taps on a chip leave none chosen.
        onNode(hasText("Food & drink") and isSelectable()).performClick()
        onNode(hasText("Food & drink") and isSelectable()).performClick()
        onNodeWithText("Pick a category to save this").assertIsDisplayed()

        onNodeWithContentDescription("Save").performClick()

        // Still open: nothing was written, and the line under the form still names what is missing.
        onNodeWithContentDescription("Save").assertIsDisplayed()
        onNodeWithText("Pick a category to save this").assertIsDisplayed()
    }

    /**
     * The notice's whole point, end to end: it does not drop the reader at the top of Settings,
     * it marks the lever that owns the cause. Also the only place the route argument is exercised
     * against the real navigation graph, which is where an unsupported argument type would throw.
     */
    @Test
    fun theStaleNoticeLandsOnTheLeverThatOwnsTheCause() = runComposeUiTest {
        setContent { TestApp(sinceLastImport = FOUR_DAYS) }

        onNodeWithText("Fix").performClick()

        assertMarked("Slips")
        openTopic("Slips")
        assertMarked("Background import")
        assertNotMarked("Photo folders")
    }

    /**
     * The other half of the decision. A ledger that has never imported is not a ledger that
     * stopped importing, so the notice offers a different word and a different row.
     */
    @Test
    fun anImporterThatNeverStartedLandsOnTheSourceInstead() = runComposeUiTest {
        setContent { TestApp(sinceLastImport = null) }

        onNodeWithText("Fix").performClick()

        assertMarked("Slips")
        openTopic("Slips")
        assertMarked("Photo folders")
        assertNotMarked("Background import")
    }

    /**
     * The debug menu is absent from a release build rather than hidden in one: the graph binds
     * nothing it needs unless the entry point said debug, and this is the only place that claim is
     * checked against the drawn screen. `SlipSeamModuleTest` checks the graph; a stray `if` removed
     * from the footer would pass that and still ship the panel.
     */
    @Test
    fun aReleaseBuildDrawsNoWayToInjectASlip() = runComposeUiTest {
        setContent { TestApp(sinceLastImport = null) }

        openSettings()

        onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Only shared groups sync", substring = true))
        onNodeWithText("DEBUG · INJECT A SLIP").assertDoesNotExist()
    }

    /**
     * Every Settings row draws a chevron, and a chevron over nothing reads as the app having
     * failed. Checked against the real navigation graph, which is also where a route argument the
     * navigation library cannot resolve off Android would throw.
     */
    @Test
    fun theScheduleRowOpensTheScreenThatOwnsIt() = runComposeUiTest {
        // #116: Background import is a v2 row.
        setContent { TestApp(sinceLastImport = null, v2 = true) }

        openSettings()
        openTopic("Slips")
        onNodeWithText("Background import").performClick()

        onNodeWithContentDescription("Check for slips now").assertIsDisplayed()
    }

    /** FR-19 offers no picker, so this row had no destination at all until it got a screen. */
    @Test
    fun theTimezoneRowOpensTheScreenThatExplainsIt() = runComposeUiTest {
        setContent { TestApp(sinceLastImport = null) }

        openSettings()
        openTopic("Advanced")
        onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Timezone"))
        // Through the click action: Timezone is the last row, and the scroll leaves it under the pill (#155).
        onNodeWithText("Timezone").performSemanticsAction(SemanticsActions.OnClick)

        onNodeWithText("The day you are in").assertIsDisplayed()
    }

    /** A result is the row itself, so it opens what the row opens. */
    @Test
    fun aSettingFoundBySearchOpensItsScreen() = runComposeUiTest {
        setContent { TestApp(sinceLastImport = null) }

        openSettings()
        onNodeWithContentDescription("Search settings").performTextInput("timez")
        onNodeWithText("Money").assertDoesNotExist()
        onNodeWithText("Timezone").performSemanticsAction(SemanticsActions.OnClick)

        onNodeWithText("The day you are in").assertIsDisplayed()
    }

    /**
     * The stale notice is the shortest way in, and the only one that needs no bar coordinates.
     * It is only offered on a ledger nothing has imported into, so every caller sets one up.
     */
    private fun ComposeUiTest.openSettings() {
        onNodeWithText("Fix").performClick()
        onNodeWithContentDescription("Search settings").assertIsDisplayed()
    }

    /** #101: every setting sits one tap deeper, under its topic. Search is only on Settings itself. */
    private fun ComposeUiTest.openTopic(name: String) {
        onNode(hasScrollToNodeAction()).performScrollToNode(hasText(name))
        // Through the click action: the last rows can come to rest under the pill (#155).
        onNodeWithText(name).performSemanticsAction(SemanticsActions.OnClick)
        onNodeWithContentDescription("Search settings").assertDoesNotExist()
        onNodeWithText(name).assertIsDisplayed()
    }

    private fun ComposeUiTest.assertMarked(row: String) = markedRow(row).assertExists()

    private fun ComposeUiTest.assertNotMarked(row: String) = markedRow(row).assertDoesNotExist()

    /**
     * Unmerged: the mark sits on the row's own surface, and the merged tree folds it into the
     * clickable wrapper above it — where the row's name is no longer a descendant.
     */
    private fun ComposeUiTest.markedRow(row: String) = onNode(
        SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, NEEDS_ATTENTION) and
            hasAnyDescendant(hasText(row)),
        useUnmergedTree = true,
    )

    /**
     * #106: both platforms draw one capsule, the four destinations in [BarDestination]'s order, and
     * Add on its own to the right of it. The order is worth a test because it comes from one list,
     * and the cheap way to draw chrome is to write the slots out again by hand.
     */
    @Test
    fun thePillDrawsEveryDestinationInTheOrderTheOneListGivesThem() = runComposeUiTest {
        setContent { TestApp() }

        val slots = BarDestination.entries.map { entry ->
            onAllNodes(pillSlot(entry.label)).fetchSemanticsNodes().singleOrNull()
                ?: fail("${entry.label} is not in the pill")
        }
        val add = onNodeWithContentDescription("Add an expense by hand").fetchSemanticsNode()

        assertTrue(
            slots.zipWithNext().all { (left, right) -> left.positionInRoot.x < right.positionInRoot.x },
            "the pill draws the destinations in an order BarDestination does not give",
        )
        assertTrue(
            add.positionInRoot.x > slots.last().positionInRoot.x,
            "add is not to the right of the tabs",
        )
    }
}

/** FR-22's two ends, present so Settings can be drawn. No test here taps either row. */
private class UnusedArchive : LedgerArchive {

    override suspend fun export(): String = error("This test never exports")

    override suspend fun restore(json: String): MergeReport = error("This test never imports")
}

private class UnusedFileStore : LedgerFileStore {

    override suspend fun write(suggestedName: String, contents: String): String? =
        error("This test never writes a file")

    override suspend fun read(): String? = error("This test never reads a file")
}
