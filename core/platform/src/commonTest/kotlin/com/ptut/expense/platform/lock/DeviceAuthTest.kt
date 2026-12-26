package com.ptut.expense.platform.lock

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DeviceAuthTest {

    @Test
    fun `the phone's answer decides on a phone with a screen lock`() = runTest {
        assertTrue(Phone(secure = true, answer = true).passes("why"))
        assertFalse(Phone(secure = true, answer = false).passes("why"))
    }

    @Test
    fun `a phone whose screen lock was removed has nothing to ask with so nobody is shut out`() = runTest {
        val phone = Phone(secure = false, answer = false)

        assertTrue(phone.passes("why"))
        assertEquals(0, phone.asked)
    }

    private class Phone(private val secure: Boolean, private val answer: Boolean) : DeviceAuth {
        var asked = 0
            private set

        override fun isAvailable(): Boolean = secure

        override suspend fun authenticate(reason: String): Boolean {
            asked++
            return answer
        }
    }
}
