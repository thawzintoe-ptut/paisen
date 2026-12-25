package com.ptut.expense.shared

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import com.ptut.expense.design.PtutTheme
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class WhoPaysWheelViewTest {

    @Test
    fun theWheelIsFeltOnceWhenItLandsAndNotBefore() = runComposeUiTest {
        val felt = mutableListOf<HapticFeedbackType>()
        var state by mutableStateOf(wheel(result = null))
        setContent {
            PtutTheme {
                CompositionLocalProvider(LocalHapticFeedback provides Recorder(felt)) {
                    WhoPaysWheelView(uiState = state, onSpin = {}, onFair = {}, onAdd = {}, onBack = {})
                }
            }
        }
        waitForIdle()

        mainClock.autoAdvance = false
        state = wheel(WheelSpinUiModel(turn = 1, spin = 0.3f, memberId = "a", line = "Aye pays", addLabel = "Add"))
        mainClock.advanceTimeBy(1_000)
        assertEquals(emptyList(), felt)

        mainClock.autoAdvance = true
        waitForIdle()
        assertEquals(listOf(HapticFeedbackType.Confirm), felt)
    }

    private fun wheel(result: WheelSpinUiModel?) = WheelUiState.Loaded(
        title = "Who pays",
        fair = true,
        fairLabel = "Fair wheel",
        fairLine = "Leans to who paid less",
        slices = listOf(WheelSliceUiModel("a", "Aye", "A", 1, "Aye"), WheelSliceUiModel("b", "Bo", "B", 1, "Bo")),
        usual = null,
        spinLabel = "Spin",
        result = result,
        tooFew = null,
    )

    private class Recorder(private val felt: MutableList<HapticFeedbackType>) : HapticFeedback {
        override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
            felt += hapticFeedbackType
        }
    }
}
