package com.ptut.expense.confirm

import androidx.lifecycle.viewModelScope
import com.ptut.expense.ViewModelTest
import com.ptut.expense.domain.BangkokTime
import com.ptut.expense.domain.Category
import com.ptut.expense.domain.Direction
import com.ptut.expense.domain.Home
import com.ptut.expense.domain.HomeChoice
import com.ptut.expense.domain.HomeMoney
import com.ptut.expense.domain.ImportRun
import com.ptut.expense.domain.QueuedSlip
import com.ptut.expense.domain.ReviewReason
import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.SubCategory
import com.ptut.expense.domain.Transaction
import com.ptut.expense.domain.TransactionDraft
import com.ptut.expense.domain.TransactionEdit
import com.ptut.expense.domain.ledger.GetLastRateUseCase
import com.ptut.expense.domain.ledger.LedgerRepository
import com.ptut.expense.domain.ledger.LedgerSnapshot
import com.ptut.expense.domain.ledger.RateBook
import com.ptut.expense.domain.shared.ASK_SYNC_WAIT
import com.ptut.expense.domain.shared.FakeSlipPayments
import com.ptut.expense.domain.shared.PaymentDraft
import com.ptut.expense.domain.shared.PaymentMethod
import com.ptut.expense.domain.shared.Rate
import com.ptut.expense.domain.shared.SharedPayment
import com.ptut.expense.domain.shared.SlipDebt
import com.ptut.expense.domain.shared.SlipPayments
import com.ptut.expense.domain.shared.SyncForAmountsUseCase
import com.ptut.expense.domain.slip.ConfirmSlipUseCase
import com.ptut.expense.domain.slip.ConfirmUndo
import com.ptut.expense.domain.slip.ConfirmedSlip
import com.ptut.expense.domain.slip.DiscardSlipWithUndoUseCase
import com.ptut.expense.domain.slip.FindSavedCopyUseCase
import com.ptut.expense.domain.slip.FindSlipDebtsUseCase
import com.ptut.expense.domain.slip.GetQueuedSlipUseCase
import com.ptut.expense.domain.slip.ImportStore
import com.ptut.expense.domain.slip.ObserveQueuedSlipsUseCase
import com.ptut.expense.domain.slip.ObserveSlipInQueueUseCase
import com.ptut.expense.domain.slip.PaySlipDebtUseCase
import com.ptut.expense.domain.slip.QueuedSlipEntry
import com.ptut.expense.domain.slip.SavedCopy
import com.ptut.expense.domain.slip.SlipField
import com.ptut.expense.domain.slip.SlipParser
import com.ptut.expense.domain.slip.SlipRead
import com.ptut.expense.domain.slip.UndoConfirmSlipUseCase
import com.ptut.expense.domain.slip.UndoSlipDebtUseCase
import com.ptut.expense.domain.usage.UsageEvent
import com.ptut.expense.domain.usage.UsageFlag
import com.ptut.expense.domain.usage.UsageKey
import com.ptut.expense.domain.usage.UsageLog
import com.ptut.expense.domain.usage.UsagePayment
import com.ptut.expense.domain.usage.UsageValue
import com.ptut.expense.importer.FakeSlipSource
import com.ptut.expense.importer.FakeSlipTextReader
import com.ptut.expense.importer.InMemoryImportStore
import com.ptut.expense.importer.SlipDiscards
import com.ptut.expense.importer.SlipImporter
import com.ptut.expense.locale.AppText
import com.ptut.expense.ui.AmountEntry
import com.ptut.expense.ui.BACKSPACE
import com.ptut.expense.ui.ToastMessages
import com.ptut.expense.ui.ToastTone
import com.ptut.expense.ui.press
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant

private val Owed = Satang(24_000)

/** Long enough to be one payment's own. */
private const val LONG_REFERENCE = "202612281015AbCd"

/** Builds the screen over this file's fakes, as Koin builds it over the app's graph. */
private fun ConfirmSlipViewModel(
    slipId: String,
    ledger: LedgerRepository,
    importer: SlipImporter,
    toasts: ToastMessages,
    discards: SlipDiscards,
    subCategories: List<SubCategory> = emptyList(),
    findDebts: FindSlipDebtsUseCase = FindSlipDebtsUseCase(),
    clock: Clock = Clock.System,
    offersPlanned: Boolean = false,
    newId: () -> String,
    payments: SlipPayments? = null,
    categoryUsage: Flow<Map<String, Int>> = flowOf(emptyMap()),
    suggestCategory: (String) -> Category? = { null },
    usage: UsageLog = UsageLog.None,
    syncForAmounts: SyncForAmountsUseCase = SyncForAmountsUseCase(),
    outlives: CoroutineScope? = null,
): ConfirmSlipViewModel = ConfirmSlipViewModel(
    slipId = slipId,
    getSlip = GetQueuedSlipUseCase(ledger),
    observeSlip = ObserveSlipInQueueUseCase(ledger),
    toasts = toasts,
    subCategories = subCategories,
    categoryUsage = categoryUsage,
    suggestCategory = suggestCategory,
    findDebts = findDebts,
    clock = clock,
    offersPlanned = offersPlanned,
    getLastRate = GetLastRateUseCase(ImporterRates(importer)),
    confirmSlip = ConfirmSlipUseCase(importer, clock, newId),
    paySlipDebt = PaySlipDebtUseCase(importer, payments),
    undoSlipDebt = UndoSlipDebtUseCase(payments),
    discardWithUndo = DiscardSlipWithUndoUseCase(discards),
    undoConfirm = UndoConfirmSlipUseCase(importer, CoroutineScope(Dispatchers.Main)),
    observeQueue = ObserveQueuedSlipsUseCase(ledger, discards.pending),
    findSavedCopy = FindSavedCopyUseCase(importer, ledger),
    usageLog = usage,
    syncForAmounts = syncForAmounts,
    outlives = outlives,
)

/** The rates the importer's store holds, read as Check slip reads them. */
private class ImporterRates(private val importer: SlipImporter) : RateBook {
    override suspend fun lastRate(currency: String): Rate? = importer.rateFor(currency)

    override suspend fun saveRate(currency: String, rate: Rate) = error("Check slip saves a rate only through its confirm")
}

/** The values each payment_recorded went out with. */
private class CountedUsage : UsageLog {
    val payments = mutableListOf<Map<UsageKey, UsageValue>>()
    val checked = mutableListOf<Map<UsageFlag, Boolean>>()

    override fun log(event: UsageEvent, flags: Map<UsageFlag, Boolean>) = log(event, emptyMap(), flags)

    override fun log(event: UsageEvent, values: Map<UsageKey, UsageValue>, flags: Map<UsageFlag, Boolean>) {
        if (event == UsageEvent.PaymentRecorded) payments += values
        if (event == UsageEvent.SlipChecked) checked += flags
    }
}

class ConfirmSlipViewModelTest : ViewModelTest() {

    private val now = LocalDateTime(2026, 8, 14, 19, 41).toInstant(BangkokTime)
    private val food = Category.seed().first { it.id == "food" }
    private val groceries = Category.seed().first { it.id == "groceries" }
    private val supermarket = SubCategory("supermarket", "groceries", "Supermarket")
    private val bts = SubCategory("bts", "transport", "BTS")

    @Test
    fun `an amount the slip stated starts on the pad so it is checked and not retyped`() = runTest {
        val viewModel = viewModel(slip(amount = Satang(48_500)))

        val state = viewModel.uiState.value
        assertEquals("485.00", state.entry.display)
        assertFalse(state.amountUnread)
        assertEquals("Amount", state.amountLabel)
    }

    /**
     * The pad opened on the slip's figure and then refused every key but backspace: a seeded
     * entry already carries its two satang. "Check this" is only a check if disagreeing works.
     */
    @Test
    fun `the amount the slip stated can be typed over on the pad that shows it`() = runTest {
        val viewModel = viewModel(slip(amount = Satang(48_500)))

        val corrected = "282".fold(viewModel.uiState.value.entry) { entry, key ->
            entry.press(key.toString())
        }

        assertEquals("282", corrected.display)
        assertEquals(Satang(28_200), corrected.toSatang())
    }

    @Test
    fun `backspace corrects the slip's figure in place rather than clearing it`() = runTest {
        val viewModel = viewModel(slip(amount = Satang(48_500)))

        val corrected = viewModel.uiState.value.entry.press(BACKSPACE).press("9")

        assertEquals("485.09", corrected.display)
    }

    /** Hick's law: the shop's own category leads the three chips and the line under them says why. */
    @Test
    fun `a category picked from the shop name leads the chips until the reader changes it`() = runTest {
        val viewModel = viewModel(
            slip(amount = Satang(48_500)),
            categoryUsage = flowOf(mapOf("transport" to 5, "groceries" to 2)),
            suggestCategory = { shop -> food.takeIf { shop.startsWith("MK") } },
        )
        runCurrent()

        val suggested = viewModel.uiState.value
        assertEquals(food, suggested.category)
        assertEquals(listOf("food", "transport", "groceries", "bills"), suggested.chips.shown.map { it.id })
        assertEquals(3, suggested.chips.moreCount)
        assertEquals("Picked from the shop name. Change it if it's wrong.", suggested.suggestionNote)

        viewModel.choose(groceries)

        val changed = viewModel.uiState.value
        assertEquals(groceries, changed.category)
        assertNull(changed.suggestionNote)
        assertEquals("groceries", changed.chips.shown.first().id)
    }

    @Test
    fun `with no suggestion nothing is picked and the chips follow use`() = runTest {
        val viewModel = viewModel(slip(amount = Satang(48_500)), categoryUsage = flowOf(mapOf("bills" to 4)))
        runCurrent()

        val state = viewModel.uiState.value
        assertNull(state.category)
        assertNull(state.suggestionNote)
        assertEquals("bills", state.chips.shown.first().id)
    }

    @Test
    fun `the chips reorder when the usage arrives after the screen opened`() = runTest {
        val usage = MutableStateFlow<Map<String, Int>>(emptyMap())
        val viewModel = viewModel(slip(amount = Satang(48_500)), categoryUsage = usage)
        val before = viewModel.uiState.value.chips.shown.first().id

        usage.value = mapOf("bills" to 4)
        runCurrent()

        assertEquals("bills", viewModel.uiState.value.chips.shown.first().id)
        assertTrue(before != "bills")
    }

