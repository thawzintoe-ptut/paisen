package com.ptut.expense.design

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.vector.toPath

/** What a group's picture shows. [Other] is for a group whose name and type say nothing. */
enum class GroupPicture { Trip, Ride, Food, Market, Shopping, Party, Love, Flat, Home, Bills, Internet, Work, School, Movie, Music, Other }

/**
 * A group as a few flat shapes in a circle, on a quiet colour picked from its [name] by [groupGroundFor].
 * Drawn in its own 100 by 100 box. Silent to a screen reader: the name stands beside it.
 */
@Composable
fun GroupPictureAvatar(picture: GroupPicture, name: String, modifier: Modifier = Modifier) {
    val ground = remember(name) { groupGrounds[groupGroundFor(name)] }
    Canvas(modifier.clip(CircleShape)) {
        drawRect(ground)
        scale(size.minDimension / BOX, pivot = Offset.Zero) {
            when (picture) {
                GroupPicture.Trip -> trip()
                GroupPicture.Ride -> ride()
                GroupPicture.Food -> food()
                GroupPicture.Market -> market()
                GroupPicture.Shopping -> shopping()
                GroupPicture.Party -> party()
                GroupPicture.Love -> love()
                GroupPicture.Flat -> flat()
                GroupPicture.Home -> home()
                GroupPicture.Bills -> bills()
                GroupPicture.Internet -> internet()
                GroupPicture.Work -> work()
                GroupPicture.School -> school()
                GroupPicture.Movie -> movie()
                GroupPicture.Music -> music()
                GroupPicture.Other -> other()
            }
        }
    }
}

/** Behind the picture, so two trips do not look the same. */
internal val groupGrounds = listOf(
    Color(0xFFE9E3D8),
    Color(0xFFDDE1E5),
    Color(0xFFE4E0EA),
    Color(0xFFE9DED6),
    Color(0xFFDDE4DD),
    Color(0xFFEAE4D2),
)

/** A place in [groupGrounds]. The name syncs and the colour does not, so every phone has to reach the same one. */
internal fun groupGroundFor(name: String): Int = (nameSpread(name) % groupGrounds.size.toUInt()).toInt()

private fun DrawScope.trip() {
    disc(Gold, x = 62f, y = 34f, r = 9f)
    drawPath(GroupShapes.farHill, Mist)
    drawPath(GroupShapes.nearHill, Ink)
}

private fun DrawScope.ride() {
    disc(Gold, x = 50f, y = 42f, r = 11f)
    block(Mist, x = 0f, y = 42f, width = BOX, height = 58f)
    drawPath(GroupShapes.road, Ink)
    drawPath(GroupShapes.roadMarks, Gold)
}

private fun DrawScope.food() {
    disc(Gold, x = 50f, y = 48f, r = 15f)
    drawPath(GroupShapes.bowl, Ink)
}

private fun DrawScope.market() {
    line(GroupShapes.basketHandle, Clay, width = 3.4f)
    disc(Sage, x = 43f, y = 48f, r = 9f)
    disc(Gold, x = 58f, y = 47f, r = 9f)
    drawPath(GroupShapes.basket, Ink)
}

private fun DrawScope.shopping() {
    line(GroupShapes.bagHandle, Gold, width = 3.4f)
    drawPath(GroupShapes.bag, Ink)
}

private fun DrawScope.party() {
    drawPath(GroupShapes.glass, Mist)
    drawPath(GroupShapes.drink, Gold)
    block(Ink, x = 48.7f, y = 54f, width = 2.6f, height = 21f)
    block(Ink, x = 39f, y = 75f, width = 22f, height = 2.8f, corner = 1.4f)
}

private fun DrawScope.love() {
    disc(Clay, x = 40f, y = 50f, r = 18f)
    disc(Ink, x = 60f, y = 50f, r = 18f)
    drawPath(GroupShapes.overlap, Gold)
}

private fun DrawScope.flat() {
    block(Mist, x = 50f, y = 42f, width = 22f, height = 58f)
    block(Ink, x = 29f, y = 26f, width = 24f, height = 74f)
    block(Gold, x = 37f, y = 36f, width = 3f, height = 7f)
    block(Gold, x = 43f, y = 36f, width = 3f, height = 7f)
    block(Gold, x = 37f, y = 50f, width = 3f, height = 7f)
}

private fun DrawScope.home() {
    drawPath(GroupShapes.house, Ink)
    drawPath(GroupShapes.door, Gold)
}

