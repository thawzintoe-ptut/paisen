package com.ptut.expense.shared

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.ptut.expense.design.PtutTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class ActivityEntryRowTest {

    @Test
    fun aLongReasonGoesUnderTheAmounts() = runComposeUiTest {
        show(REASON)

        assertEquals(bounds(TITLE).left, bounds(REASON).left)
        assertTrue(bounds(REASON).top >= bounds(NEW_AMOUNT).bottom, "the reason is still beside the amounts")
    }

    @Test
    fun aShortTimeStaysBesideTheAmounts() = runComposeUiTest {
        show(TIME)

        assertTrue(bounds(TIME).left > bounds(NEW_AMOUNT).right)
        assertTrue(bounds(TIME).top < bounds(NEW_AMOUNT).bottom, "the time left the amounts' line")
    }

    private fun ComposeUiTest.show(line: String) = setContent {
        PtutTheme {
            Box(Modifier.width(360.dp)) {
                ActivityEntryRow(
                    SharedEntryUiModel(
                        id = "edit",
                        kind = SharedEntryKind.Edited,
                        icon = "edit",
                        title = TITLE,
                        before = "฿200.00",
                        after = NEW_AMOUNT,
                        line = line,
                        tone = BalanceTone.Settled,
                    ),
                )
            }
        }
    }

    private fun ComposeUiTest.bounds(text: String) = onNodeWithText(text, useUnmergedTree = true).getUnclippedBoundsInRoot()
}

private const val TITLE = "You edited Lunch"
private const val NEW_AMOUNT = "฿100.00"
private const val REASON = "Split changed because the amount changed · 19:20"
private const val TIME = "19:20"
