package com.ptut.expense.agent

import kotlinx.coroutines.delay
import java.io.IOException
import java.io.OutputStream
import kotlin.time.Duration.Companion.milliseconds

/**
 * Gives a recording to a speech service through a pipe, a little at a time, so that writing never waits for a service
 * that is not reading. [unread] is how much of it still sits in the pipe. It goes no faster than four times the speed it
 * was said at: given all at once, Google's service on the phone loses every word after a pause.
 */
internal class SoundGiver(private val sound: ByteArray, private val out: OutputStream, private val unread: () -> Int) {
    @Volatile
    private var given = 0

    /** False for a service that opened the microphone instead. */
    val isRead: Boolean get() = given > unread()

    suspend fun give() {
        try {
            out.use {
                while (given < sound.size) {
                    if (unread() <= IN_THE_PIPE) {
                        val size = minOf(AT_ONCE, sound.size - given)
                        it.write(sound, given, size)
                        it.flush()
                        given += size
                    }
                    delay(WAIT)
                }
            }
        } catch (_: IOException) {
            // The service has heard enough and hung up.
        }
    }

    private companion object {
        /** Together well under the 64 KB a pipe holds. */
        const val IN_THE_PIPE = 32_768

        /** A tenth of a second of sound. */
        const val AT_ONCE = SentenceRecorder.BYTES_PER_SECOND / 10
        val WAIT = 25.milliseconds
    }
}
