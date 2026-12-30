package com.ptut.expense.agent

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.OutputStream
import java.io.PipedInputStream
import java.io.PipedOutputStream
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

class SoundGiverTest {
    private val sound = ByteArray(200_000) { it.toByte() }

    @Test
    fun `a service that reads gets the whole recording and then its end`() = runTest {
        val end = PipedInputStream(PIPE)
        val giver = SoundGiver(sound, PipedOutputStream(end), end::available)

        launch { giver.give() }
        val read = withContext(Dispatchers.IO) {
            // Interrupted, or a recording that never ends would hang the run.
            withTimeout(10.seconds) { runInterruptible { end.readBytes() } }
        }

        assertContentEquals(sound, read)
        assertTrue(giver.isRead)
    }

    /** Given all at once, Google's service on the phone loses what comes after a pause. */
    @Test
    fun `it is given at four times the speed it was said`() = runTest {
        val given = ByteArrayOutputStream()

        SoundGiver(ByteArray(4 * SentenceRecorder.BYTES_PER_SECOND), given) { 0 }.give()

        assertEquals(4 * SentenceRecorder.BYTES_PER_SECOND, given.size())
        assertTrue(currentTime in 900..1_100, "took $currentTime ms")
    }

    @Test
    fun `a service that never reads is noticed and nothing hangs`() = runTest {
        val end = PipedInputStream(PIPE)
        val giver = SoundGiver(sound, PipedOutputStream(end), end::available)

        val giving = backgroundScope.launch { giver.give() }
        advanceTimeBy(5.seconds)

        assertFalse(giver.isRead)
        assertTrue(giving.isActive)
        giving.cancel()
    }

    @Test
    fun `a short recording left in the pipe was not read`() = runTest {
        val end = PipedInputStream(PIPE)
        val giver = SoundGiver(ByteArray(100), PipedOutputStream(end), end::available)

        giver.give()

        assertFalse(giver.isRead)
    }

    @Test
    fun `a service that hangs up early ends it`() = runTest {
        val broken = object : OutputStream() {
            override fun write(b: Int) = throw IOException("broken pipe")
        }

        SoundGiver(sound, broken) { 0 }.give()
    }

    private companion object {
        const val PIPE = 65_536
    }
}
