package com.ptut.expense.design

import androidx.compose.ui.unit.IntSize
import kotlin.test.Test
import kotlin.test.assertEquals

class SkyGroundTest {

    @Test
    fun theGroundIsDrawnAtAnEighthOfTheWindow() = assertEquals(IntSize(135, 300), groundPictureSize(IntSize(1080, 2400)))

    @Test
    fun aTinyWindowStillHasAPicture() = assertEquals(IntSize(1, 1), groundPictureSize(IntSize(4, 4)))
}
