package com.ptut.expense.design

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.time.Duration

/** The four characters of the money crew. */
enum class CrewKind { Money, Bank, Jar, Slip }

/** What a character is doing. The face and arms carry the mood, so a still frame still reads. */
enum class CrewMood { Idle, Walk, Cheer, Sleep, Worry, Surprise }

/**
 * One frame of a character, in the units of its 64 by 72 box. [lift] is how far the feet are off
 * the ground and is never below zero; [wave] is the right arm's angle in degrees.
 */
data class CrewFrame(
    val lift: Float = 0f,
    val shift: Float = 0f,
    val tilt: Float = 0f,
    val stretchX: Float = 1f,
    val stretchY: Float = 1f,
    val eyeOpen: Float = 1f,
    val wave: Float = 0f,
    val leftStep: Float = 0f,
    val rightStep: Float = 0f,
    /** The z, the sweat drop or the sparkle: how far along its path it is, and how visible. */
    val extraAt: Float = 0f,
    val extraAlpha: Float = 0f,
)

/** The frame of [mood] at [progress] through its loop, 0 to 1. Every loop ends where it starts. */
fun crewFrameAt(mood: CrewMood, progress: Float): CrewFrame = when (mood) {
    CrewMood.Idle, CrewMood.Surprise -> idleFrameAt(progress)
    CrewMood.Walk -> walkFrameAt(progress)
    CrewMood.Cheer -> cheerFrameAt(progress)
    CrewMood.Sleep -> sleepFrameAt(progress)
    CrewMood.Worry -> worryFrameAt(progress)
}

/** The frame reduced motion holds: the loop's first, with the feet on the ground. */
fun crewStill(mood: CrewMood): CrewFrame = crewFrameAt(mood, 0f)

/** How long one loop of [mood] takes. */
fun PtutMotion.crewLoop(mood: CrewMood): Duration = when (mood) {
    CrewMood.Idle, CrewMood.Surprise -> crewIdle
    CrewMood.Walk -> crewWalk
    CrewMood.Cheer -> crewCheer
    CrewMood.Sleep -> crewSleep
    CrewMood.Worry -> crewWorry
}

/** Two slow bobs, two blinks and one small wave. */
private fun idleFrameAt(progress: Float): CrewFrame {
    val bob = swell(progress * IDLE_BOBS)
    return CrewFrame(
        lift = IDLE_LIFT * bob,
        stretchX = 1f + SQUASH - 2f * SQUASH * bob,
        stretchY = 1f - SQUASH + 2f * SQUASH * bob,
        eyeOpen = blinkAt(progress),
        wave = waveAt(progress),
    )
}

/** Two steps a loop: the body sways and the foot on the far side lifts. */
private fun walkFrameAt(progress: Float): CrewFrame {
    val sway = sin(TURN * progress)
    return CrewFrame(
        lift = WALK_LIFT * abs(sway),
        tilt = WALK_TILT * sway,
        leftStep = STEP * max(0f, sway),
        rightStep = STEP * max(0f, -sway),
    )
}

/** A big hop, a small hop, then standing for the rest of the loop. */
private fun cheerFrameAt(progress: Float): CrewFrame {
    val lift = when {
        progress < FIRST_HOP_END -> FIRST_HOP * sin(HALF_TURN * progress / FIRST_HOP_END)
        progress < SECOND_HOP_END -> SECOND_HOP * sin(HALF_TURN * (progress - FIRST_HOP_END) / (SECOND_HOP_END - FIRST_HOP_END))
        else -> 0f
    }
    val air = lift / FIRST_HOP
    return CrewFrame(
        lift = max(0f, lift),
        stretchX = 1f - SQUASH * air,
        stretchY = 1f + SQUASH * air,
        extraAt = (progress / SECOND_HOP_END).coerceAtMost(1f),
        extraAlpha = if (progress < SECOND_HOP_END) max(0f, sin(HALF_TURN * progress / SECOND_HOP_END)) else 0f,
    )
}

/** One long breath, eyes shut, and a z drifting up. */
private fun sleepFrameAt(progress: Float): CrewFrame {
    val breath = swell(progress)
    return CrewFrame(
        stretchX = 1f + SQUASH * breath,
        stretchY = 1f + 2f * SQUASH * breath,
        eyeOpen = 0f,
        extraAt = progress,
        extraAlpha = max(0f, sin(HALF_TURN * progress)),
    )
}

/** A small side-to-side shake and a sweat drop falling. */
private fun worryFrameAt(progress: Float): CrewFrame = CrewFrame(
    shift = WORRY_SHAKE * sin(TURN * WORRY_SHAKES * progress),
    eyeOpen = blinkAt(progress),
    extraAt = progress,
    extraAlpha = max(0f, sin(HALF_TURN * progress)),
)

/** 0 at the start and end of each whole turn, 1 in the middle. */
private fun swell(turns: Float): Float = (1f - cos(TURN * turns)) / 2f

/** Open, but for two short blinks a loop. */
private fun blinkAt(progress: Float): Float =
    Blinks.minOf { at -> (abs(progress - at) / BLINK_HALF).coerceAtMost(1f) }.coerceAtLeast(EYE_SHUT)

/** The arm goes up and down twice inside its window and rests outside it. */
private fun waveAt(progress: Float): Float {
    if (progress !in WAVE_FROM..WAVE_TO) return 0f
    val at = (progress - WAVE_FROM) / (WAVE_TO - WAVE_FROM)
    return WAVE_ANGLE * abs(sin(TURN * at))
}

/** 2π and π as floats; written out because a float from a double breaks FR-9's source rule. */
private const val TURN = 6.2831855f
private const val HALF_TURN = 3.1415927f

private const val IDLE_BOBS = 2f
private const val IDLE_LIFT = 3f
private const val SQUASH = 0.03f
private val Blinks = listOf(0.32f, 0.82f)
private const val BLINK_HALF = 0.025f
private const val EYE_SHUT = 0.1f
private const val WAVE_FROM = 0.55f
private const val WAVE_TO = 0.9f
private const val WAVE_ANGLE = 34f

private const val WALK_LIFT = 3f
private const val WALK_TILT = 5f
private const val STEP = 4f

private const val FIRST_HOP = 11f
private const val SECOND_HOP = 6f
private const val FIRST_HOP_END = 0.2f
private const val SECOND_HOP_END = 0.36f

private const val WORRY_SHAKE = 1f
private const val WORRY_SHAKES = 3f
