package com.ptut.expense.confirm

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import com.ptut.expense.design.PtutTheme
import com.ptut.expense.domain.Category
import com.ptut.expense.domain.Direction
import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.slip.SavedCopy
import com.ptut.expense.domain.slip.SlipField
import com.ptut.expense.locale.Language
import com.ptut.expense.locale.LocalCopy
import com.ptut.expense.locale.SlipsCopy
import com.ptut.expense.ui.AmountEntry
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class ConfirmSlipViewTest {

    @Test
    fun theSlipsPictureOpensFromTheTopBar() = runComposeUiTest {
        show(slip())

        onNodeWithContentDescription("Open the slip picture").performClick()

        onNodeWithContentDescription("Close the slip picture").assertExists()
    }

    @Test
    fun aSlipReadClearlyLeavesItsPictureBehindTheButton() = runComposeUiTest {
        show(slip())

        assertEquals(0, onAllNodesWithText("Picture gone").fetchSemanticsNodes().size + onAllNodesWithText("K PLUS").fetchSemanticsNodes().size)
    }

    @Test
    fun aSlipWithADoubtfulFieldShowsItsPictureOnThePage() = runComposeUiTest {
        show(slip().copy(lowConfidence = setOf(SlipField.Reference)))

        onNodeWithText("K PLUS").assertExists()
    }

    @Test
    fun aTypedAmountReachesTheScreensState() = runComposeUiTest {
        var typed: AmountEntry? = null
        show(slip(), onType = { typed = it })

        onNodeWithContentDescription("Amount").performTextReplacement("95.5")

        assertEquals(Satang(9_550), typed?.toSatang())
    }

    @Test
    fun theSlipsStillWaitingAreCountedOverTheAmount() = runComposeUiTest {
        show(slip().copy(left = 2))

        onNodeWithText("Read from slip · 2 left").assertExists()
    }

    /** A button keeps one line in the whole app and speaks its full label, so only the sentences are measured. */
    @Test
    fun aFriendsSlipIsAskedAboutInFullAtTheLargestText() = runComposeUiTest {
        var language by mutableStateOf(Language.English)
        var kept: Boolean? = null
        setContent {
            CompositionLocalProvider(LocalCopy provides language.copy, LocalDensity provides Density(LocalDensity.current.density, fontScale = 2f)) {
                val words = language.copy.slips
                val match = DebtMatchUiModel(words.owedQuestion("฿1,240.00", "KhinKhinKhinKhinKhinKhin", "Flat 12"), choices = listOf("one"), chosen = 0, keepLabel = words.owedKeep, warning = words.owedSameRecorded("฿1,240.00", "KhinKhinKhinKhinKhinKhin", "14 Aug"))
                PtutTheme {
                    ConfirmSlipView(uiState = slip().copy(moneyIn = true, debtMatch = match), onType = {}, onCategory = {}, onSubCategory = {}, onSave = {}, onNotMine = {}, onClose = {}, onPayDebt = { kept = it })
                }
            }
        }
        Language.entries.forEach { next ->
            language = next
            waitForIdle()
            val words = next.copy.slips
            listOf(words.owedQuestion("฿1,240.00", "KhinKhinKhinKhinKhinKhin", "Flat 12"), words.owedSameRecorded("฿1,240.00", "KhinKhinKhinKhinKhinKhin", "14 Aug")).forEach { assertDrawnInFull(it) }
            onNodeWithContentDescription(words.owedKeep).performScrollTo().performClick()
            assertEquals(true, kept)
            onNodeWithContentDescription(words.debtOnly).performScrollTo().performClick()
            assertEquals(false, kept)
        }
    }

    @Test
    fun aPartOfADebtIsAskedAboutInFullAtTheLargestText() = runComposeUiTest {
        var language by mutableStateOf(Language.English)
        fun sentences() = with(language.copy.slips) {
            listOf(
                owedPartQuestion("฿1,200.00", "฿1,240.00", "KhinKhinKhinKhinKhinKhin", "Flat 12"),
                debtPartQuestion("฿1,200.00", "฿1,240.00", "KhinKhinKhinKhinKhinKhin", "Flat 12"),
                partLeft("฿1,040.00"),
            )
        }
        var asked by mutableStateOf(0)
        setContent {
            CompositionLocalProvider(LocalCopy provides language.copy, LocalDensity provides Density(LocalDensity.current.density, fontScale = 2f)) {
                val match = DebtMatchUiModel(sentences()[asked], choices = listOf("one"), chosen = 0, keepLabel = "Keep", left = sentences().last())
                PtutTheme { ConfirmSlipView(uiState = slip().copy(debtMatch = match), onType = {}, onCategory = {}, onSubCategory = {}, onSave = {}, onNotMine = {}, onClose = {}) }
            }
        }
        Language.entries.forEach { next ->
            language = next
            (0..1).forEach { question ->
                asked = question
                waitForIdle()
                assertDrawnInFull(sentences()[question])
                assertDrawnInFull(sentences().last())
            }
        }
    }

    private fun newKind(words: SlipsCopy) = slip().copy(newKind = true, dateUnread = true, savedCopy = SavedCopy.SameReference, date = words.slipWhen("Wed 2 Dec", "12:40"), occurredAtEpochMillis = 1_764_653_000_000)

    @Test
    fun aNewKindOfSlipIsExplainedInFullAtTheLargestText() = runComposeUiTest {
        var language by mutableStateOf(Language.English)
        setContent {
            CompositionLocalProvider(LocalCopy provides language.copy, LocalDensity provides Density(LocalDensity.current.density, fontScale = 2f)) {
                PtutTheme { ConfirmSlipView(uiState = newKind(language.copy.slips), onType = {}, onCategory = {}, onSubCategory = {}, onSave = {}, onNotMine = {}, onClose = {}) }
            }
        }
        Language.entries.forEach { next ->
            language = next
            waitForIdle()
            val copy = next.copy
            listOf(copy.slips.newKindNotice, copy.slips.alreadySaved, copy.common.expense, copy.common.income, newKind(copy.slips).whenLabel, copy.slips.slipWhen("Wed 2 Dec", "12:40"))
                .forEach { assertDrawnInFull(it) }
        }
    }

    @Test
    fun aNewKindOfSlipCanBeTurnedAroundAndDated() = runComposeUiTest {
        var turned: Direction? = null
        setContent {
            PtutTheme { ConfirmSlipView(uiState = newKind(SlipsCopy()), onType = {}, onCategory = {}, onSubCategory = {}, onSave = {}, onNotMine = {}, onClose = {}, onTurn = { turned = it }) }
        }

        onNodeWithText("Income").performScrollTo().performClick()
        assertEquals(Direction.Income, turned)

        onNodeWithText("Wed 2 Dec, 12:40", useUnmergedTree = true).performScrollTo().performClick()
        onNodeWithText("Next").assertExists()
    }

    @Test
    fun anOrdinarySlipOffersNeitherAndItsDateOpensNothing() = runComposeUiTest {
        show(slip())

        onNodeWithText("Income").assertDoesNotExist()
        onNodeWithText("Wed 2 Dec, 12:40", useUnmergedTree = true).performScrollTo().performClick()
        onNodeWithText("Next").assertDoesNotExist()
    }

    private fun ComposeUiTest.assertDrawnInFull(sentence: String) {
        val layouts = mutableListOf<TextLayoutResult>()
        onNodeWithText(sentence, useUnmergedTree = true).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val drawn = layouts.single()
        assertTrue(!drawn.didOverflowHeight && (0 until drawn.lineCount).all { drawn.getLineRight(it) <= drawn.size.width }, "\"$sentence\" is cut")
    }

    @Test
    fun theCardSaysItIsCheckingInPlaceOfNotThis() = runComposeUiTest {
        val asked = DebtMatchUiModel("Is this it?", choices = listOf("one"), chosen = 0, keepLabel = "Keep")
        var match by mutableStateOf(asked)
        setContent {
            PtutTheme { ConfirmSlipView(uiState = slip().copy(debtMatch = match), onType = {}, onCategory = {}, onSubCategory = {}, onSave = {}, onNotMine = {}, onClose = {}) }
        }
        onNodeWithText("Checking the amount…").assertDoesNotExist()
        onNodeWithText("Not this").assertExists()

        match = asked.copy(checking = true)

        onNodeWithText("Checking the amount…").assertExists()
        onNodeWithText("Not this").assertDoesNotExist()
    }

    @Test
    fun theCardSaysTheAmountMayBeOldAndStillTakesAYes() = runComposeUiTest {
        val yes = mutableListOf<Boolean>()
        val match = DebtMatchUiModel("Is this it?", choices = listOf("one"), chosen = 0, keepLabel = "Keep", maybeOld = true)
        setContent {
            PtutTheme { ConfirmSlipView(uiState = slip().copy(debtMatch = match), onType = {}, onCategory = {}, onSubCategory = {}, onSave = {}, onNotMine = {}, onClose = {}, onPayDebt = { yes += it }) }
        }

        assertDrawnInFull("Couldn't check for newer changes, so this amount may be out of date.")
        onNodeWithContentDescription("Keep").performScrollTo().performClick()

        assertEquals(listOf(true), yes)
    }

    private fun ComposeUiTest.show(state: ConfirmSlipUiState, onType: (AmountEntry) -> Unit = {}) = setContent {
        PtutTheme { ConfirmSlipView(uiState = state, onType = onType, onCategory = {}, onSubCategory = {}, onSave = {}, onNotMine = {}, onClose = {}) }
    }

    private fun slip() = ConfirmSlipUiState(
        merchant = "Ramen Champion",
        date = "Wed 2 Dec, 12:40",
        reference = "SAMPLE-0001",
        entry = AmountEntry.of(Satang(28_000)),
        amountUnread = false,
        lowConfidence = emptySet(),
        category = Category.seed().first { it.id == "food" },
        categories = Category.seed(),
        shopName = "Ramen Champion",
        slipId = "one",
        pictureCaption = "K PLUS",
        left = 1,
    )
}
