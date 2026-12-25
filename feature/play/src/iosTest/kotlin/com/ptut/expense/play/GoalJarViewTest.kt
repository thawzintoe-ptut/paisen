package com.ptut.expense.play

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import com.ptut.expense.design.PtutTheme
import com.ptut.expense.domain.MoneyParts
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class GoalJarViewTest {

    @Test
    fun theWaterMovesWhenTheJarArrivesAndThenRests() = runComposeUiTest {
        show()
        mainClock.advanceTimeBy(100)
        val arrived = drawn()
        mainClock.advanceTimeBy(500)
        assertFalse(arrived.contentEquals(drawn()), "the water never moved")

        assertRestsAfter(8_000)
    }

    @Test
    fun aTapMovesTheWaterAgain() = runComposeUiTest {
        show()
        mainClock.advanceTimeBy(8_000)
        val rested = drawn()

        onNodeWithContentDescription(JAR).performClick()
        // Past the slosh, so what still moves is the idle water.
        mainClock.advanceTimeBy(2_000)
        assertFalse(rested.contentEquals(drawn()), "the water stayed still")

        assertRestsAfter(8_000)
    }

    private fun ComposeUiTest.assertRestsAfter(millis: Long) {
        mainClock.advanceTimeBy(millis)
        val rested = drawn()
        mainClock.advanceTimeBy(700)
        assertTrue(rested.contentEquals(drawn()), "the water still moves")
    }

    private fun ComposeUiTest.show() {
        mainClock.autoAdvance = false
        setContent {
            PtutTheme {
                GoalJarView(
                    uiState = jar(),
                    onName = {},
                    onTarget = {},
                    onSave = {},
                    onEdit = {},
                    onPutIn = {},
                    onRemoveDeposit = {},
                    onArchive = {},
                    onBack = {},
                    sheet = JarSheetActions(onDismiss = {}, onPick = {}, onMoved = {}),
                )
            }
        }
    }

    private fun ComposeUiTest.drawn(): IntArray {
        val image = onNodeWithContentDescription(JAR).captureToImage()
        return IntArray(image.width * image.height).also(image::readPixels)
    }

    private fun jar() = GoalJarUiState.Jar(
        title = "Trip",
        edit = "Edit",
        saved = MoneyParts("฿", "5,000", ".00"),
        percent = "50%",
        savedOf = "of ฿10,000",
        fraction = 0.5f,
        label = JAR,
        plan = "฿5,000 to go",
        putIn = "Put money in",
        savesTo = null,
        change = "Change",
        depositsTitle = "Deposits",
        deposits = emptyList(),
        empty = "Nothing yet",
        footer = "",
        archive = "Archive",
        sheet = null,
    )
}

private const val JAR = "The jar is half full"
