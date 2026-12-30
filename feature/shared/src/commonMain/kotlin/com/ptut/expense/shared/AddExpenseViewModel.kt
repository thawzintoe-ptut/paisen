package com.ptut.expense.shared

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ptut.expense.domain.Category
import com.ptut.expense.domain.Home
import com.ptut.expense.domain.SUBSCRIPTION_STOP_MILLIS
import com.ptut.expense.domain.Separators
import com.ptut.expense.domain.SubCategory
import com.ptut.expense.domain.runSuspendCatching
import com.ptut.expense.domain.shared.Currencies
import com.ptut.expense.domain.shared.Currency
import com.ptut.expense.domain.shared.ExpenseStart
import com.ptut.expense.domain.shared.GetLastGroupRateUseCase
import com.ptut.expense.domain.shared.LoadExpenseDraftUseCase
import com.ptut.expense.domain.shared.ObserveSharedSnapshotUseCase
import com.ptut.expense.domain.shared.QuickSplit
import com.ptut.expense.domain.shared.RemoveSharedExpenseUseCase
import com.ptut.expense.domain.shared.RestoreSharedExpenseUseCase
import com.ptut.expense.domain.shared.SaveExpenseResult
import com.ptut.expense.domain.shared.SaveSharedExpenseUseCase
import com.ptut.expense.domain.shared.SharedExpenseInput
import com.ptut.expense.domain.shared.SharedGroup
import com.ptut.expense.domain.shared.SharedSnapshot
import com.ptut.expense.domain.shared.SharedTextLimits
import com.ptut.expense.domain.shared.SplitMember
import com.ptut.expense.domain.shared.SplitMode
import com.ptut.expense.domain.shared.formatMinorCompact
import com.ptut.expense.domain.shared.money
import com.ptut.expense.domain.shared.splitMembersFor
import com.ptut.expense.locale.AppText
import com.ptut.expense.ui.Haptics
import com.ptut.expense.ui.ToastMessage
import com.ptut.expense.ui.ToastMessages
import com.ptut.expense.ui.ToastTone
import com.ptut.expense.ui.inTableLanguage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * #183's Add expense and #138's Split options, one holder for both: the split is part of the
 * expense being written, and DONE only hands it back. Nothing is stored until SAVE EXPENSE.
 */
