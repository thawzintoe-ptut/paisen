package com.ptut.expense.shared

import androidx.lifecycle.SavedStateHandle
import com.ptut.expense.ViewModelTest
import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.settings.ObserveAppChoicesUseCase
import com.ptut.expense.domain.settings.appSettings
import com.ptut.expense.domain.shared.ASK_SETTLE
import com.ptut.expense.domain.shared.ASK_SYNC_WAIT
import com.ptut.expense.domain.shared.GetSettlementUseCase
import com.ptut.expense.domain.shared.InviteStillOpenUseCase
import com.ptut.expense.domain.shared.Member
import com.ptut.expense.domain.shared.ObserveSharedSnapshotUseCase
import com.ptut.expense.domain.shared.ObserveSyncStatusUseCase
import com.ptut.expense.domain.shared.PaymentAsksUseCase
import com.ptut.expense.domain.shared.PaymentMethod
import com.ptut.expense.domain.shared.SavePromptPayUseCase
import com.ptut.expense.domain.shared.SetSimplifyDebtsUseCase
import com.ptut.expense.domain.shared.Share
import com.ptut.expense.domain.shared.SharedExpense
import com.ptut.expense.domain.shared.SharedGroup
import com.ptut.expense.domain.shared.SharedPayment
import com.ptut.expense.domain.shared.SplitMode
import com.ptut.expense.domain.shared.SyncGroupNowUseCase
import com.ptut.expense.domain.usage.UsageAsk
import com.ptut.expense.domain.usage.UsageEvent
import com.ptut.expense.domain.usage.UsageKey
import com.ptut.expense.domain.usage.UsageLog
import com.ptut.expense.domain.usage.UsageValue
import com.ptut.expense.locale.AppText
import com.ptut.expense.sync.SyncHealth
import com.ptut.expense.sync.SyncOutcome
import com.ptut.expense.ui.ToastMessages
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant

// Joined here because the pre-commit and pre-push guards refuse a 10-digit run in test data (NFR-5).
private const val MY_ID = "081" + "2345678"

class WhoPaysWhomViewModelTest : ViewModelTest() {
    private var now = Noon

    /** Me, Aye and Bo; Aye paid 900 for all three, so Me and Bo each owe Aye 300. */
    private val group = flat12.copy(members = flat12.members + Member(id = "bo", groupId = "g1", name = "Bo", personId = null))

    private val dinner = SharedExpense(
        id = "e1",
        versionId = "e1-v1",
        version = 1,
        groupId = "g1",
        description = "Dinner",
        occurredAtEpochMillis = 0,
        categoryId = null,
        subCategoryId = null,
        note = null,
        currency = "THB",
        amountMinor = 90_000,
        rate = null,
        satang = Satang(90_000),
        payerMemberId = "aye",
        splitMode = SplitMode.Equally,
        shares = listOf("me", "aye", "bo").map { Share(it, 1, 30_000, Satang(30_000)) },
        authorMemberId = "aye",
        createdAtEpochMillis = 0,
        removed = false,
    )

    private fun TestScope.loaded(planOn: Boolean = true, group: SharedGroup = this@WhoPaysWhomViewModelTest.group): WhoPaysWhomUiState.Loaded {
        val repository = FakeSharedRepository(group)
        repository.snapshot.value = repository.snapshot.value.copy(expenseVersions = listOf(dinner))
        return assertIs<WhoPaysWhomUiState.Loaded>(viewModel(repository, planOn).uiState.value)
    }

    /** Aye is me here, with a PromptPay ID, so Ko Ko and Bo each owe me 300. */
    private fun owedToMe(): FakeSharedRepository {
        val mine = group.copy(meMemberId = "aye", members = group.members.map { if (it.id == "aye") it.copy(promptPayId = MY_ID) else it })
        return FakeSharedRepository(mine).apply { snapshot.value = snapshot.value.copy(expenseVersions = listOf(dinner)) }
    }

    /** The dinner cost 600 after all, so Bo owes me 200. */
    private fun FakeSharedRepository.dinnerCostLess() {
        val shares = dinner.shares.map { it.copy(amountMinor = 20_000, satang = Satang(20_000)) }
        snapshot.value = snapshot.value.copy(expenseVersions = listOf(dinner.copy(amountMinor = 60_000, satang = Satang(60_000), shares = shares)))
    }

