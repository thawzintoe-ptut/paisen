package com.ptut.expense.add

import androidx.lifecycle.SavedStateHandle
import com.ptut.expense.ViewModelTest
import com.ptut.expense.agent.AgentContext
import com.ptut.expense.agent.AgentEntry
import com.ptut.expense.agent.AgentInbox
import com.ptut.expense.agent.AgentLoop
import com.ptut.expense.agent.AgentReader
import com.ptut.expense.agent.Heard
import com.ptut.expense.agent.NormaliserSource
import com.ptut.expense.agent.ProposedAction
import com.ptut.expense.agent.SpeechInput
import com.ptut.expense.agent.SpeechLanguage
import com.ptut.expense.agent.UnavailableLanguageModel
import com.ptut.expense.agent.VoiceDownload
import com.ptut.expense.agent.VoiceLanguages
import com.ptut.expense.domain.Category
import com.ptut.expense.domain.Direction
import com.ptut.expense.domain.Home
import com.ptut.expense.domain.HomeChoice
import com.ptut.expense.domain.HomeMoney
import com.ptut.expense.domain.HomeTime
import com.ptut.expense.domain.ImportRun
import com.ptut.expense.domain.QueuedSlip
import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.SubCategory
import com.ptut.expense.domain.Transaction
import com.ptut.expense.domain.TransactionDraft
import com.ptut.expense.domain.TransactionEdit
import com.ptut.expense.domain.TransactionSource
import com.ptut.expense.domain.agent.AnswerQuickAddQuestionUseCase
import com.ptut.expense.domain.agent.InterpretQuickAddUseCase
import com.ptut.expense.domain.agent.ReadSpokenSentenceUseCase
import com.ptut.expense.domain.categories.StoredCategories
import com.ptut.expense.domain.dayLabel
import com.ptut.expense.domain.forDirection
import com.ptut.expense.domain.ledger.GetLastRateUseCase
import com.ptut.expense.domain.ledger.LedgerRepository
import com.ptut.expense.domain.ledger.LedgerSnapshot
import com.ptut.expense.domain.ledger.RateBook
import com.ptut.expense.domain.ledger.RecordTransactionUseCase
import com.ptut.expense.domain.ledger.UndoRecordTransactionUseCase
import com.ptut.expense.domain.shared.Currencies
import com.ptut.expense.domain.shared.Rate
import com.ptut.expense.domain.usage.UsageEvent
import com.ptut.expense.domain.usage.UsageFlag
import com.ptut.expense.domain.usage.UsageKey
import com.ptut.expense.domain.usage.UsageLog
import com.ptut.expense.domain.usage.UsageSource
import com.ptut.expense.domain.usage.UsageValue
import com.ptut.expense.ui.AmountEntry
import com.ptut.expense.ui.ToastMessage
import com.ptut.expense.ui.ToastMessages
import com.ptut.expense.ui.ToastTone
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.minus
import kotlinx.datetime.toLocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant

private val Food = Category("food", "Food & drink", "restaurant")
private val Groceries = Category.seed().first { it.id == "groceries" }
private val Transport = Category.seed().first { it.id == "transport" }
private val Supermarket = SubCategory("supermarket", "groceries", "Supermarket")
private val Market = SubCategory("market", "groceries", "Market")
private val Bts = SubCategory("bts", "transport", "BTS")

class AddViewModelTest : ViewModelTest() {

    /**
     * The gap the direction column closes. The split used to be two lists compiled into
     * `Category.kt`, so a category the reader made was in neither and never reached this sheet —
     * it could be named on History and still be impossible to file anything under.
     */
    @Test
    fun `a category the reader made is offered under its own kind`() = runTest {
        val gym = Category("gym", "Gym", "more_horiz")
        val tips = Category("tips", "Tips", "payments", Direction.Income)
        val held = Category.seed() + gym + tips

        val viewModel = AddViewModel(
            ledger = RecordingLedger(),
            toasts = ToastMessages(),
            categories = { held.forDirection(it) },
        )
        runCurrent()

        assertTrue(gym in viewModel.uiState.value.categories)
        assertFalse(tips in viewModel.uiState.value.categories)

        viewModel.setKind(Direction.Income)
        runCurrent()

        assertTrue(tips in viewModel.uiState.value.categories)
        assertFalse(gym in viewModel.uiState.value.categories)
    }

    @Test
    fun `back from Categories the sheet keeps the amount and picks the category made there`() = runTest {
        var held = Category.seed()
        val viewModel = AddViewModel(ledger = RecordingLedger(), toasts = ToastMessages(), categories = { held.forDirection(it) })
        viewModel.type(AmountEntry("120"))
        viewModel.choose(Transport)

        viewModel.leaveForCategories()
        val gym = Category("gym", "Gym", "more_horiz")
        held = held + gym
        viewModel.backFromCategories()

        val state = viewModel.uiState.value
        assertEquals("120", state.entry.typed)
        assertEquals(gym, state.category)
        assertTrue(gym in state.categories)
    }

    @Test
    fun `back from Categories a chosen category that was deleted is dropped`() = runTest {
        var held = Category.seed()
        val viewModel = AddViewModel(
            ledger = RecordingLedger(),
            toasts = ToastMessages(),
            categories = { held.forDirection(it) },
            subCategories = { listOf(Bts) },
        )
        viewModel.choose(Transport)
        viewModel.chooseSubCategory(Bts)

        viewModel.leaveForCategories()
        held = held.filterNot { it.id == Transport.id }
        viewModel.backFromCategories()

        val state = viewModel.uiState.value
        assertNull(state.category)
        assertNull(state.subCategory)
        assertFalse(Transport in state.categories)
    }

    @Test
    fun `back from Categories with nothing made keeps the chosen category and sub-category`() = runTest {
        val viewModel = AddViewModel(ledger = RecordingLedger(), toasts = ToastMessages(), subCategories = { listOf(Bts) })
        viewModel.choose(Transport)
        viewModel.chooseSubCategory(Bts)

        viewModel.leaveForCategories()
        viewModel.backFromCategories()

        assertEquals(Transport, viewModel.uiState.value.category)
        assertEquals(Bts, viewModel.uiState.value.subCategory)
    }

    /** Hick's law: three chips, the ones most filed, and the chosen one leads once there is one. */
    @Test
    fun `the chips lead with what is filed most and then with what was chosen`() = runTest {
        val viewModel = AddViewModel(
            ledger = RecordingLedger(),
            toasts = ToastMessages(),
            categoryUsage = flowOf(mapOf("transport" to 5, "bills" to 3, "food" to 1)),
        )
        runCurrent()

        assertEquals(listOf("transport", "bills", "food", "groceries"), viewModel.uiState.value.chips.shown.map { it.id })
        assertEquals(3, viewModel.uiState.value.chips.moreCount)

        viewModel.choose(Category.seed().first { it.id == "shopping" })

        assertEquals(listOf("shopping", "transport", "bills", "food"), viewModel.uiState.value.chips.shown.map { it.id })
    }

    @Test
    fun `an empty sheet opens on the most used category without counting as a change`() = runTest {
        val viewModel = AddViewModel(
            ledger = RecordingLedger(),
            toasts = ToastMessages(),
            categoryUsage = flowOf(mapOf("transport" to 5, "food" to 1)),
        )
        runCurrent()

        assertEquals("transport", viewModel.uiState.value.category?.id)
        assertFalse(viewModel.uiState.value.changed)

        viewModel.choose(Category.seed().first { it.id == "food" })

        assertEquals("food", viewModel.uiState.value.category?.id)
        assertTrue(viewModel.uiState.value.changed)
    }

