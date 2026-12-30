package com.ptut.expense.nav

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.NavigationEvent
import androidx.navigationevent.NavigationEventDispatcher
import androidx.navigationevent.NavigationEventDispatcherOwner
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import com.ptut.expense.design.PtutTheme
import com.ptut.expense.ui.sky.SkySharedKey
import com.ptut.expense.ui.sky.skyShared
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A row's circle flies into the page it opens. On the way back, by button or swipe, it stays on its own screen. */
@OptIn(ExperimentalTestApi::class)
class BackSwipeSharedTest {
    private val back = DirectNavigationEventInput()
    private val owner = object : NavigationEventDispatcherOwner {
        override val navigationEventDispatcher = NavigationEventDispatcher().apply { addInput(back) }
    }
    private lateinit var nav: NavHostController

    @Test
    fun aSharedPieceFliesIntoThePageItOpens() = runComposeUiTest {
        start()
        open()
        assertTrue(flown(PAGE) > FAR, "flown ${flown(PAGE)}")
    }

    @Test
    fun aTappedBackKeepsSharedPiecesOnTheirScreens() = runComposeUiTest {
        openAndSettle()
        mainClock.autoAdvance = false
        runOnUiThread { nav.popBackStack() }
        mainClock.advanceTimeBy(PART_OF_A_PUSH)
        assertStill()
    }

    @Test
    fun aSwipeHeldHalfwayKeepsSharedPiecesOnTheirScreens() = runComposeUiTest {
        openAndSettle()
        swipe(0.4f)
        assertStill()
    }

    @Test
    fun aSwipeLetGoKeepsSharedPiecesOnTheirScreens() = runComposeUiTest {
        openAndSettle()
        swipe(0.4f)
        mainClock.autoAdvance = false
        runOnUiThread { back.backCompleted() }
        mainClock.advanceTimeBy(PART_OF_A_PUSH)
        assertStill()
    }

    @Test
    fun sharedPiecesFlyAgainWhenThePageIsOpenedAfterABack() = runComposeUiTest {
        openAndSettle()
        swipe(0.4f)
        runOnIdle { back.backCompleted() }
        waitForIdle()
        assertNull(nav.previousBackStackEntry)
        open()
        assertTrue(flown(PAGE) > FAR, "flown ${flown(PAGE)}")
    }

    @Test
    fun aBackAfterACancelledSwipeKeepsSharedPiecesOnTheirScreens() = runComposeUiTest {
        openAndSettle()
        swipe(0.4f)
        runOnIdle { back.backCancelled() }
        waitForIdle()
        mainClock.autoAdvance = false
        runOnUiThread { nav.popBackStack() }
        mainClock.advanceTimeBy(PART_OF_A_PUSH)
        assertStill()
    }

    private fun ComposeUiTest.start() {
        setContent {
            PtutTheme {
                CompositionLocalProvider(LocalNavigationEventDispatcherOwner provides owner) {
                    nav = rememberNavController()
                    PtutNavHost(nav, startDestination = PtutRoute.Today) {
                        sharedComposable<PtutRoute.Today> { Screen(LIST, down = ROW_DOWN) }
                        sharedComposable<PtutRoute.Ledger> { Screen(PAGE, down = 0.dp) }
                    }
                }
            }
        }
        waitForIdle()
    }

    /** Stops partway through the push, where a flying circle is between its two places. */
    private fun ComposeUiTest.open() {
        mainClock.autoAdvance = false
        runOnUiThread { nav.navigate(PtutRoute.Ledger()) }
        mainClock.advanceTimeBy(PART_OF_A_PUSH)
    }

    private fun ComposeUiTest.openAndSettle() {
        start()
        runOnIdle { nav.navigate(PtutRoute.Ledger()) }
        waitForIdle()
    }

    private fun ComposeUiTest.swipe(progress: Float) {
        runOnIdle { back.backStarted(NavigationEvent(swipeEdge = NavigationEvent.EDGE_LEFT)) }
        waitForIdle()
        runOnIdle { back.backProgressed(NavigationEvent(swipeEdge = NavigationEvent.EDGE_LEFT, progress = progress)) }
        waitForIdle()
    }

    private fun ComposeUiTest.assertStill() {
        assertTrue(flown(LIST) < NEAR, "the row's circle flew ${flown(LIST)}")
        assertTrue(flown(PAGE) < NEAR, "the page's circle flew ${flown(PAGE)}")
    }

    /** How far a screen's circle is, up or down, from where that screen laid it out. */
    private fun ComposeUiTest.flown(screen: String): Float {
        val home = with(density) { (if (screen == LIST) ROW_DOWN else 0.dp).toPx() }
        return abs(at(screen + CIRCLE).y - at(screen).y - home)
    }

    private fun ComposeUiTest.at(tag: String): Offset = onNodeWithTag(tag).fetchSemanticsNode().positionInRoot
}

@Composable
private fun Screen(name: String, down: Dp) {
    Box(Modifier.fillMaxSize().testTag(name)) {
        Box(Modifier.offset(y = down).skyShared(SkySharedKey("one", SkySharedKey.Part.Circle)).size(40.dp).testTag(name + CIRCLE))
    }
}

private const val LIST = "list"
private const val PAGE = "page"
private const val CIRCLE = " circle"
private val ROW_DOWN = 300.dp
private const val PART_OF_A_PUSH = 60L

/** Pixels: rounding, and a distance no rounding reaches. */
private const val NEAR = 2f
private const val FAR = 10f