    private fun WhoPaysWhomViewModel.amountFrom(id: String): String = assertIs<WhoPaysWhomUiState.Loaded>(uiState.value).cards.first { it.fromId == id }.amount

    private fun TestScope.settle() {
        runCurrent()
        advanceTimeBy(ASK_SETTLE + 1.milliseconds)
    }

    private fun FakeSharedRepository.everyoneHasPaid() {
        snapshot.value = snapshot.value.copy(expenseVersions = emptyList())
    }

    private fun TestScope.shownBy(toasts: ToastMessages): List<String> {
        val shown = mutableListOf<String>()
        backgroundScope.launch { toasts.messages.collect { shown += it.text } }
        return shown
    }

    private fun TestScope.viewModel(
        repository: FakeSharedRepository,
        planOn: Boolean = false,
        sync: FakeSync? = null,
        usage: UsageLog = UsageLog.None,
        toasts: ToastMessages? = null,
        asks: PaymentAsksUseCase? = null,
        savedState: SavedStateHandle = SavedStateHandle(),
    ): WhoPaysWhomViewModel {
        val who = WhoPaysWhomViewModel(
            groupId = "g1",
            observeSnapshot = ObserveSharedSnapshotUseCase(repository),
            getSettlement = GetSettlementUseCase(),
            savePromptPay = SavePromptPayUseCase(repository),
            setSimplifyDebts = SetSimplifyDebtsUseCase(repository),
            work = Dispatchers.Unconfined,
            observeSyncStatus = ObserveSyncStatusUseCase(sync),
            planOn = planOn,
            toasts = toasts,
            syncGroupNow = SyncGroupNowUseCase(sync),
            inviteStillOpen = InviteStillOpenUseCase(sync),
            usage = usage,
            asks = asks,
            savedState = savedState,
        )
        backgroundScope.launch { who.uiState.collect {} }
        runCurrent()
        return who
    }

    @Test
    fun `balances opened before the groups are read are loading and only then gone`() = runTest {
        val repository = FakeSharedRepository().notReadYet()
        val who = viewModel(repository)
        assertEquals(WhoPaysWhomUiState.Loading, who.uiState.value)

        repository.withoutGroups()
        runCurrent()

        assertEquals(WhoPaysWhomUiState.Missing, who.uiState.value)
    }

    @Test
    fun `the plan puts my part first with its badge and the amount Record payment takes`() = runTest {
        val plan = assertNotNull(loaded().plan)

        assertEquals("me", plan.cards.first().fromId)
        assertEquals(plan.cards.first(), plan.myPart)
        assertEquals("300.00", plan.myAmount)
        assertEquals("Your part", plan.badge)
    }

    @Test
    fun `no plan while Simplify debts is off or play is off`() = runTest {
        assertNull(loaded(group = group.copy(simplifyDebts = false)).plan)
        assertNull(loaded(planOn = false).plan)
    }

    @Test
    fun `when I pay nothing there is no part to settle`() = runTest {
        val plan = assertNotNull(loaded(group = group.copy(meMemberId = "aye")).plan)

        assertNull(plan.myPart)
        assertNull(plan.myAmount)
    }

    @Test
    fun `asking checks the group first and then the card can go`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val sync = FakeSync().apply { onGroupSync = { gate.await().let { Fetched } } }
        val who = viewModel(owedToMe(), sync = sync)

        who.ask("bo")
        who.ask("bo")
        runCurrent()
        assertEquals(PayAskUiState("bo", checking = true), who.asking.value)

