package com.ptut.expense.reports

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ptut.expense.design.CrewKind
import com.ptut.expense.design.CrewMood
import com.ptut.expense.design.MoneyCrew
import com.ptut.expense.design.PtutIcon
import com.ptut.expense.design.PtutRadii
import com.ptut.expense.design.SkySizes
import com.ptut.expense.design.Spacing
import com.ptut.expense.design.categoryTint
import com.ptut.expense.design.inMillis
import com.ptut.expense.design.orStill
import com.ptut.expense.design.ptut
import com.ptut.expense.design.ptutCrewOn
import com.ptut.expense.design.ptutIcon
import com.ptut.expense.design.ptutMotion
import com.ptut.expense.design.ptutReduceMotion
import com.ptut.expense.design.ptutType
import com.ptut.expense.design.tappable
import com.ptut.expense.domain.ReportPeriod
import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.Separators
import com.ptut.expense.domain.TrendDirection
import com.ptut.expense.domain.format
import com.ptut.expense.domain.formatNet
import com.ptut.expense.locale.LocalCopy
import com.ptut.expense.locale.ReportsCopy
import com.ptut.expense.ui.sky.SkyLoadingRows
import com.ptut.expense.ui.sky.SkyPageSheet
import com.ptut.expense.ui.sky.SkyPlaceholderBlock
import com.ptut.expense.ui.sky.SkyRollingNumber
import com.ptut.expense.ui.sky.SkySectionHeader
import com.ptut.expense.ui.sky.skyArrive

/**
 * Reports in Sky, "Spending" (p14, p15): a sky field holding the period tabs, the total and the
 * chart, and a white sheet ranking the categories under it.
 *
 * It keeps what the artboard leaves out (#146): Income and Net, the
 * movement against the period before, and each category's own movement. The empty period keeps
 * today's trigger, no rows at all (#147, R8), so an income-only week still shows its tiles.
 *
 * #220: the selected bar and each category row open those purchases in History, and the dates
 * the total covers sit under it.
 */
@Composable
fun ReportsView(
    uiState: ReportsUiState,
    onChoosePeriod: (ReportPeriod) -> Unit,
    onSelectBar: (Int) -> Unit,
    /** History over ISO days [from] to [to], narrowed to [categoryId] when a row was tapped. */
    onOpenHistory: (from: String, to: String, categoryId: String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxSize().background(MaterialTheme.ptut.heroBg)) {
        // The chart's place, then the category rows under it.
        SkyLoadingRows(
            loading = uiState == ReportsUiState.Loading,
            rows = REPORT_LOADING_ROWS,
            modifier = Modifier.padding(top = SkySizes.topBar + Spacing.md),
            top = { SkyPlaceholderBlock(Modifier.fillMaxWidth().height(SkySizes.reportChart).padding(bottom = Spacing.md)) },
        )
        Box(Modifier.fillMaxSize().skyArrive(ready = uiState != ReportsUiState.Loading)) {
            when (uiState) {
                ReportsUiState.Loading -> Unit
                is ReportsUiState.Success -> LoadedReports(uiState, onChoosePeriod, onSelectBar, onOpenHistory)
            }
        }
    }
}

