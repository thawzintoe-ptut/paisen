package com.ptut.expense.design

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection

/**
 * Where the pages start in the window, in pixels: past the system bars, as the shell lays them out.
 * Never a page's own position, which is wrong while it slides in.
 */
val LocalGroundOrigin = compositionLocalOf { IntOffset.Zero }

/** The whole ground, drawn once and small by [PtutTheme]; every page scales its own part of it up. */
internal val LocalGroundPicture = staticCompositionLocalOf<ImageBitmap?> { null }

/** The page every screen stands on: soft patches of pearl grey that stay still while the page scrolls. */
@Composable
fun Modifier.skyGround(): Modifier = skyStrip { 0 }

/**
 * A line that stays while rows pass under it, painted as the ground behind it so it shows no edge.
 * [top] is how far below its page's top it stands, in pixels, read while drawing.
 */
@Composable
fun Modifier.skyStrip(top: () -> Int): Modifier {
    val plain = MaterialTheme.colorScheme.background
    val picture = LocalGroundPicture.current
    val origin = LocalGroundOrigin.current
    val window = LocalWindowInfo.current.containerSize
    return drawBehind {
        if (picture == null) {
            drawRect(plain)
        } else {
            clipRect { drawImage(picture, dstOffset = IntOffset(-origin.x, -origin.y - top().coerceAtLeast(0)), dstSize = window) }
        }
    }
}

@Composable
internal fun rememberGroundPicture(palette: Palette): ImageBitmap {
    val window = LocalWindowInfo.current.containerSize
    return remember(window, palette) { groundPicture(groundPictureSize(window), palette) }
}

/** An eighth of the window is enough: the patches are soft, so scaling them back up shows no step. */
internal fun groundPictureSize(window: IntSize): IntSize =
    IntSize((window.width / PICTURE_SHARE).coerceAtLeast(1), (window.height / PICTURE_SHARE).coerceAtLeast(1))

private fun groundPicture(size: IntSize, palette: Palette): ImageBitmap {
    val picture = ImageBitmap(size.width, size.height)
    val area = Size(size.width * 1f, size.height * 1f)
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(picture), area) {
        drawRect(palette.surface)
        PatchPlaces.zip(palette.groundPatches) { place, color ->
            val center = Offset(area.width * place.x, area.height * place.y)
            val radius = area.width * place.radius
            drawCircle(Brush.radialGradient(listOf(color, color.copy(alpha = 0f)), center, radius), radius, center)
        }
    }
    return picture
}

/** Shares of the window: [x] and [radius] of its width, [y] of its height. */
private class PatchPlace(val x: Float, val y: Float, val radius: Float)

private val PatchPlaces = listOf(
    PatchPlace(0.19f, 0.08f, 0.45f),
    PatchPlace(0.84f, 0.19f, 0.42f),
    PatchPlace(0.11f, 0.48f, 0.48f),
    PatchPlace(0.78f, 0.55f, 0.47f),
    PatchPlace(0.27f, 0.89f, 0.45f),
    PatchPlace(0.89f, 0.91f, 0.39f),
)

private const val PICTURE_SHARE = 8
