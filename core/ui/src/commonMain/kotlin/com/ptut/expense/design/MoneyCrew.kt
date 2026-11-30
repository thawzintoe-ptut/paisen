package com.ptut.expense.design

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.State
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp

/**
 * Whether the money crew shows at all. It follows Play's switch, set once above the shell, so a
 * reader who turned Play off meets none of the characters.
 */
val LocalMoneyCrew = staticCompositionLocalOf { false }

val ptutCrewOn: Boolean
    @Composable
    @ReadOnlyComposable
    get() = LocalMoneyCrew.current

/**
 * One character of the money crew, [width] wide and 9/8 as tall, drawn in its own 64 by 72 box.
 * The art is a stand-in for the Rive files: one [CrewMood] here is one state there.
 *
 * [level] is how full [CrewKind.Jar] is, 0 to 1. Decorative unless [contentDescription] is given.
 */
@Composable
fun MoneyCrew(
    kind: CrewKind,
    mood: CrewMood,
    width: Dp,
    modifier: Modifier = Modifier,
    level: Float = DEFAULT_LEVEL,
    contentDescription: String? = null,
) {
    // Keyed, so a new mood starts its own loop from the first frame.
    key(mood) {
        val progress = crewProgress(mood)
        val ink = crewInk(kind)
        val body = remember(kind) { bodyPath(kind) }
        Canvas(
            modifier
                .size(width = width, height = width * BOX_RATIO)
                .clearAndSetSemantics { contentDescription?.let { this.contentDescription = it } },
        ) {
            val frame = progress?.let { crewFrameAt(mood, it.value) } ?: crewStill(mood)
            scale(size.width / BOX_W, pivot = Offset.Zero) {
                drawOval(ink.dark, topLeft = Offset(18f, 64.5f), size = Size(28f, 4f), alpha = SHADOW_ALPHA)
                translate(left = frame.shift, top = -frame.lift) {
                    rotate(frame.tilt, pivot = Feet) {
                        scale(frame.stretchX, frame.stretchY, pivot = Feet) {
                            if (kind != CrewKind.Jar) legs(ink, frame)
                            arms(ink, mood, frame)
                            when (kind) {
                                CrewKind.Money -> money(ink)
                                CrewKind.Bank -> bank(ink)
                                CrewKind.Jar -> jar(ink, body, level)
                                CrewKind.Slip -> slip(ink, body)
                            }
                            translate(left = FACE_X, top = faceTop(kind)) { face(ink.face, blush = kind != CrewKind.Money, mood = mood, frame = frame) }
                        }
                    }
                }
                extras(ink, mood, frame)
            }
        }
    }
}

/**
 * The mood's loop, played [CREW_LOOPS] times when the character arrives, then at rest. An endless
 * loop kept every screen with a character, and the glass nav over it, redrawing every frame.
 */
@Composable
private fun crewProgress(mood: CrewMood): State<Float>? {
    if (ptutReduceMotion) return null
    val period = MaterialTheme.ptutMotion.crewLoop(mood)
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        repeat(CREW_LOOPS) {
            progress.snapTo(0f)
            progress.animateTo(1f, tween(period.inMillis, easing = LinearEasing))
        }
        progress.snapTo(0f)
    }
    return progress.asState()
}

/** How many times a mood plays before the character rests. */
private const val CREW_LOOPS = 2

/** One character centred in a drawing slot, as tall as the slot allows: an empty state's picture. */
@Composable
fun CrewArt(kind: CrewKind, mood: CrewMood, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        MoneyCrew(kind = kind, mood = mood, width = minOf(maxHeight * ART_FILL / BOX_RATIO, maxWidth * ART_FILL))
    }
}

/** A character's colours: its fill, the dark shade for limbs and lines, and the light one on Money's disc. */
private class CrewInk(val fill: Color, val dark: Color, val line: Color, val face: Color)

private fun crewInk(kind: CrewKind): CrewInk = when (kind) {
    CrewKind.Money -> CrewInk(fill = Color(0xFF8FD460), dark = Color(0xFF4C9A2F), line = Color(0xFF4C9A2F), face = Color(0xFFE6F8D4))
    CrewKind.Bank -> CrewInk(fill = Color(0xFFBFE3F8), dark = Color(0xFF3B82C4), line = Color(0xFF3B82C4), face = Color(0xFF235E96))
    CrewKind.Jar -> CrewInk(fill = Color(0xFFE3F3FC), dark = Color(0xFF2F6FA8), line = Color(0xFF9CCDEA), face = Color(0xFF1F4F7D))
    CrewKind.Slip -> CrewInk(fill = Color(0xFFDDF6F1), dark = Color(0xFF1F8478), line = Color(0xFF8FD6CA), face = Color(0xFF1F8478))
}