    @Test
    fun `a recent spend fills the sheet and saves as it was`() = runTest {
        val ledger = RecordingLedger()
        val viewModel = AddViewModel(
            ledger = ledger,
            toasts = ToastMessages(),
            recentAdds = flowOf(listOf(RecentAdd(Satang(6_000), "food", null, "Kopi Bar"))),
        )
        runCurrent()

        val recent = viewModel.uiState.value.recents.single()
        assertEquals("Kopi Bar ฿60", recent.label)

        viewModel.useRecent(recent.add)
        viewModel.save()
        runCurrent()

        val draft = ledger.recorded.single()
        assertEquals(Satang(6_000), draft.amount)
        assertEquals("food", draft.categoryId)
        assertEquals("Kopi Bar", draft.memo)
    }

    @Test
    fun `recent spends skip slips and repeats and keep the newest first`() {
        fun row(id: String, at: Long, baht: Long, source: TransactionSource = TransactionSource.Manual) =
            Transaction(id = id, occurredAtEpochMillis = at, amount = Satang(baht * 100), direction = Direction.Expense, categoryId = "food", counterparty = null, source = source)

        val adds = listOf(row("a", 1, 60), row("b", 3, 60), row("c", 2, 45), row("d", 4, 90, TransactionSource.Scan)).recentAdds()

        assertEquals(listOf(Satang(6_000), Satang(4_500)), adds.map { it.amount })
        assertEquals(1, listOf(row("e", 5, 85, TransactionSource.Gemini)).recentAdds().size)
    }

    @Test
    fun `a picked category is named on Save until the reader chooses one`() = runTest {
        val viewModel = AddViewModel(ledger = RecordingLedger(), toasts = ToastMessages(), categoryUsage = flowOf(mapOf("food" to 3)))
        runCurrent()
        viewModel.type(AmountEntry("60"))

        assertTrue(viewModel.uiState.value.saveLabel.endsWith(" · " + viewModel.uiState.value.category?.name))

        viewModel.choose(Category.seed().first { it.id == "transport" })

        assertEquals("Save ฿60", viewModel.uiState.value.saveLabel)
    }

    @Test
    fun `splitting stays offered with a note and goes for income`() = runTest {
        val viewModel = AddViewModel(ledger = RecordingLedger(), toasts = ToastMessages(), recentGroup = flowOf(RecentGroup("krabi", "Krabi trip", "THB", Long.MAX_VALUE)))
        runCurrent()
        viewModel.type(AmountEntry("60"))

        viewModel.setMemo("Dinner")

        assertTrue(viewModel.uiState.value.offersSplit)
        assertEquals("Dinner", viewModel.bill().description)

        viewModel.setKind(Direction.Income)

        assertFalse(viewModel.uiState.value.offersSplit)
    }

    @Test
    fun `a picked category taken off stays off when the counts change`() = runTest {
        val usage = MutableStateFlow(mapOf("food" to 3))
        val viewModel = AddViewModel(ledger = RecordingLedger(), toasts = ToastMessages(), categoryUsage = usage)
        runCurrent()

        val picked = viewModel.uiState.value.category!!
        viewModel.choose(picked)
        assertEquals(picked, viewModel.uiState.value.category)
        viewModel.choose(picked)
        usage.value = mapOf("food" to 4)
        runCurrent()

        assertNull(viewModel.uiState.value.category)
    }

    @Test
    fun `a group last used over a week ago is not offered`() = runTest {
        val viewModel = AddViewModel(ledger = RecordingLedger(), toasts = ToastMessages(), recentGroup = flowOf(RecentGroup("krabi", "Krabi trip", "THB", 0L)))
        runCurrent()

        assertNull(viewModel.uiState.value.recentGroup)
    }

    @Test
    fun `with nothing filed yet the sheet opens on the starter category as a suggestion`() = runTest {
        val viewModel = AddViewModel(ledger = RecordingLedger(), toasts = ToastMessages())
        runCurrent()

        assertEquals("food", viewModel.uiState.value.category?.id)
        assertTrue(viewModel.uiState.value.categorySuggested)
    }

    /**
     * Income and spending share no category, so a choice made under one kind cannot survive the
     * switch — keeping it would file a salary under Groceries with nobody having chosen that.
     */
    @Test
    fun `switching to income swaps the chips and drops the category already chosen`() = runTest {
        val viewModel = AddViewModel(ledger = RecordingLedger(), toasts = ToastMessages())
        viewModel.choose(Category.spending.first())
        runCurrent()

        viewModel.setKind(Direction.Income)
        runCurrent()

        val state = viewModel.uiState.value
        assertEquals(listOf("Income"), state.categories.map { it.name })
        assertNull(state.category)
    }

    @Test
    fun aSaveWritesTheTypedAmountAgainstTheChosenCategory() = runTest {
        val ledger = RecordingLedger()
        val viewModel = AddViewModel(ledger = ledger, toasts = ToastMessages())

        viewModel.type(entryOf("485"))
        viewModel.choose(Food)
        viewModel.save()
        runCurrent()

        assertEquals(
            TransactionDraft(
                amount = Satang(48_500),
                direction = Direction.Expense,
                categoryId = "food",
            ),
            ledger.recorded.single(),
        )
    }

    /** FR-14 and plan §G item 6: no category, no row — and nothing claiming one was written. */
    @Test
    fun aSaveWithNoCategoryWritesNothingAndSaysNothing() = runTest {
        val ledger = RecordingLedger()
        val toasts = ToastMessages()
        val said = collect(toasts)
        val viewModel = AddViewModel(ledger = ledger, toasts = toasts)

        viewModel.type(entryOf("485"))
        // The starter is taken off the way a reader does it: one tap keeps it, a second clears it.
        repeat(2) { viewModel.choose(Food) }
        viewModel.save()
        runCurrent()

        assertTrue(ledger.recorded.isEmpty(), "a row was written without a category")
        assertTrue(said.isEmpty(), "the app claimed a save it never made")
        assertFalse(viewModel.uiState.value.saved, "the sheet would have closed on nothing")
    }

    @Test
    fun `no sub-category is offered before a category is picked`() = runTest {
        val viewModel = withSubCategories()

        assertEquals(emptyList(), viewModel.uiState.value.subCategories)
    }

    @Test
    fun `picking a category offers its own sub-categories`() = runTest {
        val viewModel = withSubCategories()

        viewModel.choose(Groceries)

        assertEquals(listOf(Supermarket, Market), viewModel.uiState.value.subCategories)
    }

    @Test
    fun `a category with no sub-categories offers none`() = runTest {
        val viewModel = withSubCategories()

        viewModel.choose(Food)

        assertEquals(emptyList(), viewModel.uiState.value.subCategories)
    }

    @Test
    fun `picking another category clears the sub-category`() = runTest {
        val viewModel = withSubCategories()
        viewModel.choose(Groceries)
        viewModel.chooseSubCategory(Supermarket)

        viewModel.choose(Transport)

        val state = viewModel.uiState.value
        assertNull(state.subCategory)
        assertEquals(listOf(Bts), state.subCategories)
    }

    @Test
    fun `switching to income clears the sub-category`() = runTest {
        val viewModel = withSubCategories()
        viewModel.choose(Groceries)
        viewModel.chooseSubCategory(Supermarket)

        viewModel.setKind(Direction.Income)

        val state = viewModel.uiState.value
        assertNull(state.subCategory)
        assertEquals(emptyList(), state.subCategories)
    }

    @Test
    fun `tapping the chosen sub-category again clears it`() = runTest {
        val viewModel = withSubCategories()
        viewModel.choose(Groceries)

        viewModel.chooseSubCategory(Supermarket)
        viewModel.chooseSubCategory(Supermarket)

        assertNull(viewModel.uiState.value.subCategory)
    }

    @Test
    fun `money out filed under savings is saved as saving`() = runTest {
        val ledger = RecordingLedger()
        val viewModel = withSubCategories(ledger)

        viewModel.type(entryOf("500"))
        viewModel.choose(Category.seed().first { it.id == "savings" })
        viewModel.save()
        runCurrent()

        assertEquals(Direction.Saving, ledger.recorded.single().direction)
    }

