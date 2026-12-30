package com.ptut.expense.shared

import androidx.lifecycle.SavedStateHandle
import com.ptut.expense.ViewModelTest
import com.ptut.expense.domain.Home
import com.ptut.expense.domain.HomeChoice
import com.ptut.expense.domain.HomeMoney
import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.shared.ASK_SETTLE
import com.ptut.expense.domain.shared.Currencies
import com.ptut.expense.domain.shared.GetPaymentBetweenUseCase
import com.ptut.expense.domain.shared.ObserveSharedSnapshotUseCase
import com.ptut.expense.domain.shared.ObserveSyncStatusUseCase
import com.ptut.expense.domain.shared.PaymentMethod
import com.ptut.expense.domain.shared.PaymentRemoval
import com.ptut.expense.domain.shared.RecordPaymentUseCase
import com.ptut.expense.domain.shared.RemovePaymentUseCase
import com.ptut.expense.domain.shared.Share
import com.ptut.expense.domain.shared.SharedExpense
import com.ptut.expense.domain.shared.SharedGroup
import com.ptut.expense.domain.shared.SharedPayment
import com.ptut.expense.domain.shared.SharedSnapshot
import com.ptut.expense.domain.shared.SplitMode
import com.ptut.expense.domain.shared.SyncGroupNowUseCase
import com.ptut.expense.domain.usage.UsageAsk
import com.ptut.expense.domain.usage.UsageEvent
import com.ptut.expense.domain.usage.UsageKey
import com.ptut.expense.domain.usage.UsageLog
import com.ptut.expense.domain.usage.UsagePayment
import com.ptut.expense.domain.usage.UsageValue
import com.ptut.expense.locale.AppText
import com.ptut.expense.sync.SyncHealth
import com.ptut.expense.sync.SyncOutcome
import com.ptut.expense.ui.ToastMessages
import com.ptut.expense.ui.ToastTone
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

private val Half = Satang.ofMinorUnits(24_000)
private val Whole = Satang.ofMinorUnits(48_000)

class RecordPaymentViewModelTest : ViewModelTest() {

    /** The payment that brings every balance to zero is a milestone, not an everyday save. */
    @Test
    fun `a payment opened before the groups are read is loading and only then gone`() = runTest {
        val repository = FakeSharedRepository().notReadYet()
        val viewModel = recordPaymentViewModel(groupId = "g1", fromMemberId = "me", toMemberId = "aye", repository = repository)
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()
        assertEquals(RecordPaymentUiState.Loading, viewModel.uiState.value)

        repository.withoutGroups()
        runCurrent()

        assertEquals(RecordPaymentUiState.Missing, viewModel.uiState.value)
    }

    @Test
    fun `the two people wear the pictures they have in the group`() = runTest {
        val group = flatWith("Aye", "Aung")
        val viewModel = recordPaymentViewModel(groupId = "g1", fromMemberId = "me", toMemberId = "aye", repository = FakeSharedRepository(group))
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()

        val state = assertIs<RecordPaymentUiState.Ready>(viewModel.uiState.value)
        assertEquals(group.face("me") to group.face("aye"), state.fromAvatar to state.toAvatar)
        assertEquals("Y" to "Ay", state.fromAvatar.letters to state.toAvatar.letters)
    }

    @Test
    fun `the payment that settles the whole group is a milestone`() = runTest {
        assertEquals(ToastTone.Milestone, toneAfterPaying("240"))
    }

    @Test
    fun `a payment that leaves something owed is an everyday save`() = runTest {
        assertEquals(ToastTone.Success, toneAfterPaying("100"))
    }

    private suspend fun TestScope.toneAfterPaying(amount: String): ToastTone {
        val repository = FakeSharedRepository()
        repository.snapshot.value = repository.snapshot.value.copy(
            expenseVersions = listOf(expense("rent", payer = "me", "me" to 24_000, "aye" to 24_000)),
        )
        val toasts = ToastMessages()
        val viewModel = recordPaymentViewModel(groupId = "g1", fromMemberId = "aye", toMemberId = "me", repository = repository, toasts = toasts)
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()
        viewModel.setAmount(amount)
        runCurrent()
        viewModel.record()
        repository.gate.complete(Unit)
        runCurrent()
        return toasts.messages.first().tone
    }

