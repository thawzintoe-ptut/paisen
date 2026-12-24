package com.ptut.expense.ui.sky

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.ptut.expense.design.AtFontScale
import com.ptut.expense.design.PtutTheme
import com.ptut.expense.design.PtutType
import com.ptut.expense.design.fitScale
import com.ptut.expense.design.ptutType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** FR-9: a long amount gets smaller, on one line, with no digit cut off. */
@OptIn(ExperimentalTestApi::class)
class SkyRollingAmountTest {

    @Test
    fun aLongAmountShrinksAndKeepsEveryDigit() = runComposeUiTest { fits("฿ ", "123,456", ".00") }

    @Test
    fun anAmountInKyatShrinksAndKeepsEveryDigit() = runComposeUiTest { fits("MMK ", "1,234,567", ".00") }

    /** Fraunces draws a 1 much narrower than a 0, so a width that went back and forth would shake the amount. */
    @Test
    fun whileItRollsTheAmountOnlyGrows() = runComposeUiTest {
        var whole by mutableStateOf("1,111")
        mainClock.autoAdvance = false
        setContent { PtutTheme { SkyRollingNumber(whole, MaterialTheme.ptutType.day, Color.Black, Modifier.testTag("n"), startFrom = whole) } }
        mainClock.advanceTimeBy(2_000)
        whole = "2,000"
        val widths = List(60) {
            mainClock.advanceTimeByFrame()
            onNodeWithTag("n").fetchSemanticsNode().size.width
        }
        assertEquals(widths.sorted(), widths)
        assertTrue(widths.last() > widths.first())
    }

    /** At the largest text size, in less room than the amount needs. */
    private fun ComposeUiTest.fits(symbol: String, whole: String, fraction: String) {
        lateinit var type: PtutType
        lateinit var measurer: TextMeasurer
        setContent {
            AtFontScale(2f) {
                PtutTheme {
                    type = MaterialTheme.ptutType
                    measurer = rememberTextMeasurer()
                    Box(Modifier.width(ROOM.dp)) {
                        SkyRollingAmount(symbol, whole, fraction, Color.Black, Modifier.testTag("amount"), rollIn = false)
                    }
                }
            }
        }
        waitForIdle()

        fun TextStyle.at(scale: Float) = copy(fontSize = fontSize * scale)
        fun width(scale: Float) = measurer.measure(symbol, type.heroSymbol.at(scale)).size.width +
            whole.sumOf { measurer.measure(it.toString(), type.hero.at(scale)).size.width } +
            fraction.sumOf { measurer.measure(it.toString(), type.heroFraction.at(scale)).size.width }

        // The amount keeps a pixel spare for each character, because each one's width is rounded.
        val characters = (symbol + whole + fraction).length
        val scale = fitScale(natural = width(1f) * 1f, available = ROOM * density.density - characters)
        val shown = onNodeWithTag("amount").fetchSemanticsNode().size

        assertTrue(scale < 1f, "$whole is not long enough to test")
        assertTrue(shown.width <= ROOM * density.density, "$whole is ${shown.width} wide")
        assertEquals(width(scale) * 1f, shown.width * 1f, absoluteTolerance = characters / 2f, "$whole lost a digit")
        val line = measurer.measure("0", type.heroSymbol.at(scale)).size.height + measurer.measure("0", type.hero.at(scale)).size.height
        assertTrue(shown.height < line, "$whole broke onto a second line")
    }
}

private const val ROOM = 240
