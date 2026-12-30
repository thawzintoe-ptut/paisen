package com.ptut.expense.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ptut.expense.design.monogramLetters
import com.ptut.expense.domain.Category
import com.ptut.expense.domain.DaySpend
import com.ptut.expense.domain.Direction
import com.ptut.expense.domain.HomeMoney
import com.ptut.expense.domain.HomeTime
import com.ptut.expense.domain.ImportFix
import com.ptut.expense.domain.MetaParts
import com.ptut.expense.domain.MonthPace
import com.ptut.expense.domain.PeriodSummary
import com.ptut.expense.domain.QueuedSlip
import com.ptut.expense.domain.ReviewReason
import com.ptut.expense.domain.SUBSCRIPTION_STOP_MILLIS
import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.Separators
import com.ptut.expense.domain.SubCategory
import com.ptut.expense.domain.Transaction
import com.ptut.expense.domain.TransactionSource
import com.ptut.expense.domain.UsualDay
import com.ptut.expense.domain.WeekPace
import com.ptut.expense.domain.WeeklyTarget
import com.ptut.expense.domain.asksToCheck
import com.ptut.expense.domain.colorName
import com.ptut.expense.domain.dateIn
import com.ptut.expense.domain.dayLabel
import com.ptut.expense.domain.folders.ObserveWatchedFoldersUseCase
import com.ptut.expense.domain.folders.WatchedFolder
import com.ptut.expense.domain.format
import com.ptut.expense.domain.formatCompact
import com.ptut.expense.domain.formatNet
import com.ptut.expense.domain.iconName
import com.ptut.expense.domain.isAutomatic
import com.ptut.expense.domain.ledger.DeleteFromListUseCase
import com.ptut.expense.domain.ledger.LedgerSnapshot
import com.ptut.expense.domain.ledger.LedgerSpan
import com.ptut.expense.domain.ledger.ListDelete
import com.ptut.expense.domain.ledger.ObserveImportRunsUseCase
import com.ptut.expense.domain.ledger.ObserveLastImportUseCase
import com.ptut.expense.domain.ledger.ObserveTransactionsUseCase
import com.ptut.expense.domain.ledger.UndoDeleteTransactionUseCase
import com.ptut.expense.domain.play.DepositSource
import com.ptut.expense.domain.play.FIRST_WEEK_DAYS
import com.ptut.expense.domain.play.Goal
import com.ptut.expense.domain.play.GoalDeposit
import com.ptut.expense.domain.play.ObserveTodayPlayUseCase
import com.ptut.expense.domain.play.SkipJarDayUseCase
import com.ptut.expense.domain.play.TodayPlay
import com.ptut.expense.domain.rules.ShopNames
import com.ptut.expense.domain.runSuspendCatching
import com.ptut.expense.domain.settings.ReviewMomentsUseCase
import com.ptut.expense.domain.shared.Currencies
import com.ptut.expense.domain.shared.DebtOnToday
import com.ptut.expense.domain.shared.StandingDebt
import com.ptut.expense.domain.slip.ObserveQueuedSlipsUseCase
import com.ptut.expense.domain.spokenCompact
import com.ptut.expense.domain.today.GetHomeSummaryUseCase
import com.ptut.expense.domain.today.GetHomeTodayUseCase
import com.ptut.expense.domain.today.GetImportHealthUseCase
import com.ptut.expense.domain.today.GetMoodRecapUseCase
import com.ptut.expense.domain.today.GetNoSlipsUseCase
import com.ptut.expense.domain.today.GetWeeklyCheckInUseCase
import com.ptut.expense.domain.today.HideWeeklyNoteUseCase
import com.ptut.expense.domain.today.HomePeriod
import com.ptut.expense.domain.today.MoodRecap
import com.ptut.expense.domain.today.ObserveScanningUseCase
import com.ptut.expense.domain.today.ReviewCounts
import com.ptut.expense.domain.usage.UsageCard
import com.ptut.expense.domain.usage.UsageCardAction
import com.ptut.expense.domain.usage.UsageEvent
import com.ptut.expense.domain.usage.UsageFlag
import com.ptut.expense.domain.usage.UsageKey
import com.ptut.expense.domain.usage.UsageLog
import com.ptut.expense.locale.AppText
import com.ptut.expense.locale.currencyCopy
import com.ptut.expense.ui.Haptics
import com.ptut.expense.ui.SpendWords
import com.ptut.expense.ui.ToastAction
import com.ptut.expense.ui.ToastMessage
import com.ptut.expense.ui.ToastMessages
import com.ptut.expense.ui.ToastTone
import com.ptut.expense.ui.displayName
import com.ptut.expense.ui.metaLine
import com.ptut.expense.ui.metaParts
import com.ptut.expense.ui.play.PlayStripUiModel
import com.ptut.expense.ui.play.strip
import com.ptut.expense.ui.sky.WeekBar
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock

/** One of today's three biggest categories: its name, glyph and total, in rank order. */
data class TopCategoryUiModel(val name: String, val icon: String, val amount: String)

/**
 * The one card under the amount. Today shows a single next step, so the reader has one thing
 * to do, not a stack: slips waiting (only while the import is fresh), then the jar, then the run.
 */
sealed interface NextStepUiModel {
    data class Slips(val review: ReviewCardUiModel) : NextStepUiModel

