package com.ptut.expense.ui.sky

import kotlin.test.Test
import kotlin.test.assertEquals

class TileColumnsTest {

    @Test
    fun theCardsStandTwoAcrossWhileEveryFigureFits() {
        assertEquals(2, tileColumns(fontScale = 1f, columnWidth = 150f, figureWidths = listOf(120f, 150f)))
    }

    @Test
    fun oneFigureTooWideTakesEveryCardToItsOwnRow() {
        assertEquals(1, tileColumns(fontScale = 1f, columnWidth = 150f, figureWidths = listOf(120f, 160f)))
    }

    @Test
    fun largeTextTakesEveryCardToItsOwnRow() {
        assertEquals(1, tileColumns(fontScale = 1.3f, columnWidth = 150f, figureWidths = listOf(120f)))
    }
}
