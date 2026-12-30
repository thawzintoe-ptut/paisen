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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import com.ptut.expense.design.CardFill
import com.ptut.expense.design.CardPart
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
import com.ptut.expense.design.glassCard
import com.ptut.expense.design.glassCardPart
import com.ptut.expense.design.inMillis
import com.ptut.expense.design.ptut
import com.ptut.expense.design.ptutCrewOn
import com.ptut.expense.design.ptutIcon
import com.ptut.expense.design.ptutMotion
import com.ptut.expense.design.ptutReduceMotion
import com.ptut.expense.design.ptutType
import com.ptut.expense.design.skyGround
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
import com.ptut.expense.ui.sky.AmountSize
import com.ptut.expense.ui.sky.SkyEmptyState
import com.ptut.expense.ui.sky.SkyMoodCard
import com.ptut.expense.ui.sky.SkyNumberHead
import com.ptut.expense.ui.sky.SkyPill
import com.ptut.expense.ui.sky.SkyPlaceholderRow
import com.ptut.expense.ui.sky.SkyRollingAmount
import com.ptut.expense.ui.sky.SkySectionHeader
import com.ptut.expense.ui.sky.SkySwipeToDelete
import com.ptut.expense.ui.sky.SkyTextAction
import com.ptut.expense.ui.sky.SkyTransactionRow
import com.ptut.expense.ui.sky.SkyWarningBanner
import com.ptut.expense.ui.sky.skyArrive
import com.ptut.expense.ui.sky.skyItem

