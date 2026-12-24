package com.ptut.expense.play

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.ptut.expense.design.CrewKind
import com.ptut.expense.design.CrewMood
import com.ptut.expense.design.MoneyCrew
import com.ptut.expense.design.PlaySizes
import com.ptut.expense.design.PtutIcon
import com.ptut.expense.design.PtutRadii
import com.ptut.expense.design.Sizes
import com.ptut.expense.design.Spacing
import com.ptut.expense.design.glassCard
import com.ptut.expense.design.inMillis
import com.ptut.expense.design.orStill
import com.ptut.expense.design.ptut
import com.ptut.expense.design.ptutCrewOn
import com.ptut.expense.design.ptutMotion
import com.ptut.expense.design.ptutReduceMotion
import com.ptut.expense.design.ptutType
import com.ptut.expense.design.tappable
import com.ptut.expense.domain.Satang
import com.ptut.expense.locale.inAppDigits
import com.ptut.expense.ui.AppDigits
import com.ptut.expense.ui.sky.SkyAmount
import com.ptut.expense.ui.sky.SkyBarIconAction
import com.ptut.expense.ui.sky.SkyBottomSheet
import com.ptut.expense.ui.sky.SkyButton
import com.ptut.expense.ui.sky.SkyButtonKind
import com.ptut.expense.ui.sky.SkyChip
import com.ptut.expense.ui.sky.SkyChoiceRow
import com.ptut.expense.ui.sky.SkyEditableKeyValueRow
import com.ptut.expense.ui.sky.SkyGroupedCard
import com.ptut.expense.ui.sky.SkyListScreen
import com.ptut.expense.ui.sky.SkyName
import com.ptut.expense.ui.sky.SkyRollingAmount
import com.ptut.expense.ui.sky.SkyTextAction
import com.ptut.expense.ui.sky.largeText
import kotlinx.coroutines.launch
import kotlin.math.sin

private const val TWO_PI = 6.2831855f

private const val PI_F = 3.1415927f

/** p06's artboard for the bottle, the inside's top and bottom, and its wave, in artboard units. */
private const val JAR_W = 200f
private const val JAR_H = 250f
private const val WATER_TOP = 46f
private const val WATER_BOTTOM = 240f

/** #130: the water's top edge at 55% of the sky, the bottom at full (V2 J02). */
private const val WATER_TOP_ALPHA = 0.55f

/** #130: the glow's strength at its middle, and how far down the jar its middle sits. */
private const val GLOW_ALPHA = 0.55f
private const val GLOW_CENTRE = 0.44f
private val GLOW_FALLOFF = listOf(0f to 1f, 0.2f to 0.88f, 0.4f to 0.6f, 0.6f to 0.3f, 0.8f to 0.09f, 1f to 0f)
private const val WAVE_LENGTH = 100f

/** How high a wave rises at rest and the rise a tap adds; the back wave sits higher and out of step. */
private const val IDLE_WAVE = 4f
private const val SLOSH_WAVE = 12f
private const val BACK_RISE = 6f
private const val BACK_SHIFT = 1.3f

/** A tap tilts the water up to 11° and rocks the jar up to 4°, three swings that die away. */
private const val WATER_TILT = 11f
private const val JAR_ROCK = 4f
private const val ROCK_SWINGS = 3f

/** Points along the water's surface. */
private const val WAVE_STEPS = 32

