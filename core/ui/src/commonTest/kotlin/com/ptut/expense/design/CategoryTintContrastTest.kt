package com.ptut.expense.design

import androidx.compose.ui.graphics.Color
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * NFR-8 reaches the category colours too. A tint is a fill a glyph sits on, and it also has to be
 * tellable from the surface behind it, so both pairs are measured rather than eyeballed.
 *
 * The floor is 3:1 — WCAG's number for an icon glyph and for a boundary that carries meaning.
 * The family is built well above it, and the assertions are pinned there so a later edit that
 * dims one tint fails here instead of on a phone.
 */
class CategoryTintContrastTest {

    @Test
    fun skyTintsCarryTheirGlyph() = assertNoneBelow("sky", SkyCategoryTints.inkPairs())

    /**
     * Both backgrounds a tint is drawn against: the page, and the white card a category row sits on.
     */
    @Test
    fun skyTintsStandOffWhatTheyAreDrawnOn() =
        assertNoneBelow("sky", Sky.categoryTints.groundPairs(Sky))

    /** Red means delete, a stopped import or an error; green is good news. A category wears neither. */
    @Test
    fun noTintIsAReservedColour() {
        val reserved = setOf(Sky.warn, Sky.warnInk, Sky.ok, Sky.accent)

        assertTrue(SkyCategoryTints.all.none { it.second.fill in reserved }, "a category tint reached a reserved colour")
    }

    /** FR-11: the look changed under the app, and a colour somebody picked did not. */
    @Test
    fun aPickedColourKeepsItsValue() = assertEquals(
        mapOf(
            CategoryTint.Teal to Color(0xFF0C4A45),
            CategoryTint.Blue to Color(0xFF21407E),
            CategoryTint.Violet to Color(0xFF5E2C76),
            CategoryTint.Rose to Color(0xFF79203E),
            CategoryTint.Moss to Color(0xFF194C14),
            CategoryTint.Slate to Color(0xFF394352),
        ),
        SkyCategoryTints.all.associate { (tint, colors) -> tint to colors.fill },
    )

    private fun assertNoneBelow(theme: String, pairs: List<Pair<String, Double>>) {
        val short = pairs.filter { it.second < FLOOR }.map { "${it.first} = ${round2(it.second)}:1" }
        assertTrue(short.isEmpty(), "$theme below $FLOOR:1 — ${short.joinToString("; ")}")
    }
}

private const val FLOOR = 3.0

private fun CategoryTints.inkPairs(): List<Pair<String, Double>> =
    all.map { (tint, colors) -> "${tint.storedName} ink on fill" to contrast(colors.on, colors.fill) }

private fun CategoryTints.groundPairs(p: Palette): List<Pair<String, Double>> = all.flatMap { (tint, colors) ->
    listOf(
        "${tint.storedName} fill on surface" to contrast(colors.fill, p.surface),
        "${tint.storedName} chip against an unchosen one" to contrast(colors.fill, p.container),
    )
}
