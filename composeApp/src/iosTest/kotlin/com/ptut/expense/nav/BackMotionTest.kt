package com.ptut.expense.nav

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.runComposeUiTest
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.NavigationEvent
import androidx.navigationevent.NavigationEventDispatcher
import androidx.navigationevent.NavigationEventDispatcherOwner
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import com.ptut.expense.design.PtutTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A back swipe is the back button's own move, held by the finger, and the bar moves with the screens. */
@OptIn(ExperimentalTestApi::class)
class BackMotionTest {
    private val back = DirectNavigationEventInput()
    private val owner = object : NavigationEventDispatcherOwner {
        override val navigationEventDispatcher = NavigationEventDispatcher().apply { addInput(back) }
    }
    private lateinit var nav: NavHostController

    @Test
    fun aSwipeFromTheLeftEdgeHoldsTheScreenUnderTheFinger() = runComposeUiTest {
        openMoney()
        swipe(0.4f, NavigationEvent.EDGE_LEFT)
        assertEquals(0.4f, across(MONEY), CLOSE)
    }

    @Test
    fun aSwipeFromTheRightEdgeMovesTheScreenTheWayTheButtonDoes() = runComposeUiTest {
        openMoney()
        swipe(0.4f, NavigationEvent.EDGE_RIGHT)
        assertEquals(0.4f, across(MONEY), CLOSE)
        assertTrue(across(SETTINGS) < 0f)
    }

    @Test
    fun aSwipeLetGoSlowsToAStopLikeTheButton() = runComposeUiTest {
        openMoney()
        swipe(0.4f, NavigationEvent.EDGE_LEFT)
        mainClock.autoAdvance = false
        runOnUiThread { back.backCompleted() }
        mainClock.advanceTimeBy(HALF_OF_WHAT_IS_LEFT)
        assertTrue(across(MONEY) > 0.85f, "at ${across(MONEY)}")
    }

    @Test
    fun aSwipeBetweenTabsFadesAndNeverSlides() = runComposeUiTest {
        start()
        runOnIdle { nav.navigate(PtutRoute.Settings()) }
        waitForIdle()
        swipe(0.6f, NavigationEvent.EDGE_LEFT)
        assertEquals(0f, across(SETTINGS), CLOSE)
        assertEquals(0f, across(TODAY), TAB_GROWS_BY)
    }

    @Test
    fun theBarComesUpUnderTheFingerWithTheScreen() = runComposeUiTest {
        openMoney()
        onNodeWithContentDescription(ADD).assertDoesNotExist()
        swipe(0.25f, NavigationEvent.EDGE_LEFT)
        val quarter = addTop()
        swipeOn(0.75f)
        val threeQuarters = addTop()
        assertTrue(threeQuarters < quarter, "$threeQuarters is not above $quarter")

        runOnIdle { back.backCompleted() }
        waitForIdle()
        assertTrue(addTop() < threeQuarters)
    }

    @Test
    fun theBarGoesAwayAgainWhenTheSwipeIsCancelled() = runComposeUiTest {
        openMoney()
        swipe(0.5f, NavigationEvent.EDGE_LEFT)
        onNodeWithContentDescription(ADD).assertExists()
        runOnIdle { back.backCancelled() }
        waitForIdle()
        onNodeWithContentDescription(ADD).assertDoesNotExist()
        assertEquals(0f, across(MONEY), CLOSE)
    }

    @Test
    fun theBarIsGoneByTheTimeAPageHasCoveredTheTab() = runComposeUiTest {
        start()
        runOnIdle { nav.navigate(PtutRoute.Settings()) }
        waitForIdle()
        val rest = addTop()
        val height = onNodeWithContentDescription(ADD).fetchSemanticsNode().size.height
        mainClock.autoAdvance = false
        runOnUiThread { nav.navigate(PtutRoute.SettingsTopic("money")) }
        mainClock.advanceTimeBy(HALF_A_PUSH)
        assertEquals(1f - across(MONEY), (addTop() - rest) / height, STEP)
    }

    private fun ComposeUiTest.start() {
        setContent {
            PtutTheme {
                CompositionLocalProvider(LocalNavigationEventDispatcherOwner provides owner) {
                    nav = rememberNavController()
                    val entry by nav.currentBackStackEntryAsState()
                    PtutShell(slot = entry?.destination.pillSlot(), onSelect = {}, onAdd = {}, toast = {}) {
                        PtutNavHost(nav, startDestination = PtutRoute.Today) {
                            composable<PtutRoute.Today> { Box(Modifier.fillMaxSize().testTag(TODAY)) }
                            composable<PtutRoute.Settings> { Box(Modifier.fillMaxSize().testTag(SETTINGS)) }
                            composable<PtutRoute.SettingsTopic> { Box(Modifier.fillMaxSize().testTag(MONEY)) }
                        }
                    }
                }
            }
        }
        waitForIdle()
    }

    private fun ComposeUiTest.openMoney() {
        start()
        runOnIdle { nav.navigate(PtutRoute.Settings()) }
        waitForIdle()
        runOnIdle { nav.navigate(PtutRoute.SettingsTopic("money")) }
        waitForIdle()
        assertEquals(0f, across(MONEY), CLOSE)
    }

    private fun ComposeUiTest.swipe(progress: Float, edge: Int) {
        runOnIdle { back.backStarted(NavigationEvent(swipeEdge = edge)) }
        waitForIdle()
        swipeOn(progress, edge)
    }

    private fun ComposeUiTest.swipeOn(progress: Float, edge: Int = NavigationEvent.EDGE_LEFT) {
        runOnIdle { back.backProgressed(NavigationEvent(swipeEdge = edge, progress = progress)) }
        waitForIdle()
    }

    /** How far right a screen has moved, as a share of the window: 0 is in place, 1 is gone. */
    private fun ComposeUiTest.across(screen: String): Float =
        onNodeWithTag(screen).fetchSemanticsNode().positionInRoot.x / onRoot().fetchSemanticsNode().size.width

    private fun ComposeUiTest.addTop(): Float = onNodeWithContentDescription(ADD).fetchSemanticsNode().positionInRoot.y
}

private const val TODAY = "today"
private const val SETTINGS = "settings"
private const val MONEY = "money"
private const val ADD = "Add an expense by hand"
private const val CLOSE = 0.02f
private const val STEP = 0.1f

/** A tab starts at 96% of its size, so its left edge sits 2% in. */
private const val TAB_GROWS_BY = 0.021f
private const val HALF_A_PUSH = 150L
private const val HALF_OF_WHAT_IS_LEFT = 110L