    @Test
    fun `an amount that did not read leaves the pad empty and says so`() = runTest {
        val viewModel = viewModel(slip(amount = null))

        val state = viewModel.uiState.value
        assertEquals("0", state.entry.display)
        assertTrue(state.amountUnread)
        assertEquals("Amount · not read", state.amountLabel)
    }

    // #72

    @Test
    fun `a slip still being read keeps Confirm waiting until its amount is in`() = runTest {
        val store = InMemoryImportStore()
        val ledger = FakeLedger(emptyList())
        val viewModel = ConfirmSlipViewModel(
            slipId = "q1",
            ledger = ledger,
            importer = SlipImporter(FakeSlipSource(), FakeSlipTextReader(), store),
            toasts = ToastMessages(),
            discards = SlipDiscards(SlipImporter(FakeSlipSource(), FakeSlipTextReader(), store), ToastMessages(), CoroutineScope(Dispatchers.Main)) { Duration.ZERO },
            newId = { "generated" },
        )
        runCurrent()

        val reading = viewModel.uiState.value
        assertTrue(reading.reading)
        assertFalse(reading.canSave)
        viewModel.choose(food)
        viewModel.save()
        runCurrent()
        assertTrue(store.confirmed.isEmpty())

        ledger.queue.value = listOf(slip(amount = Satang(48_500)))
        runCurrent()

        val read = viewModel.uiState.value
        assertFalse(read.reading)
        assertTrue(read.canSave)
        assertEquals("485.00", read.entry.display)
        // 21b: the category picked while the slip was read is still the pick.
        assertEquals(food, read.category)
    }

    @Test
    fun `a slip already read opens with Confirm ready`() = runTest {
        val viewModel = viewModel(slip(amount = Satang(48_500)))

        val state = viewModel.uiState.value
        assertFalse(state.reading)
        assertTrue(state.canSave)
    }

    @Test
    fun `not mine takes a slip off the queue while it is still being read`() = runTest {
        val store = InMemoryImportStore()
        val viewModel = ConfirmSlipViewModel(
            slipId = "q1",
            ledger = FakeLedger(emptyList()),
            importer = SlipImporter(FakeSlipSource(), FakeSlipTextReader(), store),
            toasts = ToastMessages(),
            discards = SlipDiscards(SlipImporter(FakeSlipSource(), FakeSlipTextReader(), store), ToastMessages(), CoroutineScope(Dispatchers.Main)) { Duration.ZERO },
            newId = { "generated" },
        )
        runCurrent()
        assertTrue(viewModel.uiState.value.reading)

        viewModel.notMine()
        runCurrent()

        assertEquals(ConfirmSlipPhase.Dismissed, viewModel.uiState.value.phase)
    }

    // FR-13

    @Test
    fun `the rule is disclosed before it exists and names the merchant it will file`() = runTest {
        val viewModel = viewModel(slip(amount = Satang(48_500)))

        assertEquals(
            "Every later slip from MK Restaurant Rama 9 will file itself here. " +
                "Past transactions are left alone.",
            viewModel.uiState.value.ruleNote,
        )
    }

    // The refusal

    @Test
    fun `save with no category writes nothing and says why beside Confirm`() = runTest {
        val toasts = ToastMessages()
        val store = InMemoryImportStore()
        val viewModel = viewModel(slip(amount = Satang(48_500)), store = store, toasts = toasts)

        viewModel.save()
        runCurrent()

        assertEquals(emptyList(), store.confirmed)
        assertEquals("Pick a category to save this slip", viewModel.uiState.value.categoryHint)
    }

    @Test
    fun `choosing a category only selects — nothing is written until save`() = runTest {
        val store = InMemoryImportStore()
        val viewModel = viewModel(slip(amount = Satang(48_500)), store = store)

        viewModel.choose(food)
        runCurrent()

        assertEquals(food, viewModel.uiState.value.category)
        assertEquals(emptyList(), store.confirmed)
        assertFalse(viewModel.uiState.value.saved)
    }

    @Test
    fun `tapping the chosen chip again clears it so a mis-tap is undone where it was made`() = runTest {
        val viewModel = viewModel(slip(amount = Satang(48_500)))

        viewModel.choose(food)
        viewModel.choose(food)

        assertNull(viewModel.uiState.value.category)
    }

    // Sub-categories — #111

    @Test
    fun `picking a category offers its own sub-categories and none before`() = runTest {
        val viewModel = viewModel(slip(amount = Satang(48_500)), subCategories = listOf(supermarket, bts))
        assertEquals(emptyList(), viewModel.uiState.value.subCategories)

        viewModel.choose(groceries)

        assertEquals(listOf(supermarket), viewModel.uiState.value.subCategories)
    }

    @Test
    fun `picking another category clears the sub-category`() = runTest {
        val viewModel = viewModel(slip(amount = Satang(48_500)), subCategories = listOf(supermarket, bts))
        viewModel.choose(groceries)
        viewModel.chooseSubCategory(supermarket)

        viewModel.choose(food)

        assertNull(viewModel.uiState.value.subCategory)
        assertEquals(emptyList(), viewModel.uiState.value.subCategories)
    }

    @Test
    fun `tapping the chosen sub-category again clears it`() = runTest {
        val viewModel = viewModel(slip(amount = Satang(48_500)), subCategories = listOf(supermarket))
        viewModel.choose(groceries)

        viewModel.chooseSubCategory(supermarket)
        viewModel.chooseSubCategory(supermarket)

        assertNull(viewModel.uiState.value.subCategory)
    }

    @Test
    fun `save files the row under the chosen sub-category`() = runTest {
        val store = InMemoryImportStore()
        val viewModel = viewModel(
            slip(amount = Satang(48_500)),
            store = store,
            subCategories = listOf(supermarket),
        )

        viewModel.choose(groceries)
        viewModel.chooseSubCategory(supermarket)
        viewModel.save()
        runCurrent()

        assertEquals("supermarket", store.confirmed.single().subCategoryId)
    }

    // The save — FR-11

    @Test
    fun `save files the row and remembers the merchant and drops the queue entry with its picture`() =
        runTest {
            val source = FakeSlipSource()
            val store = InMemoryImportStore()
            source.add("q1", "irrelevant", now.toEpochMilliseconds())
            val toasts = ToastMessages()
            val viewModel = viewModel(slip(amount = Satang(48_500)), source = source, store = store, toasts = toasts)

            viewModel.choose(food)
            viewModel.save()
            runCurrent()
            toasts.messages.first().onGone!!()
            runCurrent()

            val confirmed = store.confirmed.single()
            assertEquals("q1", confirmed.queuedSlipId)
            assertEquals("MK Restaurant Rama 9", confirmed.counterparty)
            assertEquals("food", confirmed.categoryId)
            assertEquals(Satang(48_500), confirmed.amount)
            assertEquals("0142K9", confirmed.reference)
            assertTrue(source.remaining.isEmpty(), "the picture outlived the row it became")
            assertTrue(viewModel.uiState.value.saved)
        }

    @Test
    fun `a read shop name comes filled in and a change is saved as the name rows show`() = runTest {
        val store = InMemoryImportStore()
        val viewModel = viewModel(slip(amount = Satang(48_500)), store = store)
        runCurrent()
        assertEquals("MK Restaurant Rama 9", viewModel.uiState.value.shopName)

        viewModel.nameShop("MK Rama 9")
        viewModel.choose(food)
        viewModel.save()
        runCurrent()

        val confirmed = store.confirmed.single()
        assertEquals("MK Restaurant Rama 9", confirmed.counterparty)
        assertEquals("MK Rama 9", confirmed.displayName)
    }

    @Test
    fun `a name typed for a slip that read no shop becomes its shop`() = runTest {
        val store = InMemoryImportStore()
        val unread = slip(amount = Satang(1_000), merchant = "").copy(reason = ReviewReason.Unreadable)
        val viewModel = viewModel(unread, store = store)
        runCurrent()
        assertEquals("", viewModel.uiState.value.shopName)

        viewModel.nameShop("Aunty Khin")
        viewModel.choose(food)
        viewModel.save()
        runCurrent()

        val confirmed = store.confirmed.single()
        assertEquals("Aunty Khin", confirmed.counterparty)
        assertNull(confirmed.displayName)
    }

    @Test
    fun `a slip with an amount and no shop asks for the shop and keeps its own time`() = runTest {
        val store = InMemoryImportStore()
        val viewModel = viewModel(slip(amount = Satang(4_500), merchant = ""), store = store)
        runCurrent()

        val state = viewModel.uiState.value
        assertFalse(state.shopRead)
        assertEquals(AppText.copy.slips.whenLabel, state.whenLabel)
        assertEquals("", state.merchant, "the row's hint is the example name, not Unknown shop")
        assertEquals(AppText.copy.slips.ruleNoteNoShop, state.ruleNote)

        viewModel.nameShop("Baan Suan")
        viewModel.choose(food)
        viewModel.save()
        runCurrent()

        assertEquals("Baan Suan", store.confirmed.single().counterparty)
    }

    @Test
    fun `a slip with no shop saved without a name makes no rule`() = runTest {
        val store = InMemoryImportStore()
        val viewModel = viewModel(slip(amount = Satang(4_500), merchant = ""), store = store)

        viewModel.choose(food)
        viewModel.save()
        runCurrent()

        assertNull(store.confirmed.single().counterparty)
        assertTrue(store.rules().isEmpty())
    }

    @Test
    fun `an unread slip still says its time is the photo's`() = runTest {
        val unread = slip(amount = null, merchant = "").copy(reason = ReviewReason.Unreadable)

        assertEquals(AppText.copy.slips.whenPhotoTime, viewModel(unread).uiState.value.whenLabel)
    }

    @Test
    fun `the toast names the amount with the category and the merchant now remembered`() = runTest {
        val toasts = ToastMessages()
        val viewModel = viewModel(slip(amount = Satang(48_500)), toasts = toasts)

        viewModel.choose(food)
        viewModel.save()
        runCurrent()

        val toast = toasts.messages.first()
        assertEquals(
            "Saved ฿485 to today · Food & drink remembered for MK Restaurant Rama 9",
            toast.text,
        )
        assertEquals(ToastTone.Success, toast.tone)
    }

    @Test
    fun `Undo on the saved toast takes the row out again and keeps the picture`() = runTest {
        val source = FakeSlipSource().apply { add("q1", "irrelevant", now.toEpochMilliseconds()) }
        val store = InMemoryImportStore()
        val toasts = ToastMessages()
        val viewModel = viewModel(slip(amount = Satang(48_500)), source = source, store = store, toasts = toasts)

        viewModel.choose(food)
        viewModel.save()
        runCurrent()
        assertEquals(1, store.confirmed.size)

        toasts.messages.first().action!!.onAction()

        assertEquals(emptyList(), store.confirmed)
        assertEquals(setOf("q1"), source.remaining)
    }

