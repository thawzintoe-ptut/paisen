package com.ptut.expense.ui.sky

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.LastBaseline
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.util.lerp
import com.ptut.expense.design.PtutMotion
import com.ptut.expense.design.PtutType
import com.ptut.expense.design.Spacing
import com.ptut.expense.design.amountText
import com.ptut.expense.design.fitScale
import com.ptut.expense.design.inMillis
import com.ptut.expense.design.ptut
import com.ptut.expense.design.ptutMotion
import com.ptut.expense.design.ptutReduceMotion
import com.ptut.expense.design.ptutType
import com.ptut.expense.locale.hasMyanmarDigits
import com.ptut.expense.locale.inMyanmarDigits
import com.ptut.expense.locale.inWesternDigits
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * A hero amount, `฿ 1,600.00`, whose digits roll like an odometer when it changes and count up
 * from 0 the first time it shows. Nothing fades. [symbol] is drawn as given, gap included. An amount
 * too wide for its room is drawn smaller, measured at rest, so digits keep one size as they roll.
 */
@Composable
fun SkyRollingAmount(
    symbol: String,
    whole: String,
    fraction: String,
    color: Color,
    modifier: Modifier = Modifier,
    fractionColor: Color = MaterialTheme.ptut.cents,
    /** False shows the first figure as it is: a screen sliding in already moves, so it does not count up too. */
    rollIn: Boolean = true,
    size: AmountSize = AmountSize.Card,
) {
    val type = size.styles(MaterialTheme.ptutType)
    val widths = rememberAmountWidths(symbol, whole, fraction, type)
    // A raised symbol stands off the digits by a gap; one on the baseline brings its own space.
    val gap = if (type.raise > 0f) Spacing.xxs else Spacing.none
    val density = LocalDensity.current
    BoxWithConstraints(modifier) {
        val scale = remember(widths, constraints.maxWidth) {
            // Each character's width is rounded to a pixel, so each one keeps a pixel spare.
            fitScale(widths.total * 1f, (constraints.maxWidth - with(density) { gap.roundToPx() } - symbol.length - whole.length - fraction.length) * 1f)
        }
        val sizes = remember(type, scale) { listOf(type.symbol, type.whole, type.fraction).map { it.copy(fontSize = it.fontSize * scale) } }
        val (small, large, last) = sizes
        Row {
            val raise = with(density) { (small.fontSize * type.raise).roundToPx() }
            Text(symbol, style = small, color = color, maxLines = 1, modifier = Modifier.alignBy { it[FirstBaseline] + raise }.padding(end = gap))
            SkyRollingNumber(whole, large, color, Modifier.alignByBaseline(), startFrom = whole.takeUnless { rollIn })
            if (fraction.isNotEmpty()) SkyRollingNumber(fraction, last, fractionColor, Modifier.alignByBaseline(), startFrom = fraction.takeUnless { rollIn })
        }
    }
}

/** An amount's three parts as wide as they are drawn at full size. */
private data class AmountWidths(val symbol: Int, val whole: Int, val fraction: Int) {
    val total get() = symbol + whole + fraction
}

@Composable
private fun rememberAmountWidths(symbol: String, whole: String, fraction: String, type: AmountStyles): AmountWidths {
    val measurer = rememberTextMeasurer()
    return remember(symbol, whole, fraction, type) {
        fun String.wide(style: TextStyle) = sumOf { measurer.measure(it.toString(), style).size.width }
        AmountWidths(symbol.wide(type.symbol), whole.wide(type.whole), fraction.wide(type.fraction))
    }
}

/** How large an amount stands: in a card, over Reports or a slip, and over Today. The two on the sky raise their `฿`. */
enum class AmountSize { Card, Page, Day }

/** [raise] is how far the symbol stands over the baseline, as a share of its own size. */
internal data class AmountStyles(val symbol: TextStyle, val whole: TextStyle, val fraction: TextStyle, val raise: Float)

