package com.ptut.expense.shared

import com.ptut.expense.ViewModelTest
import com.ptut.expense.domain.Category
import com.ptut.expense.domain.HomeTime
import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.shared.AcknowledgeRefusedUseCase
import com.ptut.expense.domain.shared.GetGroupDetailUseCase
import com.ptut.expense.domain.shared.GetSyncAccessUseCase
import com.ptut.expense.domain.shared.Member
import com.ptut.expense.domain.shared.ObserveSharedSnapshotUseCase
import com.ptut.expense.domain.shared.ObserveSyncStatusUseCase
import com.ptut.expense.domain.shared.PollSyncUseCase
import com.ptut.expense.domain.shared.PutBackPaymentUseCase
import com.ptut.expense.domain.shared.RemovePaymentUseCase
import com.ptut.expense.domain.shared.SavePromptPayUseCase
import com.ptut.expense.domain.shared.Share
import com.ptut.expense.domain.shared.SharedExpense
import com.ptut.expense.domain.shared.SharedGroup
import com.ptut.expense.domain.shared.SharedSnapshot
import com.ptut.expense.domain.shared.SplitMode
import com.ptut.expense.domain.shared.SyncGroupNowUseCase
import com.ptut.expense.domain.shared.TrackGroupSeenUseCase
import com.ptut.expense.domain.today.GetHomeTodayUseCase
import com.ptut.expense.locale.AppText
import com.ptut.expense.ui.ToastMessages
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.time.Clock
import kotlin.time.Instant

/** Flat 12 with Mali too, so two people can owe you and the largest debt can be told apart. */
internal val flatOfThree = flat12.copy(
    simplifyDebts = false,
    lastSeenAtEpochMillis = SEEN,
    members = flat12.members + Member(id = "mali", groupId = "g1", name = "Mali", personId = null),
)

internal const val SEEN = 1_000L
internal const val NOW = 5_000L

private val fixedClock = object : Clock {
    override fun now(): Instant = Instant.fromEpochMilliseconds(NOW)
}

class GroupDetailViewModelTest : ViewModelTest() {

    @Test
    fun `the group opens on Expenses`() = runTest {
        val viewModel = viewModel()

        assertEquals(GroupTab.Expenses, viewModel.tab.value)
    }

    @Test
    fun `activity counts from the last visit until you leave the tab`() = runTest {
        val viewModel = viewModel()
        assertEquals(SEEN, viewModel.activitySince.value)

        viewModel.showTab(GroupTab.Activity)
        runCurrent()
        assertEquals(SEEN, viewModel.activitySince.value)

        viewModel.showTab(GroupTab.Balances)
        runCurrent()
        assertEquals(NOW, viewModel.activitySince.value)
        assertEquals(GroupTab.Balances, viewModel.tab.value)
    }

    @Test
    fun `moving between Expenses and Balances keeps the count`() = runTest {
        val viewModel = viewModel()

        viewModel.showTab(GroupTab.Balances)
        viewModel.showTab(GroupTab.Expenses)
        runCurrent()

        assertEquals(SEEN, viewModel.activitySince.value)
    }

    /** A group tapped on the Shared tab is already on the phone, so its header is there to grow into. */
    @Test
    fun `a group already on the phone is loaded from the first frame`() = runTest {
        val state = viewModel(collect = false).uiState.value

        assertEquals("Flat 12", assertIs<GroupDetailUiState.Loaded>(state).name)
    }

    /** "This group is gone" waits for the real answer; it never flashes while the group is worked out. */
    @Test
    fun `a group not found yet starts loading rather than gone`() = runTest {
        val unknown = GroupDetailViewModelFor("nope", FakeSharedRepository(flatOfThree))

        assertEquals(GroupDetailUiState.Loading, unknown.uiState.value)
    }

    @Test
    fun `a group opened before the groups are read is loading and only then gone`() = runTest {
        val repository = FakeSharedRepository().notReadYet()
        val viewModel = GroupDetailViewModelFor("g1", repository)
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()
        assertEquals(GroupDetailUiState.Loading, viewModel.uiState.value)

        repository.withoutGroups()
        runCurrent()

        assertEquals(GroupDetailUiState.Missing, viewModel.uiState.value)
    }

    @Test
    fun `the screen shows the group it opened`() = runTest {
        val state = loaded()

        assertEquals("g1", state.groupId)
        assertEquals("Flat 12", state.name)
    }

