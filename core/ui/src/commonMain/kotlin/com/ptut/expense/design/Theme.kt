package com.ptut.expense.design

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider

/**
 * Pure commonMain — no expect/actual, because dynamic color is off.
 *
 * Dynamic color needs an Android Context and only exists on Android 12+, so switching it on
 * would make the two platforms different products. It would also let the wallpaper move the
 * hues, which undermines the one signal that has to stay constant in a money app.
 *
 * Light on every phone, whatever its dark setting says.
 */
@Composable
fun PtutTheme(content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalPtutColors provides ptutColorsOf(Sky),
        LocalPtutMotion provides PtutMotion.Default,
        // Read once, at the top, so no screen has to ask. Page 06: "Both honour the system
        // reduce-motion flag without a separate build."
        LocalReduceMotion provides systemReduceMotion(),
        LocalPtutType provides rememberPtutType(),
        LocalGroundPicture provides rememberGroundPicture(Sky),
    ) {
        MaterialTheme(
            colorScheme = lightScheme(Sky),
            typography = ptutTypography(),
            shapes = PtutShapes,
            content = content,
        )
    }
}
