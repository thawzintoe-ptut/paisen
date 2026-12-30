package com.ptut.expense.design

import androidx.compose.ui.graphics.Color
import kotlin.math.abs
import kotlin.test.assertTrue

/** A drawn pixel against the colour it should be, with room for the rounding of a blend. */
internal fun assertNear(expected: Color, actual: Color, what: String) {
    val apart = maxOf(abs(expected.red - actual.red), abs(expected.green - actual.green), abs(expected.blue - actual.blue)) * 255
    assertTrue(apart <= ROUNDING, "$what: expected $expected, drew $actual")
}

private const val ROUNDING = 3f