    /** #6: the second tap lands while the first payment is still writing. */
    @Test
    fun `two fast taps on Record add one payment`() = runTest {
        val repository = FakeSharedRepository()
        val viewModel = recordPaymentViewModel(groupId = "g1", fromMemberId = "aye", toMemberId = "me", repository = repository)
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()
        viewModel.setAmount("240")
        runCurrent()

        var closed = 0
        viewModel.record { closed++ }
        viewModel.record { closed++ }
        runCurrent()
        repository.gate.complete(Unit)
        runCurrent()

        assertEquals(1, repository.payments.size)
        assertEquals(1, closed)
    }

    @Test
    fun `a payment typed in is counted as from the form`() = runTest {
        val usage = CountedUsage()
        val repository = FakeSharedRepository()
        val viewModel = recordPaymentViewModel(groupId = "g1", fromMemberId = "aye", toMemberId = "me", repository = repository, usage = usage)
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()
        viewModel.setAmount("240")
        runCurrent()

        viewModel.record()
        repository.gate.complete(Unit)
        runCurrent()

        assertEquals(listOf(UsageEvent.PaymentRecorded to mapOf<UsageKey, UsageValue>(UsageKey.Source to UsagePayment.Form)), usage.events)
    }

    @Test
    fun `asking in words is counted as text`() = runTest {
        val usage = CountedUsage()
        val viewModel = recordPaymentViewModel(groupId = "g1", fromMemberId = "aye", toMemberId = "me", repository = FakeSharedRepository(), usage = usage)

        viewModel.asked()

        assertEquals(listOf(UsageEvent.PaymentAsked to mapOf<UsageKey, UsageValue>(UsageKey.Kind to UsageAsk.Text)), usage.events)
    }

    @Test
    fun `someone who owes you gets Ask to pay with the amount and your PromptPay`() = runTest {
        val ready = ready(dinner(paidBy = "me"), from = "aye", to = "me", myPromptPay = "081-234-5678")

        val ask = assertNotNull(ready.askToPay)
        assertEquals("Ask Aye to pay", ask.label)
        assertEquals("Aye, your part in Flat 12 is ฿240.00.\nMy PromptPay: 081-234-5678", ask.message)
    }

    @Test
    fun `with no PromptPay the message is only the amount`() = runTest {
        val ready = ready(dinner(paidBy = "me"), from = "aye", to = "me")

        assertEquals("Aye, your part in Flat 12 is ฿240.00.", assertNotNull(ready.askToPay).message)
    }

    /** The money goes out, so there is nobody to ask. */
    @Test
    fun `paying someone yourself offers no Ask to pay`() = runTest {
        val ready = ready(dinner(paidBy = "aye"), from = "me", to = "aye")

        assertNull(ready.askToPay)
    }

    @Test
    fun `the settle plan's amount wins over what is owed`() = runTest {
        val repository = FakeSharedRepository()
        repository.snapshot.value = repository.snapshot.value.copy(expenseVersions = listOf(dinner(paidBy = "me")))
        val viewModel = recordPaymentViewModel(groupId = "g1", fromMemberId = "aye", toMemberId = "me", repository = repository, amount = "150.00")
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()

        assertEquals("150.00", viewModel.ready().form.amountText)
    }

    @Test
    fun `with no plan amount the payment opens on what is owed`() = runTest {
        assertEquals("240.00", ready(dinner(paidBy = "me"), from = "aye", to = "me").form.amountText)
    }

    @Test
    fun `nothing owed offers no Ask to pay`() = runTest {
        val ready = ready(expense = null, from = "aye", to = "me")

        assertNull(ready.askToPay)
    }

