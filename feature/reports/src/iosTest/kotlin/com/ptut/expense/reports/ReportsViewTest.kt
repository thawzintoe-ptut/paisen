package com.ptut.expense.reports

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.test.swipeRight
import com.ptut.expense.design.PtutTheme
import com.ptut.expense.domain.ReportPeriod
import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.TrendDirection
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class ReportsViewTest {

    @Test
    fun thePeriodPickerSitsUnderTheChart() = runComposeUiTest {
        show(week())

        val chart = onNodeWithContentDescription("Wed 2, 655").getUnclippedBoundsInRoot()
        val picker = onNodeWithContentDescription("Week").getUnclippedBoundsInRoot()
        assertTrue(picker.top >= chart.bottom, "the picker at ${picker.top} starts above the chart's end at ${chart.bottom}")
    }

    @Test
    fun aTapOnABarStillPicksIt() = runComposeUiTest {
        val picked = mutableListOf<Int>()
        show(week(), onSelectBar = picked::add)

        onNodeWithContentDescription("Mon 30, 460").performTouchInput {
            down(center)
            up()
        }

        assertEquals(listOf(0), picked)
    }

    @Test
    fun aDragAcrossTheChartPicksEachBarItPasses() = runComposeUiTest {
        val picked = mutableListOf<Int>()
        show(week(), onSelectBar = picked::add)

        onNodeWithContentDescription("Mon 30, 460").performTouchInput { swipeRight(startX = centerX, endX = centerX + width * 2) }

        assertTrue(picked.size >= 2 && picked == picked.sorted(), "picked $picked")
    }

    @Test
    fun aDragTicksForEachBarItMovesOnTo() = runComposeUiTest {
        val picked = mutableListOf<Int>()
        val felt = mutableListOf<HapticFeedbackType>()
        show(week(), onSelectBar = picked::add, felt = felt)

        onNodeWithContentDescription("Mon 30, 460").performTouchInput { swipeRight(startX = centerX, endX = centerX + width * 2) }

        assertTrue(picked.size >= 2, "picked $picked")
        assertEquals(List(picked.size - 1) { HapticFeedbackType.SegmentTick }, felt)
    }

    @Test
    fun aTapOnABarIsNotFelt() = runComposeUiTest {
        val felt = mutableListOf<HapticFeedbackType>()
        show(week(), felt = felt)

        onNodeWithContentDescription("Mon 30, 460").performTouchInput {
            down(center)
            up()
        }

        assertEquals(emptyList(), felt)
    }

    @Test
    fun aTapOnThePickedBarOpensItsDay() = runComposeUiTest {
        var opened: Pair<String, String>? = null
        show(week(), onOpenHistory = { from, to, _ -> opened = from to to })

        onNodeWithContentDescription("Wed 2, 655").performTouchInput {
            down(center)
            up()
        }

        assertEquals("2026-12-02" to "2026-12-02", opened)
    }

    @Test
    fun theValueStandsAboveItsOwnBar() = runComposeUiTest {
        show(week())

        val bar = onNodeWithContentDescription("Wed 2, 655").getUnclippedBoundsInRoot()
        val value = onNodeWithText("Wed ฿655").getUnclippedBoundsInRoot()
        assertTrue(value.bottom <= bar.top, "the value ends at ${value.bottom}, under the bar's top at ${bar.top}")
    }

    @Test
    fun spendingMoreShowsAnUpArrowAndIsReadAsASentence() = runComposeUiTest {
        show(week().copy(delta = DeltaUiModel("฿210 more than last week", TrendDirection.Up, "more than last week", badge = "▲ ฿210")))

        onNodeWithContentDescription("฿210 more than last week", substring = true).assertExists()
        onNodeWithText("▲ ฿210 more than last week", useUnmergedTree = true).assertExists()
    }

    private fun ComposeUiTest.show(
        state: ReportsUiState,
        onSelectBar: (Int) -> Unit = {},
        onOpenHistory: (String, String, String?) -> Unit = { _, _, _ -> },
        felt: MutableList<HapticFeedbackType> = mutableListOf(),
    ) = setContent {
        PtutTheme {
            CompositionLocalProvider(LocalHapticFeedback provides Recorder(felt)) {
                ReportsView(uiState = state, onChoosePeriod = {}, onSelectBar = onSelectBar, onOpenHistory = onOpenHistory)
            }
        }
    }

    private class Recorder(private val felt: MutableList<HapticFeedbackType>) : HapticFeedback {
        override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
            felt += hapticFeedbackType
        }
    }

    private fun week() = ReportsUiState.Success(
        period = ReportPeriod.Week,
        periodLabel = "Spent Mon 30 – Sun 6",
        from = "2026-11-30",
        to = "2026-12-06",
        caption = "This week",
        total = Satang(169_000),
        income = Satang.Zero,
        net = Satang(-169_000),
        delta = DeltaUiModel("฿210 less than last week", TrendDirection.Down, "less than last week", badge = "▼ ฿210"),
        hasTransactions = true,
        bars = listOf("Mon 30" to 460, "Tue 1" to 575, "Wed 2" to 655, "Thu 3" to 0, "Fri 4" to 0, "Sat 5" to 0, "Sun 6" to 0).mapIndexed { index, (name, spent) ->
            BarUiModel(
                axis = "MTWTFSS"[index].toString(),
                amount = if (spent == 0) "–" else spent.toString(),
                name = name,
                value = "${name.take(3)} ฿$spent",
                fraction = spent / 655f,
                isCurrent = index == 2,
                isSelected = index == 2,
                from = "2026-12-0$index",
                to = "2026-12-0$index",
                opensHistory = spent > 0,
            )
        },
        categories = emptyList(),
    )
}
