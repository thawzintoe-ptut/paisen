package com.ptut.expense.onboarding

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class OnboardingTest {

    @Test
    fun `a fresh install has not been through first run`() {
        assertFalse(Onboarding(FakeOnboardingFlag()).isFinished.value)
    }

    /**
     * Read on construction rather than awaited. The shell picks its screen on the first frame, and
     * an answer that arrives later would show Today for a moment on a phone that has never opened
     * the app.
     */
    @Test
    fun `an install that has already answered opens finished`() {
        assertTrue(Onboarding(FakeOnboardingFlag(finished = true)).isFinished.value)
    }

    @Test
    fun `finishing is written down as well as announced`() {
        val flag = FakeOnboardingFlag()
        val onboarding = Onboarding(flag)

        onboarding.finish()

        assertTrue(onboarding.isFinished.value)
        assertEquals(1, flag.writes, "the answer did not reach the flag")
    }

    /**
     * Both exits call this, and on Android the dialog's answer and the ViewModel's own cleanup can
     * both arrive. A second write is harmless but a second announcement is not — it would recompose
     * the shell for nothing.
     */
    @Test
    fun `finishing twice writes once`() {
        val flag = FakeOnboardingFlag()
        val onboarding = Onboarding(flag)

        onboarding.finish()
        onboarding.finish()

        assertEquals(1, flag.writes)
    }

    @Test
    fun `a first run that ends empty offers the first entry once and a restored one never`() {
        val fresh = Onboarding(FakeOnboardingFlag()).also { it.finish() }
        val restored = Onboarding(FakeOnboardingFlag()).also { it.finish(restored = true) }

        assertTrue(fresh.takeFirstEntryDue())
        assertFalse(fresh.takeFirstEntryDue())
        assertFalse(restored.takeFirstEntryDue())
    }

    @Test
    fun `a first run that allowed photos lands on Today and not the add sheet`() {
        val allowed = Onboarding(FakeOnboardingFlag()).also { it.finish(slipsAllowed = true) }

        assertFalse(allowed.takeFirstEntryDue())
    }

    @Test
    fun `every way out of first run offers App lock until it is answered`() {
        listOf<Onboarding.() -> Unit>(
            { finish() },
            { finish(slipsAllowed = true) },
            { finish(restored = true) },
        ).forEach { leave ->
            val onboarding = Onboarding(FakeOnboardingFlag(), canOfferLock = { true })
            assertFalse(onboarding.offersLock.value)

            onboarding.leave()
            assertTrue(onboarding.offersLock.value)

            onboarding.lockAnswered()
            assertFalse(onboarding.offersLock.value)
        }
    }

    @Test
    fun `a phone that cannot use App lock is not offered it`() {
        val onboarding = Onboarding(FakeOnboardingFlag(), canOfferLock = { false })

        onboarding.finish()

        assertFalse(onboarding.offersLock.value)
    }

    @Test
    fun `an install past first run is not offered App lock`() {
        val onboarding = Onboarding(FakeOnboardingFlag(finished = true), canOfferLock = { true })

        onboarding.finish()

        assertFalse(onboarding.offersLock.value)
    }

    /** Or the ledger would show for a moment between first run and the offer. */
    @Test
    fun `the offer is due before first run reads as finished`() {
        var finishedWhenAsked: Boolean? = null
        lateinit var onboarding: Onboarding
        onboarding = Onboarding(FakeOnboardingFlag(), canOfferLock = { true.also { finishedWhenAsked = onboarding.isFinished.value } })

        onboarding.finish()

        assertEquals(false, finishedWhenAsked)
    }
}
