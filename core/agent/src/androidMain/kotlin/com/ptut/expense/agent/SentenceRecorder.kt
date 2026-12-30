package com.ptut.expense.agent

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Records one sentence, or one word where it [expectsShort]. It stays in memory and is dropped once it is read. */
internal class SentenceRecorder(
    private val expectsShort: Boolean,
    /** A finger is on the mic: see [SpeechInput.hold]. */
    private val isHeld: () -> Boolean,
    private val onLoudness: (Float) -> Unit,
) {
    @Volatile
    private var stopped = false

    /** Ends the sentence now. */
    fun stop() {
        stopped = true
    }

    /** Empty where nobody spoke, and null where the microphone would not open. */
    @SuppressLint("MissingPermission") // AndroidSpeechInput asks for it first.
    suspend fun record(): ByteArray? = withContext(Dispatchers.IO) {
        val smallest = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, ENCODING)
        if (smallest <= 0) return@withContext null
        val mic = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE, AudioFormat.CHANNEL_IN_MONO, ENCODING, maxOf(smallest, BYTES_PER_SECOND))
        try {
            if (mic.state != AudioRecord.STATE_INITIALIZED) return@withContext null
            mic.startRecording()
            val finder = SentenceFinder(expectsShort)
            val pieces = mutableListOf<ShortArray>()
            do {
                ensureActive()
                val piece = ShortArray(SentenceFinder.PIECE)
                // An error, or a microphone another app has taken.
                if (mic.read(piece, 0, piece.size) != piece.size) return@withContext null
                pieces += piece
                val loudness = piece.loudness()
                onLoudness(voiceLevel(loudness))
            } while (!finder.isOver(loudness, isHeld()) && !stopped)
            finder.start?.let { pieces.drop(it).asSound() } ?: ByteArray(0)
        } finally {
            mic.release()
        }
    }

    /** With a little silence after it: a tap can end the sentence on its last word, and a service waits for a pause. */
    private fun List<ShortArray>.asSound(): ByteArray {
        val sound = ByteBuffer.allocate(size * SentenceFinder.PIECE * Short.SIZE_BYTES + BYTES_PER_SECOND / 2).order(ByteOrder.LITTLE_ENDIAN)
        forEach { piece -> piece.forEach(sound::putShort) }
        return sound.array()
    }

    companion object {
        const val RATE = 16_000
        const val ENCODING = AudioFormat.ENCODING_PCM_16BIT
        const val BYTES_PER_SECOND = RATE * Short.SIZE_BYTES
    }
}
