package com.ptut.expense.shared

import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.runComposeUiTest
import com.ptut.expense.design.PtutTheme
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class GroupTileTest {

    @Test
    fun anIconMovesWhenItArrivesAndThenRests() = runComposeUiTest {
        mainClock.autoAdvance = false
        setContent { PtutTheme { GroupTile(icon = "", name = "Bangkok bus", modifier = Modifier.testTag(TILE)) } }

        mainClock.advanceTimeBy(100)
        val arrived = drawn()
        mainClock.advanceTimeBy(500)
        assertFalse(arrived.contentEquals(drawn()), "the icon never moved")

        mainClock.advanceTimeBy(6_000)
        val rested = drawn()
        mainClock.advanceTimeBy(700)
        assertTrue(rested.contentEquals(drawn()), "the icon still moves")
    }

    private fun ComposeUiTest.drawn(): IntArray {
        val image = onNodeWithTag(TILE).captureToImage()
        return IntArray(image.width * image.height).also(image::readPixels)
    }
}

private const val TILE = "tile"
