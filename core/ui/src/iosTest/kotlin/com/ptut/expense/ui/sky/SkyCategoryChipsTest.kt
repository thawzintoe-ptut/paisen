package com.ptut.expense.ui.sky

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import com.ptut.expense.design.PtutTheme
import com.ptut.expense.domain.Category
import com.ptut.expense.domain.categories.chips
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class SkyCategoryChipsTest {

    /** Split a bill stays under the Categories screens, so a sheet left open would be there on the way back. */
    @Test
    fun newCategoryClosesTheSheetItWasTappedIn() = runComposeUiTest {
        var asked = 0
        setContent {
            PtutTheme {
                CategoryChipRow(
                    chips = Category.spending.chips(first = null, usage = emptyMap()),
                    all = Category.spending,
                    selectedId = null,
                    onPick = {},
                    manage = CategoryManage(onNew = { asked++ }, onEdit = {}),
                )
            }
        }

        onNodeWithContentDescription("2 more categories").performClick()
        onNodeWithContentDescription("New category").performClick()
        waitForIdle()

        assertEquals(1, asked)
        onAllNodesWithContentDescription("New category").assertCountEquals(0)
    }
}
