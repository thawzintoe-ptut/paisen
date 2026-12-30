package com.ptut.expense.design

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.ptut.expense.locale.AppText
import com.ptut.expense.locale.Language

/**
 * Tabular figures, on everything.
 *
 * The design marks the money roles tabular, but a slot is not a role: `titleMedium` sets a row's
 * amount and the merchant beside it, so one slot cannot be tabular for one and proportional for
 * the other. Every number in this app is worth aligning anyway — amounts, counts, elapsed times —
 * and the feature only touches digits, so applying it once here is the rule that cannot be
 * forgotten at a call site. It replaces the sixteen `.merge(MoneyTextStyle)` calls that did.
 */
private const val TABULAR_FIGURES = "tnum"

internal fun style(
    family: FontFamily,
    size: Float,
    weight: FontWeight,
    lineHeight: TextUnit,
    tracking: TextUnit = 0.em,
) = TextStyle(
    fontFamily = family,
    fontSize = size.sp,
    fontWeight = weight,
    lineHeight = lineHeight,
    letterSpacing = tracking,
    fontFeatureSettings = TABULAR_FIGURES,
)

/** Material's slots; [skyTypography] says what it keeps from the table below. */
@Composable
fun ptutTypography(): Typography {
    val sky = skyTypography(geistFamily())
    return if (drawnInPhoneFont()) sky.inPhoneFont() else sky
}

/** Read once per composition: `App` rebuilds everything below it when the language changes. */
private fun drawnInPhoneFont() = when (AppText.language.value) {
    Language.English -> false
    Language.Burmese, Language.Thai -> true
}

/**
 * Geist has no Myanmar or Thai letters, so the phone draws them in its own font. Both scripts stack
 * marks above and below the line, and Geist's fixed line heights would let two lines touch: Thai takes
 * its font's own, Burmese [inBurmeseLines]. Tracking is left at zero for the same reason.
 */
private fun TextStyle.inPhoneFont() = copy(letterSpacing = 0.em).run { if (inBurmese()) inBurmeseLines() else copy(lineHeight = TextUnit.Unspecified) }

private fun inBurmese() = AppText.language.value == Language.Burmese

/**
 * Android's Burmese font asks for a line 2.18 times its size, while its letters fill 1.54 of it. Tight
 * is what takes the rest away over the first line and under the last too.
 */
internal fun TextStyle.inBurmeseLines() = shortLines(LineHeightStyle.Alignment.Center)

/** Digits hang less than letters do, and a ၆ is as tall as the line, so more of theirs stands over them. */
private fun TextStyle.inBurmeseDigits() = shortLines(LineHeightStyle.Alignment(0.6f))

private fun TextStyle.shortLines(alignment: LineHeightStyle.Alignment) =
    copy(lineHeight = BURMESE_LINE, lineHeightStyle = LineHeightStyle(alignment, LineHeightStyle.Trim.Both, LineHeightStyle.Mode.Tight))

private val BURMESE_LINE = 1.6.em

internal fun Typography.inPhoneFont() = copy(
    displayLarge = displayLarge.inPhoneFont(),
    displayMedium = displayMedium.inPhoneFont(),
    displaySmall = displaySmall.inPhoneFont(),
    headlineLarge = headlineLarge.inPhoneFont(),
    headlineMedium = headlineMedium.inPhoneFont(),
    headlineSmall = headlineSmall.inPhoneFont(),
    titleLarge = titleLarge.inPhoneFont(),
    titleMedium = titleMedium.inPhoneFont(),
    titleSmall = titleSmall.inPhoneFont(),
    bodyLarge = bodyLarge.inPhoneFont(),
    bodyMedium = bodyMedium.inPhoneFont(),
    bodySmall = bodySmall.inPhoneFont(),
    labelLarge = labelLarge.inPhoneFont(),
    labelMedium = labelMedium.inPhoneFont(),
    labelSmall = labelSmall.inPhoneFont(),
)