    /** #48: the home stays baht here, and the group's kyat writes every amount. */
    @Test
    fun `a kyat group fills and asks in kyat while the home is baht`() = runTest {
        val kyat = flat12.copy(currency = "MMK")
        val ready = viewModel(dinner(paidBy = "me", currency = "MMK"), from = "aye", to = "me", group = kyat).ready()

        assertEquals("K", ready.symbol)
        assertEquals("24000", ready.form.amountText)
        assertEquals("Record K24,000", ready.buttonLabel)
        assertEquals("Aye, your part in Flat 12 is K24,000.", assertNotNull(ready.askToPay).message)
    }

    @Test
    fun `a kyat group's words leave my PromptPay ID out`() = runTest {
        val kyat = flat12.copy(currency = "MMK", members = flat12.members.map { if (it.id == "me") it.copy(promptPayId = "081-234-5678") else it })
        val ready = viewModel(dinner(paidBy = "me", currency = "MMK"), from = "aye", to = "me", group = kyat).ready()

        assertEquals("Aye, your part in Flat 12 is K24,000.", assertNotNull(ready.askToPay).message)
    }

    /** The bug #48 fixes: a kyat home used to write a baht group's amounts with K. */
    @Test
    fun `a baht group stays in baht for a kyat home`() = runTest {
        Home.use(HomeChoice(HomeMoney("MMK", "K", 0), "Asia/Yangon"))

        val ready = ready(dinner(paidBy = "me"), from = "aye", to = "me")

        assertEquals("฿", ready.symbol)
        assertEquals("240.00", ready.form.amountText)
        assertEquals("Aye, your part in Flat 12 is ฿240.00.", assertNotNull(ready.askToPay).message)
    }

    /** PromptPay moves baht only, so a kyat debt gets no QR to scan. */
    @Test
    fun `paying into a kyat group offers no PromptPay QR`() = runTest {
        val kyat = flat12.copy(currency = "MMK", members = flat12.members.map { if (it.id == "aye") it.copy(promptPayId = "081-234-5678") else it })
        val ready = viewModel(dinner(paidBy = "aye", currency = "MMK"), from = "me", to = "aye", group = kyat).ready()

        assertNull(ready.promptPayQr)
    }

    /** #6: the balance filled in on open is not a change; what is typed or picked after it is. */
    @Test
    fun `leaving asks first only once the payment differs from how it opened`() = runTest {
        val viewModel = viewModel(dinner(paidBy = "me"), from = "aye", to = "me")
        assertFalse(viewModel.ready().changed)

        viewModel.setAmount("100")
        runCurrent()
        assertTrue(viewModel.ready().changed)

        viewModel.setAmount("240.00")
        runCurrent()
        assertFalse(viewModel.ready().changed)

        viewModel.setMethod(PaymentMethod.Cash)
        runCurrent()
        assertTrue(viewModel.ready().changed)
    }

    /** #76: the write throws; nothing closes, the amount stays, and the button retries. */
    @Test
    fun `a failed save keeps the amount and the next tap tries again`() = runTest {
        val repository = FakeSharedRepository()
        repository.failNextPayment = true
        val viewModel = recordPaymentViewModel(groupId = "g1", fromMemberId = "aye", toMemberId = "me", repository = repository)
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()
        viewModel.setAmount("240")
        runCurrent()

        var closed = 0
        viewModel.record { closed++ }
        runCurrent()

        val failed = viewModel.ready()
        assertEquals(0, closed)
        assertEquals("240", failed.form.amountText)
        assertEquals("Couldn't record ฿240", failed.failedTitle)
        assertEquals("Record ฿240", failed.buttonLabel)
        assertTrue(failed.canSave)

        viewModel.record { closed++ }
        runCurrent()
        repository.gate.complete(Unit)
        runCurrent()

        assertEquals(1, repository.payments.size)
        assertEquals(1, closed)
        assertNull(viewModel.ready().failedTitle)
    }

    // The same payment, already in the group

    private val today = Instant.parse("2026-08-14T05:00:00Z")