    @Test
    fun `a save files the row under the chosen sub-category`() = runTest {
        val ledger = RecordingLedger()
        val viewModel = withSubCategories(ledger)

        viewModel.type(entryOf("485"))
        viewModel.choose(Groceries)
        viewModel.chooseSubCategory(Supermarket)
        viewModel.save()
        runCurrent()

        assertEquals("supermarket", ledger.recorded.single().subCategoryId)
    }

    @Test
    fun `a renamed category stays selected and saves under its new name`() = runTest {
        var held = Category.seed()
        val ledger = RecordingLedger()
        val toasts = ToastMessages()
        val viewModel = AddViewModel(ledger = ledger, toasts = toasts, categories = { held.forDirection(it) })
        runCurrent()

        viewModel.type(entryOf("485"))
        viewModel.choose(Groceries)
        held = held.map { if (it.id == "groceries") it.copy(name = "Market run") else it }
        viewModel.save()
        runCurrent()

        assertEquals("groceries", ledger.recorded.single().categoryId)
        assertEquals("Market run", viewModel.uiState.value.category?.name)
    }

    @Test
    fun `a deleted category clears the selection and nothing is saved`() = runTest {
        var held = Category.seed()
        val ledger = RecordingLedger()
        val viewModel = AddViewModel(ledger = ledger, toasts = ToastMessages(), categories = { held.forDirection(it) })
        runCurrent()

        viewModel.type(entryOf("485"))
        viewModel.choose(Groceries)
        held = held.filterNot { it.id == "groceries" }
        viewModel.save()
        runCurrent()

        assertNull(viewModel.uiState.value.category)
        assertTrue(viewModel.uiState.value.triedSave)
        assertTrue(ledger.recorded.isEmpty())
    }

    // Another currency

    private fun inCurrencies(
        ledger: RecordingLedger = RecordingLedger(),
        rates: MutableMap<String, Rate> = mutableMapOf(),
    ) = AddViewModel(
        ledger = ledger,
        toasts = ToastMessages(),
        offersCurrencies = true,
        rates = MapRates(rates),
    )

    @Test
    fun aDollarAmountSavesItsBahtAndKeepsTheDollarsAndTheRate() = runTest {
        val ledger = RecordingLedger()
        val rates = mutableMapOf<String, Rate>()
        val viewModel = inCurrencies(ledger, rates = rates)

        viewModel.chooseCurrency(Currencies.of("USD"))
        viewModel.type(entryOf("12.50"))
        viewModel.typeRate("33.4")
        viewModel.choose(Food)
        assertEquals("Saved as ฿417.50", viewModel.uiState.value.homeLine)
        viewModel.save()
        runCurrent()

        val draft = ledger.recorded.single()
        assertEquals(Satang(41_750), draft.amount)
        assertEquals("USD", draft.foreign?.currency)
        assertEquals(1_250L, draft.foreign?.originalMinor)
        assertEquals(Rate.parse("33.4"), rates["USD"])
    }

    @Test
    fun anotherCurrencyWithNoRateSavesNothingAndAsksForOne() = runTest {
        val ledger = RecordingLedger()
        val viewModel = inCurrencies(ledger)

        viewModel.chooseCurrency(Currencies.of("MMK"))
        viewModel.type(entryOf("29500"))
        viewModel.choose(Food)
        viewModel.save()
        runCurrent()

        assertTrue(ledger.recorded.isEmpty())
        assertEquals("Type the rate first", viewModel.uiState.value.missing)
    }

    @Test
    fun aFreshSheetOpensOnTheHomeCurrencyEvenAfterAForeignEntry() = runTest {
        Home.use(HomeChoice(HomeMoney("MMK", "K", 0), "Asia/Yangon"))
        val viewModel = inCurrencies(rates = mutableMapOf("USD" to Rate.parse("33.4")!!))
        viewModel.chooseCurrency(Currencies.of("USD"))
        runCurrent()

        viewModel.reset()
        runCurrent()

        assertEquals("MMK", viewModel.uiState.value.currency.code)
        assertEquals("", viewModel.uiState.value.rateText)
    }

    @Test
    fun aCurrencyWithNoSavedRateOpensTheRateSheetAndTheLineAsksForOne() = runTest {
        val viewModel = inCurrencies()

        viewModel.chooseCurrency(Currencies.of("USD"))
        runCurrent()

        assertTrue(viewModel.uiState.value.editingRate)
        assertEquals("Set the rate for USD", viewModel.uiState.value.rateLine)
    }

    @Test
    fun aCurrencyWithASavedRateStaysOnTheSheetAndTheLineSaysWhatItComesTo() = runTest {
        val viewModel = inCurrencies(rates = mutableMapOf("USD" to Rate.parse("33.4")!!))

        viewModel.chooseCurrency(Currencies.of("USD"))
        runCurrent()
        viewModel.type(entryOf("12.50"))

        assertFalse(viewModel.uiState.value.editingRate)
        assertEquals("฿417.50 · ฿33.4 per $", viewModel.uiState.value.rateLine)
    }

    @Test
    fun cancelInTheRateSheetPutsTheOldRateBack() = runTest {
        val viewModel = inCurrencies(rates = mutableMapOf("USD" to Rate.parse("33.4")!!))
        viewModel.chooseCurrency(Currencies.of("USD"))
        runCurrent()

        viewModel.openRate()
        viewModel.typeRate("40")
        viewModel.closeRate(keep = false)

        assertEquals("33.4", viewModel.uiState.value.rateText)
        assertFalse(viewModel.uiState.value.editingRate)
    }

    @Test
    fun saveWithNoRateOpensTheRateSheetOnceAmountAndCategoryAreThere() = runTest {
        val ledger = RecordingLedger()
        val viewModel = inCurrencies(ledger)
        viewModel.chooseCurrency(Currencies.of("USD"))
        runCurrent()
        viewModel.closeRate(keep = false)

        viewModel.type(entryOf("12.50"))
        viewModel.choose(Food)
        viewModel.save()
        runCurrent()

        assertTrue(ledger.recorded.isEmpty())
        assertTrue(viewModel.uiState.value.editingRate)
    }

    @Test
    fun anotherCurrencyTakesTheTypedAmountInItsOwnDecimalsAndHomeTakesItBack() = runTest {
        val viewModel = inCurrencies(rates = mutableMapOf("MMK" to Rate.parse("8.2", 1_000)!!))
        viewModel.type(entryOf("12.50"))

        viewModel.chooseCurrency(Currencies.of("MMK"))
        runCurrent()

        assertEquals(AmountEntry("12", digits = 0), viewModel.uiState.value.entry)
        assertNotNull(viewModel.uiState.value.foreign)

        viewModel.chooseCurrency(Currencies.Thb)

        assertEquals(AmountEntry("12", digits = 2), viewModel.uiState.value.entry)
        assertNull(viewModel.uiState.value.foreign)
        assertNull(viewModel.uiState.value.homeLine)
        assertNull(viewModel.uiState.value.rateLine)
    }

    @Test
    fun aBuildWithoutCurrenciesStaysInBaht() = runTest {
        val viewModel = AddViewModel(ledger = RecordingLedger(), toasts = ToastMessages())

        viewModel.reset()
        viewModel.chooseCurrency(Currencies.of("USD"))

        assertEquals(Currencies.Thb, viewModel.uiState.value.currency)
    }

    private fun withSubCategories(ledger: RecordingLedger = RecordingLedger()) = AddViewModel(
        ledger = ledger,
        toasts = ToastMessages(),
        subCategories = { listOf(Supermarket, Market, Bts) },
    )

    @Test
    fun aSaveWithNoAmountWritesNothing() = runTest {
        val ledger = RecordingLedger()
        val viewModel = AddViewModel(ledger = ledger, toasts = ToastMessages())

        viewModel.choose(Food)
        viewModel.save()
        runCurrent()

        assertTrue(ledger.recorded.isEmpty())
    }