private fun DrawScope.bills() {
    disc(Gold, x = 50f, y = 43f, r = 18f)
    block(Ink, x = 43f, y = 66f, width = 14f, height = 3.4f, corner = 1.7f)
    block(Ink, x = 45.5f, y = 72.5f, width = 9f, height = 3.4f, corner = 1.7f)
}

private fun DrawScope.internet() {
    line(GroupShapes.farWave, Ink, width = 5f)
    line(GroupShapes.nearWave, Mist, width = 5f)
    disc(Gold, x = 50f, y = 67f, r = 5f)
}

private fun DrawScope.work() {
    block(Ink, x = 29f, y = 30f, width = 42f, height = 31f, corner = 3f)
    block(Clay, x = 22f, y = 65f, width = 56f, height = 4.4f, corner = 2.2f)
}

private fun DrawScope.school() {
    drawPath(GroupShapes.leftPage, Ink)
    drawPath(GroupShapes.rightPage, Mist)
    drawPath(GroupShapes.bookmark, Gold)
}

private fun DrawScope.movie() {
    block(Ink, x = 24f, y = 32f, width = 52f, height = 36f, corner = 3f)
    drawPath(GroupShapes.play, Gold)
}

private fun DrawScope.music() {
    disc(Ink, x = 50f, y = 50f, r = 26f)
    disc(Gold, x = 50f, y = 50f, r = 8f)
    disc(Pearl, x = 50f, y = 50f, r = 2f)
}

private fun DrawScope.other() {
    disc(Mist, x = 50f, y = 39f, r = 14f)
    disc(Ink, x = 40f, y = 58f, r = 14f)
    disc(Gold, x = 60f, y = 58f, r = 14f)
}

private fun DrawScope.disc(colour: Color, x: Float, y: Float, r: Float) = drawCircle(colour, r, Offset(x, y))

private fun DrawScope.line(path: Path, colour: Color, width: Float) = drawPath(path, colour, style = Stroke(width, cap = StrokeCap.Round))

private fun DrawScope.block(colour: Color, x: Float, y: Float, width: Float, height: Float, corner: Float = 0f) =
    drawRoundRect(colour, topLeft = Offset(x, y), size = Size(width, height), cornerRadius = CornerRadius(corner))

private object GroupShapes {
    val farHill = shape("M-4 78L32 42L70 80V104H-4Z")
    val nearHill = shape("M16 104L62 58L106 98V104Z")
    val road = shape("M45 42H55L82 104H18Z")
    val roadMarks = shape("M49.2 52H50.8L51.4 64H48.6ZM48.2 72H51.8L52.8 90H47.2Z")
    val bowl = shape("M22 49H78C78 66 66 77 50 77C34 77 22 66 22 49Z")
    val basketHandle = shape("M34 50C34 22 66 22 66 50")
    val basket = shape("M24 50H76L69 76H31Z")
    val bagHandle = shape("M40 42C40 22 60 22 60 42")
    val bag = shape("M31 40H69L73 77H27Z")
    val glass = shape("M39 23H61L58 47C57 57 43 57 42 47Z")
    val drink = shape("M40.4 34H59.6L58 47C57 57 43 57 42 47Z")
    val overlap = shape("M50 35.03A18 18 0 0 1 50 64.97A18 18 0 0 1 50 35.03Z")
    val house = shape("M50 26L80 53V104H20V53Z")
    val door = shape("M41 104V68C41 56 59 56 59 68V104Z")
    val farWave = shape("M25 46C39 31 61 31 75 46")
    val nearWave = shape("M36 56C44 48 56 48 64 56")
    val leftPage = shape("M50 36C42 30 33 29 24 30V66C33 65 42 66 50 72Z")
    val rightPage = shape("M50 36C58 30 67 29 76 30V66C67 65 58 66 50 72Z")
    val bookmark = shape("M61 30.8H67V46L64 43L61 46Z")
    val play = shape("M45 42L59 50L45 58Z")
}

private fun shape(data: String): Path = addPathNodes(data).toPath()

private const val BOX = 100f

private val Ink = Color(0xFF25233F)
private val Clay = Color(0xFFB98B73)
private val Sage = Color(0xFF8E9C8A)
private val Gold = Color(0xFFC7A466)
private val Mist = Color(0xFFAEB6C4)
private val Pearl = Color(0xFFEFEAE0)