internal fun AmountSize.styles(type: PtutType) = when (this) {
    AmountSize.Card -> AmountStyles(type.heroSymbol, type.hero, type.heroFraction, raise = 0f)
    AmountSize.Page -> AmountStyles(type.reportSymbol, type.report, type.raisedFraction, raise = 0.9f)
    AmountSize.Day -> AmountStyles(type.daySymbol, type.day, type.raisedFraction, raise = 1f)
}

/**
 * [text] drawn one character per slot. A digit is a reel 0–9 that turns to its new place: up when
 * the value grows, down when it falls, and the lower places turn more, which reads as a counter.
 * A digit or comma that appears rolls in while its width opens; one that goes rolls out. Digits differ
 * in width, so a slot goes straight from the old one's to the new one's and the figure never shakes.
 *
 * [startFrom] rolls the first showing from another figure than 0, at the first showing's length, as
 * the guess reveal needs (#86). A figure already shown before leaving the screen ignores it.
 */
@Composable
fun SkyRollingNumber(text: String, style: TextStyle, color: Color, modifier: Modifier = Modifier, startFrom: String? = null) {
    val measurer = rememberTextMeasurer()
    val sign = plainFont
    // The reels count in 0–9 and are only drawn in Burmese digits, which come from the plain font.
    val burmese = text.hasMyanmarDigits()
    val figure = text.inWesternDigits()
    val drawn = remember(style, color, sign, burmese) { style.copy(color = color, fontFamily = if (burmese) sign else style.fontFamily) }
    val glyphs = remember(drawn, sign, measurer, burmese) {
        Glyphs { char ->
            val digit = char.toString()
            measurer.measure(amountText(if (burmese) digit.inMyanmarDigits() else digit, sign, color), drawn)
        }
    }
    val motion = MaterialTheme.ptutMotion
    val still = ptutReduceMotion
    // The last figure shown, kept across leaving the screen, so coming back does not count up again.
    var shown by rememberSaveable { mutableStateOf("") }
    val start = remember { rollStart(shown, startFrom?.inWesternDigits()) }
    val reels = remember { Reels(start.from) }
    LaunchedEffect(figure, still) {
        val first = shown.isEmpty()
        reels.roll(from = if (first) start.from else shown, to = figure, still = still, motion = motion, long = first && start.long, glyphs = glyphs)
        shown = figure
    }
    Spacer(
        modifier
            .layout { measurable, constraints ->
                val width = reels.width(glyphs).roundToInt().coerceAtMost(constraints.maxWidth)
                val height = glyphs.height
                val placeable = measurable.measure(Constraints.fixed(width, height))
                layout(width, height, mapOf(FirstBaseline to glyphs.baseline, LastBaseline to glyphs.baseline)) {
                    placeable.place(0, 0)
                }
            }
            .drawBehind { reels.draw(this, glyphs) },
    )
}

/** Each character measured once in the figure's style. */
private class Glyphs(private val measure: (Char) -> TextLayoutResult) {
    private val cache = HashMap<Char, TextLayoutResult>()

    fun of(char: Char): TextLayoutResult = cache.getOrPut(char) { measure(char) }

    val height: Int get() = of('0').size.height
    val baseline: Int get() = of('0').firstBaseline.roundToInt()

    fun width(char: Char): Int = of(char).size.width

    /** How far down [char] starts, so it stands on the digits' baseline: Burmese digits have a taller line than `,` and `.`. */
    fun drop(char: Char): Float = of('0').firstBaseline - of(char).firstBaseline
}

/**
 * One slot of the figure, counted from the right so the ones stay the ones. [position] runs on a
 * line that never wraps (12.0 shows 2); [presence] is how far its width has opened.
 */
private class Reel(digit: Boolean, var char: Char, position: Float, presence: Float) {
    var isDigit: Boolean = digit
    val position = Animatable(position)
    val presence = Animatable(presence)

