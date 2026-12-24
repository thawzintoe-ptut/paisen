package com.ptut.expense.confirm

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.runComposeUiTest
import com.ptut.expense.design.PtutTheme
import com.ptut.expense.domain.Category
import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.slip.SlipField
import com.ptut.expense.ui.AmountEntry
import kotlin.test.Test
import kotlin.test.assertEquals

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

        assertEquals(0, onAllNodesWithText("Picture gone").fetchSemanticsNodes().size + onAllNodesWithText("K PLUS · 14 Aug").fetchSemanticsNodes().size)
    }

    @Test
    fun aSlipWithADoubtfulFieldShowsItsPictureOnThePage() = runComposeUiTest {
        show(slip().copy(lowConfidence = setOf(SlipField.Reference)))

        onNodeWithText("K PLUS · 14 Aug").assertExists()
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
        pictureCaption = "K PLUS · 14 Aug",
        left = 1,
    )
}
