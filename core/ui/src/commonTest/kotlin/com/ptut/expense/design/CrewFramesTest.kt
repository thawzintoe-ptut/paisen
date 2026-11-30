package com.ptut.expense.design

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CrewFramesTest {

    private val steps = (0..200).map { it / 200f }

    @Test
    fun `every mood starts with its feet on the ground`() {
        CrewMood.entries.forEach { mood ->
            assertEquals(0f, crewStill(mood).lift, "$mood")
        }
    }

    @Test
    fun `every loop ends where it starts`() {
        CrewMood.entries.forEach { mood ->
            val first = crewFrameAt(mood, 0f)
            val last = crewFrameAt(mood, 1f)

            assertTrue(abs(first.lift - last.lift) < NEAR, "$mood lift")
            assertTrue(abs(first.tilt - last.tilt) < NEAR, "$mood tilt")
            assertTrue(abs(first.shift - last.shift) < NEAR, "$mood shift")
            assertTrue(abs(first.wave - last.wave) < NEAR, "$mood wave")
        }
    }

    @Test
    fun `no mood sinks below the ground`() {
        CrewMood.entries.forEach { mood ->
            assertTrue(steps.all { crewFrameAt(mood, it).lift >= 0f }, "$mood")
        }
    }

    @Test
    fun `standing blinks but keeps its eyes open most of the time`() {
        val eyes = steps.map { crewFrameAt(CrewMood.Idle, it).eyeOpen }

        assertTrue(eyes.any { it < 0.5f }, "it blinks")
        assertTrue(eyes.count { it == 1f } > eyes.size * 0.8, "and is open for the rest")
    }

    @Test
    fun `standing waves once and then rests its arm`() {
        val waves = steps.map { crewFrameAt(CrewMood.Idle, it).wave }

        assertTrue(waves.any { it > 20f })
        assertEquals(0f, waves.first())
        assertEquals(0f, waves.last())
    }

    @Test
    fun `walking never lifts both feet`() {
        steps.forEach { at ->
            val frame = crewFrameAt(CrewMood.Walk, at)

            assertTrue(frame.leftStep == 0f || frame.rightStep == 0f, "at $at")
        }
    }

    @Test
    fun `a cheer hops and then stands still`() {
        val hops = steps.filter { it < 0.36f }.map { crewFrameAt(CrewMood.Cheer, it).lift }
        val rest = steps.filter { it > 0.4f }.map { crewFrameAt(CrewMood.Cheer, it) }

        assertTrue(hops.any { it > 8f }, "it leaves the ground")
        assertTrue(rest.all { it.lift == 0f && it.extraAlpha == 0f }, "then rests, sparkle gone")
    }

    @Test
    fun `sleep keeps its eyes shut`() {
        assertTrue(steps.all { crewFrameAt(CrewMood.Sleep, it).eyeOpen == 0f })
    }

    @Test
    fun `each mood has its own loop under five seconds`() {
        val motion = PtutMotion.Default

        CrewMood.entries.forEach { mood ->
            assertTrue(motion.crewLoop(mood).inMillis in 1..5_000, "$mood")
        }
    }

    private companion object {
        const val NEAR = 0.01f
    }
}