@Composable
private fun LoadedReports(
    state: ReportsUiState.Success,
    onChoosePeriod: (ReportPeriod) -> Unit,
    onSelectBar: (Int) -> Unit,
    onOpenHistory: (from: String, to: String, categoryId: String?) -> Unit,
) {
    // A first tap selects a bar, as p14 draws; a tap on the selected one opens its days.
    val tapBar: (Int) -> Unit = { index ->
        val bar = state.bars[index]
        if (bar.isSelected && bar.opensHistory) onOpenHistory(bar.from, bar.to, null) else onSelectBar(index)
    }
    // The sheet reaches the bottom of the screen however few categories it holds, as p14 draws it.
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val viewport = maxHeight
        val density = LocalDensity.current
        var fieldHeight by remember { mutableIntStateOf(0) }
        val text = LocalCopy.current.reports
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Column(Modifier.onSizeChanged { fieldHeight = it.height }) {
                // V2 board 14: the title centred, and the periods as one track across the screen under it.
                Box(Modifier.fillMaxWidth().heightIn(min = SkySizes.topBar).padding(horizontal = Spacing.sm), contentAlignment = Alignment.Center) {
                    Text(
                        text = text.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.ptut.heroOn,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.semantics { heading() },
                    )
                }
                PeriodTabs(period = state.period, onChoosePeriod = onChoosePeriod, modifier = Modifier.padding(horizontal = Spacing.sm))
                TrendGrid(
                    state = state,
                    onTapBar = tapBar,
                    onScrubBar = onSelectBar,
                    modifier = Modifier.padding(horizontal = Spacing.sm).padding(top = Spacing.md, bottom = Spacing.md),
                )
            }
            SkyPageSheet(
                modifier = Modifier.heightIn(min = with(density) { (viewport - fieldHeight.toDp()).coerceAtLeast(Spacing.none) }),
            ) {
                if (state.hasTransactions) {
                    TopCategories(state.categories, onOpen = { onOpenHistory(state.from, state.to, it) })
                } else {
                    NothingToChart(state.period)
                }
            }
        }
    }
}

/** W / M / 3M / 6M / Y (p14): a translucent track on the sky, the chosen period a white pill. */
@Composable
private fun PeriodTabs(
    period: ReportPeriod,
    onChoosePeriod: (ReportPeriod) -> Unit,
    modifier: Modifier = Modifier,
) {
    val text = LocalCopy.current.reports
    val chip = SkySizes.periodTrack - SkySizes.periodInset * 2
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .background(MaterialTheme.ptut.heroInner)
            .padding(SkySizes.periodInset)
            .selectableGroup(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ReportPeriod.entries.forEach { option ->
            val chosen = option == period
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = chip)
                    .clip(CircleShape)
                    .background(if (chosen) MaterialTheme.colorScheme.tertiaryContainer else Color.Transparent)
                    .semantics { contentDescription = option.spoken(text) }
                    .selectable(selected = chosen, role = Role.Tab, onClick = { onChoosePeriod(option) }),
            ) {
                Text(
                    text = option.short(text),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = Spacing.xs),
                    color = if (chosen) MaterialTheme.colorScheme.onSurface else MaterialTheme.ptut.heroOn,
                )
            }
        }
    }
}

/**
 * #129, V2 board 14: the period as a grid of tiles. A wide one holds the total and its chart; under it
 * the biggest category beside the change on the period before, then Income beside Net.
 */
@Composable
private fun TrendGrid(state: ReportsUiState.Success, onTapBar: (Int) -> Unit, onScrubBar: (Int) -> Unit, modifier: Modifier = Modifier) {
    val copy = LocalCopy.current
    val ink = MaterialTheme.ptut.heroOn
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Spacing.s10)) {
        // Not merged: each chart bar stays its own item, so a screen reader can still pick one.
        TrendTile(Modifier.fillMaxWidth(), merge = false) {
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text(state.caption, style = MaterialTheme.typography.labelLarge, color = ink)
                    ReportTotal(state.total.format(), Modifier.padding(top = Spacing.s6))
                }
                // Bank owns the period's total: proud of a smaller one, worried by a bigger one.
                if (ptutCrewOn) MoneyCrew(kind = CrewKind.Bank, mood = reportsMood(state.delta?.direction), width = SkySizes.crewTile)
            }
            SpendChart(state = state, onTapBar = onTapBar, onScrubBar = onScrubBar, modifier = Modifier.padding(top = Spacing.sm))
        }
        val top = state.categories.firstOrNull()
        if (top != null || state.delta != null) {
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(Spacing.s10)) {
                top?.let { TopCategoryTile(it, Modifier.weight(1f).fillMaxHeight()) }
                state.delta?.let { DeltaTile(it, Modifier.weight(1f).fillMaxHeight()) }
            }
        }
        // Income and Net, which no other Sky screen shows (#146, K1).
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.s10)) {
            FieldTile(copy.common.income, state.income.format(), Modifier.weight(1f))
            FieldTile(copy.reports.net, state.net.formatNet(), Modifier.weight(1f))
        }
        if (state.putAside > Satang.Zero) {
            FieldTile(copy.reports.putAside, state.putAside.format(), Modifier.fillMaxWidth())
        }
    }
}