    /** I owe Aye ฿240 for dinner and am about to record paying it, with [payment] already in the group. */
    private fun TestScope.payingAye(repository: FakeSharedRepository, payment: SharedPayment, removals: List<PaymentRemoval> = emptyList()): RecordPaymentViewModel {
        repository.snapshot.value = SharedSnapshot(
            groups = listOf(flat12),
            people = emptyList(),
            expenseVersions = listOf(dinner(paidBy = "aye")),
            payments = listOf(payment),
            links = emptyMap(),
            paymentRemovals = removals,
        )
        val clock = object : Clock {
            override fun now(): Instant = today
        }
        val viewModel = recordPaymentViewModel(groupId = flat12.id, fromMemberId = "me", toMemberId = "aye", repository = repository, clock = clock)
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()
        viewModel.setAmount("240")
        runCurrent()
        return viewModel
    }

    private fun paid(from: String = "me", to: String = "aye", at: Instant = today - 2.days) =
        SharedPayment("before", flat12.id, from, to, Half, PaymentMethod.Cash, at.toEpochMilliseconds(), from, at.toEpochMilliseconds())

    @Test
    fun `the same payment within three days warns and can still be recorded`() = runTest {
        val repository = FakeSharedRepository()
        val viewModel = payingAye(repository, paid())

        assertEquals("Already recorded on 12 Aug", viewModel.ready().alreadyRecorded)
        assertTrue(viewModel.ready().canSave)

        viewModel.record()
        runCurrent()
        assertNull(viewModel.ready().alreadyRecorded, "this payment itself must not look like a double")
        repository.gate.complete(Unit)
        runCurrent()

        assertEquals(1, repository.payments.size)
    }

    @Test
    fun `another amount or an older payment does not warn`() = runTest {
        val another = payingAye(FakeSharedRepository(), paid())
        another.setAmount("100")
        runCurrent()
        assertNull(another.ready().alreadyRecorded)

        assertNull(payingAye(FakeSharedRepository(), paid(at = today - 4.days)).ready().alreadyRecorded)
    }

    @Test
    fun `the picked day decides and not today`() = runTest {
        val viewModel = payingAye(FakeSharedRepository(), paid(at = today - 10.days))
        assertNull(viewModel.ready().alreadyRecorded)

        viewModel.setTime((today - 9.days).toEpochMilliseconds())
        runCurrent()

        assertEquals("Already recorded on 4 Aug", viewModel.ready().alreadyRecorded)
    }

    @Test
    fun `a removed payment does not warn`() = runTest {
        val removal = PaymentRemoval("x", flat12.id, "before", removed = true, authorMemberId = "aye", createdAtEpochMillis = 1)

        assertNull(payingAye(FakeSharedRepository(), paid(), listOf(removal)).ready().alreadyRecorded)
    }

    @Test
    fun `the same amount the other way round does not warn`() = runTest {
        assertNull(payingAye(FakeSharedRepository(), paid(from = "aye", to = "me")).ready().alreadyRecorded)
    }

    // The group is checked before anyone pays from this screen

    @Test
    fun `the QR waits until the group is checked`() = runTest {
        val sync = FakeSync()
        val answer = CompletableDeferred<SyncOutcome>()
        sync.onGroupSync = { answer.await() }
        val viewModel = payAye(owingAye(), sync)

        assertTrue(viewModel.ready().checking)
        assertNull(viewModel.ready().promptPayQr)
        assertTrue(viewModel.ready().canSave, "cash is recorded without waiting")

        answer.complete(done)
        settle()

        assertFalse(viewModel.ready().checking)
        assertFalse(viewModel.ready().maybeOld)
        assertNotNull(viewModel.ready().promptPayQr)
    }

    @Test
    fun `a group only on this phone has nothing to check`() = runTest {
        val sync = FakeSync().apply { health = SyncHealth.Local }
        val viewModel = payAye(owingAye(), sync)

        assertFalse(viewModel.ready().checking)
        assertNotNull(viewModel.ready().promptPayQr)
        assertEquals(0, sync.groupSyncs)
    }

    /** After Android killed the app the groups are read late, and an unread group looks like one only on this phone. */
    @Test
    fun `a payment opened before the groups are read is checked once they are`() = runTest {
        val repository = owingAye()
        val read = repository.snapshot.value
        repository.notReadYet()
        val sync = FakeSync().apply { onGroupSync = { done } }
        payAye(repository, sync)
        assertEquals(0, sync.groupSyncs)

        repository.snapshot.value = read
        settle()

        assertEquals(1, sync.groupSyncs)
    }

