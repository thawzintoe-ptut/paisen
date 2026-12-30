package com.ptut.expense.di

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.ptut.expense.ViewModelTest
import com.ptut.expense.agent.agentModule
import com.ptut.expense.confirm.ConfirmSlipViewModel
import com.ptut.expense.domain.Direction
import com.ptut.expense.domain.QueuedSlip
import com.ptut.expense.domain.ReviewReason
import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.domainModule
import com.ptut.expense.domain.ledger.FakeLedger
import com.ptut.expense.domain.ledger.LedgerRepository
import com.ptut.expense.domain.shared.FakeSlipPayments
import com.ptut.expense.domain.shared.GroupType
import com.ptut.expense.domain.shared.Member
import com.ptut.expense.domain.shared.PaymentMethod
import com.ptut.expense.domain.shared.Share
import com.ptut.expense.domain.shared.SharedExpense
import com.ptut.expense.domain.shared.SharedGroup
import com.ptut.expense.domain.shared.SharedPayment
import com.ptut.expense.domain.shared.SharedRepository
import com.ptut.expense.domain.shared.SharedSnapshot
import com.ptut.expense.domain.shared.SlipPayments
import com.ptut.expense.domain.shared.SplitMode
import com.ptut.expense.domain.slip.ThaiReading
import com.ptut.expense.domain.usage.UsageAsk
import com.ptut.expense.home.HomeUiState
import com.ptut.expense.home.HomeViewModel
import com.ptut.expense.home.NoSlipsUiModel
import com.ptut.expense.shared.RecordPaymentViewModel
import com.ptut.expense.shared.WhoPaysWhomUiState
import com.ptut.expense.shared.WhoPaysWhomViewModel
import com.ptut.expense.sync.GroupSyncStatus
import com.ptut.expense.sync.JoinChoice
import com.ptut.expense.sync.RefusedChange
import com.ptut.expense.sync.SharedSyncApi
import com.ptut.expense.sync.SyncHealth
import com.ptut.expense.sync.SyncOutcome
import com.ptut.expense.sync.flags.FeatureFlags
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.koin.core.Koin
import org.koin.core.parameter.parametersOf
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.seconds

/** What only the graph decides for a group debt. Both screens have a default that hides a line left out of a module. */
@OptIn(ExperimentalCoroutinesApi::class)
class DebtWiringTest : ViewModelTest() {

    @Test
    fun `recording a payment syncs the group first`() = runTest {
        val sync = CountingSync()
        inGraph(FeatureFlags.Defaults, sync) {
            get<RecordPaymentViewModel> { parametersOf("flat", "me", "aye", "") }
            runCurrent()
        }

        assertEquals(listOf("flat"), sync.synced)
    }

    @Test
    fun `a yes on a slip syncs the group first unless it is only on this phone`() = runTest {
        suspend fun syncedByYes(health: SyncHealth): List<String> {
            val sync = CountingSync(health)
            inGraph(FeatureFlags.Defaults, sync, InFlat12(me = "payer"), queued = listOf(fromAye)) {
                get<ConfirmSlipViewModel> { parametersOf(fromAye.id) }.payDebt(keepInSpending = false)
                runCurrent()
            }
            return sync.synced
        }

        assertEquals(listOf("flat"), syncedByYes(SyncHealth.UpToDate))
        assertEquals(emptyList(), syncedByYes(SyncHealth.Local))
    }

    @Test
    fun `Check slip asks about each direction until its own switch goes off`() = runTest {
        suspend fun question(slip: QueuedSlip, flags: FeatureFlags, me: String): String? =
            inGraph(flags, shared = InFlat12(me), queued = listOf(slip)) { get<ConfirmSlipViewModel> { parametersOf(slip.id) }.uiState.value.debtMatch?.question }
        val toAye = fromAye.copy(direction = Direction.Expense)

        assertEquals("Is this the ฿240.00 Aye owes you in Flat 12?", question(fromAye, FeatureFlags(mapOf("slip_group_debt_on" to "false")), me = "payer"))
        assertNull(question(fromAye, FeatureFlags(mapOf("slip_paid_back_on" to "false")), me = "payer"))
        assertEquals("Is this your ฿240.00 payment to Aye in Flat 12?", question(toAye, FeatureFlags(mapOf("slip_paid_back_on" to "false")), me = "sharer"))
        assertNull(question(toAye, FeatureFlags(mapOf("slip_group_debt_on" to "false")), me = "sharer"))
    }

