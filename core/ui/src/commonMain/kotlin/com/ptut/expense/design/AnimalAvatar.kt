package com.ptut.expense.design

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.vector.toPath

/**
 * A person as an animal in a circle, picked from their [name] by [animalLookFor] and drawn in its own
 * 100 by 100 box. Silent to a screen reader: the name stands beside it, or the caller says it.
 */
@Composable
fun AnimalAvatar(name: String, modifier: Modifier = Modifier) {
    val look = remember(name) { animalLookFor(name) }
    Canvas(modifier.clip(CircleShape)) {
        drawRect(animalGrounds[look.ground])
        scale(size.minDimension / BOX, pivot = Offset.Zero) {
            when (look.animal) {
                Animal.Cat -> cat()
                Animal.Bear -> bear()
                Animal.Fox -> fox()
                Animal.Rabbit -> rabbit()
                Animal.Panda -> panda()
                Animal.Frog -> frog()
                Animal.Koala -> koala()
                Animal.Dog -> dog()
                Animal.Lion -> lion()
                Animal.Tiger -> tiger()
                Animal.Elephant -> elephant()
                Animal.Penguin -> penguin()
                Animal.Chick -> chick()
                Animal.Owl -> owl()
                Animal.Deer -> deer()
                Animal.Sheep -> sheep()
                Animal.Hedgehog -> hedgehog()
                Animal.Giraffe -> giraffe()
                Animal.Raccoon -> raccoon()
                Animal.Hamster -> hamster()
            }
        }
    }
}

private fun DrawScope.cat() {
    drawPath(Shapes.catEars, Ginger)
    oval(Ginger, x = 50f, y = 57f, rx = 30f, ry = 27f)
    line(Shapes.catStripes, GingerDark, width = 3f)
    eyes()
    muzzle(Coral)
}

private fun DrawScope.bear() {
    both(27f) { disc(Brown, x = it, y = 35f, r = 11f) }
    disc(Brown, x = 50f, y = 56f, r = 30f)
    oval(Oat, x = 50f, y = 65f, rx = 14f, ry = 11f)
    eyes()
    muzzle()
}

private fun DrawScope.fox() {
    drawPath(Shapes.foxEars, Coral)
    drawPath(Shapes.foxHead, Coral)
    drawPath(Shapes.foxCheeks, Snow)
    eyes()
    oval(Line, x = 50f, y = 80f, rx = 5f, ry = 3.6f)
}

private fun DrawScope.rabbit() {
    both(38f) {
        oval(Snow, x = it, y = 25f, rx = 8f, ry = 22f)
        oval(EarPink, x = it, y = 26f, rx = 4f, ry = 15f)
    }
    disc(Snow, x = 50f, y = 60f, r = 27f)
    eyes(y = 56f)
    muzzle(Coral, y = 64f)
}

private fun DrawScope.panda() {
    both(27f) { disc(Coal, x = it, y = 34f, r = 11f) }
    disc(Snow, x = 50f, y = 57f, r = 30f)
    both(38f) { x ->
        rotate(if (x < 50f) PATCH_TILT else -PATCH_TILT, pivot = Offset(x, 53f)) { oval(Coal, x = x, y = 53f, rx = 8f, ry = 10f) }
    }
    eyes(Snow)
    muzzle(y = 66f)
}

private fun DrawScope.frog() {
    both(33f) { disc(Leaf, x = it, y = 34f, r = 12f) }
    oval(Leaf, x = 50f, y = 59f, rx = 32f, ry = 25f)
    both(33f) { disc(Snow, x = it, y = 34f, r = 7f) }
    both(34f) { disc(Line, x = it, y = 35f, r = 3.4f) }
    line(Shapes.frogSmile, Line, width = 2.4f)
}

private fun DrawScope.koala() {
    both(23f) {
        disc(SlateDark, x = it, y = 44f, r = 15f)
        disc(EarMauve, x = it, y = 44f, r = 8f)
    }
    disc(Slate, x = 50f, y = 55f, r = 28f)
    eyes()
    oval(Coal, x = 50f, y = 60f, rx = 6f, ry = 9f)
    line(Shapes.koalaSmile, Line, width = 2f)
}

