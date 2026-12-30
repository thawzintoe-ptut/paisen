package com.ptut.expense.shared

import com.ptut.expense.ViewModelTest
import com.ptut.expense.domain.Category
import com.ptut.expense.domain.shared.LoadRepeatDraftUseCase
import com.ptut.expense.domain.shared.ObserveSharedSnapshotUseCase
import com.ptut.expense.domain.shared.SaveRepeatUseCase
import com.ptut.expense.domain.shared.StopRepeatUseCase
import com.ptut.expense.domain.today.GetHomeTodayUseCase
import com.ptut.expense.locale.AppText
import com.ptut.expense.ui.ToastMessages
import com.ptut.expense.ui.ToastTone
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class RepeatExpenseViewModelTest : ViewModelTest() {

    /** #6: the second tap lands while the first repeat is still writing. */
    @Test
    fun `two fast taps on Save set up one repeat`() = runTest {
        val repository = FakeSharedRepository()
        val viewModel = repeatExpenseViewModel(
            groupId = "g1",
            ruleId = null,
            repository = repository,
            categories = Category.seed(),
            toasts = ToastMessages(),
        )
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()
        viewModel.setDescription("Rent")
        viewModel.setAmount("18000")
        runCurrent()

        viewModel.save(allowed = true)
        viewModel.save(allowed = true)
        runCurrent()
        repository.gate.complete(Unit)
        runCurrent()

        assertEquals(1, repository.repeats.size)
    }

    @Test
    fun `a repeat opened before the groups are read is loading and only then gone`() = runTest {
        val repository = FakeSharedRepository().notReadYet()
        val viewModel = repeatExpenseViewModel(groupId = "g1", ruleId = null, repository = repository, categories = Category.seed(), toasts = ToastMessages())
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()
        assertEquals(RepeatExpenseUiState.Loading, viewModel.uiState.value)

        repository.withoutGroups()
        runCurrent()

        assertEquals(RepeatExpenseUiState.Missing, viewModel.uiState.value)
    }

    @Test
    fun `two people with one name are told apart in the payer list`() = runTest {
        val viewModel = repeatExpenseViewModel(
            groupId = "g1",
            ruleId = null,
            repository = FakeSharedRepository(twoThaws),
            categories = Category.seed(),
            toasts = ToastMessages(),
        )
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()

        assertEquals(listOf(AppText.copy.common.you, "Thaw", "Thaw (2)"), viewModel.ready().payers.map { it.name })
    }

    /** #6: a new repeat opens on next month's first day; only what is typed or picked after that asks. */
    @Test
    fun `leaving asks first only once the repeat differs from how it opened`() = runTest {
        val viewModel = repeatExpenseViewModel(
            groupId = "g1",
            ruleId = null,
            repository = FakeSharedRepository(),
            categories = Category.seed(),
            toasts = ToastMessages(),
        )
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()
        assertFalse(viewModel.ready().changed)

        viewModel.setAmount("18000")
        runCurrent()
        assertTrue(viewModel.ready().changed)

        viewModel.setAmount("")
        runCurrent()
        assertFalse(viewModel.ready().changed)

        viewModel.setRemind(false)
        runCurrent()
        assertTrue(viewModel.ready().changed)
    }

    @Test
    fun `a failed save keeps the repeat open says so and the next tap saves`() = runTest {
        val repository = FakeSharedRepository()
        val toasts = ToastMessages()
        val viewModel = repeatExpenseViewModel(groupId = "g1", ruleId = null, repository = repository, categories = Category.seed(), toasts = toasts)
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()
        viewModel.setDescription("Rent")
        viewModel.setAmount("18000")
        runCurrent()
        repository.failNextRepeat = true

        viewModel.save(allowed = true)
        runCurrent()

        assertTrue(viewModel.ready().canSave)
        assertEquals("18000", viewModel.ready().form.amountText)
        assertFalse(viewModel.isDone.value)
        val toast = toasts.messages.first()
        assertEquals(AppText.copy.shared.repeat.didntSave, toast.text)
        assertEquals(ToastTone.Error, toast.tone)

        repository.gate.complete(Unit)
        viewModel.save(allowed = true)
        runCurrent()

        assertEquals(1, repository.repeats.size)
        assertTrue(viewModel.isDone.value)
    }

    @Test
    fun `a new repeat named Netflix is not filed under bills`() = runTest {
        val repository = FakeSharedRepository()
        repository.gate.complete(Unit)
        val viewModel = repeatExpenseViewModel(groupId = "g1", ruleId = null, repository = repository, categories = Category.seed(), toasts = ToastMessages())
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()
        viewModel.setDescription("Netflix")
        viewModel.setAmount("419")
        runCurrent()
        viewModel.save(allowed = true)
        runCurrent()

        assertEquals("other", repository.repeats.single().categoryId)
        assertEquals("Netflix", repository.repeats.single().description)
    }

    /** The name is typed, not picked from a kind chip, and Save waits for one. */
    @Test
    fun `the group titles the repeat and save waits for a name`() = runTest {
        val viewModel = repeatExpenseViewModel(groupId = "g1", ruleId = null, repository = FakeSharedRepository(), categories = Category.seed(), toasts = ToastMessages())
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()
        viewModel.setAmount("18000")
        runCurrent()
        assertFalse(viewModel.ready().canSave)
        assertEquals("Flat 12", viewModel.ready().title)

        viewModel.setDescription("Netflix")
        runCurrent()

        assertTrue(viewModel.ready().canSave)
    }

    private fun RepeatExpenseViewModel.ready() = assertIs<RepeatExpenseUiState.Ready>(uiState.value)

    @Test
    fun `Stop stops the repeat and closes the screen`() = runTest {
        val repository = FakeSharedRepository()
        val viewModel = repeatExpenseViewModel(groupId = "g1", ruleId = "r1", repository = repository, categories = Category.seed(), toasts = ToastMessages())

        viewModel.stop()
        viewModel.stop()
        runCurrent()

        assertEquals(listOf("r1"), repository.stoppedRepeats)
        assertTrue(viewModel.isDone.value)
    }

    @Test
    fun `a failed stop says so and keeps the screen open`() = runTest {
        val repository = FakeSharedRepository().apply { failNextStop = true }
        val toasts = ToastMessages()
        val viewModel = repeatExpenseViewModel(groupId = "g1", ruleId = "r1", repository = repository, categories = Category.seed(), toasts = toasts)

        viewModel.stop()
        runCurrent()

        assertEquals(AppText.copy.common.notDone, toasts.messages.first().text)
        assertFalse(viewModel.isDone.value)
    }
}

/** The repeat sheet as Koin builds it, its use cases over [repository]. */
private fun repeatExpenseViewModel(groupId: String, ruleId: String?, repository: FakeSharedRepository, categories: List<Category>, toasts: ToastMessages) = RepeatExpenseViewModel(
    groupId = groupId,
    ruleId = ruleId,
    categories = categories,
    toasts = toasts,
    observeSnapshot = ObserveSharedSnapshotUseCase(repository),
    loadDraft = LoadRepeatDraftUseCase(repository, GetHomeTodayUseCase()),
    homeToday = GetHomeTodayUseCase(),
    saveRepeat = SaveRepeatUseCase(repository),
    stopRepeat = StopRepeatUseCase(repository),
)
