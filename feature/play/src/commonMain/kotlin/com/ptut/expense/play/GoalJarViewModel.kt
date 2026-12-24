package com.ptut.expense.play

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ptut.expense.domain.Category
import com.ptut.expense.domain.Direction
import com.ptut.expense.domain.Home
import com.ptut.expense.domain.MoneyParts
import com.ptut.expense.domain.SUBSCRIPTION_STOP_MILLIS
import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.dayLabel
import com.ptut.expense.domain.formatCompact
import com.ptut.expense.domain.formatCompactParts
import com.ptut.expense.domain.ledger.UndoRecordTransactionUseCase
import com.ptut.expense.domain.longName
import com.ptut.expense.domain.minorPerWhole
import com.ptut.expense.domain.play.ArchiveGoalUseCase
import com.ptut.expense.domain.play.CASH_ACCOUNT
import com.ptut.expense.domain.play.ChooseJarAccountUseCase
import com.ptut.expense.domain.play.DepositSource
import com.ptut.expense.domain.play.GoalDeposit
import com.ptut.expense.domain.play.GoalJarState
import com.ptut.expense.domain.play.ObserveGoalJarUseCase
import com.ptut.expense.domain.play.PERCENT
import com.ptut.expense.domain.play.PutBackDepositUseCase
import com.ptut.expense.domain.play.PutMoneyInUseCase
import com.ptut.expense.domain.play.RemoveSaidDepositUseCase
import com.ptut.expense.domain.play.SAVINGS_CATEGORY
import com.ptut.expense.domain.play.SaveGoalUseCase
import com.ptut.expense.domain.play.depositChoices
import com.ptut.expense.domain.runSuspendCatching
import com.ptut.expense.domain.shared.Currencies
import com.ptut.expense.domain.shared.typedText
import com.ptut.expense.locale.AppText
import com.ptut.expense.locale.inWesternDigits
import com.ptut.expense.ui.AmountEntry
import com.ptut.expense.ui.Celebration
import com.ptut.expense.ui.Haptics
import com.ptut.expense.ui.ToastMessage
import com.ptut.expense.ui.ToastMessages
import com.ptut.expense.ui.ToastTone
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** J03's amount chips: [label] says where the amount comes from. */
data class DepositChoiceUiModel(val amount: Satang, val label: String, val selected: Boolean)

/** A saving category the jar can fill from. */
data class FillChoiceUiModel(val id: String, val name: String, val selected: Boolean)

/** J02's "Money in the jar" rows. */

/** [remove] is set only on a deposit the reader said they made: a slip proved the rest moved. */
data class DepositRowUiModel(val id: String, val name: String, val meta: String, val amount: String, val fromSlip: Boolean, val remove: String? = null, val removeLabel: String? = null)

/** The sheet over the jar: J03's amount and what saving it does. */
sealed interface JarSheetUiModel {
    data class PutMoneyIn(
        val title: String,
        val amount: MoneyParts,
        val choices: List<DepositChoiceUiModel>,
        val steps: List<String>,
        /** Null for a reader who keeps cash: there is no bank app to open. */
        val openBank: String?,
        val moved: String,
    ) : JarSheetUiModel

    /** J04: asked once, before the first Put money in; [use] is on once something is picked. */
    data class WhereSave(
        val title: String,
        val body: String,
        val accounts: List<AccountChoiceUiModel>,
        val cash: AccountChoiceUiModel,
        val note: String,
        val use: String,
        val canUse: Boolean,
    ) : JarSheetUiModel
}

/** A J04 row: an account from the reader's slips, or cash. */
data class AccountChoiceUiModel(val id: String, val title: String, val sub: String?, val selected: Boolean)

sealed interface GoalJarUiState {
    /** A new jar, or an old one's name and amount being changed. */
    data class Editing(
        val title: String,
        val nameLabel: String,
        val name: String,
        val targetLabel: String,
        val target: String,
        val symbol: String,
        val save: String,
        val canSave: Boolean,
        val noMoney: String,
        val fillFromLabel: String = "",
        val fillFrom: List<FillChoiceUiModel> = emptyList(),
    ) : GoalJarUiState