/** J02: the jar, its pace and plan, Put money in, and every baht that went in; J03 and J04 open as sheets. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GoalJarView(
    uiState: GoalJarUiState?,
    onName: (String) -> Unit,
    onTarget: (String) -> Unit,
    onSave: () -> Unit,
    onEdit: () -> Unit,
    onPutIn: () -> Unit,
    onRemoveDeposit: (String) -> Unit,
    onArchive: () -> Unit,
    onBack: () -> Unit,
    sheet: JarSheetActions,
    onFillFrom: (String) -> Unit = {},
    /** J02's Change beside "Saves to …": J04 again. */
    onChangeAccount: () -> Unit = {},
    /** A just-in-time tip shown above the feature, or null when none is due. */
    tip: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    var askArchive by rememberSaveable { mutableStateOf(false) }
    val title = when (uiState) {
        is GoalJarUiState.Editing -> uiState.title
        is GoalJarUiState.Jar -> uiState.title
        GoalJarUiState.Missing, null -> ""
    }
    SkyListScreen(
        title = title,
        onBack = onBack,
        modifier = modifier,
        trailing = (uiState as? GoalJarUiState.Jar)?.let { jar -> { SkyBarIconAction(icon = PtutIcon.Edit, label = jar.edit, onClick = onEdit) } },
    ) {
        when (uiState) {
            null, GoalJarUiState.Missing -> Unit

            is GoalJarUiState.Editing -> {
                item {
                    Column(Modifier.padding(horizontal = Spacing.sm).glassCard().padding(horizontal = Spacing.sm, vertical = Spacing.xxs)) {
                        SkyEditableKeyValueRow(label = uiState.nameLabel, value = uiState.name, onValueChange = onName, placeholder = uiState.nameLabel)
                        SkyEditableKeyValueRow(
                            label = "${uiState.targetLabel} ${uiState.symbol}",
                            value = uiState.target,
                            onValueChange = onTarget,
                            placeholder = "0".inAppDigits(),
                            last = true,
                            visualTransformation = AppDigits,
                        )
                    }
                }
                if (uiState.fillFrom.isNotEmpty()) {
                    item {
                        Column(Modifier.padding(horizontal = Spacing.md), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                            Text(uiState.fillFromLabel, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                                uiState.fillFrom.forEach { choice -> SkyChip(label = choice.name, selected = choice.selected, onClick = { onFillFrom(choice.id) }) }
                            }
                        }
                    }
                }
                item { SkyButton(uiState.save, onClick = onSave, enabled = uiState.canSave, modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.md)) }
                item { PlayLine(uiState.noMoney, Modifier.padding(horizontal = Spacing.md)) }
            }

            is GoalJarUiState.Jar -> {
                tip?.let { slot -> item { slot() } }
                item { JarHero(uiState) }
                item {
                    Column(Modifier.padding(horizontal = Spacing.md), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        PlanCard(uiState.plan)
                        SkyButton(uiState.putIn, onClick = onPutIn, modifier = Modifier.fillMaxWidth())
                        uiState.savesTo?.let { savesTo ->
                            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, itemVerticalAlignment = Alignment.CenterVertically) {
                                Text(savesTo, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                SkyTextAction(label = uiState.change, onClick = onChangeAccount, enabled = true)
                            }
                        }
                    }
                }
                item { Text(uiState.depositsTitle, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(start = Spacing.md, end = Spacing.md, top = Spacing.sm)) }
                item {
                    if (uiState.deposits.isEmpty()) {
                        PlayLine(uiState.empty, Modifier.padding(horizontal = Spacing.md))
                    } else {
                        SkyGroupedCard(rows = uiState.deposits.map { row -> { DepositRow(row, onRemoveDeposit) } }, modifier = Modifier.padding(horizontal = Spacing.sm))
                    }
                }
                item { PlayLine(uiState.footer, Modifier.padding(horizontal = Spacing.md)) }
                item { SkyButton(uiState.archive, onClick = { askArchive = true }, kind = SkyButtonKind.Second, modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.md)) }
            }
        }
    }
    (uiState as? GoalJarUiState.Jar)?.sheet?.let { open -> JarSheet(open, sheet) }
    (uiState as? GoalJarUiState.Jar)?.takeIf { askArchive }?.let { jar ->
        ArchiveJarSheet(
            jar = jar,
            onConfirm = {
                askArchive = false
                onArchive()
            },
            onDismiss = { askArchive = false },
        )
    }
}

/** Asked first: putting the jar away takes it off Play. */
@Composable
private fun ArchiveJarSheet(jar: GoalJarUiState.Jar, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    SkyBottomSheet(onDismissRequest = onDismiss) { sheet ->
        Text(jar.archiveAsk, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(top = Spacing.sm))
        Text(jar.archiveBody, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = Spacing.xs))
        Row(Modifier.fillMaxWidth().padding(top = Spacing.lg), horizontalArrangement = Arrangement.spacedBy(Spacing.s12)) {
            SkyButton(jar.keep, onClick = { sheet.close(onDismiss) }, kind = SkyButtonKind.Second, modifier = Modifier.weight(1f))
            SkyButton(jar.archive, onClick = { sheet.close(onConfirm) }, kind = SkyButtonKind.Danger, modifier = Modifier.weight(1f))
        }
    }
}