/** The period's total, whose digits roll when the period changes. One too long for its tile is drawn smaller instead. */
@Composable
private fun ReportTotal(total: String, modifier: Modifier = Modifier) {
    val style = MaterialTheme.ptutType.report
    val ink = MaterialTheme.ptut.heroOn
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(modifier) {
        // The reels round each character up to a whole pixel, so they need that much more room.
        val rolls = remember(total, style, constraints.maxWidth, measurer) {
            measurer.measure(total, style, softWrap = false, maxLines = 1).size.width + total.length <= constraints.maxWidth
        }
        if (rolls) {
            SkyRollingNumber(total, style, ink, Modifier.semantics { contentDescription = total }, startFrom = total)
        } else {
            // A long total gets smaller; a cut one would read as another amount.
            Text(total, style = style, color = ink, maxLines = 1, autoSize = TextAutoSize.StepBased(minFontSize = SMALLEST_AMOUNT, maxFontSize = style.fontSize))
        }
    }
}

/** Bank's mood on Reports, from the change on the period before. */
private fun reportsMood(direction: TrendDirection?): CrewMood = when (direction) {
    TrendDirection.Down -> CrewMood.Cheer
    TrendDirection.Up -> CrewMood.Worry
    TrendDirection.Flat, null -> CrewMood.Idle
}

/** One tile of [TrendGrid]: the sky's lighter inner fill, read aloud as one item when [merge]. */
@Composable
private fun TrendTile(modifier: Modifier = Modifier, merge: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = modifier
            .clip(PtutRadii.r24)
            .background(MaterialTheme.ptut.heroInner)
            .then(if (merge) Modifier.semantics(mergeDescendants = true) {} else Modifier)
            .padding(Spacing.sm),
        content = content,
    )
}

/** V2 board 14: the period's biggest category, its amount and share under it, and a bar as long as the share. */
@Composable
private fun TopCategoryTile(row: CategoryRowUiModel, modifier: Modifier = Modifier) {
    val ink = MaterialTheme.ptut.heroOn
    TrendTile(modifier) {
        Text(LocalCopy.current.reports.topCategories, style = MaterialTheme.typography.labelLarge, color = ink)
        Text(row.name, style = MaterialTheme.typography.titleLarge, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = Spacing.s6))
        Text("${row.amount}${Separators.DOT}${row.share}%", style = MaterialTheme.typography.bodyMedium, color = ink, maxLines = 1, modifier = Modifier.padding(top = Spacing.s2))
        Box(Modifier.padding(top = Spacing.s12).fillMaxWidth().height(SkySizes.shareBar).clip(CircleShape).background(ink.copy(alpha = BAR_FILL))) {
            Box(Modifier.fillMaxWidth(row.fraction.coerceIn(0f, 1f)).fillMaxHeight().clip(CircleShape).background(MaterialTheme.colorScheme.primary))
        }
    }
}

/** The change on the period before: "vs last week" over "20% less" and a line that leans its way, read aloud as the whole sentence. */
@Composable
private fun DeltaTile(delta: DeltaUiModel, modifier: Modifier = Modifier) {
    val ink = MaterialTheme.ptut.heroOn
    TrendTile(modifier.clearAndSetSemantics { contentDescription = delta.text }) {
        Text(delta.label, style = MaterialTheme.typography.labelLarge, color = ink)
        Text(delta.value, style = MaterialTheme.typography.titleLarge, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = Spacing.s6))
        delta.gap?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = ink, maxLines = 1, modifier = Modifier.padding(top = Spacing.s2)) }
        // V2 board 14: a decoration that only repeats the direction the words already give.
        Canvas(Modifier.padding(top = Spacing.s12).fillMaxWidth().height(SkySizes.trendLine)) {
            val lean = when (delta.direction) {
                TrendDirection.Down -> 1f
                TrendDirection.Up -> -1f
                TrendDirection.Flat -> 0f
            }
            val from = Offset(0f, size.height * (0.5f - TREND_LEAN * lean))
            val to = Offset(size.width, size.height * (0.5f + TREND_LEAN * lean))
            val line = Path().apply {
                moveTo(from.x, from.y)
                cubicTo(size.width * 0.35f, from.y, size.width * 0.65f, to.y, to.x - TREND_DOT.dp.toPx(), to.y)
            }
            drawPath(line, ink, style = Stroke(width = SkySizes.chartEdge.toPx(), cap = StrokeCap.Round))
            drawCircle(ink, TREND_DOT.dp.toPx(), Offset(to.x - TREND_DOT.dp.toPx(), to.y))
        }
    }
}