private fun DrawScope.legs(ink: CrewInk, frame: CrewFrame) {
    translate(top = -frame.leftStep) { drawPath(LeftLeg, ink.dark, style = Limb) }
    translate(top = -frame.rightStep) { drawPath(RightLeg, ink.dark, style = Limb) }
}

/** Arms up for a cheer or a surprise; otherwise down, the right one free to wave. */
private fun DrawScope.arms(ink: CrewInk, mood: CrewMood, frame: CrewFrame) {
    if (mood == CrewMood.Cheer || mood == CrewMood.Surprise) {
        drawPath(LeftArmUp, ink.dark, style = Limb)
        drawPath(RightArmUp, ink.dark, style = Limb)
    } else {
        drawPath(LeftArmDown, ink.dark, style = Limb)
        rotate(-frame.wave, pivot = RightShoulder) { drawPath(RightArmDown, ink.dark, style = Limb) }
    }
}

/** A banknote: frame, corner marks, a dot each side and the disc the face sits on. */
private fun DrawScope.money(ink: CrewInk) {
    drawRoundRect(ink.fill, topLeft = Offset(6f, 19f), size = Size(52f, 34f), cornerRadius = CornerRadius(3f))
    drawRoundRect(ink.dark, topLeft = Offset(8.5f, 21.5f), size = Size(47f, 29f), cornerRadius = CornerRadius(1.5f), style = Stroke(2.5f))
    NoteCorners.forEach { (centre, start) ->
        drawArc(ink.dark, start, QUARTER, useCenter = true, topLeft = centre - Offset(CORNER, CORNER), size = Size(CORNER * 2f, CORNER * 2f))
    }
    drawCircle(ink.dark, 2.2f, Offset(15.5f, 36f))
    drawCircle(ink.dark, 2.2f, Offset(48.5f, 36f))
    drawCircle(ink.dark, 11f, Offset(32f, 36f))
}

/** A small bank: roof, two columns and a base. */
private fun DrawScope.bank(ink: CrewInk) {
    drawRect(ink.fill, topLeft = Offset(12f, 26f), size = Size(40f, 25f))
    drawRoundRect(ink.dark, topLeft = Offset(14.5f, 29f), size = Size(4.5f, 21f), cornerRadius = CornerRadius(1f), alpha = COLUMN_ALPHA)
    drawRoundRect(ink.dark, topLeft = Offset(45f, 29f), size = Size(4.5f, 21f), cornerRadius = CornerRadius(1f), alpha = COLUMN_ALPHA)
    drawPath(BankRoof, ink.dark)
    drawCircle(ink.fill, 2.8f, Offset(32f, 19.5f))
    drawRoundRect(ink.dark, topLeft = Offset(7f, 50f), size = Size(50f, 5.5f), cornerRadius = CornerRadius(1.5f))
}

/** A glass jar; the gold inside rises with [level]. */
private fun DrawScope.jar(ink: CrewInk, body: Path, level: Float) {
    drawPath(body, ink.fill)
    val filled = JAR_DEPTH * level.coerceIn(0f, 1f)
    clipPath(body) { drawRect(Savings, topLeft = Offset(8f, JAR_BOTTOM - filled), size = Size(48f, filled)) }
    drawPath(body, ink.line, style = Limb)
    drawRoundRect(ink.dark, topLeft = Offset(19f, 7.5f), size = Size(26f, 8f), cornerRadius = CornerRadius(3f))
    drawLine(Color.White, Offset(16f, 27f), Offset(16f, 39f), strokeWidth = 2.6f, cap = StrokeCap.Round, alpha = SHINE_ALPHA)
}

/** A receipt with a torn bottom edge and two printed lines. */
private fun DrawScope.slip(ink: CrewInk, body: Path) {
    drawPath(body, ink.fill)
    drawPath(body, ink.line, style = Stroke(1.6f, join = StrokeJoin.Round))
    drawLine(ink.line, Offset(19f, 16f), Offset(33f, 16f), strokeWidth = 2.4f, cap = StrokeCap.Round)
    drawLine(ink.line, Offset(19f, 21f), Offset(45f, 21f), strokeWidth = 2.4f, cap = StrokeCap.Round)
}

