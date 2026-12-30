package com.ptut.expense.home

import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.TurbineTestContext
import app.cash.turbine.test
import com.ptut.expense.ViewModelTest
import com.ptut.expense.domain.BangkokTime
import com.ptut.expense.domain.Direction
import com.ptut.expense.domain.Home
import com.ptut.expense.domain.HomeChoice
import com.ptut.expense.domain.HomeMoney
import com.ptut.expense.domain.ImportFailureKind
import com.ptut.expense.domain.ImportFix
import com.ptut.expense.domain.ImportOutcome
import com.ptut.expense.domain.ImportRun
import com.ptut.expense.domain.ImportStopReason
import com.ptut.expense.domain.MetaParts
import com.ptut.expense.domain.Provenance
import com.ptut.expense.domain.QueuedSlip
import com.ptut.expense.domain.ReviewReason
import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.SubCategory
import com.ptut.expense.domain.Transaction
import com.ptut.expense.domain.TransactionDraft
import com.ptut.expense.domain.TransactionEdit
import com.ptut.expense.domain.TransactionSource
import com.ptut.expense.domain.WeeklyTarget
import com.ptut.expense.domain.folders.FakeFolders
import com.ptut.expense.domain.folders.ObserveWatchedFoldersUseCase
import com.ptut.expense.domain.folders.WatchedFolder
import com.ptut.expense.domain.format
import com.ptut.expense.domain.ledger.LedgerRepository
import com.ptut.expense.domain.ledger.LedgerSnapshot
import com.ptut.expense.domain.ledger.ObserveImportRunsUseCase
import com.ptut.expense.domain.ledger.ObserveLastImportUseCase
import com.ptut.expense.domain.ledger.ObserveTransactionsUseCase
import com.ptut.expense.domain.play.DayMark
import com.ptut.expense.domain.play.DepositSource
import com.ptut.expense.domain.play.FakePlayBook
import com.ptut.expense.domain.play.Goal
import com.ptut.expense.domain.play.GoalDeposit
import com.ptut.expense.domain.play.ObservePlayOnUseCase
import com.ptut.expense.domain.play.ObserveTodayPlayUseCase
import com.ptut.expense.domain.play.PlayDay
import com.ptut.expense.domain.play.PlayGate
import com.ptut.expense.domain.play.StampKind
import com.ptut.expense.domain.settings.AppChoices
import com.ptut.expense.domain.settings.ObserveAppChoicesUseCase
import com.ptut.expense.domain.settings.PlayChoices
import com.ptut.expense.domain.settings.appSettings
import com.ptut.expense.domain.shared.DebtOnToday
import com.ptut.expense.domain.shared.StandingDebt
import com.ptut.expense.domain.slip.ObserveQueuedSlipsUseCase
import com.ptut.expense.domain.today.GetHomeTodayUseCase
import com.ptut.expense.domain.today.GetImportHealthUseCase
import com.ptut.expense.domain.today.NoSlips
import com.ptut.expense.domain.today.ObserveScanningUseCase
import com.ptut.expense.domain.usage.UsageCard
import com.ptut.expense.domain.usage.UsageCardAction
import com.ptut.expense.domain.usage.UsageEvent
import com.ptut.expense.domain.usage.UsageFlag
import com.ptut.expense.domain.usage.UsageKey
import com.ptut.expense.domain.usage.UsageLog
import com.ptut.expense.domain.usage.UsageValue
import com.ptut.expense.locale.AppText
import com.ptut.expense.locale.BurmeseCopy
import com.ptut.expense.locale.EnglishCopy
import com.ptut.expense.locale.Language
import com.ptut.expense.locale.NoteTone
import com.ptut.expense.locale.ThaiCopy
import com.ptut.expense.ui.ToastMessages
import com.ptut.expense.ui.ToastTone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant

class HomeViewModelTest : ViewModelTest() {

    @Test
    fun aSlipFiledWhileTodayIsUpRaisesOneToastAndTicksItsRow() = runTest {
        val toasts = ToastMessages()
        lateinit var ledger: FakeLedger
        val viewModel = viewModel(transactions = listOf(caughtSlip("old")), toasts = toasts, onLedger = { ledger = it })

        viewModel.uiState.test {
            skipItems(2)
            ledger.file(caughtSlip("new"))

            val state = awaitCaught()
            assertEquals(listOf(true, false), state.transactions.map { it.caught })
            cancelAndIgnoreRemainingEvents()
        }
        toasts.messages.test {
            assertEquals("Caught a K PLUS slip · ฿155 in Food & drink", awaitItem().text)
            expectNoEvents()
        }
    }

    @Test
    fun whatTodayAlreadyHeldRaisesNoToast() = runTest {
        val toasts = ToastMessages()
        val viewModel = viewModel(transactions = listOf(caughtSlip("old")), toasts = toasts)

        viewModel.uiState.test {
            skipItems(1)
            assertFalse((awaitItem() as HomeUiState.Success).caught)
        }
        toasts.messages.test { expectNoEvents() }
    }

    @Test
    fun aSlipTypedByHandRaisesNoToast() = runTest {
        val toasts = ToastMessages()
        lateinit var ledger: FakeLedger
        val viewModel = viewModel(transactions = emptyList(), toasts = toasts, onLedger = { ledger = it })

        viewModel.uiState.test {
            skipItems(2)
            ledger.file(caughtSlip("cash").copy(source = TransactionSource.Manual))
            assertFalse((awaitItem() as HomeUiState.Success).caught)
            cancelAndIgnoreRemainingEvents()
        }
        toasts.messages.test { expectNoEvents() }
    }

