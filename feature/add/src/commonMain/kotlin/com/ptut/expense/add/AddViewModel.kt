package com.ptut.expense.add

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ptut.expense.agent.AgentInbox
import com.ptut.expense.agent.Heard
import com.ptut.expense.agent.ProposedAction
import com.ptut.expense.agent.SpeechInput
import com.ptut.expense.agent.SpeechLanguage
import com.ptut.expense.agent.SpendWindow
import com.ptut.expense.agent.VoiceDownload
import com.ptut.expense.agent.VoiceLanguages
import com.ptut.expense.domain.Category
import com.ptut.expense.domain.Direction
import com.ptut.expense.domain.ForeignAmount
import com.ptut.expense.domain.Home
import com.ptut.expense.domain.HomeTime
import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.Separators
import com.ptut.expense.domain.SubCategory
import com.ptut.expense.domain.TransactionDraft
import com.ptut.expense.domain.TransactionSource
import com.ptut.expense.domain.agent.AnswerQuickAddQuestionUseCase
import com.ptut.expense.domain.agent.InterpretQuickAddUseCase
import com.ptut.expense.domain.agent.QuickAddReading
import com.ptut.expense.domain.agent.QuickAnswer
import com.ptut.expense.domain.agent.ReadSpokenSentenceUseCase
import com.ptut.expense.domain.agent.TransactionPicks
import com.ptut.expense.domain.agent.mergeProposedTransaction
import com.ptut.expense.domain.categories.CategoryChips
import com.ptut.expense.domain.categories.chips
import com.ptut.expense.domain.dateIn
import com.ptut.expense.domain.dayLabel
import com.ptut.expense.domain.filedUnder
import com.ptut.expense.domain.forDirection
import com.ptut.expense.domain.format
import com.ptut.expense.domain.formatCompact
import com.ptut.expense.domain.ledger.GetLastRateUseCase
import com.ptut.expense.domain.ledger.RecordTransactionUseCase
import com.ptut.expense.domain.ledger.UndoRecordTransactionUseCase
import com.ptut.expense.domain.play.JarFilledByUseCase
import com.ptut.expense.domain.record.DraftGap
import com.ptut.expense.domain.record.priceForeignAmount
import com.ptut.expense.domain.record.validateTransactionDraft
import com.ptut.expense.domain.shared.Currencies
import com.ptut.expense.domain.shared.Currency
import com.ptut.expense.domain.shared.Rate
import com.ptut.expense.domain.shared.formatMinorCompact
import com.ptut.expense.domain.shared.parseMinor
import com.ptut.expense.domain.shared.rateUnitLabel
import com.ptut.expense.domain.under
import com.ptut.expense.domain.usage.UsageEvent
import com.ptut.expense.domain.usage.UsageKey
import com.ptut.expense.domain.usage.UsageLog
import com.ptut.expense.domain.usage.UsageSource
import com.ptut.expense.locale.AppText
import com.ptut.expense.locale.currencyCopy
import com.ptut.expense.locale.inAppDigits
import com.ptut.expense.ui.AmountEntry
import com.ptut.expense.ui.Celebration
import com.ptut.expense.ui.Haptics
import com.ptut.expense.ui.ToastAction
import com.ptut.expense.ui.ToastMessage
import com.ptut.expense.ui.ToastMessages
import com.ptut.expense.ui.ToastTone
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Clock

/**
 * What the sheet draws. It holds [AmountEntry] rather than a formatted string because the numpad
 * has to show exactly what was typed — formatting mid-entry moves the digits under the thumb.
 */