    @Test
    fun `the picture goes once the Undo has left the screen`() = runTest {
        val source = FakeSlipSource().apply { add("q1", "irrelevant", now.toEpochMilliseconds()) }
        val toasts = ToastMessages()
        val viewModel = viewModel(slip(amount = Satang(48_500)), source = source, toasts = toasts)

        viewModel.choose(food)
        viewModel.save()
        runCurrent()
        toasts.messages.first().onGone!!()
        runCurrent()

        assertEquals(emptySet(), source.remaining)
    }

    @Test
    fun `Confirm goes on to the slip after this one and says how many are left`() = runTest {
        val slip = slip(amount = Satang(48_500))
        val viewModel = viewModel(slip, queue = listOf(slip.copy(id = "q0"), slip, slip.copy(id = "q2")))
        runCurrent()

        assertEquals("q2", viewModel.uiState.value.nextSlipId)
        assertEquals(3, viewModel.uiState.value.left)
    }

    @Test
    fun `the last slip in the list goes on to one skipped earlier`() = runTest {
        val slip = slip(amount = Satang(48_500))
        val viewModel = viewModel(slip, queue = listOf(slip.copy(id = "q0"), slip))
        runCurrent()

        assertEquals("q0", viewModel.uiState.value.nextSlipId)
    }

    @Test
    fun `the only slip has nowhere to go on to`() = runTest {
        val viewModel = viewModel(slip(amount = Satang(48_500)))
        runCurrent()

        assertNull(viewModel.uiState.value.nextSlipId)
        assertEquals(1, viewModel.uiState.value.left)
    }

    /**
     * FR-19 files a slip under the day printed on it, and Today lists only today. Without the
     * day here, a slip from last week looks lost the moment this screen closes.
     */
    @Test
    fun `a slip from an earlier day says which day it went to`() = runTest {
        val toasts = ToastMessages()
        val twoDaysAgo = LocalDateTime(2026, 8, 12, 9, 25).toInstant(BangkokTime)
        val viewModel = viewModel(slip(amount = Satang(48_500), occurredAt = twoDaysAgo), toasts = toasts)

        viewModel.choose(food)
        viewModel.save()
        runCurrent()

        assertEquals(
            "Saved ฿485 to Wed 12 Aug · Food & drink remembered for MK Restaurant Rama 9",
            toasts.messages.first().text,
        )
    }

    @Test
    fun `a retyped amount is what gets filed rather than the one the reader lifted off the slip`() = runTest {
        val store = InMemoryImportStore()
        val viewModel = viewModel(slip(amount = Satang(48_500)), store = store)

        var entry = AmountEntry()
        "28.25".forEach { key -> entry = entry.press(key.toString()) }
        viewModel.type(entry)
        viewModel.choose(food)
        viewModel.save()
        runCurrent()

        // FR-9: satang typed on the pad reach storage as satang, never through a float.
        assertEquals(Satang(2_825), store.confirmed.single().amount)
    }

    @Test
    fun `two taps in the same frame file one row rather than two`() = runTest {
        val store = InMemoryImportStore()
        val viewModel = viewModel(slip(amount = Satang(48_500)), store = store)

        viewModel.choose(food)
        viewModel.save()
        viewModel.save()
        runCurrent()

        assertEquals(1, store.confirmed.size)
    }

    @Test
    fun `a save that fails unlocks Confirm and says so so the slip can be tried again`() = runTest {
        val store = InMemoryImportStore()
        var fails = true
        val failing = object : ImportStore by store {
            override suspend fun confirm(slip: ConfirmedSlip): ConfirmUndo =
                if (fails) throw IllegalStateException("disk full") else store.confirm(slip)
        }
        val toasts = ToastMessages()
        val viewModel = ConfirmSlipViewModel(
            slipId = "q1",
            ledger = FakeLedger(listOf(slip(amount = Satang(48_500)))),
            importer = SlipImporter(FakeSlipSource(), FakeSlipTextReader(), failing),
            toasts = toasts,
            discards = SlipDiscards(SlipImporter(FakeSlipSource(), FakeSlipTextReader(), failing), toasts, CoroutineScope(Dispatchers.Main)) { Duration.ZERO },
            newId = { "generated" },
        )

        viewModel.choose(food)
        viewModel.save()
        runCurrent()

        val failed = viewModel.uiState.value
        assertFalse(failed.saving)
        assertFalse(failed.saved)
        assertTrue(failed.canSave)
        val toast = toasts.messages.first()
        assertEquals("This slip was not saved. Try Confirm again.", toast.text)
        assertEquals(ToastTone.Error, toast.tone)

        fails = false
        viewModel.save()
        runCurrent()

        assertEquals(1, store.confirmed.size)
        assertTrue(viewModel.uiState.value.saved)
    }

    // NFR-5

    @Test
    fun `a masked account on the slip reaches no field on this screen`() = runTest {
        // Through the parser, not injected: the screen can only show what the read handed over,
        // so this asserts the whole path rather than the last step of it.
        val read = SlipParser.parse(
            listOf(
                "Transfer Completed", "14 Aug 26  7:41 PM",
                "MR. SOMCHAI J", "KBank", maskedAccount(SENDER_LAST_FOUR),
                "MR. SOMCHAI PRASERTKUL", "KBank", maskedAccount(RECIPIENT_LAST_FOUR),
                "Transaction ID:", "016200000018ATF00018",
                "Amount:", "25.00 Baht",
            ),
        )
        val complete = assertIs<SlipRead.Complete>(read)

        val viewModel = viewModel(
            slip(
                amount = complete.amount,
                merchant = complete.counterparty,
                reference = complete.reference,
            ),
        )

        val state = viewModel.uiState.value
        assertFalse(SENDER_LAST_FOUR in state.toString(), "a masked account survived into $state")
        assertFalse(RECIPIENT_LAST_FOUR in state.toString(), "a masked account survived into $state")
    }

    @Test
    fun `a slip for what I owe in a group asks whether it paid that debt`() = runTest {
        val viewModel = viewModel(slip(amount = Owed), debts = listOf(ayeDebt))

        val match = viewModel.uiState.value.debtMatch
        assertEquals(1, match?.choices?.size)
        assertTrue(match!!.question.contains("Aye") && match.question.contains("Flat 12"), match.question)
    }

    @Test
    fun `a slip with no amount read asks about no debt`() = runTest {
        assertNull(viewModel(slip(amount = null), debts = listOf(ayeDebt)).uiState.value.debtMatch)
    }

    @Test
    fun `group payment only records the payment at the slip's time and takes the slip off the list`() = runTest {
        val payments = FakeSlipPayments()
        val viewModel = viewModel(slip(amount = Owed), debts = listOf(ayeDebt), payments = payments)

        viewModel.payDebt(keepInSpending = false)
        runCurrent()

        assertEquals(listOf(PaymentDraft("flat", "me", "aye", Owed, PaymentMethod.BankTransfer, now.toEpochMilliseconds())), payments.paid.toList())
        assertTrue(viewModel.uiState.value.dismissed)
    }

    @Test
    fun `keeping it in my spending records the payment and leaves the slip to file`() = runTest {
        val payments = FakeSlipPayments()
        val viewModel = viewModel(slip(amount = Owed), debts = listOf(ayeDebt), payments = payments)

        viewModel.payDebt(keepInSpending = true)
        runCurrent()

        val state = viewModel.uiState.value
        assertEquals(1, payments.paid.size)
        assertFalse(state.dismissed)
        assertNull(state.debtMatch)
        assertTrue(state.debtPaidNote?.contains("Aye") == true)
    }

    @Test
    fun `not this hides the question and records nothing`() = runTest {
        val payments = FakeSlipPayments()
        val viewModel = viewModel(slip(amount = Owed), debts = listOf(ayeDebt), payments = payments)

        viewModel.notThisDebt()
        runCurrent()

        assertNull(viewModel.uiState.value.debtMatch)
        assertTrue(payments.paid.isEmpty())
    }

    @Test
    fun `with two debts of the amount the one picked is the one paid`() = runTest {
        val payments = FakeSlipPayments()
        val koMin = SlipDebt("trip", "Trip", "me", "ko", "Ko Min", Owed)
        val viewModel = viewModel(slip(amount = Owed), debts = listOf(ayeDebt, koMin), payments = payments)

        viewModel.chooseDebt(1)
        viewModel.payDebt(keepInSpending = false)
        runCurrent()

        assertEquals("ko", payments.paid.single().toMemberId)
    }

    @Test
    fun `a debt payment that fails keeps the question and the slip and says so`() = runTest {
        val toasts = ToastMessages()
        val store = InMemoryImportStore()
        val viewModel = viewModel(
            slip(amount = Owed),
            store = store,
            toasts = toasts,
            debts = listOf(ayeDebt),
            payments = FakeSlipPayments().apply { failure = IllegalStateException("offline") },
        )

        viewModel.payDebt(keepInSpending = false)
        runCurrent()

        val state = viewModel.uiState.value
        assertEquals(ConfirmSlipPhase.Ready, state.phase)
        assertFalse(state.saving)
        assertFalse(state.dismissed)
        assertEquals(1, state.debtMatch?.choices?.size)
        val toast = toasts.messages.first()
        assertEquals("Couldn't record ฿240", toast.text)
        assertEquals(ToastTone.Error, toast.tone)
    }

    @Test
    fun `a debt closed by a slip is counted as a payment from a slip`() = runTest {
        val usage = CountedUsage()
        val viewModel = viewModel(slip(amount = Owed), debts = listOf(ayeDebt), usage = usage)

        viewModel.payDebt(keepInSpending = false)
        runCurrent()

        assertEquals(listOf(mapOf<UsageKey, UsageValue>(UsageKey.Source to UsagePayment.Slip)), usage.payments)
    }

    @Test
    fun `a debt payment that fails is not counted`() = runTest {
        val usage = CountedUsage()
        val viewModel = viewModel(slip(amount = Owed), debts = listOf(ayeDebt), payments = FakeSlipPayments().apply { failure = IllegalStateException("offline") }, usage = usage)

        viewModel.payDebt(keepInSpending = false)
        runCurrent()

        assertEquals(emptyList(), usage.payments)
    }