    @Test
    fun changeInTheToastAsksToEditTheCaughtSlipAndClearsItsTick() = runTest {
        val toasts = ToastMessages()
        lateinit var ledger: FakeLedger
        val viewModel = viewModel(transactions = emptyList(), toasts = toasts, onLedger = { ledger = it })

        viewModel.uiState.test {
            skipItems(2)
            ledger.file(caughtSlip("new"))
            awaitCaught()

            toasts.messages.test { assertNotNull(awaitItem().action).onAction() }

            assertFalse((awaitItem() as HomeUiState.Success).caught)
            assertEquals(TodayLink.Edit("new"), TodayLinks.pendingLink.value)
            TodayLinks.consume()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun withPlayOffTheCaughtSlipKeepsStill() = runTest {
        lateinit var ledger: FakeLedger
        val viewModel = viewModel(transactions = emptyList(), playMotion = false, onLedger = { ledger = it })

        viewModel.uiState.test {
            skipItems(2)
            ledger.file(caughtSlip("new"))
            assertFalse(awaitCaught().playMotion)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun withPlayOnTheCaughtSlipPressesAndRolls() = runTest {
        val viewModel = viewModel(transactions = emptyList(), playMotion = true)

        viewModel.uiState.test {
            skipItems(1)
            assertTrue((awaitItem() as HomeUiState.Success).playMotion)
        }
    }

    @Test
    fun theFirstWeekShowsWhatTheImportFoundUntilGotIt() = runTest {
        val due = MutableStateFlow(true)
        val viewModel = viewModel(
            transactions = listOf(caughtSlip("a"), caughtSlip("b")),
            firstFind = due,
            firstFindDone = { due.value = false },
        )

        viewModel.uiState.test {
            skipItems(1)
            val find = assertNotNull((awaitItem() as HomeUiState.Success).firstFind)
            assertEquals("We found 2 slips", find.title)
            assertEquals("฿310 this month, filed for you. No typing.", find.line)

            viewModel.firstFindSeen()
            assertNull((awaitItem() as HomeUiState.Success).firstFind)
        }
    }

    @Test
    fun theFirstFindWaitsForTheScanToRest() = runTest {
        val viewModel = viewModel(transactions = listOf(caughtSlip("a")), scanning = flowOf(true), firstFind = flowOf(true))

        viewModel.uiState.test {
            skipItems(1)
            assertNull((awaitItem() as HomeUiState.Success).firstFind)
        }
    }

    @Test
    fun theFirstSlipEverGetsTheCheerOnceInsteadOfThePlainToast() = runTest {
        val toasts = ToastMessages()
        lateinit var ledger: FakeLedger
        val viewModel = viewModel(transactions = emptyList(), toasts = toasts, firstFind = flowOf(true), onLedger = { ledger = it })

        viewModel.uiState.test {
            skipItems(2)
            ledger.file(caughtSlip("first").copy(ruleId = "lawson"))
            awaitCaught()
            ledger.file(caughtSlip("second").copy(ruleId = "lawson"))
            cancelAndIgnoreRemainingEvents()
        }
        toasts.messages.test {
            val first = awaitItem()
            assertEquals("Your first slip is in · ฿155 in Food & drink", first.text)
            assertEquals(ToastTone.Milestone, first.tone)
            assertEquals("Caught a K PLUS slip · ฿155 in Food & drink", awaitItem().text)
            expectNoEvents()
        }
    }

    @Test
    fun aFirstScanWithNoShopRulesCountsWhatWaitsInToCheck() = runTest {
        val viewModel = viewModel(
            transactions = emptyList(),
            queued = listOf(slip("q1", "Lawson", ReviewReason.NewMerchant), slip("q2", "7-Eleven", ReviewReason.NewMerchant)),
            firstFind = flowOf(true),
        )

        viewModel.uiState.test {
            skipItems(1)
            val state = awaitItem() as HomeUiState.Success
            val find = assertNotNull(state.firstFind)
            assertEquals("We found 2 slips", find.title)
            assertNull(find.line)
            assertEquals("2 need one quick check per shop. After that, slips from that shop file themselves.", find.toCheck)
            // The card leads to To check, so the plain slips card stays away.
            assertNull(state.nextStep)
        }
    }

    @Test
    fun aFirstScanWithOneSlipToCheckSaysSoForOne() = runTest {
        val viewModel = viewModel(transactions = emptyList(), queued = listOf(slip("q1", "Lawson", ReviewReason.NewMerchant)), firstFind = flowOf(true))

        viewModel.uiState.test {
            skipItems(1)
            val find = assertNotNull((awaitItem() as HomeUiState.Success).firstFind)
            assertEquals("1 needs one quick check. After that, slips from that shop file themselves.", find.toCheck)
        }
    }

    @Test
    fun aSlipConfirmedOnCheckSlipGetsNoFirstSlipCheer() = runTest {
        val toasts = ToastMessages()
        lateinit var ledger: FakeLedger
        val viewModel = viewModel(transactions = emptyList(), toasts = toasts, firstFind = flowOf(true), onLedger = { ledger = it })

        viewModel.uiState.test {
            skipItems(2)
            ledger.file(caughtSlip("checked"))
            awaitCaught()
            cancelAndIgnoreRemainingEvents()
        }
        toasts.messages.test {
            assertEquals("Caught a K PLUS slip · ฿155 in Food & drink", awaitItem().text)
            expectNoEvents()
        }
    }

    @Test
    fun anImportThatMetOnlyThaiSlipsSaysSoUntilASlipIsFiled() = runTest {
        val thai = ImportRun("r1", 0L, 1L, ImportOutcome.Success, slipsFound = 3, failureReason = null, thaiSlips = 3)

        viewModel(transactions = emptyList(), slipRun = thai).uiState.test {
            skipItems(1)
            assertTrue((awaitItem() as HomeUiState.Success).slipsInThai)
        }
        viewModel(transactions = emptyList(), slipRun = thai.copy(filed = 1)).uiState.test {
            skipItems(1)
            assertFalse((awaitItem() as HomeUiState.Success).slipsInThai)
        }
    }

    @Test
    fun notNowPutsTheThaiCardAwayForThatRunOnly() = runTest {
        val thai = ImportRun("r1", 0L, 1L, ImportOutcome.Success, slipsFound = 3, failureReason = null, thaiSlips = 3)
        val dismissed = MutableStateFlow<String?>(null)
        val viewModel = viewModel(transactions = emptyList(), slipRun = thai, thaiDismissed = dismissed, dismissThai = { dismissed.value = it })

        viewModel.uiState.test {
            skipItems(1)
            assertTrue((awaitItem() as HomeUiState.Success).slipsInThai)
            viewModel.thaiSlipsNotNow()
            assertFalse((awaitItem() as HomeUiState.Success).slipsInThai)
        }
        viewModel(transactions = emptyList(), slipRun = thai.copy(id = "r2"), thaiDismissed = flowOf("r1")).uiState.test {
            skipItems(1)
            assertTrue((awaitItem() as HomeUiState.Success).slipsInThai, "a later run of Thai slips asks again")
        }
    }

    @Test
    fun aFolderReadWithNoSlipSaysWhereItLooked() = runTest {
        noSlips().uiState.test {
            assertEquals(NoSlipsUiModel(body = "PaiSeN looked in K PLUS. If your bank app saves slips somewhere else, choose that folder.", hasHistory = false), awaitSuccess().noSlips)
        }
    }

    @Test
    fun noSlipsKeepsTheWayToHistoryOnceSomethingWasTyped() = runTest {
        noSlips(transactions = listOf(transaction(Satang(100_00), Direction.Expense))).uiState.test {
            assertEquals(true, awaitSuccess().noSlips?.hasHistory)
        }
    }

    @Test
    fun noSlipsStaysAwayWhenSwitchedOffAndWhilePicturesAreRead() = runTest {
        noSlips(help = flowOf(false)).uiState.test { assertNull(awaitSuccess().noSlips) }
        noSlips(slipsLeft = flowOf(12)).uiState.test { assertNull(awaitSuccess().noSlips) }
    }

    /** The Thai card's Not now must not turn a run that met slips into one that met none. */
    @Test
    fun noSlipsStaysAwayAfterThaiSlipsWerePutAway() = runTest {
        val thai = ImportRun("r1", 0L, 1L, ImportOutcome.Success, slipsFound = 3, failureReason = null, thaiSlips = 3)

        noSlips(slipRun = thai, thaiDismissed = flowOf("r1")).uiState.test {
            val today = awaitSuccess()
            assertFalse(today.slipsInThai)
            assertNull(today.noSlips)
        }
    }

    @Test
    fun eachNoSlipsButtonIsCountedAndNotNowPutsTheCardAway() = runTest {
        val usage = RecordedUsage()
        val help = MutableStateFlow(true)
        val viewModel = noSlips(help = help, dismiss = { help.value = false }, usage = usage)

        viewModel.uiState.test {
            assertNotNull(awaitSuccess().noSlips)
            usage.values.clear()
            viewModel.cardShown(UsageCard.NoSlips)
            viewModel.noSlipsFolder()
            viewModel.noSlipsPicture()
            assertEquals(3, usage.values.size)
            viewModel.noSlipsNotNow()
            assertNull(awaitSuccess().noSlips)
        }
        val actions = listOf(UsageCardAction.Shown, UsageCardAction.Folder, UsageCardAction.Picture, UsageCardAction.Dismiss)
        assertEquals(actions.map { cardAction(UsageCard.NoSlips, it) }, usage.values)
    }

    @Test
    fun noSlipsSaysWhichFoldersInEveryLanguage() {
        val one = NoSlips.Looked(listOf("K PLUS"))
        val two = NoSlips.Looked(listOf("K PLUS", "Screenshots"))
        val three = NoSlips.Looked(listOf("K PLUS", "Screenshots", "Download"))

        assertEquals("PaiSeN looked in K PLUS and Screenshots. If your bank app saves slips somewhere else, choose that folder.", two.body(Language.English.copy))
        assertEquals("PaiSeN looked in 3 folders. If your bank app saves slips somewhere else, choose that folder.", three.body(Language.English.copy))
        assertEquals("No folder is chosen. Choose the one where your bank app saves slips.", NoSlips.NoFolder.body(Language.English.copy))
        assertEquals("PaiSeN က K PLUS ဖိုဒါထဲမှာ ရှာပြီးပြီ။ ဘဏ်အက်ပ်က စလစ်ကို တခြားနေရာမှာ သိမ်းရင် အဲဒီဖိုဒါကို ရွေးပါ။", one.body(Language.Burmese.copy))
        assertEquals("PaiSeN က ဖိုဒါ ၃ ခုထဲမှာ ရှာပြီးပြီ။ ဘဏ်အက်ပ်က စလစ်ကို တခြားနေရာမှာ သိမ်းရင် အဲဒီဖိုဒါကို ရွေးပါ။", three.body(Language.Burmese.copy))
        assertEquals("PaiSeN ดูในโฟลเดอร์ K PLUS แล้ว ถ้าแอปธนาคารบันทึกสลิปไว้ที่อื่น ให้เลือกโฟลเดอร์นั้น", one.body(Language.Thai.copy))
        assertEquals("PaiSeN ดูใน 3 โฟลเดอร์แล้ว ถ้าแอปธนาคารบันทึกสลิปไว้ที่อื่น ให้เลือกโฟลเดอร์นั้น", three.body(Language.Thai.copy))
    }

    private fun noSlips(
        transactions: List<Transaction> = emptyList(),
        help: Flow<Boolean> = flowOf(true),
        dismiss: () -> Unit = {},
        slipsLeft: Flow<Int> = flowOf(0),
        slipRun: ImportRun? = null,
        thaiDismissed: Flow<String?> = flowOf(null),
        usage: UsageLog = UsageLog.None,
    ) = viewModel(
        transactions = transactions,
        runs = listOf(scan(ImportOutcome.Success)),
        folders = listOf(KPLUS),
        noSlipsHelp = help,
        dismissNoSlips = dismiss,
        slipsLeft = slipsLeft,
        slipRun = slipRun,
        thaiDismissed = thaiDismissed,
        usage = usage,
    )

    /** The new row lands a beat before its tick: the rows and the caught slip are two facts. */
    private suspend fun ReceiveTurbine<HomeUiState>.awaitCaught(): HomeUiState.Success {
        while (true) {
            val state = awaitItem() as HomeUiState.Success
            if (state.caught) return state
        }
    }

    private fun caughtSlip(id: String) =
        saved(id, LocalDateTime(2026, 8, 14, 11, 0).toInstant(BangkokTime).toEpochMilliseconds(), filed = 0L).copy(sourceFolder = "K PLUS")

    @Test
    fun showsTodaysNetAndTheDaysTransactions() = runTest {
        val viewModel = viewModel(
            transactions = listOf(
                transaction(Satang(450_000), Direction.Income),
                transaction(Satang(12_875), Direction.Expense),
            ),
        )

        viewModel.uiState.test {
            assertEquals(HomeUiState.Loading, awaitItem())

            val state = awaitItem() as HomeUiState.Success
            assertEquals(Satang(437_125), state.summary.net)
            assertEquals(2, state.transactions.size)
        }
    }

    @Test
    fun moneyPutAsideForAJarIsShownButNeverCountedAsSpending() = runTest {
        val viewModel = viewModel(
            transactions = listOf(
                transaction(Satang(12_875), Direction.Expense),
                transaction(Satang(50_000), Direction.Saving),
            ),
        )

        viewModel.uiState.test {
            assertEquals(HomeUiState.Loading, awaitItem())

            val state = awaitItem() as HomeUiState.Success
            assertEquals(Satang(12_875), state.summary.expense)
            assertEquals(2, state.transactions.size)
        }
    }

    /**
     * A slip confirmed today from 12 Aug belongs to 12 Aug's totals, so it is shown and not
     * counted. Before this, Home said nothing at all about a save the reader had just made.
     */
    @Test
    fun aSlipSavedTodayFromAnEarlierDayIsShownWithItsDayButNotCounted() = runTest {
        val viewModel = viewModel(
            transactions = emptyList(),
            saved = listOf(saved("lawson", occurred = at(2026, 8, 12, 19, 20), filed = at(2026, 8, 14, 11, 0))),
        )

        viewModel.uiState.test {
            assertEquals(HomeUiState.Loading, awaitItem())

            val state = awaitItem() as HomeUiState.Success
            assertEquals(listOf("lawson"), state.savedToday.map { it.id })
            assertEquals("Wed 12 Aug · Food & drink", state.savedToday.single().meta)
            assertEquals(Satang.Zero, state.summary.expense)
        }
    }

    @Test
    fun savedTodayShowsTheNewestThreeAndCountsTheRest() = runTest {
        val viewModel = viewModel(
            transactions = emptyList(),
            saved = (1..5).map { saved("s$it", occurred = at(2026, 8, 1, 9, 0), filed = at(2026, 8, 14, 9, it)) },
        )

        viewModel.uiState.test {
            assertEquals(HomeUiState.Loading, awaitItem())

            val state = awaitItem() as HomeUiState.Success
            assertEquals(listOf("s5", "s4", "s3"), state.savedToday.map { it.id })
            assertEquals(2, state.savedTodayMore)
        }
    }

    @Test
    fun flagsTheTotalWhenTheImporterHasNotRunForDays() = runTest {
        val fourDays = 4L * 24 * 60 * 60 * 1000
        val viewModel = viewModel(transactions = emptyList(), sinceLastImportMillis = fourDays)

        viewModel.uiState.test {
            assertEquals(HomeUiState.Loading, awaitItem())

            val state = awaitItem() as HomeUiState.Success
            assertEquals(ImportStatusUiModel.Broken("4 days"), state.importStatus)
        }
    }

    @Test
    fun aFreshInstallSaysNoImportHasRunRatherThanNamingASpan() = runTest {
        val viewModel = viewModel(transactions = emptyList(), sinceLastImportMillis = null)

        viewModel.uiState.test {
            assertEquals(HomeUiState.Loading, awaitItem())

            val state = awaitItem() as HomeUiState.Success
            assertEquals(ImportStatusUiModel.NeverRun, state.importStatus)
        }
    }

    @Test
    fun offersTheFixThatMatchesWhichWayTheImporterFailed() = runTest {
        val fourDays = 4L * 24 * 60 * 60 * 1000

        assertEquals(ImportFix.GrantPhotoAccess, importFixFor(sinceLastImportMillis = null))
        assertEquals(ImportFix.ResumeWatching, importFixFor(sinceLastImportMillis = fourDays))
    }

    @Test
    fun offersNothingWhileAQuietStretchIsStillPlausiblyHealthy() = runTest {
        val twoDays = 2L * 24 * 60 * 60 * 1000

        assertNull(importFixFor(sinceLastImportMillis = 0L))
        assertNull(importFixFor(sinceLastImportMillis = twoDays))
    }

    @Test
    fun aScanThatFailedWarnsAndOffersTheFixWhileTheLastImportIsStillRecent() = runTest {
        val viewModel = viewModel(
            transactions = emptyList(),
            sinceLastImportMillis = FIVE_MINUTES,
            runs = listOf(scan(ImportOutcome.Running), scan(ImportOutcome.Failure), scan(ImportOutcome.Success)),
        )

        viewModel.uiState.test {
            assertEquals(HomeUiState.Loading, awaitItem())

            val state = awaitItem() as HomeUiState.Success
            assertEquals(ImportStatusUiModel.Failing(ImportStopReason.Other(EnglishCopy.slips.importerStopped)), state.importStatus)
            assertEquals(ImportFix.AllowAllPhotos, state.importFix)
        }
    }

    @Test
    fun photoAccessTurnedOffIsNamedAndOffersTheSystemPage() = runTest {
        val viewModel = viewModel(
            transactions = emptyList(),
            sinceLastImportMillis = FIVE_MINUTES,
            runs = listOf(scan(ImportOutcome.Failure, reason = EnglishCopy.folders.androidAccessDenied)),
            folders = listOf(KPLUS),
        )

        viewModel.uiState.test {
            assertEquals(HomeUiState.Loading, awaitItem())

            val state = awaitItem() as HomeUiState.Success
            assertEquals(ImportStatusUiModel.Failing(ImportStopReason.PhotoAccessOff), state.importStatus)
            assertEquals("${EnglishCopy.home.stopAccessOff} ${EnglishCopy.home.stillCounts}", (state.importStatus as ImportStatusUiModel.Failing).body)
            assertEquals(ImportFix.AllowAllPhotos, state.importFix)
        }
    }

    @Test
    fun photoAccessOffWithNoFolderWatchedIsTheChoiceToAddByHand() = runTest {
        val viewModel = viewModel(
            transactions = emptyList(),
            sinceLastImportMillis = null,
            runs = listOf(scan(ImportOutcome.Failure, reason = EnglishCopy.folders.androidAccessDenied)),
        )

        viewModel.uiState.test {
            assertEquals(HomeUiState.Loading, awaitItem())

            val state = awaitItem() as HomeUiState.Success
            assertEquals(ImportStatusUiModel.PhotosOff, state.importStatus)
            assertEquals(ImportFix.GrantPhotoAccess, state.importFix)
        }
    }

    @Test
    fun withoutPhotoFoldersTheEmptyLinePointsNowhere() = runTest {
        val viewModel = viewModel(transactions = emptyList(), offersFolders = false)

        viewModel.uiState.test {
            assertEquals(HomeUiState.Loading, awaitItem())

            assertEquals(EnglishCopy.settings.noFolderWatched, (awaitItem() as HomeUiState.Success).watchLine)
        }
    }

    @Test
    fun aStopWrittenInAnotherLanguageIsStillRecognised() = runTest {
        val viewModel = viewModel(
            transactions = emptyList(),
            sinceLastImportMillis = FIVE_MINUTES,
            runs = listOf(scan(ImportOutcome.Failure, reason = BurmeseCopy.folders.iosAccessDenied)),
            folders = listOf(KPLUS),
        )

        viewModel.uiState.test {
            assertEquals(HomeUiState.Loading, awaitItem())

            assertEquals(ImportStatusUiModel.Failing(ImportStopReason.PhotoAccessOff), (awaitItem() as HomeUiState.Success).importStatus)
        }
    }

    @Test
    fun aJournalledKindIsReadWithoutMatchingTheSentence() = runTest {
        val viewModel = viewModel(
            transactions = emptyList(),
            sinceLastImportMillis = FIVE_MINUTES,
            runs = listOf(scan(ImportOutcome.Failure, reason = "worded in a later release", kind = ImportFailureKind.LibraryNoAnswer)),
        )

        viewModel.uiState.test {
            assertEquals(HomeUiState.Loading, awaitItem())

            assertEquals(ImportStatusUiModel.Failing(ImportStopReason.LibraryNoAnswer), (awaitItem() as HomeUiState.Success).importStatus)
        }
    }

    @Test
    fun anOtherKindKeepsItsSentenceEvenWhenItReadsLikeAccessOff() = runTest {
        val said = EnglishCopy.folders.androidAccessDenied
        val viewModel = viewModel(
            transactions = emptyList(),
            sinceLastImportMillis = FIVE_MINUTES,
            runs = listOf(scan(ImportOutcome.Failure, reason = said, kind = ImportFailureKind.Other)),
        )

        viewModel.uiState.test {
            assertEquals(HomeUiState.Loading, awaitItem())

            assertEquals(ImportStatusUiModel.Failing(ImportStopReason.Other(said)), (awaitItem() as HomeUiState.Success).importStatus)
        }
    }

    @Test
    fun aLibraryThatDidNotAnswerOffersNoFixSinceTheNextScanAsksAgain() = runTest {
        val viewModel = viewModel(
            transactions = emptyList(),
            sinceLastImportMillis = FIVE_MINUTES,
            runs = listOf(scan(ImportOutcome.Failure, reason = ThaiCopy.folders.libraryNoAnswer)),
        )

        viewModel.uiState.test {
            assertEquals(HomeUiState.Loading, awaitItem())

            val state = awaitItem() as HomeUiState.Success
            assertEquals(ImportStatusUiModel.Failing(ImportStopReason.LibraryNoAnswer), state.importStatus)
            assertNull(state.importFix)
        }
    }

    @Test
    fun anUnknownStopKeepsTheJournalsWords() = runTest {
        val viewModel = viewModel(
            transactions = emptyList(),
            sinceLastImportMillis = FIVE_MINUTES,
            runs = listOf(scan(ImportOutcome.Failure, reason = "the folder could not be read")),
        )

        viewModel.uiState.test {
            assertEquals(HomeUiState.Loading, awaitItem())

            val state = awaitItem() as HomeUiState.Success
            assertEquals(ImportStatusUiModel.Failing(ImportStopReason.Other("the folder could not be read")), state.importStatus)
            assertEquals("The folder could not be read ${EnglishCopy.home.stillCounts}", (state.importStatus as ImportStatusUiModel.Failing).body)
            assertEquals(ImportFix.AllowAllPhotos, state.importFix)
        }
    }

    @Test
    fun aRunningScanShowsPlaceholderRowsAboveTheDaysRows() = runTest {
        val viewModel = viewModel(
            transactions = listOf(transaction(Satang(12_875), Direction.Expense)),
            scanning = flowOf(true),
        )

        viewModel.uiState.test {
            assertEquals(HomeUiState.Loading, awaitItem())

            val state = awaitItem() as HomeUiState.Success
            assertEquals(2, state.placeholderRows)
            assertEquals(Satang(12_875), state.summary.expense)
        }
    }

    @Test
    fun placeholdersGoWhenTheScanEnds() = runTest {
        val scanning = MutableStateFlow(true)
        val viewModel = viewModel(transactions = listOf(transaction(Satang(12_875), Direction.Expense)), scanning = scanning)

        viewModel.uiState.test {
            assertEquals(HomeUiState.Loading, awaitItem())
            assertEquals(2, (awaitItem() as HomeUiState.Success).placeholderRows)

            scanning.value = false

            assertEquals(0, (awaitItem() as HomeUiState.Success).placeholderRows)
        }
    }

    @Test
    fun anEmptyDayKeepsItsEmptyStateWhileAScanRuns() = runTest {
        val viewModel = viewModel(transactions = emptyList(), scanning = flowOf(true))

        viewModel.uiState.test {
            assertEquals(HomeUiState.Loading, awaitItem())

            val state = awaitItem() as HomeUiState.Success
            assertTrue(state.isScanning)
            assertEquals(0, state.placeholderRows)
        }
    }

    @Test
    fun aSuccessAfterAFailedScanClearsTheWarning() = runTest {
        val viewModel = viewModel(
            transactions = emptyList(),
            sinceLastImportMillis = FIVE_MINUTES,
            runs = listOf(scan(ImportOutcome.Success), scan(ImportOutcome.Failure)),
        )

        viewModel.uiState.test {
            assertEquals(HomeUiState.Loading, awaitItem())

            val state = awaitItem() as HomeUiState.Success
            assertEquals(ImportStatusUiModel.Fresh("5 min"), state.importStatus)
            assertNull(state.importFix)
        }
    }

    @Test
    fun onlyPickedPhotosWarnsThatNewSlipsStayHiddenAndOffersTheFix() = runTest {
        val viewModel = viewModel(
            transactions = emptyList(),
            sinceLastImportMillis = FIVE_MINUTES,
            runs = listOf(scan(ImportOutcome.Success)),
            onlyPickedPhotos = { true },
        )

        viewModel.uiState.test {
            assertEquals(HomeUiState.Loading, awaitItem())

            val state = awaitItem() as HomeUiState.Success
            assertEquals(ImportStatusUiModel.OnlyPicked, state.importStatus)
            assertEquals(ImportFix.AllowAllPhotos, state.importFix)
        }
    }

    @Test
    fun mondayShowsLastWeekBesideAUsualWeekAndOpensTheCategoryThatRose() = runTest {
        val viewModel = viewModel(transactions = emptyList(), saved = weekOfSpending(), now = MONDAY_NOON, weeklyCheckIn = true)

        viewModel.uiState.test {
            assertEquals(HomeUiState.Loading, awaitItem())

            val card = assertNotNull((awaitItem() as HomeUiState.Success).weeklyCard)
            assertTrue(card.line.startsWith("Last week came to ฿500, ฿300 more than a usual week."), card.line)
            assertTrue(card.line.contains("mostly at LAWSON"), card.line)
            assertEquals("2026-11-09", card.from)
            assertEquals("2026-11-15", card.to)
            assertEquals("food", card.categoryId)
            assertEquals("trending_up", card.glyph)
        }
    }

    @Test
    fun mondaysCardSaysWhetherLastWeekStayedUnderTheTarget() = runTest {
        val viewModel = viewModel(
            transactions = emptyList(),
            saved = weekOfSpending(),
            now = MONDAY_NOON,
            weeklyCheckIn = true,
            target = WeeklyTarget("food", Satang(40_000)),
        )

        viewModel.uiState.test {
            assertEquals(HomeUiState.Loading, awaitItem())

            val line = assertNotNull((awaitItem() as HomeUiState.Success).weeklyCard).line
            assertTrue(line.endsWith("Food & drink went ฿100 past its ฿400 target."), line)
        }
    }

    @Test
    fun thePlainNoteNamesTheRiseAndOffersThatsNotRight() = runTest {
        val viewModel = viewModel(transactions = emptyList(), saved = weekOfSpending(), now = MONDAY_NOON, weeklyCheckIn = true, note = WeeklyNoteSettings(on = true))

        viewModel.uiState.test {
            assertEquals(HomeUiState.Loading, awaitItem())

            val card = assertNotNull((awaitItem() as HomeUiState.Success).weeklyCard)
            assertTrue(card.line.endsWith("Food & drink rose ฿300, mostly at LAWSON."), card.line)
            assertTrue(card.showsNotRight)
        }
    }

    @Test
    fun thePlayfulNoteSaysTheSameNumbersInItsOwnWords() = runTest {
        val viewModel = viewModel(
            transactions = emptyList(),
            saved = weekOfSpending(),
            now = MONDAY_NOON,
            weeklyCheckIn = true,
            note = WeeklyNoteSettings(on = true, tone = NoteTone.Playful),
        )

        viewModel.uiState.test {
            assertEquals(HomeUiState.Loading, awaitItem())

            val line = assertNotNull((awaitItem() as HomeUiState.Success).weeklyCard).line
            assertTrue(line.endsWith("LAWSON had a good week: Food & drink ran ฿300 above usual."), line)
        }
    }

    @Test
    fun aHiddenWeekKeepsTheCardButDropsTheNote() = runTest {
        val viewModel = viewModel(
            transactions = emptyList(),
            saved = weekOfSpending(),
            now = MONDAY_NOON,
            weeklyCheckIn = true,
            note = WeeklyNoteSettings(on = true, hiddenWeek = "2026-11-16"),
        )

        viewModel.uiState.test {
            assertEquals(HomeUiState.Loading, awaitItem())

            val card = assertNotNull((awaitItem() as HomeUiState.Success).weeklyCard)
            assertFalse(card.showsNotRight)
        }
    }

    @Test
    fun tuesdayShowsNoWeeklyCard() = runTest {
        val tuesday = LocalDateTime(2026, 11, 17, 12, 0).toInstant(BangkokTime)
        val viewModel = viewModel(transactions = emptyList(), saved = weekOfSpending(), now = tuesday, weeklyCheckIn = true)

        viewModel.uiState.test {
            assertEquals(HomeUiState.Loading, awaitItem())

            assertNull((awaitItem() as HomeUiState.Success).weeklyCard)
        }
    }

    @Test
    fun theWeeklyCardStaysAwayWithItsSwitchOff() = runTest {
        val viewModel = viewModel(transactions = emptyList(), saved = weekOfSpending(), now = MONDAY_NOON, weeklyCheckIn = false)

        viewModel.uiState.test {
            assertEquals(HomeUiState.Loading, awaitItem())

            assertNull((awaitItem() as HomeUiState.Success).weeklyCard)
        }
    }

    @Test
    fun aFailedScanOutranksOnlyPickedPhotos() = runTest {
        val viewModel = viewModel(
            transactions = emptyList(),
            sinceLastImportMillis = FIVE_MINUTES,
            runs = listOf(scan(ImportOutcome.Failure)),
            onlyPickedPhotos = { true },
        )

        viewModel.uiState.test {
            assertEquals(HomeUiState.Loading, awaitItem())

            assertEquals(ImportStatusUiModel.Failing(ImportStopReason.Other(EnglishCopy.slips.importerStopped)), (awaitItem() as HomeUiState.Success).importStatus)
        }
    }

    @Test
    fun allowingAllPhotosClearsThePickedWarningWhenTodayComesBack() = runTest {
        var picked = true
        val viewModel = viewModel(
            transactions = emptyList(),
            sinceLastImportMillis = FIVE_MINUTES,
            runs = listOf(scan(ImportOutcome.Success)),
            onlyPickedPhotos = { picked },
        )

        viewModel.uiState.test {
            assertEquals(HomeUiState.Loading, awaitItem())
            assertEquals(ImportStatusUiModel.OnlyPicked, (awaitItem() as HomeUiState.Success).importStatus)

            picked = false
            viewModel.refreshClock()

            val state = awaitItem() as HomeUiState.Success
            assertEquals(ImportStatusUiModel.Fresh("5 min"), state.importStatus)
            assertNull(state.importFix)
        }
    }

    private fun scan(outcome: ImportOutcome, reason: String? = null, kind: ImportFailureKind? = null) = ImportRun(
        id = outcome.name,
        startedAtEpochMillis = 0L,
        finishedAtEpochMillis = null,
        outcome = outcome,
        slipsFound = 0,
        failureReason = reason,
        failureKind = kind,
    )

    private suspend fun importFixFor(sinceLastImportMillis: Long?): ImportFix? {
        var fix: ImportFix? = null
        viewModel(transactions = emptyList(), sinceLastImportMillis = sinceLastImportMillis)
            .uiState.test {
                awaitItem()
                fix = (awaitItem() as HomeUiState.Success).importFix
            }
        return fix
    }

    @Test
    fun aSlipNameTheReaderCouldOnlyMakeNoiseOfShowsAsUnknown() = runTest {
        val viewModel = viewModel(
            transactions = listOf(
                Transaction(
                    id = "1",
                    occurredAtEpochMillis = LocalDateTime(2026, 8, 14, 12, 41)
                        .toInstant(BangkokTime).toEpochMilliseconds(),
                    amount = Satang(1_000),
                    direction = Direction.Expense,
                    categoryId = "groceries",
                    counterparty = "msus:quus:óiÜangönms",
                    source = TransactionSource.Scan,
                ),
            ),
        )

        viewModel.uiState.test {
            awaitItem()
            assertEquals("Unknown shop", (awaitItem() as HomeUiState.Success).transactions.single().merchant)
        }
    }

    @Test
    fun describesEachRowWellEnoughForTheListToDrawItWithoutTheDomain() = runTest {
        val viewModel = viewModel(
            transactions = listOf(
                Transaction(
                    id = "1",
                    occurredAtEpochMillis = LocalDateTime(2026, 8, 14, 18, 30)
                        .toInstant(BangkokTime).toEpochMilliseconds(),
                    amount = Satang(64_250),
                    direction = Direction.Expense,
                    categoryId = "groceries",
                    counterparty = "Foodland Rama IV",
                    source = TransactionSource.Scan,
                ),
            ),
        )

        viewModel.uiState.test {
            awaitItem()

            val row = (awaitItem() as HomeUiState.Success).transactions.single()
            assertEquals("Foodland Rama IV", row.merchant)
            assertEquals("Groceries · 18:30 · auto", row.meta)
            assertEquals(MetaParts(category = "Groceries", time = "18:30", provenance = Provenance.Auto), row.parts)
            assertEquals("฿642.50", row.amount)
            assertEquals("local_grocery_store", row.icon)
            assertEquals(Direction.Expense, row.direction)
        }
    }

    @Test
    fun aRowFiledUnderASubCategoryNamesThePairOnTheListAndInSavedToday() = runTest {
        val grocery = saved("bigc", occurred = at(2026, 8, 14, 18, 30), filed = at(2026, 8, 14, 18, 31))
            .copy(categoryId = "groceries", subCategoryId = "supermarket")
        val earlier = saved("lawson", occurred = at(2026, 8, 12, 19, 20), filed = at(2026, 8, 14, 11, 0))
            .copy(categoryId = "groceries", subCategoryId = "supermarket")
        val viewModel = viewModel(
            transactions = listOf(grocery),
            saved = listOf(earlier),
            subCategories = flowOf(listOf(Supermarket)),
        )

        viewModel.uiState.test {
            awaitItem()

            val state = awaitItem() as HomeUiState.Success
            assertEquals("Groceries › Supermarket", state.transactions.single().parts.category)
            assertEquals("Wed 12 Aug · Groceries › Supermarket", state.savedToday.single().meta)
        }
    }

    /** #115's rule for sub-categories: Home keeps its holder, so a rename has to arrive live. */
    @Test
    fun aRenamedSubCategoryReachesTheOpenScreen() = runTest {
        val grocery = saved("bigc", occurred = at(2026, 8, 14, 18, 30), filed = at(2026, 8, 14, 18, 31))
            .copy(categoryId = "groceries", subCategoryId = "supermarket")
        val subCategories = MutableStateFlow(listOf(Supermarket))
        val viewModel = viewModel(transactions = listOf(grocery), subCategories = subCategories)

        viewModel.uiState.test {
            awaitItem()
            assertEquals("Groceries › Supermarket", (awaitItem() as HomeUiState.Success).transactions.single().parts.category)

            subCategories.value = listOf(Supermarket.copy(name = "Big C"))

            assertEquals("Groceries › Big C", (awaitItem() as HomeUiState.Success).transactions.single().parts.category)
        }
    }

    @Test
    fun namesTheBangkokDayThatTheHeroTotalBelongsTo() = runTest {
        val lateOnTheFourteenth = LocalDateTime(2026, 8, 14, 23, 30).toInstant(BangkokTime)
        val viewModel = viewModel(transactions = emptyList(), now = lateOnTheFourteenth)

        viewModel.uiState.test {
            awaitItem()

            val state = awaitItem() as HomeUiState.Success
            assertEquals("Spent today · Fri 14 Aug", state.heroLabel)
        }
    }

    @Test
    fun aSlipThatMayPayAFriendBackIsNamedAsAGroupPayment() = runTest {
        val viewModel = viewModel(transactions = emptyList(), queued = listOf(slip("q1", "MR. AUNG K", ReviewReason.GroupPayment)))

        viewModel.uiState.test {
            awaitItem()

            assertEquals("One group payment", (awaitItem() as HomeUiState.Success).review?.detail)
        }
    }

    @Test
    fun slipsOfANewKindAreCountedAsThat() = runTest {
        val newKinds = listOf(slip("q1", "KOPI BAR", ReviewReason.NewKind), slip("q2", "MR. AUNG K", ReviewReason.NewKind))

        viewModel(transactions = emptyList(), queued = newKinds).uiState.test {
            assertEquals("2 new kinds of slips", awaitSuccess().review?.detail)
        }
        viewModel(transactions = emptyList(), queued = newKinds.take(1)).uiState.test {
            assertEquals("One new kind of slip", awaitSuccess().review?.detail)
        }
    }

    @Test
    fun aFirstScanWithANewKindOfSlipDoesNotPromiseThatItFilesItself() = runTest {
        val queued = listOf(slip("q1", "Lawson", ReviewReason.NewMerchant), slip("q2", "KOPI BAR", ReviewReason.NewKind))
        val viewModel = viewModel(transactions = emptyList(), queued = queued, firstFind = flowOf(true))

        viewModel.uiState.test {
            skipItems(1)
            assertEquals("2 need a quick check.", (awaitItem() as HomeUiState.Success).firstFind?.toCheck)
        }
    }

    @Test
    fun offersAWayIntoTheQueueThatSaysHowManySlipsAndWhy() = runTest {
        val viewModel = viewModel(
            transactions = emptyList(),
            queued = listOf(
                slip("q1", "MK Restaurant Rama 9", ReviewReason.NewMerchant),
                slip("q2", "PTT Station Phra Ram 2", ReviewReason.AmountUnclear),
            ),
        )

        viewModel.uiState.test {
            awaitItem()

            val review = (awaitItem() as HomeUiState.Success).review
            assertEquals("2 slips to check", review?.title)
            assertEquals("One new shop, one unreadable amount", review?.detail)
            assertNull(review?.slipId)
        }
    }

    @Test
    fun oneWaitingSlipIsOpenedDirectly() = runTest {
        val viewModel = viewModel(transactions = emptyList(), queued = listOf(slip("q1", "Cafe", ReviewReason.NewMerchant)))

        viewModel.uiState.test {
            assertEquals("q1", awaitSuccess().review?.slipId)
        }
    }

    /**
     * Three rows with nothing in the merchant column, meaning different things. A slip whose name
     * the reader missed really is unknown; a row somebody typed never had one, so its category names it (#210).
     */
    @Test
    fun aRowWithNoMerchantSaysWhichKindOfNothingItIs() = runTest {
        val viewModel = viewModel(
            transactions = listOf(
                nameless("scanned", Direction.Expense, TransactionSource.Scan),
                nameless("cash", Direction.Expense, TransactionSource.Manual).copy(categoryId = "food"),
                nameless("salary", Direction.Income, TransactionSource.Manual).copy(categoryId = "income"),
            ),
        )

        viewModel.uiState.test {
            awaitItem()

            val rows = (awaitItem() as HomeUiState.Success).transactions
                .associate { it.id to it.merchant }

            assertEquals("Unknown shop", rows["scanned"])
            assertEquals("Food & drink", rows["cash"])
            assertEquals("Income", rows["salary"])
        }
    }

    @Test
    fun aRowFromGeminiAsksToBeCheckedUntilItIsEdited() = runTest {
        val viewModel = viewModel(
            transactions = listOf(
                nameless("gemini", Direction.Expense, TransactionSource.Gemini),
                nameless("corrected", Direction.Expense, TransactionSource.Gemini).copy(editedAt = 1L),
                nameless("cash", Direction.Expense, TransactionSource.Manual),
                nameless("scanned", Direction.Expense, TransactionSource.Scan),
            ),
        )

        viewModel.uiState.test {
            awaitItem()

            val asking = (awaitItem() as HomeUiState.Success).transactions.filter { it.asksToCheck }.map { it.id }

            assertEquals(listOf("gemini"), asking)
        }
    }

    @Test
    fun aRowFromGeminiStopsAskingOnceItsDetailsWereOpened() = runTest {
        val opened = MutableStateFlow(emptySet<String>())
        val viewModel = viewModel(transactions = listOf(nameless("gemini", Direction.Expense, TransactionSource.Gemini)), openedGeminiRows = opened)

        viewModel.uiState.test {
            awaitItem()
            assertTrue((awaitItem() as HomeUiState.Success).transactions.single().asksToCheck)

            opened.value = setOf("gemini")

            assertFalse((awaitItem() as HomeUiState.Success).transactions.single().asksToCheck)
        }
    }

    /**
     * Today read the category off the row while the Ledger special-cased income, so one restored
     * income row drew two different glyphs depending on which screen you opened it from.
     */
    @Test
    fun anIncomeRowKeepsThePaymentsGlyphWhereSpendingFallsBackToUncategorised() = runTest {
        val viewModel = viewModel(
            transactions = listOf(
                nameless("salary", Direction.Income, TransactionSource.Manual),
                nameless("cash", Direction.Expense, TransactionSource.Manual),
            ),
        )

        viewModel.uiState.test {
            awaitItem()

            val icons = (awaitItem() as HomeUiState.Success).transactions
                .associate { it.id to it.icon }

            assertEquals("payments", icons["salary"])
            assertEquals("more_horiz", icons["cash"])
        }
    }

    private fun nameless(id: String, direction: Direction, source: TransactionSource) = Transaction(
        id = id,
        occurredAtEpochMillis = 0L,
        amount = Satang(48_500),
        direction = direction,
        categoryId = null,
        counterparty = null,
        source = source,
    )

    @Test
    fun aDayWhoseOnlyEntriesAreQueuedSlipsShowsTheEmptyStateNotZero() = runTest {
        val viewModel = viewModel(
            transactions = emptyList(),
            queued = listOf(
                slip("q1", "LAWSON108_P3793 THE LIVIN", ReviewReason.AmountUnclear),
                slip("q2", "SHOPEEPAY", ReviewReason.NewMerchant),
            ),
        )

        viewModel.uiState.test {
            assertEquals(HomeUiState.Loading, awaitItem())
            val state = awaitItem() as HomeUiState.Success

            // FR-20: the day has no rows, so the screen says so. A queued slip is money the app
            // refused to count, and rendering it as a zero would report a measurement it never took.
            assertEquals(emptyList(), state.transactions)
            assertEquals(0, state.summary.count)
            // The queue is still offered — the reader has something to do, just not a total to read.
            assertEquals("2 slips to check", state.review?.title)
        }
    }

    private fun slip(id: String, merchant: String, reason: ReviewReason) = QueuedSlip(
        id = id,
        merchant = merchant,
        occurredAtEpochMillis = 0L,
        note = "ref 0142K9",
        amount = if (reason == ReviewReason.AmountUnclear) null else Satang(48_500),
        reason = reason,
        capturedAtEpochMillis = 0L,
    )

    @Test
    fun theMorningCardRecapsYesterdaysSpendingAndOpensItsReceipt() = runTest {
        val yesterday = listOf(
            spent("y1", at(2026, 8, 13, 9, 0), Satang(15_500)),
            spent("y2", at(2026, 8, 13, 20, 0), Satang(15_500)),
            spent("y3", at(2026, 8, 13, 12, 0), Satang(900_000)).copy(direction = Direction.Income),
        )
        val viewModel = viewModel(transactions = emptyList(), saved = yesterday, now = bangkok(2026, 8, 14, 8), mood = true)

        viewModel.uiState.test {
            val card = assertNotNull(awaitSuccess().moodCard)
            assertEquals(EnglishCopy.home.goodMorning, card.lead)
            assertEquals(EnglishCopy.home.yesterdayCameTo("฿310", ""), card.line)
            assertEquals("wb_twilight", card.glyph)
            assertEquals("2026-08-13", card.receiptDate)
        }
    }

    @Test
    fun theEveningCardWrapsTodaysPurchases() = runTest {
        val today = listOf(spent("e1", at(2026, 8, 14, 9, 0), Satang(15_500)), spent("e2", at(2026, 8, 14, 13, 0), Satang(15_500)))
        val viewModel = viewModel(transactions = today, now = bangkok(2026, 8, 14, 19), mood = true)

        viewModel.uiState.test {
            val card = assertNotNull(awaitSuccess().moodCard)
            assertEquals(EnglishCopy.home.dayWrapped, card.lead)
            assertEquals(EnglishCopy.home.wrapLine(2, Satang(31_000).format()), card.line)
            assertEquals("2026-08-14", card.receiptDate)
        }
    }

    @Test
    fun aMorningAfterADayWithNoSpendingHasNoMoodCard() = runTest {
        val viewModel = viewModel(transactions = emptyList(), now = bangkok(2026, 8, 14, 8), mood = true)

        viewModel.uiState.test {
            assertNull(awaitSuccess().moodCard)
        }
    }

    @Test
    fun theComparedLineRisesOverAUsualFriday() = runTest {
        val fridays = listOf(
            spent("f1", at(2026, 7, 24, 12, 0), Satang(10_000)),
            spent("f2", at(2026, 7, 31, 12, 0), Satang(10_000)),
            spent("f3", at(2026, 8, 7, 12, 0), Satang(10_000)),
        )
        val today = listOf(spent("f4", at(2026, 8, 14, 10, 0), Satang(15_500)))
        val viewModel = viewModel(transactions = today, saved = fridays)

        viewModel.uiState.test {
            val compared = assertNotNull(awaitSuccess().compared)
            assertEquals("฿55 more than a usual Friday", compared.line)
            assertEquals("trending_up", compared.glyph)
        }
    }

    @Test
    fun theMonthLineSaysTheMonthSoFarAndItsPace() = runTest {
        val earlier = listOf(
            spent("j1", at(2026, 7, 1, 12, 0), Satang(30_000)),
            spent("j2", at(2026, 7, 14, 12, 0), Satang(20_000)),
            spent("j3", at(2026, 7, 20, 12, 0), Satang(90_000)),
            spent("a1", at(2026, 8, 2, 12, 0), Satang(10_000)),
        )
        val today = listOf(spent("a2", at(2026, 8, 14, 10, 0), Satang(20_000)))
        val viewModel = viewModel(transactions = today, saved = earlier)

        viewModel.uiState.test {
            val month = assertNotNull(awaitSuccess().month)
            assertEquals("฿300", month.total)
            assertEquals("฿200 less", month.note)
            assertEquals("This month ฿300, ฿200 less than your usual by this day", month.spoken)
        }
    }

    @Test
    fun theMonthLineHasNoPaceBeforeOneWholeEarlierMonth() = runTest {
        val joinedInJuly = listOf(spent("j1", at(2026, 7, 10, 12, 0), Satang(30_000)))
        val today = listOf(spent("a1", at(2026, 8, 14, 10, 0), Satang(20_000)))
        val viewModel = viewModel(transactions = today, saved = joinedInJuly)

        viewModel.uiState.test {
            val month = assertNotNull(awaitSuccess().month)
            assertEquals("฿200", month.total)
            assertNull(month.note)
        }
    }

    @Test
    fun aMonthWithNoSpendingHasNoMonthLine() = runTest {
        val july = listOf(spent("j1", at(2026, 7, 1, 12, 0), Satang(30_000)))
        val viewModel = viewModel(transactions = emptyList(), saved = july)

        viewModel.uiState.test {
            assertNull(awaitSuccess().month)
        }
    }

    /** #128: Fri 14 Aug sits in Mon 10 to Sun 16; each bar is its day against the week's biggest. */
    @Test
    fun theWeekBarsDrawEachDayOfThisWeekAgainstItsBiggestDay() = runTest {
        val earlier = listOf(
            spent("m", at(2026, 8, 10, 12, 0), Satang(10_000)),
            spent("w", at(2026, 8, 12, 12, 0), Satang(30_000)),
            spent("last", at(2026, 8, 9, 12, 0), Satang(90_000)),
        )
        val today = listOf(spent("f", at(2026, 8, 14, 10, 0), Satang(20_000)))
        val viewModel = viewModel(transactions = today, saved = earlier)

        viewModel.uiState.test {
            val bars = assertNotNull(awaitSuccess().week?.bars)
            assertEquals(listOf(1f / 3, 0f, 1f, 0f, 2f / 3, 0f, 0f), bars.map { it.share })
            assertEquals(listOf(4), bars.indices.filter { bars[it].today })
        }
    }

    @Test
    fun theFirstWeekHasNoWeekBars() = runTest {
        val book = FakePlayBook(goals = listOf(jar))
        val viewModel = viewModel(
            transactions = listOf(spent("f", at(2026, 8, 14, 10, 0), Satang(20_000))),
            play = PlayFixture(book, PlayChoices(welcomedOn = "2026-08-10")),
        )

        viewModel.uiState.test {
            assertNull(assertNotNull(awaitSuccess().week).bars)
        }
    }

    @Test
    fun openingReportsFromTheCategoryLineLogsOneReportsOpenedFromToday() = runTest {
        val usage = RecordedUsage()
        val viewModel = viewModel(transactions = emptyList(), usage = usage)

        viewModel.reportsTapped()

        assertEquals(listOf(UsageEvent.ReportsOpened to mapOf(UsageFlag.FromToday to true)), usage.logged.filter { it.first == UsageEvent.ReportsOpened })
    }

    @Test
    fun topCategoriesAreTheBiggestSpendFirst() = runTest {
        val today = listOf(
            spent("c1", at(2026, 8, 14, 9, 0), Satang(5_000)).copy(categoryId = "transport"),
            spent("c2", at(2026, 8, 14, 10, 0), Satang(50_000)).copy(categoryId = "food"),
            spent("c3", at(2026, 8, 14, 11, 0), Satang(20_000)).copy(categoryId = "groceries"),
        )
        val viewModel = viewModel(transactions = today)

        viewModel.uiState.test {
            val top = awaitSuccess().topCategories
            assertEquals(listOf("Food & drink", "Groceries", "Transport"), top.map { it.name })
            assertEquals(listOf("฿500", "฿200", "฿50"), top.map { it.amount })
        }
    }

    @Test
    fun aDebtThatStoodForDaysIsOneLineWithItsGroup() = runTest {
        viewModel(transactions = emptyList(), debt = MutableStateFlow(DebtOnToday(owedAye))).uiState.test {
            assertEquals(
                DebtLineUiModel(line = "You owe Aye ฿240", spoken = "You owe Aye 240 baht", groupName = "Flat 12", name = "Aye", letters = "Ay", groupId = "flat", fromMemberId = "me", toMemberId = "aye"),
                awaitSuccess().debt,
            )
        }
    }

    @Test
    fun aDebtNamesThePersonAsTheSharedScreensDo() = runTest {
        suspend fun lineFor(shownName: String?): String? {
            var line: String? = null
            viewModel(transactions = emptyList(), debt = MutableStateFlow(DebtOnToday(owedAye.copy(shownName = shownName)))).uiState.test { line = awaitSuccess().debt?.line }
            return line
        }

        assertEquals("You owe Aye (2) ฿240", lineFor("Aye (2)"))
        assertEquals("You owe Someone ฿240", lineFor(null))
    }

    /** #48: only baht groups are here, so the home currency has no say in the amount. */
    @Test
    fun aDebtStaysInBahtWhenTheHomeMoneyIsKyat() = runTest {
        Home.use(HomeChoice(HomeMoney("MMK", "K", 0), "Asia/Yangon"))
        try {
            viewModel(transactions = emptyList(), debt = MutableStateFlow(DebtOnToday(owedAye))).uiState.test {
                val debt = awaitSuccess().debt
                assertEquals("You owe Aye ฿240", debt?.line)
                assertEquals("You owe Aye 240 baht", debt?.spoken)
            }
        } finally {
            Home.use(HomeChoice.Default)
        }
    }

    @Test
    fun anImportProblemKeepsTheDebtLine() = runTest {
        viewModel(transactions = emptyList(), sinceLastImportMillis = 4L * 24 * 60 * 60 * 1000, debt = MutableStateFlow(DebtOnToday(owedAye))).uiState.test {
            val state = awaitSuccess()
            assertNull(state.nextStep)
            assertNotNull(state.debt)
        }
    }

    /** That slip may be the payment, and a line to pay beside it asks for the money twice. */
    @Test
    fun aWaitingSlipForTheSameMoneyHidesTheDebtLine() = runTest {
        val paid = slip("q1", "Aye Aye Mon", ReviewReason.NewMerchant).copy(amount = Satang(24_000))
        suspend fun debtBeside(slip: QueuedSlip): DebtLineUiModel? {
            var line: DebtLineUiModel? = null
            viewModel(transactions = emptyList(), queued = listOf(slip), debt = MutableStateFlow(DebtOnToday(owedAye))).uiState.test { line = awaitSuccess().debt }
            return line
        }

        assertNull(debtBeside(paid))
        assertNotNull(debtBeside(paid.copy(amount = Satang(6_000))), "another amount")
        assertNull(debtBeside(paid.copy(amount = Satang(6_000), reason = ReviewReason.GroupPayment)), "paid to someone in a group, before the debt grew")
        assertNotNull(debtBeside(paid.copy(amount = null)), "no amount read")
        assertNotNull(debtBeside(paid.copy(direction = Direction.Income)), "money in")
        assertNotNull(debtBeside(paid.copy(direction = Direction.Income, reason = ReviewReason.GroupPayment)), "a friend paying me back")
        assertNotNull(debtBeside(paid.copy(currency = "MMK")), "kyat")
    }

    @Test
    fun notNowPutsAwayTheDebtOnScreenAndCountsNoMoreThanThat() = runTest {
        val usage = RecordedUsage()
        val debt = MutableStateFlow<DebtOnToday?>(DebtOnToday(owedAye))
        val putAway = mutableListOf<StandingDebt>()
        val viewModel = viewModel(
            transactions = emptyList(),
            usage = usage,
            debt = debt,
            putDebtAway = {
                putAway += it
                debt.value = null
            },
        )

        viewModel.uiState.test {
            assertNotNull(awaitSuccess().debt)
            viewModel.debtNotNow()
            assertNull(awaitSuccess().debt)
        }

        assertEquals(listOf(owedAye), putAway)
        assertEquals(listOf(cardAction(UsageCard.GroupDebt, UsageCardAction.Dismiss)), usage.values)
    }

    @Test
    fun openingTheDebtCountsACheckAndKeepsTheLine() = runTest {
        val usage = RecordedUsage()
        val putAway = mutableListOf<StandingDebt>()
        val viewModel = viewModel(transactions = emptyList(), usage = usage, debt = MutableStateFlow(DebtOnToday(owedAye)), putDebtAway = { putAway += it })

        viewModel.uiState.test {
            awaitSuccess()
            viewModel.debtOpened()
            expectNoEvents()
        }

        assertTrue(putAway.isEmpty())
        assertEquals(listOf(cardAction(UsageCard.GroupDebt, UsageCardAction.Check)), usage.values)
    }

    @Test
    fun moneyOwedToMeSaysWhoOwesItAndWhenIAsked() = runTest {
        suspend fun lineFor(askedDaysAgo: Int?): DebtLineUiModel? {
            var line: DebtLineUiModel? = null
            viewModel(transactions = emptyList(), debt = MutableStateFlow(DebtOnToday(ayeOwesMe, askedDaysAgo))).uiState.test { line = awaitSuccess().debt }
            return line
        }

        val never = DebtLineUiModel(
            line = "Aye owes you ฿240",
            spoken = "Aye owes you 240 baht",
            groupName = "Flat 12",
            name = "Aye",
            letters = "Ay",
            groupId = "flat",
            fromMemberId = "aye",
            toMemberId = "me",
            owedToMe = true,
        )
        assertEquals(never, lineFor(askedDaysAgo = null))
        assertEquals(never.copy(asked = "Asked 3 days ago"), lineFor(askedDaysAgo = 3))
    }

    /** That slip may be Aye paying me, and asking again beside it asks for money I have. */
    @Test
    fun aWaitingSlipOfMoneyInHidesTheLineAboutMoneyOwedToMe() = runTest {
        val paidMe = slip("q1", "Aye Aye Mon", ReviewReason.NewMerchant).copy(amount = Satang(24_000), direction = Direction.Income)
        suspend fun debtBeside(slip: QueuedSlip): DebtLineUiModel? {
            var line: DebtLineUiModel? = null
            viewModel(transactions = emptyList(), queued = listOf(slip), debt = MutableStateFlow(DebtOnToday(ayeOwesMe))).uiState.test { line = awaitSuccess().debt }
            return line
        }

        assertNull(debtBeside(paidMe))
        assertNotNull(debtBeside(paidMe.copy(amount = Satang(6_000))), "another amount")
        assertNull(debtBeside(paidMe.copy(amount = Satang(6_000), reason = ReviewReason.GroupPayment)), "from someone in a group, before the debt grew")
        assertNotNull(debtBeside(paidMe.copy(direction = Direction.Expense)), "money out")
        assertNotNull(debtBeside(paidMe.copy(direction = Direction.Expense, reason = ReviewReason.GroupPayment)), "what I paid someone in a group")
    }

    @Test
    fun moneyOwedToMeIsCountedAsACardOfItsOwn() = runTest {
        val usage = RecordedUsage()
        val debt = MutableStateFlow<DebtOnToday?>(DebtOnToday(ayeOwesMe))
        val viewModel = viewModel(transactions = emptyList(), usage = usage, debt = debt, putDebtAway = { debt.value = null })

        viewModel.uiState.test {
            awaitSuccess()
            viewModel.debtOpened()
            viewModel.debtNotNow()
            assertNull(awaitSuccess().debt)
        }

        assertEquals(listOf(cardAction(UsageCard.OwedToMe, UsageCardAction.Check), cardAction(UsageCard.OwedToMe, UsageCardAction.Dismiss)), usage.values)
    }

    private fun cardAction(card: UsageCard, action: UsageCardAction): Pair<UsageEvent, Map<UsageKey, UsageValue>> =
        UsageEvent.CardAction to mapOf(UsageKey.Card to card, UsageKey.Action to action)

    private val ayeOwesMe = StandingDebt("flat", "Flat 12", "aye", "me", otherName = "Aye", shownName = "Aye", groupNames = listOf("Aung"), amount = Satang(24_000), owedToMe = true)

    private val owedAye = StandingDebt("flat", "Flat 12", "me", "aye", otherName = "Aye", shownName = "Aye", groupNames = listOf("Aung"), amount = Satang(24_000))

    @Test
    fun anImportProblemReplacesEveryNextStep() = runTest {
        val book = FakePlayBook(days = listOf(cleared(2026, 8, 12), cleared(2026, 8, 13)), goals = listOf(jar))
        val viewModel = viewModel(
            transactions = emptyList(),
            sinceLastImportMillis = 4L * 24 * 60 * 60 * 1000,
            queued = listOf(slip("q1", "Cafe", ReviewReason.NewMerchant)),
            play = PlayFixture(book),
        )

        viewModel.uiState.test {
            val state = awaitSuccess()
            assertNotNull(state.review)
            assertNotNull(state.jar)
            assertNotNull(state.play)
            assertNull(state.nextStep)
        }
    }

    @Test
    fun slipsToCheckComeBeforeTheJar() = runTest {
        val book = FakePlayBook(days = listOf(cleared(2026, 8, 12), cleared(2026, 8, 13)), goals = listOf(jar))
        val viewModel = viewModel(
            transactions = emptyList(),
            queued = listOf(slip("q1", "Cafe", ReviewReason.NewMerchant)),
            play = PlayFixture(book),
        )

        viewModel.uiState.test {
            val state = awaitSuccess()
            assertNotNull(state.jar)
            assertEquals("1 slip to check", (state.nextStep as NextStepUiModel.Slips).review.title)
        }
    }

    @Test
    fun theJarComesBeforeTheRunOnlyOnADayWithANudge() = runTest {
        val days = listOf(cleared(2026, 8, 12), cleared(2026, 8, 13))
        val nudged = viewModel(
            transactions = lightFriday,
            saved = usualFridays,
            play = PlayFixture(FakePlayBook(days = days, goals = listOf(jar))),
            now = FRIDAY_EVENING,
        )
        nudged.uiState.test {
            val state = awaitSuccess()
            assertNotNull(state.play)
            assertEquals("A trip", (state.nextStep as NextStepUiModel.Jar).jar.name)
        }
        viewModel(transactions = emptyList(), play = PlayFixture(FakePlayBook(days = days, goals = listOf(jar)))).uiState.test {
            val state = awaitSuccess()
            assertNotNull(state.jar)
            assertEquals("2 days", (state.nextStep as NextStepUiModel.Play).strip.runTitle)
        }
    }

    @Test
    fun theRunIsTheLastNextStepAndNothingShowsWithoutOne() = runTest {
        val book = FakePlayBook(days = listOf(cleared(2026, 8, 12), cleared(2026, 8, 13)))
        viewModel(transactions = emptyList(), play = PlayFixture(book)).uiState.test {
            assertEquals("2 days", (awaitSuccess().nextStep as NextStepUiModel.Play).strip.runTitle)
        }
        viewModel(transactions = emptyList()).uiState.test {
            assertNull(awaitSuccess().nextStep)
        }
    }

    @Test
    fun slipsAreTheNextStepAndTheGridShowsWeekMonthAndGoal() = runTest {
        val viewModel = viewModel(
            transactions = lightFriday,
            queued = listOf(slip("q1", "Cafe", ReviewReason.NewMerchant), slip("q2", "Shop", ReviewReason.NewMerchant)),
            play = PlayFixture(FakePlayBook(goals = listOf(jar))),
        )

        viewModel.uiState.test {
            val state = awaitSuccess()
            assertEquals("2 slips to check", assertIs<NextStepUiModel.Slips>(state.nextStep).review.title)
            assertEquals(listOf(HomeTile.Week, HomeTile.Month, HomeTile.Goal), state.tiles)
        }
    }

    /** The nudged jar keeps its own card, with its buttons. */
    @Test
    fun aNudgedJarLeavesTheGridSoTheGoalShowsOnce() = runTest {
        val viewModel = viewModel(
            transactions = lightFriday,
            saved = usualFridays,
            play = PlayFixture(FakePlayBook(goals = listOf(jar))),
            now = FRIDAY_EVENING,
        )

        viewModel.uiState.test {
            val state = awaitSuccess()
            assertIs<NextStepUiModel.Jar>(state.nextStep)
            assertEquals(listOf(HomeTile.Week, HomeTile.Month), state.tiles)
        }
    }

    @Test
    fun aGoalWithNoNudgeIsATileUnderThePlayRun() = runTest {
        val book = FakePlayBook(days = listOf(cleared(2026, 8, 12), cleared(2026, 8, 13)), goals = listOf(jar))
        viewModel(transactions = emptyList(), play = PlayFixture(book)).uiState.test {
            val state = awaitSuccess()
            assertIs<NextStepUiModel.Play>(state.nextStep)
            assertEquals(listOf(HomeTile.Goal), state.tiles)
        }
        viewModel(transactions = emptyList(), play = PlayFixture(FakePlayBook(goals = listOf(jar)), PlayChoices(run = false))).uiState.test {
            val state = awaitSuccess()
            assertNull(state.nextStep)
            assertEquals(listOf(HomeTile.Goal), state.tiles)
        }
    }

    @Test
    fun aStoppedImportShowsNoSlipsRow() = runTest {
        val viewModel = viewModel(
            transactions = lightFriday,
            sinceLastImportMillis = 4L * 24 * 60 * 60 * 1000,
            queued = listOf(slip("q1", "Cafe", ReviewReason.NewMerchant)),
        )

        viewModel.uiState.test { assertNull(awaitSuccess().nextStep) }
    }

    /** ฿20 on this Friday, and ฿100 by last Friday. */
    @Test
    fun thisWeekStandsBesideTheSameDaysLastWeek() = runTest {
        viewModel(transactions = lightFriday, saved = usualFridays).uiState.test {
            val week = assertNotNull(awaitSuccess().week)
            assertEquals("฿20", week.total)
            assertEquals("฿80 less", week.note)
            assertEquals("This week ฿20, ฿80 less than the same days last week", week.spoken)
        }
    }

    /** Last week was before this reader had the app, so it says nothing about them, with Play on or off. */
    @Test
    fun aNewUserSeesTheWeekWithNoComparison() = runTest {
        listOf(PlayChoices(welcomedOn = "2026-08-10"), PlayChoices(on = false, welcomedOn = "2026-08-10")).forEach { choices ->
            val viewModel = viewModel(transactions = lightFriday, saved = usualFridays, play = PlayFixture(FakePlayBook(), choices))
            viewModel.uiState.test {
                val week = assertNotNull(awaitSuccess().week)
                assertNull(week.note)
                assertEquals("This week ฿20", week.spoken)
            }
        }
    }

    @Test
    fun spendingLessThanUsualIsGoodNewsAndMoreIsNot() = runTest {
        viewModel(transactions = lightFriday, saved = usualFridays).uiState.test {
            val compared = assertNotNull(awaitSuccess().compared)
            assertEquals(BadgeUiModel("▼ ฿80", good = true), compared.badge)
            assertEquals("less than a usual Friday", compared.pill)
        }
        val heavy = listOf(spent("f4", at(2026, 8, 14, 10, 0), Satang(15_000)))
        viewModel(transactions = heavy, saved = usualFridays).uiState.test {
            val compared = assertNotNull(awaitSuccess().compared)
            assertEquals(BadgeUiModel("▲ ฿50", good = false), compared.badge)
            assertEquals("more than a usual Friday", compared.pill)
        }
    }

    private suspend fun TurbineTestContext<HomeUiState>.awaitSuccess(): HomeUiState.Success {
        var state = awaitItem()
        while (state !is HomeUiState.Success) state = awaitItem()
        return state
    }

    private fun spent(id: String, occurred: Long, amount: Satang) =
        saved(id, occurred, filed = 0L).copy(amount = amount)

    private fun bangkok(year: Int, month: Int, day: Int, hour: Int): Instant =
        LocalDateTime(year, month, day, hour, 0).toInstant(BangkokTime)

    private val KPLUS = WatchedFolder(id = "kplus", name = "K PLUS", path = "Pictures/K PLUS", slipsRead = 0, checked = true)

    private fun viewModel(
        transactions: List<Transaction>,
        sinceLastImportMillis: Long? = 0L,
        queued: List<QueuedSlip> = emptyList(),
        saved: List<Transaction> = emptyList(),
        now: Instant = LocalDateTime(2026, 8, 14, 12, 0).toInstant(BangkokTime),
        subCategories: Flow<List<SubCategory>> = flowOf(emptyList()),
        runs: List<ImportRun> = emptyList(),
        onlyPickedPhotos: () -> Boolean = { false },
        weeklyCheckIn: Boolean = false,
        target: WeeklyTarget? = null,
        note: WeeklyNoteSettings = WeeklyNoteSettings(),
        scanning: Flow<Boolean> = flowOf(false),
        mood: Boolean = false,
        play: PlayFixture? = null,
        toasts: ToastMessages? = null,
        playMotion: Boolean = false,
        folders: List<WatchedFolder> = emptyList(),
        offersFolders: Boolean = true,
        usage: UsageLog = UsageLog.None,
        firstFind: Flow<Boolean> = flowOf(false),
        firstFindDone: () -> Unit = {},
        slipRun: ImportRun? = null,
        thaiDismissed: Flow<String?> = flowOf(null),
        dismissThai: (String) -> Unit = {},
        noSlipsHelp: Flow<Boolean> = flowOf(false),
        dismissNoSlips: () -> Unit = {},
        slipsLeft: Flow<Int> = flowOf(0),
        openedGeminiRows: Flow<Set<String>> = flowOf(emptySet()),
        debt: Flow<DebtOnToday?> = flowOf(null),
        putDebtAway: (StandingDebt) -> Unit = {},
        onLedger: (FakeLedger) -> Unit = {},
    ) = FakeLedger(transactions, sinceLastImportMillis, queued, all = transactions + saved, runs = runs, slipRun = slipRun).let { ledger ->
        onLedger(ledger)
        HomeViewModel(
            toasts = toasts,
            playMotion = flowOf(playMotion),
            observeTransactions = ObserveTransactionsUseCase(ledger),
            observeLastImport = ObserveLastImportUseCase(ledger),
            observeImportRuns = ObserveImportRunsUseCase(ledger),
            observeQueuedSlips = ObserveQueuedSlipsUseCase(ledger, flowOf(emptySet())),
            observeScanning = ObserveScanningUseCase(scanning, slipsLeft),
            observeWatchedFolders = ObserveWatchedFoldersUseCase(FakeFolders(folders)),
            offersFolders = offersFolders,
            subCategoryUpdates = subCategories,
            getImportHealth = GetImportHealthUseCase(onlyPickedPhotos),
            weeklyCheckIn = flowOf(weeklyCheckIn),
            moodByTimeOfDay = flowOf(mood),
            weeklyTarget = flowOf(target),
            weeklyNote = flowOf(note),
            clock = object : Clock {
                override fun now(): Instant = now
            },
            observeTodayPlay = play?.let { fixture ->
                ObserveTodayPlayUseCase(
                    playOn = ObservePlayOnUseCase(ObserveAppChoicesUseCase(appSettings(AppChoices(play = fixture.choices))), PlayGate(flagOn = true, debug = true)),
                    book = fixture.book,
                    homeToday = GetHomeTodayUseCase(
                        object : Clock {
                            override fun now(): Instant = now
                        },
                    ),
                    transactions = ObserveTransactionsUseCase(ledger),
                    clock = object : Clock {
                        override fun now(): Instant = now
                    },
                    work = Dispatchers.Unconfined,
                )
            },
            deposits = play?.book?.deposits ?: flowOf(emptyList()),
            goals = play?.book?.goals ?: flowOf(emptyList()),
            usage = usage,
            firstFind = firstFind,
            firstFindDone = firstFindDone,
            thaiSlipsDismissed = thaiDismissed,
            dismissThaiSlips = dismissThai,
            noSlipsHelp = noSlipsHelp,
            dismissNoSlips = dismissNoSlips,
            openedGeminiRows = openedGeminiRows,
            debtOnToday = { debt },
            putDebtAway = putDebtAway,
        )
    }

    private class RecordedUsage : UsageLog {
        val logged = mutableListOf<Pair<UsageEvent, Map<UsageFlag, Boolean>>>()

        /** What went with an event from the fixed lists. */
        val values = mutableListOf<Pair<UsageEvent, Map<UsageKey, UsageValue>>>()

        override fun log(event: UsageEvent, flags: Map<UsageFlag, Boolean>) {
            logged += event to flags
        }

        override fun log(event: UsageEvent, values: Map<UsageKey, UsageValue>, flags: Map<UsageFlag, Boolean>) {
            this.values += event to values
        }
    }

    /** #85: what play holds for a test, and the reader's switches. */
    private class PlayFixture(val book: FakePlayBook = FakePlayBook(), val choices: PlayChoices = PlayChoices())

    private fun cleared(year: Int, month: Int, day: Int) = PlayDay(LocalDate(year, month, day), clearedAtEpochMillis = 1L)

    // #102: first run ended Mon 10 Aug, so Fri 14 Aug is day 5 and Fri 7 Aug's start makes it day 8.

    private val jar = Goal(id = "g1", name = "A trip", target = Satang(500_000), currency = "THB", start = LocalDate(2026, 8, 10), createdAtEpochMillis = 1L)

    @Test
    fun theFirstWeekHidesGamesAndStampsButShowsTheRun() = runTest {
        val book = FakePlayBook(days = listOf(cleared(2026, 8, 12), cleared(2026, 8, 13)), goals = listOf(jar))
        val viewModel = viewModel(transactions = emptyList(), play = PlayFixture(book, PlayChoices(welcomedOn = "2026-08-10")))

        viewModel.uiState.test {
            assertEquals(HomeUiState.Loading, awaitItem())
            val state = awaitItem() as HomeUiState.Success
            // #147: the To check streak counts from day 1.
            assertNotNull(state.play)
            assertNull(state.question)
            assertNull(state.challenge)
            assertEquals(AppText.copy.play.extras.firstWeek, state.firstWeekLine)
            assertEquals(emptyList(), state.shelf.map { it.entry })
            assertEquals("A trip", state.jar?.name)
        }
    }

    // #104: three Fridays of ฿100 make a usual Friday; Fri 14 Aug has ฿20 so far.

    private val usualFridays = listOf(
        spent("f1", at(2026, 7, 24, 12, 0), Satang(10_000)),
        spent("f2", at(2026, 7, 31, 12, 0), Satang(10_000)),
        spent("f3", at(2026, 8, 7, 12, 0), Satang(10_000)),
    )
    private val AFTER_NOON = LocalDateTime(2026, 8, 14, 12, 5).toInstant(BangkokTime).toEpochMilliseconds()
    private val FRIDAY_EVENING = LocalDateTime(2026, 8, 14, 20, 0).toInstant(BangkokTime)
    private val lightFriday = listOf(spent("f4", at(2026, 8, 14, 10, 0), Satang(2_000)))

    @Test
    fun aDayUnderItsUsualOffersTheLeftoverOnOneButtonInTheEvening() = runTest {
        val book = FakePlayBook(goals = listOf(jar))
        val viewModel = viewModel(transactions = lightFriday, saved = usualFridays, play = PlayFixture(book), now = FRIDAY_EVENING)

        viewModel.uiState.test {
            val card = assertNotNull(awaitSuccess().jar)
            assertEquals("You spent ฿80 less than a usual Friday.", card.nudge)
            assertEquals("Put ฿80 in the jar", card.putIn)
            assertEquals("g1", card.goalId)
            assertEquals("Put the first money in and PaiSeN works out a weekly pace.", card.plan)
            assertEquals("Not today", card.notToday)
        }
    }

    @Test
    fun theCardNamesOnlyTheTargetAndSaysThisWeekOnceMoneyWentIn() = runTest {
        // Started weeks back, so the pace counts money from before this week too.
        val book = FakePlayBook(goals = listOf(jar.copy(start = LocalDate(2026, 7, 20))))
        viewModel(transactions = lightFriday, saved = usualFridays, play = PlayFixture(book), now = FRIDAY_EVENING).uiState.test {
            val empty = assertNotNull(awaitSuccess().jar)
            assertTrue(empty.ofTarget.startsWith("of "), empty.ofTarget)
            assertFalse(empty.ofTarget.contains("%"), empty.ofTarget)
            assertNull(empty.thisWeek)

            book.deposit(GoalDeposit("slip:b", "g1", Satang(30_000), LocalDate(2026, 7, 27), atEpochMillis = 1L, source = DepositSource.Slip, account = "••4821"))
            book.deposit(GoalDeposit("slip:a", "g1", Satang(5_000), LocalDate(2026, 8, 10), atEpochMillis = 1L, source = DepositSource.Slip, account = "••4821"))
            var card = assertNotNull(awaitSuccess().jar)
            while (card.thisWeek == null) card = assertNotNull(awaitSuccess().jar)
            assertTrue(card.thisWeek!!.endsWith("One more good day does it."), card.thisWeek)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun aMorningUnderItsUsualOffersNoLeftoverYet() = runTest {
        val book = FakePlayBook(goals = listOf(jar))
        viewModel(transactions = lightFriday, saved = usualFridays, play = PlayFixture(book)).uiState.test {
            val card = assertNotNull(awaitSuccess().jar)
            assertNull(card.putIn)
            assertNull(card.nudge)
        }
    }

    @Test
    fun onlyASlipDepositThatLandsWhileTodayIsUpRaisesTheJarToastAndSeeOpensTheJar() = runTest {
        val book = FakePlayBook(goals = listOf(jar))
        val toasts = ToastMessages()
        val viewModel = viewModel(transactions = lightFriday, saved = usualFridays, play = PlayFixture(book), toasts = toasts)

        viewModel.uiState.test {
            awaitSuccess()
            book.deposit(GoalDeposit("said", "g1", Satang(5_000), LocalDate(2026, 8, 14), atEpochMillis = AFTER_NOON, source = DepositSource.Said))
            book.deposit(GoalDeposit("restored", "g1", Satang(7_000), LocalDate(2026, 8, 1), atEpochMillis = 1L, source = DepositSource.Slip, account = "••4821"))
            book.deposit(GoalDeposit("slip:ref", "g1", Satang(22_000), LocalDate(2026, 8, 14), atEpochMillis = AFTER_NOON, source = DepositSource.Slip, account = "••4821"))
            var state = awaitSuccess()
            while (state.jar?.saved?.whole != "340") state = awaitSuccess()
            cancelAndIgnoreRemainingEvents()
        }
        toasts.messages.test {
            val toast = awaitItem()
            assertEquals("฿220 went into your A trip jar", toast.text)
            toast.action?.onAction?.invoke()
            assertEquals(TodayLink.Jar("g1"), TodayLinks.pendingLink.value)
            TodayLinks.consume()
            expectNoEvents()
        }
    }

    @Test
    fun aDayOverItsUsualOffersNoCard() = runTest {
        val heavy = listOf(spent("f4", at(2026, 8, 14, 10, 0), Satang(30_000)))
        viewModel(transactions = heavy, saved = usualFridays, play = PlayFixture(FakePlayBook(goals = listOf(jar)))).uiState.test {
            val card = assertNotNull(awaitSuccess().jar)
            assertNull(card.putIn)
        }
    }

    @Test
    fun noGoalMeansNoJarCard() = runTest {
        viewModel(transactions = lightFriday, saved = usualFridays, play = PlayFixture()).uiState.test {
            val state = awaitSuccess()
            assertNull(state.jar)
            assertEquals(true, ShelfEntry.Jar in state.shelf.map { it.entry })
        }
    }

    @Test
    fun dayEightBringsGamesAndStampsBack() = runTest {
        val book = FakePlayBook(days = listOf(cleared(2026, 8, 12), cleared(2026, 8, 13)))
        val viewModel = viewModel(transactions = emptyList(), play = PlayFixture(book, PlayChoices(welcomedOn = "2026-08-07")))

        viewModel.uiState.test {
            assertEquals(HomeUiState.Loading, awaitItem())
            val state = awaitItem() as HomeUiState.Success
            assertNotNull(state.play)
            assertNull(state.firstWeekLine)
        }
    }

    @Test
    fun theRunCardShowsTheRunTheWeekAndTheNextStep() = runTest {
        // Friday 14 Aug: Wednesday and Thursday cleared, two slips waiting today.
        val book = FakePlayBook(days = listOf(cleared(2026, 8, 12), cleared(2026, 8, 13)))
        val viewModel = viewModel(
            transactions = emptyList(),
            queued = listOf(slip("q1", "Cafe", ReviewReason.NewMerchant), slip("q2", "Shop", ReviewReason.NewMerchant)),
            play = PlayFixture(book),
        )

        viewModel.uiState.test {
            assertEquals(HomeUiState.Loading, awaitItem())
            val strip = assertNotNull((awaitItem() as HomeUiState.Success).play)
            assertEquals("2 days", strip.runTitle)
            assertEquals("Check 2 slips to make it 3 and turn over a stamp.", strip.nextLine)
            assertEquals(listOf(DayMark.Missed, DayMark.Missed, DayMark.Cleared, DayMark.Cleared, DayMark.Today, DayMark.Ahead, DayMark.Ahead), strip.dots.map { it.mark })
            assertEquals(2, strip.dots[4].waiting)
            assertNull(strip.freezes)
        }
    }

    @Test
    fun aClearedTodayOffersItsFaceDownStamp() = runTest {
        val book = FakePlayBook()
        book.markCleared(LocalDate(2026, 8, 14), atEpochMillis = 1L, stamp = StampKind.Friday)
        val viewModel = viewModel(transactions = emptyList(), play = PlayFixture(book))

        viewModel.uiState.test {
            assertEquals(HomeUiState.Loading, awaitItem())
            val strip = assertNotNull((awaitItem() as HomeUiState.Success).play)
            assertEquals("Friday:2026-08-14", strip.stampId)
            assertEquals("Tray clear today. A stamp is waiting.", strip.nextLine)
        }
    }

    @Test
    fun theCoachLineAndTheComparedLineBothShowAndPlayOffKeepsCompared() = runTest {
        val fridays = listOf(
            spent("f1", at(2026, 7, 24, 12, 0), Satang(10_000)),
            spent("f2", at(2026, 7, 31, 12, 0), Satang(10_000)),
            spent("f3", at(2026, 8, 7, 12, 0), Satang(10_000)),
        )
        val today = listOf(spent("f4", at(2026, 8, 14, 10, 0), Satang(50_000)))

        viewModel(transactions = today, saved = fridays, play = PlayFixture()).uiState.test {
            val state = awaitSuccess()
            assertEquals("Food & drink: ฿400 more than a usual Friday", state.coach?.text)
            assertEquals("food", state.coach?.categoryId)
            assertEquals("฿400 more than a usual Friday", state.compared?.line)
        }
        viewModel(transactions = today, saved = fridays, play = PlayFixture(choices = PlayChoices(on = false))).uiState.test {
            val state = awaitSuccess()
            assertNull(state.coach)
            assertNotNull(state.compared)
        }
    }

    @Test
    fun theWeeklyCardOpensLastWeeksGuessFirst() = runTest {
        // Monday 10 Aug: the card is about the week of 3 Aug, with the weeks of 20 and 27 Jul behind it.
        val earlier = listOf(
            spent("w1", at(2026, 7, 21, 12, 0), Satang(100_000)),
            spent("w2", at(2026, 7, 28, 12, 0), Satang(120_000)),
            spent("w3", at(2026, 8, 4, 12, 0), Satang(110_000)),
        )

        viewModel(transactions = emptyList(), saved = earlier, weeklyCheckIn = true, now = bangkok(2026, 8, 10, 12), play = PlayFixture()).uiState.test {
            assertEquals("2026-08-03", assertNotNull(awaitSuccess().weeklyCard).guessMonday)
        }
    }

    @Test
    fun aDayWithNoIncomeShowsNoIncomeOrNet() = runTest {
        viewModel(transactions = listOf(transaction(Satang(12_875), Direction.Expense))).uiState.test {
            assertNull(awaitSuccess().incomeLine)
        }
    }

    @Test
    fun onlyAnIncomeTodayShowsTheNetWithItsSign() = runTest {
        viewModel(
            transactions = listOf(transaction(Satang(450_000), Direction.Income), transaction(Satang(12_875), Direction.Expense)),
        ).uiState.test {
            assertEquals(IncomeLineUiModel(income = "฿4,500.00", net = "+฿4,371.25", netBelowZero = false), awaitSuccess().incomeLine)
        }
        // An older income belongs to its own day, so today shows no "Income ฿0.00".
        viewModel(
            transactions = listOf(transaction(Satang(12_875), Direction.Expense)),
            saved = listOf(spent("salary", at(2026, 8, 1, 9, 0), Satang(900_000)).copy(direction = Direction.Income)),
        ).uiState.test {
            assertNull(awaitSuccess().incomeLine)
        }
    }

    @Test
    fun mondaysWeeklyNoteStandsInForTheCoachLine() = runTest {
        val mondays = listOf(
            spent("m1", at(2026, 10, 26, 12, 0), Satang(10_000)),
            spent("m2", at(2026, 11, 2, 12, 0), Satang(10_000)),
            spent("m3", at(2026, 11, 9, 12, 0), Satang(10_000)),
        )
        val today = listOf(spent("m4", at(2026, 11, 16, 10, 0), Satang(50_000)))

        viewModel(transactions = today, saved = weekOfSpending() + mondays, now = MONDAY_NOON, weeklyCheckIn = true, play = PlayFixture()).uiState.test {
            val state = awaitSuccess()
            assertNotNull(state.weeklyCard)
            assertNull(state.coach)
            assertNotNull(state.compared)
        }
        viewModel(transactions = today, saved = weekOfSpending() + mondays, now = MONDAY_NOON, play = PlayFixture()).uiState.test {
            assertNotNull(awaitSuccess().coach)
        }
    }

    @Test
    fun theRunSwitchedOffDrawsNoRunCard() = runTest {
        val viewModel = viewModel(transactions = emptyList(), play = PlayFixture(choices = PlayChoices(run = false)))

        viewModel.uiState.test {
            assertEquals(HomeUiState.Loading, awaitItem())
            assertNull((awaitItem() as HomeUiState.Success).play)
        }
    }

    private fun transaction(amount: Satang, direction: Direction) = Transaction(
        id = "t${amount.raw}$direction",
        occurredAtEpochMillis = 0L,
        amount = amount,
        direction = direction,
        categoryId = null,
        counterparty = null,
    )

    private fun saved(id: String, occurred: Long, filed: Long) = Transaction(
        id = id,
        occurredAtEpochMillis = occurred,
        amount = Satang(15_500),
        direction = Direction.Expense,
        categoryId = "food",
        counterparty = "LAWSON108_P3793 THE LIVIN",
        source = TransactionSource.Scan,
        filedAt = filed,
    )

    /** ฿200 in each of the two weeks before last, then ฿500 last week, most of it at one shop. */
    private fun weekOfSpending() = listOf(
        saved("w1", at(2026, 10, 27, 12, 0), filed = 0L).copy(amount = Satang(20_000)),
        saved("w2", at(2026, 11, 4, 12, 0), filed = 0L).copy(amount = Satang(20_000)),
        saved("w3", at(2026, 11, 10, 12, 0), filed = 0L).copy(amount = Satang(50_000), counterparty = "LAWSON"),
    )

    private fun at(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        LocalDateTime(year, month, day, hour, minute).toInstant(BangkokTime).toEpochMilliseconds()

    private class FakeLedger(
        transactions: List<Transaction>,
        sinceLastImportMillis: Long?,
        queued: List<QueuedSlip>,
        all: List<Transaction>,
        runs: List<ImportRun>,
        slipRun: ImportRun? = null,
    ) : LedgerRepository {
        private val today = MutableStateFlow<LedgerSnapshot>(LedgerSnapshot.Rows(transactions))
        private val everything = MutableStateFlow<LedgerSnapshot>(LedgerSnapshot.Rows(all))
        override val todaysTransactions: StateFlow<LedgerSnapshot> = today
        override val allTransactions: StateFlow<LedgerSnapshot> = everything

        /** An importer filing [row] for today while the screen is up. */
        fun file(row: Transaction) {
            today.value = LedgerSnapshot.Rows(listOf(row) + (today.value as LedgerSnapshot.Rows).transactions)
            everything.value = LedgerSnapshot.Rows(listOf(row) + (everything.value as LedgerSnapshot.Rows).transactions)
        }

        override val recentTransactions: StateFlow<LedgerSnapshot> =
            MutableStateFlow(LedgerSnapshot.Rows(transactions))
        override val sinceLastImportMillis: StateFlow<Long?> =
            MutableStateFlow(sinceLastImportMillis)
        override val importRuns: StateFlow<List<ImportRun>> = MutableStateFlow(runs)
        override val lastRunWithSlips: StateFlow<ImportRun?> = MutableStateFlow(slipRun)

        override val queuedSlips: StateFlow<List<QueuedSlip>> = MutableStateFlow(queued)

        /** Today is a reader. A write reaching here would mean the screen has grown a writer. */

        /** Today never deletes, so a call here is a screen reaching past its job. */
        override suspend fun delete(transactionId: String): Unit = error("Today never deletes")

        override suspend fun restore(transaction: Transaction): Unit = error("Today never deletes")

        override suspend fun applyEdit(transactionId: String, edit: TransactionEdit): Unit =
            error("Today never edits")

        override suspend fun record(draft: TransactionDraft) = error("Today never writes")
    }
}

private val Supermarket = SubCategory("supermarket", "groceries", "Supermarket")

private const val FIVE_MINUTES = 5L * 60 * 1000

private val MONDAY_NOON = LocalDateTime(2026, 11, 16, 12, 0).toInstant(BangkokTime)
