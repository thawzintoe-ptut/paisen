package com.ptut.expense.ledger

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.zIndex
import com.ptut.expense.design.CardPart
import com.ptut.expense.design.CrewArt
import com.ptut.expense.design.CrewKind
import com.ptut.expense.design.CrewMood
import com.ptut.expense.design.LocalReduceMotion
import com.ptut.expense.design.PtutIcon
import com.ptut.expense.design.Sizes
import com.ptut.expense.design.SkySizes
import com.ptut.expense.design.Spacing
import com.ptut.expense.design.orStill
import com.ptut.expense.design.ptut
import com.ptut.expense.design.ptutCrewOn
import com.ptut.expense.design.ptutMotion
import com.ptut.expense.design.raised
import com.ptut.expense.design.skyGround
import com.ptut.expense.design.skyStrip
import com.ptut.expense.design.tappable
import com.ptut.expense.domain.LedgerFilter
import com.ptut.expense.locale.LocalCopy
import com.ptut.expense.ui.categoryAndProvenance
import com.ptut.expense.ui.sky.SkyBottomSheet
import com.ptut.expense.ui.sky.SkyCardPiece
import com.ptut.expense.ui.sky.SkyChip
import com.ptut.expense.ui.sky.SkyEmptyState
import com.ptut.expense.ui.sky.SkyHairline
import com.ptut.expense.ui.sky.SkyLoadingRows
import com.ptut.expense.ui.sky.SkySearchField
import com.ptut.expense.ui.sky.SkySwipeToDelete
import com.ptut.expense.ui.sky.SkyTab
import com.ptut.expense.ui.sky.SkyTextAction
import com.ptut.expense.ui.sky.SkyTopBar
import com.ptut.expense.ui.sky.SkyTransactionRow
import com.ptut.expense.ui.sky.skyArrive
import com.ptut.expense.ui.sky.skyItem
import kotlinx.coroutines.launch

/**
 * FR-21 in Sky (p15): the whole table, grouped by Bangkok day, newest first, under a search pill
 * and the sliders button. It is pushed from Home or Reports, so it draws a back arrow (#217).
 * Opened from Reports, it holds that bar's days or that category's rows and says which (#220).
 *
 * Kept beyond the artboard (#146): the five filters, now on a sheet behind the sliders (K6), the row's
 * category and filer, "Groceries · auto" (K7), the income sign and colour, the filtered empty
 * states with Clear filters (K9), and the month in older day headers.
 *
 * Past one month (#70), a row of months jumps to a month's first day, over a line that counts the rows
 * and months above. Both stay pinned while the days pass under them.
 */
@Composable
fun LedgerView(
    uiState: LedgerUiState,
    onSearch: (String) -> Unit,
    onFilter: (LedgerFilter) -> Unit,
    onOpenTransaction: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    /** A row swiped past the line; true once it is gone. Null draws rows that do not swipe. */
    onDeleteRow: (suspend (id: String, name: String) -> Boolean)? = null,
    /** What the search box holds at first. */
    opensWith: String = "",
) {
    // The field keeps its own text: the state's query comes back after a debounce on another thread,
    // and reading it back would drop letters typed meanwhile and break Thai or Burmese composition.
    var typed by rememberSaveable { mutableStateOf(opensWith) }
    val search: (String) -> Unit = {
        typed = it
        onSearch(it)
    }
    // The state holder starts empty, also after the process is gone and the text comes back.
    LaunchedEffect(Unit) { if (typed.isNotEmpty()) onSearch(typed) }
    val listState = rememberLazyListState()
    Box(modifier = modifier.fillMaxSize().skyGround()) {
        // Below the bar and the search field, where the first day's rows will land.
        SkyLoadingRows(loading = uiState == LedgerUiState.Loading, modifier = Modifier.padding(top = SkySizes.topBar + SkySizes.search + Spacing.sm))
        Box(Modifier.fillMaxSize().skyArrive(ready = uiState != LedgerUiState.Loading)) {
            when (uiState) {
                LedgerUiState.Loading -> Unit
                is LedgerUiState.Success -> LoadedLedger(uiState, listState, typed, search, onFilter, onOpenTransaction, onBack, onDeleteRow)
            }
        }
    }
}