class AddExpenseViewModel(
    private val groupId: String,
    private val expenseId: String?,
    /** The spending categories as they change: this form waits underneath while the reader makes or edits one. */
    private val categories: Flow<List<Category>>,
    observeSnapshot: ObserveSharedSnapshotUseCase,
    private val loadDraft: LoadExpenseDraftUseCase,
    private val getLastRate: GetLastGroupRateUseCase,
    private val saveExpense: SaveSharedExpenseUseCase,
    private val removeExpense: RemoveSharedExpenseUseCase,
    private val restoreExpense: RestoreSharedExpenseUseCase,
    /** #186: a purchase from History, shared from its detail screen. */
    private val transactionId: String? = null,
    /** #197: the same word and haptic a v1 save gives. Null in a screen test's graph. */
    private val toasts: ToastMessages? = null,
    private val haptics: Haptics? = null,
    /** #206: what a new expense opens with. */
    private val prefill: ExpensePrefill = ExpensePrefill(),
    /** The half-typed expense, kept through Android killing the process. */
    private val savedState: SavedStateHandle = SavedStateHandle(),
    private val subCategories: Flow<List<SubCategory>> = flowOf(emptyList()),
    /** How often each category was filed, so the chips lead with the usual ones as on the Add sheet. */
    categoryUsage: Flow<Map<String, Int>> = flowOf(emptyMap()),
) : ViewModel() {

    private val snapshot = observeSnapshot()

    private val form = MutableStateFlow(ExpenseForm())

    private val mapper = combine(categories, subCategories, categoryUsage) { all, subs, usage ->
        AddExpenseUiMapper(all, isEdit = expenseId != null, subCategories = subs, categoryUsage = usage)
    }

    /** The form as it opened, so a close can tell whether anything would be lost (#214). */
    private val opened = MutableStateFlow<ExpenseForm?>(null)

    /**
     * The version an edit opened on, so a save sees another phone's change or removal first. Kept
     * with the draft: after process death the restored form must still be checked against it.
     */
    private var base: String?
        get() = savedState.get<String>(key(BASE))
        set(value) {
            savedState[key(BASE)] = value
        }

    private val saved = MutableStateFlow(false)

    /** True once the expense is saved; the shell leaves on this. */
    val isSaved: StateFlow<Boolean> = saved.asStateFlow()

    /** Set before [isSaved]: the purchase this was split from is gone, because someone else paid it. */
    var leftHistory: Boolean = false
        private set

    /** Set once the reader goes from the chips to Categories, so a category made there is picked. */
    private var wentToCategories = false

    init {
        viewModelScope.launch {
            load()
            // A bill carried over was typed by hand, so all of it counts as something to lose.
            opened.value = if (prefill.carriedOver) ExpenseForm() else form.value.content
            restoreDraft()
            combine(form, saved) { form, done -> form.content.takeUnless { done || it == opened.value } }.collect(::keepDraft)
        }
        viewModelScope.launch { followCategories() }
        viewModelScope.launch { followSubCategories() }
    }

    private fun key(field: String) = "expense.$groupId.${expenseId ?: transactionId ?: "new"}.$field"

    /** After [load], so the loaded expense or prefill never overwrites what was typed. */
    private fun restoreDraft() {
        val description = savedState.get<String>(key(DESCRIPTION)) ?: return
        form.update { current ->
            val restored = current.copy(
                description = description,
                note = savedState.get<String>(key(NOTE)).orEmpty(),
                categoryId = if (current.categoryLocked) current.categoryId else savedState.get<String>(key(CATEGORY)),
                subCategoryId = if (current.categoryLocked) current.subCategoryId else savedState.get<String>(key(SUB)),
                rateText = savedState.get<String>(key(RATE)).orEmpty(),
                payerMemberId = if (current.payerLocked) current.payerMemberId else savedState.get<String>(key(PAYER)) ?: current.payerMemberId,
                splitMode = SplitMode.entries.firstOrNull { it.name == savedState.get<String>(key(MODE)) } ?: current.splitMode,
                weightTexts = savedState.get<String>(key(WEIGHTS)).orEmpty().split(';').filter { '=' in it }
                    .associate { it.substringBefore('=') to it.substringAfter('=') },
            )
            if (current.locked) {
                restored
            } else {
                restored.copy(
                    amountText = savedState.get<String>(key(AMOUNT)).orEmpty(),
                    currency = savedState.get<String>(key(CURRENCY))?.let(Currencies::of) ?: current.currency,
                    occurredAtEpochMillis = savedState.get<Long>(key(TIME)),
                )
            }
        }
    }

    private fun keepDraft(form: ExpenseForm?) {
        if (form == null) {
            FIELDS.forEach { savedState.remove<Any>(key(it)) }
            return
        }
        savedState[key(DESCRIPTION)] = form.description
        savedState[key(NOTE)] = form.note
        savedState[key(CATEGORY)] = form.categoryId
        savedState[key(SUB)] = form.subCategoryId
        savedState[key(RATE)] = form.rateText
        savedState[key(MODE)] = form.splitMode.name
        savedState[key(WEIGHTS)] = form.weightTexts.entries.joinToString(";") { "${it.key}=${it.value}" }
        savedState[key(AMOUNT)] = form.amountText
        savedState[key(CURRENCY)] = form.currency.code
        savedState[key(TIME)] = form.occurredAtEpochMillis
        savedState[key(PAYER)] = form.payerMemberId
    }

    val uiState: StateFlow<AddExpenseUiState> = combine(snapshot, form, opened, mapper) { snapshot, form, opened, mapper ->
        val group = snapshot.group(groupId) ?: return@combine if (snapshot.read) AddExpenseUiState.Missing else AddExpenseUiState.Loading
        mapper.ready(group, form, membersOf(snapshot, group, form.splitMode), everyoneIn(snapshot, group)).copy(changed = opened != null && form.content != opened)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(SUBSCRIPTION_STOP_MILLIS), AddExpenseUiState.Loading)

    /** An edit starts from the latest version; a new expense from You paying, split equally (#183). */
    private suspend fun load() {
        when (val start = loadDraft(groupId, expenseId, transactionId) ?: return) {
            is ExpenseStart.FromTransaction -> {
                form.value = ExpenseForm.fromSeed(start.seed, start.group, categories.first()).let {
                    it.copy(description = prefill.description ?: it.description, note = prefill.note ?: it.note)
                }
                if (form.value.currency.code != start.group.currency) prefillRate(form.value.currency, start.group)
            }

            is ExpenseStart.New -> openNew(start.group, categories.first())

            is ExpenseStart.Existing -> {
                // Removed on another phone before this opened: the form shows what it was, and a save brings it back.
                if (start.expense.removed) toasts?.show(ToastMessage(text = AppText.copy.shared.expense.openedRemoved, tone = ToastTone.Deleted))
                // A draft restored after process death keeps the version it was typed on.
                base = base.takeIf { savedState.contains(key(DESCRIPTION)) } ?: start.expense.versionId
                form.value = ExpenseForm.fromExisting(start.expense, linked = start.linked)
            }
        }
    }

    private fun openNew(group: SharedGroup, categories: List<Category>) {
        val currency = prefill.currency?.let(Currencies::of) ?: group.money
        val category = categories.firstOrNull { it.id == prefill.categoryId }
        val foreign = currency.code != group.currency
        form.update {
            it.copy(
                currency = currency,
                payerMemberId = prefill.payerMemberId?.takeIf { id -> group.activeMembers.any { it.id == id } } ?: group.meMemberId,
                categoryId = (category ?: categories.firstOrNull())?.id,
                subCategoryId = prefill.subCategoryId.takeIf { category != null },
                amountText = prefill.amount ?: it.amountText,
                rateText = prefill.rate.takeIf { foreign && group.currency == Home.money.code }.orEmpty(),
                description = prefill.description?.take(SharedTextLimits.DESCRIPTION) ?: it.description,
                note = prefill.note?.take(SharedTextLimits.NOTE) ?: it.note,
                occurredAtEpochMillis = prefill.occurredAtEpochMillis,
                loaded = true,
            )
        }
        if (foreign) prefillRate(currency, group)
    }

    /** The form as another group's Split a bill opens with it. Who paid and the split stay behind: the people differ. */
    fun carried(): ExpensePrefill {
        val current = form.value
        val rateIntoHome = snapshot.value.group(groupId)?.currency == Home.money.code
        return ExpensePrefill(
            amount = current.amountText.ifEmpty { null },
            description = current.description.trim().ifEmpty { null },
            // A purchase from History loses nothing by closing, so it does not ask.
            currency = current.currency.code.takeUnless { current.locked },
            occurredAtEpochMillis = current.occurredAtEpochMillis,
            categoryId = current.categoryId,
            subCategoryId = current.subCategoryId,
            note = current.note.trim().ifEmpty { null },
            rate = current.rateText.takeIf { rateIntoHome && it.isNotEmpty() },
        )
    }

    /** "฿1,180", or null while no amount is typed. */
    fun amountShown(): String? = form.value.let { form -> form.amountMinor()?.takeIf { it > 0 }?.let { formatMinorCompact(it, form.currency) } }

    fun setAmount(text: String) = unlocked { it.copy(amountText = cleanAmount(text, it.currency)) }

    fun setRate(text: String) = form.update { it.copy(rateText = cleanDecimal(text)) }

    /** #181: a new currency keeps the split mode, clears Exact amounts, and pre-fills the last rate used. */
    fun setCurrency(currency: Currency) {
        if (form.value.locked) return
        form.update {
            it.copy(
                currency = currency,
                // THB 12.50 becomes JPY 12: an amount with more decimals than the money has would not parse.
                amountText = cleanAmount(it.amountText, currency),
                rateText = "",
                weightTexts = if (it.splitMode == SplitMode.Exact) emptyMap() else it.weightTexts,
                leftModes = it.leftModes - SplitMode.Exact,
            )
        }
        val group = snapshot.value.group(groupId) ?: return
        if (currency.code == group.currency) return
        prefillRate(currency, group)
    }

    /** The last rate saved from [currency] into this group's money, while the field is still empty. */
    private fun prefillRate(currency: Currency, group: SharedGroup) {
        viewModelScope.launch {
            val last = getLastRate(currency.code, into = group.currency) ?: return@launch
            form.update { if (it.currency == currency && it.rateText.isEmpty()) it.copy(rateText = last.typedFor(currency.rateUnit)) else it }
        }
    }

    fun setDescription(text: String) = form.update { it.copy(description = text.take(SharedTextLimits.DESCRIPTION)) }

    fun setNote(text: String) = form.update { it.copy(note = text.take(SharedTextLimits.NOTE)) }

    fun setTime(epochMillis: Long) = unlocked { it.copy(occurredAtEpochMillis = epochMillis) }

    fun setCategory(id: String) = form.update { if (it.categoryLocked) it else it.filedUnder(id) }

    /** Optional, so a second tap takes it off again (#111). */
    fun setSubCategory(id: String) = form.update { it.copy(subCategoryId = id.takeIf { picked -> picked != it.subCategoryId }) }

    fun leaveForCategories() {
        wentToCategories = true
    }

    /**
     * A category made in Categories is picked, and a chosen one deleted there is dropped, so Save asks
     * again. An id this phone never held is another member's own category, and stays on their bill.
     */
    private suspend fun followCategories() {
        val seen = mutableSetOf<String>()
        categories.collect { all ->
            val now = all.map { it.id }
            val made = now.lastOrNull { it !in seen }.takeIf { wentToCategories }
            form.update {
                when {
                    it.categoryLocked -> it
                    made != null -> it.filedUnder(made)
                    it.categoryId in seen && it.categoryId !in now -> it.filedUnder(null)
                    else -> it
                }
            }
            seen += now
        }
    }

    private suspend fun followSubCategories() {
        var before = emptySet<String>()
        subCategories.collect { all ->
            val now = all.mapTo(mutableSetOf()) { it.id }
            form.update { if (it.subCategoryId in before - now) it.copy(subCategoryId = null) else it }
            before = now
        }
    }

    fun setPayer(memberId: String) = form.update { if (it.payerLocked) it else it.copy(payerMemberId = memberId) }

    /** A row in the sheet: payer and split change together. A locked payer stays (#186). */
    fun setQuickSplit(payerId: String, choice: QuickSplit) {
        val members = currentMembers() ?: return
        form.update { if (it.payerLocked && it.payerMemberId != payerId) it else it.withQuick(payerId, choice, members) }
    }

    /** A payer chip: Owed the full amount moves with the payer, any other split keeps its parts. */
    fun setQuickPayer(payerId: String) {
        val current = snapshot.value
        val group = current.group(groupId) ?: return
        val members = membersOf(current, group, form.value.splitMode)
        form.update {
            when {
                it.payerLocked -> it

                // With three or more the faces say who is in, and a new payer leaves them as they are.
                members.size == 2 && it.quickIn(group, members) == QuickSplit.OwedInFull -> it.withQuick(payerId, QuickSplit.OwedInFull, members)

                else -> it.copy(payerMemberId = payerId)
            }
        }
    }

    /** A tap on a face: the bill is split equally between those left in, and the last one stays. */
    fun setIncluded(memberId: String, included: Boolean) {
        val current = snapshot.value
        val group = current.group(groupId) ?: return
        val everyone = membersOf(current, group, SplitMode.Equally).mapTo(mutableSetOf()) { it.id }
        form.update {
            val among = it.equalAmong(group, membersOf(current, group, it.splitMode)) ?: return@update it
            it.withEqualSplit(if (included) among + memberId else among - memberId, everyone)
        }
    }

    /** A mode on the card: Equally keeps who is out, and the others open Split options for their parts. */
    fun pickMode(mode: SplitMode) {
        val current = snapshot.value
        val group = current.group(groupId) ?: return
        if (mode != SplitMode.Equally) {
            setSplitMode(mode)
            openSplit(true)
            return
        }
        form.update {
            val equalAlready = it.equalAmong(group, membersOf(current, group, it.splitMode)) != null
            if (equalAlready) it else it.backToEqual(group, everyoneIn(current, group))
        }
    }

    private fun currentMembers(): List<SplitMember>? {
        val current = snapshot.value
        return current.group(groupId)?.let { membersOf(current, it, form.value.splitMode) }
    }

    private fun unlocked(change: (ExpenseForm) -> ExpenseForm) = form.update { if (it.locked) it else change(it) }

    fun openSplit(open: Boolean) = form.update { (if (open) it else it.withoutEmptyMode()).copy(splitOpen = open) }

    fun setSplitMode(mode: SplitMode) = form.update { it.inMode(mode) }

    fun setWeight(memberId: String, text: String) =
        form.update { it.copy(weightTexts = it.weightTexts + (memberId to cleanDecimal(text).take(MAX_WEIGHT_CHARS)), lastEdited = memberId) }

    /** p29's GIVE TO: whatever is left goes on the field edited last. */
    fun giveLeftToLastEdited() {
        val state = uiState.value as? AddExpenseUiState.Ready ?: return
        val target = state.form.lastEdited ?: return
        val current = snapshot.value
        val group = current.group(groupId) ?: return
        val check = state.form.checkIn(group, membersOf(current, group, state.form.splitMode)) ?: return
        val given = state.form.weightOf(target) + check.left
        form.update { it.copy(weightTexts = it.weightTexts + (target to it.weightText(given))) }
    }

    fun save(onSaved: () -> Unit = {}) {
        val state = uiState.value as? AddExpenseUiState.Ready ?: return
        // The form, not uiState: uiState catches up a frame later, and the second tap comes sooner.
        if (!state.canSave || form.value.saving) return
        val form = state.form
        val group = snapshot.value.group(groupId) ?: return
        // Worked out before Save goes dark, so nothing below can leave it dark with no hint.
        val amount = form.amountMinor() ?: return
        val payer = form.payerMemberId ?: group.meMemberId ?: return
        val input = SharedExpenseInput(
            expenseId = expenseId,
            groupId = groupId,
            description = form.description,
            // Every member reads the title, so an installed category goes in as its English name, not this phone's language.
            categoryName = state.categories.firstOrNull { it.id == form.categoryId }?.inTableLanguage()?.name,
            occurredAtEpochMillis = form.occurredAtEpochMillis,
            categoryId = form.categoryId,
            subCategoryId = form.subCategoryId,
            note = form.note,
            currency = form.currency.code,
            amountMinor = amount,
            rate = form.rateIn(group),
            payerMemberId = payer,
            splitMode = form.splitMode,
            weights = form.weightsIn(group),
            linkTransactionId = transactionId,
            baseVersionId = base,
        )
        this.form.update { it.copy(saving = true) }
        viewModelScope.launch {
            val text = AppText.copy.shared.expense
            when (val result = saveExpense(input)) {
                is SaveExpenseResult.Changed -> {
                    // Said once: the next Save writes this form over what the other phone did.
                    base = result.latestVersionId
                    this@AddExpenseViewModel.form.update { it.copy(saving = false) }
                    toasts?.show(ToastMessage(text = if (result.removed) text.removedElsewhere else text.changedElsewhere, tone = ToastTone.Error))
                }

                SaveExpenseResult.Failed -> {
                    // As Record payment (#76): Save comes back and the form keeps what was typed.
                    this@AddExpenseViewModel.form.update { it.copy(saving = false) }
                    toasts?.show(ToastMessage(text = text.didntSave, tone = ToastTone.Error))
                }

                SaveExpenseResult.TooManyPeople -> {
                    this@AddExpenseViewModel.form.update { it.copy(saving = false) }
                    toasts?.show(ToastMessage(text = text.tooManyPeople(SharedTextLimits.SHARES), tone = ToastTone.Error))
                }

                is SaveExpenseResult.Saved -> {
                    haptics?.saved()
                    val removeExpense = removeExpense
                    // A purchase shared from History was there before this save, so Undo leaves it.
                    val wroteOwnRow = transactionId == null
                    leftHistory = result.leftHistory != null
                    // "Added Dinner · you are owed ฿320": the result line's meaning, said once more.
                    toasts?.show(
                        ToastMessage(
                            text = if (expenseId != null) {
                                text.updated
                            } else {
                                listOfNotNull(text.added(result.title), group.name, state.meaning).joinToString(Separators.DOT)
                            },
                            // #66: Undo takes back only a new expense; an edit has no version to step back to here.
                            action = if (expenseId == null) toasts.undo { removeExpense.undoNew(result.expenseId, wroteOwnRow, result.leftHistory) } else null,
                        ),
                    )
                    saved.value = true
                    onSaved()
                }
            }
        }
    }

    private var removing = false

    /** D8: a removal adds a log entry; your own transaction, if any, stays in History. */
    fun remove(onRemoved: () -> Unit) {
        val id = expenseId ?: return
        val name = (uiState.value as? AddExpenseUiState.Ready)?.form?.description?.trim().orEmpty()
        val restoreExpense = restoreExpense
        if (removing) return
        removing = true
        viewModelScope.launch {
            if (runSuspendCatching { removeExpense(id) }.isFailure) {
                toasts?.show(ToastMessage(text = AppText.copy.common.notDone, tone = ToastTone.Error))
                removing = false
                return@launch
            }
            haptics?.deleted()
            // #197: the shell runs the Undo, because this screen closes as soon as it is removed.
            toasts?.show(
                ToastMessage(
                    text = AppText.copy.shared.expense.removed(name),
                    tone = ToastTone.Deleted,
                    action = toasts.undo { restoreExpense(id) },
                ),
            )
            onRemoved()
        }
    }

    private fun membersOf(snapshot: SharedSnapshot, group: SharedGroup, mode: SplitMode): List<SplitMember> = snapshot.splitMembersFor(group, mode, expenseId)

    /** Who could be in the split: Shares covers everyone still in the group, and anyone with a part already. */
    private fun everyoneIn(snapshot: SharedSnapshot, group: SharedGroup): List<SplitMember> = membersOf(snapshot, group, SplitMode.Shares)

    private companion object {
        const val DESCRIPTION = "description"
        const val NOTE = "note"
        const val CATEGORY = "category"
        const val SUB = "sub"
        const val RATE = "rate"
        const val MODE = "mode"
        const val WEIGHTS = "weights"
        const val AMOUNT = "amount"
        const val CURRENCY = "currency"
        const val TIME = "time"
        const val PAYER = "payer"
        const val BASE = "base"
        val FIELDS = listOf(DESCRIPTION, NOTE, CATEGORY, SUB, RATE, MODE, WEIGHTS, AMOUNT, CURRENCY, TIME, PAYER)
    }
}

/** "1234567890123.45": the longest amount an Exact field takes, and plenty of shares. */
private const val MAX_WEIGHT_CHARS = 16
