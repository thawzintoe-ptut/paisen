package com.ptut.expense.shared

import com.ptut.expense.ViewModelTest
import com.ptut.expense.domain.shared.CreateGroupUseCase
import com.ptut.expense.domain.shared.CreatePersonGroupUseCase
import com.ptut.expense.domain.shared.DismissRefusedChangeUseCase
import com.ptut.expense.domain.shared.GetSharedHomeUseCase
import com.ptut.expense.domain.shared.GroupType
import com.ptut.expense.domain.shared.Member
import com.ptut.expense.domain.shared.NewMember
import com.ptut.expense.domain.shared.ObserveRefusedChangesUseCase
import com.ptut.expense.domain.shared.ObserveSharedSnapshotUseCase
import com.ptut.expense.domain.shared.ObserveSyncStatusUseCase
import com.ptut.expense.domain.shared.PollSyncUseCase
import com.ptut.expense.domain.shared.SharedExpense
import com.ptut.expense.domain.shared.SharedGroup
import com.ptut.expense.domain.shared.SharedRepository
import com.ptut.expense.domain.shared.SharedSnapshot
import com.ptut.expense.domain.today.GetHomeTodayUseCase
import com.ptut.expense.locale.AppText
import com.ptut.expense.sync.RefusedChange
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SharedViewModelTest : ViewModelTest() {

    /** #48: ฿240 and K24,000 are not ฿24,240, so the home shows one figure per money, the home's first. */
    @Test
    fun `a baht group and a kyat group give two overall lines and two rows for the same person`() = runTest {
        val repository = FakeSharedRepository()
        repository.snapshot.value = SharedSnapshot(
            groups = listOf(yangonTrip, flat12),
            people = emptyList(),
            expenseVersions = listOf(flat12.dinner(paidBy = "me", wholeMinor = 48_000), yangonTrip.dinner(paidBy = "me2", wholeMinor = 48_000)),
            payments = emptyList(),
            links = emptyMap(),
        )
        val viewModel = sharedViewModel(repository)
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()

        val ready = assertIs<SharedUiState.Ready>(viewModel.uiState.value)
        assertEquals(listOf("THB" to "You're owed ฿240.00", "MMK" to "You're owed K24,000"), ready.overall.map { it.money.code to it.owedLine })
        assertEquals(listOf("Overall, you are owed", "Overall, you are owed"), ready.overall.map { it.label })
        assertEquals(listOf(null, null), ready.overall.map { it.oweLine })
        // Owed only: the line under the net would say the same figure again.
        assertEquals(listOf(false, false), ready.overall.map { it.showHalves })
        assertEquals(listOf("Aye", "Aye"), ready.people.map { it.name })
        assertNull(ready.payNext)
    }

    /** Not "nothing shared yet" before the groups are read: that would be wrong for a frame. */
    @Test
    fun `the tab is loading until the groups are read`() = runTest {
        assertEquals(SharedUiState.Loading, sharedViewModel(FakeSharedRepository()).uiState.value)
    }

    @Test
    fun `the balances are worked out off the main thread`() = runTest {
        val worker = TestCoroutineScheduler()
        val viewModel = sharedViewModel(FakeSharedRepository(), work = StandardTestDispatcher(worker))
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()
        assertEquals(SharedUiState.Loading, viewModel.uiState.value)

        worker.runCurrent()
        runCurrent()

        assertIs<SharedUiState.Ready>(viewModel.uiState.value)
    }

    @Test
    fun `before any group the tab is the first visit`() = runTest {
        val viewModel = sharedViewModel(FakeSharedRepository().also { it.snapshot.value = it.snapshot.value.copy(groups = emptyList()) })
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()

        assertIs<SharedUiState.Empty>(viewModel.uiState.value)
    }

    /** You owe Aye 300 and nobody else: the card names the only payment. */
    @Test
    fun `one debt gives one next step that opens the payment to that person`() = runTest {
        val viewModel = sharedViewModel(repository(expense("rent", payer = "aye", "me" to 30_000, "aye" to 30_000, "mali" to 30_000)))
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()

        val ready = assertIs<SharedUiState.Ready>(viewModel.uiState.value)
        val pay = assertNotNull(ready.payNext)
        assertEquals("Pay Aye ฿300.00", pay.title)
        assertNull(pay.line)
        assertEquals(Triple("g1", "me", "aye"), Triple(pay.groupId, pay.fromMemberId, pay.toMemberId))
        assertEquals("you owe ฿300.00", ready.overall.single().oweLine)
        // Mali is square, so she comes after the money still open.
        assertEquals(listOf("Aye" to false, "Mali" to true), ready.people.map { it.name to it.settled })
    }

    /** The row slides, so everyone is in it: who owes you, then who you owe, then the settled ones. */
    @Test
    fun `the people row holds everyone and ends with the settled ones`() = runTest {
        val names = listOf("Bo", "Aye", "Nok", "Ken", "Mali")
        val group = flat12.copy(members = flat12.members.filter { it.id == "me" } + names.map { Member(id = it.lowercase(), groupId = "g1", name = it, personId = null) })
        val viewModel = sharedViewModel(
            snapshotRepository(
                listOf(group.copy(simplifyDebts = false)),
                expense("taxi", payer = "me", "me" to 5_000, "nok" to 5_000),
                expense("rent", payer = "ken", "me" to 30_000, "ken" to 30_000),
            ),
        )
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()

        val people = assertIs<SharedUiState.Ready>(viewModel.uiState.value).people
        assertEquals(listOf("Nok", "Ken", "Aye", "Bo", "Mali"), people.map { it.name })
        assertEquals(listOf(BalanceTone.Owed, BalanceTone.Owe) + List(3) { BalanceTone.Settled }, people.map { it.tone })
    }

    @Test
    fun `a settled person who has gone quiet leaves the people row until you search`() = runTest {
        val viewModel = sharedViewModel(repository(expense("dinner", payer = "me", "me" to 30_000, "aye" to 30_000)), homeToday = GetHomeTodayUseCase())
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()
        assertEquals(listOf("Aye"), assertIs<SharedUiState.Ready>(viewModel.uiState.value).people.map { it.name })

        viewModel.search("mal")
        runCurrent()

        assertEquals(listOf("Mali"), assertIs<SharedUiState.Ready>(viewModel.uiState.value).people.map { it.name })
    }

    @Test
    fun `people who start alike keep their two letters in a search`() = runTest {
        val viewModel = sharedViewModel(FakeSharedRepository(flatWith("Aye", "Aung", "Mali")))
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()
        val people = assertIs<SharedUiState.Ready>(viewModel.uiState.value).people
        assertEquals(mapOf("Aye" to "Ay", "Aung" to "Au", "Mali" to "M"), people.associate { it.name to it.face.letters })

        viewModel.search("aun")
        runCurrent()

        assertEquals(listOf("Au"), assertIs<SharedUiState.Ready>(viewModel.uiState.value).people.map { it.face.letters })
    }

    @Test
    fun `a person you never shared a bill with has no settled tick`() = runTest {
        val viewModel = sharedViewModel(repository())
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()

        val people = assertIs<SharedUiState.Ready>(viewModel.uiState.value).people
        assertEquals(listOf("Aye" to false, "Mali" to false), people.map { it.name to it.settled })
    }

    /** You owe Aye 300 and Mali 50: the largest comes first, the rest is a count. */
    @Test
    fun `several debts name the largest and count the others`() = runTest {
        val viewModel = sharedViewModel(
            repository(
                expense("rent", payer = "aye", "me" to 30_000, "aye" to 30_000, "mali" to 30_000),
                expense("taxi", payer = "mali", "me" to 5_000, "mali" to 5_000),
            ),
        )
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()

        val pay = assertNotNull(assertIs<SharedUiState.Ready>(viewModel.uiState.value).payNext)
        assertEquals("Pay Aye ฿300.00", pay.title)
        assertEquals("and 1 more", pay.line)
        assertEquals("aye", pay.toMemberId)
    }

    /** You owe Aye 500 on the trip and she owes you 300 in the flat: the card pays the trip's 500, not the net 200. */
    @Test
    fun `the card shows the debt in the group it pays when the person owes you back elsewhere`() = runTest {
        val trip = bahtTrip(ayeName = "Aye")
        val viewModel = sharedViewModel(snapshotRepository(listOf(flat12, trip), flat12.dinner(paidBy = "me", wholeMinor = 60_000), trip.dinner(paidBy = "aye3", wholeMinor = 100_000)))
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()

        val pay = assertNotNull(assertIs<SharedUiState.Ready>(viewModel.uiState.value).payNext)
        assertEquals("Pay Aye ฿500.00", pay.title)
        assertEquals("500.00", pay.amount)
        assertEquals(Triple("g3", "me3", "aye3"), Triple(pay.groupId, pay.fromMemberId, pay.toMemberId))
    }

    /** You owe Aye in baht and in dollars: she is one person, so nobody else is counted. */
    @Test
    fun `and N more counts people not currencies`() = runTest {
        val trip = bahtTrip(ayeName = "Aye").copy(currency = "USD")
        val viewModel = sharedViewModel(snapshotRepository(listOf(flat12, trip), flat12.dinner(paidBy = "aye", wholeMinor = 60_000), trip.dinner(paidBy = "aye3", wholeMinor = 10_000)))
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()

        val pay = assertNotNull(assertIs<SharedUiState.Ready>(viewModel.uiState.value).payNext)
        assertNull(pay.line)
    }

    @Test
    fun `a name written in another case in another group still finds the person to pay`() = runTest {
        val trip = bahtTrip(ayeName = "aye")
        val viewModel = sharedViewModel(snapshotRepository(listOf(flat12, trip), flat12.dinner(paidBy = "me", wholeMinor = 20_000), trip.dinner(paidBy = "aye3", wholeMinor = 100_000)))
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()

        val pay = assertNotNull(assertIs<SharedUiState.Ready>(viewModel.uiState.value).payNext)
        assertEquals("Pay aye ฿500.00", pay.title)
        assertEquals("aye3", pay.toMemberId)
    }

    /** You owe Aye 100 and Mali owes you 100: the net is zero, and both payments are still to make. */
    @Test
    fun `a group is not settled up while what you owe hides behind what you are owed`() = runTest {
        val viewModel = sharedViewModel(
            repository(
                expense("rent", payer = "aye", "me" to 10_000, "aye" to 10_000),
                expense("taxi", payer = "me", "me" to 10_000, "mali" to 10_000),
            ),
        )
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()

        val ready = assertIs<SharedUiState.Ready>(viewModel.uiState.value)
        val row = ready.groups.single()
        assertFalse(row.settled)
        assertEquals(Triple("฿100.00", AppText.copy.shared.youOwe, BalanceTone.Owe), Triple(row.amount, row.word, row.tone))
        assertEquals(AppText.copy.shared.evenOut, ready.overall.single().label)
    }

    @Test
    fun `a group with nothing in it yet is not settled up`() = runTest {
        val viewModel = sharedViewModel(repository())
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()

        val row = assertIs<SharedUiState.Ready>(viewModel.uiState.value).groups.single()
        assertFalse(row.settled)
        assertEquals(AppText.copy.shared.detail.nothingToSettle, row.word)
    }

    @Test
    fun `a group is settled up once it has bills and no payment is yours`() = runTest {
        val viewModel = sharedViewModel(repository(expense("rent", payer = "aye", "aye" to 10_000, "mali" to 10_000)))
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()

        val row = assertIs<SharedUiState.Ready>(viewModel.uiState.value).groups.single()
        assertTrue(row.settled)
        assertEquals(AppText.copy.shared.settledUp, row.word)
    }

    @Test
    fun `the payment to make names which of two people with one name it goes to`() = runTest {
        val viewModel = sharedViewModel(snapshotRepository(listOf(twoThaws), expense("rent", payer = "thaw2", "me" to 30_000, "thaw2" to 30_000)))
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()

        val pay = assertNotNull(assertIs<SharedUiState.Ready>(viewModel.uiState.value).payNext)
        assertEquals("Pay Thaw (2) ฿300.00", pay.title)
        assertEquals("thaw2", pay.toMemberId)
    }

    @Test
    fun `a second start while the first group is saving creates one group`() = runTest {
        val saving = CompletableDeferred<String>()
        var creates = 0
        val fake = FakeSharedRepository()
        val repository = object : SharedRepository by fake {
            override suspend fun createGroup(name: String, type: GroupType, icon: String, members: List<NewMember>, currency: String): String {
                creates++
                return saving.await()
            }
        }
        val viewModel = SharedViewModel(
            observeSnapshot = ObserveSharedSnapshotUseCase(fake),
            observeSyncStatus = ObserveSyncStatusUseCase(),
            pollSync = PollSyncUseCase(),
            getSharedHome = GetSharedHomeUseCase(GetHomeTodayUseCase()),
            createGroupUseCase = CreateGroupUseCase(repository),
            createPersonGroup = CreatePersonGroupUseCase(fake),
        )
        val opened = mutableListOf<String>()

        viewModel.createGroup("Trip", GroupType.Trip, "work", emptyList(), "THB") { opened += it }
        runCurrent()
        viewModel.createGroup("Trip", GroupType.Trip, "work", emptyList(), "THB") { opened += it }
        saving.complete("g9")
        fake.readBack("g9")
        runCurrent()

        assertEquals(1, creates)
        assertEquals(listOf("g9"), opened)
    }

    @Test
    fun `a new group and a new person open only once they can be read`() = runTest {
        val repository = FakeSharedRepository().apply { newGroupId = "g9" }
        val viewModel = sharedViewModel(repository)
        val opened = mutableListOf<String>()

        viewModel.createGroup("Trip", GroupType.Trip, "work", emptyList(), "THB") { opened += "group $it" }
        viewModel.addPerson("Mali", personId = null) { opened += "person $it" }
        runCurrent()
        assertEquals(emptyList(), opened)

        repository.readBack("g9")
        runCurrent()

        assertEquals(listOf("group g9", "person g9"), opened)
    }

    /** "Trip" in baht: this phone and Aye under a name [ayeName] may spell differently. */
    private fun bahtTrip(ayeName: String) = flat12.copy(
        id = "g3",
        name = "Trip",
        type = GroupType.Trip,
        meMemberId = "me3",
        members = listOf(Member(id = "me3", groupId = "g3", name = "Ko Ko", personId = null), Member(id = "aye3", groupId = "g3", name = ayeName, personId = null)),
    )

    private fun snapshotRepository(groups: List<SharedGroup>, vararg expenses: SharedExpense) = FakeSharedRepository().also {
        it.snapshot.value = SharedSnapshot(groups = groups, people = emptyList(), expenseVersions = expenses.toList(), payments = emptyList(), links = emptyMap())
    }

    private fun repository(vararg expenses: SharedExpense) = FakeSharedRepository(flatOfThree.copy(simplifyDebts = false)).also {
        it.snapshot.value = it.snapshot.value.copy(expenseVersions = expenses.toList())
    }

    private fun sharedViewModel(repository: FakeSharedRepository, work: CoroutineDispatcher = Dispatchers.Main, homeToday: GetHomeTodayUseCase = fixtureToday) = SharedViewModel(
        observeSnapshot = ObserveSharedSnapshotUseCase(repository),
        observeSyncStatus = ObserveSyncStatusUseCase(),
        pollSync = PollSyncUseCase(),
        getSharedHome = GetSharedHomeUseCase(homeToday),
        createGroupUseCase = CreateGroupUseCase(repository),
        createPersonGroup = CreatePersonGroupUseCase(repository),
        work = work,
    )

    /** #194: a member removed while offline: the group is gone, and what they typed must not go unseen. */
    @Test
    fun `a change refused by a group no longer here is listed and Done puts it away`() = runTest {
        val repository = FakeSharedRepository()
        val sync = FakeSync().apply {
            refusedChanges.value = listOf(
                RefusedChange("version:v1", "gone", "QA4", "Dinner", amountMinor = 8_000, currency = "THB"),
                RefusedChange("version:v2", "g1", "Flat", "Rent", amountMinor = 100, currency = "THB"),
            )
        }
        val viewModel = SharedViewModel(
            observeSnapshot = ObserveSharedSnapshotUseCase(repository),
            observeSyncStatus = ObserveSyncStatusUseCase(),
            pollSync = PollSyncUseCase(),
            getSharedHome = GetSharedHomeUseCase(GetHomeTodayUseCase()),
            createGroupUseCase = CreateGroupUseCase(repository),
            createPersonGroup = CreatePersonGroupUseCase(repository),
            observeRefused = ObserveRefusedChangesUseCase(sync),
            dismissRefused = DismissRefusedChangeUseCase(sync),
            work = Dispatchers.Main,
        )
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()

        // The group still here ("g1") shows its own on its screen.
        assertEquals(listOf("QA4 didn't accept: Dinner ฿80.00"), viewModel.uiState.value.lost.map { it.line })

        viewModel.dismissLost("version:v1")
        runCurrent()

        assertEquals(emptyList(), viewModel.uiState.value.lost)
    }
}