    data class Jar(val jar: JarCardUiModel) : NextStepUiModel

    data class Play(val strip: PlayStripUiModel) : NextStepUiModel
}

/** The small cards under the amount, in the order they are drawn. */
enum class HomeTile { Week, Month, Goal }

/** One row of the day's list, with every string already resolved. */
data class TransactionRowUiModel(
    val id: String,
    val merchant: String,
    val meta: String,
    /** [meta]'s parts, for a Sky row that draws the time under the amount (#156). */
    val parts: MetaParts,
    val amount: String,
    val direction: Direction,
    /** Material Symbols name; the UI layer turns it into a vector. */
    val icon: String,
    /** The category's tint, so one row is the same colour here and in the Ledger. */
    val color: String,
    /** #103: the slip an importer just filed, drawn with a tick on its tile until its toast goes. */
    val caught: Boolean = false,
    /** Gemini can mishear, so its row asks for a look until the reader opens or edits it. */
    val asksToCheck: Boolean = false,
)

sealed interface HomeUiState {
    data object Loading : HomeUiState

    /**
     * An empty [transactions] list is a real, expected state, not an error: FR-20 wants the
     * screen to say plainly that nothing was recorded rather than show a zero that reads
     * like a measurement.
     */
    data class Success(
        /** "Spent today · Fri 14 Aug", read aloud with the amount, which is useless without the span it covers. */
        val heroLabel: String,
        /** Its two halves, drawn apart: the day over the import line, "Spent today" over the amount. */
        val dateLabel: String = "",
        val spentLabel: String = "",
        /** Today's money: the amount, and Income and Net beside it (#146, K1). */
        val summary: PeriodSummary,
        /** "Income ฿4,500.00 · Net +฿3,845.00", or null on a day with no income. */
        val incomeLine: IncomeLineUiModel? = null,
        /** Today's rows, newest first. */
        val transactions: List<TransactionRowUiModel>,
        val importStatus: ImportStatusUiModel,
        /** p24's status line on an empty period: who is watched, and when the importer last looked (#124). */
        val watchLine: String = "",
        /**
         * Whether the importer is scanning as the reader looks at the screen. It drives the pulse
         * in the freshness chip, and page 05 is why it is a field rather than something the chip
         * assumes: "a still dot and a scanning dot must not look the same".
         */
        val isScanning: Boolean,
        /** 03b: slips the scan still has to read; zero when unknown. */
        val slipsLeft: Int = 0,
        /** #68: blank rows at the top of the list while a scan runs, where its rows will land. */
        val placeholderRows: Int = 0,
        /** Null while the importer is healthy enough that offering an action would overstate it. */
        val importFix: ImportFix?,
        /** Null when the queue is empty — an empty queue has nothing to offer the reader. */
        val review: ReviewCardUiModel?,
        /**
         * Rows saved today that carry another day's date, newest first and at most three. Shown and
         * never counted: their money belongs to the day printed on the slip.
         */
        val savedToday: List<TransactionRowUiModel>,
        /** How many more were saved today than [savedToday] shows. History holds them by day. */
        val savedTodayMore: Int,
        /** At most three, biggest first; fewer when fewer categories carry spending. */
        val topCategories: List<TopCategoryUiModel> = emptyList(),
        /** The line under the amount, today beside a usual one; null with too little history (#119). */
        val compared: ComparedUiModel? = null,
        /** This week and this month so far; null while each one is ฿0 and until the ledger answers. */
        val week: MoneyTileUiModel? = null,
        val month: MoneyTileUiModel? = null,
        /** p07 and p08's card under the tabs: yesterday before noon, today after 18:00 (#121, #122). */
        val moodCard: MoodCardUiModel? = null,
        /** #20: Monday's look back at last week, on the Today tab only. */
        val weeklyCard: WeeklyCardUiModel? = null,
        /** #85: the run card, on the Today tab only, while Play and its run are on. */
        val play: PlayStripUiModel? = null,
        /** #87: the ink Play card while today's question waits. */
        val question: PlayQuestionCardUiModel? = null,
        /** #89: PaiSeN's one line, plain text under the category totals. */
        val coach: CoachLineUiModel? = null,
        /** #91: the week's challenge, once picked. */
        val challenge: ChallengeRowUiModel? = null,
        /** The ways into the extras whose parts are on. */
        val shelf: List<ShelfItemUiModel> = emptyList(),
        /** J01: the goal jar, with Put money in on a day under its usual. */
        val jar: JarCardUiModel? = null,
        /** #102: "Games and stamps join on day 8" through Today's first week, or null. */
        val firstWeekLine: String? = null,
        /** "Day 3 of 7" and its share of the wait, while the first week runs. */
        val firstWeekDay: FirstWeekDay? = null,
        /** S04: one PaiSeN line in the first week, "Food & drink was ฿290 of today". */
        val firstWeekTop: String? = null,
        /** #103: a slip was just caught, so the total's change is its roll. */
        val caught: Boolean = false,
        /** #103: the stamp press and the rolling total; false with Play off, and the number just changes. */
        val playMotion: Boolean = false,
        /** #143: the last import that met slips met only K PLUS slips saved in Thai. */
        val slipsInThai: Boolean = false,
        /** Photos are allowed and read, and no slip has ever come in. */
        val noSlips: NoSlipsUiModel? = null,
        /** #145: "We found 42 slips" once the first import has filed some, until Got it. */
        val firstFind: FirstFindUiModel? = null,
        /** What I have owed one person for days, until it is paid or put away. */
        val debt: DebtLineUiModel? = null,
    ) : HomeUiState {
        /** The one thing to do. [review], [jar] and [play] stay as facts for whatever else reads them. */
        val nextStep: NextStepUiModel? = when {
            // #111: an import problem has its own banner above, and it replaces every next step.
            importStatus !is ImportStatusUiModel.Fresh -> null

            // The first find's card already leads to To check.
            review != null && firstFind?.toCheck == null -> NextStepUiModel.Slips(review)

            // The jar wins only on a day it has a nudge, so a goal does not hide play for good.
            jar?.nudge != null -> NextStepUiModel.Jar(jar)

            play != null -> NextStepUiModel.Play(play)

            else -> null
        }

        /** The jar is a small card on every day it is not the next step, so the goal shows once. */
        val tiles: List<HomeTile> = listOfNotNull(
            HomeTile.Week.takeIf { week != null },
            HomeTile.Month.takeIf { month != null },
            HomeTile.Goal.takeIf { jar != null && nextStep !is NextStepUiModel.Jar },
        )
    }
}