/** The word roles, and in Burmese the names, amounts and receipt too: their digits are Burmese as well. */
internal fun PtutType.inPhoneFont() = (if (inBurmese()) withBurmeseDigits() else this).copy(
    // Smaller than in English: at 52 the tall marks of one line ran into the line above.
    display = display.copy(fontSize = 40.sp, fontWeight = FontWeight.Light).inPhoneFont(),
    screenTitle = screenTitle.inPhoneFont(),
    sectionTitle = sectionTitle.copy(fontSize = 16.sp).inPhoneFont(),
    listHeadline = listHeadline.inPhoneFont(),
    meta = meta.inPhoneFont(),
    eyebrow = eyebrow.inPhoneFont(),
    sheetTitle = sheetTitle.copy(fontWeight = FontWeight.Light).inPhoneFont(),
    pageTitle = pageTitle.copy(fontWeight = FontWeight.Light).inPhoneFont(),
)

private fun PtutType.withBurmeseDigits() = copy(
    hero = hero.inBurmeseDigits(),
    heroFraction = heroFraction.inBurmeseDigits(),
    report = report.inBurmeseDigits(),
    day = day.inBurmeseDigits(),
    raisedFraction = raisedFraction.inBurmeseDigits(),
    tile = tile.inBurmeseDigits(),
    rowName = rowName.inBurmeseLines(),
    rowAmount = rowAmount.inBurmeseLines(),
    receipt = receipt.inBurmeseLines(),
    receiptHeading = receiptHeading.inBurmeseLines(),
    receiptTotal = receiptTotal.inBurmeseDigits(),
)

/**
 * The handoff's type table on Material's slots. The half-steps are real values, not rounded — the
 * design sets 12.5 and 15.5 and the difference is visible at a row's size.
 *
 * Display sizes carry negative tracking because large text set at zero reads loose; the design
 * puts that between −0.02 and −0.04em and the larger the size, the tighter it goes.
 */
internal fun typographyOf(family: FontFamily): Typography = Typography(
    displayLarge = style(family, 40f, FontWeight.SemiBold, 46.sp, (-0.03).em),
    displayMedium = style(family, 34f, FontWeight.SemiBold, 40.sp, (-0.03).em),
    displaySmall = style(family, 28f, FontWeight.SemiBold, 34.sp, (-0.02).em),
    headlineLarge = style(family, 26f, FontWeight.SemiBold, 32.sp, (-0.02).em),
    headlineMedium = style(family, 24f, FontWeight.SemiBold, 30.sp, (-0.02).em),
    headlineSmall = style(family, 22f, FontWeight.SemiBold, 28.sp, (-0.02).em),
    titleLarge = style(family, 20f, FontWeight.SemiBold, 26.sp, (-0.02).em),
    titleMedium = style(family, 16f, FontWeight.Medium, 22.sp),
    titleSmall = style(family, 14.5f, FontWeight.Medium, 20.sp),
    // Reading text a step up from the handoff (UX pass, Nov 2026): main text 16 at 1.5, the rest
    // 14 and 13, so nothing a sentence is set in falls under 13 or reads cramped on a phone.
    bodyLarge = style(family, 16f, FontWeight.Normal, 24.sp),
    bodyMedium = style(family, 14f, FontWeight.Normal, 21.sp),
    bodySmall = style(family, 13f, FontWeight.Normal, 19.sp),
    labelLarge = style(family, 14f, FontWeight.Medium, 19.sp),
    labelMedium = style(family, 12.5f, FontWeight.Medium, 17.sp),
    // 12 is the floor for any label (was 11.5).
    labelSmall = style(family, 12f, FontWeight.Medium, 16.sp),
)

/**
 * The roles Material has no slot for, carried the way [PtutColors] carries the extra colours.
 *
 * The three money sizes are separate roles rather than one reused slot on purpose: the hero on
 * Today, the amount on the add sheet and the total on Reports are 52, 48 and 46, and folding any
 * two together is how a size drifts.
 */