@Composable
private fun LoadedLedger(
    state: LedgerUiState.Success,
    listState: LazyListState,
    typed: String,
    onSearch: (String) -> Unit,
    onFilter: (LedgerFilter) -> Unit,
    onOpenTransaction: (String) -> Unit,
    onBack: () -> Unit,
    onDeleteRow: (suspend (id: String, name: String) -> Boolean)?,
) {
    var filtering by rememberSaveable { mutableStateOf(false) }
    val text = LocalCopy.current.history
    val scroller = rememberCoroutineScope()
    var pinnedHeight by remember { mutableIntStateOf(0) }
    // Filled as the list emits its day headers, so a month jump finds its day by key.
    val dayIndex = remember { mutableMapOf<String, Int>() }
    val current by remember(state) {
        derivedStateOf {
            val under = listState.layoutInfo.visibleItemsInfo
                .firstOrNull { it.key != BEHIND_KEY && it.offset + it.size > pinnedHeight }
            state.monthOf(under?.key)
        }
    }
    // A short last month cannot reach the top, so the month tapped stays chosen until the list is dragged.
    var jumpedTo by remember { mutableStateOf<String?>(null) }
    val dragged by listState.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(dragged) { if (dragged) jumpedTo = null }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
            val list = CountedItems(this)
            list.item {
                // Sky draws no top-bar action here: the sliders beside search open the filters, and
                // Categories is reached from Settings (#128).
                SkyTopBar(title = state.scope?.title ?: text.title, onBack = onBack)
            }
            state.scope?.let { scope ->
                list.item {
                    Text(
                        text = scope.days,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.md).padding(bottom = Spacing.xs),
                    )
                }
            }
            list.item {
                Row(
                    // Over the month strip, whose ground would cut the filter button's shadow short.
                    modifier = Modifier.zIndex(1f).padding(horizontal = Spacing.sm).padding(bottom = Spacing.xs),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SkySearchField(
                        query = typed,
                        onSearch = onSearch,
                        placeholder = text.search,
                        modifier = Modifier.weight(1f),
                        color = MaterialTheme.ptut.raised,
                    )
                    FiltersButton(filter = state.filter, searching = state.query.isNotBlank(), onClick = { filtering = true })
                }
            }

            if (state.hasMonthIndex) {
                list.stickyHeader(key = BEHIND_KEY) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .onSizeChanged { pinnedHeight = it.height }
                            .skyStrip { listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == BEHIND_KEY }?.offset ?: 0 },
                    ) {
                        MonthChips(
                            months = state.months,
                            chosen = state.months.firstOrNull { it.dayKey == jumpedTo } ?: current,
                            onJump = { month ->
                                jumpedTo = month.dayKey
                                // Pulled down by the pinned strip, so the month's first day header shows below it.
                                dayIndex[month.dayKey]?.let { index -> scroller.launch { listState.scrollToItem(index, -pinnedHeight) } }
                            },
                        )
                        Text(
                            text = current?.behind.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.xxs),
                        )
                    }
                }
            }

            if (state.isEmpty) {
                list.item {
                    SkyEmptyState(
                        headline = if (state.ledgerIsEmpty) text.emptyHeadline else text.noMatchHeadline,
                        body = if (state.ledgerIsEmpty) text.emptyBody else text.noMatchBody,
                        status = if (state.ledgerIsEmpty) text.emptyStatus else text.hiddenByFilter(state.hiddenByFilter),
                        statusIcon = if (state.ledgerIsEmpty) PtutIcon.Sync.image else PtutIcon.FilterAltOff.image,
                        illustration = if (ptutCrewOn && !state.ledgerIsEmpty) ({ CrewArt(CrewKind.Money, CrewMood.Surprise) }) else null,
                        // Only where there is something to clear: on an empty ledger it would do nothing.
                        cta = text.clearFilters.takeUnless { state.ledgerIsEmpty },
                        onCta = {
                            onSearch("")
                            onFilter(LedgerFilter.All)
                        }.takeUnless { state.ledgerIsEmpty },
                        modifier = Modifier.padding(horizontal = Spacing.md).padding(top = Spacing.sm),
                    )
                }
            }

            dayIndex.clear()
            state.days.forEach { day ->
                dayIndex[day.key] = list.size
                list.item(key = day.key) { SkyCardPiece(CardPart.Top, skyItem().padding(top = Spacing.s12)) { DayHeader(day) } }
                list.items(day.rows, key = { it.id }) { row ->
                    SkyCardPiece(if (row == day.rows.last()) CardPart.Foot else CardPart.Middle, skyItem()) {
                        SkySwipeToDelete(
                            onDelete = { onDeleteRow?.invoke(row.id, row.merchant) ?: false },
                            enabled = onDeleteRow != null,
                        ) {
                            SkyTransactionRow(
                                merchant = row.merchant,
                                meta = row.parts.categoryAndProvenance(),
                                amount = row.amount,
                                icon = row.icon,
                                direction = row.direction,
                                time = row.parts.time,
                                categoryColor = row.color,
                                onClick = { onOpenTransaction(row.id) },
                                sharedId = "ledger:${row.id}",
                            )
                        }
                    }
                }
            }
            list.item { Box(Modifier.height(SkySizes.pillClearance)) }
        }
    }

    if (filtering) {
        FilterSheet(chosen = state.filter, onFilter = {
            onFilter(it)
            filtering = false
        }, onDismiss = { filtering = false })
    }
}