/** The way into the review queue, stated as a count and a reason rather than a bare badge. */

/** [slipId] is set when one slip waits: the card opens it straight away, not the list. */
data class ReviewCardUiModel(val title: String, val detail: String, val slipId: String? = null)

/**
 * #145: what the first import found. [line] is null while this month holds no spending; [toCheck]
 * is null with nothing in To check, and set, the card is the way into it.
 */
data class FirstFindUiModel(val title: String, val line: String?, val toCheck: String? = null)

/** "You owe Aye ฿240" or "Aye owes you ฿240" over "Flat 12", with [name]'s picture and the payment or ask it opens. */
data class DebtLineUiModel(
    val line: String,
    /** [line] for a screen reader, which makes nothing of "฿": "You owe Aye 240 baht". */
    val spoken: String,
    val groupName: String,
    val name: String,
    val letters: String,
    val groupId: String,
    val fromMemberId: String,
    val toMemberId: String,
    val owedToMe: Boolean = false,
    /** "Asked 3 days ago", after the group. Null when I never asked. */
    val asked: String? = null,
)

/** The period's income and its signed net; [netBelowZero] is the one case that is money out. */
data class IncomeLineUiModel(val income: String, val net: String, val netBelowZero: Boolean)

/**
 * "฿180 less than a usual Friday" and its trend glyph's name (#119); [over] when the day is above the
 * usual one. Drawn in two parts, [badge] on the amount and [pill] under it, and read as [line].
 */
data class ComparedUiModel(val line: String, val glyph: String, val over: Boolean = false, val pill: String = line, val badge: BadgeUiModel? = null)

/** "▼ ฿220" beside a large amount. Green when [good], which is spending less and nothing else. */
data class BadgeUiModel(val text: String, val good: Boolean)

/** "฿1,690" with "฿210 less" under it. [spoken] says what it is less than; [bars] is the week by day. */
data class MoneyTileUiModel(val total: String, val note: String?, val spoken: String, val bars: List<WeekBar>? = null)

/** "Good morning" or "Your day, wrapped", its sentence, its glyph, and the day its receipt opens on (#120). */
data class MoodCardUiModel(val lead: String, val line: String, val glyph: String, val receiptDate: String)