    @Test
    fun `Check slip asks about a part until its switch goes off`() = runTest {
        val part = fromAye.copy(amount = Satang.ofMinorUnits(20_000))
        suspend fun question(flags: FeatureFlags): String? =
            inGraph(flags, shared = InFlat12(me = "payer"), queued = listOf(part)) { get<ConfirmSlipViewModel> { parametersOf(part.id) }.uiState.value.debtMatch?.question }

        assertEquals("Is this ฿200.00 of the ฿240.00 Aye owes you in Flat 12?", question(FeatureFlags.Defaults))
        assertNull(question(FeatureFlags(mapOf("slip_part_payment_on" to "false"))))
        assertNull(question(FeatureFlags(mapOf("slip_paid_back_on" to "false"))))
    }

    /** Aye recorded it on her phone, and the slip prints a legal name this phone has never seen. */
    @Test
    fun `a yes that finds the friend's own entry asks whether the slip is for it`() = runTest {
        val shared = InFlat12(me = "payer")
        val legalName = fromAye.copy(merchant = "MS. ANONG W")
        inGraph(FeatureFlags.Defaults, CountingSync(onSync = shared::ayePaidBack), shared, queued = listOf(legalName)) {
            val check = get<ConfirmSlipViewModel> { parametersOf(legalName.id) }
            check.payDebt(keepInSpending = false)
            advanceTimeBy(1.seconds)
            assertEquals("฿240.00 from Aye in Flat 12 is already recorded on 1 Jan. Is this the slip for it?", check.uiState.value.debtMatch?.question)

            check.payDebt(keepInSpending = false)
            runCurrent()
            val payments = get<SlipPayments>() as FakeSlipPayments
            assertEquals(1 to 0, payments.matched.size to payments.paid.size)
        }
    }

    @Test
    fun `leaving Check slip during the sync does not lose the yes`() = runTest {
        val gate = CompletableDeferred<Unit>()
        inGraph(FeatureFlags.Defaults, CountingSync(onSync = { gate.await() }), InFlat12(me = "payer"), queued = listOf(fromAye)) {
            val check = get<ConfirmSlipViewModel> { parametersOf(fromAye.id) }
            check.payDebt(keepInSpending = false)
            check.viewModelScope.cancel()

            gate.complete(Unit)
            advanceTimeBy(1.seconds)

            assertEquals(1, (get<SlipPayments>() as FakeSlipPayments).paid.size)
        }
    }

    private val fromAye = QueuedSlip(
        id = "q1",
        merchant = "MS. AYE C",
        amount = Satang.ofMinorUnits(24_000),
        occurredAtEpochMillis = 1,
        note = "",
        reason = ReviewReason.GroupPayment,
        capturedAtEpochMillis = 1,
        direction = Direction.Income,
    )

    @Test
    fun `slips from other banks are asked about unless their switch goes off`() {
        fun reading(vararg cached: Pair<String, String>): ThaiReading =
            koinApplication {
                modules(
                    module {
                        single { FeatureFlags(mapOf(*cached)) }
                        factory { thaiReading() }
                    },
                )
            }.koin.get()

        assertEquals(ThaiReading.Ask, reading())
        assertEquals(ThaiReading.Off, reading("other_banks_on" to "false"))
        assertEquals(ThaiReading.Save, reading("thai_slips_on" to "true"))
        assertEquals(ThaiReading.KPlusOnly, reading("thai_slips_on" to "true", "other_banks_on" to "false"))
    }

    /** Its main button opens Photo folders, which v2 offers. */
    @Test
    fun `Today helps with a first slip until its switch or v2 goes off`() = runTest {
        val help = inGraph(FeatureFlags.Defaults, ledger = FakeLedger(sinceLastImport = 0)) { get<HomeViewModel>().loaded().first { it.noSlips != null }.noSlips }
        assertEquals("No folder is chosen. Choose the one where your bank app saves slips.", help?.body)

        assertNull(noSlipsOnToday(FeatureFlags(mapOf("no_slips_help_on" to "false"))))
        assertNull(noSlipsOnToday(FeatureFlags(mapOf("v2_on" to "false"))))
    }