/** What the sheet over the jar can do (J03). */
data class JarSheetActions(
    val onDismiss: () -> Unit,
    val onPick: (Satang) -> Unit,
    val onMoved: () -> Unit,
    /**
     * J03: opens the bank app; nothing is recorded until the slip, or "I already moved it".
     * Null leaves the button out, where this phone cannot open it.
     */
    val onOpenBank: (() -> Unit)? = null,
    val onPickAccount: (String) -> Unit = {},
    val onUseAccount: () -> Unit = {},
)

/** The jar, its percent and "฿7,400 saved of ฿12,000" (J02). */
@Composable
private fun JarHero(jar: GoalJarUiState.Jar) {
    Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.md), horizontalAlignment = Alignment.CenterHorizontally) {
        if (ptutCrewOn) {
            // V2 C03: the jar is Jar of the money crew, as full as the saving is, cheering once it is full.
            MoneyCrew(
                kind = CrewKind.Jar,
                mood = if (jar.fraction >= 1f) CrewMood.Cheer else CrewMood.Idle,
                width = PlaySizes.jarWidth,
                modifier = Modifier.padding(top = Spacing.xs).jarGlow(),
                level = jar.fraction,
                contentDescription = jar.label,
            )
        } else {
            GoalJarFill(jar.fraction, jar.label, Modifier.padding(top = Spacing.xs).jarGlow())
        }
        Text(jar.percent, style = MaterialTheme.ptutType.hero, color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center, modifier = Modifier.padding(top = Spacing.s12))
        Text(jar.savedOf, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = Spacing.xs))
    }
}

@Composable
private fun PlanCard(plan: String) {
    Text(
        plan,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .fillMaxWidth()
            .glassCard()
            .padding(horizontal = Spacing.md, vertical = Spacing.s14),
    )
}

/** "Saves to Savings ••4821 · Change": J04 asked once, changed here. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DepositRow(row: DepositRowUiModel, onRemove: (String) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.padding(horizontal = Spacing.sm, vertical = Spacing.s12),
        horizontalArrangement = Arrangement.spacedBy(Spacing.s12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(Sizes.medallionGlyph).clip(CircleShape).background(MaterialTheme.ptut.infoBg),
        ) {
            Icon((if (row.fromSlip) PtutIcon.AccountBalance else PtutIcon.Check).image, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(Sizes.toastIcon))
        }
        Column(Modifier.weight(1f)) {
            SkyName(row.name, maxLines = Int.MAX_VALUE)
            Text(row.meta, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        // Large text puts Remove under the amount, or the name is left one letter wide.
        FlowRow(maxItemsInEachRow = if (largeText) 1 else 2, horizontalArrangement = Arrangement.spacedBy(Spacing.s12, Alignment.End), itemVerticalAlignment = Alignment.CenterVertically) {
            SkyAmount(row.amount)
            if (row.remove != null) {
                SkyTextAction(
                    label = row.remove,
                    onClick = { onRemove(row.id) },
                    enabled = true,
                    modifier = Modifier.semantics { contentDescription = row.removeLabel.orEmpty() },
                )
            }
        }
    }
}

/** J03's Put money in, or J04's Where do you save, over the jar. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun JarSheet(sheet: JarSheetUiModel, actions: JarSheetActions) {
    SkyBottomSheet(onDismissRequest = actions.onDismiss) {
        when (sheet) {
            is JarSheetUiModel.PutMoneyIn -> {
                Text(sheet.title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(top = Spacing.sm))
                SkyRollingAmount(
                    symbol = sheet.amount.symbol,
                    whole = sheet.amount.whole,
                    fraction = sheet.amount.fraction,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.fillMaxWidth().padding(top = Spacing.s14),
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth().padding(top = Spacing.s14),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                ) {
                    sheet.choices.forEach { choice -> SkyChip(label = choice.label, selected = choice.selected, onClick = { actions.onPick(choice.amount) }) }
                }
                Column(Modifier.padding(top = Spacing.md), verticalArrangement = Arrangement.spacedBy(Spacing.s12)) {
                    sheet.steps.forEachIndexed { index, step -> StepLine(index + 1, step) }
                }
                val openBank = actions.onOpenBank?.takeIf { sheet.openBank != null }
                openBank?.let { SkyButton(sheet.openBank.orEmpty(), onClick = it, modifier = Modifier.fillMaxWidth().padding(top = Spacing.md)) }
                SkyButton(
                    sheet.moved,
                    onClick = actions.onMoved,
                    kind = if (openBank == null) SkyButtonKind.Ink else SkyButtonKind.Second,
                    modifier = Modifier.fillMaxWidth().padding(top = if (openBank == null) Spacing.md else Spacing.xs),
                )
            }

            is JarSheetUiModel.WhereSave -> {
                Text(sheet.title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(top = Spacing.sm))
                Text(sheet.body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = Spacing.xs))
                Column(Modifier.fillMaxWidth().padding(top = Spacing.md)) {
                    (sheet.accounts + sheet.cash).forEach { choice ->
                        SkyChoiceRow(
                            label = choice.title,
                            selected = choice.selected,
                            onClick = { actions.onPickAccount(choice.id) },
                            icon = if (choice.id == sheet.cash.id) null else PtutIcon.AccountBalance,
                            detail = choice.sub,
                        )
                    }
                }
                Text(sheet.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = Spacing.sm))
                SkyButton(sheet.use, onClick = actions.onUseAccount, enabled = sheet.canUse, modifier = Modifier.fillMaxWidth().padding(top = Spacing.md))
            }
        }
    }
}

/** A numbered step on Put money in: a small ink disc and the line. */
@Composable
private fun StepLine(number: Int, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s12), verticalAlignment = Alignment.Top) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(Sizes.toastIcon).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
        ) {
            Text(number.toString(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimary)
        }
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
    }
}