/** The face, drawn around its own centre. Eyes shut by [CrewFrame.eyeOpen]; the mouth is the mood's. */
private fun DrawScope.face(colour: Color, blush: Boolean, mood: CrewMood, frame: CrewFrame) {
    if (blush) {
        drawCircle(Blush, 2.6f, Offset(-12.5f, 4.5f), alpha = BLUSH_ALPHA)
        drawCircle(Blush, 2.6f, Offset(12.5f, 4.5f), alpha = BLUSH_ALPHA)
    }
    when (mood) {
        CrewMood.Cheer -> {
            drawPath(HappyEyes, colour, style = Limb)
            drawArc(colour, 0f, HALF, useCenter = true, topLeft = Offset(-5f, -1f), size = Size(10f, 10f))
        }

        CrewMood.Sleep -> {
            drawPath(ShutEyes, colour, style = Limb)
            drawCircle(colour, 1.6f, Offset(0f, 6f), style = Limb)
        }

        CrewMood.Surprise -> {
            drawCircle(colour, 3f, Offset(-7f, -2f), style = Limb)
            drawCircle(colour, 3f, Offset(7f, -2f), style = Limb)
            drawOval(colour, topLeft = Offset(-2.6f, 3.6f), size = Size(5.2f, 6.8f))
        }

        CrewMood.Worry -> {
            eyes(colour, frame.eyeOpen, y = -1f)
            drawPath(WorriedBrows, colour, style = Limb)
            drawPath(Frown, colour, style = Limb)
        }

        CrewMood.Idle, CrewMood.Walk -> {
            eyes(colour, frame.eyeOpen, y = -2f)
            drawPath(Smile, colour, style = Limb)
        }
    }
}

private fun DrawScope.eyes(colour: Color, open: Float, y: Float) {
    val height = EYE * 2f * open
    drawOval(colour, topLeft = Offset(-7f - EYE, y - height / 2f), size = Size(EYE * 2f, height))
    drawOval(colour, topLeft = Offset(7f - EYE, y - height / 2f), size = Size(EYE * 2f, height))
}

/** What floats beside a mood: a z for sleep, a drop for worry, sparkles for a cheer. */
private fun DrawScope.extras(ink: CrewInk, mood: CrewMood, frame: CrewFrame) {
    if (frame.extraAlpha <= 0f) return
    when (mood) {
        CrewMood.Sleep -> translate(left = Z_DRIFT * frame.extraAt, top = -Z_RISE * frame.extraAt) {
            drawPath(Zed, ink.dark, alpha = frame.extraAlpha, style = Thin)
        }

        CrewMood.Worry -> translate(top = DROP_FALL * frame.extraAt) {
            drawPath(Drop, DropFill, alpha = frame.extraAlpha)
            drawPath(Drop, ink.dark, alpha = frame.extraAlpha, style = Stroke(1.2f, join = StrokeJoin.Round))
        }

        CrewMood.Cheer -> drawPath(Sparkles, ink.dark, alpha = frame.extraAlpha, style = Thin)

        CrewMood.Idle, CrewMood.Walk, CrewMood.Surprise -> Unit
    }
}

private fun faceTop(kind: CrewKind): Float = when (kind) {
    CrewKind.Money -> 36f
    CrewKind.Bank -> 39f
    CrewKind.Jar -> 41f
    CrewKind.Slip -> 37f
}

/** The outline a character is filled and clipped by; only Jar and Slip need one. */
private fun bodyPath(kind: CrewKind): Path = when (kind) {
    CrewKind.Jar -> Path().apply { addRoundRect(RoundRect(10f, 17f, 54f, JAR_BOTTOM, CornerRadius(8f))) }

    CrewKind.Slip -> Path().apply {
        moveTo(12f, 8f)
        lineTo(52f, 8f)
        lineTo(52f, 54f)
        repeat(TEETH) {
            relativeLineTo(-TOOTH, TOOTH_DEPTH)
            relativeLineTo(-TOOTH, -TOOTH_DEPTH)
        }
        close()
    }

    CrewKind.Money, CrewKind.Bank -> Path()
}

private const val BOX_W = 64f

/** How much of its slot a character in [CrewArt] takes. */
private const val ART_FILL = 0.8f
private const val BOX_RATIO = 72f / 64f
private const val DEFAULT_LEVEL = 0.6f
private const val FACE_X = 32f
private val Feet = Offset(32f, 63f)
private val RightShoulder = Offset(52f, 36f)

