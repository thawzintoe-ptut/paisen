package com.ptut.expense.design

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.ptut.expense.locale.AppText
import com.ptut.expense.locale.Language
import com.ptut.expense.ui.sky.forName
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * #150. Sky's slots keep p02's sizes, and Sky's roles take what its artboards draw. Built in the system family: which face fills it is BundledTypeTest's.
 */
class SkyTypeTest {

    private val typography = skyTypography(geist = FontFamily.Default)
    private val slots = typography.namedSlots()
    private val type = skyTypeOf(geist = FontFamily.Default)

    @AfterTest
    fun backToEnglish() = AppText.use(Language.English)

    @Test
    fun everySlotKeepsItsSizeAndLineHeightAndDrawsNothingHeavierThanMedium() {
        listOf(
            Slot("displayLarge", 40.sp, 46.sp, FontWeight.Medium),
            Slot("displayMedium", 34.sp, 40.sp, FontWeight.Medium),
            Slot("displaySmall", 28.sp, 34.sp, FontWeight.Medium),
            Slot("headlineLarge", 26.sp, 32.sp, FontWeight.Medium),
            Slot("headlineMedium", 24.sp, 30.sp, FontWeight.Medium),
            Slot("headlineSmall", 22.sp, 28.sp, FontWeight.Medium),
            Slot("titleLarge", 20.sp, 26.sp, FontWeight.Medium),
            Slot("titleMedium", 16.sp, 22.sp, FontWeight.Medium),
            Slot("titleSmall", 14.5.sp, 20.sp, FontWeight.Medium),
            Slot("bodyLarge", 16.sp, 24.sp, FontWeight.Normal),
            Slot("bodyMedium", 14.sp, 21.sp, FontWeight.Normal),
            Slot("bodySmall", 13.sp, 19.sp, FontWeight.Normal),
            Slot("labelLarge", 14.sp, 19.sp, FontWeight.Medium),
            Slot("labelMedium", 12.5.sp, 17.sp, FontWeight.Medium),
            Slot("labelSmall", 12.sp, 16.sp, FontWeight.Medium),
        ).forEach { want ->
            val style = slots.getValue(want.name)
            assertEquals(want.size, style.fontSize, "${want.name} size")
            assertEquals(want.lineHeight, style.lineHeight, "${want.name} line height")
            assertEquals(want.weight, style.fontWeight, "${want.name} weight")
        }
    }

    @Test
    fun everySlotAndRoleAsksForTabularFigures() {
        (slots + type.namedRoles()).forEach { (name, style) ->
            assertEquals("tnum", style.fontFeatureSettings, "$name lost its tabular figures")
        }
    }

    @Test
    fun theAmountsAreMediumAndTight() {
        listOf(
            Triple("hero", type.hero, 52.sp to (-0.04).em),
            Triple("report", type.report, 64.sp to (-0.045).em),
            Triple("day", type.day, 88.sp to (-0.045).em),
        ).forEach { (name, style, want) ->
            val (size, tracking) = want
            assertEquals(size, style.fontSize, "$name size")
            assertEquals(FontWeight.Medium, style.fontWeight, "$name weight")
            assertEquals(tracking, style.letterSpacing, "$name tracking")
        }
    }

    @Test
    fun theFirstRunHeadlineAndTheScreenTitleAreMedium() {
        listOf(type.display, type.screenTitle).forEach { assertEquals(FontWeight.Medium, it.fontWeight) }
        assertEquals(52.sp, type.display.fontSize)
        assertEquals(34.sp, type.screenTitle.fontSize)
        assertEquals((-0.04).em, type.display.letterSpacing)
    }

    @Test
    fun titlesNamesAndAmountsAreMedium() {
        assertEquals(17.sp, type.sectionTitle.fontSize)
        listOf(type.rowName, type.rowAmount).forEach { assertEquals(16.sp, it.fontSize) }
        listOf(type.sectionTitle, type.rowName, type.rowAmount).forEach { assertEquals(FontWeight.Medium, it.fontWeight) }
        assertEquals(15.sp, type.listHeadline.fontSize)
        assertEquals(FontWeight.Medium, type.listHeadline.fontWeight)
    }

    @Test
    fun theBahtSignBesideTheHeroIsRegularAndTheSatangMedium() {
        assertEquals(26.sp, type.heroSymbol.fontSize)
        assertEquals(30.sp, type.heroFraction.fontSize)
        assertEquals(FontWeight.Normal, type.heroSymbol.fontWeight)
        assertEquals(FontWeight.Medium, type.heroFraction.fontWeight)
    }

    @Test
    fun theSheetAndPageTitlesAreTheirSlots() {
        assertEquals(slots.getValue("headlineMedium"), type.sheetTitle)
        assertEquals(slots.getValue("displaySmall"), type.pageTitle)
    }

