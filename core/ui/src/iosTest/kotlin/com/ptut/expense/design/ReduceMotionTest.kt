package com.ptut.expense.design

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlin.test.Test
import kotlin.test.assertEquals

/** The switch lives in the system's settings, so it changes while the app is in the background. */
@OptIn(ExperimentalTestApi::class)
class ReduceMotionTest {

    @Test
    fun aSwitchTurnedOnInSettingsIsSeenWhenTheAppComesBack() = runComposeUiTest {
        var system = false
        var seen: Boolean? = null
        val app = App()
        setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides app) {
                seen = readOnResume { system }
            }
        }
        runOnIdle { app.lifecycle.currentState = Lifecycle.State.RESUMED }
        waitForIdle()
        assertEquals(false, seen)

        runOnIdle {
            app.lifecycle.currentState = Lifecycle.State.STARTED
            system = true
            app.lifecycle.currentState = Lifecycle.State.RESUMED
        }
        waitForIdle()

        assertEquals(true, seen)
    }

    private class App : LifecycleOwner {
        override val lifecycle = LifecycleRegistry(this)
    }
}