    /** `Satang.format()` pads the satang; the design's line is `Saved ฿485 · Food & drink`. */
    @Test
    fun theToastNamesWholeBahtAndTheCategory() = runTest {
        val toasts = ToastMessages()
        val said = collect(toasts)
        val viewModel = AddViewModel(ledger = RecordingLedger(), toasts = toasts)

        viewModel.type(entryOf("485"))
        viewModel.choose(Food)
        viewModel.save()
        runCurrent()

        assertEquals("Saved ฿485 · Food & drink", said.single().text)
    }

    @Test
    fun `Undo on the saved toast takes that row out`() = runTest {
        val toasts = ToastMessages()
        val said = collect(toasts)
        val ledger = RecordingLedger()
        val viewModel = AddViewModel(ledger = ledger, toasts = toasts)

        viewModel.type(entryOf("485"))
        viewModel.choose(Food)
        viewModel.save()
        runCurrent()
        assertEquals("Undo", said.single().action?.label)
        said.single().action?.onAction?.invoke()

        assertEquals(listOf("row1"), ledger.deleted)
    }

    @Test
    fun `a sheet Gemini filled is counted as its own`() = runTest {
        val usage = CountedUsage()
        val viewModel = AddViewModel(ledger = RecordingLedger(), toasts = ToastMessages(), usageLog = usage)

        viewModel.prefill(coffeeFromGemini)
        viewModel.save()
        runCurrent()

        assertEquals(listOf<Map<UsageKey, UsageValue>>(mapOf(UsageKey.Source to UsageSource.GeminiSheet)), usage.adds)
    }

    @Test
    fun `a sheet Gemini filled saves a row from Gemini and the next one by hand`() = runTest {
        val ledger = RecordingLedger()
        val viewModel = AddViewModel(ledger = ledger, toasts = ToastMessages())

        viewModel.prefill(coffeeFromGemini)
        viewModel.save()
        runCurrent()
        viewModel.reset()
        viewModel.type(entryOf("485"))
        viewModel.choose(Food)
        viewModel.save()
        runCurrent()

        assertEquals(listOf(TransactionSource.Gemini, TransactionSource.Manual), ledger.recorded.map { it.source })
    }

    @Test
    fun `a sheet Gemini filled is still from Gemini after Android kills the process`() = runTest {
        val kept = SavedStateHandle()
        AddViewModel(ledger = RecordingLedger(), toasts = ToastMessages(), savedState = kept).prefill(coffeeFromGemini)
        runCurrent()
        val ledger = RecordingLedger()

        val restored = AddViewModel(ledger = ledger, toasts = ToastMessages(), savedState = kept)
        runCurrent()
        restored.save()
        runCurrent()

        assertEquals(TransactionSource.Gemini, ledger.recorded.single().source)
    }

    @Test
    fun `a sheet filled by hand after one from Gemini names no source`() = runTest {
        val usage = CountedUsage()
        val viewModel = AddViewModel(ledger = RecordingLedger(), toasts = ToastMessages(), usageLog = usage)

        viewModel.prefill(coffeeFromGemini)
        viewModel.reset()
        viewModel.type(entryOf("485"))
        viewModel.choose(Food)
        viewModel.save()
        runCurrent()

        assertEquals(listOf(emptyMap()), usage.adds)
    }

    @Test
    fun `an Undo that cannot delete says so rather than ending the app`() = runTest {
        val toasts = ToastMessages()
        val said = collect(toasts)
        val viewModel = AddViewModel(ledger = RecordingLedger(refusesDeletes = true), toasts = toasts)

        viewModel.type(entryOf("485"))
        viewModel.choose(Food)
        viewModel.save()
        runCurrent()
        said.single().action?.onAction?.invoke()
        runCurrent()

        assertEquals(ToastTone.Error, said.last().tone)
    }

    @Test
    fun `the first row in an empty ledger is said as a milestone that offers another`() = runTest {
        val toasts = ToastMessages()
        val said = collect(toasts)
        val viewModel = AddViewModel(ledger = RecordingLedger(), toasts = toasts, nothingFiledYet = { true })
        val asked = mutableListOf<Unit>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.addAnotherAsked.collect { asked += it } }

        viewModel.type(entryOf("485"))
        viewModel.choose(Food)
        viewModel.save()
        runCurrent()

