package com.ptut.expense.ledger

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import com.ptut.expense.design.LocalReduceMotion
import com.ptut.expense.design.PtutTheme
import com.ptut.expense.domain.LedgerFilter
import com.ptut.expense.locale.HistoryCopy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class LedgerViewTest {

    private val text = HistoryCopy()

    @Test
    fun moreFiltersUnfoldInsteadOfJumping() = runComposeUiTest {
        openFilters(still = false)

        val opening = chipHeightAfterMore()
        mainClock.autoAdvance = true
        waitForIdle()

        val open = chipHeight()
        assertTrue(open > 0f, "the chip never showed")
        assertTrue(opening < open, "the chip was $opening tall at once, $open when open")
        onNodeWithText(text.moreFilters).assertDoesNotExist()
    }

    @Test
    fun theSheetNeverRisesPastWhereItEnds() = runComposeUiTest {
        openFilters(still = false)
        mainClock.autoAdvance = false
        onNodeWithText(text.moreFilters).performClick()

        val tops = List(30) {
            mainClock.advanceTimeBy(16)
            onNodeWithText(text.show).fetchSemanticsNode().boundsInRoot.top
        }

        assertTrue(tops.min() >= tops.last() - 1f, "rose to ${tops.min()}, ended at ${tops.last()}")
    }

    @Test
    fun withReduceMotionMoreFiltersAreThereAtOnce() = runComposeUiTest {
        openFilters(still = true)

        val opening = chipHeightAfterMore()
        mainClock.autoAdvance = true
        waitForIdle()

        assertEquals(chipHeight(), opening)
    }

    private fun ComposeUiTest.openFilters(still: Boolean) {
        setContent {
            PtutTheme {
                CompositionLocalProvider(LocalReduceMotion provides still) {
                    LedgerView(
                        uiState = LedgerUiState.Success(query = "", filter = LedgerFilter.All, days = emptyList(), hiddenByFilter = 0),
                        onSearch = {},
                        onFilter = {},
                        onOpenTransaction = {},
                        onBack = {},
                    )
                }
            }
        }
        onNodeWithContentDescription(text.filters).performClick()
        waitForIdle()
    }

    /** Four frames in: enough for the chips to be laid out, not enough for them to be open. */
    private fun ComposeUiTest.chipHeightAfterMore(): Float {
        mainClock.autoAdvance = false
        onNodeWithText(text.moreFilters).performClick()
        mainClock.advanceTimeBy(64)
        return chipHeight()
    }

    private fun ComposeUiTest.chipHeight(): Float = onNodeWithText(text.filterAuto).fetchSemanticsNode().boundsInRoot.height
}
