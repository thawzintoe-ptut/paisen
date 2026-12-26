package com.ptut.expense.onboarding

import com.ptut.expense.ViewModelTest
import com.ptut.expense.domain.settings.EnableAppLockUseCase
import com.ptut.expense.domain.settings.appSettings
import com.ptut.expense.domain.usage.UsageEvent
import com.ptut.expense.domain.usage.UsageFlag
import com.ptut.expense.domain.usage.UsageKey
import com.ptut.expense.domain.usage.UsageLog
import com.ptut.expense.domain.usage.UsageSetting
import com.ptut.expense.domain.usage.UsageStep
import com.ptut.expense.domain.usage.UsageValue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LockOfferViewModelTest : ViewModelTest() {

    private val settings = appSettings()
    private val onboarding = Onboarding(FakeOnboardingFlag(), canOfferLock = { true }).also { it.finish() }
    private val sent = mutableListOf<Triple<UsageEvent, Map<UsageKey, UsageValue>, Map<UsageFlag, Boolean>>>()
    private val usage = object : UsageLog {
        override fun log(event: UsageEvent, flags: Map<UsageFlag, Boolean>) = Unit

        override fun log(event: UsageEvent, values: Map<UsageKey, UsageValue>, flags: Map<UsageFlag, Boolean>) {
            sent += Triple(event, values, flags)
        }
    }

    private fun viewModel() = LockOfferViewModel(onboarding, EnableAppLockUseCase(settings), usage)

    @Test
    fun `a passed check turns App lock on and opens the session before the offer goes`() = runTest {
        var offeredWhenUnlocked: Boolean? = null

        viewModel().turnOn(authenticate = { true }, onTurnedOn = { offeredWhenUnlocked = onboarding.offersLock.value })
        runCurrent()

        assertTrue(settings.choices.value.appLock)
        assertEquals(true, offeredWhenUnlocked, "the gate could draw locked before the session was opened")
        assertFalse(onboarding.offersLock.value)
    }

    @Test
    fun `a cancelled check changes nothing and can be tried again`() = runTest {
        val viewModel = viewModel()
        viewModel.turnOn(authenticate = { false })
        runCurrent()

        assertFalse(settings.choices.value.appLock)
        assertTrue(onboarding.offersLock.value)

        viewModel.turnOn(authenticate = { true })
        runCurrent()
        assertTrue(settings.choices.value.appLock)
    }

    @Test
    fun `not now leaves App lock off and ends the offer`() = runTest {
        viewModel().notNow()
        runCurrent()

        assertFalse(settings.choices.value.appLock)
        assertFalse(onboarding.offersLock.value)
    }

    @Test
    fun `a second tap while the check is open asks once`() = runTest {
        val answer = CompletableDeferred<Boolean>()
        var asks = 0
        val viewModel = viewModel()

        repeat(2) {
            viewModel.turnOn(authenticate = {
                asks++
                answer.await()
            })
        }
        runCurrent()

        assertEquals(1, asks)
    }

    /** A check that never answers must not hold anyone up, or turn the lock on after a no. */
    @Test
    fun `not now wins over a check still open`() = runTest {
        val answer = CompletableDeferred<Boolean>()
        val viewModel = viewModel()
        viewModel.turnOn(authenticate = { answer.await() })
        runCurrent()

        viewModel.notNow()
        answer.complete(true)
        runCurrent()

        assertFalse(settings.choices.value.appLock)
        assertFalse(onboarding.offersLock.value)
    }

    @Test
    fun `the offer is counted once and turning it on is counted as the Settings switch is`() = runTest {
        val viewModel = viewModel()
        viewModel.turnOn(authenticate = { false })
        runCurrent()
        viewModel.turnOn(authenticate = { true })
        runCurrent()

        assertEquals(
            listOf<Triple<UsageEvent, Map<UsageKey, UsageValue>, Map<UsageFlag, Boolean>>>(
                Triple(UsageEvent.OnboardingStep, mapOf(UsageKey.Step to UsageStep.Lock), emptyMap()),
                Triple(UsageEvent.SettingChanged, mapOf(UsageKey.Setting to UsageSetting.AppLock), mapOf(UsageFlag.On to true)),
            ),
            sent,
        )
    }
}
