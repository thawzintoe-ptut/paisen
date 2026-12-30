package com.ptut.expense.agent

import kotlin.math.abs
import kotlin.math.ln

/**
 * Finds the one sentence in what the microphone hears, from how loud each [PIECE] of sound is. After a sound as short as a
 * beep or a cough it waits longer for the words, unless it [expectsShort] ones, such as "yes".
 */
internal class SentenceFinder(private val expectsShort: Boolean = false) {
    /** The last two seconds: the quietest piece in them is the room. */
    private val recent = ArrayDeque<Int>()
    private var pieces = 0
    private var loudInARow = 0
    private var quietInARow = 0
    private var firstWord: Int? = null
    private var loudSinceThen = 0

    /** The first piece worth keeping, or null while nobody has spoken. */
    val start: Int? get() = firstWord?.let { (it - LEAD).coerceAtLeast(0) }

    /** Takes the next piece. True once the sentence is over, or nobody is going to speak. While the mic [isHeld] only its limit ends it. */
    fun isOver(loudness: Int, isHeld: Boolean = false): Boolean {
        pieces++
        if (pieces > WARM_UP) recent += loudness
        if (recent.size > ROOM_WINDOW) recent.removeFirst()
        if (loudness > maxOf((recent.minOrNull() ?: 0) * ABOVE_ROOM, FAINTEST)) {
            loudInARow++
            quietInARow = 0
        } else {
            quietInARow++
            loudInARow = 0
        }
        if (firstWord == null && loudInARow == WORD) {
            firstWord = pieces - WORD
            loudSinceThen = WORD
        } else if (loudInARow > 0) {
            loudSinceThen++
        }
        if (isHeld) return pieces - (firstWord ?: 0) >= LONGEST_HELD
        val since = firstWord ?: return pieces >= PATIENCE
        val pause = if (expectsShort || loudSinceThen >= SENTENCE) PAUSE else PAUSE_AFTER_NOISE
        return quietInARow >= pause || pieces - since >= LONGEST
    }

    companion object {
        /** Samples in a piece: a twentieth of a second. Every number below but the two loudnesses counts pieces. */
        const val PIECE = 800

        /** A microphone often starts with a moment of nothing, which is not how quiet the room is. */
        private const val WARM_UP = 2
        private const val ROOM_WINDOW = 40
        private const val ABOVE_ROOM = 3

        /** Android asks for about this much from a soft voice at arm's length. */
        private const val FAINTEST = 40
        private const val WORD = 3
        private const val LEAD = 10

        /** Less sound than this may be no word at all. */
        private const val SENTENCE = 10
        private const val PAUSE = 24
        private const val PAUSE_AFTER_NOISE = 50
        private const val PATIENCE = 120

        /** A television never pauses, and what the microphone hears goes online. */
        private const val LONGEST = 200
        private const val LONGEST_HELD = 400
    }
}

/** [loudness] from 0 to 1 as an ear hears it, where twice as loud is one step and not twice the sound. */
internal fun voiceLevel(loudness: Int): Float =
    if (loudness <= QUIET) 0f else (ln(loudness / QUIET) / ln(LOUD / QUIET)).coerceAtMost(1f)

/** A quiet room, and a voice close to the phone. */
private const val QUIET = 40f
private const val LOUD = 4_000f

/** How loud these samples are together. */
internal fun ShortArray.loudness(): Int = sumOf { abs(it.toInt()) } / size
