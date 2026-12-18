package com.ptut.expense.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import com.ptut.expense.design.CrewKind
import com.ptut.expense.design.CrewMood
import com.ptut.expense.design.LocalReduceMotion
import com.ptut.expense.design.MoneyCrew
import com.ptut.expense.design.PtutIcon
import com.ptut.expense.design.PtutRadii
import com.ptut.expense.design.PulseDot
import com.ptut.expense.design.QuietDayArt
import com.ptut.expense.design.Sizes
import com.ptut.expense.design.SkySizes
import com.ptut.expense.design.Spacing
import com.ptut.expense.design.inMillis
import com.ptut.expense.design.ptut
import com.ptut.expense.design.ptutCrewOn
import com.ptut.expense.design.ptutIcon
import com.ptut.expense.design.ptutMotion
import com.ptut.expense.design.ptutReduceMotion
import com.ptut.expense.design.stampScaleAt
import com.ptut.expense.design.tappable
import com.ptut.expense.domain.ImportFix
import com.ptut.expense.domain.Separators
import com.ptut.expense.domain.formatParts
import com.ptut.expense.domain.spoken
import com.ptut.expense.domain.usage.UsageCard
import com.ptut.expense.locale.AppText
import com.ptut.expense.locale.LocalCopy
import com.ptut.expense.locale.noteCopy
import com.ptut.expense.ui.categoryAnd
import com.ptut.expense.ui.categoryAndProvenance
import com.ptut.expense.ui.play.PlayMeter
import com.ptut.expense.ui.play.PlayRunCard
import com.ptut.expense.ui.sky.SkyEmptyState
import com.ptut.expense.ui.sky.SkyHeroCard
import com.ptut.expense.ui.sky.SkyHeroLine
import com.ptut.expense.ui.sky.SkyHeroPill
import com.ptut.expense.ui.sky.SkyMoodCard
import com.ptut.expense.ui.sky.SkyPageSheet
import com.ptut.expense.ui.sky.SkyPlaceholderRow
import com.ptut.expense.ui.sky.SkyRollingAmount
import com.ptut.expense.ui.sky.SkySectionHeader
import com.ptut.expense.ui.sky.SkySwipeToDelete
import com.ptut.expense.ui.sky.SkyTextAction
import com.ptut.expense.ui.sky.SkyTransactionRow
import com.ptut.expense.ui.sky.SkyWarningBanner
import com.ptut.expense.ui.sky.SkyWeekBars
import com.ptut.expense.ui.sky.skyArrive
import com.ptut.expense.ui.sky.skyItem

/**
 * Home in Sky (p05, p06, p24), with one job: today. The status line, the amount with its usual-day
 * line, the category totals as one line into Reports, PaiSeN's line, one next step, then the rows.
 * Reports owns the week and the month.
 *
 * It keeps what #146 keeps and the artboards leave out: the freshness line with its pulse, the
 * quiet stale state and "No slips imported yet", Income and Net, Saved today, the span in the
 * amount's label and one spoken label for the amount.
 */
