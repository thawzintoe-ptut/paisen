package com.ptut.expense.domain.play

import com.ptut.expense.domain.settings.AppChoices
import com.ptut.expense.domain.settings.ObserveAppChoicesUseCase
import com.ptut.expense.domain.settings.PlayChoices
import com.ptut.expense.domain.settings.appSettings
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ObservePlayOnUseCaseTest {

    private val debug = PlayGate(flagOn = true, debug = true)

    private fun on(play: PlayChoices = PlayChoices(), gate: PlayGate = debug) =
        ObservePlayOnUseCase(ObserveAppChoicesUseCase(appSettings(AppChoices(play = play))), gate)

    @Test
    fun `a debug build with play on shows every part but the reminder which ships off`() = runTest {
        PlayPart.entries.forEach { part -> assertEquals(part != PlayPart.Reminder, on().invoke(part).first(), "$part") }
    }

    @Test
    fun `the master switch turns every part off but the jar`() = runTest {
        PlayPart.entries.forEach { part -> assertEquals(part == PlayPart.GoalJar, on(PlayChoices(on = false)).invoke(part).first(), "$part") }
    }

    @Test
    fun `with both release switches off only the jar is offered`() = runTest {
        val v1 = on(gate = PlayGate(flagOn = true, debug = false, v2On = false, laterOn = false, betaOn = false))

        assertEquals(listOf(PlayPart.GoalJar), PlayPart.entries.filter(v1::offered))
    }

    @Test
    fun `the v2 switch brings back thanks and nothing else of play`() = runTest {
        val v2 = on(gate = PlayGate(flagOn = true, debug = false, v2On = true, laterOn = false, betaOn = false))

        assertEquals(listOf(PlayPart.GoalJar, PlayPart.Reactions), PlayPart.entries.filter(v2::offered))
    }

    @Test
    fun `the play beta switch brings stamps guesses and challenges with the run they need`() = runTest {
        val beta = on(gate = PlayGate(flagOn = true, debug = false, v2On = false, laterOn = false, betaOn = true))

        assertEquals(
            listOf(PlayPart.Run, PlayPart.Stamps, PlayPart.Guess, PlayPart.Challenge, PlayPart.GoalJar),
            PlayPart.entries.filter(beta::offered),
        )
    }

    @Test
    fun `the crew follows the main Play switch and no sub-switch`() = runTest {
        val release = PlayGate(flagOn = true, debug = false, v2On = false, laterOn = false, betaOn = false)

        assertTrue(on(PlayChoices(run = false, guess = false, challenges = false), release).crew().first())
        assertFalse(on(PlayChoices(on = false), release).crew().first())
        assertFalse(on(gate = PlayGate.Off).crew().first())
    }

    @Test
    fun `a sub-switch turns only its own parts off`() = runTest {
        val use = on(PlayChoices(guess = false))

        assertFalse(use(PlayPart.Guess).first())
        assertTrue(use(PlayPart.Run).first())
    }

    @Test
    fun `the run switch holds the stamps and the question with it`() = runTest {
        val use = on(PlayChoices(run = false))

        listOf(PlayPart.Run, PlayPart.Stamps, PlayPart.Question).forEach { assertFalse(use(it).first(), "$it") }
        assertTrue(use(PlayPart.Guess).first())
    }

    @Test
    fun `Remote Config off hides play whatever the switches say`() = runTest {
        assertFalse(on(gate = PlayGate(flagOn = false, debug = true)).invoke(PlayPart.Run).first())
    }

    @Test
    fun `a release build offers a part once it is checked on a phone`() = runTest {
        val release = on(gate = PlayGate(flagOn = true, debug = false))

        assertTrue(release.offered(PlayPart.Run))
    }
}