    data class Jar(
        val title: String,
        val edit: String,
        /** What the jar holds, drawn as a rolling hero amount. */
        val saved: MoneyParts,
        val percent: String,
        val savedOf: String,
        val fraction: Float,
        val label: String,
        /** "฿4,600 to go. Save ฿330 a week and you're there by March." */
        val plan: String,
        val putIn: String,
        val savesTo: String?,
        val change: String,
        val depositsTitle: String,
        val deposits: List<DepositRowUiModel>,
        val empty: String,
        val footer: String,
        val archive: String,
        val sheet: JarSheetUiModel?,
        val archiveAsk: String = AppText.copy.play.extras.jarArchiveAsk,
        val archiveBody: String = AppText.copy.play.extras.jarArchiveBody,
        val keep: String = AppText.copy.common.keepIt,
    ) : GoalJarUiState

    /** Put away, or never there. */
    data object Missing : GoalJarUiState
}

/**
 * J02 to J04: a jar that holds only money that really moved. The reader picks an amount, moves it in K
 * PLUS or says they did; the slip, or their word, fills the jar. No money moves through the app.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class GoalJarViewModel(
    goalId: String?,
    name: String?,
    target: String?,
    private val observeJar: ObserveGoalJarUseCase,
    private val saveGoal: SaveGoalUseCase,
    private val archiveGoal: ArchiveGoalUseCase,
    private val putMoneyIn: PutMoneyInUseCase? = null,
    private val undoRecord: UndoRecordTransactionUseCase? = null,
    private val removeSaidDeposit: RemoveSaidDepositUseCase? = null,
    /** In the app's language; the saving ones are offered under Fill from and name the jar's category. */
    categories: Flow<List<Category>> = flowOf(Category.seed()),
    /** Opened with Put money in showing, from Today's button (J01). */
    openPutIn: Boolean = false,
    private val putBackDeposit: PutBackDepositUseCase? = null,
    /** J04: accounts the reader's slips saved to. None where nothing binds it, so the sheet is never asked. */
    savingsAccounts: Flow<List<String>> = flowOf(emptyList()),
    private val chooseAccount: ChooseJarAccountUseCase? = null,
    private val toasts: ToastMessages? = null,
    private val haptics: Haptics? = null,
    /** The half-typed name and target, kept through Android killing the process. */
    private val savedState: SavedStateHandle = SavedStateHandle(),
) : ViewModel() {

    private val draftKey = "jar.${goalId ?: "new"}"
    private val opened = JarForm(name.orEmpty(), target.orEmpty())
    private val restored = savedState.get<String>("$draftKey.name")?.let {
        JarForm(it, savedState.get<String>("$draftKey.target").orEmpty(), savedState.get<String>("$draftKey.category") ?: SAVINGS_CATEGORY)
    }

    private val id = MutableStateFlow(goalId)
    private val form = MutableStateFlow(restored ?: opened)
    private val editing = MutableStateFlow(goalId == null || restored != null)
    private val sheet = MutableStateFlow(if (openPutIn) Sheet.PutIn else Sheet.None)
    private val picked = MutableStateFlow<Satang?>(null)
    private val pickedAccount = MutableStateFlow<String?>(null)
    private var saving = false
    private var putting = false
    private var saved: List<Category> = Category.saving

    val uiState: StateFlow<GoalJarUiState?> = combine(
        id.flatMapLatest { current -> current?.let { observeJar(it) } ?: flowOf(null) },
        editing,
        form,
        combine(sheet, picked, savingsAccounts, pickedAccount, ::SheetInputs),
        categories.map { all -> all.filter { it.direction == Direction.Saving } },
    ) { jar, editingNow, typed, inputs, savingNow ->
        val (open, amount) = inputs
        saved = savingNow
        accounts = inputs.accounts
        accountPick = inputs.account
        when {
            editingNow -> editing(typed, jar != null)
            jar == null -> GoalJarUiState.Missing
            else -> jar.asUiState(open, amount)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(SUBSCRIPTION_STOP_MILLIS), null)

    init {
        viewModelScope.launch {
            combine(form, editing) { typed, open -> typed.takeIf { open && it != opened } }.collect { typed ->
                if (typed == null) {
                    savedState.remove<String>("$draftKey.name")
                    savedState.remove<String>("$draftKey.target")
                    savedState.remove<String>("$draftKey.category")
                } else {
                    savedState["$draftKey.name"] = typed.name
                    savedState["$draftKey.target"] = typed.target
                    savedState["$draftKey.category"] = typed.categoryId
                }
            }
        }
    }

    fun setName(text: String) = form.update { it.copy(name = text) }

    fun setTarget(text: String) = form.update { it.copy(target = text.inWesternDigits().filter { c -> c.isDigit() || c == '.' }) }

    /** Fill from: the saving category whose rows fill the jar. */
    fun fillFrom(categoryId: String) = form.update { it.copy(categoryId = categoryId) }

    /** The pencil on J02: the form opens on the jar's own name and amount. */
    fun edit() {
        val goal = current?.goal ?: return
        form.value = JarForm(goal.name, Currencies.of(goal.currency).typedText(goal.target.toMinorUnits()), goal.categoryId ?: SAVINGS_CATEGORY)
        editing.value = true
    }

    fun save() {
        val (typedName, typedTarget, categoryId) = form.value
        val target = targetOf(typedTarget) ?: return
        if (typedName.isBlank() || saving) return
        saving = true
        viewModelScope.launch {
            runSuspendCatching { saveGoal(id.value, typedName, target, categoryId) }
                .onSuccess {
                    id.value = it
                    editing.value = false
                }
                .onFailure { failed() }
            saving = false
        }
    }

    fun archive(onDone: () -> Unit) {
        val current = id.value ?: return
        viewModelScope.launch {
            runSuspendCatching { archiveGoal(current) }
                .onSuccess { onDone() }
                .onFailure { failed() }
        }
    }

    fun openPutIn() {
        sheet.value = Sheet.PutIn
    }

    fun dismissSheet() {
        sheet.value = Sheet.None
        picked.value = null
        pickedAccount.value = null
    }

    /** J02's Change beside "Saves to …": J04 again. */
    fun changeAccount() {
        pickedAccount.value = current?.goal?.savingsAccount
        sheet.value = Sheet.WhereSave
    }

    fun pickAccount(account: String) {
        pickedAccount.value = account
    }

    /** J04's Use this account: kept on the jar, then Put money in carries on. */
    fun useAccount() {
        val goal = current?.goal ?: return
        val account = pickedAccount.value ?: return
        val choose = chooseAccount ?: return
        viewModelScope.launch {
            runSuspendCatching { choose(goal, account) }
                .onSuccess {
                    pickedAccount.value = null
                    sheet.value = Sheet.PutIn
                }
                .onFailure { failed() }
        }
    }

    fun pick(amount: Satang) {
        picked.value = amount
    }

    /** J02: takes back a deposit tapped in by mistake. */
    fun remove(depositId: String) {
        val take = removeSaidDeposit ?: return
        val deposit = current?.deposits?.firstOrNull { it.id == depositId }
        val putBack = putBackDeposit
        viewModelScope.launch {
            runSuspendCatching { take(depositId) }
                .onSuccess {
                    haptics?.deleted()
                    // The shell runs the Undo, so it holds the deposit, not this screen.
                    val undo = if (deposit != null && putBack != null) toasts?.undo { putBack(deposit) } else null
                    toasts?.show(ToastMessage(AppText.copy.play.extras.jarDepositRemoved, tone = ToastTone.Deleted, action = undo))
                }
                .onFailure { failed() }
        }
    }

    private suspend fun failed() {
        toasts?.show(ToastMessage(AppText.copy.common.notDone, tone = ToastTone.Error))
    }

    /** Save to the jar's category: a Saving row in the ledger fills the jar. */
    fun moved() {
        val jar = current ?: return
        val put = putMoneyIn ?: return
        val amount = picked.value ?: depositChoices(jar.leftover, jar.pace.perWeek, minorPerWhole(Home.money)).firstOrNull() ?: return
        // A second tap before the first lands would save the money twice.
        if (putting) return
        putting = true
        // Read before the move: afterwards the jar already reads as full.
        val fills = jar.pace.saved < jar.goal.target && jar.pace.saved + amount >= jar.goal.target
        viewModelScope.launch {
            runSuspendCatching { put(jar.goal, amount) }
                .onSuccess { rowId ->
                    dismissSheet()
                    // The same milestone a saving from Add gives when it fills the jar.
                    if (fills) {
                        haptics?.milestone()
                        toasts?.show(ToastMessage(AppText.copy.add.jarFull(jar.goal.name), tone = ToastTone.Milestone, celebration = Celebration.JarFull(jar.goal.name, jar.goal.target)))
                    } else if (rowId != null) {
                        haptics?.saved()
                        val undo = undoRecord?.let { undo -> toasts?.undo { undo(rowId) } }
                        toasts?.show(ToastMessage(AppText.copy.play.extras.jarFilled(amount.formatCompact(), jar.goal.name), action = undo))
                    }
                }
                .onFailure { failed() }
            putting = false
        }
    }

    /** The jar as last folded, for the taps that need its goal without a second read. */
    private var current: GoalJarState? = null

    private fun editing(typed: JarForm, hasJar: Boolean): GoalJarUiState.Editing {
        val (typedName, typedTarget, categoryId) = typed
        val text = AppText.copy.play.extras
        return GoalJarUiState.Editing(
            title = if (hasJar) text.jarEdit else text.jarTitle,
            nameLabel = text.jarName,
            name = typedName,
            targetLabel = text.jarTarget,
            target = typedTarget,
            symbol = Home.money.symbol,
            save = text.jarSave,
            canSave = typedName.isNotBlank() && targetOf(typedTarget) != null,
            noMoney = text.jarNoMoney,
            fillFromLabel = text.jarFillFrom,
            fillFrom = saved.map { FillChoiceUiModel(it.id, it.name, selected = it.id == categoryId) },
        )
    }

    private fun targetOf(typed: String): Satang? = AmountEntry.ofText(typed)?.toSatang()?.takeIf { it > Satang.Zero }

    private fun GoalJarState.asUiState(open: Sheet, amount: Satang?): GoalJarUiState.Jar {
        current = this
        val text = AppText.copy.play.extras
        val fraction = pace.saved.ratioTo(goal.target).coerceIn(0f, 1f)
        val percent = (fraction * PERCENT).toInt()
        val sheetNow = when (open) {
            Sheet.None -> null

            // J04 comes first, once: a jar with no answer yet asks where its money goes.
            Sheet.PutIn -> if (asksWhere()) whereSheet() else putInSheet(amount)

            Sheet.WhereSave -> whereSheet()
        }
        return GoalJarUiState.Jar(
            title = goal.name,
            edit = text.jarEdit,
            saved = pace.saved.formatCompactParts(),
            percent = text.jarPercent(percent),
            savedOf = text.jarSavedOf(pace.saved.formatCompact(), goal.target.formatCompact()),
            fraction = fraction,
            label = text.jarLabel(percent),
            plan = plan(),
            putIn = text.jarPutIn,
            savesTo = goal.savingsAccount?.let { if (goal.savesCash) text.savesCash else text.savesTo(it) }?.takeIf { chooseAccount != null },
            change = text.jarChange,
            depositsTitle = text.jarMoneyIn,
            deposits = deposits.map { it.asRow(goal.categoryId) },
            empty = text.jarEmpty,
            footer = text.jarFooter,
            archive = text.jarArchive,
            sheet = sheetNow,
        )
    }

    private fun GoalJarState.plan(): String {
        val text = AppText.copy.play.extras
        val perWeek = pace.perWeek
        val reach = pace.reachOn
        return when {
            pace.fills(goal.target) -> text.jarFull
            !pace.hasDeposits || perWeek == null -> text.jarPlanNone
            reach == null -> text.jarPlanFar(perWeek.formatCompact())
            else -> text.jarToGo((goal.target - pace.saved).formatCompact()) + " " + text.jarPlan(perWeek.formatCompact(), reach.month.longName())
        }
    }

    private fun GoalDeposit.asRow(goalCategory: String?): DepositRowUiModel {
        val text = AppText.copy.play.extras
        val date = day.dayLabel()
        return when (source) {
            DepositSource.Slip -> DepositRowUiModel(id, text.jarDepositSlip(account.orEmpty()), text.jarDepositFromSlip(date), "+${amount.formatCompact()}", fromSlip = true)

            DepositSource.Ledger -> DepositRowUiModel(id, text.jarDepositSaved(categoryName(goalCategory)), date, "+${amount.formatCompact()}", fromSlip = true)

            DepositSource.Said -> DepositRowUiModel(
                id = id,
                name = text.jarDepositSaid,
                meta = if (account == null) text.jarDepositCash(date) else text.jarDepositByHand(date),
                amount = "+${amount.formatCompact()}",
                fromSlip = false,
                remove = text.jarRemove,
                removeLabel = text.jarRemoveLabel(amount.formatCompact()),
            )
        }
    }

    private fun GoalJarState.putInSheet(amount: Satang?): JarSheetUiModel.PutMoneyIn {
        val text = AppText.copy.play.extras
        val choices = depositChoices(leftover, pace.perWeek, minorPerWhole(Home.money))
        val chosen = amount?.takeIf { it in choices } ?: choices.first()
        val category = categoryName(goal.categoryId)
        return JarSheetUiModel.PutMoneyIn(
            title = text.jarPutIn,
            amount = chosen.formatCompactParts(),
            choices = choices.map { choice ->
                val label = when (choice) {
                    leftover -> text.putInChoiceLeftover(choice.formatCompact())
                    pace.perWeek -> text.putInChoiceWeek(choice.formatCompact())
                    else -> choice.formatCompact()
                }
                DepositChoiceUiModel(choice, label, selected = choice == chosen)
            },
            steps = bankAccount()?.let { listOf(text.putInStepMove(chosen.formatCompact(), it), text.putInStepRead) } ?: listOf(text.putInStepSaving(category)),
            openBank = bankAccount()?.let { text.putInOpenBank },
            moved = if (bankAccount() != null) text.putInAlreadyMoved else text.putInSaveTo(chosen.formatCompact(), category),
        )
    }

    /** The account J04 picked, or null for cash and for a jar never asked. */
    private fun GoalJarState.bankAccount(): String? = goal.savingsAccount?.takeUnless { goal.savesCash || chooseAccount == null }

    private fun GoalJarState.asksWhere(): Boolean = chooseAccount != null && goal.savingsAccount == null

    private fun GoalJarState.whereSheet(): JarSheetUiModel.WhereSave {
        val text = AppText.copy.play.extras
        val chosen = accountPick
        return JarSheetUiModel.WhereSave(
            title = text.whereTitle,
            body = text.whereBody,
            accounts = accounts.map { AccountChoiceUiModel(it, it, null, selected = it == chosen) },
            cash = AccountChoiceUiModel(CASH_ACCOUNT, text.whereCash, text.whereCashSub, selected = chosen == CASH_ACCOUNT),
            note = text.whereNote,
            use = text.whereUse,
            canUse = chosen != null,
        )
    }

    /** The jar's category by name, or the installed Savings for a jar made before categories. */
    private fun categoryName(id: String?): String =
        saved.firstOrNull { it.id == (id ?: SAVINGS_CATEGORY) }?.name ?: Category.saving.first().name

    private var accounts: List<String> = emptyList()
    private var accountPick: String? = null

    private enum class Sheet { None, PutIn, WhereSave }

    private data class SheetInputs(val sheet: Sheet, val amount: Satang?, val accounts: List<String>, val account: String?)
}

private data class JarForm(val name: String, val target: String, val categoryId: String = SAVINGS_CATEGORY)