private val Limb = Stroke(width = 2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
private val Thin = Stroke(width = 1.6f, cap = StrokeCap.Round, join = StrokeJoin.Round)

private const val SHADOW_ALPHA = 0.12f
private const val COLUMN_ALPHA = 0.45f
private const val SHINE_ALPHA = 0.8f
private const val BLUSH_ALPHA = 0.22f
private const val EYE = 2f
private const val QUARTER = 90f
private const val HALF = 180f
private const val CORNER = 6.5f

private const val JAR_BOTTOM = 58f
private const val JAR_DEPTH = 41f
private const val TEETH = 4
private const val TOOTH = 5f
private const val TOOTH_DEPTH = 3f

private const val Z_RISE = 8f
private const val Z_DRIFT = 3f
private const val DROP_FALL = 8f

private val Savings = Color(0xFFF6C85A)
private val DropFill = Color(0xFFBFE3F8)
private val Blush = Color(0xFF9B1B33)

/** Each inner corner of the note's frame, with the angle its quarter disc starts at. */
private val NoteCorners = listOf(
    Offset(8.5f, 21.5f) to 0f,
    Offset(55.5f, 21.5f) to 90f,
    Offset(55.5f, 50.5f) to 180f,
    Offset(8.5f, 50.5f) to 270f,
)

private val LeftLeg = Path().apply {
    moveTo(26f, 52f)
    lineTo(26f, 63f)
    lineTo(22f, 63f)
}
private val RightLeg = Path().apply {
    moveTo(38f, 52f)
    lineTo(38f, 63f)
    lineTo(42f, 63f)
}
private val LeftArmDown = Path().apply {
    moveTo(12f, 36f)
    relativeQuadraticTo(-10f, 2f, -10f, 11f)
}
private val RightArmDown = Path().apply {
    moveTo(52f, 36f)
    relativeQuadraticTo(10f, 2f, 10f, 11f)
}
private val LeftArmUp = Path().apply {
    moveTo(12f, 30f)
    relativeQuadraticTo(-10f, -4f, -9f, -14f)
}
private val RightArmUp = Path().apply {
    moveTo(52f, 30f)
    relativeQuadraticTo(10f, -4f, 9f, -14f)
}

private val BankRoof = Path().apply {
    moveTo(32f, 9f)
    lineTo(58f, 23.5f)
    lineTo(58f, 28f)
    lineTo(6f, 28f)
    lineTo(6f, 23.5f)
    close()
}

private val Smile = Path().apply {
    moveTo(-4f, 5f)
    relativeQuadraticTo(4f, 3.5f, 8f, 0f)
}
private val Frown = Path().apply {
    moveTo(-4f, 7.5f)
    relativeQuadraticTo(4f, -3.5f, 8f, 0f)
}
private val HappyEyes = Path().apply {
    moveTo(-10f, -1f)
    relativeQuadraticTo(3f, -4.5f, 6f, 0f)
    moveTo(4f, -1f)
    relativeQuadraticTo(3f, -4.5f, 6f, 0f)
}
private val ShutEyes = Path().apply {
    moveTo(-10f, -2f)
    relativeQuadraticTo(3f, 2.5f, 6f, 0f)
    moveTo(4f, -2f)
    relativeQuadraticTo(3f, 2.5f, 6f, 0f)
}
private val WorriedBrows = Path().apply {
    moveTo(-11f, -8f)
    relativeLineTo(6f, 2.5f)
    moveTo(11f, -8f)
    relativeLineTo(-6f, 2.5f)
}

private val Zed = Path().apply {
    moveTo(50f, 10f)
    relativeLineTo(6f, 0f)
    relativeLineTo(-6f, 7f)
    relativeLineTo(6f, 0f)
}
private val Drop = Path().apply {
    moveTo(56f, 12f)
    relativeQuadraticTo(3f, 4f, 0f, 6f)
    relativeQuadraticTo(-3f, -2f, 0f, -6f)
    close()
}
private val Sparkles = Path().apply {
    moveTo(6f, 4f)
    relativeLineTo(0f, 6f)
    moveTo(3f, 7f)
    relativeLineTo(6f, 0f)
    moveTo(58f, 2f)
    relativeLineTo(0f, 5f)
    moveTo(55.5f, 4.5f)
    relativeLineTo(5f, 0f)
}
