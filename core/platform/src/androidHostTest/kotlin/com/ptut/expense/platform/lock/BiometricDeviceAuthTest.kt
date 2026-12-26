package com.ptut.expense.platform.lock

import android.os.Build
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BiometricDeviceAuthTest {

    @Test
    fun `Android 9 cannot offer the PIN so App lock is not available`() {
        assertFalse(canAskPhoneLock(sdk = Build.VERSION_CODES.P, hasScreenLock = true))
    }

    @Test
    fun `Android 10 with a screen lock can ask`() {
        assertTrue(canAskPhoneLock(sdk = Build.VERSION_CODES.Q, hasScreenLock = true))
    }

    @Test
    fun `a phone with no screen lock cannot ask`() {
        assertFalse(canAskPhoneLock(sdk = Build.VERSION_CODES.Q, hasScreenLock = false))
    }
}
