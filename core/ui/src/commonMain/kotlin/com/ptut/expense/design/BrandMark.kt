package com.ptut.expense.design

import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * The app's own mark, the shape the launcher draws: a white rounded square holding an ink P whose stem
 * ends like a torn bank slip, with a white coin in its counter (the slip P). The launcher's square has a pearl
 * sheen; here it is flat white, or its lower corner would fade into the page.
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
        pathData = addPathNodes(
            "M 44,23 H 69 A 28.5,28.5 0 0 1 69,80 H 60 V 105 L 53.75,98 L 47.5,105 L 41.25,98 L 35,105 V 32 A 9,9 0 0 1 44,23 Z",
        ),
        fill = SolidColor(Sky.onSurface),
    )
    addPath(
        pathData = addPathNodes("M 54.5,51.5 A 12.5,12.5 0 1 1 79.5,51.5 A 12.5,12.5 0 1 1 54.5,51.5 Z"),
        fill = SolidColor(Sky.raised),
    )
}.build()
