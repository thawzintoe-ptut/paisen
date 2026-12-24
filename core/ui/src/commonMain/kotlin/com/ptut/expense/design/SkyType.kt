package com.ptut.expense.design

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.ptut.expense.resources.Res
import com.ptut.expense.resources.fraunces_variable
import com.ptut.expense.resources.geist_bold
import com.ptut.expense.resources.geist_light
import com.ptut.expense.resources.geist_medium
import com.ptut.expense.resources.geist_mono_regular
import com.ptut.expense.resources.geist_mono_semibold
import com.ptut.expense.resources.geist_regular
import com.ptut.expense.resources.geist_semibold
import org.jetbrains.compose.resources.Font

/** One family for every Sky role: its cuts run from the 300 the amounts use to the 700 an eyebrow needs. */
@Composable
internal fun geistFamily() = FontFamily(
    Font(Res.font.geist_light, FontWeight.Light),
    Font(Res.font.geist_regular, FontWeight.Normal),
    Font(Res.font.geist_medium, FontWeight.Medium),
    Font(Res.font.geist_semibold, FontWeight.SemiBold),
    Font(Res.font.geist_bold, FontWeight.Bold),
)

/** Geist Mono, the day receipt's face only (#120, p09). Two cuts: the lines and the heading and total. */
@Composable
internal fun geistMonoFamily() = FontFamily(
    Font(Res.font.geist_mono_regular, FontWeight.Normal),
    Font(Res.font.geist_mono_semibold, FontWeight.SemiBold),
)

/** Fraunces, the soft serif of amounts and, in English, of titles. One file holds every cut, so each family names its [weight]. */
@Composable
internal fun frauncesFamily(weight: Int) = FontFamily(
    Font(
        Res.font.fraunces_variable,
        FontWeight.Normal,
        variationSettings = FontVariation.Settings(
            FontVariation.weight(weight),
            FontVariation.Setting("SOFT", 60f),
            FontVariation.Setting("WONK", 0f),
            FontVariation.Setting("opsz", 30f),
        ),
    ),
)

internal const val AMOUNT_WEIGHT = 360
internal const val WORD_WEIGHT = 400

/**
 * Sky's slots are p02's sizes, line heights and tracking: titles in [words] when given, the rest in
 * Geist. Sky draws no 600, so a SemiBold slot drops to Medium. Beside [words] a title asks for Normal,
 * or a `฿` the phone's font fills in would stand out bold.
 */
internal fun skyTypography(geist: FontFamily, words: FontFamily? = null): Typography =
    (if (words == null) typographyOf(geist, geist) else typographyOf(words, geist, titles = FontWeight.Normal)).atMostMedium()

/**
 * Sky's own roles, measured from its artboards where they and p02 disagree (spec 2026-10-09,
 * sections 5 and 6). Amounts are in [amounts], and titles and names in [words], the same serif a little
 * heavier. The currency sign and everything under 15sp stay in [geist].
 */
internal fun skyTypeOf(geist: FontFamily, mono: FontFamily = geist, amounts: FontFamily = geist, words: FontFamily = amounts) = PtutType(
    hero = style(amounts, 52f, FontWeight.Normal, 0.92.em, (-0.04).em),
    heroSymbol = style(geist, 26f, FontWeight.Normal, 1.2.em),
    heroFraction = style(amounts, 30f, FontWeight.Normal, 1.2.em),
    report = style(amounts, 64f, FontWeight.Normal, 1.1.em, (-0.045).em).snug(),
    reportSymbol = style(geist, 27f, FontWeight.Normal, 1.2.em),
    day = style(amounts, 88f, FontWeight.Normal, 1.05.em, (-0.045).em).snug(),
    daySymbol = style(geist, 34f, FontWeight.Normal, 1.2.em),
    raisedFraction = style(amounts, 28f, FontWeight.Normal, 1.2.em, (-0.02).em),
    tile = style(amounts, 25f, FontWeight.Normal, 30.sp, (-0.02).em),
    display = style(words, 52f, FontWeight.Normal, 52.sp, (-0.04).em),
    screenTitle = style(words, 34f, FontWeight.Normal, 40.sp, (-0.02).em),
    // Fraunces looks smaller than Geist, so a title, a name and an amount are a step or two larger than their Geist neighbours.
    sectionTitle = style(words, 17f, FontWeight.Normal, 22.sp),
    rowName = style(words, 16f, FontWeight.Normal, 22.sp),
    rowAmount = style(amounts, 16f, FontWeight.Normal, 22.sp),
    listHeadline = style(geist, 15f, FontWeight.Medium, 20.sp),
    meta = style(geist, 13f, FontWeight.Normal, 18.sp),
    eyebrow = style(geist, 12f, FontWeight.Bold, 16.sp, 0.08.em),
    // headlineMedium and displaySmall at the one weight Fraunces has here.
    sheetTitle = style(words, 24f, FontWeight.Normal, 30.sp, (-0.02).em),
    pageTitle = style(words, 28f, FontWeight.Normal, 34.sp, (-0.02).em),
    // p09's receipt, measured off the artboard: lines at 14, the heading spaced out, the total large.
    receipt = style(mono, 14f, FontWeight.Normal, 22.sp),
    receiptHeading = style(mono, 13f, FontWeight.SemiBold, 18.sp, 0.2.em),
    receiptTotal = style(mono, 26f, FontWeight.SemiBold, 32.sp),
)

/** The serif asks for a line taller than its size; the two largest amounts keep to their own, so nothing drifts away from them. */
private fun TextStyle.snug() = copy(lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Proportional, LineHeightStyle.Trim.None))

private fun Typography.atMostMedium() = copy(
    displayLarge = displayLarge.atMostMedium(),
    displayMedium = displayMedium.atMostMedium(),
    displaySmall = displaySmall.atMostMedium(),
    headlineLarge = headlineLarge.atMostMedium(),
    headlineMedium = headlineMedium.atMostMedium(),
    headlineSmall = headlineSmall.atMostMedium(),
    titleLarge = titleLarge.atMostMedium(),
    titleMedium = titleMedium.atMostMedium(),
    titleSmall = titleSmall.atMostMedium(),
    bodyLarge = bodyLarge.atMostMedium(),
    bodyMedium = bodyMedium.atMostMedium(),
    bodySmall = bodySmall.atMostMedium(),
    labelLarge = labelLarge.atMostMedium(),
    labelMedium = labelMedium.atMostMedium(),
    labelSmall = labelSmall.atMostMedium(),
)

private fun TextStyle.atMostMedium(): TextStyle {
    val weight = fontWeight ?: FontWeight.Normal
    return if (weight > FontWeight.Medium) copy(fontWeight = FontWeight.Medium) else this
}