    @Test
    fun `removing a payment says so and a failed one says not done`() = runTest {
        val repository = FakeSharedRepository(flatOfThree)
        val toasts = ToastMessages()
        val viewModel = viewModel(repository = repository, toasts = toasts)

        viewModel.removePayment("p1")
        runCurrent()
        repository.failNextRemovePayment = true
        viewModel.removePayment("p2")
        runCurrent()

        assertEquals(listOf("p1"), repository.removedPayments)
        assertEquals(listOf(AppText.copy.shared.payment.removed, AppText.copy.common.notDone), toasts.messages.take(2).toList().map { it.text })
    }

    /** The group page stays open under Split a bill, where the category is made. */
    @Test
    fun `a bill in a category made after the group opened shows that category's icon`() = runTest {
        val gym = Category("gym", "Gym", "fitness_center")
        var held = Category.seed()
        val repository = FakeSharedRepository(flatOfThree)
        val viewModel = GroupDetailViewModelFor("g1", repository, categories = { held })
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()

        held = held + gym
        repository.snapshot.value = repository.snapshot.value.copy(expenseVersions = listOf(expense("Class", payer = "me", "me" to 5_000L, "aye" to 5_000L).copy(categoryId = gym.id)))
        runCurrent()

        val loaded = assertIs<GroupDetailUiState.Loaded>(viewModel.uiState.value)
        assertEquals(listOf("fitness_center"), loaded.days.flatMap { it.rows }.filterIsInstance<GroupFeedRow.Expense>().map { it.icon })
    }

    private fun TestScope.loaded(vararg expenses: SharedExpense, group: SharedGroup = flatOfThree): GroupDetailUiState.Loaded =
        assertIs<GroupDetailUiState.Loaded>(viewModel(*expenses, group = group).uiState.value)

    private fun TestScope.viewModel(
        vararg expenses: SharedExpense,
        group: SharedGroup = flatOfThree,
        repository: FakeSharedRepository = FakeSharedRepository(group),
        toasts: ToastMessages? = null,
        collect: Boolean = true,
    ): GroupDetailViewModel {
        repository.snapshot.value = SharedSnapshot(groups = listOf(group), people = emptyList(), expenseVersions = expenses.toList(), payments = emptyList(), links = emptyMap())
        val viewModel = GroupDetailViewModelFor(group.id, repository, toasts)
        if (collect) backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()
        return viewModel
    }

    private fun GroupDetailViewModelFor(
        groupId: String,
        repository: FakeSharedRepository,
        toasts: ToastMessages? = null,
        categories: () -> List<Category> = { emptyList() },
    ): GroupDetailViewModel =
        GroupDetailViewModel(
            groupId = groupId,
            categories = categories,
            observeSnapshot = ObserveSharedSnapshotUseCase(repository),
            observeSyncStatus = ObserveSyncStatusUseCase(),
            getSyncAccess = GetSyncAccessUseCase(),
            pollSync = PollSyncUseCase(),
            trackSeen = TrackGroupSeenUseCase(repository, fixedClock),
            getGroupDetail = GetGroupDetailUseCase(GetHomeTodayUseCase(fixedClock)),
            syncGroupNow = SyncGroupNowUseCase(),
            acknowledgeRefused = AcknowledgeRefusedUseCase(),
            savePromptPay = SavePromptPayUseCase(repository),
            removePaymentUseCase = RemovePaymentUseCase(repository),
            putBackPayment = PutBackPaymentUseCase(repository),
            clock = fixedClock,
            toasts = toasts,
            work = Dispatchers.Main,
        )
}

/** Noon in Bangkok on 12 November of [year]; 2020 and 2026 both fall on a Thursday. */
internal fun noon(year: Int): Long = LocalDateTime(year, 11, 12, 12, 0).toInstant(HomeTime).toEpochMilliseconds()

/** An expense in baht, each share in minor units; the whole is what the shares add up to. */
internal fun expense(id: String, payer: String, vararg shares: Pair<String, Long>, author: String = payer, createdAt: Long = 0): SharedExpense {
    val whole = shares.sumOf { it.second }
    return SharedExpense(
        id = id,
        versionId = "$id-v1",
        version = 1,
        groupId = "g1",
        description = id,
        occurredAtEpochMillis = createdAt,
        categoryId = null,
        subCategoryId = null,
        note = null,
        currency = "THB",
        amountMinor = whole,
        rate = null,
        satang = Satang.ofMinorUnits(whole),
        payerMemberId = payer,
        splitMode = SplitMode.Equally,
        shares = shares.map { (member, minor) -> Share(member, 1, minor, Satang.ofMinorUnits(minor)) },
        authorMemberId = author,
        createdAtEpochMillis = createdAt,
        removed = false,
    )
}