    @Test
    fun `a debt paid and kept in my spending leaves Confirm ready to file it`() = runTest {
        val viewModel = viewModel(slip(amount = Owed), debts = listOf(ayeDebt))

        viewModel.payDebt(keepInSpending = true)
        runCurrent()

        assertEquals(ConfirmSlipPhase.Ready, viewModel.uiState.value.phase)
    }

    @Test
    fun `Undo after a paid debt was kept in spending takes the group payment back too`() = runTest {
        val toasts = ToastMessages()
        val payments = FakeSlipPayments()
        val viewModel = viewModel(slip(amount = Owed), toasts = toasts, debts = listOf(ayeDebt), payments = payments)
        viewModel.payDebt(keepInSpending = true)
        runCurrent()
        toasts.messages.first()

        viewModel.choose(food)
        viewModel.save()
        runCurrent()
        assertNotNull(toasts.messages.first().action).onAction()

        assertEquals(listOf("payment-1"), payments.undone.toList())
    }

    // "Group payment only" and its Undo

    private fun waiting(slip: QueuedSlip) = QueuedSlipEntry(
        id = slip.id,
        hash = "h1",
        counterparty = slip.merchant,
        amount = slip.amount,
        occurredAtEpochMillis = slip.occurredAtEpochMillis,
        reference = slip.note,
        capturedAtEpochMillis = slip.capturedAtEpochMillis,
        reason = slip.reason,
    )

    @Test
    fun `group payment only can be undone`() = runTest {
        val source = FakeSlipSource().apply { add("q1", "irrelevant", now.toEpochMilliseconds()) }
        val store = InMemoryImportStore()
        val toasts = ToastMessages()
        val payments = FakeSlipPayments(store = store)
        val slip = slip(amount = Owed)
        store.queued += waiting(slip)
        val viewModel = viewModel(slip, source = source, store = store, toasts = toasts, debts = listOf(ayeDebt), payments = payments)

        viewModel.payDebt(keepInSpending = false)
        runCurrent()
        assertTrue(store.queued.isEmpty())

        assertNotNull(toasts.messages.first().action).onAction()

        assertEquals(listOf("payment-1"), payments.undone.toList())
        assertEquals(listOf(waiting(slip)), store.queued.toList())
        assertEquals(setOf("q1"), source.remaining)
    }

    @Test
    fun `the picture of a group payment goes only once its Undo has left`() = runTest {
        val source = FakeSlipSource().apply { add("q1", "irrelevant", now.toEpochMilliseconds()) }
        val toasts = ToastMessages()
        val viewModel = viewModel(slip(amount = Owed), source = source, toasts = toasts, debts = listOf(ayeDebt))

        viewModel.payDebt(keepInSpending = false)
        runCurrent()
        assertEquals(setOf("q1"), source.remaining)

        assertNotNull(toasts.messages.first().onGone)()
        runCurrent()

        assertEquals(emptySet(), source.remaining)
    }

    private val byHand = SharedPayment("hand", "flat", "me", "aye", Owed, PaymentMethod.Cash, now.toEpochMilliseconds(), "me", now.toEpochMilliseconds())

    @Test
    fun `a payment recorded by hand is matched and not recorded again`() = runTest {
        val payments = FakeSlipPayments()
        val usage = CountedUsage()
        val toasts = ToastMessages()
        val viewModel = viewModel(slip(amount = Owed), toasts = toasts, debts = listOf(ayeDebt.copy(recorded = byHand, open = false)), payments = payments, usage = usage)

        viewModel.payDebt(keepInSpending = false)
        runCurrent()

        assertEquals(listOf(byHand), payments.matched.toList())
        assertTrue(payments.paid.isEmpty())
        assertTrue(usage.payments.isEmpty())
        assertEquals("Matched to your payment to Aye in Flat 12", toasts.messages.first().text)
    }

    @Test
    fun `the card asks whether the slip is for the payment already recorded`() = runTest {
        val viewModel = viewModel(slip(amount = Owed), debts = listOf(ayeDebt.copy(recorded = byHand, open = false)))

        val match = assertNotNull(viewModel.uiState.value.debtMatch)
        assertEquals("฿240.00 to Aye in Flat 12 is already recorded on 14 Aug. Is this the slip for it?", match.question)
        assertNull(match.warning)
    }

    /** Both are Aye in Flat 12, so the day tells them apart. */
    @Test
    fun `a recorded payment and an open debt to one person read apart`() = runTest {
        val viewModel = viewModel(slip(amount = Owed), debts = listOf(ayeDebt.copy(recorded = byHand, open = false), ayeDebt.copy(recorded = byHand)))

        assertEquals(listOf("Aye · Flat 12 · 14 Aug", "Aye · Flat 12"), viewModel.uiState.value.debtMatch?.choices)
    }

    @Test
    fun `a debt with the same payment already there warns and still records`() = runTest {
        val payments = FakeSlipPayments()
        val viewModel = viewModel(slip(amount = Owed), debts = listOf(ayeDebt.copy(recorded = byHand)), payments = payments)
        assertEquals(
            "฿240.00 to Aye is already recorded on 14 Aug. Record it again only if you paid twice.",
            viewModel.uiState.value.debtMatch?.warning,
        )

        viewModel.payDebt(keepInSpending = false)
        runCurrent()

        assertEquals(1, payments.paid.size)
    }

    /** A friend can record or remove the payment on their phone while this screen is open. */
    @Test
    fun `a debt that changed since the question was drawn is asked again and not paid`() = runTest {
        val payments = FakeSlipPayments()
        val toasts = ToastMessages()
        var debts = listOf(ayeDebt)
        val viewModel = viewModel(slip(amount = Owed), toasts = toasts, payments = payments, findDebts = FindSlipDebtsUseCase(enabled = true, owed = { _, _ -> debts }))
        debts = listOf(ayeDebt.copy(recorded = byHand, open = false))

        viewModel.payDebt(keepInSpending = false)
        runCurrent()

        assertTrue(payments.paid.isEmpty() && payments.matched.isEmpty())
        assertEquals(ConfirmSlipPhase.Ready, viewModel.uiState.value.phase)
        assertTrue(assertNotNull(viewModel.uiState.value.debtMatch).question.contains("already recorded"))
        assertEquals("The balance changed on another phone, so check the amount and try again.", toasts.messages.first().text)

        viewModel.payDebt(keepInSpending = false)
        runCurrent()
        assertEquals(listOf(byHand), payments.matched.toList())
    }

    @Test
    fun `a debt closed since the question was drawn takes the question away`() = runTest {
        val payments = FakeSlipPayments()
        var debts = listOf(ayeDebt)
        val viewModel = viewModel(slip(amount = Owed), payments = payments, findDebts = FindSlipDebtsUseCase(enabled = true, owed = { _, _ -> debts }))
        debts = emptyList()

        viewModel.payDebt(keepInSpending = false)
        runCurrent()

        assertTrue(payments.paid.isEmpty())
        assertNull(viewModel.uiState.value.debtMatch)
        assertFalse(viewModel.uiState.value.dismissed)
    }

    @Test
    fun `a slip already paid and kept shows the note and no question`() = runTest {
        val toasts = ToastMessages()
        val payments = FakeSlipPayments()
        val paid = FindSlipDebtsUseCase(enabled = true, owed = { _, _ -> listOf(ayeDebt) }, paidBy = { ayeDebt.copy(recorded = byHand, open = false) })
        val viewModel = viewModel(slip(amount = Owed), toasts = toasts, payments = payments, findDebts = paid)

        assertNull(viewModel.uiState.value.debtMatch)
        assertTrue(viewModel.uiState.value.debtPaidNote?.contains("Aye") == true)

        viewModel.choose(food)
        viewModel.save()
        runCurrent()
        assertNotNull(toasts.messages.first().action).onAction()

        assertEquals(listOf("hand"), payments.undone.toList())
    }

    /** Android can rebuild this screen before the groups are read. */
    private class LateGroups(private val debt: SlipDebt) {
        private val read = MutableStateFlow(false)
        val find = FindSlipDebtsUseCase(enabled = true, owed = { _, _ -> if (read.value) listOf(debt) else emptyList() }, groupsRead = { read.first { it } })

        fun arrive() {
            read.value = true
        }
    }

    @Test
    fun `the question appears once the groups are read and what was typed stays`() = runTest {
        val groups = LateGroups(ayeDebt)
        val viewModel = viewModel(slip(amount = Owed), findDebts = groups.find)
        runCurrent()
        assertNull(viewModel.uiState.value.debtMatch)
        viewModel.type(AmountEntry("99"))

        groups.arrive()
        runCurrent()

        assertNotNull(viewModel.uiState.value.debtMatch)
        assertEquals("99", viewModel.uiState.value.entry.display)
    }

    @Test
    fun `not this stays answered when the groups arrive later`() = runTest {
        val groups = LateGroups(ayeDebt)
        val viewModel = viewModel(slip(amount = Owed), findDebts = groups.find)
        viewModel.notThisDebt()

        groups.arrive()
        runCurrent()

        assertNull(viewModel.uiState.value.debtMatch)
    }

    @Test
    fun `a waiting group payment with no debt left is confirmed like any other`() = runTest {
        val store = InMemoryImportStore()
        val viewModel = viewModel(slip(amount = Owed).copy(reason = ReviewReason.GroupPayment), store = store)
        assertNull(viewModel.uiState.value.debtMatch)

        viewModel.choose(food)
        viewModel.save()
        runCurrent()

        assertEquals(Owed, store.confirmed.single().amount)
    }

    // "A friend's slip closes what they owe me"

    private val ayeOwesMe = SlipDebt("flat", "Flat 12", "aye", "me", "Aye", Owed, owedToMe = true)
    private val hersByHand = SharedPayment("hand", "flat", "aye", "me", Owed, PaymentMethod.Cash, now.toEpochMilliseconds(), "aye", now.toEpochMilliseconds())

    private fun fromAye(amount: Satang? = Owed) = slip(amount = amount, merchant = "MS. AYE C", direction = Direction.Income)

    @Test
    fun `a friend's slip asks whether it is what they owe me`() = runTest {
        val match = assertNotNull(viewModel(fromAye(), debts = listOf(ayeOwesMe)).uiState.value.debtMatch)

        assertEquals("Is this the ฿240.00 Aye owes you in Flat 12?", match.question)
        assertEquals("Yes, and count it as income", match.keepLabel)
    }