    @Test
    fun metaAndTheEyebrowKeepTheirValues() {
        assertEquals(13.sp, type.meta.fontSize)
        assertEquals(FontWeight.Normal, type.meta.fontWeight)
        assertEquals(12.sp, type.eyebrow.fontSize)
        assertEquals(FontWeight.Bold, type.eyebrow.fontWeight)
        assertEquals(0.08.em, type.eyebrow.letterSpacing)
    }

    /** Android's Burmese font asks for 2.18 times the size, and left alone it gets it over every line. */
    @Test
    fun inBurmeseEveryWordAndFigureTakesTheShortLine() {
        AppText.use(Language.Burmese)

        (typography.inPhoneFont().namedSlots() + type.inPhoneFont().namedRoles() - CURRENCY_SIGNS).forEach { (name, style) -> assertShortLine(name, style) }
    }

    /** Letter spacing pulls Burmese marks off their letters, but the receipt's heading is PAISEN in every language. */
    @Test
    fun inBurmeseOnlyTheReceiptsHeadingIsSpacedOut() {
        AppText.use(Language.Burmese)

        val burmese = type.inPhoneFont()
        assertEquals(type.receiptHeading.letterSpacing, burmese.receiptHeading.letterSpacing)
        listOf(burmese.eyebrow, burmese.screenTitle, type.sheetTitle.forName("နီလာ")).forEach { assertEquals(0.em, it.letterSpacing) }
    }

    @Test
    fun inThaiWordsTakeThePhoneFontsLineAndAmountsKeepTheirs() {
        AppText.use(Language.Thai)

        val thai = type.inPhoneFont()
        (typography.inPhoneFont().namedSlots() + mapOf("display" to thai.display, "meta" to thai.meta)).forEach { (name, style) ->
            assertEquals(TextUnit.Unspecified, style.lineHeight, "$name line height")
            assertNull(style.lineHeightStyle, "$name line")
        }
        listOf(type.hero to thai.hero, type.day to thai.day, type.tile to thai.tile, type.rowAmount to thai.rowAmount, type.receipt to thai.receipt)
            .forEach { (own, drawn) -> assertEquals(own, drawn) }
    }

    @Test
    fun inEnglishOnlyABurmeseNameTakesTheShortLine() {
        listOf("နီလာ", "Nilar နီလာ", "၁၂").forEach { assertShortLine(it, type.rowName.forName(it)) }

        listOf("Nilar", "฿120").forEach { assertEquals(type.rowName, type.rowName.forName(it), it) }
        assertEquals(TextUnit.Unspecified, type.rowName.forName("นิดา").lineHeight)
        assertNull(type.rowName.forName("นิดา").lineHeightStyle)
    }

    private fun assertShortLine(name: String, style: TextStyle) {
        assertEquals(1.6.em, style.lineHeight, "$name line height")
        assertEquals(LineHeightStyle.Trim.Both, style.lineHeightStyle?.trim, "$name keeps the font's room over or under it")
        assertEquals(LineHeightStyle.Mode.Tight, style.lineHeightStyle?.mode, "$name grows to the font's line")
    }
}

/** Drawn in Geist in every language. */
private val CURRENCY_SIGNS = setOf("heroSymbol", "reportSymbol", "daySymbol")

private data class Slot(val name: String, val size: TextUnit, val lineHeight: TextUnit, val weight: FontWeight)

private fun Typography.namedSlots(): Map<String, TextStyle> = mapOf(
    "displayLarge" to displayLarge,
    "displayMedium" to displayMedium,
    "displaySmall" to displaySmall,
    "headlineLarge" to headlineLarge,
    "headlineMedium" to headlineMedium,
    "headlineSmall" to headlineSmall,
    "titleLarge" to titleLarge,
    "titleMedium" to titleMedium,
    "titleSmall" to titleSmall,
    "bodyLarge" to bodyLarge,
    "bodyMedium" to bodyMedium,
    "bodySmall" to bodySmall,
    "labelLarge" to labelLarge,
    "labelMedium" to labelMedium,
    "labelSmall" to labelSmall,
)

private fun PtutType.namedRoles(): Map<String, TextStyle> = mapOf(
    "hero" to hero,
    "heroSymbol" to heroSymbol,
    "heroFraction" to heroFraction,
    "report" to report,
    "reportSymbol" to reportSymbol,
    "day" to day,
    "daySymbol" to daySymbol,
    "raisedFraction" to raisedFraction,
    "tile" to tile,
    "display" to display,
    "screenTitle" to screenTitle,
    "sectionTitle" to sectionTitle,
    "rowName" to rowName,
    "rowAmount" to rowAmount,
    "listHeadline" to listHeadline,
    "meta" to meta,
    "eyebrow" to eyebrow,
    "sheetTitle" to sheetTitle,
    "pageTitle" to pageTitle,
    "receipt" to receipt,
    "receiptHeading" to receiptHeading,
    "receiptTotal" to receiptTotal,
)