        val toast = said.single()
        assertEquals("Your first entry is in: ฿485 · Food & drink", toast.text)
        assertEquals(ToastTone.Milestone, toast.tone)
        assertEquals("Add another", toast.action?.label)
        toast.action?.onAction?.invoke()
        runCurrent()
        assertEquals(1, asked.size)
    }

    @Test
    fun incomeIsWrittenAsIncomeRatherThanAsANegativeExpense() = runTest {
        val ledger = RecordingLedger()
        val viewModel = AddViewModel(ledger = ledger, toasts = ToastMessages())

        viewModel.setKind(Direction.Income)
        viewModel.type(entryOf("4500"))
        viewModel.choose(Food)
        viewModel.save()
        runCurrent()

        assertEquals(Direction.Income, ledger.recorded.single().direction)
    }

    /** Two taps on one row would otherwise be two rows: the write is not instant. */
    @Test
    fun aSecondTapWhileTheFirstSaveIsStillWritingAddsNothing() = runTest {
        val ledger = RecordingLedger()
        val viewModel = AddViewModel(ledger = ledger, toasts = ToastMessages())

        viewModel.type(entryOf("485"))
        viewModel.choose(Food)
        viewModel.save()
        viewModel.save()
        runCurrent()

        assertEquals(1, ledger.recorded.size)
    }

    @Test
    fun tappingTheChosenCategoryAgainClearsItSoAMisTapIsUndoneWhereItWasMade() = runTest {
        val viewModel = AddViewModel(ledger = RecordingLedger(), toasts = ToastMessages())

        viewModel.type(entryOf("485"))
        viewModel.choose(Food)
        viewModel.choose(Food)

        assertEquals(null, viewModel.uiState.value.category)
        assertEquals("Pick a category to save this", viewModel.uiState.value.missing)
    }

    /** The design reopens the sheet cleared, and this holder outlives the sheet. */
    @Test
    fun resetClearsTheAmountTheCategoryAndTheKind() = runTest {
        val viewModel = AddViewModel(ledger = RecordingLedger(), toasts = ToastMessages())

        viewModel.setKind(Direction.Income)
        viewModel.type(entryOf("485"))
        viewModel.choose(Food)
        viewModel.reset()

        val opened = AddViewModel(ledger = RecordingLedger(), toasts = ToastMessages()).uiState.value
        assertEquals(opened, viewModel.uiState.value)
    }

    @Test
    fun theSheetSaysWhatStillStopsASaveAmountFirst() = runTest {
        val viewModel = AddViewModel(ledger = RecordingLedger(), toasts = ToastMessages())

        assertEquals("Type an amount to save this", viewModel.uiState.value.missing)

        viewModel.type(entryOf("485"))
        // The starter is taken off the way a reader does it: one tap keeps it, a second clears it.
        repeat(2) { viewModel.choose(Food) }
        assertEquals("Pick a category to save this", viewModel.uiState.value.missing)

        viewModel.choose(Food)
        assertNull(viewModel.uiState.value.missing)
    }

    /** SAVE stays lit, so a tap too early has to answer with what is missing and write nothing. */
    @Test
    fun aSaveTappedTooEarlyWritesNothingAndMarksWhatIsMissing() = runTest {
        val ledger = RecordingLedger()
        val viewModel = AddViewModel(ledger = ledger, toasts = ToastMessages())

        viewModel.type(entryOf("485"))
        // The starter is taken off the way a reader does it: one tap keeps it, a second clears it.
        repeat(2) { viewModel.choose(Food) }
        viewModel.save()
        runCurrent()

        assertTrue(ledger.recorded.isEmpty())
        assertTrue(viewModel.uiState.value.triedSave)
        assertEquals("Pick a category to save this", viewModel.uiState.value.missing)
    }

    @Test
    fun `the save key names the amount once the row can be written`() = runTest {
        val viewModel = AddViewModel(ledger = RecordingLedger(), toasts = ToastMessages())

        viewModel.type(entryOf("60"))
        assertEquals("Save ฿60 · Food & drink", viewModel.uiState.value.saveLabel)

        viewModel.choose(Food)
        assertEquals("Save ฿60", viewModel.uiState.value.saveLabel)
    }

    private fun entryOf(typed: String): AmountEntry =
        typed.fold(AmountEntry()) { entry, key -> if (key == '.') entry.decimal() else entry.digit(key) }

    @Test
    fun `a phone with no recogniser shows no voice`() = runTest {
        val viewModel = quickAdd(FakeSpeech(VoiceLanguages(heard = emptySet(), hasRecogniser = false)))

        viewModel.openVoice()
        runCurrent()

        assertNull(viewModel.uiState.value.voice)
    }

    /** Some phones' recognisers cannot list their packs. Hiding the mic there left no reason on screen. */
    @Test
    fun `a recogniser with no pack it can hear or fetch says so instead of hiding`() = runTest {
        val viewModel = quickAdd(FakeSpeech(VoiceLanguages(heard = emptySet())))

        viewModel.openVoice()
        runCurrent()

        val voice = assertNotNull(viewModel.uiState.value.voice)
        assertFalse(voice.canListen)
        assertFalse(voice.canDownload)
        assertTrue(assertNotNull(voice.noteFor(voice.language)).contains("English"))
    }

    /** Google offers no offline Burmese, so Burmese is heard online or not at all. */
    @Test
    fun `a language the phone hears only online gets the mic and says the voice goes to Google`() = runTest {
        val viewModel = quickAdd(FakeSpeech(VoiceLanguages(heard = emptySet(), online = setOf(SpeechLanguage.Burmese)), preferred = SpeechLanguage.Burmese))

        viewModel.openVoice()
        runCurrent()

        val voice = assertNotNull(viewModel.uiState.value.voice)
        assertTrue(voice.canListen)
        assertTrue(voice.usesOnline)
        assertTrue(assertNotNull(voice.noteFor(voice.language)).contains("Google"))
    }

    @Test
    fun `an offline pack is used before online for the same language`() = runTest {
        val viewModel = quickAdd(
            FakeSpeech(VoiceLanguages(heard = setOf(SpeechLanguage.English), online = setOf(SpeechLanguage.English))),
        )

        viewModel.openVoice()
        runCurrent()

        val voice = assertNotNull(viewModel.uiState.value.voice)
        assertTrue(voice.canListen)
        assertFalse(voice.usesOnline)
        assertNull(voice.noteFor(voice.language))
    }

    @Test
    fun `listening in a language heard only online asks for online recognition`() = runTest {
        val speech = FakeSpeech(
            VoiceLanguages(heard = emptySet(), online = setOf(SpeechLanguage.Burmese)),
            preferred = SpeechLanguage.Burmese,
            agreed = mutableSetOf(SpeechLanguage.Burmese),
        )
        val viewModel = quickAdd(speech)
        viewModel.openVoice()
        runCurrent()

        viewModel.listen()
        runCurrent()

        assertEquals(listOf(SpeechLanguage.Burmese to true), speech.listens)
    }

    /** The emulator's case: a recogniser with no pack yet. Hiding the mic left no way to get one. */
    @Test
    fun `a language the phone can download is offered instead of hiding the mic`() = runTest {
        val viewModel = quickAdd(FakeSpeech(VoiceLanguages(heard = emptySet(), downloadable = setOf(SpeechLanguage.English))))

        viewModel.openVoice()
        runCurrent()

        val voice = assertNotNull(viewModel.uiState.value.voice)
        assertFalse(voice.canListen)
        assertTrue(voice.canDownload)
        assertTrue(assertNotNull(voice.noteFor(voice.language)).contains("English"))
    }

    @Test
    fun `a finished download turns the mic on`() = runTest {
        val speech = FakeSpeech(
            VoiceLanguages(heard = emptySet(), downloadable = setOf(SpeechLanguage.English)),
            download = VoiceDownload.Ready,
        )
        val viewModel = quickAdd(speech)
        viewModel.openVoice()
        runCurrent()

        viewModel.downloadVoice()
        runCurrent()

        assertTrue(assertNotNull(viewModel.uiState.value.voice).canListen)
        assertEquals(listOf(SpeechLanguage.English), speech.downloads)
    }

    @Test
    fun `a download the phone only scheduled shows as downloading`() = runTest {
        val viewModel = quickAdd(
            FakeSpeech(
                VoiceLanguages(heard = emptySet(), downloadable = setOf(SpeechLanguage.English)),
                download = VoiceDownload.Started,
            ),
        )
        viewModel.openVoice()
        runCurrent()

        viewModel.downloadVoice()
        runCurrent()

        val voice = assertNotNull(viewModel.uiState.value.voice)
        assertTrue(voice.isDownloading)
        assertFalse(voice.canDownload)
        assertFalse(voice.canListen)
    }

    @Test
    fun `a failed download says so and keeps the offer`() = runTest {
        val viewModel = quickAdd(
            FakeSpeech(
                VoiceLanguages(heard = emptySet(), downloadable = setOf(SpeechLanguage.English)),
                download = VoiceDownload.Failed,
            ),
        )
        viewModel.openVoice()
        runCurrent()

        viewModel.downloadVoice()
        runCurrent()

        val state = viewModel.uiState.value
        assertTrue(assertNotNull(state.voice).canDownload)
        val note = assertNotNull(state.askNote)
        assertTrue(note.problem)
        // Named, because the switch may show another language by the time the phone answers.
        assertTrue(note.text.contains("English"))
    }

    @Test
    fun `the first listen in a language heard online asks before the mic opens`() = runTest {
        val speech = onlineBurmese()
        val viewModel = quickAdd(speech)
        viewModel.openVoice()
        runCurrent()

        viewModel.listen()
        runCurrent()

        assertEquals(SpeechLanguage.Burmese, viewModel.uiState.value.askingOnline)
        assertTrue(speech.listens.isEmpty())
    }

    @Test
    fun `a yes to the online ask opens the mic and is not asked again`() = runTest {
        val speech = onlineBurmese()
        val viewModel = quickAdd(speech)
        viewModel.openVoice()
        runCurrent()
        viewModel.listen()

        viewModel.agreeOnline()
        runCurrent()
        viewModel.listen()
        runCurrent()

        assertNull(viewModel.uiState.value.askingOnline)
        assertEquals(setOf(SpeechLanguage.Burmese), speech.agreed)
        assertEquals(listOf(SpeechLanguage.Burmese to true, SpeechLanguage.Burmese to true), speech.listens)
    }

    @Test
    fun `type instead opens no mic and the next tap asks again`() = runTest {
        val speech = onlineBurmese()
        val viewModel = quickAdd(speech)
        viewModel.openVoice()
        runCurrent()
        viewModel.listen()

        viewModel.dismissOnlineAsk()
        runCurrent()

        assertNull(viewModel.uiState.value.askingOnline)
        assertTrue(speech.listens.isEmpty())
        viewModel.listen()
        assertEquals(SpeechLanguage.Burmese, viewModel.uiState.value.askingOnline)
    }

    @Test
    fun `a language heard on the phone never asks`() = runTest {
        val speech = FakeSpeech(VoiceLanguages(heard = setOf(SpeechLanguage.English), online = setOf(SpeechLanguage.English)))
        val viewModel = quickAdd(speech)
        viewModel.openVoice()
        runCurrent()

        viewModel.listen()
        runCurrent()

        assertNull(viewModel.uiState.value.askingOnline)
        assertEquals(listOf(SpeechLanguage.English to false), speech.listens)
    }

    @Test
    fun `each language in the voice sheet says how this phone hears it`() = runTest {
        val viewModel = quickAdd(
            FakeSpeech(
                VoiceLanguages(
                    heard = setOf(SpeechLanguage.English),
                    downloadable = setOf(SpeechLanguage.Thai),
                    online = setOf(SpeechLanguage.Burmese),
                ),
            ),
        )
        viewModel.openVoice()
        runCurrent()

        val voice = assertNotNull(viewModel.uiState.value.voice)
        assertNull(voice.noteFor(SpeechLanguage.English))
        assertTrue(assertNotNull(voice.noteFor(SpeechLanguage.Thai)).contains("Download"))
        assertTrue(assertNotNull(voice.noteFor(SpeechLanguage.Burmese)).contains("Google"))
    }

    @Test
    fun `a reader that throws unlocks Quick add and keeps the sentence`() = runTest {
        val viewModel = AddViewModel(
            ledger = RecordingLedger(),
            toasts = ToastMessages(),
            agent = AgentLoop(normaliser = NormaliserSource { null }, model = UnavailableLanguageModel(), context = { error("disk") }),
        )

        viewModel.quickAdd("coffee 50")
        runCurrent()

        val state = viewModel.uiState.value
        assertFalse(state.reading)
        assertEquals("coffee 50", state.askText)
        assertEquals(AskNote("Could not read that. Fill it in below.", problem = true), state.askNote)
    }

    @Test
    fun `a question whose answer throws says it could not read it`() = runTest {
        val unreadable = object : LedgerRepository by RecordingLedger() {
            override val recentTransactions: StateFlow<LedgerSnapshot> get() = error("disk")
        }
        val viewModel = AddViewModel(
            ledger = RecordingLedger(),
            toasts = ToastMessages(),
            agent = AgentLoop(normaliser = NormaliserSource { null }, model = UnavailableLanguageModel(), context = { known() }),
            reader = AgentReader(unreadable),
        )

        viewModel.quickAdd("how much today")
        runCurrent()

        assertFalse(viewModel.uiState.value.reading)
        assertEquals(true, viewModel.uiState.value.askNote?.problem)
    }

    @Test
    fun `a rate that fails to save still saves the row and unlocks the sheet`() = runTest {
        val ledger = RecordingLedger()
        val viewModel = AddViewModel(
            ledger = ledger,
            toasts = ToastMessages(),
            offersCurrencies = true,
            rates = object : RateBook {
                override suspend fun lastRate(currency: String): Rate? = null

                override suspend fun saveRate(currency: String, rate: Rate) = error("disk")
            },
        )
        viewModel.chooseCurrency(Currencies.of("USD"))
        runCurrent()
        viewModel.type(entryOf("12.50"))
        viewModel.typeRate("33.4")
        viewModel.choose(Food)

        viewModel.save()
        runCurrent()

        assertEquals(1, ledger.recorded.size)
        assertTrue(viewModel.uiState.value.saved)
        assertFalse(viewModel.uiState.value.saving)
    }

    @Test
    fun `the rate sheet replaces the note sheet and a late note close leaves it open`() = runTest {
        val viewModel = inCurrencies(rates = mutableMapOf("USD" to Rate.parse("33.4")!!))
        viewModel.chooseCurrency(Currencies.of("USD"))
        runCurrent()

        viewModel.openMemo()
        viewModel.openRate()
        assertFalse(viewModel.uiState.value.editingMemo)
        assertTrue(viewModel.uiState.value.editingRate)

        viewModel.closeMemo()
        assertEquals(AddOverlay.Rate, viewModel.uiState.value.overlay)

        viewModel.closeRate(keep = true)
        assertEquals(AddOverlay.None, viewModel.uiState.value.overlay)
    }

    private fun known() = AgentContext(categories = Category.seed(), subCategories = emptyList(), groups = emptyList(), rowIds = emptySet(), now = Instant.parse("2026-10-15T05:00:00Z"))

    private fun onlineBurmese() = FakeSpeech(VoiceLanguages(heard = emptySet(), online = setOf(SpeechLanguage.Burmese)), preferred = SpeechLanguage.Burmese)

    @Test
    fun `the tile opens the mic by itself and saves a clear expense`() = runTest {
        val ledger = RecordingLedger()
        val toasts = ToastMessages()
        val said = collect(toasts)
        val usage = CountedUsage()
        val speech = englishSpeech("coffee 60")
        val viewModel = said(speech, ledger, toasts, usage)

        viewModel.sayExpense()
        // The sheet asks for the mic's languages too, once it is drawn.
        viewModel.openVoice()
        runCurrent()

        assertEquals(1, speech.listens.size)
        val row = ledger.recorded.single()
        assertEquals(Satang.ofMinorUnits(6_000), row.amount)
        assertEquals("food", row.categoryId)
        assertEquals("coffee", row.memo)
        assertEquals("Saved ฿60 · Food & drink", said.single().text)
        assertTrue(viewModel.uiState.value.saved)
        assertEquals(listOf<Map<UsageKey, UsageValue>>(mapOf(UsageKey.Source to UsageSource.Tile)), usage.adds)
    }

    @Test
    fun `words the tile finds unclear fill the sheet and wait for SAVE`() = runTest {
        val ledger = RecordingLedger()
        val usage = CountedUsage()
        val viewModel = said(englishSpeech("coffee 2 cups 60"), ledger, usage = usage)

        viewModel.sayExpense()
        runCurrent()

        assertTrue(ledger.recorded.isEmpty())
        assertEquals("food", viewModel.uiState.value.category?.id)
        viewModel.save()
        runCurrent()
        assertEquals(1, ledger.recorded.size)
        assertEquals(listOf<Map<UsageKey, UsageValue>>(mapOf(UsageKey.Source to UsageSource.TileSheet)), usage.adds)
    }

    @Test
    fun `a sentence about a saved expense goes to its screen and fills no new one`() = runTest {
        for (said in listOf("delete taxi 85", "Delete the taxi")) {
            val viewModel = aboutTaxi()

            viewModel.quickAdd(said)
            runCurrent()

            assertEquals(ProposedAction.DeleteTransaction("t", asks = true), takeFromInbox(), said)
            assertFalse(viewModel.uiState.value.filled, said)
            assertNull(viewModel.uiState.value.askNote, said)
        }
    }

    @Test
    fun `a sentence about an expense nobody saved stays in the field and says so`() = runTest {
        for (said in listOf("delete pizza", "remove tooth 2000", "change pizza to 70")) {
            val viewModel = aboutTaxi()

            viewModel.quickAdd(said)
            runCurrent()

            assertNull(takeFromInbox(), said)
            assertEquals(said, viewModel.uiState.value.askText)
            assertEquals(AskNote("I can't find that expense.", problem = true), viewModel.uiState.value.askNote, said)
            assertFalse(viewModel.uiState.value.reading, said)
        }
    }

    @Test
    fun `a sentence that fits several saved expenses still opens History`() = runTest {
        val viewModel = aboutTaxi(LedgerWithTaxi(taxis = 2))

        viewModel.quickAdd("delete taxi")
        runCurrent()

        assertEquals(ProposedAction.FindInHistory("taxi"), takeFromInbox())
        assertNull(viewModel.uiState.value.askNote)
    }

    @Test
    fun `said to the tile a change saves nothing by itself`() = runTest {
        val ledger = LedgerWithTaxi()
        val viewModel = aboutTaxi(ledger, englishSpeech("change taxi 90"))

        viewModel.sayExpense()
        viewModel.openVoice()
        runCurrent()

        assertEquals(ProposedAction.EditTransaction("t", amount = Satang.ofMinorUnits(9_000)), takeFromInbox())
        assertEquals(emptyList(), ledger.added.recorded)
        assertFalse(viewModel.uiState.value.filled)
    }

    @Test
    fun `with its switch off the tile only fills the sheet`() = runTest {
        val ledger = RecordingLedger()
        val viewModel = said(englishSpeech("coffee 60"), ledger, savesDirectly = false)

        viewModel.sayExpense()
        runCurrent()

        assertTrue(ledger.recorded.isEmpty())
        assertEquals(Satang.ofMinorUnits(6_000), viewModel.uiState.value.entry.toSatang())
    }

    @Test
    fun `the mic a person taps never saves by itself`() = runTest {
        val ledger = RecordingLedger()
        val viewModel = said(englishSpeech("coffee 60"), ledger)
        viewModel.openVoice()
        runCurrent()

        viewModel.listen()
        runCurrent()

        assertTrue(ledger.recorded.isEmpty())
        assertEquals(Satang.ofMinorUnits(6_000), viewModel.uiState.value.entry.toSatang())
    }

    @Test
    fun `after silence the next tap on the mic waits for SAVE`() = runTest {
        val ledger = RecordingLedger()
        val speech = englishSpeech(null)
        val viewModel = said(speech, ledger)
        viewModel.sayExpense()
        runCurrent()
        assertEquals(true, viewModel.uiState.value.askNote?.problem)

        speech.hears = { Heard.Words("coffee 60") }
        viewModel.listen()
        runCurrent()

        assertTrue(ledger.recorded.isEmpty())
        assertEquals(Satang.ofMinorUnits(6_000), viewModel.uiState.value.entry.toSatang())
    }

    @Test
    fun `the tile asks before a voice goes online and saves after a yes`() = runTest {
        val ledger = RecordingLedger()
        val speech = onlineBurmese().apply { hears = { Heard.Words("ကော်ဖီ ၆၀") } }
        val viewModel = said(speech, ledger)

        viewModel.sayExpense()
        runCurrent()
        assertEquals(SpeechLanguage.Burmese, viewModel.uiState.value.askingOnline)
        assertTrue(speech.listens.isEmpty())

        viewModel.agreeOnline()
        runCurrent()
        assertEquals(Satang.ofMinorUnits(6_000), ledger.recorded.single().amount)
    }

    @Test
    fun `an amount typed while the tile listens is kept and nothing saves by itself`() = runTest {
        val ledger = RecordingLedger()
        val words = CompletableDeferred<Heard>()
        val viewModel = said(englishSpeech(null).apply { hears = { words.await() } }, ledger)
        viewModel.sayExpense()
        runCurrent()

        viewModel.type(entryOf("485"))
        words.complete(Heard.Words("taxi"))
        runCurrent()

        assertTrue(ledger.recorded.isEmpty())
        assertEquals("485", viewModel.uiState.value.entry.typed)
    }

    @Test
    fun `closing the sheet while the tile listens saves nothing`() = runTest {
        val ledger = RecordingLedger()
        val words = CompletableDeferred<Heard>()
        val viewModel = said(englishSpeech(null).apply { hears = { words.await() } }, ledger)
        viewModel.sayExpense()
        runCurrent()

        viewModel.closeVoice()
        words.complete(Heard.Words("coffee 60"))
        runCurrent()

        assertTrue(ledger.recorded.isEmpty())
    }

    @Test
    fun `leaving the app while the tile listens stops the mic and saves nothing`() = runTest {
        val ledger = RecordingLedger()
        val words = CompletableDeferred<Heard>()
        val viewModel = said(englishSpeech(null).apply { hears = { words.await() } }, ledger)
        viewModel.sayExpense()
        runCurrent()

        viewModel.leftTheScreen()
        words.complete(Heard.Words("coffee 60"))
        runCurrent()

        assertTrue(ledger.recorded.isEmpty())
        assertEquals(false, viewModel.uiState.value.voice?.listening)
    }

    @Test
    fun `the tile tapped again while it listens keeps one row`() = runTest {
        val ledger = RecordingLedger()
        val words = CompletableDeferred<Heard>()
        val speech = englishSpeech(null).apply { hears = { words.await() } }
        val viewModel = said(speech, ledger)

        viewModel.sayExpense()
        runCurrent()
        viewModel.sayExpense()
        runCurrent()
        words.complete(Heard.Words("coffee 60"))
        runCurrent()

        assertEquals(1, speech.listens.size)
        assertEquals(1, ledger.recorded.size)
    }

    @Test
    fun `words nobody could read do not keep the tile from starting over`() = runTest {
        val ledger = RecordingLedger()
        val speech = englishSpeech("I spent")
        val viewModel = said(speech, ledger)
        viewModel.sayExpense()
        runCurrent()
        assertEquals("I spent", viewModel.uiState.value.askText)
        assertFalse(viewModel.uiState.value.filled)

        speech.hears = { Heard.Words("coffee 60") }
        viewModel.sayExpense()
        runCurrent()

        assertEquals(Satang.ofMinorUnits(6_000), ledger.recorded.single().amount)
    }

    @Test
    fun `a sheet the person changed while the tile listens waits for SAVE`() = runTest {
        val changes = listOf<(AddViewModel) -> Unit>({ it.setKind(Direction.Income) }, { it.openMemo() }, { it.chooseCurrency(Currencies.all.first { money -> money.code == "USD" }) })
        for (change in changes) {
            val ledger = RecordingLedger()
            val words = CompletableDeferred<Heard>()
            val viewModel = said(englishSpeech(null).apply { hears = { words.await() } }, ledger)
            viewModel.sayExpense()
            runCurrent()

            change(viewModel)
            words.complete(Heard.Words("coffee 60"))
            runCurrent()

            assertTrue(ledger.recorded.isEmpty())
        }
    }

    @Test
    fun `the tile says why when the phone cannot hear the language`() = runTest {
        val speech = FakeSpeech(VoiceLanguages(heard = setOf(SpeechLanguage.English)), preferred = SpeechLanguage.Burmese)
        val viewModel = said(speech, RecordingLedger())

        viewModel.sayExpense()
        runCurrent()

        assertEquals(AskNote(SpeechLanguage.Burmese.unavailableNote, problem = true), viewModel.uiState.value.askNote)
        assertTrue(speech.listens.isEmpty())
    }

    @Test
    fun `a row the tile saved always has Undo and names a day that is not today`() = runTest {
        val toasts = ToastMessages()
        val said = collect(toasts)
        val viewModel = said(englishSpeech("coffee 60 yesterday"), RecordingLedger(), toasts, first = true)

        viewModel.sayExpense()
        runCurrent()

        val toast = said.single()
        assertNotNull(toast.action)
        val yesterday = Clock.System.now().minus(1, DateTimeUnit.DAY, HomeTime).toLocalDateTime(HomeTime).date
        assertEquals("Saved ฿60 · Food & drink · ${yesterday.dayLabel()}", toast.text)
    }

    private fun englishSpeech(words: String?) = FakeSpeech(VoiceLanguages(heard = setOf(SpeechLanguage.English))).apply {
        if (words != null) hears = { Heard.Words(words) }
    }

    /** The sheet with a reader for Quick add and one for the tile. */
    private fun said(
        speech: SpeechInput,
        ledger: LedgerRepository,
        toasts: ToastMessages = ToastMessages(),
        usage: UsageLog = UsageLog.None,
        savesDirectly: Boolean = true,
        first: Boolean = false,
    ) = AddViewModel(
        nothingFiledYet = { first },
        offersCurrencies = true,
        ledger = ledger,
        toasts = toasts,
        agent = AgentLoop(normaliser = NormaliserSource { null }, model = UnavailableLanguageModel(), context = { known() }),
        speech = speech,
        usageLog = usage,
        readSpoken = ReadSpokenSentenceUseCase(NormaliserSource { null }, { StoredCategories(Category.seed(), emptyList()) }, { savesDirectly }),
    )

    private fun aboutTaxi(ledger: LedgerWithTaxi = LedgerWithTaxi(), speech: SpeechInput? = null) = AddViewModel(
        ledger = ledger,
        toasts = ToastMessages(),
        agent = AgentLoop(normaliser = NormaliserSource { null }, model = UnavailableLanguageModel(), context = { known() }),
        entry = AgentEntry(NormaliserSource { null }, AgentReader(ledger), { Category.seed() }, { emptyList() }, { emptyList() }, { false }),
        speech = speech,
        readSpoken = ReadSpokenSentenceUseCase(NormaliserSource { null }, { StoredCategories(Category.seed(), emptyList()) }, { true }),
    )

    private fun takeFromInbox(): ProposedAction? = AgentInbox.pending.value.firstOrNull()?.also(AgentInbox::consume)?.action

    /** Quick add shows only with an agent; these tests never read a sentence with it. */
    private fun quickAdd(speech: SpeechInput) = AddViewModel(
        ledger = RecordingLedger(),
        toasts = ToastMessages(),
        agent = AgentLoop(
            normaliser = NormaliserSource { null },
            model = UnavailableLanguageModel(),
            context = { error("The voice tests read no sentence") },
        ),
        speech = speech,
    )

    /** Everything the toast seam carried during the test, in order. */
    private fun TestScope.collect(toasts: ToastMessages): List<ToastMessage> =
        mutableListOf<ToastMessage>().also { seen -> backgroundScope.launch { toasts.messages.toList(seen) } }
}