data class AddUiState(
    val entry: AmountEntry = AmountEntry(),
    val kind: Direction = Direction.Expense,
    val category: Category? = null,
    /** True while [category] is the most used one, picked for the user rather than by them. */
    val categorySuggested: Boolean = false,
    /** True once the reader took the picked category off: no other is picked for them on this sheet. */
    val pickDeclined: Boolean = false,
    /** The chips for [kind]. A salary has no business being offered Groceries. */
    val categories: List<Category> = Category.seed().forDirection(Direction.Expense),
    /** How often each category was filed, so the three chips drawn are the ones most likely wanted. */
    val categoryUsage: Map<String, Int> = emptyMap(),
    /** Spends typed by hand before, drawn while the amount is empty so a repeat is a tap and SAVE. */
    val recents: List<RecentAddUiModel> = emptyList(),
    /** The group I last added to this week, or null. */
    val recentGroup: RecentGroup? = null,
    /** The chosen category's own sub-categories. Empty until one with any is chosen (#111). */
    val subCategories: List<SubCategory> = emptyList(),
    val subCategory: SubCategory? = null,
    /** When the money moved, or null for now. Picked on the phone's own clock. */
    val occurredAtEpochMillis: Long? = null,
    /** The note, trimmed, or null for none (#211). It becomes the row's name. */
    val memo: String? = null,
    /** The one sheet open over this one, if any. */
    val overlay: AddOverlay = AddOverlay.None,
    /** True between the tap and the row being durable. */
    val saving: Boolean = false,
    /** True once a row has been written. The shell closes the sheet on it. */
    val saved: Boolean = false,
    /** #207: the Quick add field. The grammar reads short commands with no model, so any graph with an agent shows it. */
    val quickAdd: Boolean = false,
    /** True while a typed sentence is being read. */
    val reading: Boolean = false,
    /** What is in the Quick add field: typed, or heard by the mic (#212). */
    val askText: String = "",
    /** #212: the mic. Null until this phone is known to hear at least one language offline. */
    val voice: QuickAddVoice? = null,
    /**
     * #216: Quick add's answer or why it failed, drawn under the field. A toast would sit under
     * this sheet, where nobody sees it.
     */
    val askNote: AskNote? = null,
    /** True once SAVE was tapped before the row could be written, so [missing] is said as a warning. */
    val triedSave: Boolean = false,
    /** The amount's currency. Anything but the home asks for a rate and saves its home amount. */
    val currency: Currency = Currencies.of(Home.money.code),
    /** The currency switch, in builds that offer it. */
    val offersCurrencies: Boolean = false,
    /** Home money for one [Currency.rateUnit], as typed; opens on the last rate saved. */
    val rateText: String = "",
    /** The typed amount at the typed rate, or null while either is not a number. */
    val foreign: ForeignAmount? = null,
    /** "Saved as ฿241.90" under the rate. */
    val homeLine: String? = null,
    /** Who opened this sheet filled, for the row and the count its SAVE sends. Null when it was the person. */
    val source: UsageSource? = null,
) {
    /** The chosen category first, then the most used, with the rest behind More. */
    val chips: CategoryChips get() = categories.chips(category, categoryUsage)

    /** True while the note sheet is open over this one. */
    val editingMemo: Boolean get() = overlay == AddOverlay.Memo

    /** True while the rate sheet is open over this one. */
    val editingRate: Boolean get() = overlay == AddOverlay.Rate

    /** The language whose first online listen waits on a yes, since the voice would go to Google. */
    val askingOnline: SpeechLanguage? get() = (overlay as? AddOverlay.OnlineAsk)?.language

    /**
     * The one line under a foreign amount, and the way into the rate: "฿417.50 · ฿33.4 per $", or
     * "Set the rate for USD" while there is none. Null in the home money.
     */
    val rateLine: String?
        get() {
            if (currency.isHome) return null
            val words = currencyCopy()
            val rate = Rate.parse(rateText, currency.rateUnit) ?: return words.setRate(currency.code)
            val typed = rate.typedFor(currency.rateUnit).inAppDigits()
            return foreign?.let { words.converted(it.inHome.format(), Home.money.symbol, typed, rateUnit) } ?: words.rateOnly(Home.money.symbol, typed, rateUnit)
        }

    /** No rate yet, so the line under the amount asks rather than reports. */
    val needsRate: Boolean get() = !currency.isHome && Rate.parse(rateText, currency.rateUnit) == null

    /** "1,000 K": what one rate is typed for. */
    val rateUnit: String get() = currency.rateUnitLabel()

    /** What the row will hold in the home money: the typed amount, or the foreign amount at its rate. */
    private val inHome: Satang get() = foreign?.inHome ?: entry.toSatang()

    /** What still stops a save, amount first, or null once the row can be written (FR-14). */
    val missing: String?
        get() = when (validateTransactionDraft(entry.toSatang(), entry.typed, currency, category?.id, foreign)) {
            DraftGap.Amount -> AppText.copy.add.typeAmountHint
            DraftGap.Category -> AppText.copy.add.pickCategoryHint
            DraftGap.Rate -> currencyCopy().askRate
            null -> null
        }

    /**
     * "Save ฿60" once the row can be written, so the key says what it will write. A category the app
     * picked is named on it too ("Save ฿60 · Food"), so a wrong pick is seen where the thumb lands.
     */
    val saveLabel: String
        get() = when {
            missing != null -> AppText.copy.common.save
            categorySuggested && category != null -> AppText.copy.add.saveAmount(inHome.formatCompact()) + " · " + category.name
            else -> AppText.copy.add.saveAmount(inHome.formatCompact())
        }

    /** Only spending is split with someone; all of what was typed goes along. */
    val offersSplit: Boolean get() = kind == Direction.Expense

    /** #214: something typed or picked that closing the sheet would lose, so closing asks first. */
    val changed: Boolean get() = filled || askText.isNotBlank()

    /** [changed], or a sheet the person is in the middle of: another currency, Income, a note half typed. */
    val touched: Boolean get() = changed || !currency.isHome || kind != Direction.Expense || overlay != AddOverlay.None

    /** The row has something in it, beyond words waiting in Quick add. */
    val filled: Boolean
        get() = !entry.isEmpty || (category != null && !categorySuggested) || memo != null || occurredAtEpochMillis != null
}

/**
 * #212: the mic in Quick add and its EN · ไทย · မြန်မာ switch. Every language stays on the switch,
 * so one this phone cannot hear says so instead of disappearing.
 */