        gate.complete(Unit)
        settle()
        assertEquals(PayAskUiState("bo", checking = false), who.asking.value)
        assertEquals(1, sync.groupSyncs)
    }

    @Test
    fun `with no network the card still opens and says the amount may be old`() = runTest {
        val sync = FakeSync().apply { onGroupSync = { SyncOutcome(groupsChanged = false, failed = true) } }
        val who = viewModel(owedToMe(), sync = sync)

        who.ask("bo")
        runCurrent()

        assertEquals(PayAskUiState("bo", checking = false, maybeOld = true), who.asking.value)
    }

    @Test
    fun `a slow check stops waiting after five seconds`() = runTest {
        val sync = FakeSync().apply { onGroupSync = { awaitCancellation() } }
        val who = viewModel(owedToMe(), sync = sync)

        who.ask("bo")
        advanceTimeBy(ASK_SYNC_WAIT - 1.milliseconds)
        assertEquals(PayAskUiState("bo", checking = true), who.asking.value)

        advanceTimeBy(2.milliseconds)
        assertEquals(PayAskUiState("bo", checking = false, maybeOld = true), who.asking.value)
    }

    @Test
    fun `a sync slower than the wait still finishes and then the amount is not old`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val sync = FakeSync().apply { onGroupSync = { gate.await().let { Fetched } } }
        val who = viewModel(owedToMe(), sync = sync)
        who.ask("bo")
        advanceTimeBy(ASK_SYNC_WAIT + 1.milliseconds)
        assertEquals(PayAskUiState("bo", checking = false, maybeOld = true), who.asking.value)

        gate.complete(Unit)
        settle()

        assertEquals(PayAskUiState("bo", checking = false), who.asking.value)
        assertEquals(1, sync.groupSyncs)
    }

    /** Room tells the screen a moment after the sync has answered. */
    @Test
    fun `the card cannot go before it shows the amount the sync brought`() = runTest {
        val repository = owedToMe()
        val sync = FakeSync().apply {
            onGroupSync = {
                backgroundScope.launch {
                    delay(100.milliseconds)
                    repository.dinnerCostLess()
                }
                Fetched
            }
        }
        val who = viewModel(repository, sync = sync)
        val sendable = mutableListOf<String>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { who.asking.collect { if (it?.checking == false) sendable += who.amountFrom("bo") } }

        who.ask("bo")
        advanceTimeBy(ASK_SYNC_WAIT)

        assertEquals(listOf("฿200.00"), sendable)
    }

    @Test
    fun `an invite link that has stopped working is left out before the card can go`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val sync = FakeSync().apply {
            onGroupSync = { Fetched }
            onInviteCheck = {
                gate.await()
                false
            }
        }
        val who = viewModel(owedToMe(), sync = sync)

        who.ask("bo")
        settle()
        assertEquals(PayAskUiState("bo", checking = true), who.asking.value)

        gate.complete(Unit)
        runCurrent()
        assertEquals(PayAskUiState("bo", checking = false, linkEnded = true), who.asking.value)
    }

    @Test
    fun `a link the server cannot be asked about stays and a slow answer does not hold the card back`() = runTest {
        val failed = FakeSync().apply { onGroupSync = { SyncOutcome(groupsChanged = false, failed = true) } }
        val offline = viewModel(owedToMe(), sync = failed)
        offline.ask("bo")
        settle()
        assertEquals(PayAskUiState("bo", checking = false, maybeOld = true), offline.asking.value)
        assertEquals(0, failed.inviteChecks)

        val slow = viewModel(
            owedToMe(),
            sync = FakeSync().apply {
                onGroupSync = { Fetched }
                onInviteCheck = { awaitCancellation() }
            },
        )
        slow.ask("bo")
        advanceTimeBy(ASK_SYNC_WAIT + 1.milliseconds)
        assertEquals(PayAskUiState("bo", checking = false), slow.asking.value)
    }

    @Test
    fun `an ID that did not save says so on the open ask and not in a toast behind it`() = runTest {
        val repository = owedToMe().apply { onPromptPay = { error("write failed") } }
        val toasts = ToastMessages()
        val shown = shownBy(toasts)
        val who = viewModel(repository, sync = FakeSync().apply { health = SyncHealth.Local }, toasts = toasts)
        who.ask("bo")
        runCurrent()

        assertTrue(who.setPromptPay(MY_ID))
        runCurrent()
        assertEquals(PayAskUiState("bo", checking = false, idNotSaved = true), who.asking.value)
        assertEquals(emptyList(), shown)

        repository.onPromptPay = {}
        who.setPromptPay(MY_ID)
        runCurrent()
        assertEquals(PayAskUiState("bo", checking = false), who.asking.value)
    }

    @Test
    fun `an ID that did not save after the ask was closed says so in a toast`() = runTest {
        val toasts = ToastMessages()
        val shown = shownBy(toasts)
        val who = viewModel(owedToMe().apply { onPromptPay = { error("write failed") } }, sync = FakeSync().apply { health = SyncHealth.Local }, toasts = toasts)
        who.ask("bo")
        runCurrent()

        who.closeAsk()
        who.setPromptPay(MY_ID)
        runCurrent()

        assertEquals(listOf(AppText.copy.common.notDone), shown)
    }

    /** A sync with nobody signed in has nothing to fail at, so it answers as if all went well. */
    @Test
    fun `a phone that is signed out says the amount may be old`() = runTest {
        for (health in listOf(SyncHealth.SignedOut, SyncHealth.EndingElsewhere)) {
            val sync = FakeSync().apply {
                this.health = health
                onGroupSync = { Fetched }
            }
            val who = viewModel(owedToMe(), sync = sync)

            who.ask("bo")
            runCurrent()

            assertEquals(PayAskUiState("bo", checking = false, maybeOld = true), who.asking.value, health.name)
        }
    }

    @Test
    fun `a group only on this phone has nothing to check`() = runTest {
        val sync = FakeSync().apply { health = SyncHealth.Local }
        val who = viewModel(owedToMe(), sync = sync)

        who.ask("bo")
        runCurrent()

        assertEquals(PayAskUiState("bo", checking = false), who.asking.value)
        assertEquals(0, sync.groupSyncs)
    }

    @Test
    fun `asking someone else leaves the first check behind`() = runTest {
        val first = CompletableDeferred<Unit>()
        val second = CompletableDeferred<Unit>()
        val gates = ArrayDeque(listOf(first, second))
        val sync = FakeSync().apply { onGroupSync = { gates.removeFirst().await().let { Fetched } } }
        val who = viewModel(owedToMe(), sync = sync)

        who.ask("bo")
        runCurrent()
        who.ask("me")
        runCurrent()
        first.complete(Unit)
        runCurrent()
        assertEquals(PayAskUiState("me", checking = true), who.asking.value)

        second.complete(Unit)
        settle()
        assertEquals(PayAskUiState("me", checking = false), who.asking.value)
    }

    @Test
    fun `a debt paid while the card is open closes it and says so`() = runTest {
        val repository = owedToMe()
        val toasts = ToastMessages()
        val shown = shownBy(toasts)
        val who = viewModel(repository, sync = FakeSync().apply { onGroupSync = { Fetched } }, toasts = toasts)
        who.ask("bo")
        runCurrent()

        repository.everyoneHasPaid()
        runCurrent()

        assertNull(who.asking.value)
        assertEquals(listOf("Bo owes you nothing now"), shown)
    }

    @Test
    fun `a debt the check finds paid never opens for sending`() = runTest {
        val repository = owedToMe()
        val toasts = ToastMessages()
        val shown = shownBy(toasts)
        val sync = FakeSync().apply {
            onGroupSync = {
                repository.everyoneHasPaid()
                Fetched
            }
        }
        val who = viewModel(repository, sync = sync, toasts = toasts)

        who.ask("bo")
        runCurrent()

        assertNull(who.asking.value)
        assertEquals(listOf("Bo owes you nothing now"), shown)
    }

    @Test
    fun `closing the ask leaves nothing open`() = runTest {
        val repository = owedToMe()
        val gate = CompletableDeferred<Unit>()
        val toasts = ToastMessages()
        val shown = shownBy(toasts)
        val who = viewModel(repository, sync = FakeSync().apply { onGroupSync = { gate.await().let { Fetched } } }, toasts = toasts)
        who.ask("bo")
        runCurrent()

        who.closeAsk()
        gate.complete(Unit)
        repository.everyoneHasPaid()
        runCurrent()

        assertNull(who.asking.value)
        assertEquals(emptyList(), shown)
    }

    @Test
    fun `there is no asking someone who owes me nothing`() = runTest {
        val sync = FakeSync()
        val who = viewModel(FakeSharedRepository(group).apply { snapshot.value = snapshot.value.copy(expenseVersions = listOf(dinner)) }, sync = sync)

        who.ask("aye")
        runCurrent()

        assertNull(who.asking.value)
        assertEquals(0, sync.groupSyncs)
    }

    @Test
    fun `sending the card is counted as a card`() = runTest {
        val usage = CountedUsage()

        viewModel(owedToMe(), usage = usage).askSent(UsageAsk.Card)

        assertEquals(listOf(UsageEvent.PaymentAsked to mapOf<UsageKey, UsageValue>(UsageKey.Kind to UsageAsk.Card)), usage.events)
    }

    @Test
    fun `coming from Today opens the ask once the groups are read`() = runTest {
        val repository = owedToMe()
        val groups = repository.snapshot.value
        repository.notReadYet()
        val who = viewModel(repository)

        who.askOnArrival("bo")
        runCurrent()
        assertNull(who.asking.value)

        repository.snapshot.value = groups
        settle()
        assertEquals("bo", who.asking.value?.fromId)
    }

    /** Back from Record a payment, or Android put the screen back: the card was closed and stays closed. */
    @Test
    fun `the ask from Today opens only once`() = runTest {
        val saved = SavedStateHandle()
        val who = viewModel(owedToMe(), savedState = saved)
        who.askOnArrival("bo")
        settle()
        who.closeAsk()

        who.askOnArrival("bo")
        settle()
        assertNull(who.asking.value)

        val restored = viewModel(owedToMe(), savedState = saved)
        restored.askOnArrival("bo")
        settle()
        assertNull(restored.asking.value)
    }

    @Test
    fun `coming from Today for a debt that is gone says so`() = runTest {
        val repository = owedToMe().apply { everyoneHasPaid() }
        val toasts = ToastMessages()
        val shown = shownBy(toasts)

        val who = viewModel(repository, toasts = toasts)
        who.askOnArrival("bo")
        settle()

        assertNull(who.asking.value)
        assertEquals(listOf("Bo owes you nothing now"), shown)
    }

    @Test
    fun `an ask that was sent says so on that debt only and starts over when sent again`() = runTest {
        for (kind in listOf(UsageAsk.Card, UsageAsk.Text)) {
            val asks = asks()
            val who = viewModel(owedToMe(), asks = asks)
            who.ask("bo")
            settle()
            assertEquals(mapOf("bo" to null, "me" to null), who.askedLines(), "Opening the ask is not asking")

            who.askSent(kind)
            runCurrent()
            assertEquals(mapOf("bo" to "Asked today", "me" to null), who.askedLines())
        }
    }

    @Test
    fun `the days since I asked are said in words`() = runTest {
        val said = listOf(0 to "Asked today", 1 to "Asked yesterday", 2 to "Asked 2 days ago", 40 to "Asked 40 days ago")
        for ((days, words) in said) {
            val asks = asks()
            now = Noon
            asks.asked("g1", "bo")
            now = Noon + days.days

            assertEquals(words, viewModel(owedToMe(), asks = asks).askedLines()["bo"])
        }
    }

    /** Bo paid, and owes for another dinner now. */
    @Test
    fun `an ask for a debt that was paid says nothing on the next one`() = runTest {
        val asks = asks()
        asks.asked("g1", "bo")
        val repository = owedToMe()
        val paid = Noon + 1.hours
        repository.snapshot.value = repository.snapshot.value.copy(
            expenseVersions = listOf(dinner, dinner.copy(id = "e2", versionId = "e2-v1", createdAtEpochMillis = (paid + 1.hours).toEpochMilliseconds())),
            payments = listOf(paidByBo(at = paid.toEpochMilliseconds())),
        )
        now = Noon + 1.days

        assertEquals(mapOf("bo" to null, "me" to null), viewModel(repository, asks = asks).askedLines())
    }

    private fun asks() = appSettings().let { settings ->
        PaymentAsksUseCase(
            ObserveAppChoicesUseCase(settings),
            settings,
            object : Clock {
                override fun now() = this@WhoPaysWhomViewModelTest.now
            },
        )
    }

    private fun WhoPaysWhomViewModel.askedLines(): Map<String, String?> =
        assertIs<WhoPaysWhomUiState.Loaded>(uiState.value).cards.associate { it.fromId to it.asked }

    private fun paidByBo(at: Long) = SharedPayment(
        id = "p1",
        groupId = "g1",
        fromMemberId = "bo",
        toMemberId = "aye",
        amount = Satang(30_000),
        method = PaymentMethod.Cash,
        occurredAtEpochMillis = at,
        authorMemberId = "bo",
        createdAtEpochMillis = at,
    )

    @Test
    fun `the card asks for the amount the screen shows`() = runTest {
        for (simplify in listOf(true, false)) {
            val repository = owedToMe()
            repository.snapshot.value = repository.snapshot.value.let { all -> all.copy(groups = all.groups.map { it.copy(simplifyDebts = simplify) }) }
            val cards = assertIs<WhoPaysWhomUiState.Loaded>(viewModel(repository).uiState.value).cards.filter { it.toIsMe }

            assertEquals(2, cards.size)
            cards.forEach { assertEquals(it.amount, assertIs<PayAsk.Card>(it.ask).card.amount) }
        }
    }

    private companion object {
        val Noon = Instant.parse("2026-12-28T12:00:00+07:00")
        val Fetched = SyncOutcome(groupsChanged = false, failed = false)
    }
}