private fun DrawScope.dog() {
    oval(Sand, x = 50f, y = 56f, rx = 28f, ry = 29f)
    drawPath(Shapes.dogEars, Bark)
    eyes()
    muzzle()
}

private fun DrawScope.lion() {
    both(38f) { disc(GingerDark, x = it, y = 25f, r = 12f) }
    both(22f) { disc(GingerDark, x = it, y = 38f, r = 12f) }
    both(18f) { disc(GingerDark, x = it, y = 56f, r = 12f) }
    both(24f) { disc(GingerDark, x = it, y = 73f, r = 12f) }
    both(40f) { disc(GingerDark, x = it, y = 83f, r = 12f) }
    disc(GingerDark, x = 50f, y = 55f, r = 32f)
    both(32f) { disc(Honey, x = it, y = 37f, r = 7f) }
    disc(Honey, x = 50f, y = 57f, r = 25f)
    oval(Oat, x = 50f, y = 66f, rx = 12f, ry = 9f)
    eyes(y = 53f)
    muzzle(y = 62f)
}

private fun DrawScope.tiger() {
    both(27f) {
        disc(Tangerine, x = it, y = 34f, r = 11f)
        disc(Snow, x = it, y = 34f, r = 5f)
    }
    oval(Tangerine, x = 50f, y = 57f, rx = 31f, ry = 28f)
    both(41f) { disc(Snow, x = it, y = 68f, r = 11f) }
    line(Shapes.tigerStripes, Line, width = 3.6f)
    eyes()
    muzzle(Coral, y = 63f)
}

private fun DrawScope.elephant() {
    both(20f) {
        disc(SteelDark, x = it, y = 46f, r = 18f)
        disc(EarMauve, x = it, y = 46f, r = 11f)
    }
    disc(Steel, x = 50f, y = 49f, r = 25f)
    drawPath(Shapes.elephantTrunk, Steel)
    line(Shapes.elephantFolds, SteelDark, width = 2f)
    eyes(y = 48f)
}

private fun DrawScope.penguin() {
    disc(Coal, x = 50f, y = 56f, r = 32f)
    both(39f) { disc(Snow, x = it, y = 54f, r = 13f) }
    oval(Snow, x = 50f, y = 69f, rx = 22f, ry = 16f)
    both(30f) { disc(EarPink, x = it, y = 65f, r = 4f) }
    eyes()
    drawPath(Shapes.penguinBeak, Marigold)
}

private fun DrawScope.chick() {
    line(Shapes.chickTuft, Marigold, width = 3.4f)
    disc(Lemon, x = 50f, y = 58f, r = 30f)
    both(30f) { disc(Coral, x = it, y = 65f, r = 4.5f) }
    eyes(y = 54f)
    drawPath(Shapes.chickBeak, Marigold)
}

private fun DrawScope.owl() {
    drawPath(Shapes.owlTufts, Bark)
    disc(Bark, x = 50f, y = 57f, r = 31f)
    both(37f) {
        disc(Oat, x = it, y = 53f, r = 14f)
        disc(Line, x = it, y = 53f, r = 6f)
        disc(Snow, x = it, y = 50.5f, r = 2f)
    }
    drawPath(Shapes.owlBeak, Marigold)
    line(Shapes.owlFeathers, Oat, width = 2.2f)
}

private fun DrawScope.deer() {
    line(Shapes.deerAntlers, Bark, width = 4f)
    both(21f) { oval(Fawn, x = it, y = 45f, rx = 11f, ry = 6.5f) }
    oval(Fawn, x = 50f, y = 58f, rx = 24f, ry = 28f)
    oval(Oat, x = 50f, y = 73f, rx = 14f, ry = 11f)
    both(43f) { disc(Snow, x = it, y = 40f, r = 2.4f) }
    disc(Snow, x = 50f, y = 36f, r = 2.4f)
    eyes(y = 54f)
    muzzle(y = 69f)
}

