package com.ptut.expense.shared

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.ptut.expense.design.PtutIcon
import com.ptut.expense.design.SkySizes
import com.ptut.expense.design.Spacing
import com.ptut.expense.design.ptut
import com.ptut.expense.ui.sky.SkyName

/**
 * A person as a picture with their name under it, for a row or a grid of people. [below] is what the
 * screen has to say about them, and [spoken] what a screen reader hears for a name with a tick.
 */
@Composable
internal fun PersonFace(
    name: String,
    modifier: Modifier = Modifier,
    /** The stored name behind [name], which is "You" for you. */
    avatarName: String = name,
    ticked: Boolean = false,
    /** Only the picture fades; the words keep full contrast. */
    faded: Boolean = false,
    spoken: String = name,
    below: @Composable ColumnScope.() -> Unit = {},
) {
    FaceCell(
        name = name,
        spoken = spoken,
        modifier = modifier,
        picture = {
            MemberAvatar(avatarName, size = SkySizes.face, modifier = if (faded) Modifier.alpha(FADED_ALPHA) else Modifier)
            if (ticked) FaceTick(Modifier.align(Alignment.BottomEnd))
        },
        below = below,
    )
}

/** The dashed place at the end of a grid of people, for a name not there yet. */
@Composable
internal fun NewPersonFace(label: String, modifier: Modifier = Modifier) {
    val ink = MaterialTheme.colorScheme.onSurface
    val dash = MaterialTheme.colorScheme.onSurfaceVariant
    FaceCell(
        name = label,
        spoken = label,
        modifier = modifier,
        nameLines = 2,
        picture = {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(SkySizes.face).drawBehind {
                    val line = SkySizes.hairline.toPx()
                    val dashes = PathEffect.dashPathEffect(floatArrayOf(SkySizes.dash.toPx(), SkySizes.dashGap.toPx()))
                    drawCircle(dash, radius = (size.minDimension - line) / 2f, style = Stroke(width = line, pathEffect = dashes))
                },
            ) {
                Icon(PtutIcon.Add.image, contentDescription = null, tint = ink, modifier = Modifier.size(SkySizes.addGlyph))
            }
        },
    )
}

@Composable
private fun FaceCell(
    name: String,
    spoken: String,
    modifier: Modifier = Modifier,
    nameLines: Int = 1,
    picture: @Composable BoxScope.() -> Unit,
    below: @Composable ColumnScope.() -> Unit = {},
) {
    Column(modifier.widthIn(min = SkySizes.faceCell).fillMaxHeight().padding(horizontal = Spacing.xxs), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(content = picture)
        SkyName(
            text = name,
            style = MaterialTheme.typography.labelLarge.copy(textAlign = TextAlign.Center),
            maxLines = nameLines,
            modifier = Modifier
                .padding(top = Spacing.xxs)
                .widthIn(max = SkySizes.faceName * LocalDensity.current.fontScale)
                .semantics { contentDescription = spoken },
        )
        // A Burmese name is a taller line, so in a FaceRow this keeps the amounts level.
        Spacer(Modifier.weight(1f))
        below()
    }
}

/** Faces in one row that slides, cells as tall as the tallest. Not lazy: a screen reader hears everyone. */
@Composable
internal fun FaceRow(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) =
    Row(modifier.horizontalScroll(rememberScrollState()).height(IntrinsicSize.Max).padding(start = Spacing.xs, end = Spacing.xs, bottom = Spacing.xs), content = content)

/** Overlapping faces, for who a group or a bill is with. Their names stand beside them, so they are silent. */
@Composable
internal fun FacePile(names: List<String>, modifier: Modifier = Modifier) {
    val ring = Modifier.background(MaterialTheme.ptut.raised, CircleShape).padding(SkySizes.cardRim)
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(-Spacing.xs)) {
        names.forEach { MemberAvatar(it, size = SkySizes.faceSmall, modifier = ring) }
    }
}

/** A green tick on the edge of a face, ringed in white so it stands off any picture. */
@Composable
private fun FaceTick(modifier: Modifier = Modifier) {
    val ring = MaterialTheme.ptut.raised
    Icon(
        imageVector = PtutIcon.Check.image,
        contentDescription = null,
        tint = ring,
        modifier = modifier
            .size(SkySizes.faceTick)
            .background(ring, CircleShape)
            .padding(SkySizes.faceRing)
            .background(MaterialTheme.ptut.ok, CircleShape)
            .padding(SkySizes.faceRing),
    )
}

private const val FADED_ALPHA = 0.35f