/** The sliders button (p15), with a dot while a search or a filter other than All narrows the list (11), so a short list explains itself. */
@Composable
private fun FiltersButton(filter: LedgerFilter, searching: Boolean, onClick: () -> Unit) {
    val text = LocalCopy.current.history
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(SkySizes.search)
            .semantics {
                contentDescription = text.filters
                stateDescription = filter.label
            }
            .tappable(CircleShape, Role.Button, ground = Modifier.raised(), onClick = onClick),
    ) {
        Icon(PtutIcon.RuleSettings.image, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(SkySizes.searchGlyph))
        if (filter != LedgerFilter.All || searching) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(Spacing.s10)
                    .size(Spacing.xs)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
            )
        }
    }
}

/**
 * FR-21's filters (#146, K6), behind the sliders button on a sheet. Three chips first; "More
 * filters" reveals the rest, and opens already revealed while one of them is on.
 */
@Composable
private fun FilterSheet(chosen: LedgerFilter, onFilter: (LedgerFilter) -> Unit, onDismiss: () -> Unit) {
    val text = LocalCopy.current.history
    var more by rememberSaveable { mutableStateOf(chosen.opensMoreFilters()) }
    SkyBottomSheet(onDismissRequest = onDismiss) { sheet ->
        Text(
            text = text.show,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(top = Spacing.md, bottom = Spacing.s12),
        )
        val pick: (LedgerFilter) -> Unit = { filter -> sheet.close { onFilter(filter) } }
        FilterChips(PrimaryLedgerFilters, chosen, pick)
        val motion = MaterialTheme.ptutMotion
        val open = motion.arrive.orStill()
        val leave = motion.tabOut.orStill()
        // One slot for both, so the sheet grows straight to its new height.
        AnimatedContent(
            targetState = more,
            transitionSpec = {
                fadeIn(tween(open, easing = motion.standard)) togetherWith fadeOut(tween(leave, easing = motion.exit)) using
                    SizeTransform { _, _ -> tween(open, easing = motion.standard) }
            },
            label = "more filters",
        ) { unfolded ->
            if (unfolded) {
                FilterChips(MoreLedgerFilters, chosen, pick, modifier = Modifier.padding(top = Spacing.xs))
            } else {
                SkyTextAction(label = text.moreFilters, onClick = { more = true }, enabled = true)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilterChips(filters: List<LedgerFilter>, chosen: LedgerFilter, onFilter: (LedgerFilter) -> Unit, modifier: Modifier = Modifier) {
    FlowRow(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        filters.forEach { filter ->
            SkyChip(label = filter.label, selected = filter == chosen, onClick = { onFilter(filter) })
        }
    }
}

/** #70: one chip a month, newest first. Each is its own 48dp button, so TalkBack and VoiceOver reach it by name. */
@Composable
private fun MonthChips(months: List<LedgerMonthUiModel>, chosen: LedgerMonthUiModel?, onJump: (LedgerMonthUiModel) -> Unit) {
    val row = rememberLazyListState()
    val still = LocalReduceMotion.current
    val index = months.indexOfFirst { it.dayKey == chosen?.dayKey }
    // Scrolling the days far back must not leave the chosen month outside the row.
    LaunchedEffect(index) {
        if (index >= 0) if (still) row.scrollToItem(index) else row.animateScrollToItem(index)
    }
    LazyRow(
        state = row,
        contentPadding = PaddingValues(horizontal = Spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        modifier = Modifier.fillMaxWidth().selectableGroup(),
    ) {
        itemsIndexed(months, key = { _, month -> month.dayKey }) { position, month ->
            val selected = position == index
            SkyTab(
                label = listOfNotNull(month.label, month.year).joinToString(" "),
                selected = selected,
                onClick = { onJump(month) },
                spoken = month.spoken,
                // #98: a sealed month carries a small tick; its rows stay editable.
                end = {
                    if (month.sealed) {
                        val tint = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary
                        Icon(PtutIcon.Check.image, contentDescription = null, tint = tint, modifier = Modifier.size(Sizes.statusGlyph))
                    }
                },
            )
        }
    }
}

private const val BEHIND_KEY = "behind"

/** Emits into the list and counts what it emitted, so an item's index is known where it is added. */
private class CountedItems(private val scope: LazyListScope) {
    var size = 0
        private set

    fun item(key: Any? = null, content: @Composable LazyItemScope.() -> Unit) {
        scope.item(key = key, content = content)
        size++
    }

    fun stickyHeader(key: Any, content: @Composable LazyItemScope.() -> Unit) {
        scope.stickyHeader(key = key) { content() }
        size++
    }

    fun <T : Any> items(items: List<T>, key: (T) -> Any, content: @Composable LazyItemScope.(T) -> Unit) {
        scope.items(items, key = key, itemContent = content)
        size += items.size
    }
}

@Composable
private fun DayHeader(day: LedgerDayUiModel) {
    Column(modifier = Modifier.padding(top = Spacing.sm)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = Spacing.xs),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            verticalAlignment = Alignment.Bottom,
        ) {
            Text(day.date, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
            Text(day.total, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, softWrap = false)
        }
        SkyHairline()
    }
}
