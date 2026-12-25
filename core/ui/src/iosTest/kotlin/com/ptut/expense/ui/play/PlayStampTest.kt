package com.ptut.expense.ui.play

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import com.ptut.expense.design.LocalReduceMotion
import com.ptut.expense.design.PtutTheme
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class PlayStampTest {

    private val felt = mutableListOf<HapticFeedbackType>()

    @Test
    fun aPressedStampIsFeltOnceWhenItLands() = runComposeUiTest {
        mainClock.autoAdvance = false
        show(pressed = true)
        mainClock.advanceTimeBy(900)
        assertEquals(emptyList(), felt)

        mainClock.autoAdvance = true
        waitForIdle()
        assertEquals(listOf(HapticFeedbackType.Confirm), felt)
    }

    @Test
    fun aStampWhoseSaveWasFeltIsNotFeltAgain() = runComposeUiTest {
        show(pressed = true, landingFelt = false)
        waitForIdle()

        assertEquals(emptyList(), felt)
    }

    @Test
    fun aStampAlreadyOnThePageIsNotFelt() = runComposeUiTest {
        show(pressed = false)
        waitForIdle()

        assertEquals(emptyList(), felt)
    }

    @Test
    fun withReduceMotionNothingLandsSoNothingIsFelt() = runComposeUiTest {
        show(pressed = true, still = true)
        waitForIdle()

        assertEquals(emptyList(), felt)
    }

    private fun ComposeUiTest.show(pressed: Boolean, still: Boolean = false, landingFelt: Boolean = true) = setContent {
        PtutTheme {
            CompositionLocalProvider(LocalReduceMotion provides still, LocalHapticFeedback provides Recorder(felt)) {
                PlayStamp(face = "Won", caption = "Dec", tone = StampTone.Sky, contentDescription = "Won in December", pressed = pressed, felt = landingFelt)
            }
        }
    }

    private class Recorder(private val felt: MutableList<HapticFeedbackType>) : HapticFeedback {
        override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
            felt += hapticFeedbackType
        }
    }
}
