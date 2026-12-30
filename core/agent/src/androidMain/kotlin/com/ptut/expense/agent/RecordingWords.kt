package com.ptut.expense.agent

/**
 * What a speech service makes of a recording. Google's hands over each part of the sentence as it reads it, and its
 * last answer is empty. A service that knows no parts leaves only its latest partial result.
 */
internal class RecordingWords {
    private val parts = mutableListOf<String>()
    private val scores = mutableListOf<Float>()
    private var latest: String? = null

    /** Null for silence. */
    val words: String? get() = parts.joinToString(" ").ifEmpty { latest }

    /** As sure as its least sure part, or null where the service gave no number. */
    val confidence: Float? get() = scores.minOrNull()

    private var guesses = emptyList<String>()

    /** What else the sentence may have been, the likeliest first. None for one in parts, whose guesses do not go together. */
    val others: List<String> get() = if (parts.size == 1) guesses else emptyList()

    fun part(words: String?, confidence: Float?, others: List<String> = emptyList()) {
        val said = words?.trim()?.ifEmpty { null } ?: return
        parts += said
        guesses = others.map(String::trim).filter { it.isNotEmpty() && it != said }.distinct()
        // A service with no number to give sends 0 or -1.
        confidence?.takeIf { it > 0f }?.let(scores::add)
    }

    fun soFar(words: String?) {
        latest = words?.trim()?.ifEmpty { null } ?: return
    }
}
