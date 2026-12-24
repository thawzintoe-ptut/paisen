package com.ptut.expense.reports

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.ptut.expense.design.PtutIcon
import com.ptut.expense.design.PtutRadii
import com.ptut.expense.design.SkySizes
import com.ptut.expense.design.Spacing
import com.ptut.expense.design.categoryTint
import com.ptut.expense.design.orStill
import com.ptut.expense.design.ptut
import com.ptut.expense.design.ptutIcon
import com.ptut.expense.design.ptutMotion
import com.ptut.expense.design.ptutReduceMotion
import com.ptut.expense.design.ptutType
import com.ptut.expense.design.skyGround
import com.ptut.expense.design.tappable
import com.ptut.expense.domain.ReportPeriod
import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.Separators
import com.ptut.expense.domain.TrendDirection
import com.ptut.expense.domain.formatCompact
import com.ptut.expense.domain.formatNetCompact
import com.ptut.expense.domain.formatParts
import com.ptut.expense.domain.inCalendarDigits
import com.ptut.expense.domain.spoken
import com.ptut.expense.locale.LocalCopy
import com.ptut.expense.locale.ReportsCopy
import com.ptut.expense.ui.play.PlayMeter
import com.ptut.expense.ui.sky.AmountSize
import com.ptut.expense.ui.sky.SkyAmount
import com.ptut.expense.ui.sky.SkyLoadingRows
import com.ptut.expense.ui.sky.SkyName
import com.ptut.expense.ui.sky.SkyNumberHead
import com.ptut.expense.ui.sky.SkyPageSheet
import com.ptut.expense.ui.sky.SkyPill
import com.ptut.expense.ui.sky.SkyPlaceholderBlock
import com.ptut.expense.ui.sky.SkyRollingAmount
import com.ptut.expense.ui.sky.SkySectionHeader
import com.ptut.expense.ui.sky.SkyTab
import com.ptut.expense.ui.sky.SkyTile
import com.ptut.expense.ui.sky.SkyTileGrid
import com.ptut.expense.ui.sky.drawStripes
import com.ptut.expense.ui.sky.skyArrive

/**
 * Reports (ZIXO look, Dec 2026): the total on the sky, the chart under it, the period
 * picker, then the period in small cards and its categories ranked in one card.
 *
 * It keeps Income and Net, the movement against the period before, and each category's own
 * movement (#146). The empty period keeps its trigger, no rows at all (#147, R8), so an
 * income-only week still shows its cards. #220: the selected bar and each category row open those
 * purchases in History.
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
    val scroll = rememberScrollState()
    Box(modifier = modifier.fillMaxSize().skyGround()) {
        // The total and the chart's place, then the category rows under them.
        SkyLoadingRows(
            loading = uiState == ReportsUiState.Loading,
            rows = REPORT_LOADING_ROWS,
            modifier = Modifier.padding(top = SkySizes.topBar + Spacing.md),
            top = { SkyPlaceholderBlock(Modifier.fillMaxWidth().height(SkySizes.chart).padding(bottom = Spacing.md)) },
        )
        Box(Modifier.fillMaxSize().skyArrive(ready = uiState != ReportsUiState.Loading)) {
            when (uiState) {
                ReportsUiState.Loading -> Unit
                is ReportsUiState.Success -> LoadedReports(uiState, scroll, onChoosePeriod, onSelectBar, onOpenHistory)
            }
        }
    }
}

@Composable
private fun LoadedReports(
    state: ReportsUiState.Success,
    scroll: ScrollState,
    onChoosePeriod: (ReportPeriod) -> Unit,
    onSelectBar: (Int) -> Unit,
    onOpenHistory: (from: String, to: String, categoryId: String?) -> Unit,
) {
    // A first tap selects a bar, as p14 draws; a tap on the selected one opens its days.
    val tapBar: (Int) -> Unit = { index ->
        val bar = state.bars[index]
        if (bar.isSelected && bar.opensHistory) onOpenHistory(bar.from, bar.to, null) else onSelectBar(index)
    }
    val side = Modifier.padding(horizontal = Spacing.sm)
    Column(Modifier.fillMaxSize().verticalScroll(scroll), verticalArrangement = Arrangement.spacedBy(Spacing.s12)) {
        Text(
            text = LocalCopy.current.reports.title,
            style = MaterialTheme.ptutType.sectionTitle,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            modifier = side.fillMaxWidth().padding(vertical = Spacing.s10).semantics { heading() },
        )
        PeriodTotal(state, side)
        SpendChart(state = state, onTapBar = tapBar, onScrubBar = onSelectBar, modifier = side)
        PeriodTabs(period = state.period, onChoosePeriod = onChoosePeriod, modifier = side)
        Column(verticalArrangement = Arrangement.spacedBy(SkySizes.cardGap)) {
            PeriodTiles(state, side)
            SkyPageSheet {
                if (state.hasTransactions) {
                    TopCategories(state.categories, onOpen = { onOpenHistory(state.from, state.to, it) })
                } else {
                    NothingToChart(state.period)
                }
            }
        }
        Spacer(Modifier.height(SkySizes.pillClearance))
    }
}

/** The period's total with its change under it, whose digits roll when the period changes. Read aloud as one sentence. */
@Composable
private fun PeriodTotal(state: ReportsUiState.Success, modifier: Modifier = Modifier) {
    val parts = state.total.formatParts()
    val delta = state.delta
    val spoken = listOfNotNull("${state.caption}, ${state.total.spoken()}", delta?.text).joinToString(". ")
    Column(
        modifier = modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = spoken },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        SkyNumberHead(state.caption)
        SkyRollingAmount(
            symbol = parts.symbol,
            whole = parts.whole,
            fraction = parts.fraction,
            color = MaterialTheme.colorScheme.onSurface,
            rollIn = false,
            size = AmountSize.Page,
        )
        delta?.badge?.let { SkyPill(delta.label, change = it, good = delta.direction == TrendDirection.Down) }
    }
}

