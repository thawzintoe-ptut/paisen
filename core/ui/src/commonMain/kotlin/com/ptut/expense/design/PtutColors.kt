package com.ptut.expense.design

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * The handoff tokens Material 3 has no role for, so screens can read them without reaching
 * for a literal. Values come from the active [Palette]; see [ptutColorsOf].
 *
 * The ones that carry meaning rather than decoration:
 * - [warn] is delete and the stale-import notice, never a general accent. It fills; [warnInk]
 *   is the same warning as a foreground, dark enough to be read on its own tint.
 * - [ok] is income and success.
 * - [accent] marks progress and play, always beside its number in text. It is also `primaryContainer`.
 * - [signature] is ink: the chosen period's line. [signatureInk] carries it as text.
 * - [cents] is the decimals of an amount of 24sp or more, and never anything smaller.
 * - [onWait], [onWaitQuiet] and [waitInner] are what stands on the navy card that waits.
 * - [attention] is yellow: Add, the slips waiting to be checked and a row Gemini added, and nothing else.
 * - [raised] is white, for what sits on a card: second and round buttons, badges.
 * - [controlEdge] outlines a control that is off.
 * - [infoBg] is something to know before acting, never a warning.
 * - [live] is the importer running, apart from [ok].
 */
@Immutable
data class PtutColors(
    val cents: Color,
    val accent: Color,
    val accentOn: Color,
    val signature: Color,
    val onSignature: Color,
    val signatureInk: Color,
    val heroBg: Color,
    val heroOn: Color,
    val heroInner: Color,
    val navBg: Color,
    val pillShadow: Color,
    val glassHighlight: Color,
    val barTrack: Color,
    val stripe: Color,
    val slipCap: Color,
    val chartRest: Color,
    val meterRest: Color,
    val warn: Color,
    val warnInk: Color,
    val warnOn: Color,
    val warnBg: Color,
    val ok: Color,
    val okBg: Color,
    val toastBg: Color,
    val toastOn: Color,
    val live: Color,
    val toastCheck: Color,
    val infoBg: Color,
    val infoInk: Color,
    val categoryTints: CategoryTints,
    val raised: Color,
    val controlEdge: Color,
    val cardTop: Color,
    val cardBottom: Color,
    val cardRim: Color,
    val waitTop: Color,
    val waitBottom: Color,
    val onWait: Color,
    val onWaitQuiet: Color,
    val waitInner: Color,
    val attention: Color,
    val onAttention: Color,
)

fun ptutColorsOf(palette: Palette): PtutColors = PtutColors(
    cents = palette.cents,
    accent = palette.accent,
    accentOn = palette.accentOn,
    signature = palette.signature,
    onSignature = palette.onSignature,
    signatureInk = palette.signatureInk,
    heroBg = palette.heroBg,
    heroOn = palette.heroOn,
    heroInner = palette.heroInner,
    navBg = palette.navBg,
    pillShadow = palette.pillShadow,
    glassHighlight = palette.glassHighlight,
    barTrack = palette.barTrack,
    stripe = palette.stripe,
    slipCap = palette.slipCap,
    chartRest = palette.chartRest,
    meterRest = palette.meterRest,
    warn = palette.warn,
    warnInk = palette.warnInk,
    warnOn = palette.warnOn,
    warnBg = palette.warnBg,
    ok = palette.ok,
    okBg = palette.okBg,
    toastBg = palette.toastBg,
    toastOn = palette.toastOn,
    live = palette.live,
    toastCheck = palette.toastCheck,
    infoBg = palette.infoBg,
    infoInk = palette.infoInk,
    categoryTints = palette.categoryTints,
    raised = palette.raised,
    controlEdge = palette.controlEdge,
    cardTop = palette.cardTop,
    cardBottom = palette.cardBottom,
    cardRim = palette.cardRim,
    waitTop = palette.waitTop,
    waitBottom = palette.waitBottom,
    onWait = palette.onWait,
    onWaitQuiet = palette.onWaitQuiet,
    waitInner = palette.waitInner,
    attention = palette.attention,
    onAttention = palette.onAttention,
)

val LocalPtutColors = staticCompositionLocalOf { ptutColorsOf(Sky) }

val MaterialTheme.ptut: PtutColors
    @Composable
    @ReadOnlyComposable
    get() = LocalPtutColors.current
