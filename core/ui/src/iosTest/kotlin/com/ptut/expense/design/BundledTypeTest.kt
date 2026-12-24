package com.ptut.expense.design

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontListFontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.ptut.expense.locale.AppText
import com.ptut.expense.locale.Language
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * iOS falls back to San Francisco whenever a family fails to resolve, and it does so silently —
 * the screen still renders, at the right sizes, in the wrong face. These read the theme rather
 * than a pixel, because that is the layer where the fallback would happen.
 */
@OptIn(ExperimentalTestApi::class)
class BundledTypeTest {

    @Test
    fun everyMaterialSlotResolvesToTheBundledFamilyRatherThanTheSystemOne() = runComposeUiTest {
        var typography: Typography? = null
        setContent { PtutTheme { typography = MaterialTheme.typography } }

        val slots = typography!!.namedSlots()
        slots.forEach { (name, style) ->
            assertNotNull(style.fontFamily, "$name fell back to the system face")
        }
    }

    /** FR-9's column cannot wobble, and the feature is set once on the slot, never at a call site. */
    @Test
    fun everyMaterialSlotAsksForTabularFigures() = runComposeUiTest {
        var typography: Typography? = null
        setContent { PtutTheme { typography = MaterialTheme.typography } }

        typography!!.namedSlots().forEach { (name, style) ->
            assertEquals("tnum", style.fontFeatureSettings, "$name lost its tabular figures")
        }
    }

    /**
     * The money sizes the design separates: Today, a page and a card. Folding any two
     * together is the drift this guards, and the largest is the one a font swap breaks first.
     */
    @Test
    fun theMoneySizesStayApartAtTheSizesTheDesignSets() = runComposeUiTest {
        var type: PtutType? = null
        setContent { PtutTheme { type = MaterialTheme.ptutType } }

        assertEquals(52.sp, type!!.hero.fontSize)
        assertEquals(64.sp, type!!.report.fontSize)
        assertEquals(88.sp, type!!.day.fontSize)
        listOf(type!!.hero, type!!.report, type!!.day, type!!.heroFraction).forEach {
            assertEquals(listOf(400), assertIs<FontListFontFamily>(it.fontFamily).fonts.map { font -> font.weight.weight })
        }
        assertEquals("tnum", type!!.hero.fontFeatureSettings)
    }

    @Test
    fun theDisplayRolesCarryTheNegativeTrackingTheDesignAsksFor() = runComposeUiTest {
        var type: PtutType? = null
        setContent { PtutTheme { type = MaterialTheme.ptutType } }

        listOf("hero" to type!!.hero, "sheet" to "report" to type!!.report)
            .forEach { (name, style) ->
                assertTrue(style.letterSpacing.value < 0f, "$name is set loose at display size")
            }
        assertTrue(type!!.eyebrow.letterSpacing.value > 0f, "an eyebrow is set open, not tight")
    }

    /** The artboard sets the amounts under a line-height of one, so the row hugs the digits. */
    @Test
    fun theMoneyRolesCarryTheArtboardsLineHeightAndTracking() = runComposeUiTest {
        var type: PtutType? = null
        setContent { PtutTheme { type = MaterialTheme.ptutType } }

        assertEquals(0.92.em, type!!.hero.lineHeight)
        assertEquals((-0.04).em, type!!.hero.letterSpacing)
        assertEquals(1.1.em, type!!.report.lineHeight)
        assertEquals(1.05.em, type!!.day.lineHeight)
    }

    @Test
    fun theHeroSymbolAndSatangSitAtTheArtboardsSizes() = runComposeUiTest {
        var type: PtutType? = null
        setContent { PtutTheme { type = MaterialTheme.ptutType } }

        assertEquals(26.sp, type!!.heroSymbol.fontSize)
        assertEquals(FontWeight.Normal, type!!.heroSymbol.fontWeight)
        assertEquals(30.sp, type!!.heroFraction.fontSize)
        assertEquals(FontWeight.Normal, type!!.heroFraction.fontWeight)
        assertEquals("tnum", type!!.heroFraction.fontFeatureSettings)
    }

