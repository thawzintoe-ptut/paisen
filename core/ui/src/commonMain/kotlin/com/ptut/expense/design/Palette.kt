package com.ptut.expense.design

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * The app's complete token set. [Sky] is the only one: the look is light on every phone.
 *
 * Material 3 has roles for roughly half of these; the rest reach screens through
 * [PtutColors]. Nothing here is regenerated from a seed.
 */
@Immutable
data class Palette(
    val surface: Color,
    val container: Color,
    val containerHigh: Color,
    val onSurface: Color,
    val onVar: Color,
    /** The decimals of a large amount. Under body contrast, so nothing under 24sp wears it. */
    val cents: Color,
    val primary: Color,
    val onPrimary: Color,
    val accent: Color,
    val accentOn: Color,
    /** Marks: ink, so it never reads as a warning. A fill; [signatureInk] is its text. */
    val signature: Color,
    val onSignature: Color,
    val signatureInk: Color,
    val heroBg: Color,
    val heroOn: Color,
    val heroInner: Color,
    val navBg: Color,
    val pillShadow: Color,
    /** The light catching the frosted nav pill's top edge and rim (#123), iOS glass style. */
    val glassHighlight: Color,
    val outline: Color,
    val barTrack: Color,
    val stripe: Color,
    val slipCap: Color,
    /** The bars nobody picked, and a meter still to fill. */
    val chartRest: Color,
    val meterRest: Color,
    val warn: Color,
    val warnInk: Color,
    val warnOn: Color,
    val warnBg: Color,
    val ok: Color,
    val sheetBg: Color,
    val toastBg: Color,
    val toastOn: Color,
    /** The pulse dot: the importer is running, and only that. */
    val live: Color,
    /** The check that draws in the toast, apart from the toast's words. */
    val toastCheck: Color,
    /** Something to know before acting. Never a warning. */
    val infoBg: Color,
    val infoInk: Color,
    /** The six a category may wear. */
    val categoryTints: CategoryTints,
    /** White things that sit on a card or beside the bar: second buttons, round buttons, badges, Add. */
    val raised: Color,
    /** The edge of a control that is off, which its fill alone cannot show. */
    val controlEdge: Color,
    /** A card's see-through fill, top to bottom, and the light on its rim. */
    val cardTop: Color,
    val cardBottom: Color,
    val cardRim: Color,
    /** The one card that waits for the reader, its words, and the round icon on it. */
    val waitTop: Color,
    val waitBottom: Color,
    val onWait: Color,
    val onWaitQuiet: Color,
    val waitInner: Color,
    /** The soft patches of the ground, which lie over [surface]. */
    val groundPatches: List<Color>,
)

private val Ink = Color(0xFF232322)
private val Charcoal = Color(0xFF414140)
private val White = Color(0xFFFFFFFF)
private val Page = Color(0xFFDFDFDC)
private val Soft = Color(0xFFF0F0EE)
private val Step = Color(0xFFCFCFCB)
private val Rule = Color(0xFFC6C6C1)
private val Mid = Color(0xFF5A5A58)
private val Rest = Color(0xFF74746F)
private val Money = Color(0xFF18651F)

/**
 * Pearl grey, frosted white and charcoal (ZIXO look, Dec 2026). Charcoal is the main button and the one card that
 * waits, green is good news and red a warning, an error or a delete. `PaletteContrastTest` wins over any value here.
 */
val Sky = Palette(
    surface = Page,
    container = Soft,
    containerHigh = Step,
    onSurface = Ink,
    onVar = Color(0xFF575753),
    cents = Color(0xFF6B6B66),
    primary = Charcoal,
    onPrimary = White,
    accent = Mid,
    accentOn = White,
    signature = Ink,
    onSignature = White,
    signatureInk = Ink,
    heroBg = Page,
    heroOn = Ink,
    heroInner = Soft,
    navBg = Soft,
    pillShadow = Color(0x29232322),
    glassHighlight = White,
    outline = Rule,
    barTrack = Step,
    stripe = Rule,
    slipCap = Step,
    chartRest = Rest,
    meterRest = Rule,
    warn = Color(0xFFB3261E),
    warnInk = Color(0xFFA8271F),
    warnOn = White,
    warnBg = Color(0xFFFBE7E5),
    ok = Money,
    sheetBg = Color(0xFFF1F1EF),
    toastBg = Charcoal,
    toastOn = White,
    live = Money,
    toastCheck = White,
    infoBg = Step,
    infoInk = Ink,
    categoryTints = SkyCategoryTints,
    raised = White,
    controlEdge = Rest,
    cardTop = Color(0xB3FFFFFF),
    cardBottom = Color(0x80FFFFFF),
    cardRim = Color(0xE6FFFFFF),
    waitTop = Charcoal,
    waitBottom = Charcoal,
    onWait = White,
    onWaitQuiet = Color(0xFFD8D8D4),
    waitInner = Mid,
    groundPatches = listOf(
        Color(0xFFE8E8E6),
        Color(0xFFD2D3D1),
        Color(0xFFD4D3CF),
        Color(0xFFE6E4DE),
        Color(0xFFE8E8E6),
        Color(0xFFD8D8D5),
    ),
)

/**
 * A QR code is printed matter: black modules on white, or a scanner cannot read it (#190, #199).
 */
val QrPaper = Color(0xFFFFFFFF)
