package com.ptut.expense.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.ptut.expense.design.PtutTheme
import com.ptut.expense.domain.DEFAULT_COLOR
import com.ptut.expense.domain.Direction
import com.ptut.expense.domain.ImportFix
import com.ptut.expense.domain.MetaParts
import com.ptut.expense.domain.PeriodSummary
import com.ptut.expense.domain.Provenance
import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.formatCompactParts
import com.ptut.expense.locale.Language
import com.ptut.expense.locale.LocalCopy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class HomeViewTest {

    @Test
    fun anEmptyDaySaysSoRatherThanShowingAZeroThatLooksLikeAReading() = runComposeUiTest {
        setContent { Home(success(spent = Satang(0), transactions = emptyList())) }

        // p24 draws the headline under the illustration slot, past the fold of the test window.
        onNode(hasScrollToNodeAction()).performScrollToNode(hasText("A quiet day so far."))
        onNodeWithText("A quiet day so far.").assertIsDisplayed()
    }

    @Test
    fun theHeroIsSpokenAsAnAmountAndTheDayItCovers() = runComposeUiTest {
        setContent { Home(success(spent = Satang(93_650))) }

        onNodeWithContentDescription("Spent today · Fri 14 Aug, 936.50 baht").assertIsDisplayed()
    }

    @Test
    fun aStaleImportIsFlaggedAboveTheTotalItMakesUnreliable() = runComposeUiTest {
        setContent {
            Home(success(spent = Satang(93_650), status = ImportStatusUiModel.Stale("2 days")))
        }

        onNodeWithText("Totals below may be incomplete").assertIsDisplayed()
    }

    /** A fresh install has no span to name, so the banner must not try to print one. */
    @Test
    fun anInstallThatHasNeverImportedSaysSoWithoutNamingASpan() = runComposeUiTest {
        setContent {
            Home(success(spent = Satang.Zero, status = ImportStatusUiModel.NeverRun))
        }

        onNodeWithText("No slips imported yet").assertIsDisplayed()
    }

    /** A slip shared by hand can sit in To check by now, so the card must not say none was imported. */
    @Test
    fun photoAccessOffIsNamedInsteadOfSayingNoSlipCameIn() = runComposeUiTest {
        setContent {
            Home(success(spent = Satang.Zero, status = ImportStatusUiModel.PhotosOff, fix = ImportFix.GrantPhotoAccess))
        }

        onNodeWithText("Photo access is off").assertIsDisplayed()
        onNodeWithText("No slips imported yet").assertDoesNotExist()
        onNodeWithText("Fix").assertIsDisplayed()
    }

    @Test
    fun anInstallThatHasNeverImportedOffersTheStepThatStartsIt() = runComposeUiTest {
        var reached: ImportFix? = null
        setContent {
            Home(
                uiState = success(
                    spent = Satang.Zero,
                    status = ImportStatusUiModel.NeverRun,
                    fix = ImportFix.GrantPhotoAccess,
                ),
                onFixImport = { reached = it },
            )
        }

        onNodeWithText("Fix").performClick()
        assertEquals(ImportFix.GrantPhotoAccess, reached)
    }

    @Test
    fun anImporterThatStoppedOffersTheFixThatResumesIt() = runComposeUiTest {
        var reached: ImportFix? = null
        setContent {
            Home(
                uiState = success(
                    spent = Satang(93_650),
                    status = ImportStatusUiModel.Broken("4 days"),
                    fix = ImportFix.ResumeWatching,
                ),
                onFixImport = { reached = it },
            )
        }

        onNodeWithText("Fix").performClick()
        assertEquals(ImportFix.ResumeWatching, reached)
    }

    /** C-5. Under three days the notice states the fact and asks for nothing. */
    @Test
    fun aQuietStretchStatesTheFactWithoutOfferingAnAction() = runComposeUiTest {
        setContent {
            Home(success(spent = Satang(93_650), status = ImportStatusUiModel.Stale("2 days")))
        }

        onAllNodesWithText("Fix").assertCountEquals(0)
    }

    /** A slip confirmed today from another day is counted on its own day, so Home shows it apart. */
    @Test
    fun aRowSavedTodayShowsUnderSavedTodayWithItsOwnDay() = runComposeUiTest {
        setContent { Home(success(spent = Satang(64_250), saved = listOf(savedRow()))) }

        onNodeWithText("Saved today").assertIsDisplayed()
        onNodeWithText("Wed 12 Aug · Food & drink").assertIsDisplayed()
    }

    @Test
    fun anEmptyDayStillShowsTheReviewCardAndWhatWasSavedToday() = runComposeUiTest {
        setContent {
            Home(
                success(
                    spent = Satang.Zero,
                    transactions = emptyList(),
                    review = ReviewCardUiModel(title = "17 slips need you", detail = "Six new shops"),
                    saved = listOf(savedRow()),
                ),
            )
        }

        listOf(hasText("A quiet day so far."), hasContentDescription("17 slips need you. Six new shops"), hasText("Wed 12 Aug · Food & drink")).forEach { it ->
            onNode(hasScrollToNodeAction()).performScrollToNode(it)
            onNode(it).assertIsDisplayed()
        }
    }

    @Test
    fun theRowsSavedTodayBeyondThreeAreCountedAndOpenHistory() = runComposeUiTest {
        var openedLedger = false
        setContent {
            Home(
                uiState = success(spent = Satang(64_250), saved = listOf(savedRow()), savedMore = 2),
                onOpenLedger = { openedLedger = true },
            )
        }

        onNodeWithText("2 more in History").performClick()
        assertEquals(true, openedLedger)
    }

    @Test
    fun onlyOneCardIsTinted() = runComposeUiTest {
        var state by mutableStateOf(full())
        setContent { Home(state) }
        onAllNodesWithTag(WAITING_CARD).assertCountEquals(1)

        state = full().copy(review = null, jar = jar(nudged = true))
        onAllNodesWithTag(WAITING_CARD).assertCountEquals(1)

        state = full().copy(importStatus = ImportStatusUiModel.Broken("4 days"))
        onAllNodesWithTag(WAITING_CARD).assertCountEquals(0)
    }

    @Test
    fun aSingleLastCardFillsTheRow() = runComposeUiTest {
        setContent { Home(full().copy(review = null)) }

        onNode(hasScrollToNodeAction()).performScrollToNode(hasContentDescription("A trip, 64% full"))
        val week = onNodeWithContentDescription("This week ฿1,690").getUnclippedBoundsInRoot()
        val goal = onNodeWithContentDescription("A trip, 64% full").getUnclippedBoundsInRoot()
        assertTrue(goal.right - goal.left > (week.right - week.left) * 1.9f)
    }

    @Test
    fun oneWaitingSlipOpensItself() = runComposeUiTest {
        var opened: String? = null
        setContent { Home(full(), onOpenReview = { opened = it }) }

        onNodeWithTag(WAITING_CARD).performClick()
        assertEquals("q1", opened)
    }

    @Test
    fun theDebtLineSaysItAllAndOpensThePaymentOnce() = runComposeUiTest {
        val opened = mutableListOf<DebtLineUiModel>()
        setContent { Home(success(spent = Satang(65_500)).copy(debt = debt()), onOpenDebt = { opened += it }) }

        onNodeWithContentDescription("You owe Aye 240 baht. Flat 12").performClick()
        assertEquals(listOf(debt()), opened)
    }

    @Test
    fun notNowOnTheDebtLineOpensNoPayment() = runComposeUiTest {
        var opened = 0
        var away = 0
        setContent { Home(success(spent = Satang(65_500)).copy(debt = debt()), onOpenDebt = { opened++ }, onDebtNotNow = { away++ }) }

        onNodeWithText("Not now").performClick()
        assertEquals(0 to 1, opened to away)
    }

    /** The dot between the group and the day is for the eye; a screen reader says it aloud. */
    @Test
    fun whenILastAskedFollowsTheGroupAndIsReadWithoutTheDot() = runComposeUiTest {
        setContent { Home(success(spent = Satang(65_500)).copy(debt = debt(line = "Aye owes you ฿240", spoken = "Aye owes you 240 baht").copy(asked = "Asked 3 days ago"))) }

        onNodeWithContentDescription("Aye owes you 240 baht. Flat 12. Asked 3 days ago").assertExists()
        onNode(hasText("Flat 12 · Asked 3 days ago"), useUnmergedTree = true).assertExists()
    }

    /** The amount is the last word of the sentence, so a long name must not push it out. */
    @Test
    fun aLongNameAtTheLargestTextKeepsTheDebtsAmount() = runComposeUiTest {
        val name = "Khin".repeat(10)
        fun youOwe(language: Language) = debt(line = language.copy.shared.log.youOwePayer(name, "฿240"))
        fun owesYou(language: Language) = debt(line = language.copy.shared.repeat.owesYou(name, "฿240")).copy(asked = language.copy.shared.settle.asked(12))
        var shown by mutableStateOf(Language.English to youOwe(Language.English))
        setContent {
            PtutTheme {
                CompositionLocalProvider(LocalCopy provides shown.first.copy, LocalDensity provides Density(LocalDensity.current.density, fontScale = 2f)) {
                    Box(Modifier.width(360.dp)) { Home(success(spent = Satang(65_500)).copy(debt = shown.second)) }
                }
            }
        }

        listOf(Language.English, Language.Burmese, Language.Thai).flatMap { listOf(it to youOwe(it), it to owesYou(it)) }.forEach { next ->
            shown = next
            waitForIdle()
            val (language, debt) = next
            val spoken = listOfNotNull(debt.spoken, debt.groupName, debt.asked).joinToString(". ")
            onNode(hasScrollToNodeAction()).performScrollToNode(hasContentDescription(spoken))
            listOf(debt.line, listOfNotNull(debt.groupName, debt.asked).joinToString(" · ")).forEach { words ->
                val layouts = mutableListOf<TextLayoutResult>()
                onNode(hasText(words), useUnmergedTree = true).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
                // Not hasVisualOverflow: it is also true for a short line in a paragraph with room to spare.
                val drawn = layouts.single()
                assertTrue(!drawn.didOverflowHeight && (0 until drawn.lineCount).all { drawn.getLineRight(it) <= drawn.size.width }, "$language: \"$words\" is cut")
            }
            val row = onNodeWithContentDescription(spoken).getUnclippedBoundsInRoot()
            val away = onNodeWithText(language.copy.home.notNow).getUnclippedBoundsInRoot()
            assertTrue(row.right <= away.left && away.right <= 360.dp, "$language: the row ends at ${row.right}, Not now is ${away.left} to ${away.right}")
        }
    }

    @Test
    fun noSlipsFoundTakesTheQuietDaysPlace() = runComposeUiTest {
        val tapped = mutableListOf<String>()
        setContent {
            HomeView(
                uiState = success(spent = Satang.Zero, transactions = emptyList()).copy(noSlips = noSlips(hasHistory = false)),
                onOpenReview = {},
                onOpenLedger = { tapped += "history" },
                onAddByHand = {},
                onFixImport = {},
                onOpenTransaction = {},
                onCardShown = { tapped += "shown ${it.wire}" },
                onNoSlipsFolder = { tapped += "folder" },
                onNoSlipsPicture = { tapped += "picture" },
                onNoSlipsNotNow = { tapped += "not now" },
            )
        }

        onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Not now"))
        onNodeWithText("No slips found yet").assertExists()
        onNodeWithText("A quiet day so far.").assertDoesNotExist()
        onNodeWithText("Search all purchases in History").assertDoesNotExist()
        onNodeWithContentDescription("Choose a folder").performClick()
        onNodeWithText("Pick a slip picture").performClick()
        onNodeWithText("Not now").performClick()
        assertEquals(listOf("shown no_slips", "folder", "picture", "not now"), tapped)
    }

    /** An empty day draws no Purchases header, which is the way to what was typed on other days. */
    @Test
    fun noSlipsFoundKeepsTheWayToWhatWasTyped() = runComposeUiTest {
        setContent { Home(success(spent = Satang.Zero, transactions = emptyList()).copy(noSlips = noSlips(hasHistory = true))) }

        onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Search all purchases in History"))
        onNodeWithText("Search all purchases in History").assertExists()
    }

    @Test
    fun noSlipsFoundSitsAboveATypedPurchase() = runComposeUiTest {
        setContent { Box(Modifier.requiredHeight(2_000.dp)) { Home(success(spent = Satang(65_500)).copy(noSlips = noSlips(hasHistory = true))) } }

        val card = onNodeWithText("No slips found yet").getUnclippedBoundsInRoot()
        assertTrue(card.bottom < onNodeWithText("Purchases").getUnclippedBoundsInRoot().top)
        onNodeWithText("Search all purchases in History").assertDoesNotExist()
    }

    @Test
    fun noSlipsFoundReadsInFullAtTheLargestText() = runComposeUiTest {
        var language by mutableStateOf(Language.English)
        setContent {
            PtutTheme {
                CompositionLocalProvider(LocalCopy provides language.copy, LocalDensity provides Density(LocalDensity.current.density, fontScale = 2f)) {
                    Box(Modifier.requiredWidth(360.dp).requiredHeight(3_000.dp)) {
                        Home(success(spent = Satang.Zero, transactions = emptyList()).copy(noSlips = NoSlipsUiModel(language.copy.home.noSlipsLooked("K PLUS"), hasHistory = false)))
                    }
                }
            }
        }

        listOf(Language.English, Language.Burmese, Language.Thai).forEach { next ->
            language = next
            waitForIdle()
            val text = next.copy.home
            listOf(text.noSlipsTitle, text.noSlipsLooked("K PLUS"), text.noSlipsPicture, text.notNow).forEach { words ->
                val layouts = mutableListOf<TextLayoutResult>()
                onNode(hasText(words), useUnmergedTree = true).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
                val drawn = layouts.single()
                assertTrue((0 until drawn.lineCount).none { drawn.isLineEllipsized(it) || drawn.getLineRight(it) > drawn.size.width }, "$next: \"$words\" is cut")
            }
        }
    }

    private fun noSlips(hasHistory: Boolean) = NoSlipsUiModel(Language.English.copy.home.noSlipsLooked("K PLUS"), hasHistory)

    /** AC-8: 360 wide, text at twice its size, a six-digit day, week and month. */
    @Test
    fun sixDigitsFitInThaiAndBurmeseAtTheLargestText() = runComposeUiTest {
        var language by mutableStateOf(Language.Thai)
        val amounts = "฿345,690"
        setContent {
            PtutTheme {
                CompositionLocalProvider(LocalCopy provides language.copy, LocalDensity provides Density(LocalDensity.current.density, fontScale = 2f)) {
                    Box(Modifier.width(360.dp)) {
                        Home(full().copy(summary = summary(Satang(12_345_600)), week = MoneyTileUiModel(amounts, "฿12,210", "week"), month = MoneyTileUiModel(amounts, "฿12,210", "month")))
                    }
                }
            }
        }

        listOf(Language.Thai, Language.Burmese).forEach { next ->
            language = next
            waitForIdle()
            val amount = onNode(hasContentDescription("123,456", substring = true)).getUnclippedBoundsInRoot()
            assertTrue(amount.left >= 0.dp && amount.right <= 360.dp, "$next: the amount runs off the screen")
            listOf("week", "month").forEach { name ->
                onNode(hasScrollToNodeAction()).performScrollToNode(hasContentDescription(name))
                val card = onNodeWithContentDescription(name).getUnclippedBoundsInRoot()
                assertTrue(card.left >= 0.dp && card.right <= 360.dp, "$next: $name runs off the screen")
            }
        }
    }

    @Composable
    private fun Home(
        uiState: HomeUiState,
        onOpenReview: (String?) -> Unit = {},
        onFixImport: (ImportFix) -> Unit = {},
        onOpenTransaction: (String) -> Unit = {},
        onOpenLedger: () -> Unit = {},
        onOpenDebt: (DebtLineUiModel) -> Unit = {},
        onDebtNotNow: () -> Unit = {},
    ) = HomeView(
        uiState = uiState,
        onOpenReview = onOpenReview,
        onOpenLedger = onOpenLedger,
        onAddByHand = {},
        onFixImport = onFixImport,
        onOpenTransaction = onOpenTransaction,
        onOpenDebt = onOpenDebt,
        onDebtNotNow = onDebtNotNow,
    )

    private fun debt(line: String = "You owe Aye ฿240", spoken: String = line.replace("Aye ฿240", "Aye 240 baht")) =
        DebtLineUiModel(line = line, spoken = spoken, groupName = "Flat 12", name = "Aye", letters = "A", groupId = "flat", fromMemberId = "me", toMemberId = "aye")

    private fun success(
        spent: Satang,
        transactions: List<TransactionRowUiModel> = listOf(row()),
        status: ImportStatusUiModel = ImportStatusUiModel.Fresh("2 min"),
        fix: ImportFix? = null,
        review: ReviewCardUiModel? = null,
        saved: List<TransactionRowUiModel> = emptyList(),
        savedMore: Int = 0,
    ) = HomeUiState.Success(
        heroLabel = "Spent today · Fri 14 Aug",
        summary = summary(spent, transactions.size),
        transactions = transactions,
        importStatus = status,
        isScanning = false,
        importFix = fix,
        review = review,
        savedToday = saved,
        savedTodayMore = savedMore,
    )

    private fun summary(spent: Satang, count: Int = 1) = PeriodSummary(income = Satang.Zero, expense = spent, net = -spent, count = count)

    private fun full() = success(
        spent = Satang(65_500),
        review = ReviewCardUiModel(title = "1 slip to check", detail = "One new shop", slipId = "q1"),
    ).copy(
        week = MoneyTileUiModel("฿1,690", "฿210 less", "This week ฿1,690"),
        month = MoneyTileUiModel("฿1,230", null, "This month ฿1,230"),
        jar = jar(),
    )

    private fun jar(nudged: Boolean = false) = JarCardUiModel(
        open = ShelfItemUiModel(ShelfEntry.Jar, "Goal jar", "account_balance_wallet", "g1"),
        goalId = "g1",
        name = "A trip by October",
        saved = Satang(512_000).formatCompactParts(),
        ofTarget = "of ฿8,000",
        fraction = 0.64f,
        label = "64% full",
        percent = "64",
        goal = "A trip",
        plan = null,
        thisWeek = null,
        nudge = "You spent ฿80 less than a usual Friday.".takeIf { nudged },
        putIn = "Put ฿80 in the jar".takeIf { nudged },
    )

    private fun row() = TransactionRowUiModel(
        id = "1",
        merchant = "Foodland Rama IV",
        meta = "Groceries · 18:30 · auto",
        parts = MetaParts(category = "Groceries", time = "18:30", provenance = Provenance.Auto),
        amount = "−฿642.50",
        direction = Direction.Expense,
        icon = "local_grocery_store",
        color = DEFAULT_COLOR,
    )

    private fun savedRow() = TransactionRowUiModel(
        id = "2",
        merchant = "LAWSON108_P3793 THE LIVIN",
        meta = "Wed 12 Aug · Food & drink",
        parts = MetaParts(category = "Food & drink", time = "19:40", provenance = Provenance.Auto),
        amount = "−฿155.00",
        direction = Direction.Expense,
        icon = "restaurant",
        color = DEFAULT_COLOR,
    )
}