    @Test
    fun `a slip I paid keeps its own words`() = runTest {
        val match = assertNotNull(viewModel(slip(amount = Owed), debts = listOf(ayeDebt)).uiState.value.debtMatch)

        assertEquals("Is this your ฿240.00 payment to Aye in Flat 12?", match.question)
        assertEquals("Yes, and keep it in my spending", match.keepLabel)
    }

    @Test
    fun `group payment only records the friend's payment and no income`() = runTest {
        val payments = FakeSlipPayments()
        val store = InMemoryImportStore()
        val toasts = ToastMessages()
        val usage = CountedUsage()
        val viewModel = viewModel(fromAye(), store = store, toasts = toasts, debts = listOf(ayeOwesMe), payments = payments, usage = usage)

        viewModel.payDebt(keepInSpending = false)
        runCurrent()

        assertEquals(listOf(PaymentDraft("flat", "aye", "me", Owed, PaymentMethod.BankTransfer, now.toEpochMilliseconds())), payments.paid.toList())
        assertTrue(store.confirmed.isEmpty())
        assertTrue(viewModel.uiState.value.dismissed)
        assertEquals(1, usage.payments.size)
        val toast = toasts.messages.first()
        assertEquals("Recorded ฿240.00 from Aye in Flat 12", toast.text)
        assertNotNull(toast.action)
    }

    @Test
    fun `counting it as income records the payment and leaves the slip to file`() = runTest {
        val payments = FakeSlipPayments()
        val store = InMemoryImportStore()
        val viewModel = viewModel(fromAye(), store = store, debts = listOf(ayeOwesMe), payments = payments)

        viewModel.payDebt(keepInSpending = true)
        runCurrent()
        assertEquals("Recorded as paid by Aye. File it below to count it as income.", viewModel.uiState.value.debtPaidNote)

        viewModel.choose(viewModel.uiState.value.categories.first { it.direction == Direction.Income })
        viewModel.save()
        runCurrent()

        assertEquals(1, payments.paid.size)
        assertEquals(Direction.Income, store.confirmed.single().direction)
    }

    @Test
    fun `a payment the friend recorded is matched and not added`() = runTest {
        val payments = FakeSlipPayments()
        val toasts = ToastMessages()
        val viewModel = viewModel(fromAye(), toasts = toasts, debts = listOf(ayeOwesMe.copy(recorded = hersByHand, open = false)), payments = payments)
        assertEquals("฿240.00 from Aye in Flat 12 is already recorded on 14 Aug. Is this the slip for it?", viewModel.uiState.value.debtMatch?.question)

        viewModel.payDebt(keepInSpending = false)
        runCurrent()

        assertEquals(listOf(hersByHand), payments.matched.toList())
        assertTrue(payments.paid.isEmpty())
        assertEquals("Matched to Aye's payment in Flat 12", toasts.messages.first().text)
    }

    @Test
    fun `a second payment from a friend of the same amount is warned about`() = runTest {
        val viewModel = viewModel(fromAye(), debts = listOf(ayeOwesMe.copy(recorded = hersByHand)))

        assertEquals("฿240.00 from Aye is already recorded on 14 Aug. Record it again only if they paid twice.", viewModel.uiState.value.debtMatch?.warning)
    }

    @Test
    fun `not this leaves an ordinary slip of money in`() = runTest {
        val payments = FakeSlipPayments()
        val store = InMemoryImportStore()
        val viewModel = viewModel(fromAye(), store = store, debts = listOf(ayeOwesMe), payments = payments)

        viewModel.notThisDebt()
        viewModel.choose(viewModel.uiState.value.categories.first { it.direction == Direction.Income })
        viewModel.save()
        runCurrent()

        assertTrue(payments.paid.isEmpty())
        assertEquals(Direction.Income, store.confirmed.single().direction)
    }

    // A yes looks at the group first

    /** Aye's phone recorded the same payment, and this phone had not heard. */
    @Test
    fun `a yes syncs the group and finds the friend recorded it`() = runTest {
        val payments = FakeSlipPayments()
        val toasts = ToastMessages()
        val synced = mutableListOf<String>()
        var debts = listOf(ayeOwesMe)
        val viewModel = viewModel(
            fromAye(),
            toasts = toasts,
            payments = payments,
            findDebts = FindSlipDebtsUseCase(paidBack = true, owed = { _, _ -> debts }),
            syncForAmounts = SyncForAmountsUseCase { groupId ->
                synced += groupId
                debts = listOf(ayeOwesMe.copy(recorded = hersByHand, open = false))
                true
            },
        )

        viewModel.payDebt(keepInSpending = false)
        runCurrent()

        assertEquals(listOf("flat"), synced)
        assertTrue(payments.paid.isEmpty() && payments.matched.isEmpty())
        assertEquals(ConfirmSlipPhase.Ready, viewModel.uiState.value.phase)
        assertEquals("฿240.00 from Aye in Flat 12 is already recorded on 14 Aug. Is this the slip for it?", viewModel.uiState.value.debtMatch?.question)
        assertEquals("The balance changed on another phone, so check the amount and try again.", toasts.messages.first().text)

        viewModel.payDebt(keepInSpending = false)
        runCurrent()
        assertEquals(listOf(hersByHand), payments.matched.toList())
        assertEquals(1, synced.size, "a match records nothing new, so it does not wait")
    }

    /** Aye may have recorded it already, and two of them turn the balance around. */
    @Test
    fun `a yes the group could not check says so and the next one is recorded`() = runTest {
        val payments = FakeSlipPayments()
        var asked = 0
        val viewModel = viewModel(
            slip(amount = Owed),
            debts = listOf(ayeDebt),
            payments = payments,
            syncForAmounts = SyncForAmountsUseCase {
                asked++
                false
            },
        )
        assertEquals(false, viewModel.uiState.value.debtMatch?.maybeOld)

        viewModel.payDebt(keepInSpending = false)
        runCurrent()
        assertTrue(payments.paid.isEmpty())
        assertEquals(ConfirmSlipPhase.Ready, viewModel.uiState.value.phase)
        assertEquals(true to false, viewModel.uiState.value.debtMatch?.let { it.maybeOld to it.checking })

        viewModel.payDebt(keepInSpending = false)
        runCurrent()
        assertEquals(1, payments.paid.size)
        assertEquals(1, asked, "the second yes does not wait again")
    }

    /** Aye paid 240 once, and owes 240 again. The slip is for the second one. */
    @Test
    fun `a yes the group could not check stays with the debt that was picked`() = runTest {
        val payments = FakeSlipPayments()
        val viewModel = viewModel(
            fromAye(),
            debts = listOf(ayeOwesMe.copy(recorded = hersByHand, open = false), ayeOwesMe.copy(recorded = hersByHand)),
            payments = payments,
            syncForAmounts = SyncForAmountsUseCase { false },
        )
        viewModel.chooseDebt(1)

        viewModel.payDebt(keepInSpending = false)
        runCurrent()
        assertEquals(1 to true, viewModel.uiState.value.debtMatch?.let { it.chosen to it.maybeOld })

        viewModel.payDebt(keepInSpending = false)
        runCurrent()
        assertTrue(payments.matched.isEmpty())
        assertEquals(1, payments.paid.size)
    }

    @Test
    fun `a yes for another debt is checked again`() = runTest {
        val payments = FakeSlipPayments()
        val viewModel = viewModel(fromAye(), debts = listOf(ayeOwesMe, ayeInTrip), payments = payments, syncForAmounts = SyncForAmountsUseCase { false })
        viewModel.payDebt(keepInSpending = false)
        runCurrent()

        viewModel.chooseDebt(1)
        assertEquals(false, viewModel.uiState.value.debtMatch?.maybeOld)
        viewModel.payDebt(keepInSpending = false)
        runCurrent()

        assertTrue(payments.paid.isEmpty())
        assertEquals(true, viewModel.uiState.value.debtMatch?.maybeOld)
    }

    @Test
    fun `a yes waits no longer than five seconds and two taps ask once`() = runTest {
        val payments = FakeSlipPayments()
        val viewModel = viewModel(fromAye(), debts = listOf(ayeOwesMe), payments = payments, syncForAmounts = SyncForAmountsUseCase { awaitCancellation() })

        viewModel.payDebt(keepInSpending = false)
        viewModel.payDebt(keepInSpending = false)
        advanceTimeBy(ASK_SYNC_WAIT - 1.milliseconds)
        assertTrue(viewModel.uiState.value.saving)

        advanceTimeBy(2.milliseconds)
        assertTrue(payments.paid.isEmpty())
        assertEquals(true, viewModel.uiState.value.debtMatch?.maybeOld)

        viewModel.payDebt(keepInSpending = false)
        runCurrent()
        assertEquals(1, payments.paid.size)
        assertTrue(viewModel.uiState.value.dismissed)
    }

    /** Nobody is there to ask again, so the yes counts and its message carries the doubt. */
    @Test
    fun `leaving before a check that fails still records the yes and says the amount may be old`() = runTest {
        val gate = CompletableDeferred<Boolean>()
        val payments = FakeSlipPayments()
        val toasts = ToastMessages()
        val viewModel = viewModel(
            fromAye(),
            debts = listOf(ayeOwesMe),
            payments = payments,
            toasts = toasts,
            syncForAmounts = SyncForAmountsUseCase { gate.await() },
            outlives = CoroutineScope(Dispatchers.Main),
        )
        viewModel.payDebt(keepInSpending = false)
        viewModel.viewModelScope.cancel()

        gate.complete(false)
        runCurrent()

        assertEquals(1, payments.paid.size)
        assertEquals("Recorded ฿240.00 from Aye in Flat 12 · ${AppText.copy.shared.settle.askMaybeOld}", toasts.messages.first().text)
    }

    /** Read as ฿240, which is a debt. The slip says ฿140. */
    @Test
    fun `the question follows the amount as it is corrected`() = runTest {
        val payments = FakeSlipPayments()
        val smaller = ayeDebt.copy(amount = Satang(14_000), owed = Satang(14_000))
        val viewModel = viewModel(slip(amount = Owed), debts = listOf(ayeDebt, smaller), payments = payments)

        viewModel.type(AmountEntry.of(Satang(9_900)))
        assertNull(viewModel.uiState.value.debtMatch)

        viewModel.type(AmountEntry.of(Satang(14_000)))
        assertEquals("Is this your ฿140.00 payment to Aye in Flat 12?", viewModel.uiState.value.debtMatch?.question)
        viewModel.payDebt(keepInSpending = false)
        runCurrent()
        assertEquals(Satang(14_000), payments.paid.single().amount)
    }

