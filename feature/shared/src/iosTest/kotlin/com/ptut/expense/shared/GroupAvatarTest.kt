package com.ptut.expense.shared

import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.runComposeUiTest
import com.ptut.expense.design.PtutTheme
import com.ptut.expense.domain.shared.GroupType
import kotlin.test.Test
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class GroupAvatarTest {

    @Test
    fun aPictureStandsStill() = runComposeUiTest {
        mainClock.autoAdvance = false
        setContent { PtutTheme { GroupAvatar("Bangkok bus", GroupType.Trip, Modifier.testTag(TILE)) } }

        mainClock.advanceTimeBy(100)
        val arrived = drawn()
        mainClock.advanceTimeBy(500)
        assertTrue(arrived.contentEquals(drawn()), "the picture moved")
    }

    private fun ComposeUiTest.drawn(): IntArray {
        val image = onNodeWithTag(TILE).captureToImage()
        return IntArray(image.width * image.height).also(image::readPixels)
    }
}

private const val TILE = "tile"
