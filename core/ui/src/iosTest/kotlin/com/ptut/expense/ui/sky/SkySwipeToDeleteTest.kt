package com.ptut.expense.ui.sky

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Recomposer
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.ptut.expense.design.PtutTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The row follows the finger, and leaves or returns at the speed the finger let it go. */
@OptIn(ExperimentalTestApi::class)
class SkySwipeToDeleteTest {

    @Test
    fun theRowKeepsUpWithTheFinger() = runComposeUiTest {
        show()
        drag(steps = 4)
        val from = rowLeft()

        repeat(3) {
            onNodeWithTag(SWIPE).performTouchInput { step() }
            waitForIdle()
        }

        assertEquals(from - 36f, rowLeft(), absoluteTolerance = 1f)
    }

    @Test
    fun aRowLetGoEarlyCarriesOnBeforeItSpringsBack() = runComposeUiTest {
        show()
        mainClock.autoAdvance = false
        drag(steps = 6)
        val letGo = rowLeft()

        onNodeWithTag(SWIPE).performTouchInput { up() }
        mainClock.advanceTimeBy(32)

        assertTrue(rowLeft() < letGo, "the row stopped dead at $letGo, now ${rowLeft()}")
        mainClock.autoAdvance = true
        waitForIdle()
        assertEquals(0f, rowLeft(), absoluteTolerance = 1f)
    }

    @Test
    fun aQuickFlickShortOfTheLineDeletesNothing() = runComposeUiTest {
        var deletes = 0
        show { deletes++ }

        drag(steps = 6)
        onNodeWithTag(SWIPE).performTouchInput { up() }
        waitForIdle()

        assertEquals(0, deletes)
    }

    @Test
    fun aClosedRowFlickedTheOtherWayStaysPut() = runComposeUiTest {
        show()
        mainClock.autoAdvance = false
        onNodeWithTag(SWIPE).performTouchInput {
            down(center)
            repeat(6) { moveBy(Offset(12f, 0f), delayMillis = 16) }
            up()
        }

        repeat(6) {
            mainClock.advanceTimeBy(16)
            assertEquals(0f, rowLeft())
        }
    }

    @Test
    fun aRowDraggedPastTheLineDeletesOnce() = runComposeUiTest {
        var deletes = 0
        show { deletes++ }

        drag(steps = 12)
        onNodeWithTag(SWIPE).performTouchInput { up() }
        waitForIdle()

        assertEquals(1, deletes)
    }

    @Test
    fun aSwipeSomethingElseTakesOverDeletesNothing() = runComposeUiTest {
        var deletes = 0
        var takenOver = false
        // Not performTouchInput's cancel(), which sends nothing on iOS.
        show(Modifier.takesFingerOver { takenOver }) { deletes++ }

        drag(steps = 12)
        takenOver = true
        onNodeWithTag(SWIPE).performTouchInput { step() }
        waitForIdle()

        assertEquals(0, deletes)
        assertEquals(0f, rowLeft(), absoluteTolerance = 1f)
    }

    @Test
    fun aDragMovesTheRowWithoutRecomposing() = runComposeUiTest {
        show()
        drag(steps = 4)
        waitForIdle()
        val before = recompositions()
        val from = rowLeft()

        onNodeWithTag(SWIPE).performTouchInput { repeat(3) { step() } }
        waitForIdle()

        assertTrue(rowLeft() < from, "the row did not move")
        assertEquals(before, recompositions())
    }

    private fun Modifier.takesFingerOver(now: () -> Boolean) = pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (now()) event.changes.forEach { it.consume() }
            }
        }
    }

    private fun ComposeUiTest.show(modifier: Modifier = Modifier, onDelete: () -> Unit = {}) = setContent {
        PtutTheme {
            Box(modifier.testTag(SWIPE)) {
                SkySwipeToDelete(onDelete = {
                    onDelete()
                    true
                }) { Box(Modifier.size(300.dp, 60.dp).testTag(ROW)) }
            }
        }
    }

    private fun ComposeUiTest.drag(steps: Int) = onNodeWithTag(SWIPE).performTouchInput {
        down(center)
        repeat(steps) { step() }
    }

    /** 12px every 16ms: 750px a second, a quick swipe. */
    private fun TouchInjectionScope.step() = moveBy(Offset(-12f, 0f), delayMillis = 16)

    private fun ComposeUiTest.rowLeft(): Float = onNodeWithTag(ROW).fetchSemanticsNode().positionInRoot.x

    private fun recompositions(): Long = Recomposer.runningRecomposers.value.sumOf { it.changeCount }
}

private const val SWIPE = "swipe"
private const val ROW = "row"