private fun DrawScope.sheep() {
    disc(Snow, x = 50f, y = 28f, r = 14f)
    both(33f) { disc(Snow, x = it, y = 33f, r = 13f) }
    both(23f) { disc(Snow, x = it, y = 50f, r = 13f) }
    both(29f) { disc(Snow, x = it, y = 69f, r = 13f) }
    both(25f) { oval(Mocha, x = it, y = 53f, rx = 10f, ry = 5.5f) }
    oval(Mocha, x = 50f, y = 60f, rx = 20f, ry = 23f)
    both(43f) { disc(Snow, x = it, y = 38f, r = 9f) }
    eyes(Snow, y = 57f)
    oval(EarPink, x = 50f, y = 70f, rx = 4f, ry = 3f)
}

private fun DrawScope.hedgehog() {
    drawPath(Shapes.hedgehogSpikes, Bark)
    both(28f) { disc(Oat, x = it, y = 48f, r = 6.5f) }
    oval(Oat, x = 50f, y = 64f, rx = 27f, ry = 22f)
    both(31f) { disc(EarPink, x = it, y = 69f, r = 4f) }
    eyes(y = 60f)
    muzzle(y = 68f)
}

private fun DrawScope.giraffe() {
    line(Shapes.giraffeHorns, Honey, width = 4.4f)
    both(41f) { disc(Bark, x = it, y = 16f, r = 4.5f) }
    both(22f) { oval(Honey, x = it, y = 41f, rx = 11f, ry = 6f) }
    oval(Honey, x = 50f, y = 52f, rx = 23f, ry = 26f)
    both(36f) { disc(GingerDark, x = it, y = 39f, r = 4.5f) }
    disc(GingerDark, x = 50f, y = 35f, r = 4f)
    oval(Oat, x = 50f, y = 73f, rx = 18f, ry = 13f)
    eyes()
    both(44f) { disc(Line, x = it, y = 70f, r = 1.8f) }
    line(Shapes.giraffeSmile, Line, width = 1.8f)
}

private fun DrawScope.raccoon() {
    drawPath(Shapes.raccoonEars, SlateDark)
    oval(Slate, x = 50f, y = 57f, rx = 32f, ry = 27f)
    both(36f) { oval(Snow, x = it, y = 51f, rx = 14f, ry = 11f) }
    both(35f) { oval(Coal, x = it, y = 55f, rx = 13f, ry = 8.5f) }
    line(Shapes.raccoonStripe, Coal, width = 5f)
    oval(Snow, x = 50f, y = 68f, rx = 13f, ry = 10f)
    eyes(Snow, y = 54f)
    muzzle(y = 64f)
}

private fun DrawScope.hamster() {
    both(28f) {
        disc(Peach, x = it, y = 34f, r = 10f)
        disc(EarPink, x = it, y = 34f, r = 5.5f)
    }
    oval(Peach, x = 50f, y = 57f, rx = 33f, ry = 28f)
    both(37f) { disc(Snow, x = it, y = 66f, r = 13f) }
    oval(Snow, x = 50f, y = 72f, rx = 16f, ry = 11f)
    both(27f) { disc(EarPink, x = it, y = 65f, r = 4.5f) }
    eyes()
    muzzle(Coral)
}

private fun DrawScope.eyes(colour: Color = Line, y: Float = 52f) = both(39f) { disc(colour, x = it, y = y, r = 3.2f) }

/** A nose at [y] and the mouth that hangs from it. */
private fun DrawScope.muzzle(nose: Color = Line, y: Float = 61f) {
    val mouth = Path().apply {
        moveTo(50f, y + 2f)
        cubicTo(50f, y + 7f, 44f, y + 7f, 43f, y + 5f)
        moveTo(50f, y + 2f)
        cubicTo(50f, y + 7f, 56f, y + 7f, 57f, y + 5f)
    }
    line(mouth, Line, width = 1.8f)
    oval(nose, x = 50f, y = y, rx = 4f, ry = 3f)
}

/** Something on the left at [x], and again on the right. */
private inline fun both(x: Float, draw: (x: Float) -> Unit) {
    draw(x)
    draw(BOX - x)
}

private fun DrawScope.disc(colour: Color, x: Float, y: Float, r: Float) = drawCircle(colour, r, Offset(x, y))

private fun DrawScope.oval(colour: Color, x: Float, y: Float, rx: Float, ry: Float) = drawOval(colour, topLeft = Offset(x - rx, y - ry), size = Size(rx * 2f, ry * 2f))

