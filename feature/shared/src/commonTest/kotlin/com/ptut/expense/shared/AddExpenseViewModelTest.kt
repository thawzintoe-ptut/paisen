package com.ptut.expense.shared

import com.ptut.expense.ViewModelTest
import com.ptut.expense.domain.Category
import com.ptut.expense.domain.SubCategory
import com.ptut.expense.domain.shared.Currencies
import com.ptut.expense.domain.shared.ExpenseChanged
import com.ptut.expense.domain.shared.GetLastGroupRateUseCase
import com.ptut.expense.domain.shared.LoadExpenseDraftUseCase
import com.ptut.expense.domain.shared.ObserveSharedSnapshotUseCase
import com.ptut.expense.domain.shared.QuickSplit
import com.ptut.expense.domain.shared.Rate
import com.ptut.expense.domain.shared.RemoveSharedExpenseUseCase
import com.ptut.expense.domain.shared.RestoreSharedExpenseUseCase
import com.ptut.expense.domain.shared.SaveSharedExpenseUseCase
import com.ptut.expense.domain.shared.SharedTextLimits
import com.ptut.expense.domain.shared.SplitMode
import com.ptut.expense.locale.AppText
import com.ptut.expense.locale.Language
import com.ptut.expense.ui.ToastMessage
import com.ptut.expense.ui.ToastMessages
import com.ptut.expense.ui.ToastTone
import com.ptut.expense.ui.inAppLanguage
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AddExpenseViewModelTest : ViewModelTest() {

    /** #6: the second tap lands while the first save is still writing. */
    @Test
    fun `two fast taps on Save add one expense`() = runTest {
        val repository = FakeSharedRepository()
        val viewModel = addExpenseViewModel(groupId = "g1", expenseId = null, repository = repository, categories = Category.seed())
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()
        viewModel.setAmount("240")
        viewModel.setDescription("Groceries")
        runCurrent()

        var closed = 0
        viewModel.save { closed++ }
        viewModel.save { closed++ }
        runCurrent()
        repository.gate.complete(Unit)
        runCurrent()

        assertEquals(1, repository.expenses.size)
        assertEquals(1, closed)
    }

    /** The rules refuse a longer text for good, and the expense would be taken back. */
    @Test
    fun `a description and note longer than the group takes are cut to its limits`() = runTest {
        val repository = FakeSharedRepository()
        val viewModel = addExpenseViewModel(groupId = "g1", expenseId = null, repository = repository, categories = Category.seed())
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()
        viewModel.setAmount("240")
        viewModel.setDescription("d".repeat(SharedTextLimits.DESCRIPTION + 50))
        viewModel.setNote("n".repeat(SharedTextLimits.NOTE + 50))
        runCurrent()

        viewModel.save {}
        runCurrent()

        val saved = repository.expenses.single()
        assertEquals(SharedTextLimits.DESCRIPTION, saved.description.length)
        assertEquals(SharedTextLimits.NOTE, saved.note?.length)
    }

    /** The title syncs to every member, so it must not carry the writer's language. */
    @Test
    fun `an untitled expense saved in Burmese reaches the group under the installed English name`() = runTest {
        AppText.use(Language.Burmese)

        assertEquals("Food & drink", titleSavedWithNoDescription(Category.seed()))
    }

    @Test
    fun `an untitled expense in a renamed category keeps the name the reader typed`() = runTest {
        AppText.use(Language.Burmese)
        val renamed = Category.seed().map { if (it.id == "food") it.copy(name = "Lunch out") else it }

        assertEquals("Lunch out", titleSavedWithNoDescription(renamed))
    }

    /** #186: the amount stays History's, the category can change here and is saved with the expense. */
    @Test
    fun `an expense you paid from History takes a new category and keeps its amount`() = runTest {
        val viewModel = editingYourLinkedDinner()
        viewModel.model.setAmount("999")
        viewModel.model.setCategory("transport")
        runCurrent()

        val repository = viewModel.savedTo
        viewModel.model.save {}
        repository.gate.complete(Unit)
        runCurrent()

        val saved = repository.expenses.single()
        assertEquals("transport", saved.categoryId)
        assertEquals(30_000L, saved.amountMinor)
    }

    @Test
    fun `the locked line no longer sends a category change to History`() = runTest {
        val viewModel = editingYourLinkedDinner()

        assertEquals("From your History. Change the amount or date there.", viewModel.model.ready().lockedLine)
    }

    private class Editing(val model: AddExpenseViewModel, val savedTo: FakeSharedRepository)

    private fun TestScope.editingYourLinkedDinner(): Editing {
        val dinner = flat12.dinner(paidBy = "me", wholeMinor = 30_000).copy(categoryId = "food")
        val repository = FakeSharedRepository()
        repository.snapshot.value = repository.snapshot.value.copy(expenseVersions = listOf(dinner), links = mapOf(dinner.id to "tx-1"))
        val viewModel = addExpenseViewModel(groupId = "g1", expenseId = dinner.id, repository = repository, categories = Category.seed())
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()
        return Editing(viewModel, repository)
    }

    /** #48: the home stays baht here, and the group's kyat writes every amount. */
    @Test
    fun `a new expense in a kyat group starts in kyat with no rate`() = runTest {
        val viewModel = viewModel(FakeSharedRepository(flat12.copy(currency = "MMK")))
        viewModel.setAmount("9000")
        runCurrent()

        val ready = viewModel.ready()
        assertEquals("MMK", ready.form.currency.code)
        assertNull(ready.rateUnitLabel)
        assertNull(ready.groupMoneyLine)
        assertEquals("you are owed K4,500", ready.resultLine)
    }

    @Test
    fun `a dollar expense in a kyat group converts into kyat`() = runTest {
        val repository = FakeSharedRepository(flat12.copy(currency = "MMK"))
        val viewModel = viewModel(repository)
        viewModel.setCurrency(Currencies.of("USD"))
        viewModel.setAmount("10")
        viewModel.setRate("3500")
        runCurrent()

        val ready = viewModel.ready()
        assertEquals("K per 1 USD", ready.rateUnitLabel)
        assertEquals("≈ K35,000", ready.groupMoneyLine)
        assertEquals("$5 each · you are owed K17,500", ready.resultLine)

        viewModel.save {}
        repository.gate.complete(Unit)
        runCurrent()
        val saved = repository.expenses.single()
        assertEquals("USD", saved.currency)
        assertEquals(1_000L, saved.amountMinor)
        assertEquals(Rate.parse("3500"), saved.rate)
    }

    /** The rate line names the group's money, since the home's baht is not what the group counts in. */
    @Test
    fun `a baht expense in a kyat group asks for the kyat rate and never for baht`() = runTest {
        val viewModel = viewModel(FakeSharedRepository(flat12.copy(currency = "MMK")))
        viewModel.setCurrency(Currencies.Thb)
        viewModel.setAmount("100")
        runCurrent()

        val ready = viewModel.ready()
        assertEquals("K per 1 THB", ready.rateUnitLabel)
        assertNull(ready.groupMoneyLine)
        assertEquals("Type the MMK rate to save", ready.hint)
    }

    /** A stuck key, not real money: the screen stays open and Save stays off. */
    @Test
    fun `an amount and rate past what a Long holds keep Save off and do not crash`() = runTest {
        val viewModel = viewModel(FakeSharedRepository())
        viewModel.setCurrency(Currencies.of("USD"))
        viewModel.setAmount("1" + "0".repeat(12))
        viewModel.setRate("9".repeat(11))
        runCurrent()

        assertEquals(false, viewModel.ready().canSave)
    }

    @Test
    fun `a new expense starts with You paying and an equal split`() = runTest {
        val ready = viewModel(FakeSharedRepository()).ready()

        assertEquals("me", ready.form.payerMemberId)
        assertEquals(SplitMode.Equally, ready.form.splitMode)
    }

    @Test
    fun `a new expense saved offers Undo and Undo removes it`() = runTest {
        val repository = FakeSharedRepository()
        val toasts = ToastMessages()
        val viewModel = addExpenseViewModel(groupId = "g1", expenseId = null, repository = repository, categories = Category.seed(), toasts = toasts)
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()
        viewModel.setAmount("240")
        viewModel.setDescription("Groceries")
        runCurrent()
        repository.gate.complete(Unit)
        viewModel.save {}
        runCurrent()

        val undo = assertNotNull(toasts.messages.first().action)
        assertEquals(AppText.copy.common.undo, undo.label)
        undo.onAction()

        assertEquals(listOf("expense-1"), repository.removedExpenses)
    }

    /** The group can leave this phone while the Undo still shows, and the shell runs the Undo. */
    @Test
    fun `an Undo that fails says so instead of throwing`() = runTest {
        val repository = FakeSharedRepository()
        val toasts = ToastMessages()
        val viewModel = addExpenseViewModel(groupId = "g1", expenseId = null, repository = repository, categories = Category.seed(), toasts = toasts)
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()
        viewModel.setAmount("240")
        viewModel.setDescription("Groceries")
        runCurrent()
        repository.gate.complete(Unit)
        viewModel.save {}
        runCurrent()
        val undo = assertNotNull(toasts.messages.first().action)

        repository.failNextRemove = true
        undo.onAction()

        assertEquals(AppText.copy.common.notDone, toasts.messages.first().text)
    }

    @Test
    fun `a failed save brings Save back and says so and the next tap saves`() = runTest {
        val repository = FakeSharedRepository()
        val toasts = ToastMessages()
        val viewModel = addExpenseViewModel(groupId = "g1", expenseId = null, repository = repository, categories = Category.seed(), toasts = toasts)
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()
        viewModel.setAmount("240")
        viewModel.setDescription("Groceries")
        runCurrent()
        repository.failNextExpenseWith = IllegalStateException("write failed")
        var closed = 0

        viewModel.save { closed++ }
        runCurrent()

        assertTrue(viewModel.ready().canSave)
        assertEquals("240", viewModel.ready().form.amountText)
        assertEquals(ToastMessage(AppText.copy.shared.expense.didntSave, ToastTone.Error), toasts.messages.first())
        assertEquals(0, closed)

        repository.gate.complete(Unit)
        viewModel.save { closed++ }
        runCurrent()

        assertEquals(1, repository.expenses.size)
        assertEquals(1, closed)
    }

    @Test
    fun `another phone's change keeps the form says so and the next save writes over it`() = runTest {
        val repository = FakeSharedRepository()
        val toasts = ToastMessages()
        val viewModel = viewModel(repository, toasts)
        viewModel.setAmount("240")
        runCurrent()
        repository.failNextExpenseWith = ExpenseChanged(latestVersionId = "v9", removed = false)

        viewModel.save()
        runCurrent()

        assertTrue(viewModel.ready().canSave)
        assertEquals(ToastMessage(AppText.copy.shared.expense.changedElsewhere, ToastTone.Error), toasts.messages.first())
        assertFalse(viewModel.isSaved.value)

        repository.gate.complete(Unit)
        viewModel.save()
        runCurrent()

        assertEquals("v9", repository.expenses.single().baseVersionId)
        assertTrue(viewModel.isSaved.value)
    }

    @Test
    fun `opening an expense someone removed says so without the tick of a save`() = runTest {
        val repository = FakeSharedRepository()
        repository.snapshot.value = repository.snapshot.value.copy(expenseVersions = listOf(flat12.dinner(paidBy = "me", wholeMinor = 48_000).copy(removed = true)))
        val toasts = ToastMessages()
        val viewModel = addExpenseViewModel(groupId = "g1", expenseId = "g1-dinner", repository = repository, categories = Category.seed(), toasts = toasts)
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()

        assertEquals(ToastMessage(AppText.copy.shared.expense.openedRemoved, ToastTone.Deleted), toasts.messages.first())
    }

    @Test
    fun `a saved expense says what it means for you and tells the screen to leave`() = runTest {
        val repository = FakeSharedRepository()
        val toasts = ToastMessages()
        val viewModel = viewModel(repository, toasts)
        viewModel.setAmount("240")
        viewModel.setDescription("Groceries")
        runCurrent()
        val meaning = viewModel.ready().meaning

        repository.gate.complete(Unit)
        viewModel.save()
        runCurrent()

        assertEquals("you are owed ฿120", meaning)
        assertEquals("Added Groceries · Flat 12 · you are owed ฿120", toasts.messages.first().text)
        assertTrue(viewModel.isSaved.value)
    }

    @Test
    fun `a percent split that adds to a hundred pays each their part`() = runTest {
        val repository = FakeSharedRepository()
        val viewModel = viewModel(repository)
        viewModel.setAmount("100")
        viewModel.setSplitMode(SplitMode.Percent)
        viewModel.setWeight("me", "60")
        viewModel.setWeight("aye", "40")
        runCurrent()

        val split = viewModel.ready().split
        assertTrue(split.complete)
        assertEquals(listOf("฿60.00", "฿40.00"), split.rows.map { it.detail })

        repository.gate.complete(Unit)
        viewModel.save()
        runCurrent()
        assertEquals(mapOf("me" to 6_000L, "aye" to 4_000L), repository.expenses.single().weights)
    }

    @Test
    fun `shares split the amount in proportion`() = runTest {
        val repository = FakeSharedRepository()
        val viewModel = viewModel(repository)
        viewModel.setAmount("90")
        viewModel.setSplitMode(SplitMode.Shares)
        viewModel.setWeight("me", "2")
        viewModel.setWeight("aye", "1")
        runCurrent()

        assertEquals(listOf("฿60.00", "฿30.00"), viewModel.ready().split.rows.map { it.detail })

        repository.gate.complete(Unit)
        viewModel.save()
        runCurrent()
        assertEquals(mapOf("me" to 2L, "aye" to 1L), repository.expenses.single().weights)
    }

    @Test
    fun `owed in full by the other person puts the whole amount on you`() = runTest {
        val repository = FakeSharedRepository()
        val viewModel = viewModel(repository)
        viewModel.setAmount("240")
        viewModel.setQuickSplit("aye", QuickSplit.OwedInFull)
        runCurrent()

        val ready = viewModel.ready()
        assertEquals("aye", ready.form.payerMemberId)
        assertEquals(SplitMode.Shares, ready.form.splitMode)
        assertTrue(assertIs<QuickSplitUiModel.Rows>(ready.quick).rows.single { it.selected }.owe)

        repository.gate.complete(Unit)
        viewModel.save()
        runCurrent()
        assertEquals(mapOf("me" to 1L), repository.expenses.single().weights)
    }

    @Test
    fun `a payer chip moves owed in full to the new payer`() = runTest {
        val viewModel = viewModel(FakeSharedRepository())
        viewModel.setAmount("240")
        viewModel.setQuickSplit("me", QuickSplit.OwedInFull)
        viewModel.setQuickPayer("aye")
        runCurrent()

        assertEquals(mapOf("me" to "1"), viewModel.ready().form.weightTexts)
    }

    @Test
    fun `Equally on the card keeps who is out`() = runTest {
        val viewModel = viewModel(FakeSharedRepository(flatOfThree))
        viewModel.setAmount("100")
        viewModel.setIncluded("mali", included = false)
        viewModel.pickMode(SplitMode.Equally)
        runCurrent()

        assertEquals(mapOf("me" to "1", "aye" to "1"), viewModel.ready().form.weightTexts)
        assertEquals(false, viewModel.ready().form.splitOpen)
    }

    @Test
    fun `Exact on the card opens Split options and Equally afterwards keeps who is out`() = runTest {
        val viewModel = viewModel(FakeSharedRepository(flatOfThree))
        viewModel.setAmount("100")
        viewModel.setIncluded("mali", included = false)
        viewModel.pickMode(SplitMode.Exact)
        runCurrent()
        assertEquals(SplitMode.Exact to true, viewModel.ready().form.let { it.splitMode to it.splitOpen })

        viewModel.setWeight("me", "70")
        viewModel.openSplit(false)
        viewModel.pickMode(SplitMode.Equally)
        runCurrent()

        assertEquals(SplitMode.Shares to mapOf("me" to "1", "aye" to "1"), viewModel.split())
    }

    @Test
    fun `Equally on the card goes back to the equal split left last`() = runTest {
        val viewModel = viewModel(FakeSharedRepository(flatOfThree))
        viewModel.setAmount("100")
        viewModel.setIncluded("mali", included = false)
        viewModel.pickMode(SplitMode.Exact)
        viewModel.setSplitMode(SplitMode.Equally)
        viewModel.pickMode(SplitMode.Exact)
        viewModel.pickMode(SplitMode.Equally)
        runCurrent()

        assertEquals(SplitMode.Equally to emptyMap(), viewModel.split())
    }

    @Test
    fun `a look at another mode keeps the parts typed in this one`() = runTest {
        val viewModel = viewModel(FakeSharedRepository())
        viewModel.setAmount("100")
        viewModel.setSplitMode(SplitMode.Percent)
        viewModel.setWeight("me", "60")
        viewModel.setWeight("aye", "40")
        viewModel.setSplitMode(SplitMode.Exact)
        runCurrent()
        assertEquals(SplitMode.Exact to emptyMap(), viewModel.split())

        viewModel.setSplitMode(SplitMode.Percent)
        runCurrent()

        assertEquals(SplitMode.Percent to mapOf("me" to "60", "aye" to "40"), viewModel.split())
    }

    @Test
    fun `a quick row keeps the parts typed in Split options`() = runTest {
        val viewModel = viewModel(FakeSharedRepository())
        viewModel.setAmount("100")
        viewModel.setSplitMode(SplitMode.Exact)
        viewModel.setWeight("me", "70")
        viewModel.setWeight("aye", "30")
        viewModel.setQuickSplit("me", QuickSplit.Equally)
        runCurrent()
        assertEquals(SplitMode.Equally to emptyMap(), viewModel.split())

        viewModel.setSplitMode(SplitMode.Exact)
        runCurrent()

        assertEquals(SplitMode.Exact to mapOf("me" to "70", "aye" to "30"), viewModel.split())
    }

    @Test
    fun `leaving Split options with nothing typed puts the old split back`() = runTest {
        val viewModel = viewModel(FakeSharedRepository(flatOfThree))
        viewModel.setAmount("100")
        viewModel.setIncluded("mali", included = false)
        viewModel.pickMode(SplitMode.Exact)
        viewModel.setSplitMode(SplitMode.Percent)
        viewModel.openSplit(false)
        runCurrent()

        assertEquals(SplitMode.Shares to mapOf("me" to "1", "aye" to "1"), viewModel.split())
    }

    @Test
    fun `leaving Split options half typed keeps what was typed`() = runTest {
        val viewModel = viewModel(FakeSharedRepository())
        viewModel.setAmount("100")
        viewModel.pickMode(SplitMode.Exact)
        viewModel.setWeight("me", "30")
        viewModel.openSplit(false)
        runCurrent()

        assertEquals(SplitMode.Exact to mapOf("me" to "30"), viewModel.split())
    }

    @Test
    fun `a look at another mode of a saved expense is not a change`() = runTest {
        val repository = FakeSharedRepository()
        repository.snapshot.value = repository.snapshot.value.copy(expenseVersions = listOf(flat12.dinner(paidBy = "me", wholeMinor = 48_000)))
        val viewModel = addExpenseViewModel(groupId = "g1", expenseId = "g1-dinner", repository = repository, categories = Category.seed())
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()
        viewModel.setSplitMode(SplitMode.Exact)
        runCurrent()
        assertTrue(viewModel.ready().changed)

        viewModel.setSplitMode(SplitMode.Equally)
        runCurrent()

        assertEquals(false, viewModel.ready().changed)
    }

    @Test
    fun `a new currency also forgets the Exact amounts typed before another mode`() = runTest {
        val viewModel = viewModel(FakeSharedRepository())
        viewModel.setAmount("100")
        viewModel.setSplitMode(SplitMode.Exact)
        viewModel.setWeight("me", "12.50")
        viewModel.setSplitMode(SplitMode.Percent)
        viewModel.setWeight("me", "60")
        viewModel.setCurrency(Currencies.of("JPY"))
        viewModel.setSplitMode(SplitMode.Exact)
        runCurrent()
        assertEquals(SplitMode.Exact to emptyMap(), viewModel.split())

        viewModel.setSplitMode(SplitMode.Percent)
        runCurrent()

        assertEquals(SplitMode.Percent to mapOf("me" to "60"), viewModel.split())
    }

    @Test
    fun `Shares on the card starts from who is already in`() = runTest {
        val viewModel = viewModel(FakeSharedRepository(flatOfThree))
        viewModel.setAmount("100")
        viewModel.setIncluded("mali", included = false)
        viewModel.pickMode(SplitMode.Shares)
        runCurrent()

        assertEquals(mapOf("me" to "1", "aye" to "1"), viewModel.ready().form.weightTexts)
        assertTrue(viewModel.ready().form.splitOpen)
    }

    @Test
    fun `give to puts what is left on the field edited last`() = runTest {
        val viewModel = viewModel(FakeSharedRepository())
        viewModel.setAmount("100")
        viewModel.setSplitMode(SplitMode.Exact)
        viewModel.setWeight("me", "30")
        viewModel.setWeight("aye", "30")
        runCurrent()
        assertEquals(AppText.copy.shared.expense.giveTo("Aye"), viewModel.ready().split.giveToLabel)

        viewModel.giveLeftToLastEdited()
        runCurrent()

        assertEquals("70.00", viewModel.ready().form.weightTexts["aye"])
        assertTrue(viewModel.ready().split.complete)
    }

    private fun TestScope.viewModel(repository: FakeSharedRepository, toasts: ToastMessages? = null): AddExpenseViewModel {
        val viewModel = addExpenseViewModel(groupId = "g1", expenseId = null, repository = repository, categories = Category.seed(), toasts = toasts)
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()
        return viewModel
    }

    private fun AddExpenseViewModel.ready() = assertIs<AddExpenseUiState.Ready>(uiState.value)

    private fun AddExpenseViewModel.split() = ready().form.let { it.splitMode to it.weightTexts }

    /** "This group is gone" waits for the real answer, also when Android restores the screen first. */
    @Test
    fun `a bill opened before the groups are read is loading and only then gone`() = runTest {
        val repository = FakeSharedRepository().notReadYet()
        val viewModel = viewModel(repository)
        assertEquals(AddExpenseUiState.Loading, viewModel.uiState.value)

        repository.withoutGroups()
        runCurrent()

        assertEquals(AddExpenseUiState.Missing, viewModel.uiState.value)
    }

    @Test
    fun `the wheel's pick opens as the payer and a name no longer in the group falls back to you`() = runTest {
        val picked = addExpenseViewModel(groupId = "g1", expenseId = null, repository = FakeSharedRepository(), categories = Category.seed(), payer = "aye")
        val gone = addExpenseViewModel(groupId = "g1", expenseId = null, repository = FakeSharedRepository(), categories = Category.seed(), payer = "zed")
        backgroundScope.launch { picked.uiState.collect {} }
        backgroundScope.launch { gone.uiState.collect {} }
        runCurrent()

        assertEquals("aye", picked.ready().form.payerMemberId)
        assertEquals("me", gone.ready().form.payerMemberId)
    }

    /** The categories go in as the app hands them over: installed names already in the app's language. */
    private fun TestScope.titleSavedWithNoDescription(stored: List<Category>): String {
        val repository = FakeSharedRepository()
        val categories = stored.map(Category::inAppLanguage)
        val viewModel = addExpenseViewModel(groupId = "g1", expenseId = null, repository = repository, categories = categories)
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()
        viewModel.setAmount("240")
        runCurrent()

        viewModel.save {}
        repository.gate.complete(Unit)
        runCurrent()

        return repository.expenses.single().description
    }

    @Test
    fun `two fast taps on Remove remove the expense once and close once`() = runTest {
        val repository = FakeSharedRepository().apply { removeGate = CompletableDeferred() }
        val viewModel = addExpenseViewModel(groupId = "g1", expenseId = "e1", repository = repository, categories = Category.seed())
        var closed = 0

        viewModel.remove { closed++ }
        viewModel.remove { closed++ }
        runCurrent()
        repository.removeGate?.complete(Unit)
        runCurrent()

        assertEquals(listOf("e1"), repository.removedExpenses)
        assertEquals(1, closed)
    }

    @Test
    fun `a failed remove says so and keeps the screen and the next tap removes`() = runTest {
        val repository = FakeSharedRepository().apply { failNextRemove = true }
        val toasts = ToastMessages()
        val viewModel = addExpenseViewModel(groupId = "g1", expenseId = "e1", repository = repository, categories = Category.seed(), toasts = toasts)
        var closed = 0

        viewModel.remove { closed++ }
        runCurrent()

        assertEquals(AppText.copy.common.notDone, toasts.messages.first().text)
        assertEquals(0, closed)

        viewModel.remove { closed++ }
        runCurrent()

        assertEquals(listOf("e1"), repository.removedExpenses)
        assertEquals(1, closed)
    }

    @Test
    fun `a category made from the bill is picked and what was typed stays`() = runTest {
        val held = MutableStateFlow(Category.spending)
        val viewModel = billWith(held)
        viewModel.setAmount("240")

        viewModel.leaveForCategories()
        held.value += Gym
        runCurrent()

        assertEquals("gym", viewModel.ready().form.categoryId)
        assertEquals("240", viewModel.ready().form.amountText)
    }

    /** The table can answer after the form opened, and what it adds then is nobody's pick. */
    @Test
    fun `a category that appears with no trip to Categories is offered and not picked`() = runTest {
        val held = MutableStateFlow(Category.spending)
        val viewModel = billWith(held)

        held.value += Gym
        runCurrent()

        assertEquals("food", viewModel.ready().form.categoryId)
        assertTrue(Gym in viewModel.ready().categories)
    }

    @Test
    fun `a chosen category deleted in Categories is dropped and Save asks for one`() = runTest {
        val held = MutableStateFlow(Category.spending + Gym)
        val viewModel = billWith(held)
        viewModel.setAmount("240")
        viewModel.setCategory("gym")

        viewModel.leaveForCategories()
        held.value = Category.spending
        runCurrent()

        assertNull(viewModel.ready().form.categoryId)
        assertEquals(AppText.copy.shared.expense.hintCategory, viewModel.ready().hint)
    }

    /** Another member's own category was never on this phone, so nothing here deleted it. */
    @Test
    fun `another member's category stays on their bill when this phone's list changes`() = runTest {
        val dinner = flat12.dinner(paidBy = "aye", wholeMinor = 30_000).copy(categoryId = "ayes-own")
        val repository = FakeSharedRepository()
        repository.snapshot.value = repository.snapshot.value.copy(expenseVersions = listOf(dinner))
        val held = MutableStateFlow(Category.spending)
        val viewModel = billWith(held, repository = repository, expenseId = dinner.id)

        held.value = Category.spending.drop(1)
        runCurrent()

        assertEquals("ayes-own", viewModel.ready().form.categoryId)
    }

    @Test
    fun `a sub-category picked on the bill is saved with it`() = runTest {
        val repository = FakeSharedRepository()
        val viewModel = billWith(MutableStateFlow(Category.spending), repository = repository)
        viewModel.setAmount("240")
        viewModel.setSubCategory("coffee")
        runCurrent()

        viewModel.save {}
        repository.gate.complete(Unit)
        runCurrent()

        assertEquals("coffee", repository.expenses.single().subCategoryId)
    }

    @Test
    fun `a second tap on a sub-category takes it off`() = runTest {
        val viewModel = billWith(MutableStateFlow(Category.spending))

        viewModel.setSubCategory("coffee")
        viewModel.setSubCategory("coffee")
        runCurrent()

        assertNull(viewModel.ready().form.subCategoryId)
    }

    @Test
    fun `a tap on the category already chosen keeps its sub-category and another category drops it`() = runTest {
        val viewModel = billWith(MutableStateFlow(Category.spending))
        viewModel.setSubCategory("coffee")

        viewModel.setCategory("food")
        runCurrent()
        assertEquals("coffee", viewModel.ready().form.subCategoryId)

        viewModel.setCategory("transport")
        runCurrent()
        assertNull(viewModel.ready().form.subCategoryId)
    }

    @Test
    fun `a chosen sub-category deleted in Categories is dropped and its category stays`() = runTest {
        val subs = MutableStateFlow(listOf(Coffee))
        val viewModel = billWith(MutableStateFlow(Category.spending), subCategories = subs)
        viewModel.setSubCategory("coffee")

        viewModel.leaveForCategories()
        subs.value = emptyList()
        runCurrent()

        assertNull(viewModel.ready().form.subCategoryId)
        assertEquals("food", viewModel.ready().form.categoryId)
    }

    /** A new bill opens on Food, the first category offered. */
    private fun TestScope.billWith(
        categories: Flow<List<Category>>,
        subCategories: Flow<List<SubCategory>> = flowOf(listOf(Coffee)),
        repository: FakeSharedRepository = FakeSharedRepository(),
        expenseId: String? = null,
    ): AddExpenseViewModel {
        val viewModel = addExpenseViewModel("g1", expenseId, repository, categories = emptyList(), liveCategories = categories, subCategories = subCategories)
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()
        return viewModel
    }
}

private val Gym = Category("gym", "Gym", "fitness_center")
private val Coffee = SubCategory("coffee", categoryId = "food", name = "Coffee")

/** Add expense as Koin builds it, its use cases over [repository]. */
private fun addExpenseViewModel(
    groupId: String,
    expenseId: String?,
    repository: FakeSharedRepository,
    categories: List<Category>,
    toasts: ToastMessages? = null,
    payer: String? = null,
    liveCategories: Flow<List<Category>> = flowOf(categories),
    subCategories: Flow<List<SubCategory>> = flowOf(emptyList()),
) =
    AddExpenseViewModel(
        groupId = groupId,
        expenseId = expenseId,
        categories = liveCategories,
        observeSnapshot = ObserveSharedSnapshotUseCase(repository),
        loadDraft = LoadExpenseDraftUseCase(repository),
        getLastRate = GetLastGroupRateUseCase(repository),
        saveExpense = SaveSharedExpenseUseCase(repository),
        removeExpense = RemoveSharedExpenseUseCase(repository),
        restoreExpense = RestoreSharedExpenseUseCase(repository),
        toasts = toasts,
        prefill = ExpensePrefill(payerMemberId = payer),
        subCategories = subCategories,
    )