/** How far the trend line leans from the middle of its strip, and its end dot's radius in dp. */
private const val TREND_LEAN = 0.3f
private const val TREND_DOT = 3

@Composable
private fun FieldTile(label: String, value: String, modifier: Modifier = Modifier) {
    TrendTile(modifier) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.ptut.heroOn)
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.ptut.heroOn,
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(minFontSize = SMALLEST_AMOUNT, maxFontSize = MaterialTheme.typography.titleLarge.fontSize),
            modifier = Modifier.padding(top = Spacing.s6),
        )
    }
}

/** A chart bar on its tile, as a share of the card's ink (V2 board 14: 22%). */
private const val BAR_FILL = 0.22f
private const val REPORT_LOADING_ROWS = 4

/** One bar's share of the wave: it waits [delay], then grows over [grow] on [easing]. */
private fun barGrown(wave: Float, total: Int, delay: Int, grow: Int, easing: Easing): Float {
    if (grow == 0) return 1f
    val local = ((wave * total - delay) / grow).coerceIn(0f, 1f)
    return easing.transform(local)
}

/**
 * The bars, the dashed average and the axis (p14). The selected bar wears an ink edge and a
 * hatch, and its own figure sits over it. Tapping anywhere in a bar's column selects it: the
 * month's 31 columns are too narrow to be targets of their own, so the chart is the one target.
 * A drag across it selects each bar it passes and never opens History.
 */