class HomeViewModel(
    observeTransactions: ObserveTransactionsUseCase,
    observeLastImport: ObserveLastImportUseCase,
    observeImportRuns: ObserveImportRunsUseCase,
    /** #219: slips waiting out their Undo are already gone from Review, so not counted here either. */
    observeQueuedSlips: ObserveQueuedSlipsUseCase,
    /**
     * The fact, not the importer. A screen that only needs to know whether a scan is running has
     * no business being able to start one, and taking the fact keeps every test that is not about
     * the chip from having to build an importer.
     */
    observeScanning: ObserveScanningUseCase = ObserveScanningUseCase(),
    categories: List<Category> = Category.seed(),
    /** Read on every change for the part of the day, which the mood card turns on. */
    private val clock: Clock = Clock.System,
    /**
     * #115: the reader's categories as they change. A tab keeps its holder while the reader is
     * away, so a list read once would keep an old name, or drop a new category, until a restart.
     */
    categoryUpdates: Flow<List<Category>> = flowOf(categories),
    /** The sub-categories as they change, for the same reason (#112). */
    subCategoryUpdates: Flow<List<SubCategory>> = flowOf(emptyList()),
    /** Every folder Photo folders lists, so the empty state names what is watched (#124). */
    observeWatchedFolders: ObserveWatchedFoldersUseCase = ObserveWatchedFoldersUseCase(),
    /** Settings' "Morning and evening cards" (#121). Off where nothing binds it, so a test sees no mood card. */
    moodByTimeOfDay: Flow<Boolean> = flowOf(false),
    /** Settings' "Weekly check-in" (#20). Off where nothing binds it, so a test sees no weekly card. */
    weeklyCheckIn: Flow<Boolean> = flowOf(false),
    /** #21: the one weekly target, or null with none set. */
    weeklyTarget: Flow<WeeklyTarget?> = flowOf(null),
    /** #22: the weekly note. Off where nothing binds it, so a test sees the #20 card unchanged. */
    weeklyNote: Flow<WeeklyNoteSettings> = flowOf(WeeklyNoteSettings()),
    /** #22: where "Just hide this week" is kept. */
    private val hideWeeklyNote: HideWeeklyNoteUseCase = HideWeeklyNoteUseCase(homeToday = GetHomeTodayUseCase(clock)),
    private val getImportHealth: GetImportHealthUseCase = GetImportHealthUseCase(),
    private val getHomeSummary: GetHomeSummaryUseCase = GetHomeSummaryUseCase(),
    private val getMoodRecap: GetMoodRecapUseCase = GetMoodRecapUseCase(),
    private val getWeeklyCheckIn: GetWeeklyCheckInUseCase = GetWeeklyCheckInUseCase(),
    /** #82: what Today shows of play. None where nothing binds it, so a test sees Today as before. */
    observeTodayPlay: ObserveTodayPlayUseCase? = null,
    /** J05: money into a jar, for the "went into your jar" toast. None where nothing binds it. */
    deposits: Flow<List<GoalDeposit>> = flowOf(emptyList()),
    /** J05: the jars, for the toast's name. */
    goals: Flow<List<Goal>> = flowOf(emptyList()),
    /** #103: Play's switch for the caught slip's press and roll. Off where nothing binds it. */
    playMotion: Flow<Boolean> = flowOf(false),
    /** #103: the app's one toast, where "Caught a K PLUS slip" goes. None where nothing binds it. */
    private val toasts: ToastMessages? = null,
    /** #115: today_opened, which the sender keeps to once a day. */
    private val usage: UsageLog = UsageLog.None,
    /** #116: Photo folders is v2, so in v1 the empty line points nowhere. */
    private val offersFolders: Boolean = true,
    /** A swipe on a row: a row of its own goes with Undo; a shared row opens its record instead. */
    private val deleteFromList: DeleteFromListUseCase? = null,
    private val undoDelete: UndoDeleteTransactionUseCase? = null,
    private val haptics: Haptics? = null,
    /** M02: where Not today is kept. None where nothing binds it. */
    private val skipJarDay: SkipJarDayUseCase? = null,
    /** #145: whether the first find's card and cheer are still due. Off where nothing binds it. */
    private val firstFind: Flow<Boolean> = flowOf(false),
    private val firstFindDone: () -> Unit = {},
    /** #143: the import run whose Thai slips card got Not now. None where nothing binds it. */
    thaiSlipsDismissed: Flow<String?> = flowOf(null),
    private val dismissThaiSlips: (runId: String) -> Unit = {},
    /** Whether "No slips found yet" may still show. Off where nothing binds it, and after its Not now. */
    private val noSlipsHelp: Flow<Boolean> = flowOf(false),
    private val dismissNoSlips: () -> Unit = {},
    private val getNoSlips: GetNoSlipsUseCase = GetNoSlipsUseCase(),
    /** Rows Gemini added that the reader has opened, which no longer ask for a check. */
    openedGeminiRows: Flow<Set<String>> = flowOf(emptySet()),
    /** #149: a day Today opened, and a jar a slip filled, count toward a review ask. */
    private val reviewMoments: ReviewMomentsUseCase? = null,
    /** The one group debt to mention, worked out again on each tick. None where nothing binds it. */
    debtOnToday: (ticks: Flow<Int>) -> Flow<DebtOnToday?> = { flowOf(null) },
    private val putDebtAway: (StandingDebt) -> Unit = {},
) : ViewModel() {

    /**
     * A row swiped past the line. True once the row is gone, so the list lets it leave; false keeps
     * it, springing back, and [openRecord] then asks about a shared row's group copy.
     */
    suspend fun deleteRow(transactionId: String, name: String, openRecord: () -> Unit): Boolean = viewModelScope.async {
        val delete = deleteFromList ?: return@async false
        when (val result = runSuspendCatching { delete(transactionId) }.getOrNull()) {
            is ListDelete.Deleted -> {
                haptics?.deleted()
                val undo = undoDelete?.let { putBack -> toasts?.undo { putBack(result.receipt) } }
                toasts?.show(ToastMessage(AppText.copy.record.deleted(name), tone = ToastTone.Deleted, action = undo))
                true
            }

            ListDelete.AskOnRecord -> {
                openRecord()
                false
            }

            ListDelete.Gone -> true

            null -> {
                toasts?.show(ToastMessage(AppText.copy.common.notDone, tone = ToastTone.Error))
                false
            }
        }
    }.await()

    /** Bumped when the screen comes back, so a card that belongs to the morning goes at noon. */
    private val clockTicks = MutableStateFlow(0)

    /** The debt on screen, which is the one Not now puts away. */
    private var debtShown: StandingDebt? = null

    private val debts = debtOnToday(clockTicks).onEach { debtShown = it?.debt }

    /** #103: the newest slip an importer filed for today after the screen first read the day, until its toast goes. */
    private val caughtId = MutableStateFlow<String?>(null)

    /** #145: whether the ledger held an imported slip at the last read; null until it answers. */
    private var hadSlips: Boolean? = null

    /** #145: the slip that got the first-slip cheer, so the plain caught toast skips it. */
    private var cheeredId: String? = null

    init {
        usage.log(UsageEvent.TodayOpened)
        reviewMoments?.todayOpened()
        watchDeposits(deposits, goals)
        // The first read only learns what is there, so a cold start or a new holder never replays a toast.
        viewModelScope.launch {
            var known: Set<String>? = null
            observeTransactions(LedgerSpan.Today).collect { snapshot ->
                val rows = (snapshot as? LedgerSnapshot.Rows)?.transactions ?: return@collect
                val seen = known
                known = rows.mapTo(HashSet()) { it.id }
                if (seen != null) {
                    rows.firstOrNull { it.id !in seen && it.source.isAutomatic }
                        // The first slip ever is the cheer's, which the watcher below raises.
                        ?.takeUnless { it.id == cheeredId || (hadSlips == false && it.filedByImporter && firstFind.first()) }
                        ?.let { caught(it, categoryUpdates.first(), subCategoryUpdates.first()) }
                }
            }
        }
        viewModelScope.launch {
            observeTransactions(LedgerSpan.All).collect { snapshot ->
                val rows = (snapshot as? LedgerSnapshot.Rows)?.transactions ?: return@collect
                val slip = rows.firstOrNull { it.filedByImporter }
                if (hadSlips == false && slip != null && firstFind.first()) {
                    cheeredId = slip.id
                    firstCaught(slip, categoryUpdates.first(), subCategoryUpdates.first())
                }
                hadSlips = slip != null
            }
        }
    }

    /** #145: the first slip the importer files by itself gets a milestone, like the first entry by hand. */
    private suspend fun firstCaught(row: Transaction, categories: List<Category>, subCategories: List<SubCategory>) {
        if (row.occurredAtEpochMillis.dateIn(HomeTime) == clock.now().toLocalDateTime(HomeTime).date) caughtId.value = row.id
        val category = row.metaParts(categories, subCategories = subCategories).category
        toasts?.show(
            ToastMessage(
                text = AppText.copy.home.firstCaught(row.amount.formatCompact(), category),
                tone = ToastTone.Milestone,
                onGone = { caughtId.compareAndSet(row.id, null) },
            ),
        )
    }

    /** #145: Got it on the first find's card. */
    fun firstFindSeen() {
        firstFindDone()
        cardAction(UsageCard.FirstFind, UsageCardAction.Dismiss)
    }

    /** #145: Check them on the first find's card; the view opens To check. */
    fun firstFindCheck() = cardAction(UsageCard.FirstFind, UsageCardAction.Check)

    /** A one-off card came on screen. */
    fun cardShown(card: UsageCard) = cardAction(card, UsageCardAction.Shown)

    private fun cardAction(card: UsageCard, action: UsageCardAction) =
        usage.log(UsageEvent.CardAction, mapOf(UsageKey.Card to card, UsageKey.Action to action))

    private val lastSlipRun = observeImportRuns.lastWithSlips()

    /** #143: Not now on the Thai slips card; a later run of Thai slips shows it again. */
    fun thaiSlipsNotNow() {
        lastSlipRun.value?.id?.let(dismissThaiSlips)
        cardAction(UsageCard.ThaiSlips, UsageCardAction.Dismiss)
    }

    /** The ways out of "No slips found yet"; the graph opens the folders or the picker. */
    fun noSlipsFolder() = cardAction(UsageCard.NoSlips, UsageCardAction.Folder)

    fun noSlipsPicture() = cardAction(UsageCard.NoSlips, UsageCardAction.Picture)

    fun noSlipsNotNow() {
        dismissNoSlips()
        cardAction(UsageCard.NoSlips, UsageCardAction.Dismiss)
    }

    /** Not now on the debt line; it is back when the debt changes. */
    fun debtNotNow() {
        val card = debtCard()
        debtShown?.let(putDebtAway)
        cardAction(card, UsageCardAction.Dismiss)
    }

    /** The debt line opened its payment, or its ask. */
    fun debtOpened() = cardAction(debtCard(), UsageCardAction.Check)

    private fun debtCard() = if (debtShown?.owedToMe == true) UsageCard.OwedToMe else UsageCard.GroupDebt

    private suspend fun caught(row: Transaction, categories: List<Category>, subCategories: List<SubCategory>) {
        caughtId.value = row.id
        val text = AppText.copy.home
        val category = row.metaParts(categories, subCategories = subCategories).category
        toasts?.show(
            ToastMessage(
                text = text.caught(row.sourceFolder, row.amount.formatCompact(), category),
                action = ToastAction(text.caughtChange) {
                    caughtId.value = null
                    TodayLinks.offer(TodayLink.Edit(row.id))
                },
                // Another slip's toast may have taken over; only this slip's tick goes with this toast.
                onGone = { caughtId.compareAndSet(row.id, null) },
            ),
        )
    }

    /**
     * J05: one toast per transfer slip that fills a jar while Today is up. The reader's own "I moved it"
     * and deposits a restore brings back are older than this watcher, or not from a slip, so they stay quiet.
     */
    private fun watchDeposits(deposits: Flow<List<GoalDeposit>>, goals: Flow<List<Goal>>) {
        val since = clock.now().toEpochMilliseconds()
        viewModelScope.launch {
            val toasted = HashSet<String>()
            deposits.collect { rows ->
                val fresh = rows.filter { it.source == DepositSource.Slip && it.atEpochMillis >= since && toasted.add(it.id) }
                if (fresh.isEmpty()) return@collect
                val names = goals.first().associate { it.id to it.name }
                val text = AppText.copy.play.extras
                fresh.forEach { deposit ->
                    val name = names[deposit.goalId] ?: return@forEach
                    toasts?.show(ToastMessage(text = text.jarFilled(deposit.amount.formatCompact(), name), action = ToastAction(text.jarSee) { TodayLinks.offer(TodayLink.Jar(deposit.goalId)) }))
                }
                reviewMoments?.goodMoment()
            }
        }
    }

    /** #128: the category line opened Reports. */
    fun reportsTapped() {
        usage.log(UsageEvent.ReportsOpened, mapOf(UsageFlag.FromToday to true))
    }

    /** #22: no note for this week; next Monday shows its own. */
    fun hideNoteWeek() = hideWeeklyNote()

    /** M02: the under-usual nudge goes away until tomorrow; nothing moves. */
    fun skipJarDay(goalId: String) {
        val skip = skipJarDay ?: return
        viewModelScope.launch { runSuspendCatching { skip(goalId) } }
    }

    fun refreshClock() {
        clockTicks.value += 1
    }

    val uiState: StateFlow<HomeUiState> =
        combine(
            observeTransactions(LedgerSpan.Today),
            combine(
                observeLastImport(),
                observeImportRuns(),
                combine(observeImportRuns.lastWithSlips(), thaiSlipsDismissed, ::Pair),
                ::Triple,
            ),
            combine(observeQueuedSlips(), debts, ::Pair),
            combine(
                combine(observeScanning(), observeScanning.left(), ::Pair),
                observeWatchedFolders(),
                moodByTimeOfDay,
                combine(weeklyCheckIn, weeklyTarget, weeklyNote, observeTodayPlay?.invoke() ?: flowOf(TodayPlay.Off), ::Weekly),
                combine(clockTicks, caughtId, playMotion, combine(firstFind, noSlipsHelp, ::Pair), openedGeminiRows) { _, caught, motion, (find, help), opened -> RowMarks(caught, motion, find, help, opened) },
            ) { (scanning, left), folders, mood, weekly, (caught, motion, find, help, opened) ->
                Extras(scanning, folders, mood, weekly.on, weekly.target, weekly.note, weekly.play, caught, motion, left, find, help, opened)
            },
            // ShopNames too: naming a shop read as noise retitles its rows here without a restart.
            combine(observeTransactions(LedgerSpan.All), combine(categoryUpdates, subCategoryUpdates, ShopNames.names) { c, s, _ -> c to s }, ::Pair),
        ) { todays, (sinceLastImportMillis, runs, lastSlips), (queued, debt), extras, (ledger, filing) ->
            val (categories, subCategories) = filing
            val now = clock.now()
            val today = now.toLocalDateTime(HomeTime).date
            // Reports owns the week and the month, so Today asks for one day and carries one month line.
            val home = getHomeSummary(todays, ledger, HomePeriod.Today, today, queued, categories, extras.target, SpendWords)
                ?: return@combine HomeUiState.Loading
            val health = getImportHealth(sinceLastImportMillis, runs, stopSentences()).withoutFolders(extras.folders)
            val transactions = home.transactions
            val (slipRun, thaiPutAway) = lastSlips
            val weeklyCard = if (extras.weekly) {
                getWeeklyCheckIn(home.history, today, extras.target, extras.note.on, extras.note.hiddenWeek)?.asCard(categories, extras.note.tone)
                    ?.copy(guessMonday = extras.play.guessWeek?.toString())
            } else {
                null
            }
            // The weekly note and the coach say the same kind of thing, so Monday keeps the note.
            val coach = if (weeklyCard == null) extras.play.coachCard(today, categories) else null
            HomeUiState.Success(
                heroLabel = "${AppText.copy.home.spentToday}${Separators.DOT}${today.dayLabel()}",
                dateLabel = today.dayLabel(),
                spentLabel = AppText.copy.home.spentToday,
                summary = home.summary,
                incomeLine = home.summary.takeIf { it.income > Satang.Zero }?.let {
                    IncomeLineUiModel(income = it.income.format(), net = it.net.formatNet(), netBelowZero = it.net < Satang.Zero)
                },
                transactions = transactions.map { it.asRow(categories, subCategories, extras.openedGeminiRows).copy(caught = it.id == extras.caughtId) },
                importStatus = health.asImportStatus(),
                watchLine = extras.folders.watchLine(sinceLastImportMillis, offersFolders),
                isScanning = extras.scanning,
                slipsLeft = extras.slipsLeft,
                // An empty period keeps its empty state, which already shows the scan waiting.
                placeholderRows = if (extras.scanning && transactions.isNotEmpty()) PLACEHOLDER_ROWS else 0,
                importFix = health.fix,
                review = home.review?.asReviewCard(),
                savedToday = home.savedToday.take(SAVED_TODAY_SHOWN).map { it.asSavedRow(categories, subCategories, extras.openedGeminiRows) },
                savedTodayMore = (home.savedToday.size - SAVED_TODAY_SHOWN).coerceAtLeast(0),
                // #128: the first week shows the day's total alone, with no pill (S04).
                compared = home.usualDay?.takeUnless { extras.play.firstWeek }?.asCompared(),
                week = home.weekPace?.asTile(home.weekByDay, today, alone = extras.play.newHere),
                month = home.monthPace?.asTile(),
                moodCard = if (extras.mood) getMoodRecap(home.history, now)?.asMoodCard() else null,
                weeklyCard = weeklyCard,
                play = extras.play.run?.strip(extras.play.stampWaiting, queued.size),
                question = extras.play.questionCard(),
                coach = coach,
                challenge = extras.play.challengeRow(categories),
                shelf = extras.play.shelfItems(),
                jar = extras.play.jarCard(),
                firstWeekLine = AppText.copy.play.extras.firstWeek.takeIf { extras.play.firstWeek },
                firstWeekDay = extras.play.firstWeekDay.takeIf { it > 0 }?.let { FirstWeekDay(AppText.copy.play.extras.firstWeekDay(it, FIRST_WEEK_DAYS), it / (FIRST_WEEK_DAYS * 1f)) },
                firstWeekTop = home.byCategory.firstOrNull()?.takeIf { extras.play.firstWeek }?.let { AppText.copy.play.extras.firstWeekTop(it.category.name, it.total.formatCompact()) },
                caught = extras.caughtId != null && transactions.any { it.id == extras.caughtId },
                playMotion = extras.playMotion,
                // Shown once the scan rests, so the count is the import's, not a number still climbing.
                // Hidden by the next run that files or queues anything, as an English slip does.
                slipsInThai = slipRun != null && slipRun.id != thaiPutAway && slipRun.thaiSlips > 0 && slipRun.filed == 0 && slipRun.queued == 0,
                noSlips = (ledger as? LedgerSnapshot.Rows)?.transactions?.takeIf { extras.noSlipsHelp }?.let { rows ->
                    getNoSlips(health, runs, slipRun, rows, queued, extras.folders, reading = extras.slipsLeft > 0)
                        ?.let { NoSlipsUiModel(it.body(AppText.copy), hasHistory = rows.isNotEmpty()) }
                },
                firstFind = if (extras.firstFind && !extras.scanning) ledger.firstFind(queued, home.monthPace) else null,
                debt = debt?.takeUnless { queued.mayPay(it.debt) }?.asLine(),
                topCategories = home.byCategory
                    .take(TOP_CATEGORIES)
                    .map { TopCategoryUiModel(name = it.category.name, icon = it.category.icon, amount = it.total.formatCompact()) },
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(SUBSCRIPTION_STOP_MILLIS),
            initialValue = HomeUiState.Loading,
        )
}

/** Home shows a few. History holds the rest, each under its own day. */
private const val SAVED_TODAY_SHOWN = 3

/** #68: enough to show where rows land without promising how many a scan will find. */
private const val PLACEHOLDER_ROWS = 2

/** The totals line names three. */
private const val TOP_CATEGORIES = 3

private fun ReviewCounts.asReviewCard(): ReviewCardUiModel {
    val text = AppText.copy.home
    val reasons = listOfNotNull(
        of(ReviewReason.NewMerchant).takeIf { it > 0 }?.let(text.newShops),
        of(ReviewReason.AmountUnclear).takeIf { it > 0 }?.let(text.unreadableAmounts),
        of(ReviewReason.Unreadable).takeIf { it > 0 }?.let(text.unreadSlips),
        of(ReviewReason.RateNeeded).takeIf { it > 0 }?.let(currencyCopy().slipsNeedRate),
        of(ReviewReason.GroupPayment).takeIf { it > 0 }?.let(text.groupPayments),
        of(ReviewReason.NewKind).takeIf { it > 0 }?.let(text.newKinds),
    )
    // One title for every reason (#157, C3): "need a category" is wrong for an unread amount.
    return ReviewCardUiModel(
        title = text.slipsToCheck(total),
        detail = reasons.joinToString(AppText.copy.phrases.listComma).replaceFirstChar { it.uppercase() },
        slipId = onlySlipId,
    )
}

/** A slip in To check may be this payment, so nobody is asked to pay twice. One held for a group may be for less than is owed now. */
private fun List<QueuedSlip>.mayPay(debt: StandingDebt): Boolean {
    val direction = if (debt.owedToMe) Direction.Income else Direction.Expense
    return any {
        val sameMoney = it.amount == debt.amount && it.currency == Currencies.Thb.code
        it.direction == direction && (it.reason == ReviewReason.GroupPayment || sameMoney)
    }
}

private fun DebtOnToday.asLine(): DebtLineUiModel {
    val text = AppText.copy.shared
    val other = debt.shownName ?: text.someone
    val sentence = if (debt.owedToMe) text.repeat.owesYou else text.log.youOwePayer
    return DebtLineUiModel(
        line = sentence(other, debt.amount.formatCompact(HomeMoney.Baht)),
        spoken = sentence(other, debt.amount.spokenCompact(HomeMoney.Baht)),
        groupName = debt.groupName,
        name = debt.otherName,
        letters = monogramLetters(debt.otherName, debt.groupNames),
        groupId = debt.groupId,
        fromMemberId = debt.fromMemberId,
        toMemberId = debt.toMemberId,
        owedToMe = debt.owedToMe,
        asked = askedDaysAgo?.let(text.settle::asked),
    )
}

private fun Transaction.asRow(categories: List<Category>, subCategories: List<SubCategory>, openedGeminiRows: Set<String>) = TransactionRowUiModel(
    id = id,
    merchant = displayName(categories, subCategories),
    meta = metaLine(categories, subCategories = subCategories),
    parts = metaParts(categories, subCategories = subCategories),
    amount = amount.formatCompact(),
    direction = direction,
    icon = iconName(categories),
    color = colorName(categories),
    asksToCheck = asksToCheck && id !in openedGeminiRows,
)

/** The day leads, because the day is what keeps this row out of today's total. The category follows unless it is the name. */
private fun Transaction.asSavedRow(categories: List<Category>, subCategories: List<SubCategory>, openedGeminiRows: Set<String>) =
    asRow(categories, subCategories, openedGeminiRows).let { row ->
        row.copy(meta = listOfNotNull(occurredAtEpochMillis.dateIn(HomeTime).dayLabel(), row.parts.category).joinToString(Separators.DOT))
    }

private data class Weekly(val on: Boolean, val target: WeeklyTarget?, val note: WeeklyNoteSettings, val play: TodayPlay)

private data class RowMarks(val caughtId: String?, val playMotion: Boolean, val firstFind: Boolean, val noSlipsHelp: Boolean, val openedGeminiRows: Set<String>)

private data class Extras(
    val scanning: Boolean,
    val folders: List<WatchedFolder>,
    val mood: Boolean,
    val weekly: Boolean,
    val target: WeeklyTarget?,
    val note: WeeklyNoteSettings,
    val play: TodayPlay,
    val caughtId: String?,
    val playMotion: Boolean,
    val slipsLeft: Int = 0,
    val firstFind: Boolean = false,
    val noSlipsHelp: Boolean = false,
    val openedGeminiRows: Set<String> = emptySet(),
)

/** #145: a fresh install has no shop rules, so the first scan sends most slips to To check; they count as found. */
private fun LedgerSnapshot.firstFind(queued: List<QueuedSlip>, month: MonthPace?): FirstFindUiModel? {
    val toCheck = queued.size
    val filed = (this as? LedgerSnapshot.Rows)?.transactions?.count { it.source.isAutomatic } ?: 0
    if (filed + toCheck == 0) return null
    val text = AppText.copy.home
    return FirstFindUiModel(
        title = text.foundTitle(filed + toCheck),
        line = month?.spent?.takeIf { it > Satang.Zero }?.let { text.foundLine(it.formatCompact()) },
        toCheck = toCheck.takeIf { it > 0 }?.let(if (queued.any { it.reason == ReviewReason.NewKind }) text.foundNewKinds else text.foundToCheck),
    )
}

/** Filed by a shop rule with no tap, unlike a slip confirmed on Check slip, which carries no rule. */
private val Transaction.filedByImporter: Boolean
    get() = source == TransactionSource.Scan && ruleId != null

private fun List<DaySpend>.asWeekBars(today: LocalDate): List<WeekBar> {
    val biggest = maxOf { it.spent }
    return map { day -> WeekBar(day.spent.ratioTo(biggest), today = day.date == today) }
}

private fun UsualDay.asCompared() = ComparedUiModel(
    line = differencePhrase(),
    glyph = difference.trendGlyph(),
    over = difference > Satang.Zero,
    pill = pillPhrase(),
    badge = when {
        difference < Satang.Zero -> BadgeUiModel("▼ ${(-difference).formatCompact()}", good = true)
        difference > Satang.Zero -> BadgeUiModel("▲ ${difference.formatCompact()}", good = false)
        else -> null
    },
)

/** [alone] in a new reader's first days, whose last week would compare against days before the app. */
private fun WeekPace.asTile(byDay: List<DaySpend>?, today: LocalDate, alone: Boolean): MoneyTileUiModel? {
    if (spent == Satang.Zero) return null
    val pace = if (alone) copy(lastWeek = null) else this
    return moneyTile(AppText.copy.common.thisWeek, spent, pace.difference, pace.pacePhrase(), byDay?.takeUnless { alone }?.asWeekBars(today))
}

private fun MonthPace.asTile(): MoneyTileUiModel? =
    if (spent == Satang.Zero) null else moneyTile(AppText.copy.common.thisMonth, spent, difference, pacePhrase())

private fun moneyTile(name: String, spent: Satang, difference: Satang?, phrase: String?, bars: List<WeekBar>? = null): MoneyTileUiModel {
    val total = spent.formatCompact()
    val said = listOfNotNull("$name $total", phrase).joinToString(AppText.copy.phrases.listComma)
    return MoneyTileUiModel(total = total, note = difference?.shortPhrase(), spoken = said, bars = bars)
}

private fun MoodRecap.asMoodCard(): MoodCardUiModel = when (this) {
    is MoodRecap.Morning -> MoodCardUiModel(
        lead = AppText.copy.home.goodMorning,
        line = AppText.copy.home.yesterdayCameTo(spent.formatCompact(), usual?.let { "${AppText.copy.phrases.listComma}${it.percentPhrase()}" }.orEmpty()),
        glyph = "wb_twilight",
        receiptDate = day.toString(),
    )

    is MoodRecap.Evening -> MoodCardUiModel(
        lead = AppText.copy.home.dayWrapped,
        line = AppText.copy.home.wrapLine(purchases, spent.format()),
        glyph = "receipt_long",
        receiptDate = day.toString(),
    )
}

data class FirstWeekDay(val label: String, val fraction: Float)