@Composable
fun HomeView(
    uiState: HomeUiState,
    onOpenReview: (slipId: String?) -> Unit,
    onOpenLedger: () -> Unit,
    onAddByHand: () -> Unit,
    onFixImport: (ImportFix) -> Unit,
    onOpenTransaction: (String) -> Unit,
    /** The category totals line opens Reports. */
    onOpenReports: () -> Unit = {},
    /** #128: the hero card's category line was the way into Reports, for its usage count. */
    onCategoryLine: () -> Unit = {},
    /** A mood card's day receipt, by its ISO date (#120). */
    onOpenReceipt: (String) -> Unit = {},
    /** The weekly card's slice of History (#20). */
    onOpenWeek: (WeeklyCardUiModel) -> Unit = {},
    /** #22: "Just hide this week" on the weekly note. */
    onHideNoteWeek: () -> Unit = {},
    /** #88: the stamp book, and today's face-down stamp by its id. */
    onOpenStamps: () -> Unit = {},
    onTurnStamp: (String) -> Unit = {},
    /** #87, #89, #86: today's question, the rows behind the coach line, and last week's guess. */
    onOpenQuestion: () -> Unit = {},
    onOpenCoach: (CoachLineUiModel) -> Unit = {},
    onOpenGuess: (String) -> Unit = {},
    /** #91 and the shelf's ways into the extras. */
    onOpenChallenge: () -> Unit = {},
    onOpenShelf: (ShelfItemUiModel) -> Unit = {},
    /** J01: Put money in, for the goal named; the jar opens on its sheet. */
    onPutIn: (goalId: String) -> Unit = {},
    /** M02: Not today on the jar's under-usual nudge. */
    onSkipJarDay: (goalId: String) -> Unit = {},
    /** #145: Got it on the first find's card. */
    onFirstFindSeen: () -> Unit = {},
    /** #143: Not now on the Thai slips card. */
    onThaiSlipsNotNow: () -> Unit = {},
    onCardShown: (UsageCard) -> Unit = {},
    onFirstFindCheck: () -> Unit = {},
    modifier: Modifier = Modifier,
    /** Just-in-time tips above the run card and the day's question; null when none is due. */
    runTip: (@Composable () -> Unit)? = null,
    questionTip: (@Composable () -> Unit)? = null,
    /** A row swiped past the line; true once it is gone. Null draws rows that do not swipe. */
    onDeleteRow: (suspend (id: String, name: String) -> Boolean)? = null,
) {
    Box(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        Box(Modifier.fillMaxSize().skyArrive(ready = uiState != HomeUiState.Loading)) {
            when (uiState) {
                HomeUiState.Loading -> Unit

                is HomeUiState.Success -> LoadedHome(
                    state = uiState,
                    onOpenReview = onOpenReview,
                    onOpenLedger = onOpenLedger,
                    onAddByHand = onAddByHand,
                    onFixImport = onFixImport,
                    onOpenTransaction = onOpenTransaction,
                    onOpenReports = onOpenReports,
                    onCategoryLine = onCategoryLine,
                    onOpenReceipt = onOpenReceipt,
                    onOpenWeek = onOpenWeek,
                    onHideNoteWeek = onHideNoteWeek,
                    onOpenStamps = onOpenStamps,
                    onTurnStamp = onTurnStamp,
                    onOpenQuestion = onOpenQuestion,
                    onOpenCoach = onOpenCoach,
                    onOpenGuess = onOpenGuess,
                    onOpenChallenge = onOpenChallenge,
                    onOpenShelf = onOpenShelf,
                    onPutIn = onPutIn,
                    onSkipJarDay = onSkipJarDay,
                    onFirstFindSeen = onFirstFindSeen,
                    onThaiSlipsNotNow = onThaiSlipsNotNow,
                    onCardShown = onCardShown,
                    onFirstFindCheck = onFirstFindCheck,
                    runTip = runTip,
                    questionTip = questionTip,
                    onDeleteRow = onDeleteRow,
                )
            }
        }
    }
}

