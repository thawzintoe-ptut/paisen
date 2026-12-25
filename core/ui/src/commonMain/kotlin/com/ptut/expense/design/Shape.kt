package com.ptut.expense.design

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

/**
 * The corners the app uses, named for their value: a semantic name would lie the moment two
 * components at different radii shared it. Roughly: 12–16 chips and tiles, 18–22 rows and cards,
 * 28 sheets.
 */
object PtutRadii {
    val r12 = RoundedCornerShape(12.dp)
    val r14 = RoundedCornerShape(14.dp)
    val r16 = RoundedCornerShape(16.dp)
    val r18 = RoundedCornerShape(18.dp)
    val r20 = RoundedCornerShape(20.dp)
    val r22 = RoundedCornerShape(22.dp)

    /** Every card on the ground, so all of them turn the same corner. */
    val card = r22
    val r28 = RoundedCornerShape(28.dp)
}

/** Only for the Material components that demand a [Shapes]. Screens read [PtutRadii]. */
val PtutShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = PtutRadii.r12,
    large = PtutRadii.r16,
    extraLarge = PtutRadii.r28,
)