    @Test
    fun `with no network the QR shows and says the amount may be old`() = runTest {
        val sync = FakeSync().apply { onGroupSync = { SyncOutcome(groupsChanged = false, failed = true) } }
        val viewModel = payAye(owingAye(), sync)
        settle()

        assertTrue(viewModel.ready().maybeOld)
        assertNotNull(viewModel.ready().promptPayQr)
    }

    @Test
    fun `the warning goes once the phone is back online and the group synced`() = runTest {
        val sync = FakeSync()
        sync.onGroupSync = {
            sync.health = SyncHealth.Offline
            SyncOutcome(groupsChanged = false, failed = true)
        }
        val viewModel = payAye(owingAye(), sync)
        settle()
        assertTrue(viewModel.ready().maybeOld)

        sync.onGroupSync = { done }
        sync.health = SyncHealth.UpToDate
        settle()

        assertFalse(viewModel.ready().maybeOld)
        assertNotNull(viewModel.ready().promptPayQr)
    }

    /** One look for each time the group is back, never a sync after a sync. */
    @Test
    fun `the warning stays while the group still will not sync`() = runTest {
        val sync = FakeSync()
        sync.onGroupSync = {
            sync.health = SyncHealth.Offline
            SyncOutcome(groupsChanged = false, failed = true)
        }
        val viewModel = payAye(owingAye(), sync)
        settle()

        sync.health = SyncHealth.UpToDate
        settle()

        assertTrue(viewModel.ready().maybeOld)
        assertFalse(viewModel.ready().checking)
        assertEquals(2, sync.groupSyncs)
    }

    @Test
    fun `signed out the amount may be old`() = runTest {
        val sync = FakeSync().apply {
            health = SyncHealth.SignedOut
            onGroupSync = { done }
        }
        val viewModel = payAye(owingAye(), sync)
        settle()

        assertTrue(viewModel.ready().maybeOld)
    }

    @Test
    fun `a slow sync gives the QR after five seconds and the new amount when it lands`() = runTest {
        val repository = owingAye()
        val sync = FakeSync()
        sync.onGroupSync = {
            delay(8.seconds)
            repository.paidAlready(100_00)
            done
        }
        val viewModel = payAye(repository, sync)

        advanceTimeBy(5.seconds + 1.milliseconds)
        assertTrue(viewModel.ready().maybeOld)
        assertNotNull(viewModel.ready().promptPayQr)
        assertEquals("240.00", viewModel.ready().form.amountText)

        advanceTimeBy(3.seconds)
        settle()
        assertFalse(viewModel.ready().maybeOld)
        assertEquals("140.00", viewModel.ready().form.amountText)
    }

    /** The one that mattered: Aye had recorded it, and the QR still asked for the money. */
    @Test
    fun `a payment the other person recorded leaves nothing to pay`() = runTest {
        val repository = owingAye()
        val viewModel = payAye(repository, syncBringing(repository, 240_00))
        settle()

        val ready = viewModel.ready()
        assertEquals("", ready.form.amountText)
        assertNull(ready.promptPayQr)
        assertEquals("Nothing owed between you two right now", ready.fullBalanceLine)
        assertFalse(ready.canSave)
    }

    @Test
    fun `the amount filled in follows what is owed and is no change of mine`() = runTest {
        val repository = owingAye()
        val viewModel = payAye(repository, syncBringing(repository, 100_00))
        settle()

        assertEquals("140.00", viewModel.ready().form.amountText)
        assertFalse(viewModel.ready().changed)
    }

    @Test
    fun `an amount I typed stays when what is owed changes`() = runTest {
        val repository = owingAye()
        val sync = FakeSync()
        val answer = CompletableDeferred<SyncOutcome>()
        sync.onGroupSync = {
            answer.await().also { repository.paidAlready(100_00) }
        }
        val viewModel = payAye(repository, sync)
        viewModel.setAmount("50")
        runCurrent()

        answer.complete(done)
        settle()

        assertEquals("50", viewModel.ready().form.amountText)
        assertTrue(viewModel.ready().changed)
    }