    /** +1 when the value grew, so every slot moves up; -1 when it fell, so every slot moves down. */
    var side: Float = 1f

    /** Rolling out of the figure rather than into it, so it leaves the way the reels turn. */
    var leaving: Boolean = false

    /** The character it turns to, whose width it ends at. */
    var goal: Char = char

    /** Its width when the roll began, as a share of a `0`, so it still holds when the text size changes. */
    var startShare: Float = 1f

    fun width(glyphs: Glyphs, turned: Float): Float = lerp(startShare * glyphs.width('0'), glyphs.width(goal) * 1f, turned)
}

private class Reels(initial: String) {
    private val slots = mutableStateMapOf<Int, Reel>()

    /** How far the widths have moved. One clock for the whole figure, so it only grows or only shrinks. */
    private var turned by mutableStateOf(Animatable(1f))

    init {
        initial.reversed().forEachIndexed { place, char -> slots[place] = reelFor(char, presence = 1f) }
    }

    suspend fun roll(from: String, to: String, still: Boolean, motion: PtutMotion, long: Boolean, glyphs: Glyphs) {
        val before = from.digitsValue()
        val after = to.digitsValue()
        val side = if (after >= before) 1f else -1f
        val count = maxOf(to.length, (slots.keys.maxOrNull() ?: -1) + 1)
        val digitsBelow = digitsBelowEach(if (to.length >= from.length) to else from)
        slots.values.forEach { it.startShare = it.width(glyphs, turned.value) / glyphs.width('0') }
        val widths = Animatable(if (still) 1f else 0f)
        turned = widths
        coroutineScope {
            launch {
                val wait = if (long) (count - 1) * motion.numberStagger.inMillis else 0
                val time = if (long) motion.numberRoll.inMillis else motion.numberChange.inMillis
                if (!still) widths.animateTo(1f, tween(durationMillis = time + wait, easing = motion.emphasized))
            }
            for (place in 0 until count) {
                val target = to.getOrNull(to.length - 1 - place)
                // A digit that appears starts at 0 and counts to its value as it rolls in.
                val reel = slots.getOrPut(place) {
                    reelFor(target?.takeUnless(Char::isDigit) ?: '0', presence = 0f).also { it.startShare = glyphs.width(target ?: '0') * 1f / glyphs.width('0') }
                }
                reel.side = side
                reel.leaving = target == null
                if (target != null) {
                    reel.isDigit = target.isDigit()
                    if (!reel.isDigit) reel.char = target
                    reel.goal = target
                }
                val goal = if (target == null || !reel.isDigit) {
                    reel.position.value
                } else {
                    (reel.position.value.roundToInt() + turns(digitsBelow.getOrElse(place) { place }, before, after, target.digitToInt(), reel)) * 1f
                }
                // The first showing counts up at length; a later change is quick and lands together.
                val spec = if (long) {
                    tween<Float>(
                        durationMillis = motion.numberRoll.inMillis,
                        delayMillis = (count - 1 - place) * motion.numberStagger.inMillis,
                        easing = motion.emphasized,
                    )
                } else {
                    tween<Float>(durationMillis = motion.numberChange.inMillis, easing = motion.emphasized)
                }
                val open = if (target == null) 0f else 1f
                launch { if (still) reel.position.snapTo(goal) else reel.position.animateTo(goal, spec) }
                launch { if (still) reel.presence.snapTo(open) else reel.presence.animateTo(open, spec) }
            }
        }
        slots.keys.filter { it >= to.length }.forEach { slots.remove(it) }
    }

