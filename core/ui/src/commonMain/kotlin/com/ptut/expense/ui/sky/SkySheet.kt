package com.ptut.expense.ui.sky

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.ptut.expense.design.PtutIcon
import com.ptut.expense.design.SkySizes
import com.ptut.expense.design.Spacing
import com.ptut.expense.design.orStill
import com.ptut.expense.design.ptut
import com.ptut.expense.design.ptutMotion
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.min

/**
 * Sky's sheet (p10, p17): a white card 8 in from the screen's edges, round at every corner, with a
 * short grey handle. Apart from [SkyBottomSheet] so the debug kit can draw it without a modal.
 */
@Composable
fun SkySheetSurface(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(SkySizes.sheetCorner))
            .background(MaterialTheme.colorScheme.tertiaryContainer)
            .padding(start = Spacing.md, end = Spacing.md, top = Spacing.s14, bottom = Spacing.md),
    ) {
        Box(
            Modifier
                .align(Alignment.CenterHorizontally)
                .size(SkySizes.sheetHandleWidth, SkySizes.sheetHandleHeight)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        )
        content()
    }
}

/**
 * Handed to a sheet's content: [close] slides the sheet away first, then runs `then`. Use it only
 * for an action that always ends with the sheet gone.
 */
@Stable
fun interface SkySheet {
    fun close(then: () -> Unit)
}

/**
 * [SkySheetSurface] in Material's modal sheet, which keeps the drag, the scrim and back to dismiss.
 * Its state stays inside, so callers need no opt-in to Material's experimental sheet API.
 *
 * An action inside the sheet that closes it goes through [SkySheet.close]: the card slides
 * down and the scrim fades over `sheetClose` before the caller removes it. Without that, removing
 * the sheet from the screen makes it vanish in one frame.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SkyBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    /**
     * Opens part-way when the content is taller than half the screen (#130). Off by default, and
     * off for the add sheet too: part-way would hide its Save below the fold.
     */
    openPartway: Boolean = false,
    /**
     * #214: asked before a swipe, a scrim tap or back hides the sheet. False keeps it up, and the
     * caller asks instead, as the add sheet's "Discard changes?" does.
     */
    confirmDismiss: () -> Boolean = { true },
    content: @Composable ColumnScope.(sheet: SkySheet) -> Unit,
) {
    val confirm by rememberUpdatedState(confirmDismiss)
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = !openPartway,
        confirmValueChange = { it != SheetValue.Hidden || confirm() },
    )
    val motion = MaterialTheme.ptutMotion
    val closeMillis = motion.sheetClose.orStill()
    val scope = rememberCoroutineScope()
    // 0 while the sheet is up, 1 once it has slid away.
    val leaving = remember { Animatable(0f) }
    val scrim = BottomSheetDefaults.ScrimColor
    // 0 when the sheet starts to open, 1 once our rise is done. Material opens on a spring we cannot
    // set and lands its scrim first, so the card is drawn on this curve instead while it opens.
    val openMillis = motion.sheet.orStill()
    val rising = remember { Animatable(if (openMillis == 0) 1f else 0f) }
    LaunchedEffect(Unit) { rising.animateTo(1f, tween(openMillis, easing = motion.emphasized)) }
    val rise = remember { SheetRise() }
    ModalBottomSheet(
        // Back calls this even when the hide was refused, so a sheet still showing stays open.
        onDismissRequest = { if (!sheetState.isVisible) onDismissRequest() },
        modifier = modifier
            .onSizeChanged { rise.height = it.height }
            .graphicsLayer { translationY = rise.correction(sheetState, rising.value) },
        sheetState = sheetState,
        shape = RectangleShape,
        containerColor = Color.Transparent,
        tonalElevation = Spacing.none,
        scrimColor = scrim.copy(alpha = scrim.alpha * rising.value * (1f - leaving.value)),
        // Drawn by the surface instead: Material's handle would sit outside the floating card.
        dragHandle = null,
    ) {
        val sheet = remember {
            SkySheet { then ->
                if (leaving.isRunning || leaving.value > 0f) return@SkySheet
                scope.launch {
                    leaving.animateTo(1f, tween(closeMillis, easing = motion.exit))
                    then()
                    // Leaving the screen cancels this scope. Still here two frames on means the
                    // action kept the sheet, so bring it back rather than leave it hidden over the screen.
                    withFrameNanos {}
                    withFrameNanos {}
                    leaving.snapTo(0f)
                }
            }
        }
        SkySheetSurface(
            modifier = Modifier
                .padding(start = Spacing.xs, end = Spacing.xs, bottom = Spacing.xs)
                .graphicsLayer { translationY = (size.height + Spacing.xs.toPx()) * leaving.value },
        ) { content(sheet) }
    }
}

/**
 * Where the sheet is drawn while it opens: Material moves it on its own spring, and this returns the
 * shift that puts it where our rise ([progress], 0 to 1) wants it instead. Zero for good once both
 * have landed, or once the sheet starts to close, so drags and closing stay Material's.
 */
@OptIn(ExperimentalMaterial3Api::class)
private class SheetRise {
    /** The sheet's height, from its own layout. */
    var height = 0

    /** Material's hidden offset, the first one it reports: the bottom of the space the sheet opens in. */
    private var hidden = Float.NaN
    private var done = false

    fun correction(state: SheetState, progress: Float): Float {
        if (done) return 0f
        val at = state.offsetOrNull() ?: return 0f
        if (hidden.isNaN()) hidden = at
        if (state.currentValue != SheetValue.Hidden && state.targetValue == SheetValue.Hidden) {
            done = true
            return 0f
        }
        val travel = if (state.targetValue == SheetValue.PartiallyExpanded) hidden / 2 else min(height * 1f, hidden)
        val wanted = hidden - travel * progress
        if (progress >= 1f && !state.isAnimationRunning && abs(wanted - at) < 1f) done = true
        return wanted - at
    }

    private fun SheetState.offsetOrNull(): Float? =
        runCatching { requireOffset() }.getOrNull()?.takeUnless { it.isNaN() }
}

/** How loud a [SkyStatusPill] is: grey for NOT COUNTED, ink for AMOUNT UNCLEAR so it gets noticed (K12). */
enum class SkyStatusPillTone { Quiet, Loud }

/** A small capitals pill on a review card (p08). Never a control, so it has no tap area. */
@Composable
fun SkyStatusPill(label: String, modifier: Modifier = Modifier, tone: SkyStatusPillTone = SkyStatusPillTone.Quiet) {
    val loud = tone == SkyStatusPillTone.Loud
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .semantics(mergeDescendants = true) { contentDescription = label }
            .heightIn(min = SkySizes.statusPill)
            .clip(CircleShape)
            .background(if (loud) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface)
            .padding(horizontal = Spacing.s10),
    ) {
        Text(
            text = label.uppercase(),
            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = SkyLabelTracking),
            color = if (loud) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.clearAndSetSemantics {},
        )
    }
}

/** "✓ Amount read clearly" on confirm (p13): pale sky, the tick in ink. */
@Composable
fun SkyConfidenceBadge(label: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .heightIn(min = SkySizes.confidenceBadge)
            .clip(CircleShape)
            .background(MaterialTheme.ptut.infoBg)
            .padding(horizontal = Spacing.s12),
        horizontalArrangement = Arrangement.spacedBy(Spacing.s6),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = PtutIcon.Check.image,
            contentDescription = null,
            tint = MaterialTheme.ptut.infoInk,
            modifier = Modifier.size(SkySizes.badgeTick),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