/** W / M / 3M / 6M / Y: five chips in the middle of the page. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PeriodTabs(
    period: ReportPeriod,
    onChoosePeriod: (ReportPeriod) -> Unit,
    modifier: Modifier = Modifier,
) {
    val text = LocalCopy.current.reports
    FlowRow(modifier = modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(Spacing.s6, Alignment.CenterHorizontally)) {
        ReportPeriod.entries.forEach { option ->
            SkyTab(label = option.short(text), spoken = option.spoken(text), selected = option == period, onClick = { onChoosePeriod(option) })
        }
    }
}

/** The biggest category beside the change on the period before, Income beside Net, and what was put aside. */
@Composable
private fun PeriodTiles(state: ReportsUiState.Success, modifier: Modifier = Modifier) {
    val copy = LocalCopy.current
    val income = state.income.formatCompact()
    val net = state.net.formatNetCompact()
    val aside = state.putAside.formatCompact()
    val tiles = buildList<@Composable (Modifier) -> Unit> {
        state.categories.firstOrNull()?.let { top -> add { TopCategoryTile(top, it) } }
        state.delta?.let { delta ->
            add { SkyTile(title = delta.label, figure = delta.figure, note = delta.note, spoken = delta.text, modifier = it) }
        }
        // Income and Net, which no other screen shows (#146, K1).
        add { FieldTile(copy.common.income, income, it) }
        add { FieldTile(copy.reports.net, net, it) }
        if (state.putAside > Satang.Zero) add { FieldTile(copy.reports.putAside, aside, it) }
    }
    SkyTileGrid(figures = listOfNotNull(state.delta?.figure, income, net, aside), tiles = tiles, modifier = modifier)
}

@Composable
private fun TopCategoryTile(row: CategoryRowUiModel, modifier: Modifier) = SkyTile(
    title = row.name,
    figure = row.share.inCalendarDigits(),
    unit = "%",
    note = row.amount,
    spoken = "${row.name}, ${row.share.inCalendarDigits()}%, ${row.amount}",
    extra = { PlayMeter(fraction = row.fraction, label = row.name, modifier = Modifier.width(SkySizes.miniMeter)) },
    modifier = modifier,
)

@Composable
private fun FieldTile(label: String, value: String, modifier: Modifier) =
    SkyTile(title = label, figure = value, spoken = "$label, $value", modifier = modifier)

private const val REPORT_LOADING_ROWS = 4

/** One bar's share of the wave: it waits [delay], then grows over [grow] on [easing]. */
private fun barGrown(wave: Float, total: Int, delay: Int, grow: Int, easing: Easing): Float {
    if (grow == 0) return 1f
    val local = ((wave * total - delay) / grow).coerceIn(0f, 1f)
    return easing.transform(local)
}

/**
 * The bars over their days, and the selected one's amount above it. Tapping anywhere in a bar's
 * column selects it: the month's 31 columns are too narrow to be targets of their own, so the chart
 * is the one target. A drag across it selects each bar it passes and never opens History.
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

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.s6)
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
        verticalArrangement = Arrangement.spacedBy(Spacing.s6),
    ) {
        if (state.hasTransactions) BarValue(bars, Modifier.fillMaxWidth())
        BarColumns(bars.size) {
            key(state.period) {
                bars.forEachIndexed { index, bar ->
                    ChartBar(
                        bar = bar,
                        grown = { barGrown(grown.value, wave, step * index, grow, motion.emphasized) },
                        onTap = { onTapBar(index) },
                    )
                }
            }
        }
    }
}

/** [count] equal columns. A Row's are up to a pixel apart, so some bars would hold a stripe more than others. */
@Composable
private fun BarColumns(count: Int, content: @Composable () -> Unit) = Layout(content, Modifier.fillMaxWidth()) { measurables, constraints ->
    val columns = measurables.map { it.measure(Constraints.fixedWidth(constraints.maxWidth / count)) }
    layout(constraints.maxWidth, columns.maxOfOrNull { it.height } ?: 0) {
        columns.forEachIndexed { index, column -> column.place(constraints.maxWidth * index / count, 0) }
    }
}

