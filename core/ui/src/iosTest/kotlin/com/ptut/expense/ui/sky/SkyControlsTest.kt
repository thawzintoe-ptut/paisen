package com.ptut.expense.ui.sky

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.ptut.expense.design.PtutIcon
import com.ptut.expense.design.PtutTheme
import com.ptut.expense.design.SkySizes
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The controls every Sky screen draws (#151). Each one renders what it is handed, reports back, and
 * names itself to a screen reader. Size is `TouchTargetFloorTest`'s business, colour the palette's.
 */
@OptIn(ExperimentalTestApi::class)
class SkyControlsTest {

    @Test
    fun aPillButtonIsReadByItsSentenceCaseLabelAndReportsATap() = runComposeUiTest {
        var taps = 0
        setContent { Sky { SkyButton(label = "Not mine", onClick = { taps++ }, kind = SkyButtonKind.Second) } }

        onNodeWithContentDescription("Not mine").assertHasClickAction().performClick()

        assertEquals(1, taps)
    }

    /** The label is hidden from the tree, so its width says how it is drawn. */
    @Test
    fun aButtonDrawsItsLabelInSentenceCase() = runComposeUiTest {
        var word = 0
        setContent {
            Sky {
                word = rememberTextMeasurer().measure("Settle up", MaterialTheme.typography.titleMedium).size.width
                SkyButton(label = "Settle up", onClick = {})
            }
        }

        val drawn = onNodeWithContentDescription("Settle up").fetchSemanticsNode().size.width
        assertEquals(word + with(density) { SkySizes.buttonSide.toPx() * 2 }, drawn * 1f, absoluteTolerance = 1f)
    }

    /** Painted at 44 and 42, and still 48 to a finger. */
    @Test
    fun aSmallButtonAndARoundButtonTake48dp() = runComposeUiTest {
        setContent {
            Sky {
                Column {
                    SkyButton(label = "Check", onClick = {}, kind = SkyButtonKind.Second, small = true)
                    SkyBarIconAction(icon = PtutIcon.Close, label = "Close", onClick = {})
                }
            }
        }

        listOf("Check", "Close").forEach { name ->
            val size = onNodeWithContentDescription(name).fetchSemanticsNode().size
            val floor = with(density) { 48.dp.roundToPx() }
            assertTrue(size.width >= floor && size.height >= floor, "$name is $size")
        }
    }

    @Test
    fun aDisabledPillButtonTakesNoTap() = runComposeUiTest {
        var taps = 0
        setContent { Sky { SkyButton(label = "Save", onClick = { taps++ }, enabled = false) } }

        onNodeWithContentDescription("Save").assertIsNotEnabled().performClick()

        assertEquals(0, taps)
    }

    @Test
    fun aTopBarActionIsInertUntilTheScreenHasAChange() = runComposeUiTest {
        var taps = 0
        setContent { Sky { SkyTextAction(label = "Save", onClick = { taps++ }, enabled = false) } }

        onNodeWithText("Save").assertIsNotEnabled().performClick()

        assertEquals(0, taps)
    }

    @Test
    fun aTopBarActionWithAChangeToKeepReportsATap() = runComposeUiTest {
        var taps = 0
        setContent { Sky { SkyTextAction(label = "Save", onClick = { taps++ }, enabled = true) } }

        onNodeWithText("Save").assertIsEnabled().performClick()

        assertEquals(1, taps)
    }

    @Test
    fun aChipSaysWhetherItIsChosenAndReportsATap() = runComposeUiTest {
        var taps = 0
        setContent {
            Sky {
                Column {
                    SkyChip(label = "Groceries", selected = true, onClick = {})
                    SkyChip(label = "Transport", selected = false, onClick = { taps++ })
                }
            }
        }

        onNodeWithText("Groceries").assertIsSelected()
        onNodeWithText("Transport").assertIsNotSelected().performClick()

        assertEquals(1, taps)
    }

    @Test
    fun aChoiceRowIsARadioButtonThatSaysWhetherItIsChosenAndReportsATap() = runComposeUiTest {
        var taps = 0
        setContent {
            Sky {
                Column {
                    SkyChoiceRow(label = "USD", selected = true, onClick = {})
                    SkyChoiceRow(label = "Never", selected = true, onClick = {}, mark = SkyChoiceMark.Word)
                    SkyChoiceRow(label = "MMK", selected = false, onClick = { taps++ }, detail = "Heard online")
                }
            }
        }

        onNodeWithText("USD").assertIsSelected().assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))
        onNodeWithText("Never").assertIsSelected()
        onAllNodesWithText("Chosen", useUnmergedTree = true).assertCountEquals(0)
        onNodeWithText("MMK").assertIsNotSelected().performClick()

        assertEquals(1, taps)
    }

    @Test
    fun aSubCategoryChipSaysWhetherItIsChosenAndReportsATap() = runComposeUiTest {
        var taps = 0
        setContent {
            Sky {
                Column {
                    SkySubChip(label = "Supermarket", selected = true, onClick = {})
                    SkySubChip(label = "Market", selected = false, onClick = { taps++ })
                }
            }
        }

        onNodeWithText("Supermarket").assertIsSelected()
        onNodeWithText("Market").assertIsNotSelected().performClick()

        assertEquals(1, taps)
    }

    @Test
    fun theSegmentedToggleReportsWhichSegmentWasTapped() = runComposeUiTest {
        var chosen = -1
        setContent {
            Sky { SkySegmentedToggle(options = listOf("Expense", "Income"), selected = 0, onSelect = { chosen = it }) }
        }

        onNodeWithText("Expense").assertIsSelected()
        onNodeWithText("Income").assertIsNotSelected().performClick()

        assertEquals(1, chosen)
    }

    @Test
    fun theTabsReportWhichTabWasTapped() = runComposeUiTest {
        var chosen = -1
        setContent {
            Sky { SkyUnderlineTabs(options = listOf("Today", "Week", "Month"), selected = 0, onSelect = { chosen = it }) }
        }

        onNodeWithText("Today").assertIsSelected()
        onNodeWithText("Month").assertIsNotSelected().performClick()

        assertEquals(2, chosen)
    }

    @Test
    fun aSwitchSaysWhetherItIsOnAndReportsTheFlip() = runComposeUiTest {
        var on: Boolean? = null
        setContent { Sky { SkySwitch(checked = false, onCheckedChange = { on = it }, label = "Background import") } }

        onNodeWithContentDescription("Background import").assertIsOff().performClick()

        assertEquals(true, on)
    }

    /** Settings rows toggle as a whole, so the switch inside one draws its state and takes no tap. */
    @Test
    fun aSwitchWithNoHandlerLeavesTheTapToItsRow() = runComposeUiTest {
        var on = true
        setContent {
            Sky {
                Row(Modifier.toggleable(value = on, role = Role.Switch, onValueChange = { on = it })) {
                    Text("Transparency")
                    SkySwitch(checked = on, onCheckedChange = null)
                }
            }
        }

        onNodeWithText("Transparency").assertIsOn().performClick()

        assertEquals(false, on)
    }

    @Test
    fun aCheckboxSaysWhetherItIsTickedAndReportsTheChange() = runComposeUiTest {
        var ticked: Boolean? = null
        setContent { Sky { SkyCheckbox(checked = true, onCheckedChange = { ticked = it }, label = "Screenshots") } }

        onNodeWithContentDescription("Screenshots").assertIsOn().performClick()

        assertEquals(false, ticked)
    }

    @Test
    fun theSearchFieldIsNamedByItsHintAndReportsWhatIsTyped() = runComposeUiTest {
        var typed = ""
        setContent { Sky { SkySearchField(query = "", onSearch = { typed = it }, placeholder = "Search purchases") } }

        onNode(hasSetTextAction() and hasContentDescription("Search purchases")).performTextInput("Foodland")

        assertEquals("Foodland", typed)
    }

    @Test
    fun theDashedAddRowIsReadByItsSentenceCaseLabelAndReportsATap() = runComposeUiTest {
        var taps = 0
        setContent { Sky { SkyDashedAddRow(label = "New category", onClick = { taps++ }) } }

        onNodeWithContentDescription("New category").performClick()

        assertEquals(1, taps)
    }
}

@Composable
private fun Sky(content: @Composable () -> Unit) =
    PtutTheme(content = content)
