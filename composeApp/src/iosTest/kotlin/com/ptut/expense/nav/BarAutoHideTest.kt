package com.ptut.expense.nav

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import com.ptut.expense.design.PtutTheme
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class BarAutoHideTest {
    @Test
    fun theBarHidesWhenLeftAloneAndComesBackOnATouch() = runComposeUiTest {
        mainClock.autoAdvance = false
        setContent {
            PtutTheme {
                PtutShell(slot = BarDestination.Today, statusBarTint = Color.Unspecified, onSelect = {}, onAdd = {}, toast = {}, idleHideMillis = 5_000) {
                    Box(Modifier.fillMaxSize().testTag("screen"))
                }
            }
        }
        mainClock.advanceTimeBy(1_000)
        onNodeWithContentDescription("Reports").assertExists()

        mainClock.advanceTimeBy(6_000)
        onNodeWithContentDescription("Reports").assertDoesNotExist()

        onNodeWithTag("screen").performClick()
        mainClock.advanceTimeBy(1_000)
        onNodeWithContentDescription("Reports").assertExists()
    }
}
