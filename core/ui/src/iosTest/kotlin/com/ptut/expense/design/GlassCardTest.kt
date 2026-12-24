package com.ptut.expense.design

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.ptut.expense.ui.sky.SkySwipeToDelete
import kotlin.test.Test

/** FR-4: a card is a see-through fill over whatever it lies on, and never lets its own shadow in. */
@OptIn(ExperimentalTestApi::class)
class GlassCardTest {

    @Test
    fun aCardLetsTheSkyThroughItsMiddle() = runComposeUiTest {
        assertNear(Color.White.copy(alpha = 0.6f).compositeOver(SKY), middleOf(CardFill.Clear), "a clear card")
    }

    @Test
    fun aWaitingCardIsCharcoal() = runComposeUiTest {
        assertNear(Color(0xFF414140), middleOf(CardFill.Waiting), "a waiting card")
    }

    @Test
    fun aWarningCardIsRed() = runComposeUiTest {
        assertNear(Sky.warnBg, middleOf(CardFill.Warning), "a warning card")
    }

    /** The card under a row is see-through, so a row on its way out needs a ground of its own. */
    @Test
    fun aSwipedRowHidesTheRedBehindIt() = runComposeUiTest {
        setContent {
            PtutTheme {
                Box(Modifier.background(SKY).testTag("row")) {
                    SkySwipeToDelete(onDelete = { false }) { Box(Modifier.size(300.dp, 60.dp)) }
                }
            }
        }
        val row = onNodeWithTag("row")
        assertNear(SKY, row.captureToImage().toPixelMap()[10, 30], "at rest")

        row.performTouchInput {
            down(center)
            repeat(8) { moveBy(Offset(-10.dp.toPx(), 0f)) }
        }
        waitForIdle()

        assertNear(Sky.navBg, row.captureToImage().toPixelMap()[10, 30], "dragged")
    }

    private fun ComposeUiTest.middleOf(fill: CardFill): Color {
        setContent {
            PtutTheme {
                Box(Modifier.background(SKY).testTag("ground").padding(20.dp)) {
                    Box(Modifier.size(160.dp, 100.dp).glassCard(fill = fill))
                }
            }
        }
        val drawn = onNodeWithTag("ground").captureToImage().toPixelMap()
        return drawn[drawn.width / 2, drawn.height / 2]
    }
}

private val SKY = Color(0xFFD2D3D1)