@Composable
private fun LoadedHome(
    state: HomeUiState.Success,
    onOpenReview: (slipId: String?) -> Unit,
    onOpenLedger: () -> Unit,
    onAddByHand: () -> Unit,
    onFixImport: (ImportFix) -> Unit,
    onOpenTransaction: (String) -> Unit,
    onOpenReports: () -> Unit,
    onCategoryLine: () -> Unit,
    onOpenReceipt: (String) -> Unit,
    onOpenWeek: (WeeklyCardUiModel) -> Unit,
    onHideNoteWeek: () -> Unit,
    onOpenStamps: () -> Unit,
    onTurnStamp: (String) -> Unit,
    onOpenQuestion: () -> Unit,
    onOpenCoach: (CoachLineUiModel) -> Unit,
    onOpenGuess: (String) -> Unit,
    onOpenChallenge: () -> Unit,
    onOpenShelf: (ShelfItemUiModel) -> Unit,
    onPutIn: (goalId: String) -> Unit,
    onSkipJarDay: (goalId: String) -> Unit,
    onFirstFindSeen: () -> Unit,
    onThaiSlipsNotNow: () -> Unit,
    onCardShown: (UsageCard) -> Unit,
    onFirstFindCheck: () -> Unit,
    runTip: (@Composable () -> Unit)?,
    questionTip: (@Composable () -> Unit)?,
    onDeleteRow: (suspend (id: String, name: String) -> Boolean)?,
) {
    val text = LocalCopy.current.home
    val empty = state.transactions.isEmpty()
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.tertiaryContainer)
                    .padding(bottom = Spacing.md),
            ) {
                ImportStatus(
                    state = state,
                    onFixImport = onFixImport,
                    modifier = Modifier.padding(horizontal = Spacing.sm).padding(top = Spacing.md),
                )
                state.weeklyCard?.let { card ->
                    SkyMoodCard(
                        lead = card.lead,
                        line = card.line,
                        icon = ptutIcon(card.glyph),
                        // #86 (D4): while last week's guess waits, the card opens it first.
                        onClick = { card.guessMonday?.let(onOpenGuess) ?: onOpenWeek(card) },
                        modifier = Modifier.padding(horizontal = Spacing.sm).padding(top = Spacing.sm),
                    )
                    if (card.showsNotRight) NotRightLink(card, onOpenWeek, onHideNoteWeek)
                }
                // Below the freshness line, so a stale banner stays the louder of the two (#121).
                state.moodCard?.let { card ->
                    SkyMoodCard(
                        lead = card.lead,
                        line = card.line,
                        icon = ptutIcon(card.glyph),
                        onClick = { onOpenReceipt(card.receiptDate) },
                        modifier = Modifier.padding(horizontal = Spacing.sm).padding(top = Spacing.sm),
                    )
                }
                // #128: the day's figure, its comparison, the week and the category line in one hero card.
                SkyHeroCard(modifier = Modifier.padding(horizontal = Spacing.sm).padding(top = Spacing.sm)) {
                    // Money sits in the corner, over nothing: the label's row ends well before it.
                    Box(Modifier.fillMaxWidth()) {
                        PeriodAmount(state = state, empty = empty)
                        if (ptutCrewOn) {
                            MoneyCrew(
                                kind = CrewKind.Money,
                                mood = todayMood(empty = empty, over = state.compared?.over == true),
                                width = SkySizes.crewHero,
                                modifier = Modifier.align(Alignment.TopEnd),
                            )
                        }
                    }
                    state.weekBars?.let { bars -> SkyWeekBars(bars.days, bars.spoken) }
                    if (state.topCategories.isNotEmpty()) {
                        CategoryTotalsLine(state.topCategories, onOpenReports = {
                            onCategoryLine()
                            onOpenReports()
                        })
                    }
                }
                state.monthLine?.let { line ->
                    MonthLine(line, onOpenReports, Modifier.padding(horizontal = Spacing.sm).padding(top = Spacing.xs))
                }
                state.coach?.let { coach ->
                    CoachRow(coach, onOpen = { onOpenCoach(coach) }, modifier = Modifier.padding(horizontal = Spacing.sm).padding(top = Spacing.xs))
                }
                // #143: on an empty day the reason nothing was read takes the quiet day's place.
                if (empty && state.slipsInThai) {
                    ThaiSlipsCard(onNotNow = onThaiSlipsNotNow, onShown = { onCardShown(UsageCard.ThaiSlips) }, modifier = Modifier.padding(horizontal = Spacing.sm).padding(top = Spacing.md))
                } else if (empty) {
                    SkyEmptyState(
                        headline = text.quietDay,
                        body = text.emptyBody,
                        status = state.watchLine,
                        statusIcon = PtutIcon.Sync.image,
                        illustration = { QuietDayArt() },
                        waiting = state.isScanning,
                        cta = text.addCash,
                        onCta = onAddByHand,
                        // The hero card above already shows ฿0.00, so the quiet day is said small, not twice.
                        compact = true,
                        modifier = Modifier.padding(horizontal = Spacing.md).padding(top = Spacing.md),
                    )
                    // The Purchases header is History's door, and an empty period draws none (#217).
                    SkyTextAction(
                        label = text.searchHistory,
                        onClick = onOpenLedger,
                        enabled = true,
                        modifier = Modifier.padding(horizontal = Spacing.sm).padding(top = Spacing.xs),
                    )
                }
            }
        }

        if (state.slipsInThai && !empty) {
            item { ThaiSlipsCard(onNotNow = onThaiSlipsNotNow, onShown = { onCardShown(UsageCard.ThaiSlips) }, modifier = Modifier.padding(horizontal = Spacing.sm).padding(top = Spacing.sm)) }
        }

        state.firstFind?.let { find ->
            item {
                FirstFindCard(
                    find,
                    onSeen = onFirstFindSeen,
                    onCheck = {
                        onFirstFindCheck()
                        onOpenReview(null)
                    },
                    onShown = { onCardShown(UsageCard.FirstFind) },
                    modifier = Modifier.padding(horizontal = Spacing.sm).padding(top = Spacing.sm),
                )
            }
        }

        // One next step. An import problem is already the banner above, so it adds no card.
        when (val step = state.nextStep) {
            null -> Unit

            is NextStepUiModel.Slips -> item {
                ReviewRow(step.review, onOpenReview, Modifier.padding(horizontal = Spacing.sm).padding(top = Spacing.sm))
            }

            is NextStepUiModel.Jar -> item {
                JarCard(step.jar, onOpen = onOpenShelf, onPutIn = onPutIn, onNotToday = onSkipJarDay, modifier = Modifier.padding(horizontal = Spacing.sm).padding(top = Spacing.sm))
            }

            is NextStepUiModel.Play -> {
                runTip?.let { slot -> item { slot() } }
                item {
                    PlayRunCard(
                        strip = step.strip,
                        onOpenStamps = onOpenStamps,
                        onTurnStamp = onTurnStamp,
                        modifier = Modifier.padding(horizontal = Spacing.sm).padding(top = Spacing.sm),
                    )
                }
            }
        }

        if (!empty || state.savedToday.isNotEmpty()) {
            item {
                SkyPageSheet(modifier = Modifier.padding(top = Spacing.sm)) {
                    if (!empty) {
                        SkySectionHeader(text = text.purchases, onClick = onOpenLedger)
                    }
                }
            }
            // #68: where a scan's rows will land, so nothing above them moves when they do.
            items(state.placeholderRows, key = { "placeholder-$it" }) {
                // #68: still on purpose; the pulse dot already moves.
                SheetRow(modifier = skyItem()) { SkyPlaceholderRow(contentDescription = text.readingSlips, breathing = false) }
            }
            items(state.transactions, key = { it.id }) { row ->
                SheetRow(caught = row.caught, modifier = skyItem()) {
                    SwipeRow(row, onDeleteRow, behind = if (row.caught) MaterialTheme.ptut.infoBg else MaterialTheme.colorScheme.tertiaryContainer) {
                        // M01: the row just caught says so where the others say "auto".
                        if (row.caught) SkyRow(row, onOpenTransaction, meta = row.parts.categoryAnd(text.justNow)) else SkyRow(row, onOpenTransaction)
                    }
                    if (row.caught) CaughtTick(pressed = state.playMotion, modifier = Modifier.align(Alignment.CenterStart))
                }
            }
            if (state.savedToday.isNotEmpty()) {
                item {
                    SheetRow {
                        Column {
                            SkySectionHeader(text = text.savedToday, modifier = Modifier.padding(top = Spacing.xs))
                            // Said out loud, or a save from another day looks like it never reached the total.
                            Text(
                                text = text.savedTodayNote,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                items(state.savedToday, key = { "saved-${it.id}" }) { row ->
                    // Its own day first, "Wed 12 Aug · Food & drink": it counts there, not today.
                    SheetRow(modifier = skyItem()) {
                        SwipeRow(row, onDeleteRow, behind = MaterialTheme.colorScheme.tertiaryContainer) {
                            SkyRow(row = row, onOpenTransaction = onOpenTransaction, meta = row.meta)
                        }
                    }
                }
                if (state.savedTodayMore > 0) {
                    item {
                        SheetRow {
                            SkyTextAction(label = text.moreInHistory(state.savedTodayMore), onClick = onOpenLedger, enabled = true)
                        }
                    }
                }
            }
            // The sheet closes as it opened, so the play pills below read as their own group.
            item { SheetFoot() }
        }

        // #87, #91: the rest of play waits under the day's list, so the purchases come first.
        state.question?.let { card ->
            questionTip?.let { slot -> item { slot() } }
            item {
                PlayQuestionCard(card, onOpen = onOpenQuestion, modifier = Modifier.padding(horizontal = Spacing.sm).padding(top = Spacing.sm))
            }
        }
        state.challenge?.let { row ->
            item { ChallengeRow(row, onOpen = onOpenChallenge, modifier = Modifier.padding(horizontal = Spacing.sm).padding(top = Spacing.md)) }
        }
        if (state.shelf.isNotEmpty()) {
            item { PlayShelf(state.shelf, onOpen = onOpenShelf, modifier = Modifier.padding(horizontal = Spacing.sm).padding(top = Spacing.md)) }
        }
        state.firstWeekTop?.let { line ->
            item {
                Text(
                    text = line,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = Spacing.md).padding(top = Spacing.s12),
                )
            }
        }
        state.firstWeekDay?.let { day ->
            item {
                Column(Modifier.padding(horizontal = Spacing.md).padding(top = Spacing.s12), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    Text(text = day.label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    PlayMeter(fraction = day.fraction, label = day.label)
                }
            }
        }
        state.firstWeekLine?.let { line ->
            item {
                Text(
                    text = line,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = Spacing.md).padding(top = Spacing.s12),
                )
            }
        }
        item { Box(Modifier.heightIn(min = SkySizes.pillClearance)) }
    }
}

/** #143: why nothing was filed, and the one K PLUS setting that fixes it, drawn as onboarding draws it. */
@Composable
private fun ThaiSlipsCard(onNotNow: () -> Unit, onShown: () -> Unit, modifier: Modifier = Modifier) {
    LaunchedEffect(Unit) { onShown() }
    val text = LocalCopy.current.home
    val kplus = LocalCopy.current.onboarding
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(PtutRadii.r20)
            .background(MaterialTheme.colorScheme.tertiaryContainer)
            .padding(Spacing.sm),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Text(text.thaiTitle, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        Text(text.thaiText, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            "${kplus.kplusCard} › ${kplus.kplusRow} › ${kplus.kplusSampleValue}",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        SkyTextAction(label = text.thaiNotNow, onClick = onNotNow, enabled = true)
    }
}

/** #145: the first import's haul, with the crew cheering. Got it puts it away for good. */
@Composable
private fun FirstFindCard(find: FirstFindUiModel, onSeen: () -> Unit, onCheck: () -> Unit, onShown: () -> Unit, modifier: Modifier = Modifier) {
    LaunchedEffect(Unit) { onShown() }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(PtutRadii.r20)
            .background(MaterialTheme.colorScheme.tertiaryContainer)
            .padding(Spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(Spacing.s12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (ptutCrewOn) MoneyCrew(kind = CrewKind.Money, mood = CrewMood.Cheer, width = SkySizes.crewBeside)
        Column(modifier = Modifier.weight(1f)) {
            Text(find.title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            find.line?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            find.toCheck?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s12)) {
                if (find.toCheck != null) SkyTextAction(label = LocalCopy.current.home.foundCheck, onClick = onCheck, enabled = true)
                SkyTextAction(label = LocalCopy.current.home.foundDone, onClick = onSeen, enabled = true)
            }
        }
    }
}

/** Slips waiting, on the quiet card fill: a to-do is not money going out, so never ruby. The whole card is the door (03). */
@Composable
private fun ReviewRow(review: ReviewCardUiModel, onOpenReview: (slipId: String?) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(PtutRadii.r20)
            .tappable(PtutRadii.r20, Role.Button) { onOpenReview(review.slipId) }
            .background(MaterialTheme.colorScheme.tertiaryContainer)
            .padding(Spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(Spacing.s12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(review.title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            if (review.detail.isNotEmpty()) {
                Text(review.detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Icon(PtutIcon.ChevronRight.image, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(SkySizes.cardGlyph))
    }
}

/** A row of the white sheet, continuing the [SkyPageSheet] the section header opened. */
@Composable
private fun SheetRow(caught: Boolean = false, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.tertiaryContainer)
            // #103, M01: a soft rounded wash under the slip just caught, inset from the sheet's edge, while its toast is up.
            .padding(horizontal = Spacing.xs)
            .then(if (caught) Modifier.clip(PtutRadii.r16).background(MaterialTheme.ptut.infoBg) else Modifier)
            .padding(horizontal = Spacing.s12),
        content = content,
    )
}

/** The [SkyPageSheet]'s round bottom, under its last row. */
@Composable
private fun SheetFoot() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(SkySizes.sheetCorner)
            .clip(RoundedCornerShape(bottomStart = SkySizes.sheetCorner, bottomEnd = SkySizes.sheetCorner))
            .background(MaterialTheme.colorScheme.tertiaryContainer),
    )
}

/**
 * #103: the tick on a caught slip's tile, at the circle's lower right. It lands as play's stamp does,
 * 1.35× to its size; with Play off or reduced motion it is simply there.
 */
@Composable
private fun CaughtTick(pressed: Boolean, modifier: Modifier = Modifier) {
    val motion = MaterialTheme.ptutMotion
    val still = ptutReduceMotion || !pressed
    var landed by rememberSaveable { mutableStateOf(still) }
    val progress = remember { Animatable(if (landed) 1f else 0f) }
    LaunchedEffect(still) {
        if (still || landed) return@LaunchedEffect
        progress.animateTo(1f, tween(durationMillis = motion.stampPress.inMillis, easing = motion.linear))
        landed = true
    }
    val tick = Sizes.toastIcon
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .offset(x = SkySizes.rowCircle - tick * TICK_INSET, y = SkySizes.rowCircle / 2 - tick * TICK_INSET)
            .size(tick)
            .scale(if (landed || still) 1f else stampScaleAt(progress.value, motion.press))
            .clip(CircleShape)
            .background(MaterialTheme.ptut.accent)
            .clearAndSetSemantics {},
    ) {
        Icon(PtutIcon.Check.image, contentDescription = null, tint = MaterialTheme.ptut.accentOn, modifier = Modifier.size(tick * TICK_GLYPH))
    }
}

/** How far the tick sits back over the tile's edge, and its glyph inside the disc, as shares of the tick. */
private const val TICK_INSET = 0.75f
private const val TICK_GLYPH = 0.7f

/** Today's row on an opaque ground, so the red Delete area only shows where the row has moved off. */
@Composable
private fun SwipeRow(
    row: TransactionRowUiModel,
    onDeleteRow: (suspend (id: String, name: String) -> Boolean)?,
    behind: Color,
    content: @Composable () -> Unit,
) {
    SkySwipeToDelete(onDelete = { onDeleteRow?.invoke(row.id, row.merchant) ?: false }, enabled = onDeleteRow != null) {
        Box(Modifier.background(behind)) { content() }
    }
}

@Composable
private fun SkyRow(
    row: TransactionRowUiModel,
    onOpenTransaction: (String) -> Unit,
    meta: String = row.parts.categoryAndProvenance(),
) {
    SkyTransactionRow(
        merchant = row.merchant,
        meta = meta,
        amount = row.amount,
        icon = row.icon,
        direction = row.direction,
        time = row.parts.time,
        categoryColor = row.color,
        onClick = { onOpenTransaction(row.id) },
        sharedId = "today:${row.id}",
    )
}

/**
 * The freshness line above the amount (#146, K4), or the stale banner (p06) once the importer has
 * gone quiet. Under three days the banner has no action: C-5 makes a quiet stretch a healthy device.
 */
@Composable
private fun ImportStatus(
    state: HomeUiState.Success,
    onFixImport: (ImportFix) -> Unit,
    modifier: Modifier = Modifier,
) {
    val text = LocalCopy.current.home
    val fix = state.importFix
    when (val status = state.importStatus) {
        is ImportStatusUiModel.Fresh -> Row(
            modifier = modifier,
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            // Page 05's pulse: it moves only while a scan is running.
            PulseDot(live = state.isScanning, size = Spacing.xs)
            Text(
                // 03b: while a scan runs the line says so, and the Imported line returns when it ends.
                text = if (state.isScanning) (state.slipsLeft.takeIf { it > 0 }?.let(text.readingSlipsCount) ?: text.readingSlipsNow) else text.imported(status.since, state.summary.count, text.spanToday),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        ImportStatusUiModel.NeverRun -> SkyWarningBanner(
            title = text.noSlipsYet,
            body = text.totalsIncomplete,
            actionLabel = fix?.let { text.fix },
            onAction = fix?.let { { onFixImport(it) } },
            modifier = modifier,
        )

        is ImportStatusUiModel.Stale -> SkyWarningBanner(
            title = text.noSlipsFor(status.since),
            body = text.totalsIncomplete,
            actionLabel = fix?.let { text.fix },
            onAction = fix?.let { { onFixImport(it) } },
            modifier = modifier,
        )

        is ImportStatusUiModel.Broken -> SkyWarningBanner(
            title = text.noSlipsFor(status.since),
            body = text.totalsIncomplete,
            actionLabel = fix?.let { text.fix },
            onAction = fix?.let { { onFixImport(it) } },
            modifier = modifier,
        )

        is ImportStatusUiModel.Failing -> SkyWarningBanner(
            title = text.scansFailing,
            body = status.body,
            actionLabel = fix?.let { text.fix },
            onAction = fix?.let { { onFixImport(it) } },
            modifier = modifier,
        )

        ImportStatusUiModel.OnlyPicked -> SkyWarningBanner(
            title = text.onlyPickedRead,
            body = text.onlyPickedBody,
            actionLabel = fix?.let { text.fix },
            onAction = fix?.let { { onFixImport(it) } },
            modifier = modifier,
        )
    }
}

/**
 * "Spent today" and the amount at 52/500, the baht sign and the satang set smaller (p05, V2 A5),
 * in the hero card's ink. An empty span draws ฿0.00 softer (#147, R7), which with the status line
 * below reads as "nothing yet".
 */
@Composable
private fun PeriodAmount(state: HomeUiState.Success, empty: Boolean, modifier: Modifier = Modifier) {
    val text = LocalCopy.current.home
    val common = LocalCopy.current.common
    val cardInk = LocalContentColor.current
    val soft = cardInk.copy(alpha = HERO_SOFT)
    val ink = if (empty) soft else cardInk
    val parts = state.summary.expense.formatParts()
    val compared = state.compared?.line
    Column(
        modifier = modifier.semantics(mergeDescendants = true) {
            contentDescription = listOfNotNull("${state.heroLabel}, ${state.summary.expense.spoken()}", compared).joinToString(". ")
        },
    ) {
        Text(state.heroLabel, style = MaterialTheme.typography.labelLarge, color = cardInk)
        // Rolls to the next period's figure, and counts up from 0 the first time Today opens.
        // #103: a caught slip's roll is play's motion, so with Play off the number just changes.
        CompositionLocalProvider(LocalReduceMotion provides (ptutReduceMotion || (state.caught && !state.playMotion))) {
            SkyRollingAmount(
                symbol = "${parts.symbol} ",
                whole = parts.whole,
                fraction = parts.fraction,
                color = ink,
                fractionColor = soft,
                modifier = Modifier.padding(top = Spacing.s6),
            )
        }
        // One comparison, today beside a usual one of its weekday (#119); no pill without one.
        compared?.let { SkyHeroPill(it) }
        // Income and Net for the span, only once the ledger holds any income (#146, K1).
        val line = state.incomeLine
        if (!empty && line != null) {
            // Ruby is money out, so only a net below zero takes it.
            val netInk = if (line.netBelowZero) MaterialTheme.ptut.signatureInk else soft
            Text(
                text = buildAnnotatedString {
                    append("${common.income} ${line.income} · ${text.net} ")
                    withStyle(SpanStyle(color = netInk)) { append(line.net) }
                },
                style = MaterialTheme.typography.labelMedium,
                color = soft,
                modifier = Modifier.padding(top = Spacing.xs),
            )
        }
    }
}

/** Money's mood on Today: asleep on a day with nothing spent, worried on one above the usual. */
private fun todayMood(empty: Boolean, over: Boolean): CrewMood = when {
    empty -> CrewMood.Sleep
    over -> CrewMood.Worry
    else -> CrewMood.Idle
}

/** The card's softer ink, for the satang, an empty day and the income line (V2 board 03: 70%). */
private const val HERO_SOFT = 0.7f

/** "This month ฿12,400 · ฿800 less than your usual by this day", the whole of it Reports' door. */
@Composable
private fun MonthLine(line: MonthLineUiModel, onOpenReports: () -> Unit, modifier: Modifier = Modifier) {
    val label = LocalCopy.current.common.thisMonth
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = Sizes.minTouchTarget)
            .tappable(PtutRadii.r12, Role.Button, onClick = onOpenReports)
            .clearAndSetSemantics { contentDescription = listOfNotNull("$label ${line.total}", line.pace).joinToString(". ") }
            .padding(horizontal = Spacing.xs, vertical = Spacing.xs),
        horizontalArrangement = Arrangement.spacedBy(Spacing.s6),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = buildAnnotatedString {
                withStyle(SpanStyle(color = muted)) { append("$label ") }
                withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(line.total) }
                line.pace?.let { withStyle(SpanStyle(color = muted)) { append("${Separators.DOT}$it") } }
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f, fill = false),
        )
        Icon(PtutIcon.ChevronRight.image, contentDescription = null, tint = muted, modifier = Modifier.size(SkySizes.moneyInArrow))
    }
}