/** Builds the sheet over this file's fakes, as Koin builds it over the app's graph. */
private fun AddViewModel(
    ledger: LedgerRepository,
    toasts: ToastMessages,
    categories: (Direction) -> List<Category> = { Category.seed().forDirection(it) },
    subCategories: () -> List<SubCategory> = { emptyList() },
    agent: AgentLoop? = null,
    entry: AgentEntry? = null,
    reader: AgentReader? = null,
    speech: SpeechInput? = null,
    offersCurrencies: Boolean = false,
    rates: RateBook? = null,
    categoryUsage: Flow<Map<String, Int>> = flowOf(emptyMap()),
    recentAdds: Flow<List<RecentAdd>> = flowOf(emptyList()),
    recentGroup: Flow<RecentGroup?> = flowOf(null),
    nothingFiledYet: () -> Boolean = { false },
    usageLog: UsageLog = UsageLog.None,
    readSpoken: ReadSpokenSentenceUseCase? = null,
    savedState: SavedStateHandle = SavedStateHandle(),
): AddViewModel = AddViewModel(
    toasts = toasts,
    nothingFiledYet = nothingFiledYet,
    categories = categories,
    subCategories = subCategories,
    categoryUsage = categoryUsage,
    recentAdds = recentAdds,
    recentGroup = recentGroup,
    interpretQuickAdd = agent?.let { InterpretQuickAddUseCase(it, entry) },
    answerQuestion = AnswerQuickAddQuestionUseCase(reader),
    speech = speech,
    readSpoken = readSpoken,
    offersCurrencies = offersCurrencies,
    getLastRate = GetLastRateUseCase(rates),
    recordTransaction = RecordTransactionUseCase(ledger, rates),
    undoRecord = UndoRecordTransactionUseCase(ledger),
    savedState = savedState,
    usageLog = usageLog,
)

