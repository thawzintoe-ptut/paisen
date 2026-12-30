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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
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
            .layout { measurable, constraints ->
                val card = measurable.measure(constraints)
                rise.room = constraints.maxHeight
                rise.height = card.height
                layout(card.width, card.height) { card.place(0, 0) }
            }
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
    var height by mutableIntStateOf(0)

    /** The height it opens in, where Material hides it. A keyboard that opens during the rise makes it smaller. */
    var room by mutableIntStateOf(0)
    private var done = false

    fun correction(state: SheetState, progress: Float): Float {
        if (done) return 0f
        val at = state.offsetOrNull() ?: return 0f
        if (state.currentValue != SheetValue.Hidden && state.targetValue == SheetValue.Hidden) {
            done = true
            return 0f
        }
        val travel = if (state.targetValue == SheetValue.PartiallyExpanded) room / 2f else min(height, room) * 1f
        val wanted = room - travel * progress
        if (progress >= 1f && !state.isAnimationRunning && abs(wanted - at) < 1f) done = true
        return wanted - at
    }

    private fun SheetState.offsetOrNull(): Float? =
        runCatching { requireOffset() }.getOrNull()?.takeUnless { it.isNaN() }
}

/** How loud a [SkyStatusPill] is: grey for NOT COUNTED, ink for AMOUNT UNCLEAR so it gets noticed (K12), green for good news, yellow for a row to check. */
enum class SkyStatusPillTone { Quiet, Loud, Good, Check }

/** A small capitals pill on a review card (p08). Never a control, so it has no tap area. */
@Composable
fun SkyStatusPill(label: String, modifier: Modifier = Modifier, tone: SkyStatusPillTone = SkyStatusPillTone.Quiet, icon: ImageVector? = null) {
    val scheme = MaterialTheme.colorScheme
    val (fill, ink) = when (tone) {
        SkyStatusPillTone.Quiet -> scheme.surface to scheme.onSurfaceVariant
        SkyStatusPillTone.Loud -> scheme.primary to scheme.onPrimary
        SkyStatusPillTone.Good -> MaterialTheme.ptut.okBg to MaterialTheme.ptut.ok
        SkyStatusPillTone.Check -> MaterialTheme.ptut.attention to MaterialTheme.ptut.onAttention
    }
    Row(
        horizontalArrangement = Arrangement.spacedBy(Spacing.xxs, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .semantics(mergeDescendants = true) { contentDescription = label }
            .heightIn(min = SkySizes.statusPill)
            .clip(CircleShape)
            .background(fill)
            .padding(horizontal = Spacing.s10),
    ) {
        icon?.let { Icon(it, contentDescription = null, tint = ink, modifier = Modifier.size(SkySizes.moneyInArrow)) }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.clearAndSetSemantics {},
        )
    }
}