/**
 * The jar (D13), drawn from p06's bottle: a lid, a neck and a round body. Two waves cross on the
 * water all the time while it is on screen; a tap sloshes it and rocks the jar, then both settle.
 * Under reduced motion the water lies flat and still.
 */
@Composable
private fun GoalJarFill(fraction: Float, label: String, modifier: Modifier = Modifier) {
    val motion = MaterialTheme.ptutMotion
    val still = ptutReduceMotion
    val scope = rememberCoroutineScope()
    val sloshMillis = motion.jarSlosh.orStill()
    // No transition at all while still: an endless tween, even of nothing, keeps the frame clock awake.
    val phase = if (still) {
        0f
    } else {
        rememberInfiniteTransition(label = "jar water").animateFloat(
            initialValue = 0f,
            targetValue = TWO_PI,
            animationSpec = infiniteRepeatable(tween(durationMillis = motion.jarIdle.inMillis, easing = motion.linear), RepeatMode.Restart),
            label = "jar phase",
        ).value
    }
    val slosh = remember { Animatable(0f) }
    val front = MaterialTheme.ptut.accent
    // #130: the sky deepens toward the bottom of the water; built once, not on every wave frame.
    val waterSky = remember(front) { listOf(front.copy(alpha = WATER_TOP_ALPHA), front) }
    val back = MaterialTheme.ptut.barTrack
    val glass = MaterialTheme.colorScheme.tertiaryContainer
    val ink = MaterialTheme.colorScheme.primary
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(PlaySizes.jarWidth, PlaySizes.jarHeight)
            .tappable(PtutRadii.r28, Role.Button) {
                if (still) return@tappable
                scope.launch {
                    slosh.snapTo(1f)
                    slosh.animateTo(0f, tween(durationMillis = sloshMillis, easing = motion.standard))
                }
            }
            .clearAndSetSemantics { contentDescription = label },
    ) {
        Canvas(
            Modifier
                .size(PlaySizes.jarWidth, PlaySizes.jarHeight)
                .graphicsLayer { rotationZ = JAR_ROCK * rock(slosh.value) },
        ) {
            val sx = size.width / JAR_W
            val sy = size.height / JAR_H
            val line = PlaySizes.stampRing.toPx()
            val lid = Path().apply {
                addRoundRect(RoundRect(70f * sx, 8f * sy, 130f * sx, 30f * sy, CornerRadius(6f * sx, 6f * sy)))
            }
            val body = bottle(sx, sy, inset = 0f)
            val inside = bottle(sx, sy, inset = 2f)
            drawPath(lid, glass)
            drawPath(lid, ink, style = Stroke(width = line))
            drawPath(body, glass)
            clipPath(inside) {
                val top = WATER_TOP * sy
                val bottom = WATER_BOTTOM * sy
                val level = bottom - (bottom - top) * fraction.coerceIn(0f, 1f)
                val lift = if (still) 0f else (IDLE_WAVE + SLOSH_WAVE * slosh.value) * sy
                rotate(degrees = if (still) 0f else WATER_TILT * rock(slosh.value), pivot = Offset(size.width / 2, level)) {
                    drawPath(water(level - BACK_RISE * sy, lift, -phase + BACK_SHIFT, sx), back)
                    drawPath(water(level, lift, phase, sx), Brush.verticalGradient(waterSky, startY = level, endY = bottom))
                }
            }
            drawPath(body, ink, style = Stroke(width = line))
        }
    }
}