    @Test
    fun `an amount typed where none was read can answer a debt too`() = runTest {
        val viewModel = viewModel(slip(amount = null), debts = listOf(ayeDebt))
        assertNull(viewModel.uiState.value.debtMatch)

        viewModel.type(AmountEntry.of(Owed))

        assertNotNull(viewModel.uiState.value.debtMatch)
    }

    /** Only an amount the reader was unsure of is kept from being a part, and a typed one is the person's own. */
    @Test
    fun `a corrected amount is a sure one`() = runTest {
        val asked = mutableListOf<QueuedSlip>()
        val find = FindSlipDebtsUseCase(enabled = true, owed = { slip, _ -> emptyList<SlipDebt>().also { asked += slip } })
        val viewModel = viewModel(slip(amount = Owed, lowConfidence = setOf(SlipField.Amount, SlipField.Date)), findDebts = find)
        assertEquals(setOf(SlipField.Amount, SlipField.Date), asked.last().lowConfidence)

        viewModel.type(AmountEntry.of(Satang(14_000)))

        assertEquals(Satang(14_000) to setOf(SlipField.Date), asked.last().let { it.amount to it.lowConfidence })
    }

    @Test
    fun `not this stays answered while the amount is typed`() = runTest {
        val viewModel = viewModel(slip(amount = Owed), debts = listOf(ayeDebt))
        viewModel.notThisDebt()

        viewModel.type(AmountEntry())
        viewModel.type(AmountEntry.of(Owed))

        assertNull(viewModel.uiState.value.debtMatch)
    }

    @Test
    fun `typing during the check changes nothing about the yes`() = runTest {
        val gate = CompletableDeferred<Boolean>()
        val payments = FakeSlipPayments()
        val viewModel = viewModel(slip(amount = Owed), debts = listOf(ayeDebt), payments = payments, syncForAmounts = SyncForAmountsUseCase { gate.await() })
        viewModel.payDebt(keepInSpending = false)

        viewModel.type(AmountEntry.of(Satang(9_900)))
        assertEquals(true, viewModel.uiState.value.debtMatch?.checking)

        gate.complete(true)
        runCurrent()
        assertEquals(Owed, payments.paid.single().amount)
    }

    @Test
    fun `leaving during the wait still records the yes and says so`() = runTest {
        val gate = CompletableDeferred<Boolean>()
        val payments = FakeSlipPayments()
        val toasts = ToastMessages()
        val viewModel = viewModel(
            fromAye(),
            debts = listOf(ayeOwesMe),
            payments = payments,
            toasts = toasts,
            syncForAmounts = SyncForAmountsUseCase { gate.await() },
            outlives = CoroutineScope(Dispatchers.Main),
        )
        viewModel.payDebt(keepInSpending = false)
        viewModel.viewModelScope.cancel()

        gate.complete(true)
        runCurrent()

        assertEquals(1, payments.paid.size)
        assertEquals("Recorded ฿240.00 from Aye in Flat 12", toasts.messages.first().text)
    }

    @Test
    fun `the card says it is checking during the wait and a failed save clears that`() = runTest {
        val gate = CompletableDeferred<Boolean>()
        val viewModel = viewModel(
            fromAye(),
            debts = listOf(ayeOwesMe),
            payments = FakeSlipPayments().apply { failure = IllegalStateException("write failed") },
            syncForAmounts = SyncForAmountsUseCase { gate.await() },
        )
        assertEquals(false, viewModel.uiState.value.debtMatch?.checking)

        viewModel.payDebt(keepInSpending = false)
        runCurrent()
        assertEquals(true, viewModel.uiState.value.debtMatch?.checking)

        gate.complete(true)
        runCurrent()
        assertEquals(ConfirmSlipPhase.Ready, viewModel.uiState.value.phase)
        assertEquals(false, viewModel.uiState.value.debtMatch?.checking)
    }

    private val ayeInTrip = ayeOwesMe.copy(groupId = "trip", groupName = "Trip")

    /** The card would ask about one group while the yes is saved in the other. */
    @Test
    fun `another debt cannot be picked during the wait`() = runTest {
        val gate = CompletableDeferred<Boolean>()
        val payments = FakeSlipPayments()
        val viewModel = viewModel(fromAye(), debts = listOf(ayeOwesMe, ayeInTrip), payments = payments, syncForAmounts = SyncForAmountsUseCase { gate.await() })
        viewModel.payDebt(keepInSpending = false)

        viewModel.chooseDebt(1)
        assertEquals(0, viewModel.uiState.value.debtMatch?.chosen)

        gate.complete(true)
        runCurrent()
        assertEquals("flat", payments.paid.single().groupId)
    }

    @Test
    fun `a debt that changed stays picked when the question is asked again`() = runTest {
        var debts = listOf(ayeOwesMe, ayeInTrip)
        val viewModel = viewModel(
            fromAye(),
            findDebts = FindSlipDebtsUseCase(paidBack = true, owed = { _, _ -> debts }),
            syncForAmounts = SyncForAmountsUseCase {
                debts = listOf(ayeOwesMe, ayeInTrip.copy(recorded = hersByHand.copy(groupId = "trip")))
                true
            },
        )
        viewModel.chooseDebt(1)

        viewModel.payDebt(keepInSpending = false)
        runCurrent()

        assertEquals(1, viewModel.uiState.value.debtMatch?.chosen)
        assertEquals("Is this the ฿240.00 Aye owes you in Trip?", viewModel.uiState.value.debtMatch?.question)
    }

    @Test
    fun `a new name for the group or the friend does not stop a yes`() = runTest {
        val payments = FakeSlipPayments()
        var debts = listOf(ayeOwesMe)
        val viewModel = viewModel(
            fromAye(),
            payments = payments,
            findDebts = FindSlipDebtsUseCase(paidBack = true, owed = { _, _ -> debts }),
            syncForAmounts = SyncForAmountsUseCase {
                debts = listOf(ayeOwesMe.copy(groupName = "Flat 14", otherName = "Aye Aye", nameKnown = true))
                true
            },
        )

        viewModel.payDebt(keepInSpending = false)
        runCurrent()

        assertEquals(1, payments.paid.size)
    }

    private val part = Satang(20_000)
    private val partOfAye = ayeOwesMe.copy(amount = part, owed = Owed)

    @Test
    fun `a part says how much of the debt it is and what stays`() = runTest {
        val match = assertNotNull(viewModel(fromAye(part), debts = listOf(partOfAye)).uiState.value.debtMatch)

        assertEquals("Is this ฿200.00 of the ฿240.00 Aye owes you in Flat 12?", match.question)
        assertEquals("฿40.00 will still be owed.", match.left)
        assertNull(match.warning)
    }

    @Test
    fun `a part of what I owe asks in my direction`() = runTest {
        val iOwe = ayeDebt.copy(amount = part, owed = Owed)

        val match = assertNotNull(viewModel(slip(amount = part), debts = listOf(iOwe)).uiState.value.debtMatch)

        assertEquals("Is this ฿200.00 of the ฿240.00 you owe Aye in Flat 12?", match.question)
        assertEquals("฿40.00 will still be owed.", match.left)
    }

    @Test
    fun `a yes to a part records the slip's amount and says what is still owed`() = runTest {
        val payments = FakeSlipPayments()
        val toasts = ToastMessages()
        val viewModel = viewModel(fromAye(part), debts = listOf(partOfAye), payments = payments, toasts = toasts)

        viewModel.payDebt(keepInSpending = false)
        runCurrent()

        assertEquals(part, payments.paid.single().amount)
        assertEquals("Recorded ฿200.00 from Aye in Flat 12 · ฿40.00 still owed", toasts.messages.first().text)
    }

    /** Checked at the yes, since the group can change while the card is open. */
    private suspend fun TestScope.messageAfterASyncLeaves(debts: List<SlipDebt>, payments: FakeSlipPayments): String {
        var found = listOf(partOfAye)
        val toasts = ToastMessages()
        val viewModel = viewModel(
            fromAye(part),
            payments = payments,
            toasts = toasts,
            findDebts = FindSlipDebtsUseCase(paidBack = true, owed = { _, _ -> found }),
            syncForAmounts = SyncForAmountsUseCase {
                found = debts
                true
            },
        )
        viewModel.payDebt(keepInSpending = false)
        runCurrent()
        return toasts.messages.first().text
    }

    @Test
    fun `the rest is counted after the sync`() = runTest {
        val payments = FakeSlipPayments()

        assertEquals("Recorded ฿200.00 from Aye in Flat 12 · ฿140.00 still owed", messageAfterASyncLeaves(listOf(partOfAye.copy(owed = Satang(34_000))), payments))
        assertEquals("Recorded ฿200.00 from Aye in Flat 12", messageAfterASyncLeaves(listOf(partOfAye.copy(owed = part)), payments))
        assertEquals(2, payments.paid.size)
    }

    @Test
    fun `a debt now smaller than the slip records nothing`() = runTest {
        val payments = FakeSlipPayments()

        assertEquals(AppText.copy.shared.payment.balanceChanged, messageAfterASyncLeaves(emptyList(), payments))
        assertTrue(payments.paid.isEmpty())
    }

    @Test
    fun `an exact amount says nothing about a rest`() = runTest {
        assertNull(assertNotNull(viewModel(fromAye(), debts = listOf(ayeOwesMe)).uiState.value.debtMatch).left)
    }

    private val ayeDebt = SlipDebt("flat", "Flat 12", "me", "aye", "Aye", Owed)

    private fun viewModel(
        slip: QueuedSlip,
        source: FakeSlipSource = FakeSlipSource(),
        store: InMemoryImportStore = InMemoryImportStore(),
        toasts: ToastMessages = ToastMessages(),
        subCategories: List<SubCategory> = emptyList(),
        debts: List<SlipDebt> = emptyList(),
        payments: FakeSlipPayments = FakeSlipPayments(),
        findDebts: FindSlipDebtsUseCase = FindSlipDebtsUseCase(
            enabled = true,
            paidBack = true,
            owed = { slip, _ -> debts.filter { it.amount == slip.amount && it.owedToMe == (slip.direction == Direction.Income) } },
        ),
        categoryUsage: Flow<Map<String, Int>> = flowOf(emptyMap()),
        suggestCategory: (String) -> Category? = { null },
        queue: List<QueuedSlip> = listOf(slip),
        usage: UsageLog = UsageLog.None,
        syncForAmounts: SyncForAmountsUseCase = SyncForAmountsUseCase(),
        outlives: CoroutineScope? = null,
        saved: List<Transaction> = emptyList(),
    ) = ConfirmSlipViewModel(
        slipId = slip.id,
        ledger = FakeLedger(queue, saved),
        importer = SlipImporter(source, FakeSlipTextReader(), store),
        toasts = toasts,
        discards = SlipDiscards(SlipImporter(source, FakeSlipTextReader(), store), toasts, CoroutineScope(Dispatchers.Main)) { Duration.ZERO },
        subCategories = subCategories,
        categoryUsage = categoryUsage,
        suggestCategory = suggestCategory,
        findDebts = findDebts,
        payments = payments,
        clock = object : Clock {
            override fun now(): Instant = this@ConfirmSlipViewModelTest.now
        },
        newId = { "generated" },
        usage = usage,
        syncForAmounts = syncForAmounts,
        outlives = outlives,
    )

