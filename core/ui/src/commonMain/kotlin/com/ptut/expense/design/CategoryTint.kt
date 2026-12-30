package com.ptut.expense.design

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color

/**
 * The colours a category may wear.
 *
 * Neither red nor bright green is among the colours to pick: [Palette] keeps red for delete and stale data,
 * and green for good news.
 *
 * [Default] is the pale colour of the category's icon: food is orange, transport blue, and only
 * groceries a pale green. A colour the reader picks wins over it.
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

private val PaleOrange = CategoryTintColors(Color(0xFFFFE3D0), Color(0xFFA84A0E))
private val PaleGreen = CategoryTintColors(Color(0xFFD8F3DC), Color(0xFF1B7A3D))
private val PaleBlue = CategoryTintColors(Color(0xFFD9E8FF), Color(0xFF1F5FBF))
private val PaleViolet = CategoryTintColors(Color(0xFFEBDDFF), Color(0xFF6B3FC0))
private val PaleTeal = CategoryTintColors(Color(0xFFD2F0F0), Color(0xFF0E6A70))
private val PalePink = CategoryTintColors(Color(0xFFFFE0EC), Color(0xFFA82C5E))

/** What an icon wears until the reader picks a colour. One missing here stays white. */
private val IconTints: Map<PtutIcon, CategoryTintColors> = mapOf(
    PtutIcon.Restaurant to PaleOrange,
    PtutIcon.LocalGroceryStore to PaleGreen,
    PtutIcon.DirectionsBus to PaleBlue,
    PtutIcon.Place to PaleBlue,
    PtutIcon.Public to PaleBlue,
    PtutIcon.ShoppingBag to PaleViolet,
    PtutIcon.Store to PaleViolet,
    PtutIcon.CardGiftcard to PaleViolet,
    PtutIcon.AutoAwesome to PaleViolet,
    PtutIcon.Home to PaleTeal,
    PtutIcon.Apartment to PaleTeal,
    PtutIcon.Key to PaleTeal,
    PtutIcon.ReceiptLong to PaleTeal,
    PtutIcon.Bolt to PaleTeal,
    PtutIcon.Lightbulb to PaleTeal,
    PtutIcon.LocalFireDepartment to PaleTeal,
    PtutIcon.Wifi to PaleTeal,
    PtutIcon.Smartphone to PaleTeal,
    PtutIcon.Handyman to PaleTeal,
    PtutIcon.MonitorHeart to PalePink,
    PtutIcon.LocalActivity to PalePink,
    PtutIcon.EmojiEvents to PalePink,
    PtutIcon.Extension to PalePink,
    PtutIcon.MusicNote to PalePink,
    PtutIcon.Movie to PalePink,
    PtutIcon.Brush to PalePink,
)

/** What a tile of [tint] with [icon] on it is filled and inked with. */
@Composable
@ReadOnlyComposable
fun categoryTint(tint: CategoryTint, icon: PtutIcon?): CategoryTintColors =
    MaterialTheme.ptut.categoryTints.of(tint) ?: IconTints[icon] ?: CategoryTintColors(
        fill = MaterialTheme.ptut.raised,
        on = MaterialTheme.colorScheme.onSurface,
    )

/** The same, from the names a category stores. */
@Composable
@ReadOnlyComposable
fun categoryTint(storedName: String, icon: String): CategoryTintColors =
    categoryTint(CategoryTint.named(storedName), PtutIcon.find(icon))