/** The selected bar's own amount, over it and above the tallest bar. The bars say it aloud already. */
@Composable
private fun BarValue(bars: List<BarUiModel>, modifier: Modifier = Modifier) {
    val selected = bars.indexOfFirst { it.isSelected }
    if (selected < 0) return
    Layout(
        content = {
            Text(
                text = bars[selected].value,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier.clearAndSetSemantics { text = AnnotatedString(bars[selected].value) },
            )
        },
        modifier = modifier,
    ) { (text), constraints ->
        val value = text.measure(constraints.copy(minWidth = 0, minHeight = 0))
        layout(constraints.maxWidth, value.height) {
            value.place(valueStart(selected = selected, bars = bars.size, width = constraints.maxWidth, value = value.width), 0)
        }
    }
}

/** Where the amount starts: centred over its bar, and held inside the chart. */
internal fun valueStart(selected: Int, bars: Int, width: Int, value: Int): Int =
    (width * (2 * selected + 1) / (2 * bars) - value / 2).coerceIn(0, maxOf(0, width - value))

/** The bar whose column holds [x]; past either end it is the end bar. */
private fun barAt(x: Float, width: Int, bars: Int): Int = (x / width * bars).toInt().coerceIn(0, bars - 1)

private const val NO_BAR = -1

@Composable
private fun ChartBar(bar: BarUiModel, grown: () -> Float, onTap: () -> Unit, modifier: Modifier = Modifier) {
    val ink = if (bar.isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.ptut.chartRest
    // New figures for the same period slide the bar to its new height instead of jumping.
    val fraction by animateFloatAsState(bar.fraction, if (ptutReduceMotion) snap() else spring(stiffness = Spring.StiffnessMediumLow), label = "bar")
    val opens = LocalCopy.current.reports.showInHistory.takeIf { bar.isSelected && bar.opensHistory }
    Column(
        modifier = modifier
            .clearAndSetSemantics {
                contentDescription = "${bar.name}, ${bar.amount}"
                selected = bar.isSelected
                onClick(label = opens) {
                    onTap()
                    true
                }
            },
        verticalArrangement = Arrangement.spacedBy(Spacing.s6),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.fillMaxWidth().height(SkySizes.reportChart).padding(horizontal = Spacing.s2 / 2), contentAlignment = Alignment.BottomCenter) {
            Spacer(
                Modifier
                    .widthIn(max = SkySizes.chartBar)
                    .fillMaxWidth()
                    // A stub floor in dp: an empty bucket is drawn short, never as a gap (p15).
                    .height(maxOf(SkySizes.chartStub, SkySizes.reportChart * fraction))
                    .graphicsLayer {
                        scaleY = grown()
                        transformOrigin = TransformOrigin(0.5f, 1f)
                    }
                    .drawBehind { drawStripes(SkySizes.stripe, SkySizes.stripeGap, ink) },
            )
        }
        // A month's column is narrower than its date, which then runs over the empty ones beside it.
        Text(
            text = bar.axis,
            style = MaterialTheme.ptutType.meta,
            fontWeight = if (bar.isSelected) FontWeight.Medium else null,
            color = if (bar.isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.wrapContentWidth(unbounded = true),
        )
    }
}

/** "Top categories": one row per category. No chevron (#147, S9), but a row opens its purchases in History (#220). */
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
        )
    }
    categories.forEach { row ->
        CategoryRow(row, onClick = { onOpen(row.id) })
        row.subCategories.forEach { sub -> SubCategoryRow(sub) }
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
        horizontalArrangement = Arrangement.spacedBy(Spacing.s12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(SkySizes.rowCircle).clip(CircleShape).background(tint.fill),
        ) {
            Icon(ptutIcon(row.icon), contentDescription = null, tint = tint.on, modifier = Modifier.size(SkySizes.rowGlyph))
        }
        Column(modifier = Modifier.weight(1f)) {
            SkyName(row.name)
            // Its own movement against last period (#146, K3), in ink like the delta (R13).
            Text(listOfNotNull(row.purchases, row.trend?.text).joinToString(Separators.DOT), style = type.meta, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Column(horizontalAlignment = Alignment.End) {
            SkyAmount(row.amount)
            row.target?.let { Text(it, style = type.meta, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            Text("${row.share.inCalendarDigits()}%", style = type.meta, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
            .padding(start = SkySizes.rowCircle + Spacing.s12, bottom = Spacing.xxs),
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

/** p15: the same card with a sentence instead of rows, and no button, because waiting is right. */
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
        modifier = Modifier.padding(top = Spacing.sm),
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