private val coffeeFromGemini = ProposedAction.AddTransaction(
    amount = Satang.ofMinorUnits(6_000),
    categoryId = "food",
    memo = "coffee",
    source = UsageSource.GeminiSheet,
)

/** The values each expense_added went out with. */
private class CountedUsage : UsageLog {
    val adds = mutableListOf<Map<UsageKey, UsageValue>>()

    override fun log(event: UsageEvent, flags: Map<UsageFlag, Boolean>) = log(event, emptyMap(), flags)

    override fun log(event: UsageEvent, values: Map<UsageKey, UsageValue>, flags: Map<UsageFlag, Boolean>) {
        if (event == UsageEvent.ExpenseAdded) adds += values
    }
}

/** A recogniser whose packs the test sets. A finished download moves the language into `heard`. */
private class FakeSpeech(
    private var languages: VoiceLanguages,
    private val download: VoiceDownload = VoiceDownload.Failed,
    private val preferred: SpeechLanguage = SpeechLanguage.English,
    /** The languages the person already let go online. */
    val agreed: MutableSet<SpeechLanguage> = mutableSetOf(),
) : SpeechInput {
    val downloads = mutableListOf<SpeechLanguage>()

    var hears: suspend () -> Heard = { Heard.Nothing }

    /** Each listen, and whether it asked for online recognition. */
    val listens = mutableListOf<Pair<SpeechLanguage, Boolean>>()

    override suspend fun onDeviceLanguages(): Set<SpeechLanguage> = languages.heard

    override suspend fun languages(): VoiceLanguages = languages

    override suspend fun download(language: SpeechLanguage): VoiceDownload {
        downloads += language
        languages = when (download) {
            VoiceDownload.Ready -> languages.copy(heard = languages.heard + language, downloadable = languages.downloadable - language)
            VoiceDownload.Started -> languages.copy(downloadable = languages.downloadable - language, downloading = languages.downloading + language)
            VoiceDownload.Failed -> languages
        }
        return download
    }

    override fun preferredLanguage(): SpeechLanguage = preferred

    override fun rememberLanguage(language: SpeechLanguage) = Unit

    override fun agreedOnline(language: SpeechLanguage): Boolean = language in agreed

    override fun agreeOnline(language: SpeechLanguage) {
        agreed += language
    }

    override suspend fun listen(language: SpeechLanguage): Heard {
        listens += language to false
        return hears()
    }

    override suspend fun listenOnline(language: SpeechLanguage): Heard {
        listens += language to true
        return hears()
    }

    override fun stop() = Unit
}

