package com.ptut.expense.design

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

private const val COIN =
    "M 55,43.5 A 22,22 0 1 1 99,43.5 A 22,22 0 1 1 55,43.5 Z"

private const val COIN_FACE =
    "M 62.48,43.5 A 14.52,14.52 0 1 1 91.52,43.5 A 14.52,14.52 0 1 1 62.48,43.5 Z"

private const val POCKET =
    "M 24,50 C 24,41 31.5,37 38.5,41 C 57,51.5 70,62.5 97,63 C 101.5,63.1 104,65.6 104,70 V 79 " +
        "A 25,25 0 0 1 79,104 H 49 A 25,25 0 0 1 24,79 Z"

/**
 * The app's own mark, the shape the launcher draws: a white rounded square holding a navy pocket with a slanted
 * opening and a yellow coin tucked in its low side. The launcher's square is shaded; here it is flat white, or its
 * lower corner would fade into the page.
 *
 * Not a [PtutIcon]: this is artwork, not a glyph. It keeps its own colours, as a
 * launcher icon does, so it is drawn with `Image`, not tinted with `Icon`.
 *
 * Drawn in a 128-unit box, the 1024 iOS icon divided by 8, so the launcher layers share its numbers.
 * The square keeps p23's corner (9 of 30).
 */
val PtutBrandMark: ImageVector = ImageVector.Builder(
    name = "ptut-brand-mark",
    defaultWidth = 30.dp,
    defaultHeight = 30.dp,
    viewportWidth = 128f,
    viewportHeight = 128f,
).apply {
    addPath(
        pathData = addPathNodes(
            "M 38.4,0 H 89.6 A 38.4,38.4 0 0 1 128,38.4 V 89.6 A 38.4,38.4 0 0 1 89.6,128 H 38.4 " +
                "A 38.4,38.4 0 0 1 0,89.6 V 38.4 A 38.4,38.4 0 0 1 38.4,0 Z",
        ),
        fill = SolidColor(Sky.raised),
    )
    addPath(
        pathData = addPathNodes(COIN),
        fill = Brush.linearGradient(
            0f to Color(0xFFFFE08A),
            0.5f to Sky.attention,
            1f to Sky.attention,
            start = Offset(61.6f, 28.1f),
            end = Offset(92.4f, 58.9f),
        ),
    )
    addPath(
        pathData = addPathNodes(COIN_FACE),
        fill = Brush.linearGradient(
            0f to Color(0xFFFFBE1F),
            1f to Color(0xFFFFD665),
            start = Offset(66f, 32.5f),
            end = Offset(88f, 54.5f),
        ),
    )
    addPath(
        pathData = addPathNodes(POCKET),
        fill = Brush.linearGradient(
            0f to Sky.accent,
            0.4f to Color(0xFF2C2C80),
            1f to Sky.primary,
            start = Offset(26f, 40f),
            end = Offset(100f, 108f),
        ),
    )
    addPath(
        pathData = addPathNodes(POCKET),
        fill = Brush.radialGradient(
            0f to Sky.chartRest.copy(alpha = 0.7f),
            0.45f to Sky.chartRest.copy(alpha = 0.315f),
            1f to Sky.chartRest.copy(alpha = 0f),
            center = Offset(75f, 59f),
            radius = 30f,
        ),
    )
}.build()
