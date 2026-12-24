package com.ptut.expense.design

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color

/**
 * The colours a category may wear.
 *
 * Neither red nor bright green is on offer, and that absence is the design. [Palette] reserves red for
 * delete and stale data and green for good news, so a category wearing either would spend a signal
 * the rest of the app depends on.
 *
 * [Default] is a white circle with an ink glyph. Picking a colour is opt-in, so a reader who never
 * opens the picker sees the app the design drew.
 */
enum class CategoryTint(val storedName: String, val spoken: String) {
    Default("default", "Theme colour"),
    Teal("teal", "Teal"),
    Blue("blue", "Blue"),
    Violet("violet", "Violet"),
    Rose("rose", "Rose"),
    Moss("moss", "Moss"),
    Slate("slate", "Slate"),
    ;

    companion object {
        /**
         * A name this build does not know is a row written by a later one, so it reads as
         * [Default] rather than throwing. The tile has to draw either way.
         */
        fun named(storedName: String): CategoryTint =
            entries.firstOrNull { it.storedName == storedName } ?: Default
    }
}

/** One tint as a tile draws it: the fill, and the ink the glyph on it is tinted with. */
@Immutable
data class CategoryTintColors(val fill: Color, val on: Color)

/**
 * The six tints. `CategoryTintContrastTest` holds each fill against its glyph and its ground.
 */
@Immutable
data class CategoryTints(
    val teal: CategoryTintColors,
    val blue: CategoryTintColors,
    val violet: CategoryTintColors,
    val rose: CategoryTintColors,
    val moss: CategoryTintColors,
    val slate: CategoryTintColors,
) {
    /** [CategoryTint.Default] is the theme's own and so is not held here — see [categoryTint]. */
    fun of(tint: CategoryTint): CategoryTintColors? = when (tint) {
        CategoryTint.Default -> null
        CategoryTint.Teal -> teal
        CategoryTint.Blue -> blue
        CategoryTint.Violet -> violet
        CategoryTint.Rose -> rose
        CategoryTint.Moss -> moss
        CategoryTint.Slate -> slate
    }

    val all: List<Pair<CategoryTint, CategoryTintColors>>
        get() = CategoryTint.entries.mapNotNull { tint -> of(tint)?.let { tint to it } }
}

/** Deep fills with a white glyph. A stored choice keeps its colour, so these values never move. */
val SkyCategoryTints = CategoryTints(
    teal = CategoryTintColors(Color(0xFF0C4A45), Color(0xFFFFFFFF)),
    blue = CategoryTintColors(Color(0xFF21407E), Color(0xFFFFFFFF)),
    violet = CategoryTintColors(Color(0xFF5E2C76), Color(0xFFFFFFFF)),
    rose = CategoryTintColors(Color(0xFF79203E), Color(0xFFFFFFFF)),
    moss = CategoryTintColors(Color(0xFF194C14), Color(0xFFFFFFFF)),
    slate = CategoryTintColors(Color(0xFF394352), Color(0xFFFFFFFF)),
)

/** What a tile of [tint] is filled and inked with. */
@Composable
@ReadOnlyComposable
fun categoryTint(tint: CategoryTint): CategoryTintColors =
    MaterialTheme.ptut.categoryTints.of(tint) ?: CategoryTintColors(
        fill = MaterialTheme.ptut.raised,
        on = MaterialTheme.colorScheme.onSurface,
    )

/** The same, from the name a category stores. */
@Composable
@ReadOnlyComposable
fun categoryTint(storedName: String): CategoryTintColors =
    categoryTint(CategoryTint.named(storedName))