@Immutable
data class PtutType(
    val hero: TextStyle,
    /** The `฿` and the satang beside the hero, set smaller so the digits carry the amount. */
    val heroSymbol: TextStyle,
    val heroFraction: TextStyle,
    /** Reports and Check slip's amount, and Today's. Their `฿` stands raised, and they share [raisedFraction]. */
    val report: TextStyle,
    val reportSymbol: TextStyle,
    val day: TextStyle,
    val daySymbol: TextStyle,
    val raisedFraction: TextStyle,
    /** The figure on a small card. */
    val tile: TextStyle,
    val display: TextStyle,
    val screenTitle: TextStyle,
    val sectionTitle: TextStyle,
    /** A shop, a group or a person in a row, and the amount across from it. */
    val rowName: TextStyle,
    val rowAmount: TextStyle,
    val listHeadline: TextStyle,
    val meta: TextStyle,
    val eyebrow: TextStyle,
    /** 24 and 28: a sheet's or empty state's heading, and a page's big heading. */
    val sheetTitle: TextStyle,
    val pageTitle: TextStyle,
    /** The day receipt's Geist Mono (#120, p09): a line, the shop's heading, and the ruled total. */
    val receipt: TextStyle,
    val receiptHeading: TextStyle,
    val receiptTotal: TextStyle,
)

/**
 * Built inside [PtutTheme] rather than held in a top-level `val`: `Font(Res.font.X)` is a
 * composable call, so the family cannot exist before a composition does.
 *
 * The money roles are capped here, once, so every screen that reads them gets the same limit.
 * Their line-heights are in em, so the line box follows the capped size.
 */
@Composable
internal fun rememberPtutType(): PtutType {
    val sky = skyTypeOf(geistFamily(), geistMonoFamily())
    val written = if (drawnInPhoneFont()) sky.inPhoneFont() else sky
    return written.cappedFor(LocalDensity.current)
}

private fun PtutType.cappedFor(density: Density) = copy(
    hero = hero.cappedFor(density),
    heroSymbol = heroSymbol.cappedFor(density),
    heroFraction = heroFraction.cappedFor(density),
    report = report.cappedFor(density),
    reportSymbol = reportSymbol.cappedFor(density),
    day = day.cappedFor(density),
    daySymbol = daySymbol.cappedFor(density),
    raisedFraction = raisedFraction.cappedFor(density),
    tile = tile.cappedFor(density),
)

/** [moneySize], read through the platform's own sp-to-dp curve and handed back as sp. */
private fun TextStyle.cappedFor(density: Density): TextStyle = with(density) {
    val drawn = moneySize(designSize = fontSize.value, platformSize = fontSize.toDp().value)
    copy(fontSize = drawn.dp.toSp())
}

/**
 * The fallback is stock Material, which is what a build with no bundled font would have used
 * anyway. It is never read in the running app — [PtutTheme] always provides the real set.
 */
val LocalPtutType = staticCompositionLocalOf {
    val fallback = Typography()
    PtutType(
        hero = fallback.displayLarge,
        heroSymbol = fallback.headlineSmall,
        heroFraction = fallback.headlineSmall,
        report = fallback.displayMedium,
        reportSymbol = fallback.headlineSmall,
        day = fallback.displayLarge,
        daySymbol = fallback.headlineSmall,
        raisedFraction = fallback.headlineSmall,
        tile = fallback.headlineSmall,
        display = fallback.displaySmall,
        screenTitle = fallback.headlineSmall,
        sectionTitle = fallback.titleLarge,
        rowName = fallback.titleMedium,
        rowAmount = fallback.titleMedium,
        listHeadline = fallback.titleMedium,
        meta = fallback.labelMedium,
        eyebrow = fallback.labelSmall,
        sheetTitle = fallback.headlineMedium,
        pageTitle = fallback.displaySmall,
        receipt = fallback.bodyMedium,
        receiptHeading = fallback.labelLarge,
        receiptTotal = fallback.headlineSmall,
    )
}

val MaterialTheme.ptutType: PtutType
    @Composable
    @ReadOnlyComposable
    get() = LocalPtutType.current