    @Test
    fun `an amount restored after the app was killed stays as typed`() = runTest {
        val kept = SavedStateHandle()
        payAye(owingAye(), FakeSync().apply { health = SyncHealth.Local }, savedState = kept).setAmount("50")
        runCurrent()

        val repository = owingAye()
        val restored = payAye(repository, syncBringing(repository, 100_00), savedState = kept)
        settle()

        assertEquals("50", restored.ready().form.amountText)
    }

    /** The button's amount was right when it was tapped. By the time Android restores the screen it may be paid. */
    @Test
    fun `a restored screen asks for what is owed now and not what the button said`() = runTest {
        val kept = SavedStateHandle()
        payAye(owingAye(), FakeSync().apply { health = SyncHealth.Local }, amount = "240.00", savedState = kept)

        val repository = owingAye().apply { paidAlready(240_00) }
        val restored = payAye(repository, FakeSync().apply { health = SyncHealth.Local }, amount = "240.00", savedState = kept)

        assertEquals("", restored.ready().form.amountText)
        assertNull(restored.ready().promptPayQr)
    }

    @Test
    fun `a restored method brings no old amount with it`() = runTest {
        val kept = SavedStateHandle()
        payAye(owingAye(), FakeSync().apply { health = SyncHealth.Local }, savedState = kept).setMethod(PaymentMethod.PromptPay)
        runCurrent()

        val repository = owingAye().apply { paidAlready(100_00) }
        val restored = payAye(repository, FakeSync().apply { health = SyncHealth.Local }, savedState = kept)

        assertEquals("140.00", restored.ready().form.amountText)
        assertEquals(PaymentMethod.PromptPay, restored.ready().form.method)
    }

    /** #93: an amount that is not what is owed was chosen, so it follows nothing. */
    @Test
    fun `a settle plan's own amount stays when what is owed changes`() = runTest {
        val repository = owingAye()
        val viewModel = payAye(repository, syncBringing(repository, 100_00), amount = "150.00")
        settle()

        assertEquals("150.00", viewModel.ready().form.amountText)
    }

    @Test
    fun `a payment being saved keeps its amount`() = runTest {
        val repository = owingAye()
        val sync = FakeSync()
        val answer = CompletableDeferred<SyncOutcome>()
        sync.onGroupSync = { answer.await().also { repository.paidAlready(100_00) } }
        val viewModel = payAye(repository, sync)
        viewModel.record()
        runCurrent()

        answer.complete(done)
        settle()

        assertEquals("Record ฿240", viewModel.ready().buttonLabel)
    }

    /** 44c: Retry says the balance moved, and the amount it retries is the one on the button. */
    @Test
    fun `a payment that did not save keeps its amount`() = runTest {
        val repository = owingAye().apply { failNextPayment = true }
        val sync = FakeSync()
        val answer = CompletableDeferred<SyncOutcome>()
        sync.onGroupSync = { answer.await().also { repository.paidAlready(100_00) } }
        val viewModel = payAye(repository, sync)
        viewModel.record()
        runCurrent()

        answer.complete(done)
        settle()

        assertEquals("Record ฿240", viewModel.ready().buttonLabel)
        assertEquals(AppText.copy.shared.payment.balanceChanged, viewModel.ready().failedBody)
    }

    private val done = SyncOutcome(groupsChanged = true, failed = false)

    /** I owe Aye ฿240 in Flat 12, and Aye can be paid by PromptPay. */
    private fun owingAye(): FakeSharedRepository {
        val payable = flat12.copy(members = flat12.members.map { if (it.id == "aye") it.copy(promptPayId = "081" + "2345678") else it })
        return FakeSharedRepository(payable).apply { snapshot.value = snapshot.value.copy(expenseVersions = listOf(dinner(paidBy = "aye"))) }
    }