@Composable
private fun SpendChart(
    state: ReportsUiState.Success,
    onTapBar: (Int) -> Unit,
    onScrubBar: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val bars = state.bars
    if (bars.isEmpty()) return
    val gap = when {
        bars.size <= 7 -> Spacing.xs
        bars.size <= 13 -> Spacing.xxs
        else -> Spacing.s2
    }
    val motion = MaterialTheme.ptutMotion
    val grow = motion.chart.orStill()
    // A month's 31 bars would take 1.2s at the full stagger, so the wave is held to half a bar's grow.
    val step = minOf(motion.chartStagger.orStill(), grow / 2 / maxOf(bars.size - 1, 1))
    val wave = grow + step * (bars.size - 1)
    // The tap gesture outlives a recomposition, and the tap now depends on which bar is selected.
    val tap by rememberUpdatedState(onTapBar)
    val scrub by rememberUpdatedState(onScrubBar)
    // Grows off the axis once per period, left to right, never on scroll (page 03).
    val grown = remember(state.period) { Animatable(0f) }
    LaunchedEffect(state.period) { grown.animateTo(1f, tween(wave, easing = LinearEasing)) }

    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(SkySizes.reportChart)
                .pointerInput(bars.size) {
                    detectTapGestures { at -> tap(barAt(at.x, size.width, bars.size)) }
                }
                .pointerInput(bars.size) {
                    var under = NO_BAR
                    fun select(x: Float) {
                        val bar = barAt(x, size.width, bars.size)
                        if (bar != under) scrub(bar)
                        under = bar
                    }
                    detectHorizontalDragGestures(onDragStart = {
                        under = NO_BAR
                        select(it.x)
                    }) { change, _ -> select(change.position.x) }
                },
        ) {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(gap),
                verticalAlignment = Alignment.Bottom,
            ) {
                key(state.period) {
                    bars.forEachIndexed { index, bar ->
                        ChartBar(
                            bar = bar,
                            grown = { barGrown(grown.value, wave, step * index, grow, motion.emphasized) },
                            onTap = { onTapBar(index) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
        // V2 board 14: one line under the chart, its first bar, the average and its last bar.
        Row(Modifier.fillMaxWidth().padding(top = Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
            val ink = MaterialTheme.ptut.heroOn
            Text(bars.first().edgeLabel, style = MaterialTheme.typography.labelMedium, color = ink)
            Text(
                text = state.average?.text.orEmpty(),
                style = MaterialTheme.typography.labelMedium,
                color = ink,
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            Text(bars.last().edgeLabel, style = MaterialTheme.typography.labelMedium, color = ink)
        }
    }
}

/** The bar whose column holds [x]; past either end it is the end bar. */
private fun barAt(x: Float, width: Int, bars: Int): Int = (x / width * bars).toInt().coerceIn(0, bars - 1)

private const val NO_BAR = -1

/** What the axis line shows for the chart's first or last bar: its own label, or its name where that is blank. */
private val BarUiModel.edgeLabel: String get() = axis.ifBlank { name }

@Composable
private fun ChartBar(bar: BarUiModel, grown: () -> Float, onTap: () -> Unit, modifier: Modifier = Modifier) {
    val ink = MaterialTheme.ptut.heroOn
    val motion = MaterialTheme.ptutMotion
    val still = ptutReduceMotion
    // New figures for the same period slide the bar to its new height instead of jumping.
    val fraction by animateFloatAsState(bar.fraction, if (still) snap() else spring(stiffness = Spring.StiffnessMediumLow), label = "bar")
    val opens = LocalCopy.current.reports.showInHistory.takeIf { bar.isSelected && bar.opensHistory }
    // #129: the chart sits on a tile of heroInner now, so its bars take the board's ink at 22%.
    val fill = ink.copy(alpha = BAR_FILL)
    val shape = RoundedCornerShape(topStart = SkySizes.chartBarCorner, topEnd = SkySizes.chartBarCorner)
    Column(
        modifier = modifier
            .fillMaxHeight()
            .semantics {
                contentDescription = "${bar.name}, ${bar.amount}"
                selected = bar.isSelected
                onClick(label = opens) {
                    onTap()
                    true
                }
            },
        verticalArrangement = Arrangement.Bottom,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AnimatedVisibility(
            visible = bar.isSelected,
            enter = if (still) EnterTransition.None else fadeIn(tween(motion.chip.inMillis, easing = motion.emphasized)),
            exit = if (still) ExitTransition.None else fadeOut(tween(motion.chip.inMillis, easing = motion.exit)),
        ) {
            Text(bar.amount, style = MaterialTheme.typography.labelSmall, color = ink, maxLines = 1, softWrap = false)
        }
        Box(
            modifier = Modifier
                .padding(top = Spacing.xxs)
                .fillMaxWidth()
                // A stub floor in dp: an empty bucket is drawn short, never as a gap (p15).
                .height(maxOf(SkySizes.chartStub, (SkySizes.reportChart - SkySizes.chartHeadroom) * fraction))
                .graphicsLayer {
                    scaleY = grown()
                    transformOrigin = TransformOrigin(0.5f, 1f)
                }
                .clip(shape)
                .background(fill)
                .then(
                    if (bar.isSelected) {
                        Modifier
                            .drawBehind {
                                val step = SkySizes.chartHatch.toPx()
                                clipRect {
                                    var x = -size.height
                                    while (x < size.width) {
                                        drawLine(ink.copy(alpha = HATCH_ALPHA), Offset(x, size.height), Offset(x + size.height, 0f), strokeWidth = SkySizes.chartEdge.toPx())
                                        x += step
                                    }
                                }
                            }
                            .border(SkySizes.chartEdge, ink, shape)
                    } else {
                        Modifier
                    },
                ),
        )
    }
}

/**
 * "Top categories" (p14): the proportion bar, then one row per category. No chevron (#147, S9), but
 * a row opens its purchases in History (#220).
 */
@Composable
private fun TopCategories(categories: List<CategoryRowUiModel>, onOpen: (String) -> Unit) {
    val text = LocalCopy.current.reports
    SkySectionHeader(text.topCategories)
    if (categories.isEmpty()) {
        // Income only: the rows exist, and none of them is spending.
        Text(
            text = text.nothingSpent,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = Spacing.xs, bottom = SkySizes.pillClearance),
        )
        return
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = Spacing.xs, bottom = Spacing.s12),
        horizontalArrangement = Arrangement.spacedBy(SkySizes.shareGap),
    ) {
        categories.forEach { row ->
            Box(
                Modifier
                    .weight(row.fraction)
                    .height(SkySizes.shareBar)
                    .clip(CircleShape)
                    .background(categoryTint(row.color).fill),
            )
        }
    }
    Column(modifier = Modifier.padding(bottom = SkySizes.pillClearance)) {
        categories.forEach { row ->
            CategoryRow(row, onClick = { onOpen(row.id) })
            row.subCategories.forEach { sub -> SubCategoryRow(sub) }
        }
    }
}

@Composable
private fun CategoryRow(row: CategoryRowUiModel, onClick: () -> Unit) {
    val tint = categoryTint(row.color)
    val type = MaterialTheme.ptutType
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = SkySizes.transactionRow)
            .tappable(PtutRadii.r12, Role.Button, onClick = onClick)
            .padding(vertical = Spacing.xs),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(SkySizes.rowCircle).clip(CircleShape).background(tint.fill),
        ) {
            Icon(ptutIcon(row.icon), contentDescription = null, tint = tint.on, modifier = Modifier.size(SkySizes.rowGlyph))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(row.name, style = type.listHeadline, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            // Its own movement against last period (#146, K3), in ink like the delta (R13).
            row.trend?.let { trend ->
                Text("${trend.text} · ${row.share}%", style = type.meta, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } ?: Text("${row.share}%", style = type.meta, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(row.amount, style = type.listHeadline, color = MaterialTheme.colorScheme.onSurface)
            row.target?.let { Text(it, style = type.meta, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            Text(row.purchases, style = type.meta, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * One line of a parent's split, at lower weight under it (p34): the name lines up with the
 * parent's name, so the top-level answer stays the easiest thing on the sheet to read.
 */
@Composable
private fun SubCategoryRow(sub: SubCategorySpendUiModel) {
    val type = MaterialTheme.ptutType
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {}
            .padding(start = SkySizes.rowCircle + Spacing.sm, bottom = Spacing.xxs),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Text(
            sub.name,
            style = type.meta,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(sub.amount, style = type.meta, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** p15: the same sheet with a sentence instead of rows, and no button, because waiting is right. */
@Composable
private fun NothingToChart(period: ReportPeriod) {
    val text = LocalCopy.current.reports
    Text(
        text = text.nothingToChart,
        style = MaterialTheme.ptutType.sheetTitle,
        color = MaterialTheme.colorScheme.onSurface,
    )
    Text(
        text = text.emptyBody(period.bucketNoun(text)),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = Spacing.xs),
    )
    // FR-20: an empty screen says the importer is still at work.
    Row(
        modifier = Modifier.padding(top = Spacing.sm, bottom = SkySizes.pillClearance),
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(PtutIcon.Schedule.image, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(Spacing.sm))
        Text(text.buildsItself, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun ReportPeriod.short(text: ReportsCopy): String = when (this) {
    ReportPeriod.Week -> text.tabWeek
    ReportPeriod.Month -> text.tabMonth
    ReportPeriod.ThreeMonths -> text.tabThreeMonths
    ReportPeriod.SixMonths -> text.tabSixMonths
    ReportPeriod.Year -> text.tabYear
}

private fun ReportPeriod.spoken(text: ReportsCopy): String = when (this) {
    ReportPeriod.Week -> text.spokenWeek
    ReportPeriod.Month -> text.spokenMonth
    ReportPeriod.ThreeMonths -> text.threeMonths
    ReportPeriod.SixMonths -> text.sixMonths
    ReportPeriod.Year -> text.spokenYear
}

private fun ReportPeriod.bucketNoun(text: ReportsCopy): String = when (this) {
    ReportPeriod.Week, ReportPeriod.Month -> text.bucketDay
    ReportPeriod.ThreeMonths, ReportPeriod.SixMonths -> text.bucketWeek
    ReportPeriod.Year -> text.bucketMonth
}

private const val DASH = 8f
private const val HATCH_ALPHA = 0.35f

/** How small an amount may get to stay whole on one line. */
private val SMALLEST_AMOUNT = 12.sp
