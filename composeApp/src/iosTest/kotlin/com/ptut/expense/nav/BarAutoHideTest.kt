package com.ptut.expense.nav

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import com.ptut.expense.design.PtutTheme
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class BarAutoHideTest {
    @Test
    fun theTabsStayOnAStillScreenLeaveOnAScrollDownAndReturnOnAScrollUp() = runComposeUiTest {
        setContent {
            PtutTheme {
                PtutShell(slot = BarDestination.Today, statusBarTint = Color.Unspecified, onSelect = {}, onAdd = {}, toast = {}) {
                    LazyColumn(Modifier.fillMaxSize().testTag("list")) {
                        items(ROWS) { Box(Modifier.fillMaxWidth().height(80.dp)) }
                    }
                }
            }
        }
        mainClock.advanceTimeBy(STILL_MILLIS)
        onNodeWithContentDescription("Reports").assertExists()

        onNodeWithTag("list").performTouchInput { swipeUp() }
        waitForIdle()
        onNodeWithContentDescription("Reports").assertDoesNotExist()
        onNodeWithContentDescription("Add an expense by hand").assertExists()

        onNodeWithTag("list").performTouchInput { swipeDown() }
        waitForIdle()
        onNodeWithContentDescription("Reports").assertExists()
    }
}

private const val ROWS = 60
private const val STILL_MILLIS = 60_000L