/** Today's biggest categories as the hero card's last line, "Groceries ฿642.50 · Transport ฿40", Reports' door. */
@Composable
private fun CategoryTotalsLine(tiles: List<TopCategoryUiModel>, onOpenReports: () -> Unit) {
    val text = LocalCopy.current.home
    val spoken = text.byCategory(tiles.joinToString(AppText.copy.phrases.listComma) { "${it.name} ${it.amount}" })
    SkyHeroLine(
        text = buildAnnotatedString {
            tiles.forEachIndexed { index, tile ->
                if (index > 0) append(Separators.DOT)
                append("${tile.name} ")
                withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(tile.amount) }
            }
        },
        spoken = spoken,
        onClick = onOpenReports,
    )
}

/** #22: under the weekly note, a quiet link that opens the three-choice sheet. */
@Composable
private fun NotRightLink(card: WeeklyCardUiModel, onOpenWeek: (WeeklyCardUiModel) -> Unit, onHideNoteWeek: () -> Unit) {
    var asking by remember { mutableStateOf(false) }
    Text(
        text = noteCopy().notRight,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textDecoration = TextDecoration.Underline,
        modifier = Modifier
            .padding(horizontal = Spacing.md)
            .tappable(PtutRadii.r12, Role.Button) { asking = true }
            .heightIn(min = Sizes.minTouchTarget)
            .wrapContentHeight(),
    )
    if (asking) {
        NoteNotRightSheet(
            onPlanned = {
                asking = false
                onOpenWeek(card)
            },
            onWrongCategory = {
                asking = false
                onOpenWeek(card)
            },
            onHideWeek = {
                asking = false
                onHideNoteWeek()
            },
            onDismiss = { asking = false },
        )
    }
}