data class QuickAddVoice(
    val language: SpeechLanguage,
    /** The languages this phone can hear with the network off. */
    val heard: Set<SpeechLanguage>,
    val listening: Boolean = false,
    /** Packs the phone can fetch, so the switch offers a download instead of a dead end. */
    val downloadable: Set<SpeechLanguage> = emptySet(),
    val downloading: Set<SpeechLanguage> = emptySet(),
    /** Heard by the phone's online speech service: the voice then leaves the phone. */
    val online: Set<SpeechLanguage> = emptySet(),
) {
    /** An offline pack wins, so the voice goes online only for a language the phone cannot hear itself. */
    val usesOnline: Boolean get() = language !in heard && language in online

    val canListen: Boolean get() = language in heard || usesOnline

    /** Offered even where online works, because a pack keeps the voice on the phone. */
    val canDownload: Boolean get() = language in downloadable

    val isDownloading: Boolean get() = language in downloading

    /** A row in the voice language sheet: what the mic does for [choice], or null where the phone hears it offline. */
    fun noteFor(choice: SpeechLanguage): String? = AppText.copy.add.let { text ->
        when (choice) {
            in heard -> null
            in downloading -> text.voiceDownloading(choice.fullName)
            in online -> text.voiceOnline(choice.fullName)
            in downloadable -> text.voiceDownloadable(choice.fullName)
            else -> text.voiceUnavailable(choice.fullName)
        }
    }

    fun with(languages: VoiceLanguages): QuickAddVoice = copy(
        heard = languages.heard,
        downloadable = languages.downloadable,
        downloading = languages.downloading,
        online = languages.online,
    )
}

/** The sheet over the add sheet. One at a time, so the note and the rate can never both be open. */
sealed interface AddOverlay {
    data object None : AddOverlay

    data object Memo : AddOverlay

    data object Rate : AddOverlay

    data class OnlineAsk(val language: SpeechLanguage) : AddOverlay
}

/** The sheet's contents, on their way to a shared bill. [amount] is as typed ("1180.50") and [amountShown] as read ("฿1,180.50"). */
data class TypedBill(
    val amount: String?,
    val amountShown: String?,
    val currency: String,
    val rate: String?,
    val description: String?,
    val occurredAtEpochMillis: Long?,
    val categoryId: String?,
    val subCategoryId: String?,
)

/** #216: one line under Quick add. [problem] is a sentence not read or a mic that heard nothing. */
data class AskNote(val text: String, val problem: Boolean = false)

/**
 * The add sheet's state holder, and the first thing in the app that writes.
 *
 * It outlives the sheet — the shell resolves it, so a save cannot be cancelled half-written by the
 * sheet closing on top of it — which is why [reset] exists: the design opens the sheet with the
 * amount cleared, the category cleared and the kind back to expense every time.
 */
