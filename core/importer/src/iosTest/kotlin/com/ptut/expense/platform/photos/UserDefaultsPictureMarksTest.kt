package com.ptut.expense.platform.photos

import platform.Foundation.NSUserDefaults
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

class UserDefaultsPictureMarksTest {

    private val suite = "picture-marks-test"
    private val defaults = NSUserDefaults(suiteName = suite)

    @AfterTest
    fun clear() = defaults.removePersistentDomainForName(suite)

    @Test
    fun `each list is kept apart and read back by the next launch`() {
        UserDefaultsPictureMarks(defaults).write("again", setOf("100|album/L0/040|asset/L0/001"))

        val next = UserDefaultsPictureMarks(NSUserDefaults(suiteName = suite))
        assertEquals(setOf("100|album/L0/040|asset/L0/001"), next.read("again"))
        assertEquals(emptySet(), next.read("ahead"))

        next.write("again", emptySet())
        assertEquals(emptySet(), next.read("again"))
    }
}