    /** Aye wrote down [satang] from me on their own phone. */
    private fun FakeSharedRepository.paidAlready(satang: Long) {
        snapshot.value = snapshot.value.copy(payments = listOf(paid().copy(amount = Satang.ofMinorUnits(satang), authorMemberId = "aye")))
    }

    private fun syncBringing(repository: FakeSharedRepository, paid: Long) = FakeSync().apply {
        onGroupSync = {
            repository.paidAlready(paid)
            done
        }
    }

    private fun TestScope.payAye(repository: FakeSharedRepository, sync: FakeSync, amount: String? = null, savedState: SavedStateHandle = SavedStateHandle()): RecordPaymentViewModel {
        val viewModel = recordPaymentViewModel(flat12.id, fromMemberId = "me", toMemberId = "aye", repository = repository, amount = amount, sync = sync, savedState = savedState)
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()
        return viewModel
    }

    private fun TestScope.settle() {
        runCurrent()
        advanceTimeBy(ASK_SETTLE + 1.milliseconds)
    }

    private fun TestScope.ready(expense: SharedExpense?, from: String, to: String, myPromptPay: String? = null): RecordPaymentUiState.Ready =
        viewModel(expense, from, to, myPromptPay).ready()

    private fun RecordPaymentViewModel.ready() = assertIs<RecordPaymentUiState.Ready>(uiState.value)

    private fun TestScope.viewModel(
        expense: SharedExpense?,
        from: String,
        to: String,
        myPromptPay: String? = null,
        group: SharedGroup = flat12.copy(members = flat12.members.map { if (it.id == "me") it.copy(promptPayId = myPromptPay) else it }),
    ): RecordPaymentViewModel {
        val repository = FakeSharedRepository(group)
        repository.snapshot.value = SharedSnapshot(
            groups = listOf(group),
            people = emptyList(),
            expenseVersions = listOfNotNull(expense),
            payments = emptyList(),
            links = emptyMap(),
        )
        val viewModel = recordPaymentViewModel(groupId = group.id, fromMemberId = from, toMemberId = to, repository = repository)
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()
        return viewModel
    }

    /** A ฿480 dinner split equally, so whoever did not pay owes ฿240. In kyat the same minor units are K48,000. */
    private fun dinner(paidBy: String, currency: String = Currencies.Thb.code) = SharedExpense(
        id = "dinner",
        versionId = "dinner-v1",
        version = 1,
        groupId = flat12.id,
        description = "Dinner",
        occurredAtEpochMillis = 0,
        categoryId = null,
        subCategoryId = null,
        note = null,
        currency = currency,
        amountMinor = Whole.toMinorUnits(),
        rate = null,
        satang = Whole,
        payerMemberId = paidBy,
        splitMode = SplitMode.Equally,
        shares = listOf(Share("me", 1, Half.toMinorUnits(), Half), Share("aye", 1, Half.toMinorUnits(), Half)),
        authorMemberId = paidBy,
        createdAtEpochMillis = 0,
        removed = false,
    )
}

/** Record payment as Koin builds it, its use cases over [repository]. */
private fun recordPaymentViewModel(
    groupId: String,
    fromMemberId: String,
    toMemberId: String,
    repository: FakeSharedRepository,
    amount: String? = null,
    toasts: ToastMessages? = null,
    usage: UsageLog = UsageLog.None,
    clock: Clock = Clock.System,
    sync: FakeSync? = null,
    savedState: SavedStateHandle = SavedStateHandle(),
) = RecordPaymentViewModel(
    groupId = groupId,
    fromMemberId = fromMemberId,
    toMemberId = toMemberId,
    observeSnapshot = ObserveSharedSnapshotUseCase(repository),
    getPaymentBetween = GetPaymentBetweenUseCase(),
    recordPayment = RecordPaymentUseCase(repository),
    removePayment = RemovePaymentUseCase(repository),
    prefillAmount = amount,
    toasts = toasts,
    usage = usage,
    clock = clock,
    observeSyncStatus = ObserveSyncStatusUseCase(sync),
    syncGroupNow = SyncGroupNowUseCase(sync),
    savedState = savedState,
)
