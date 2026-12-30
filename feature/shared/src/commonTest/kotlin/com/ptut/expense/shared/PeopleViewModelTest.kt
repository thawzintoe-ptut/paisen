package com.ptut.expense.shared

import com.ptut.expense.ViewModelTest
import com.ptut.expense.domain.shared.AnswerSamePersonUseCase
import com.ptut.expense.domain.shared.CreatePersonGroupUseCase
import com.ptut.expense.domain.shared.GetPeopleBalancesUseCase
import com.ptut.expense.domain.shared.Member
import com.ptut.expense.domain.shared.ObserveSharedSnapshotUseCase
import com.ptut.expense.domain.shared.Person
import com.ptut.expense.domain.shared.PersonMatch
import com.ptut.expense.domain.shared.SeparatePersonUseCase
import com.ptut.expense.domain.shared.SetPersonArchivedUseCase
import com.ptut.expense.domain.shared.SetPersonHiddenUseCase
import com.ptut.expense.domain.shared.SharedSnapshot
import com.ptut.expense.domain.today.GetHomeTodayUseCase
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
import kotlin.test.assertNotNull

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
    fun `a settled person who has gone quiet is counted apart from the others`() = runTest {
        val viewModel = peopleViewModel(FakeSharedRepository())
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()

        assertEquals(emptyList<String>() to listOf("Aye"), viewModel.uiState.value.let { state -> state.rows.map { it.name } to state.inactive.map { it.name } })
    }

    @Test
    fun `people who start alike take two letters wherever People lists them`() = runTest {
        val viewModel = peopleViewModel(FakeSharedRepository(flatWith("Aye", "Aung", "Mali")), homeToday = fixtureToday)
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()

        val letters = mapOf("Aye" to "Ay", "Aung" to "Au", "Mali" to "M")
        val state = viewModel.uiState.value
        assertEquals(letters to letters, state.rows.associate { it.name to it.face.letters } to state.everyone.associate { it.name to it.face.letters })
    }

    /** Nilar typed in Flat 12 and Nilar's account in Yangon trip. */
    private fun twoNilars() = FakeSharedRepository().apply {
        val typed = Member(id = "nilar", groupId = "g1", name = "Nilar", personId = "p1")
        val joined = Member(id = "nilar2", groupId = "g2", name = "Nilar", personId = null, claimedByUid = "uid-1")
        snapshot.value = SharedSnapshot(
            groups = listOf(flat12.copy(members = flat12.members.take(1) + typed), yangonTrip.copy(members = yangonTrip.members.take(1) + joined)),
            people = listOf(Person("p1", "Nilar")),
            expenseVersions = emptyList(),
            payments = emptyList(),
            links = emptyMap(),
        )
    }

    @Test
    fun `one name on two people is asked about and a yes makes them one`() = runTest {
        val viewModel = peopleViewModel(twoNilars(), homeToday = fixtureToday)
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()
        val text = AppText.copy.shared.person
        val question = assertNotNull(viewModel.uiState.value.question)
        assertEquals(text.samePerson("Nilar") to text.inTwoGroups("Yangon trip", "Flat 12"), question.title to question.line)

        viewModel.answerSamePerson(question.one, question.other, same = true)
        runCurrent()

        val state = viewModel.uiState.value
        assertEquals(null, state.question)
        assertEquals(listOf(text.joinedHere("Nilar, Nilar")), state.rows.map { it.joined })

        viewModel.separate(state.rows.single().id)
        runCurrent()

        assertEquals(2, viewModel.uiState.value.rows.size)
        assertEquals(null, viewModel.uiState.value.question)
    }

    @Test
    fun `nothing is left to archive on an archived name joined with someone active`() = runTest {
        val repository = twoNilars()
        repository.snapshot.value = repository.snapshot.value.copy(people = listOf(Person("p1", "Nilar", archived = true)), personMatches = listOf(PersonMatch("p1", "uid:uid-1", same = true)))
        val viewModel = peopleViewModel(repository, homeToday = fixtureToday)
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()

        assertEquals(listOf(false to emptyList()), viewModel.uiState.value.rows.map { it.archived to it.personIds })
    }

    @Test
    fun `a settled person can be hidden and shown again and one who owes cannot be hidden`() = runTest {
        val viewModel = peopleViewModel(FakeSharedRepository(), homeToday = fixtureToday)
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()
        val aye = viewModel.uiState.value.rows.single()
        assertEquals(true, aye.canHide)

        viewModel.setHidden(aye.id, hidden = true)
        runCurrent()
        assertEquals(listOf(true to AppText.copy.shared.person.hidden), viewModel.uiState.value.inactive.map { it.hidden to it.detail })

        viewModel.setHidden(aye.id, hidden = false)
        runCurrent()
        assertEquals(listOf("Aye"), viewModel.uiState.value.rows.map { it.name })

        val owing = FakeSharedRepository().apply { snapshot.value = snapshot.value.copy(expenseVersions = listOf(flat12.dinner(paidBy = "aye", wholeMinor = 48_000))) }
        val other = peopleViewModel(owing, homeToday = fixtureToday)
        backgroundScope.launch { other.uiState.collect {} }
        runCurrent()
        assertEquals(listOf(false), other.uiState.value.rows.map { it.canHide })
    }

    @Test
    fun `everyone can be picked as the same person while a search is on`() = runTest {
        val viewModel = peopleViewModel(FakeSharedRepository(twoThaws), homeToday = fixtureToday)
        backgroundScope.launch { viewModel.uiState.collect {} }
        viewModel.search("nobody")
        runCurrent()

        assertEquals(0 to 2, viewModel.uiState.value.let { it.rows.size to it.everyone.size })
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

        viewModel.setArchived(listOf("aye"), archived = true)
        runCurrent()

        assertEquals(AppText.copy.common.notDone, toasts.messages.first().text)
    }

    private fun peopleViewModel(repository: FakeSharedRepository, toasts: ToastMessages? = null, work: CoroutineDispatcher = Dispatchers.Main, homeToday: GetHomeTodayUseCase = GetHomeTodayUseCase()) = PeopleViewModel(
        observeSnapshot = ObserveSharedSnapshotUseCase(repository),
        getPeopleBalances = GetPeopleBalancesUseCase(homeToday),
        setPersonArchived = SetPersonArchivedUseCase(repository),
        answerSame = AnswerSamePersonUseCase(repository),
        separatePerson = SeparatePersonUseCase(repository),
        setPersonHidden = SetPersonHiddenUseCase(repository),
        createPersonGroup = CreatePersonGroupUseCase(repository),
        toasts = toasts,
        work = work,
    )
}