class AddViewModel(
    private val toasts: ToastMessages,
    private val categories: (Direction) -> List<Category> = { Category.seed().forDirection(it) },
    private val subCategories: () -> List<SubCategory> = { emptyList() },
    /** Rows filed per category id, counted once for the app; none offers the categories in their own order. */
    private val categoryUsage: Flow<Map<String, Int>> = flowOf(emptyMap()),
    /** The last spends typed by hand, newest first. */
    private val recentAdds: Flow<List<RecentAdd>> = flowOf(emptyList()),
    private val recentGroup: Flow<RecentGroup?> = flowOf(null),
    private val now: () -> Long = { Clock.System.now().toEpochMilliseconds() },
    /** #114: a haptic on every save and delete, played by the shell. */
    private val haptics: Haptics = Haptics(),
    /** A saving that fills a goal jar is a milestone. Null in a graph with no play book. */
    private val jarFilledBy: JarFilledByUseCase? = null,
    /** True while the ledger holds no row, so the first save can be marked as one. */
    private val nothingFiledYet: () -> Boolean = { false },
    /** #207: reads a typed sentence. Null in a graph that binds no agent. */
    private val interpretQuickAdd: InterpretQuickAddUseCase? = null,
    /** Answers a question typed into Quick add. */
    private val answerQuestion: AnswerQuickAddQuestionUseCase = AnswerQuickAddQuestionUseCase(),
    /** #212: on-device speech for Quick add. Null in a graph that binds none. */
    private val speech: SpeechInput? = null,
    /** Finds the sentences clear enough to save as they were said to the tile. Null in a graph with no tile. */
    private val readSpoken: ReadSpokenSentenceUseCase? = null,
    /** Debug builds first: the amount can be typed in any of [Currencies.all]. */
    private val offersCurrencies: Boolean = false,
    /** The last rate saved for a currency, shared with slips and groups. */
    private val getLastRate: GetLastRateUseCase = GetLastRateUseCase(),
    private val recordTransaction: RecordTransactionUseCase,
    private val undoRecord: UndoRecordTransactionUseCase,
    /** The half-typed sheet, kept through Android killing the process. */
    private val savedState: SavedStateHandle = SavedStateHandle(),
    /** #115: a count per row added by hand. */
    private val usageLog: UsageLog = UsageLog.None,
) : ViewModel() {

    /** The first-entry toast's Add another: the shell owns the sheet, so the ask waits here for it. */
    private val addAnother = Channel<Unit>(Channel.CONFLATED)
    val addAnotherAsked: Flow<Unit> = addAnother.receiveAsFlow()

    private var usage: Map<String, Int> = emptyMap()
    private var recents: List<RecentAdd> = emptyList()
    private var lastGroup: RecentGroup? = null

    /** Read on each open, so a group last used over a week ago stops showing even when nothing synced since. */
    private fun freshGroup(): RecentGroup? = lastGroup?.takeIf { now() - it.addedAtEpochMillis <= RECENT_GROUP_MILLIS }

    /** What was typed, for Split a bill. The note names the row in History, so there it is what the bill was for. */
    fun bill(): TypedBill = state.value.let { current ->
        val minor = parseMinor(current.entry.typed, current.currency)?.takeIf { it > 0 }
        TypedBill(
            amount = current.entry.typed.takeIf { minor != null },
            amountShown = minor?.let { formatMinorCompact(it, current.currency) },
            currency = current.currency.code,
            rate = current.rateText.takeIf { !current.currency.isHome && it.isNotEmpty() },
            description = current.memo,
            occurredAtEpochMillis = current.occurredAtEpochMillis,
            categoryId = current.category?.id,
            subCategoryId = current.subCategory?.id,
        )
    }

    /** A spend whose category was since deleted is not offered: it could not be saved as it was. */
    private fun recentChips(): List<RecentAddUiModel> {
        val spending = categories(Direction.Expense)
        return recents.mapNotNull { add ->
            val category = spending.firstOrNull { it.id == add.categoryId } ?: return@mapNotNull null
            RecentAddUiModel("${add.memo ?: category.name} ${add.amount.formatCompact()}", add)
        }
    }

    /** Fills the sheet as that spend was, for now; SAVE still writes it, so a wrong tap costs nothing. */
    fun useRecent(add: RecentAdd) = state.update { current ->
        val spending = categories(Direction.Expense)
        val category = spending.firstOrNull { it.id == add.categoryId } ?: return@update current
        val subs = subCategories().under(category.id)
        current.copy(
            entry = AmountEntry.of(add.amount),
            kind = Direction.Expense,
            categories = spending,
            category = category,
            categorySuggested = false,
            subCategories = subs,
            subCategory = subs.firstOrNull { it.id == add.subCategoryId },
            memo = add.memo,
            currency = home(),
        ).priced()
    }

    private val state = MutableStateFlow(fresh(voice = null))
    val uiState: StateFlow<AddUiState> = state.asStateFlow()

    init {
        restoreDraft()
        viewModelScope.launch {
            categoryUsage.collect { counted ->
                usage = counted
                state.update { it.copy(categoryUsage = counted).let { next -> if (next.changed) next else next.withUsualCategory() } }
            }
        }
        viewModelScope.launch {
            recentAdds.collect { adds ->
                recents = adds
                state.update { it.copy(recents = recentChips()) }
            }
        }
        viewModelScope.launch {
            recentGroup.collect { group ->
                lastGroup = group
                state.update { it.copy(recentGroup = freshGroup()) }
            }
        }
        viewModelScope.launch { state.collect(::keepDraft) }
    }

    private fun restoreDraft() {
        val typed = savedState.get<String>(DRAFT_AMOUNT) ?: return
        val kind = Direction.entries.firstOrNull { it.name == savedState.get<String>(DRAFT_KIND) } ?: Direction.Expense
        val currency = savedState.get<String>(DRAFT_CURRENCY)?.let(Currencies::of) ?: home()
        val category = savedState.get<String>(DRAFT_CATEGORY)?.let { id -> categories(kind).firstOrNull { it.id == id } }
        val subs = subCategories().under(category?.id)
        state.value = fresh().copy(
            entry = AmountEntry(typed, pending = savedState.get<Boolean>(DRAFT_PENDING) ?: false, digits = currency.digits),
            kind = kind,
            categories = categories(kind),
            category = category,
            categorySuggested = category != null && savedState.get<Boolean>(DRAFT_SUGGESTED) == true,
            subCategories = subs,
            subCategory = savedState.get<String>(DRAFT_SUB)?.let { id -> subs.firstOrNull { it.id == id } },
            occurredAtEpochMillis = savedState.get<Long>(DRAFT_TIME),
            memo = savedState.get<String>(DRAFT_MEMO),
            currency = currency,
            rateText = savedState.get<String>(DRAFT_RATE).orEmpty(),
            source = UsageSource.entries.firstOrNull { it.name == savedState.get<String>(DRAFT_SOURCE) },
        ).priced()
    }

    private fun keepDraft(current: AddUiState) {
        if (current.saved || !current.changed) {
            DRAFT_KEYS.forEach { savedState.remove<Any>(it) }
            return
        }
        savedState[DRAFT_AMOUNT] = current.entry.typed
        savedState[DRAFT_PENDING] = current.entry.pending
        savedState[DRAFT_KIND] = current.kind.name
        savedState[DRAFT_CATEGORY] = current.category?.id
        savedState[DRAFT_SUGGESTED] = current.categorySuggested
        savedState[DRAFT_SUB] = current.subCategory?.id
        savedState[DRAFT_TIME] = current.occurredAtEpochMillis
        savedState[DRAFT_MEMO] = current.memo
        savedState[DRAFT_CURRENCY] = current.currency.code
        savedState[DRAFT_RATE] = current.rateText
        savedState[DRAFT_SOURCE] = current.source?.name
    }

    private var listening: Job? = null

    /** From the tile until the first words, or until the person taps the mic: a clear sentence then needs no SAVE. */
    private var savesClearWords = false
    private var opensMic = false

    fun reset() {
        idsBeforeCategories = null
        state.value = fresh()
        loadRate(state.value.currency)
    }

    fun type(entry: AmountEntry) = state.update { it.copy(entry = entry).priced() }

    /**
     * A new currency starts on its own last rate; what was typed as the amount stays. One with no
     * rate saved opens the rate sheet, since nothing can be saved in it without one.
     */
    fun chooseCurrency(currency: Currency) {
        if (!offersCurrencies || currency == state.value.currency) return
        state.update { it.copy(currency = currency, entry = it.entry.withDigits(currency.digits), rateText = "").closing(AddOverlay.Rate).priced() }
        loadRate(currency, askIfNone = true)
    }

    fun typeRate(text: String) = state.update { it.copy(rateText = text).priced() }

    /** The rate typed in its sheet shows live; Cancel puts back the one there was. */
    fun openRate() {
        if (state.value.currency.isHome) return
        rateBefore = state.value.rateText
        state.update { it.copy(overlay = AddOverlay.Rate) }
    }

    fun closeRate(keep: Boolean) = state.update {
        val kept = if (keep) it else it.copy(rateText = rateBefore).priced()
        kept.closing(AddOverlay.Rate)
    }

    /** Closes [overlay] only while it is the one open, so a late close never shuts another sheet. */
    private fun AddUiState.closing(overlay: AddOverlay): AddUiState = if (this.overlay == overlay) copy(overlay = AddOverlay.None) else this

    private var rateBefore: String = ""

    private fun loadRate(currency: Currency, askIfNone: Boolean = false) {
        if (currency.isHome) return
        viewModelScope.launch {
            val last = getLastRate(currency.code)
            if (last == null) {
                if (askIfNone && state.value.currency == currency) openRate()
                return@launch
            }
            state.update { if (it.currency == currency && it.rateText.isEmpty()) it.copy(rateText = last.typedFor(currency.rateUnit)).priced() else it }
        }
    }

    private fun AddUiState.priced(): AddUiState {
        val priced = priceForeignAmount(currency, entry.typed, rateText)
        return copy(foreign = priced, homeLine = priced?.let { currencyCopy().savedAs(it.inHome.format()) })
    }

    /**
     * The chosen category goes with the kind. Income and spending share no category, so keeping
     * one across the switch would file a salary under Groceries without anyone choosing that.
     */
    fun setKind(kind: Direction) = state.update {
        it.copy(
            kind = kind,
            category = null,
            categorySuggested = false,
            categories = categories(kind),
            subCategories = emptyList(),
            subCategory = null,
        ).withUsualCategory()
    }

    /** One tap fewer: an empty sheet opens on the category used most for its kind, shown chosen so a wrong one is one tap to change. */
    private fun AddUiState.withUsualCategory(): AddUiState {
        if ((category != null && !categorySuggested) || pickDeclined) return this
        val usual = categories.filter { (categoryUsage[it.id] ?: 0) > 0 }.maxByOrNull { categoryUsage.getValue(it.id) }
            // Nothing filed yet: the first sheet still opens on a category, so Save is one field away.
            ?: categories.firstOrNull { it.id == STARTER_CATEGORY }.takeIf { kind == Direction.Expense }
            ?: return this
        return copy(category = usual, categorySuggested = true, subCategories = subCategories().under(usual.id), subCategory = null)
    }

    /** The mic carries over: which languages this phone hears does not change between opens. */
    private fun fresh(voice: QuickAddVoice? = state.value.voice) = AddUiState(
        categories = categories(Direction.Expense),
        categoryUsage = usage,
        recents = recentChips(),
        recentGroup = freshGroup(),
        quickAdd = interpretQuickAdd != null,
        voice = voice?.copy(listening = false),
        currency = home(),
        entry = AmountEntry(digits = home().digits),
        offersCurrencies = offersCurrencies,
    ).withUsualCategory()

    /** Every fresh sheet opens on the home currency; another one is picked per entry. */
    private fun home(): Currency = Currencies.of(Home.money.code)

    /**
     * #205: the sheet as Siri or a Shortcut filled it, from a cleared sheet. The amount arrives
     * [AmountEntry.pending], so the first key replaces it, as on Check slip. A category the reader
     * no longer has is left unpicked rather than guessed.
     */
    fun prefill(action: ProposedAction.AddTransaction) {
        state.value = fresh()
        fill(action)
    }

    /** #220: what a sentence read goes into the sheet, and what it did not mention stays. */
    private fun fill(action: ProposedAction.AddTransaction) = state.update { current ->
        val picks = TransactionPicks(current.kind, current.category, current.subCategory, current.occurredAtEpochMillis, current.memo)
        val merged = mergeProposedTransaction(action, picks, categories, subCategories())
        current.copy(
            entry = action.amount?.let(AmountEntry::of) ?: current.entry,
            // A sentence's amount is read as home money (#45), so a heard figure puts the sheet back in home.
            currency = if (action.amount != null) home() else current.currency,
            kind = merged.picks.kind,
            categories = merged.categories,
            category = merged.picks.category,
            categorySuggested = current.categorySuggested && merged.picks.category?.id == current.category?.id,
            subCategories = merged.subCategories,
            subCategory = merged.picks.subCategory,
            occurredAtEpochMillis = merged.picks.occurredAtEpochMillis,
            memo = merged.picks.memo,
            source = action.source ?: current.source,
        ).priced()
    }

    /**
     * #207: a sentence in Burmese, Thai or English. What it adds fills this sheet; what it asks of
     * another screen goes to [AgentInbox], and the shell closes this sheet to open that one. A
     * question is answered in a line under the field (#216). Nothing is saved here: SAVE still does that.
     */
    fun quickAdd(text: String) {
        val interpret = interpretQuickAdd ?: return
        if (text.isBlank() || state.value.reading) return
        state.update { it.copy(reading = true, askText = text, askNote = null) }
        viewModelScope.launch {
            val reading = interpret(text)
            // A sentence that came to nothing stays in the field, so it can be fixed rather than typed again.
            val cameToNothing = reading == QuickAddReading.NotRead || reading == QuickAddReading.NoMatch
            state.update { it.copy(reading = false, askText = if (cameToNothing) text else "") }
            when (reading) {
                is QuickAddReading.Fill -> {
                    fill(reading.action)
                    val missing = reading.missing
                    if (missing.isNotEmpty()) {
                        note(AskNote(AppText.copy.add.notRead("amount" in missing, "category" in missing), problem = true))
                    }
                }

                QuickAddReading.Handed -> Unit

                is QuickAddReading.Question -> answerQuestion(reading.call)?.let { answered ->
                    note(answered.fold(onSuccess = { AskNote(it.words()) }, onFailure = { AskNote(AppText.copy.add.couldNotRead, problem = true) }))
                }

                QuickAddReading.NoMatch -> note(AskNote(AppText.copy.talk.notFound, problem = true))

                QuickAddReading.NotRead -> note(AskNote(AppText.copy.add.couldNotRead, problem = true))
            }
        }
    }

    private fun note(note: AskNote) = state.update { it.copy(askNote = note) }

    /** The last answer goes once the field is typed in again, since it no longer matches what is there. */
    fun typeAsk(text: String) = state.update { it.copy(askText = text, askNote = null) }

    /**
     * #212: asked each time the sheet opens, because a language pack can arrive while the shell
     * lives. Only a phone with no offline recogniser at all shows no mic; any other gets the switch
     * and a line on what it can do.
     */
    fun openVoice() {
        val input = speech ?: return
        if (!state.value.quickAdd) return
        viewModelScope.launch {
            val languages = input.languages()
            val voice = if (!languages.hasRecogniser) {
                null
            } else {
                QuickAddVoice(
                    language = input.preferredLanguage(),
                    heard = languages.heard,
                    downloadable = languages.downloadable,
                    downloading = languages.downloading,
                    online = languages.online,
                )
            }
            state.update { it.copy(voice = voice?.copy(listening = it.voice?.listening == true)) }
            if (opensMic) {
                opensMic = false
                if (voice?.canListen == false) note(AskNote(voice.language.unavailableNote, problem = true))
                startListening()
            }
        }
    }

    /** The quick settings tile: a cleared sheet that listens at once, and saves a clear expense without SAVE. */
    fun sayExpense() {
        if (savesClearWords && state.value.voice?.listening == true) return
        closeVoice()
        reset()
        state.update { it.copy(source = UsageSource.TileSheet) }
        savesClearWords = true
        opensMic = true
        openVoice()
    }

    /** The phone fetches the pack itself. Whatever it answers, the switch then shows the phone as it is. */
    fun downloadVoice() {
        val input = speech ?: return
        val language = state.value.voice?.takeIf { it.canDownload }?.language ?: return
        state.update { current ->
            current.copy(
                voice = current.voice?.let { it.copy(downloadable = it.downloadable - language, downloading = it.downloading + language) },
                askNote = null,
            )
        }
        viewModelScope.launch {
            val result = input.download(language)
            val now = input.languages()
            state.update {
                it.copy(
                    voice = it.voice?.with(now),
                    askNote = if (result == VoiceDownload.Failed) AskNote(AppText.copy.add.voiceDownloadFailed(language.fullName), problem = true) else it.askNote,
                )
            }
        }
    }

    fun chooseVoiceLanguage(language: SpeechLanguage) {
        speech?.rememberLanguage(language)
        state.update { it.copy(voice = it.voice?.copy(language = language)) }
    }

    /** The words land in the field and are read as typed words are. Nothing saves without SAVE. */
    fun listen() {
        savesClearWords = false
        startListening()
    }

    private fun startListening() {
        val input = speech ?: return
        val voice = state.value.voice ?: return
        if (voice.listening || !voice.canListen || state.value.reading) return
        // The voice would leave the phone, so the first time for each language asks before the mic opens.
        if (voice.usesOnline && !input.agreedOnline(voice.language)) {
            state.update { it.copy(overlay = AddOverlay.OnlineAsk(voice.language)) }
            return
        }
        state.update { it.copy(voice = voice.copy(listening = true), askNote = null) }
        listening = viewModelScope.launch {
            val heard = if (voice.usesOnline) input.listenOnline(voice.language) else input.listen(voice.language)
            state.update { it.copy(voice = it.voice?.copy(listening = false)) }
            when (heard) {
                is Heard.Words -> if (!savedAtOnce(heard.text)) quickAdd(heard.text)

                // #216: one line on both phones, so silence never looks like a mic that broke.
                Heard.Nothing -> note(AskNote(AppText.copy.add.didNotCatch, problem = true))

                Heard.NoPermission -> note(AskNote(AppText.copy.add.allowMicrophone, problem = true))

                is Heard.Failed -> note(AskNote(heard.reason, problem = true))
            }
            savesClearWords = false
        }
    }

    private suspend fun savedAtOnce(words: String): Boolean {
        val action = if (savesClearWords) readSpoken?.invoke(words) else null
        if (action == null || state.value.touched) return false
        fill(action)
        // A category this sheet does not offer yet keeps its suggested one, which nobody said.
        if (state.value.category?.id == action.categoryId) {
            state.update { it.copy(source = UsageSource.Tile) }
            save()
        }
        return true
    }

    /** Yes to [AddUiState.askingOnline]: kept for that language on this phone, and the mic opens. */
    fun agreeOnline() {
        val language = state.value.askingOnline ?: return
        speech?.agreeOnline(language)
        state.update { it.copy(overlay = AddOverlay.None) }
        startListening()
    }

    /** Type instead: nothing is kept, so the next tap on the mic asks again. */
    fun dismissOnlineAsk() = state.update { if (it.askingOnline != null) it.copy(overlay = AddOverlay.None) else it }

    /** The mic tapped again: stop listening and read what was said. */
    fun stopListening() {
        speech?.stop()
    }

    /** The sheet closed: drop whatever was being heard, so nothing fills a sheet nobody sees. */
    fun closeVoice() {
        listening?.cancel()
        listening = null
        savesClearWords = false
        opensMic = false
        state.update { current ->
            val closed = current.copy(voice = current.voice?.copy(listening = false))
            if (current.askingOnline != null) closed.copy(overlay = AddOverlay.None) else closed
        }
    }

    /** The tile's words save by themselves, so it stops hearing once nobody can see what it heard. */
    fun leftTheScreen() {
        if (savesClearWords) closeVoice()
    }

    /**
     * Tapping the chosen chip again clears it, so a mis-tap is undone where it was made. Any pick
     * clears the sub-category: it belongs to one parent (p34). The table is read on each pick, as
     * the categories are on each switch, because this holder lives as long as the shell.
     */
    fun choose(category: Category) = state.update {
        // A tap on the app's pick keeps it: the reader wanted that one. A second tap takes it off.
        val chosen = if (it.category?.id == category.id && !it.categorySuggested) null else category
        it.copy(category = chosen, categorySuggested = false, pickDeclined = it.pickDeclined || chosen == null, subCategories = subCategories().under(chosen?.id), subCategory = null)
    }

    /** The category ids the sheet had when it left for Categories, so one made there can be picked on return. */
    private var idsBeforeCategories: Set<String>? = null

    /** The sheet steps aside for the Categories screens; what was typed stays. */
    fun leaveForCategories() {
        idsBeforeCategories = categories(state.value.kind).map { it.id }.toSet()
    }

    /**
     * Back from Categories: the list is read again, so names, icons and order are current. A
     * category made there is picked; a chosen one that was deleted is dropped with its sub-category.
     */
    fun backFromCategories() {
        val before = idsBeforeCategories ?: return
        idsBeforeCategories = null
        state.update { current ->
            val now = categories(current.kind)
            val made = now.lastOrNull { it.id !in before }
            val chosen = made ?: current.category?.let { kept -> now.firstOrNull { it.id == kept.id } }
            val subs = subCategories().under(chosen?.id)
            current.copy(
                categories = now,
                category = chosen,
                categorySuggested = current.categorySuggested && chosen?.id == current.category?.id,
                subCategories = subs,
                subCategory = current.subCategory?.takeIf { sub -> chosen?.id == current.category?.id && subs.any { it.id == sub.id } },
            )
        }
    }

    /** Optional, so a second tap takes it off again (#111). */
    fun chooseSubCategory(subCategory: SubCategory) = state.update {
        it.copy(subCategory = if (it.subCategory == subCategory) null else subCategory)
    }

    /** Income or spending from earlier, typed in now. */
    fun setTime(epochMillis: Long) = state.update { it.copy(occurredAtEpochMillis = epochMillis) }

    fun openMemo() = state.update { it.copy(overlay = AddOverlay.Memo) }

    fun closeMemo() = state.update { it.closing(AddOverlay.Memo) }

    /** Takes the note and closes its sheet. A blank note is no note, as on Edit purchase. */
    fun setMemo(memo: String) = state.update { it.copy(memo = memo.trim().ifEmpty { null }).closing(AddOverlay.Memo) }

    /**
     * Writes the row, then says so. Nothing is written without an amount and a category (FR-14): the
     * key stays lit, so a tap without them only sets [AddUiState.triedSave] and the sheet says why.
     *
     * [AddUiState.saving] is set before the launch, not inside it, so a second tap in the same frame
     * finds it already true rather than writing the row twice.
     *
     * A write that throws is left to throw. Every reason it could — a missing category row, a
     * duplicate id — is a bug in this app rather than something the person saving can act on, and
     * the repository's other failures are all disk failures the app cannot honestly recover from.
     */
    fun save() {
        val current = state.value
        if (current.saving) return
        // Read again by id: a category renamed while chosen keeps its new name, a deleted one is unpicked.
        val live = Direction.entries.flatMap(categories)
        val category = current.category?.let { chosen -> live.firstOrNull { it.id == chosen.id } }
        if (category != current.category) state.update { it.copy(category = category, categories = categories(current.kind)) }
        if (current.missing != null || category == null) {
            // SAVE stays lit, so a tap too early is answered with what is missing. A missing rate
            // is answered with the sheet that takes it, once the amount and category are there.
            val askRate = current.needsRate && !current.entry.isEmpty && category != null
            state.update { it.copy(triedSave = true) }
            if (askRate) openRate()
            return
        }

        val foreign = current.foreign?.takeUnless { current.currency.isHome }
        val amount = foreign?.inHome ?: current.entry.toSatang()
        state.update { it.copy(saving = true) }
        viewModelScope.launch {
            val direction = current.kind.filedUnder(category)
            // Asked before the write: afterwards the jar already reads as full.
            val filled = jarFilledBy?.invoke(direction, category.id, amount)
            val first = nothingFiledYet()
            val rowId = recordTransaction(
                TransactionDraft(
                    amount = amount,
                    direction = direction,
                    categoryId = category.id,
                    subCategoryId = current.subCategory?.id,
                    source = if (current.source == UsageSource.GeminiSheet) TransactionSource.Gemini else TransactionSource.Manual,
                    occurredAtEpochMillis = current.occurredAtEpochMillis,
                    memo = current.memo,
                    foreign = foreign,
                ),
            )
            // formatCompact, not format: the design's line is `Saved ฿485 · Food & drink`, and
            // `฿485.00` in a sentence reads as a machine reporting rather than a receipt.
            if (filled != null || first) haptics.milestone() else haptics.saved()
            usageLog.log(UsageEvent.ExpenseAdded, current.source?.let { mapOf(UsageKey.Source to it) }.orEmpty())
            // Nobody looked before the tile saved, so its line always has Undo, and the day when that is not today.
            val unseen = current.source == UsageSource.Tile
            toasts.show(
                if (filled != null) {
                    ToastMessage(
                        text = AppText.copy.add.jarFull(filled.name),
                        tone = ToastTone.Milestone,
                        action = if (unseen) toasts.undo { undoRecord(rowId) } else null,
                        celebration = Celebration.JarFull(filled.name, filled.target),
                    )
                } else if (first && !unseen) {
                    val text = AppText.copy.add
                    ToastMessage(
                        text = text.firstSaved(amount.formatCompact(), category.name),
                        tone = ToastTone.Milestone,
                        action = ToastAction(text.addAnother) { addAnother.send(Unit) },
                    )
                } else {
                    val day = current.occurredAtEpochMillis?.takeIf { unseen }?.dateIn(HomeTime)?.dayLabel()
                    val saved = AppText.copy.add.saved(amount.formatCompact(), category.name)
                    ToastMessage(listOfNotNull(saved, day).joinToString(Separators.DOT), action = toasts.undo { undoRecord(rowId) })
                },
            )
            state.update { it.copy(saving = false, saved = true) }
        }
    }

    private companion object {
        const val DRAFT_AMOUNT = "add.amount"
        const val DRAFT_PENDING = "add.pending"
        const val DRAFT_KIND = "add.kind"
        const val DRAFT_CATEGORY = "add.category"
        const val DRAFT_SUGGESTED = "add.suggested"
        const val DRAFT_SUB = "add.sub"
        const val DRAFT_TIME = "add.time"
        const val DRAFT_MEMO = "add.memo"
        const val DRAFT_CURRENCY = "add.currency"
        const val DRAFT_RATE = "add.rate"
        const val DRAFT_SOURCE = "add.source"
        val DRAFT_KEYS = listOf(DRAFT_AMOUNT, DRAFT_PENDING, DRAFT_KIND, DRAFT_CATEGORY, DRAFT_SUGGESTED, DRAFT_SUB, DRAFT_TIME, DRAFT_MEMO, DRAFT_CURRENCY, DRAFT_RATE, DRAFT_SOURCE)
    }
}

private const val STARTER_CATEGORY = "food"