    /**
     * How far one digit's reel turns, signed. It always lands on [target]. The ones turn up to two
     * extra rounds and the tens one, when the value moved that far; higher places go straight there.
     */
    private fun turns(placeValue: Int, before: Long, after: Long, target: Int, reel: Reel): Int {
        val power = POWERS.getOrElse(placeValue) { return 0 }
        val travel = after / power - before / power
        val current = reel.position.value.roundToInt().mod(DIGITS)
        // Back to the figure it had: a reel caught halfway takes the short way home.
        if (travel == 0L) return (target - current + DIGITS / 2).mod(DIGITS) - DIGITS / 2
        val sign = if (travel > 0) 1 else -1
        val rounds = minOf(EXTRA_ROUNDS.getOrElse(placeValue) { 0 }.toLong(), abs(travel) / DIGITS).toInt()
        return sign * (rounds * DIGITS + (sign * (target - current)).mod(DIGITS))
    }

    fun width(glyphs: Glyphs): Float {
        var total = 0f
        for (reel in slots.values) total += reel.width(glyphs, turned.value) * reel.presence.value
        return total
    }

    fun draw(scope: DrawScope, glyphs: Glyphs) = with(scope) {
        // The slot is laid out exactly one glyph tall, so the canvas height is the line height.
        val height = size.height
        var x = 0f
        for (place in (slots.keys.maxOrNull() ?: -1) downTo 0) {
            val reel = slots[place] ?: continue
            val full = reel.width(glyphs, turned.value)
            val shown = full * reel.presence.value
            val middle = x + shown / 2f
            fun left(char: Char) = middle - glyphs.width(char) / 2f
            // An open slot shows a wide digit whole as it passes; one still opening is cut at its sides.
            val spare = if (reel.presence.value == 1f) glyphs.width('0') * 1f else 0f
            val lift = (if (reel.leaving) -reel.side else reel.side) * (1f - reel.presence.value) * height
            clipRect(left = x - spare, top = 0f, right = x + shown + spare, bottom = height) {
                if (reel.isDigit) {
                    val turn = reel.position.value
                    val base = floor(turn)
                    val part = turn - base
                    val digit = '0' + base.toInt().mod(DIGITS)
                    val next = '0' + (base.toInt() + 1).mod(DIGITS)
                    drawText(glyphs.of(digit), topLeft = Offset(left(digit), lift - part * height))
                    if (part > 0f) drawText(glyphs.of(next), topLeft = Offset(left(next), lift + (1f - part) * height))
                } else {
                    drawText(glyphs.of(reel.char), topLeft = Offset(left(reel.char), lift + glyphs.drop(reel.char)))
                }
            }
            x += shown
        }
    }

    private fun reelFor(char: Char, presence: Float) =
        Reel(digit = char.isDigit(), char = char, position = if (char.isDigit()) char.digitToInt() * 1f else 0f, presence = presence)
}

/** Where a figure's first roll starts, and whether it rolls at a first showing's length. */
internal data class RollStart(val from: String, val long: Boolean)

/**
 * A figure kept from before leaving the screen starts there and changes quickly; otherwise the first
 * showing counts up at length, from [startFrom] when one is given and from nothing when not.
 */
internal fun rollStart(shown: String, startFrom: String?): RollStart = when {
    shown.isNotEmpty() -> RollStart(shown, long = false)
    else -> RollStart(startFrom.orEmpty(), long = true)
}

private fun String.digitsValue(): Long = filter(Char::isDigit).take(MAX_DIGITS).toLongOrNull() ?: 0L

/** For each slot counted from the right, how many digits sit to its right: its place value. */
private fun digitsBelowEach(text: String): Map<Int, Int> {
    var digits = 0
    return text.reversed().withIndex().associate { (place, char) -> (place to digits).also { if (char.isDigit()) digits++ } }
}

private const val DIGITS = 10
private const val MAX_DIGITS = 18

/** Extra whole rounds a place may turn on a big change: the ones two, the tens one. */
private val EXTRA_ROUNDS = listOf(2, 1)

private val POWERS: List<Long> = generateSequence(1L) { it * DIGITS }.take(MAX_DIGITS).toList()