    /** Fraunces has no Thai or Burmese letters, and its digits beside the phone's letters look like a mistake. */
    @Test
    fun aTitleInThaiKeepsThePlainFontAndItsAmountsDoNot() = runComposeUiTest {
        var type: PtutType? = null
        val before = AppText.language.value
        AppText.use(Language.Thai)
        try {
            setContent { PtutTheme { type = MaterialTheme.ptutType } }
            waitForIdle()
        } finally {
            AppText.use(before)
        }

        val plain = type!!.heroSymbol.fontFamily
        listOf(type!!.screenTitle, type!!.display, type!!.sectionTitle, type!!.sheetTitle, type!!.pageTitle).forEach { assertEquals(plain, it.fontFamily) }
        listOf(type!!.hero, type!!.tile, type!!.rowName, type!!.rowAmount).forEach { assertNotEquals(plain, it.fontFamily) }
    }

    /** The numpad keys and the sheets read `titleLarge`, so a card's title is a role of its own. */
    @Test
    fun aSectionTitleIsSeventeenAndLeavesTitleLargeAtTwenty() = runComposeUiTest {
        var type: PtutType? = null
        var typography: Typography? = null
        setContent {
            PtutTheme {
                type = MaterialTheme.ptutType
                typography = MaterialTheme.typography
            }
        }

        assertEquals(17.sp, type!!.sectionTitle.fontSize)
        assertEquals(FontWeight.Normal, type!!.sectionTitle.fontWeight)
        assertEquals(20.sp, typography!!.titleLarge.fontSize)
    }

    /** D1: iOS grows text in a straight line, so at 2× the hero would reach 104 without the cap. */
    @Test
    fun atTwiceTheTextSizeTheHeroStopsAtOnePointThreeTimesItsDesignSize() = runComposeUiTest {
        var type: PtutType? = null
        setContent { AtFontScale(2f) { PtutTheme { type = MaterialTheme.ptutType } } }

        assertEquals(67.6f, type!!.hero.fontSize.value * 2f, absoluteTolerance = 0.01f)
        assertEquals(33.8f, type!!.heroSymbol.fontSize.value * 2f, absoluteTolerance = 0.01f)
    }

    @Test
    fun atASmallerTextSizeTheHeroStillDrawsAtItsDesignSize() = runComposeUiTest {
        var type: PtutType? = null
        setContent { AtFontScale(0.85f) { PtutTheme { type = MaterialTheme.ptutType } } }

        assertEquals(52f, type!!.hero.fontSize.value * 0.85f, absoluteTolerance = 0.01f)
    }

    @Test
    fun bodyTextHasTheLineHeightTheArtboardSets() = runComposeUiTest {
        var typography: Typography? = null
        setContent { PtutTheme { typography = MaterialTheme.typography } }

        val body = typography!!.bodyMedium
        assertTrue(body.lineHeight.value / body.fontSize.value >= 1.45f, "body is set at ${body.lineHeight}")
    }

    /** #150. Five cuts from 300 to 700 is Geist, and one cut is Fraunces, so a missing one shows. */
    @Test
    fun theTitleSlotsWearFrauncesAndTheRestGeist() = runComposeUiTest {
        var typography: Typography? = null
        setContent { PtutTheme { typography = MaterialTheme.typography } }

        typography!!.namedSlots().forEach { (name, style) ->
            val family = assertIs<FontListFontFamily>(style.fontFamily, "$name fell back to the system face")
            val cuts = if (name in TITLE_SLOTS) listOf(400) else GEIST_WEIGHTS
            assertEquals(cuts, family.fonts.map { it.weight.weight }, "$name is set in the other font")
        }
    }
}

private val GEIST_WEIGHTS = listOf(300, 400, 500, 600, 700)

private val TITLE_SLOTS = setOf("displayLarge", "displayMedium", "displaySmall", "headlineLarge", "headlineMedium", "headlineSmall", "titleLarge")

private fun Typography.namedSlots(): List<Pair<String, TextStyle>> = listOf(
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