/** A ledger with nothing in it that remembers what it was asked to write. */
private class RecordingLedger(private val refusesDeletes: Boolean = false) : LedgerRepository {
    val recorded = mutableListOf<TransactionDraft>()

    /** Only Undo deletes from the add sheet. */
    val deleted = mutableListOf<String>()

    override val todaysTransactions: StateFlow<LedgerSnapshot> = MutableStateFlow(LedgerSnapshot.Rows(emptyList()))
    override val recentTransactions: StateFlow<LedgerSnapshot> = MutableStateFlow(LedgerSnapshot.Rows(emptyList()))

    override val allTransactions: StateFlow<LedgerSnapshot> = MutableStateFlow(LedgerSnapshot.Rows(emptyList()))
    override val sinceLastImportMillis: StateFlow<Long?> = MutableStateFlow(null)
    override val importRuns: StateFlow<List<ImportRun>> = MutableStateFlow(emptyList())

    override val queuedSlips: StateFlow<List<QueuedSlip>> = MutableStateFlow(emptyList())

    override suspend fun delete(transactionId: String) {
        check(!refusesDeletes) { "disk full" }
        deleted += transactionId
    }

    override suspend fun restore(transaction: Transaction): Unit = error("The add sheet never deletes")

    override suspend fun applyEdit(transactionId: String, edit: TransactionEdit): Unit =
        error("The add sheet never edits")

    override suspend fun record(draft: TransactionDraft): String {
        recorded += draft
        return "row${recorded.size}"
    }
}

/** One ฿85 taxi is saved. What is [added] beside it is remembered. */
private class LedgerWithTaxi(val added: RecordingLedger = RecordingLedger(), taxis: Int = 1) : LedgerRepository by added {
    override val allTransactions: StateFlow<LedgerSnapshot> = MutableStateFlow(
        LedgerSnapshot.Rows(
            List(taxis) { index ->
                Transaction(
                    id = if (index == 0) "t" else "t$index",
                    occurredAtEpochMillis = 0,
                    amount = Satang.ofMinorUnits(8_500),
                    direction = Direction.Expense,
                    categoryId = "transport",
                    counterparty = null,
                    source = TransactionSource.Manual,
                    memo = "taxi",
                )
            },
        ),
    )
}

/** The last rate per currency, in a map the test can read back. */
private class MapRates(private val rates: MutableMap<String, Rate>) : RateBook {
    override suspend fun lastRate(currency: String): Rate? = rates[currency]

    override suspend fun saveRate(currency: String, rate: Rate) {
        rates[currency] = rate
    }
}