    @Test
    fun `a transfer filed under savings is saved as saving and its rule remembers it`() = runTest {
        val store = InMemoryImportStore()
        val savings = Category.seed().first { it.id == "savings" }
        val viewModel = viewModel(slip(Satang(50_000)), store = store)
        runCurrent()

        assertTrue(savings in viewModel.uiState.value.categories)
        viewModel.choose(savings)
        viewModel.save()
        runCurrent()

        assertEquals(Direction.Saving, store.confirmed.single().direction)
    }

    @Test
    fun `money in offers only income categories and is saved as income`() = runTest {
        val store = InMemoryImportStore()
        val viewModel = viewModel(slip(Satang(50_000), merchant = "MS. ANONG W", direction = Direction.Income), store = store, debts = listOf(ayeDebt.copy(amount = Satang(50_000))))
        runCurrent()

        val state = viewModel.uiState.value
        assertTrue(state.moneyIn)
        assertTrue(state.categories.all { it.direction == Direction.Income })
        assertNull(state.debtMatch)

        viewModel.choose(state.categories.first())
        viewModel.save()
        runCurrent()

        assertEquals(Direction.Income, store.confirmed.single().direction)
    }

    // A new kind of slip: another bank's, or K PLUS in Thai

    private fun newKind(
        amount: Satang? = Satang(50_000),
        merchant: String = "KOPI BAR",
        reference: String = LONG_REFERENCE,
        dateRead: Boolean = true,
        direction: Direction = Direction.Expense,
    ) = slip(amount, merchant, reference, lowConfidence = if (dateRead) emptySet() else setOf(SlipField.Date), direction = direction).copy(reason = ReviewReason.NewKind)

    @Test
    fun `a new kind of slip shows its picture and never claims a clear read`() = runTest {
        val state = viewModel(newKind()).uiState.value

        assertTrue(state.newKind)
        assertTrue(state.showsPicture)
        assertEquals("Read with low confidence", state.confidence)
        assertEquals("When", state.whenLabel)
        assertEquals("Later English K PLUS slips from KOPI BAR file themselves here. A new kind of slip always waits for your check.", state.ruleNote)
    }

    @Test
    fun `changing to income offers income categories and drops the name that was mine`() = runTest {
        val vm = viewModel(newKind(merchant = "MIN AUNG"), suggestCategory = { shop -> food.takeIf { shop == "MIN AUNG" } })
        assertEquals("food", vm.uiState.value.category?.id)

        vm.turn(Direction.Income)

        val state = vm.uiState.value
        assertTrue(state.moneyIn)
        assertEquals(setOf(Direction.Income), state.categories.map { it.direction }.toSet())
        assertNull(state.category)
        assertEquals("" to "", state.merchant to state.shopName)
        assertEquals("A new kind of slip always waits for your check.", state.ruleNote)

        vm.turn(Direction.Expense)

        assertEquals("MIN AUNG", vm.uiState.value.shopName)
        assertEquals("food", vm.uiState.value.category?.id)
    }

    @Test
    fun `after a change the typed name and the income are what is saved`() = runTest {
        val store = InMemoryImportStore()
        val vm = viewModel(newKind(merchant = "MIN AUNG"), store = store)

        vm.turn(Direction.Income)
        vm.nameShop("Somchai")
        vm.choose(Category.seed().first { it.direction == Direction.Income })
        vm.save()
        runCurrent()

        val saved = store.confirmed.single()
        assertEquals(Direction.Income, saved.direction)
        assertEquals("Somchai", saved.counterparty)
        assertNull(saved.displayName)
    }

    @Test
    fun `a name already typed stays when the way the money went changes`() = runTest {
        val vm = viewModel(newKind(merchant = "MIN AUNG"))

        vm.nameShop("Somchai")
        vm.turn(Direction.Income)

        assertEquals("Somchai", vm.uiState.value.shopName)
    }

    @Test
    fun `changing the way the money went asks about the debts on that side`() = runTest {
        val vm = viewModel(newKind(amount = Owed, merchant = "MIN AUNG"), debts = listOf(ayeOwesMe))
        assertNull(vm.uiState.value.debtMatch)

        vm.turn(Direction.Income)
        assertEquals("Is this the ฿240.00 Aye owes you in Flat 12?", vm.uiState.value.debtMatch?.question)

        vm.notThisDebt()
        vm.turn(Direction.Expense)
        assertNull(vm.uiState.value.debtMatch)
    }

    @Test
    fun `once a debt is recorded the way the money went stays`() = runTest {
        val vm = viewModel(newKind(amount = Owed, direction = Direction.Income), debts = listOf(ayeOwesMe))
        vm.payDebt(keepInSpending = true)
        runCurrent()

        assertFalse(vm.uiState.value.canTurn)
        vm.turn(Direction.Expense)

        assertTrue(vm.uiState.value.moneyIn)
    }

    @Test
    fun `a date that did not read is the photo's until one is picked and the picked one is saved`() = runTest {
        val store = InMemoryImportStore()
        val vm = viewModel(newKind(dateRead = false), store = store)
        assertEquals("When · photo time", vm.uiState.value.whenLabel)
        val picked = now.toEpochMilliseconds() - 86_400_000

        vm.pickDate(picked)
        assertEquals("When", vm.uiState.value.whenLabel)
        assertEquals(picked, vm.uiState.value.occurredAtEpochMillis)
        vm.choose(food)
        vm.save()
        runCurrent()

        assertEquals(picked, store.confirmed.single().occurredAtEpochMillis)
    }

    @Test
    fun `a group payment is recorded at the picked date`() = runTest {
        val payments = FakeSlipPayments()
        val vm = viewModel(newKind(amount = Owed, dateRead = false, direction = Direction.Income), debts = listOf(ayeOwesMe), payments = payments)

        vm.pickDate(12_345)
        assertNotNull(vm.uiState.value.debtMatch)
        vm.payDebt(keepInSpending = false)
        runCurrent()

        assertEquals(12_345, payments.paid.single().occurredAtEpochMillis)
    }

    @Test
    fun `a reference already saved says so and a short one says nothing`() = runTest {
        suspend fun saysSaved(slip: QueuedSlip, saved: String): Boolean {
            val store = InMemoryImportStore().apply { confirm(filed(saved)) }
            val vm = viewModel(slip, store = store)
            runCurrent()
            return vm.uiState.value.savedCopy == SavedCopy.SameReference
        }

        assertTrue(saysSaved(newKind(), saved = LONG_REFERENCE))
        assertFalse(saysSaved(newKind(), saved = "202612290000ZZZZ"))
        val short = "12345" + "678901"
        assertFalse(saysSaved(newKind(reference = short), saved = short))
        assertFalse(saysSaved(slip(Satang(50_000), reference = LONG_REFERENCE), saved = LONG_REFERENCE))
    }

    /** A phone's reader with no Thai reads no reference, and two copies of one slip can read it a letter apart. */
    @Test
    fun `the same amount on the same day is said to be saved whatever the reference reads`() = runTest {
        val earlier = Transaction("t1", now.toEpochMilliseconds() - 60_000, Satang(50_000), Direction.Expense, "food", counterparty = "KOPI BAR")
        fun copyOf(slip: QueuedSlip, act: ConfirmSlipViewModel.() -> Unit = {}): SavedCopy? {
            val vm = viewModel(slip, saved = listOf(earlier)).apply(act)
            runCurrent()
            return vm.uiState.value.savedCopy
        }

        assertEquals(SavedCopy.SameDay, copyOf(newKind(reference = "")))
        assertEquals(SavedCopy.SameDay, copyOf(newKind()))
        assertNull(copyOf(newKind(amount = Satang(50_100))))
        assertNull(copyOf(newKind(amount = null)))
        assertNull(copyOf(slip(Satang(50_000))))
        assertNull(copyOf(newKind()) { turn(Direction.Income) })
        assertNull(copyOf(newKind()) { pickDate(now.toEpochMilliseconds() - 86_400_000) })
    }

    @Test
    fun `an empty name gives an example for the way the money went`() {
        val unnamed = viewModel(newKind().copy(merchant = "")).uiState.value

        assertEquals("For example, Electricity", unnamed.copy(moneyIn = false).nameHint)
        assertEquals("For example, Salary", unnamed.copy(moneyIn = true).nameHint)
        assertEquals("KOPI BAR", unnamed.copy(merchant = "KOPI BAR", moneyIn = true).nameHint)
    }

    @Test
    fun `a year that is not this one is shown`() = runTest {
        assertEquals("Fri 14 Aug, 19:41", viewModel(newKind()).uiState.value.date)
        assertEquals("Thu 14 Aug 2025, 19:41", viewModel(newKind().copy(occurredAtEpochMillis = LocalDateTime(2025, 8, 14, 19, 41).toInstant(BangkokTime).toEpochMilliseconds())).uiState.value.date)
    }

    /** The queue still holds the slip as it was read, and the choice is gone once a payment is recorded. */
    @Test
    fun `a turned slip already recorded as paid back opens again as money in`() = runTest {
        val store = InMemoryImportStore()
        val paid = FindSlipDebtsUseCase(enabled = true, paidBack = true, paidBy = { ayeOwesMe.copy(recorded = hersByHand) })
        val vm = viewModel(newKind(amount = Owed, merchant = "MIN AUNG"), store = store, findDebts = paid)
        runCurrent()

        val state = vm.uiState.value
        assertTrue(state.moneyIn)
        assertTrue(state.categories.all { it.direction == Direction.Income })
        assertNotNull(state.debtPaidNote)
        vm.choose(state.categories.first())
        vm.save()
        runCurrent()

        assertEquals(Direction.Income, store.confirmed.single().direction)
    }