    /** What Today settles on, not its first state: the help joins a moment after the rest. */
    private suspend fun TestScope.noSlipsOnToday(flags: FeatureFlags): NoSlipsUiModel? =
        inGraph(flags, ledger = FakeLedger(sinceLastImport = 0)) {
            var latest: HomeUiState.Success? = null
            val home = get<HomeViewModel>()
            val watching = launch { home.loaded().collect { latest = it } }
            home.loaded().first()
            runCurrent()
            watching.cancel()
            latest?.noSlips
        }

    private fun HomeViewModel.loaded() = uiState.filterIsInstance<HomeUiState.Success>()

    @Test
    fun `Today shows a debt until Remote Config turns the line off`() = runTest {
        assertEquals("You owe Aye ฿240", debtOnToday(FeatureFlags.Defaults))
        assertNull(debtOnToday(FeatureFlags(mapOf("owe_on_today_on" to "false"))))
    }

    /** The line opens the Pay me card, so it goes when the card is switched off. */
    @Test
    fun `Today shows money owed to me until its switch or the card goes off`() = runTest {
        assertEquals("Aye owes you ฿240", debtOnToday(FeatureFlags.Defaults, me = "payer"))
        assertNull(debtOnToday(FeatureFlags(mapOf("owed_on_today_on" to "false")), me = "payer"))
        assertNull(debtOnToday(FeatureFlags(mapOf("pay_me_on" to "false")), me = "payer"))
        assertEquals("Aye owes you ฿240", debtOnToday(FeatureFlags(mapOf("owe_on_today_on" to "false")), me = "payer"))
        assertEquals("You owe Aye ฿240", debtOnToday(FeatureFlags(mapOf("owed_on_today_on" to "false"))))
    }

    @Test
    fun `an ask from Who pays whom is remembered for Today and for the next screen`() = runTest {
        inGraph(FeatureFlags.Defaults, shared = InFlat12(me = "payer")) {
            suspend fun askLine() = get<WhoPaysWhomViewModel> { parametersOf("flat") }.uiState.filterIsInstance<WhoPaysWhomUiState.Loaded>().first().cards.single().asked
            assertNull(askLine())
            val who = get<WhoPaysWhomViewModel> { parametersOf("flat") }
            who.uiState.filterIsInstance<WhoPaysWhomUiState.Loaded>().first()
            who.ask("aye")
            who.askSent(UsageAsk.Card)

            assertEquals("Asked today", askLine())
            assertNull(get<HomeViewModel>().uiState.filterIsInstance<HomeUiState.Success>().first().debt)
        }
    }

    /** Android put the screen back after closing the app: the ask was opened once and was closed. */
    @Test
    fun `the ask Today opened stays closed when the screen is put back`() = runTest {
        val kept = SavedStateHandle()
        inGraph(FeatureFlags.Defaults, shared = InFlat12(me = "payer"), savedState = kept) {
            suspend fun arrive(): WhoPaysWhomViewModel = get<WhoPaysWhomViewModel> { parametersOf("flat") }.also { who ->
                who.askOnArrival("aye")
                who.uiState.filterIsInstance<WhoPaysWhomUiState.Loaded>().first()
                runCurrent()
            }

            assertEquals("aye", arrive().asking.value?.fromId)
            assertNull(arrive().asking.value)
        }
    }

    private suspend fun debtOnToday(flags: FeatureFlags, me: String = "sharer"): String? =
        inGraph(flags, shared = InFlat12(me)) { get<HomeViewModel>().uiState.filterIsInstance<HomeUiState.Success>().first().debt?.line }