/** p06's bottle in its 200 × 250 artboard, scaled; [inset] pulls the outline in for the water's clip. */
private fun bottle(sx: Float, sy: Float, inset: Float): Path = Path().apply {
    val i = inset
    moveTo((60f + i) * sx, (30f + i) * sy)
    lineTo((140f - i) * sx, (30f + i) * sy)
    lineTo((140f - i) * sx, 44f * sy)
    cubicTo(162f * sx, 54f * sy, (176f - i) * sx, 74f * sy, (176f - i) * sx, 100f * sy)
    lineTo((176f - i) * sx, 218f * sy)
    cubicTo((176f - i) * sx, 232f * sy, 165f * sx, (242f - i) * sy, 152f * sx, (242f - i) * sy)
    lineTo(48f * sx, (242f - i) * sy)
    cubicTo(35f * sx, (242f - i) * sy, (24f + i) * sx, 232f * sy, (24f + i) * sx, 218f * sy)
    lineTo((24f + i) * sx, 100f * sy)
    cubicTo((24f + i) * sx, 74f * sy, 38f * sx, 54f * sy, (60f + i) * sx, 44f * sy)
    close()
}

/**
 * #130, V2 J02 and J03: a soft glow behind the big jar, which shows through the Put money in
 * sheet too. It fades in once; with reduce motion it is simply there.
 */
private fun Modifier.jarGlow(): Modifier = composed {
    val motion = MaterialTheme.ptutMotion
    val fadeMillis = motion.meterFill.orStill()
    // Saved, so scrolling the jar off the list and back does not fade it in a second time.
    var seen by rememberSaveable { mutableStateOf(false) }
    val still = ptutReduceMotion
    val shown = remember { Animatable(if (seen || still) 1f else 0f) }
    LaunchedEffect(Unit) {
        // Decelerating, so the glow blooms quickly and settles softly instead of ramping evenly.
        shown.animateTo(1f, tween(durationMillis = fadeMillis, easing = motion.emphasized))
        seen = true
    }
    val glow = MaterialTheme.ptut.accent
    drawBehind {
        val radius = PlaySizes.jarGlow.toPx() / 2
        // Never higher than its own radius, so the glow's top edge stays under the top bar, not on it.
        val centre = Offset(size.width / 2, maxOf(size.height * GLOW_CENTRE, radius))
        drawCircle(
            // A bell-shaped falloff: two stops fade in a straight line and leave a visible ring.
            brush = Brush.radialGradient(
                *GLOW_FALLOFF.map { (at, strength) -> at to glow.copy(alpha = GLOW_ALPHA * strength * shown.value) }.toTypedArray(),
                center = centre,
                radius = radius,
            ),
            radius = radius,
            center = centre,
        )
    }
}

/** The water below a wave at [level]: two crests across the jar, as p06's 100-wide wave. */
private fun DrawScope.water(level: Float, lift: Float, phase: Float, sx: Float): Path = Path().apply {
    val wavelength = WAVE_LENGTH * sx
    val reach = size.width
    moveTo(-reach, size.height * 2)
    var x = -reach
    while (x <= size.width + reach) {
        lineTo(x, level + lift * sin(phase + TWO_PI * x / wavelength))
        x += size.width / WAVE_STEPS
    }
    lineTo(size.width + reach, size.height * 2)
    close()
}

/** 1 at the tap, 0 at rest: a swing that changes side three times and dies away. */
private fun rock(slosh: Float): Float = slosh * sin((1f - slosh) * ROCK_SWINGS * PI_F)