private fun DrawScope.line(path: Path, colour: Color, width: Float) = drawPath(path, colour, style = Stroke(width, cap = StrokeCap.Round))

/** Read once, on the first drawing. */
private object Shapes {
    val catEars = shape("M24 24L42 36L26 52ZM76 24L58 36L74 52Z")
    val catStripes = shape("M50 30V40M42 31L44 39M58 31L56 39")
    val foxEars = shape("M20 22L44 34L26 54ZM80 22L56 34L74 54Z")
    val foxHead = shape("M20 48C26 30 74 30 80 48C78 68 60 84 50 84C40 84 22 68 20 48Z")
    val foxCheeks = shape("M20 50C34 50 46 60 50 84C40 84 22 70 20 50ZM80 50C66 50 54 60 50 84C60 84 78 70 80 50Z")
    val frogSmile = shape("M34 62C42 72 58 72 66 62")
    val koalaSmile = shape("M44 73C47 76 53 76 56 73")
    val dogEars = shape("M26 32C12 38 14 68 24 72C32 66 32 44 34 34ZM74 32C88 38 86 68 76 72C68 66 68 44 66 34Z")
    val tigerStripes = shape("M50 31V42M41 33L43 42M59 33L57 42M21 53L29 55M21 63L29 62M79 53L71 55M79 63L71 62")
    val elephantTrunk = shape("M42 55C43 70 42 82 47 88C51 92 59 90 59 84C59 80 55 81 55 77C55 71 57 65 58 55Z")
    val elephantFolds = shape("M46 68H54M47 75H53")
    val penguinBeak = shape("M42 59L58 59L50 69Z")
    val chickTuft = shape("M50 32C48 24 45 21 41 19M50 32C50 24 52 20 55 17")
    val chickBeak = shape("M41 62L50 56L59 62L50 69Z")
    val owlTufts = shape("M20 22L46 34L24 54ZM80 22L54 34L76 54Z")
    val owlBeak = shape("M45 60L55 60L50 70Z")
    val owlFeathers = shape("M39 76L42 79L45 76M47 80L50 83L53 80M55 76L58 79L61 76")
    val deerAntlers = shape("M40 34C35 27 34 21 35 13M35 24L26 18M60 34C65 27 66 21 65 13M65 24L74 18")
    val hedgehogSpikes = shape("M22 69L13 67L19 60L11 55L20 50L13 43L23 41L19 33L28 34L27 24L36 28L38 19L45 25L50 17L55 25L62 19L64 28L73 24L72 34L81 33L77 41L87 43L80 50L89 55L81 60L87 67L78 69Z")
    val giraffeHorns = shape("M41 32V17M59 32V17")
    val giraffeSmile = shape("M43 77C46 81 54 81 57 77")
    val raccoonEars = shape("M20 24L44 34L24 52ZM80 24L56 34L76 52Z")
    val raccoonStripe = shape("M50 33V46")

    private fun shape(data: String): Path = addPathNodes(data).toPath()
}

private const val BOX = 100f
private const val PATCH_TILT = 20f

private val Line = Color(0xFF17171B)
private val Coal = Color(0xFF2B2F3F)
private val Snow = Color(0xFFFFFFFF)
private val Ginger = Color(0xFFF2A65A)
private val GingerDark = Color(0xFFC9762E)
private val Coral = Color(0xFFE8674A)
private val Brown = Color(0xFF9A6A48)
private val Oat = Color(0xFFE9CDB2)
private val EarPink = Color(0xFFFFB9B0)
private val Leaf = Color(0xFF5DAE6B)
private val Slate = Color(0xFFA3AABF)
private val SlateDark = Color(0xFF8E95AB)
private val EarMauve = Color(0xFFE4C9D6)
private val Sand = Color(0xFFF1D3A8)
private val Bark = Color(0xFF8A5638)
private val Honey = Color(0xFFF6C566)
private val Tangerine = Color(0xFFF08A3C)
private val Steel = Color(0xFF93B0CE)
private val SteelDark = Color(0xFF7894B4)
private val Marigold = Color(0xFFF39A1E)
private val Lemon = Color(0xFFFFD747)
private val Fawn = Color(0xFFC88C5A)
private val Mocha = Color(0xFF6B5348)
private val Peach = Color(0xFFE3A76F)