    private inline fun <T> inGraph(flags: FeatureFlags, sync: SharedSyncApi = CountingSync(), shared: SharedRepository = InFlat12(me = "sharer"), savedState: SavedStateHandle = SavedStateHandle(), queued: List<QueuedSlip> = emptyList(), ledger: LedgerRepository = FakeLedger(queued = queued), read: Koin.() -> T): T {
        val application = koinApplication {
            modules(
                ledgerModule,
                agentModule,
                domainModule,
                viewModelModule,
                slipSeamModule(AppBuild(debug = false)),
                platformStandIns,
                databaseStandIns,
                module {
                    single { flags }
                    single<SharedRepository> { shared }
                    single { sync }
                    single { savedState }
                    single<LedgerRepository> { ledger }
                },
            )
        }
        return try {
            application.koin.read()
        } finally {
            application.close()
        }
    }

    /** A ฿240 dinner in Flat 12 since the clock began, that I paid for Aye or Aye paid for me. */
    private class InFlat12(me: String) : SharedRepository by NoShared {
        private val payer = if (me == "payer") "me" else "aye"
        private val sharer = if (me == "payer") "aye" else "me"
        override val snapshot = MutableStateFlow(
            SharedSnapshot(
                groups = listOf(
                    SharedGroup(
                        id = "flat",
                        name = "Flat 12",
                        type = GroupType.Flat,
                        icon = "home",
                        simplifyDebts = false,
                        createdAtEpochMillis = 0,
                        meMemberId = "me",
                        members = listOf("me" to "Min", "aye" to "Aye").map { (id, name) -> Member(id = id, groupId = "flat", name = name, personId = null) },
                        remote = true,
                    ),
                ),
                people = emptyList(),
                expenseVersions = listOf(
                    SharedExpense(
                        id = "dinner",
                        versionId = "dinner-v1",
                        version = 1,
                        groupId = "flat",
                        description = "Dinner",
                        occurredAtEpochMillis = 0,
                        categoryId = null,
                        subCategoryId = null,
                        note = null,
                        currency = "THB",
                        amountMinor = 24_000,
                        rate = null,
                        satang = Satang.ofMinorUnits(24_000),
                        payerMemberId = payer,
                        splitMode = SplitMode.Equally,
                        shares = listOf(Share(sharer, 1, 24_000, Satang.ofMinorUnits(24_000))),
                        authorMemberId = "aye",
                        createdAtEpochMillis = 0,
                        removed = false,
                    ),
                ),
                payments = emptyList(),
                links = emptyMap(),
            ),
        )

        /** As a sync brings it from Aye's phone. */
        fun ayePaidBack() {
            val paid = SharedPayment("hers", "flat", "aye", "me", Satang.ofMinorUnits(24_000), PaymentMethod.Cash, 1, "aye", 1)
            snapshot.value = snapshot.value.copy(payments = listOf(paid))
        }
    }

    /** Signed in, with every group at [health]; it keeps which groups were synced. */
    private class CountingSync(private val health: SyncHealth = SyncHealth.UpToDate, private val onSync: suspend () -> Unit = {}) : SharedSyncApi {
        val synced = mutableListOf<String>()
        override val available = true
        override val signedIn = flowOf(true)
        override val isSignedIn = true
        override val refusedChanges = flowOf(emptyList<RefusedChange>())
        override fun status(groupId: String) = flowOf(GroupSyncStatus(health, 0))
        override fun overallStatus() = status("")
        override suspend fun syncGroupOutcome(groupId: String, withReactions: Boolean): SyncOutcome {
            synced += groupId
            onSync()
            return SyncOutcome(groupsChanged = false, failed = false)
        }
        override suspend fun syncAllOutcome(withReactions: Boolean) = SyncOutcome(groupsChanged = false, failed = false)
        override suspend fun syncAll() = true
        override fun acknowledgeRefused(groupId: String) = Unit
        override suspend fun dismissRefused(id: String) = Unit
        override suspend fun share(groupId: String) = ""
        override suspend fun newInvite(groupId: String) = ""
        override suspend fun switchOffInvite(groupId: String) = Unit
        override suspend fun openJoin(code: String) = JoinChoice("flat", "Flat 12", names = emptyList())
        override suspend fun join(choice: JoinChoice, memberId: String?) = choice.groupId
        override suspend fun leaveGroup(groupId: String, dropUnsent: Boolean) = Unit
        override suspend fun deleteForEveryone(groupId: String) = Unit
        override suspend fun signOut() = Unit
        override suspend fun deleteAccount() = Unit
    }
}
