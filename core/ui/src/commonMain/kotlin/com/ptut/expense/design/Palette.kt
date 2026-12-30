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
    /** Behind [ok] on a pill that says good news. */
    val okBg: Color,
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
    /** Yellow: Add, and what says slips or a row Gemini added need the reader. The ink on it. */
    val attention: Color,
    val onAttention: Color,
    /** The soft patches of the ground, which lie over [surface]. */
    val groundPatches: List<Color>,
)

private val Ink = Color(0xFF17171B)
private val Navy = Color(0xFF1E1E5D)
private val White = Color(0xFFFFFFFF)
private val Page = Color(0xFFEEEEF2)
private val Soft = Color(0xFFFAFAFC)
private val Step = Color(0xFFE3E3EA)
private val Lilac = Color(0xFFDDE1FF)
private val Rule = Color(0xFFD5D5DC)
private val Indigo = Color(0xFF4655E0)
private val Bars = Color(0xFF5B6CFF)
private val Money = Color(0xFF0A7540)

/**
 * Ink on near-white, with navy for what is tapped (Dec 2026). Navy is the main button, a chosen chip and the one card
 * that waits. Yellow is Add and the rows and slips that need the reader, green is good news, and red a warning, an error
 * or a delete. `PaletteContrastTest` wins over any value here.
 */
val Sky = Palette(
    surface = Page,
    container = Soft,
    containerHigh = Step,
    onSurface = Ink,
    onVar = Color(0xFF5C5C66),
    cents = Color(0xFF6E6E78),
    primary = Navy,
    onPrimary = White,
    accent = Indigo,
    accentOn = White,
    signature = Ink,
    onSignature = White,
    signatureInk = Ink,
    heroBg = Page,
    heroOn = Ink,
    heroInner = Soft,
    navBg = Soft,
    pillShadow = Color(0x2917171B),
    glassHighlight = White,
    outline = Rule,
    barTrack = Lilac,
    stripe = Rule,
    slipCap = Step,
    chartRest = Bars,
    meterRest = Rule,
    warn = Color(0xFFB3261E),
    warnInk = Color(0xFFA8271F),
    warnOn = White,
    warnBg = Color(0xFFFBE7E5),
    ok = Money,
    okBg = Color(0xFFDDF3E6),
    sheetBg = Soft,
    toastBg = Ink,
    toastOn = White,
    live = Money,
    toastCheck = White,
    infoBg = Lilac,
    infoInk = Ink,
    categoryTints = SkyCategoryTints,
    raised = White,
    controlEdge = Color(0xFF74747F),
    cardTop = Color(0xB3FFFFFF),
    cardBottom = Color(0x80FFFFFF),
    cardRim = Color(0xE6FFFFFF),
    waitTop = Navy,
    waitBottom = Navy,
    onWait = White,
    onWaitQuiet = Color(0xFFD6D7F0),
    waitInner = Color(0xFF3C3C8C),
    attention = Color(0xFFFFC93C),
    onAttention = Ink,
    groundPatches = listOf(
        Color(0xFFFAFAFC),
        Color(0xFFE9E9EE),
        Color(0xFFEAEAEF),
        Color(0xFFF6F6F9),
        Color(0xFFF8F8FB),
        Color(0xFFEAEAF0),
    ),
)

/**
 * A QR code is printed matter: black modules on white, or a scanner cannot read it (#190, #199).
 */
val QrPaper = Color(0xFFFFFFFF)
