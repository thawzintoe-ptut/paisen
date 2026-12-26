package com.ptut.expense.shared

import com.ptut.expense.ViewModelTest
import com.ptut.expense.domain.shared.CreatePersonGroupUseCase
import com.ptut.expense.domain.shared.GetPeopleBalancesUseCase
import com.ptut.expense.domain.shared.ObserveSharedSnapshotUseCase
import com.ptut.expense.domain.shared.SetPersonArchivedUseCase
import com.ptut.expense.domain.shared.SharedSnapshot
import com.ptut.expense.locale.AppText
import com.ptut.expense.ui.ToastMessages
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class PeopleViewModelTest : ViewModelTest() {

    /** #48: one person in a baht group and a kyat group is two rows, each naming its own groups. */
    @Test
    fun `a person in groups of two moneys gets a row per money`() = runTest {
        val repository = FakeSharedRepository()
        repository.snapshot.value = SharedSnapshot(
            groups = listOf(flat12, yangonTrip),
            people = emptyList(),
            expenseVersions = listOf(flat12.dinner(paidBy = "aye", wholeMinor = 48_000), yangonTrip.dinner(paidBy = "me2", wholeMinor = 48_000)),
            payments = emptyList(),
            links = emptyMap(),
        )
        val viewModel = peopleViewModel(repository)
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()

        val rows = viewModel.uiState.value.rows
        assertEquals(listOf("name:aye:MMK", "name:aye:THB"), rows.map { it.key })
        assertEquals(listOf("Yangon trip" to "K24,000", "Flat 12" to "฿240.00"), rows.map { it.detail to it.amount })
        assertEquals(listOf(BalanceTone.Owed, BalanceTone.Owe), rows.map { it.tone })
    }

    @Test
    fun `balances are worked out off the main thread and the typed search does not wait for them`() = runTest {
        val worker = TestCoroutineScheduler()
        val repository = FakeSharedRepository()
        repository.snapshot.value = repository.snapshot.value.copy(expenseVersions = listOf(flat12.dinner(paidBy = "aye", wholeMinor = 48_000)))
        val viewModel = peopleViewModel(repository, work = StandardTestDispatcher(worker))
        backgroundScope.launch { viewModel.uiState.collect {} }
        viewModel.search("ay")
        runCurrent()
        assertEquals(PeopleUiState(query = "ay", loading = true), viewModel.uiState.value)

        worker.runCurrent()
        runCurrent()

        assertEquals("ay" to listOf("Aye"), viewModel.uiState.value.let { state -> state.query to state.rows.map { it.name } })
        assertEquals(false, viewModel.uiState.value.loading)
    }

    @Test
    fun `a new person opens only once they can be read`() = runTest {
        val repository = FakeSharedRepository().apply { newGroupId = "g9" }
        val viewModel = peopleViewModel(repository)
        val opened = mutableListOf<String>()

        viewModel.addPerson("Mali", personId = null) { opened += it }
        runCurrent()
        assertEquals(emptyList(), opened)

        repository.readBack("g9")
        runCurrent()

        assertEquals(listOf("g9"), opened)
    }

    @Test
    fun `an archive that fails says so`() = runTest {
        val repository = FakeSharedRepository().apply { failNextArchive = true }
        val toasts = ToastMessages()
        val viewModel = peopleViewModel(repository, toasts = toasts)

        viewModel.setArchived("aye", archived = true)
        runCurrent()

        assertEquals(AppText.copy.common.notDone, toasts.messages.first().text)
    }

    private fun peopleViewModel(repository: FakeSharedRepository, toasts: ToastMessages? = null, work: CoroutineDispatcher = Dispatchers.Main) = PeopleViewModel(
        observeSnapshot = ObserveSharedSnapshotUseCase(repository),
        getPeopleBalances = GetPeopleBalancesUseCase(),
        setPersonArchived = SetPersonArchivedUseCase(repository),
        createPersonGroup = CreatePersonGroupUseCase(repository),
        toasts = toasts,
        work = work,
    )
}