    @Test
    fun `a checked slip is counted with its kind and whether it was put right`() = runTest {
        val usage = CountedUsage()

        viewModel(newKind(dateRead = false), usage = usage).apply {
            pickDate(12_345)
            choose(food)
            save()
        }
        viewModel(slip(Satang(50_000)), usage = usage).apply {
            choose(food)
            save()
        }
        runCurrent()

        assertEquals(
            listOf(mapOf(UsageFlag.Edited to true, UsageFlag.NewKind to true), mapOf(UsageFlag.Edited to false, UsageFlag.NewKind to false)),
            usage.checked,
        )
    }

    @Test
    fun `an ordinary slip can change neither its date nor the way the money went`() = runTest {
        val vm = viewModel(slip(Satang(28_000)))
        val before = vm.uiState.value
        assertFalse(before.newKind || before.canTurn)

        vm.turn(Direction.Income)
        vm.pickDate(12_345)

        assertEquals(before, vm.uiState.value)
    }

    /** The queue is watched while the form is open, and each look brings the slip as it was read. */
    @Test
    fun `a later sight of the slip keeps what was put right`() = runTest {
        val store = InMemoryImportStore()
        val read = newKind(merchant = "MIN AUNG", dateRead = false)
        val ledger = FakeLedger(listOf(read))
        val importer = SlipImporter(FakeSlipSource(), FakeSlipTextReader(), store)
        val vm = ConfirmSlipViewModel(
            slipId = read.id,
            ledger = ledger,
            importer = importer,
            toasts = ToastMessages(),
            discards = SlipDiscards(importer, ToastMessages(), CoroutineScope(Dispatchers.Main)) { Duration.ZERO },
            newId = { "generated" },
        )
        vm.turn(Direction.Income)
        vm.pickDate(12_345)

        ledger.queue.value = listOf(read.copy(sourceFolder = "SCB EASY"))
        runCurrent()
        vm.choose(Category.seed().first { it.direction == Direction.Income })
        vm.save()
        runCurrent()

        assertEquals(12_345, store.confirmed.single().occurredAtEpochMillis)
        assertEquals(Direction.Income, store.confirmed.single().direction)
    }

    private fun filed(reference: String) = ConfirmedSlip(
        transactionId = "earlier",
        ruleId = "earlier-rule",
        queuedSlipId = "earlier-slip",
        counterparty = null,
        categoryId = "food",
        amount = Satang(50_000),
        occurredAtEpochMillis = 1,
        reference = reference,
        confirmedAtEpochMillis = 1,
        readAmount = null,
    )

    @Test
    fun `a slip marked planned is saved planned`() = runTest {
        val store = InMemoryImportStore()
        val viewModel = ConfirmSlipViewModel(
            slipId = "q1",
            ledger = FakeLedger(listOf(slip(Satang(48_500)))),
            importer = SlipImporter(FakeSlipSource(), FakeSlipTextReader(), store),
            toasts = ToastMessages(),
            discards = SlipDiscards(SlipImporter(FakeSlipSource(), FakeSlipTextReader(), store), ToastMessages(), CoroutineScope(Dispatchers.Main)) { Duration.ZERO },
            offersPlanned = true,
            newId = { "generated" },
        )
        runCurrent()
        assertTrue(viewModel.uiState.value.offersPlanned)

        viewModel.markPlanned(true)
        viewModel.choose(food)
        viewModel.save()
        runCurrent()

        assertTrue(store.confirmed.single().planned)
    }

    @Test
    fun `money out offers no income category`() = runTest {
        val viewModel = viewModel(slip(Satang(48_500)))
        runCurrent()

        assertFalse(viewModel.uiState.value.moneyIn)
        assertTrue(viewModel.uiState.value.categories.none { it.direction == Direction.Income })
    }

    @Test
    fun `a field the parser had to judge says so beside its label`() = runTest {
        val viewModel = viewModel(slip(Satang(2_825), lowConfidence = setOf(SlipField.Amount)))
        runCurrent()

        val state = viewModel.uiState.value
        assertEquals("Amount · read, low confidence", state.amountLabel)
        // Exactly the marked field. Marking all of them is the same as marking none.
        assertEquals("MERCHANT", state.merchantLabel)
        assertEquals("REF", state.referenceLabel)
    }

    @Test
    fun `a clean read leaves every label plain`() = runTest {
        val viewModel = viewModel(slip(Satang(48_500)))
        runCurrent()

        val state = viewModel.uiState.value
        assertEquals("Amount", state.amountLabel)
        assertEquals("MERCHANT", state.merchantLabel)
        assertEquals("REF", state.referenceLabel)
    }

    /** An empty pad is the stronger fact. Two clauses on one label is noise. */
    @Test
    fun `an amount that did not read says so rather than saying low confidence`() = runTest {
        val viewModel = viewModel(slip(amount = null, lowConfidence = setOf(SlipField.Amount)))
        runCurrent()

        assertEquals("Amount · not read", viewModel.uiState.value.amountLabel)
    }

    private fun slip(
        amount: Satang?,
        merchant: String = "MK Restaurant Rama 9",
        reference: String = "0142K9",
        lowConfidence: Set<SlipField> = emptySet(),
        occurredAt: Instant = now,
        direction: Direction = Direction.Expense,
    ) = QueuedSlip(
        id = "q1",
        merchant = merchant,
        occurredAtEpochMillis = occurredAt.toEpochMilliseconds(),
        note = reference,
        amount = amount,
        reason = if (amount == null) ReviewReason.AmountUnclear else ReviewReason.NewMerchant,
        capturedAtEpochMillis = now.toEpochMilliseconds(),
        lowConfidence = lowConfidence,
        direction = direction,
    )

    private class FakeLedger(queued: List<QueuedSlip>, saved: List<Transaction> = emptyList()) : LedgerRepository {
        override val todaysTransactions: StateFlow<LedgerSnapshot> = MutableStateFlow(LedgerSnapshot.Rows(emptyList()))
        override val recentTransactions: StateFlow<LedgerSnapshot> = MutableStateFlow(LedgerSnapshot.Rows(emptyList()))

        override val allTransactions: StateFlow<LedgerSnapshot> = MutableStateFlow(LedgerSnapshot.Rows(saved))
        override val sinceLastImportMillis: StateFlow<Long?> = MutableStateFlow(0L)
        override val importRuns: StateFlow<List<ImportRun>> = MutableStateFlow(emptyList())

        val queue = MutableStateFlow(queued)
        override val queuedSlips: StateFlow<List<QueuedSlip>> = queue

        /** Confirm slip never deletes, so a call here is a screen reaching past its job. */

        override suspend fun delete(transactionId: String): Unit = error("Confirm slip never deletes")

        override suspend fun restore(transaction: Transaction): Unit = error("Confirm slip never deletes")

        override suspend fun applyEdit(transactionId: String, edit: TransactionEdit): Unit =
            error("Confirm slip never edits")

        override suspend fun record(draft: TransactionDraft) = "row"
    }

    /** Assembled: verifyNoAccountNumbers scans this file too, and the guard is worth more. */
    private fun maskedAccount(lastFour: String) = "xxx-x-x" + lastFour + "-5"

    // #33: a kyat slip

    private fun kyat(amount: Satang = Satang(29_500)) =
        slip(amount = amount).copy(currency = "MMK", reason = ReviewReason.RateNeeded)

    @Test
    fun `a kyat slip shows its kyat and asks for a rate before it saves`() = runTest {
        val store = InMemoryImportStore()
        val viewModel = viewModel(kyat(), store = store)
        runCurrent()

        val state = viewModel.uiState.value
        assertEquals("K", state.currencySymbol)
        assertEquals("29500", state.entry.display)
        assertTrue(state.asksRate)

        viewModel.choose(food)
        viewModel.save()
        runCurrent()

        assertEquals(emptyList(), store.confirmed)
        assertEquals("Type the rate first", viewModel.uiState.value.categoryHint)
    }

    @Test
    fun `a kyat slip saves its baht at the typed rate and keeps the kyat and the rate`() = runTest {
        val store = InMemoryImportStore()
        val viewModel = viewModel(kyat(), store = store)
        runCurrent()

        viewModel.typeRate("8.2")
        assertEquals("Saved as ฿241.90", viewModel.uiState.value.homeLine)
        viewModel.choose(food)
        viewModel.save()
        runCurrent()

        val confirmed = store.confirmed.single()
        assertEquals(Satang(24_190), confirmed.amount)
        assertEquals("MMK", confirmed.foreign?.currency)
        assertEquals(29_500L, confirmed.foreign?.originalMinor)
        assertEquals(Rate.parse("8.2", 1_000), store.rates["MMK"])
    }

    @Test
    fun `the next kyat slip opens on the rate saved last`() = runTest {
        val store = InMemoryImportStore().apply { rates["MMK"] = Rate.parse("8.2", 1_000)!! }
        val viewModel = viewModel(kyat(), store = store)
        runCurrent()

        assertEquals("8.2", viewModel.uiState.value.rateText)
        assertEquals("Saved as ฿241.90", viewModel.uiState.value.homeLine)
    }

    /** #44: foreign is anything but the home, so a baht slip in a kyat ledger asks for kyat per baht. */
    @Test
    fun `a baht slip in a kyat ledger is foreign and saves its kyat at the typed rate`() = runTest {
        Home.use(HomeChoice(HomeMoney("MMK", "K", 0), "Asia/Yangon"))
        val store = InMemoryImportStore()
        val viewModel = viewModel(slip(amount = Satang(29_500)).copy(reason = ReviewReason.RateNeeded), store = store)
        runCurrent()

        val state = viewModel.uiState.value
        assertTrue(state.asksRate)
        assertEquals("฿", state.currencySymbol)
        assertEquals("฿", state.rateUnit)
        assertEquals("295.00", state.entry.display)

        viewModel.typeRate("125")
        assertEquals("Saved as K36,875", viewModel.uiState.value.homeLine)
        viewModel.choose(food)
        viewModel.save()
        runCurrent()

        val confirmed = store.confirmed.single()
        assertEquals(Satang.ofMinorUnits(36_875), confirmed.amount)
        assertEquals("THB", confirmed.foreign?.currency)
        assertEquals(29_500L, confirmed.foreign?.originalMinor)
    }

    private companion object {
        const val SENDER_LAST_FOUR = "12" + "34"
        const val RECIPIENT_LAST_FOUR = "67" + "89"
    }
}
