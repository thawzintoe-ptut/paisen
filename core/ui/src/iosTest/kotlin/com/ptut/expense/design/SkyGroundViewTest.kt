package com.ptut.expense.design

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertTrue

/** The ground stays where it is while the page scrolls over it. */
@OptIn(ExperimentalTestApi::class)
class SkyGroundViewTest {

    @Test
    fun theGroundStaysWhileTheListScrolls() = runComposeUiTest {
        setContent {
            PtutTheme {
                Box(Modifier.fillMaxSize().testTag("page").skyGround()) {
                    LazyColumn(Modifier.fillMaxSize().testTag("list"), state = rememberLazyListState()) {
                        items(40) { Box(Modifier.height(80.dp)) }
                    }
                }
            }
        }
        val before = onNodeWithTag("page").captureToImage().toPixelMap()

        onNodeWithTag("list").performScrollToIndex(30)

        val after = onNodeWithTag("page").captureToImage().toPixelMap()
        val places = listOf(2 to 2, before.width - 2 to before.height / 2, 2 to before.height - 2)
        places.forEach { (x, y) -> assertNear(before[x, y], after[x, y], "at $x, $y") }
        assertTrue(places.map { (x, y) -> before[x, y] }.distinct().size > 1, "the patches are drawn")
    }
}