/**
 * Today on the sky: the day and the last import, the amount with its usual-day pill, the category
 * totals as one line into Reports, one next step, the day's purchases, then the small cards.
 *
 * It keeps what #146 keeps: the freshness line, the quiet stale state and "No slips imported yet",
 * Income and Net, Saved today, and one spoken label for the amount and the span it covers.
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
    /** #128: the category line was the way into Reports, for its usage count. */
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
    /** "No slips found yet": another folder, one picture, or Not now. */
    onNoSlipsFolder: () -> Unit = {},
    onNoSlipsPicture: () -> Unit = {},
    onNoSlipsNotNow: () -> Unit = {},
    onCardShown: (UsageCard) -> Unit = {},
    onFirstFindCheck: () -> Unit = {},
    /** The debt line opens its payment or its ask, and its Not now puts it away. */
    onOpenDebt: (DebtLineUiModel) -> Unit = {},
    onDebtNotNow: () -> Unit = {},
    modifier: Modifier = Modifier,
    /** Just-in-time tips above the run card and the day's question; null when none is due. */
    runTip: (@Composable () -> Unit)? = null,
    questionTip: (@Composable () -> Unit)? = null,
    /** A row swiped past the line; true once it is gone. Null draws rows that do not swipe. */
    onDeleteRow: (suspend (id: String, name: String) -> Boolean)? = null,
) {
    val list = rememberLazyListState()
    Box(modifier = modifier.fillMaxSize().skyGround()) {
        Box(Modifier.fillMaxSize().skyArrive(ready = uiState != HomeUiState.Loading)) {
            when (uiState) {
                HomeUiState.Loading -> Unit

                is HomeUiState.Success -> LoadedHome(
                    state = uiState,
                    list = list,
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
                    onNoSlipsFolder = onNoSlipsFolder,
                    onNoSlipsPicture = onNoSlipsPicture,
                    onNoSlipsNotNow = onNoSlipsNotNow,
                    onCardShown = onCardShown,
                    onFirstFindCheck = onFirstFindCheck,
                    onOpenDebt = onOpenDebt,
                    onDebtNotNow = onDebtNotNow,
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
    list: LazyListState,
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
    onNoSlipsFolder: () -> Unit,
    onNoSlipsPicture: () -> Unit,
    onNoSlipsNotNow: () -> Unit,
    onCardShown: (UsageCard) -> Unit,
    onFirstFindCheck: () -> Unit,
    onOpenDebt: (DebtLineUiModel) -> Unit,
    onDebtNotNow: () -> Unit,
    runTip: (@Composable () -> Unit)?,
    questionTip: (@Composable () -> Unit)?,
    onDeleteRow: (suspend (id: String, name: String) -> Boolean)?,
) {
    val text = LocalCopy.current.home
    val empty = state.transactions.isEmpty()
    LazyColumn(state = list, modifier = Modifier.fillMaxSize()) {
        item {
            Column(
                modifier = Modifier.fillMaxWidth(),
            ) {
                DayHeader(state, Modifier.padding(horizontal = Spacing.s20).padding(top = Spacing.sm))
                ImportStatus(state = state, onFixImport = onFixImport, modifier = Modifier.padding(horizontal = Spacing.sm).padding(top = Spacing.s12))
                DayAmount(
                    state = state,
                    empty = empty,
                    onOpenReports = {
                        onCategoryLine()
                        onOpenReports()
                    },
                    modifier = Modifier.padding(horizontal = Spacing.sm).padding(top = Spacing.sm),
                )
            }
        }

        // One next step. An import problem is already the banner above, so it adds no card.
        when (val step = state.nextStep) {
            // The stamps are the last card of all.
            null, is NextStepUiModel.Play -> Unit

            is NextStepUiModel.Slips -> item {
                SlipsRow(step.review, onOpenReview = onOpenReview, modifier = Modifier.padding(horizontal = Spacing.sm).padding(top = Spacing.s12))
            }

            is NextStepUiModel.Jar -> item {
                JarCard(step.jar, onOpen = onOpenShelf, onPutIn = onPutIn, onNotToday = onSkipJarDay, modifier = Modifier.padding(horizontal = Spacing.sm).padding(top = Spacing.s12).testTag(WAITING_CARD), fill = CardFill.Waiting)
            }
        }

        // Not a next step, so a slip or an import problem does not hide it.
        state.debt?.let { debt ->
            item { DebtRow(debt, onOpen = { onOpenDebt(debt) }, onNotNow = onDebtNotNow, modifier = Modifier.padding(horizontal = Spacing.sm).padding(top = Spacing.s12)) }
        }

        // #143: on an empty day the reason nothing was read takes the quiet day's place.
        if (state.slipsInThai) {
            item { ThaiSlipsCard(onNotNow = onThaiSlipsNotNow, onShown = { onCardShown(UsageCard.ThaiSlips) }, modifier = Modifier.padding(horizontal = Spacing.sm).padding(top = SkySizes.cardGap)) }
        } else if (state.noSlips != null) {
            item {
                NoSlipsCard(
                    card = state.noSlips,
                    onChooseFolder = onNoSlipsFolder,
                    onPickPicture = onNoSlipsPicture,
                    onNotNow = onNoSlipsNotNow,
                    onShown = { onCardShown(UsageCard.NoSlips) },
                    modifier = Modifier.padding(horizontal = Spacing.sm).padding(top = SkySizes.cardGap),
                )
                if (empty && state.noSlips.hasHistory) SearchHistory(onOpenLedger)
            }
        } else if (empty) {
            item {
                SkyEmptyState(
                    headline = text.quietDay,
                    body = text.emptyBody,
                    status = state.watchLine,
                    statusIcon = PtutIcon.Sync.image,
                    illustration = { QuietDayArt() },
                    waiting = state.isScanning,
                    cta = text.addCash,
                    onCta = onAddByHand,
                    // The amount above already shows ฿0.00, so the quiet day is said small, not twice.
                    compact = true,
                    modifier = Modifier.padding(horizontal = Spacing.md).padding(top = Spacing.md),
                )
                SearchHistory(onOpenLedger)
            }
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
                    modifier = Modifier.padding(horizontal = Spacing.sm).padding(top = SkySizes.cardGap),
                )
            }
        }

        if (!empty || state.savedToday.isNotEmpty()) {
            item {
                Box(
                    Modifier.padding(horizontal = Spacing.sm).padding(top = SkySizes.cardGap).fillMaxWidth()
                        .glassCardPart(CardPart.Top)
                        .padding(horizontal = Spacing.sm),
                ) {
                    if (!empty) {
                        SkySectionHeader(text = text.purchases, viewAll = true, onClick = onOpenLedger)
                    }
                }
            }
            // #68: where a scan's rows will land, so nothing above them moves when they do.
            items(state.placeholderRows, key = { "placeholder-$it" }) {
                // #68: still on purpose; the pulse dot already moves.
                SheetRow(modifier = skyItem()) { SkyPlaceholderRow(contentDescription = text.readingSlips, breathing = false) }
            }
            items(state.transactions, key = { it.id }) { row ->
                SheetRow(caught = row.caught, last = state.savedToday.isEmpty() && row == state.transactions.last(), modifier = skyItem()) {
                    SwipeRow(row, onDeleteRow) {
                        // M01: the row just caught says so where a typed one says "added by hand".
                        if (row.caught) SkyRow(row, onOpenTransaction, meta = row.parts.categoryAnd(text.justNow)) else SkyRow(row, onOpenTransaction)
                    }
                    if (row.caught) CaughtTick(pressed = state.playMotion, modifier = Modifier.align(Alignment.CenterStart))
                }
            }
            if (state.savedToday.isNotEmpty()) {
                item {
                    SheetRow {
                        // Under purchases it opens a second section; on an empty day it is the top of the card.
                        Column(Modifier.padding(top = if (empty) Spacing.xs else Spacing.sm, bottom = Spacing.s12)) {
                            SkySectionHeader(text = text.savedToday)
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
                    SheetRow(last = state.savedTodayMore == 0 && row == state.savedToday.last(), modifier = skyItem()) {
                        SwipeRow(row, onDeleteRow) {
                            SkyRow(row = row, onOpenTransaction = onOpenTransaction, meta = row.meta)
                        }
                    }
                }
                if (state.savedTodayMore > 0) {
                    item {
                        SheetRow(last = true) {
                            SkyTextAction(label = text.moreInHistory(state.savedTodayMore), onClick = onOpenLedger, enabled = true)
                        }
                    }
                }
            }
        }

        if (state.tiles.isNotEmpty()) {
            item { TodayGrid(state, onOpenReports = onOpenReports, onOpenShelf = onOpenShelf, modifier = Modifier.padding(horizontal = Spacing.sm).padding(top = SkySizes.cardGap)) }
        }
        state.coach?.let { coach ->
            item { CoachRow(coach, onOpen = { onOpenCoach(coach) }, modifier = Modifier.padding(horizontal = Spacing.sm).padding(top = SkySizes.cardGap)) }
        }
        state.weeklyCard?.let { card ->
            // Keyed, or a purchase arriving above it closes the open "Not right?" sheet.
            item(key = "weekly") {
                SkyMoodCard(
                    lead = card.lead,
                    line = card.line,
                    icon = ptutIcon(card.glyph),
                    // #86 (D4): while last week's guess waits, the card opens it first.
                    onClick = { card.guessMonday?.let(onOpenGuess) ?: onOpenWeek(card) },
                    modifier = Modifier.padding(horizontal = Spacing.sm).padding(top = SkySizes.cardGap),
                )
                if (card.showsNotRight) NotRightLink(card, onOpenWeek, onHideNoteWeek)
            }
        }
        state.moodCard?.let { card ->
            item(key = "mood") {
                SkyMoodCard(
                    lead = card.lead,
                    line = card.line,
                    icon = ptutIcon(card.glyph),
                    onClick = { onOpenReceipt(card.receiptDate) },
                    modifier = Modifier.padding(horizontal = Spacing.sm).padding(top = SkySizes.cardGap),
                )
            }
        }
        // #87, #91: the rest of play waits under the day's list, so the purchases come first.
        state.question?.let { card ->
            questionTip?.let { slot -> item { slot() } }
            item {
                PlayQuestionCard(card, onOpen = onOpenQuestion, modifier = Modifier.padding(horizontal = Spacing.sm).padding(top = SkySizes.cardGap))
            }
        }
        state.challenge?.let { row ->
            item { ChallengeRow(row, onOpen = onOpenChallenge, modifier = Modifier.padding(horizontal = Spacing.sm).padding(top = SkySizes.cardGap)) }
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
        // The stamps matter least on Today, so they come after everything else.
        (state.nextStep as? NextStepUiModel.Play)?.let { play ->
            runTip?.let { slot -> item { slot() } }
            item {
                PlayRunCard(
                    strip = play.strip,
                    onOpenStamps = onOpenStamps,
                    onTurnStamp = onTurnStamp,
                    modifier = Modifier.padding(horizontal = Spacing.sm).padding(top = SkySizes.cardGap),
                )
            }
        }
        item { Box(Modifier.heightIn(min = SkySizes.pillClearance)) }
    }
}

/** The Purchases header is History's door, and an empty period draws none (#217). */
@Composable
private fun SearchHistory(onOpen: () -> Unit) = SkyTextAction(
    label = LocalCopy.current.home.searchHistory,
    onClick = onOpen,
    enabled = true,
    modifier = Modifier.padding(horizontal = Spacing.sm).padding(top = Spacing.xs),
)

/** #143: why nothing was filed, and the one K PLUS setting that fixes it, drawn as onboarding draws it. */
@Composable
private fun ThaiSlipsCard(onNotNow: () -> Unit, onShown: () -> Unit, modifier: Modifier = Modifier) {
    LaunchedEffect(Unit) { onShown() }
    val text = LocalCopy.current.home
    val kplus = LocalCopy.current.onboarding
    Column(
        modifier = modifier
            .fillMaxWidth()
            .glassCard()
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
            .glassCard()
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

/** A row of the Purchases card, going on from the piece its header opened. The [last] one closes it. */
@Composable
private fun SheetRow(caught: Boolean = false, last: Boolean = false, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(
        modifier = modifier
            .padding(horizontal = Spacing.sm)
            .fillMaxWidth()
            .glassCardPart(if (last) CardPart.Foot else CardPart.Middle)
            .padding(bottom = if (last) Spacing.s6 else Spacing.none)
            // #103, M01: a soft rounded wash under the slip just caught, inset from the card's edge, while its toast is up.
            .padding(horizontal = Spacing.xs)
            .then(if (caught) Modifier.clip(PtutRadii.r16).background(MaterialTheme.ptut.infoBg) else Modifier)
            .padding(horizontal = Spacing.xs),
        content = content,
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

@Composable
private fun SwipeRow(
    row: TransactionRowUiModel,
    onDeleteRow: (suspend (id: String, name: String) -> Boolean)?,
    content: @Composable () -> Unit,
) = SkySwipeToDelete(onDelete = { onDeleteRow?.invoke(row.id, row.merchant) ?: false }, enabled = onDeleteRow != null, content = content)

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
        note = LocalCopy.current.home.geminiCheck.takeIf { row.asksToCheck },
        categoryColor = row.color,
        onClick = { onOpenTransaction(row.id) },
        sharedId = "today:${row.id}",
    )
}

/** The day, and under it the last import (#146, K4) unless the stale banner says how that went. */
@Composable
private fun DayHeader(state: HomeUiState.Success, modifier: Modifier = Modifier) {
    val text = LocalCopy.current.home
    val ink = MaterialTheme.colorScheme.onSurface
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(state.dateLabel, style = MaterialTheme.ptutType.meta, color = ink)
        val status = state.importStatus as? ImportStatusUiModel.Fresh ?: return@Column
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            // Page 05's pulse, there only while a scan is running.
            if (state.isScanning) PulseDot(live = true, size = Spacing.xs)
            Text(
                // 03b: while a scan runs the line says so, and the Imported line returns when it ends.
                text = if (state.isScanning) (state.slipsLeft.takeIf { it > 0 }?.let(text.readingSlipsCount) ?: text.readingSlipsNow) else text.importedAgo(status.since),
                style = MaterialTheme.typography.titleSmall,
                color = ink,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/**
 * The stale banner (p06) once the importer has gone quiet. Under three days it has no action: C-5
 * makes a quiet stretch a healthy device.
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
        is ImportStatusUiModel.Fresh -> Unit

        ImportStatusUiModel.NeverRun -> SkyWarningBanner(
            title = text.noSlipsYet,
            body = text.totalsIncomplete,
            actionLabel = fix?.let { text.fix },
            onAction = fix?.let { { onFixImport(it) } },
            modifier = modifier,
        )

        ImportStatusUiModel.PhotosOff -> SkyWarningBanner(
            title = text.photosOff,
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
 * "Spent today", the amount standing on the sky with its usual-day pill, the categories,
 * and Income and Net. An empty day draws ฿0.00 softer (#147, R7), and one under an import problem
 * draws the amount a size smaller, so the warning is the first thing read.
 */
@Composable
private fun DayAmount(state: HomeUiState.Success, empty: Boolean, onOpenReports: () -> Unit, modifier: Modifier = Modifier) {
    val full = MaterialTheme.colorScheme.onSurface
    val soft = full.copy(alpha = AMOUNT_SOFT)
    val parts = state.summary.expense.formatParts()
    val size = if (state.importStatus is ImportStatusUiModel.Fresh) AmountSize.Day else AmountSize.Page
    val compared = state.compared
    val spoken = listOfNotNull("${state.heroLabel}, ${state.summary.expense.spoken()}", compared?.line).joinToString(". ")
    Column(modifier = modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(
            modifier = Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = spoken },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            SkyNumberHead(state.spentLabel)
            // Rolls to a new figure, and counts up from 0 the first time Today opens.
            // #103: a caught slip's roll is play's motion, so with Play off the number just changes.
            CompositionLocalProvider(LocalReduceMotion provides (ptutReduceMotion || (state.caught && !state.playMotion))) {
                SkyRollingAmount(
                    symbol = parts.symbol,
                    whole = parts.whole,
                    fraction = parts.fraction,
                    color = if (empty) soft else full,
                    fractionColor = if (empty) soft else MaterialTheme.ptut.cents,
                    size = size,
                )
            }
            // One comparison, today beside a usual one of its weekday (#119); no pill without one.
            compared?.let { SkyPill(it.pill, change = it.badge?.text, good = it.badge?.good == true) }
        }
        if (state.topCategories.isNotEmpty()) CategoryTotalsLine(state.topCategories, onOpenReports)
        if (!empty) state.incomeLine?.let { IncomeLine(it) }
    }
}

/** Income and Net, only on a day with income (#146, K1). */
@Composable
private fun IncomeLine(line: IncomeLineUiModel) {
    val copy = LocalCopy.current
    val soft = MaterialTheme.colorScheme.onSurface.copy(alpha = AMOUNT_SOFT)
    // Only a net below zero takes the full ink.
    val net = if (line.netBelowZero) MaterialTheme.ptut.signatureInk else soft
    Text(
        text = buildAnnotatedString {
            append("${copy.common.income} ${line.income}${Separators.DOT}${copy.home.net} ")
            withStyle(SpanStyle(color = net)) { append(line.net) }
        },
        style = MaterialTheme.typography.labelMedium,
        color = soft,
        textAlign = TextAlign.Center,
    )
}

/** The softer ink of an empty day's amount and of the income line. */
private const val AMOUNT_SOFT = 0.7f

/** Today's biggest categories under the amount, "Groceries ฿642.50 · Transport ฿40", Reports' door. */
@Composable
private fun CategoryTotalsLine(categories: List<TopCategoryUiModel>, onOpenReports: () -> Unit) {
    val text = LocalCopy.current.home
    val spoken = text.byCategory(categories.joinToString(AppText.copy.phrases.listComma) { "${it.name} ${it.amount}" })
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .heightIn(min = Sizes.minTouchTarget)
            .tappable(PtutRadii.r12, Role.Button, onClick = onOpenReports)
            .clearAndSetSemantics { contentDescription = spoken },
    ) {
        Text(
            text = buildAnnotatedString {
                categories.forEachIndexed { index, category ->
                    if (index > 0) append(Separators.DOT)
                    append("${category.name} ")
                    withStyle(SpanStyle(fontWeight = FontWeight.Medium)) { append(category.amount) }
                }
            },
            style = MaterialTheme.ptutType.meta,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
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
