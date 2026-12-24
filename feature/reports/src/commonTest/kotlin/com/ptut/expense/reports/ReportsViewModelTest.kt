package com.ptut.expense.reports

import app.cash.turbine.TurbineTestContext
import app.cash.turbine.test
import com.ptut.expense.ViewModelTest
import com.ptut.expense.domain.BangkokTime
import com.ptut.expense.domain.Category
import com.ptut.expense.domain.Direction
import com.ptut.expense.domain.ImportRun
import com.ptut.expense.domain.QueuedSlip
import com.ptut.expense.domain.ReportPeriod
import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.SubCategory
import com.ptut.expense.domain.Transaction
import com.ptut.expense.domain.TransactionDraft
import com.ptut.expense.domain.TransactionEdit
import com.ptut.expense.domain.WeeklyTarget
import com.ptut.expense.domain.ledger.LedgerRepository
import com.ptut.expense.domain.ledger.LedgerSnapshot
import com.ptut.expense.domain.reports.GetPeriodReportUseCase
import com.ptut.expense.domain.today.GetHomeTodayUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant

class ReportsViewModelTest : ViewModelTest() {

    @Test
    fun totalsTheChosenPeriodAndSaysHowItComparesWithTheOneBefore() = runTest {
        val viewModel = viewModel(
            listOf(
                expense(day = 12, satang = 40_000, categoryId = "food"),
                expense(day = 5, satang = 50_000, categoryId = "food"),
            ),
        )

        viewModel.uiState.test {
            awaitItem()

            val state = awaitItem() as ReportsUiState.Success
            assertEquals("Spent Mon 10 – Sun 16", state.periodLabel)
            assertEquals(Satang(40_000), state.total)
            assertEquals("20% less than last week", state.delta?.text)
            assertEquals("vs last week", state.delta?.label)
            assertEquals("▼ 20%", state.delta?.badge)
            assertEquals("฿100", state.delta?.figure)
            assertEquals("less", state.delta?.note)
        }
    }

    @Test
    fun spendingAsMuchAsBeforeCarriesNoBadge() = runTest {
        val viewModel = viewModel(listOf(expense(day = 12, satang = 40_000, categoryId = "food"), expense(day = 5, satang = 40_000, categoryId = "food")))

        viewModel.uiState.test {
            val delta = awaitSuccess().delta
            assertEquals(null, delta?.badge)
            assertEquals("No change", delta?.figure)
            assertEquals(null, delta?.note)
        }
    }

    @Test
    fun aBarSaysItsWeekdayInTheWeekAndItsDateInTheMonth() = runTest {
        val viewModel = viewModel(listOf(expense(day = 12, satang = 123_400, categoryId = "food")))

        viewModel.uiState.test {
            assertEquals("Wed ฿1,234", awaitSuccess().bars[2].value)

            viewModel.show(ReportPeriod.Month)
            assertEquals("Wed 12 ฿1,234", awaitSuccess().bars[11].value)
        }
    }

    @Test
    fun offersNoComparisonWhenThereIsNoEarlierPeriodToCompareWith() = runTest {
        val viewModel = viewModel(listOf(expense(day = 12, satang = 40_000, categoryId = "food")))

        viewModel.uiState.test {
            awaitItem()
            assertEquals(null, (awaitItem() as ReportsUiState.Success).delta)
        }
    }

    @Test
    fun switchingToTheMonthRetotalsWithoutLosingTheEarlierRows() = runTest {
        val viewModel = viewModel(
            listOf(
                expense(day = 12, satang = 40_000, categoryId = "food"),
                expense(day = 5, satang = 50_000, categoryId = "transport"),
            ),
        )

        viewModel.uiState.test {
            awaitItem()
            awaitItem()

            viewModel.show(ReportPeriod.Month)

            val state = awaitItem() as ReportsUiState.Success
            assertEquals("Spent 1 – 14 Aug", state.periodLabel)
            assertEquals(Satang(90_000), state.total)
            assertEquals(listOf("Transport", "Food & drink"), state.categories.map { it.name })
        }
    }

    @Test
    fun moneyPutAsideShowsOnItsOwnLineAndStaysOutOfSpentAndNet() = runTest {
        val viewModel = viewModel(
            listOf(
                expense(day = 12, satang = 40_000, categoryId = "food"),
                expense(day = 13, satang = 50_000, categoryId = "savings").copy(direction = Direction.Saving),
            ),
        )

        viewModel.uiState.test {
            awaitItem()

            val state = awaitItem() as ReportsUiState.Success
            assertEquals(Satang(50_000), state.putAside)
            assertEquals(Satang(40_000), state.total)
            assertEquals(Satang(-40_000), state.net)
            assertEquals(listOf("Food & drink"), state.categories.map { it.name })
        }
    }

    /** The empty state cannot be read off the expense total, or a paid-in week claims nothing. */
    @Test
    fun aPeriodOfNothingButIncomeStillCountsAsRecorded() = runTest {
        val viewModel = viewModel(listOf(income(day = 12, satang = 450_000)))

        viewModel.uiState.test {
            awaitItem()

            val state = awaitItem() as ReportsUiState.Success
            assertEquals(Satang.Zero, state.total)
            assertTrue(state.hasTransactions, "an income-only week reads as nothing recorded")
        }
    }

    /**
     * A zero day is a day nothing was recorded on, which is not the claim that nothing was spent.
     * The bar keeps its stub height in the view for the same reason (FR-20).
     */
    @Test
    fun aDayWithNoSpendReadsAsADashAndTheWeekStillHoldsSevenBars() = runTest {
        val viewModel = viewModel(listOf(expense(day = 12, satang = 40_000, categoryId = "food")))

        viewModel.uiState.test {
            awaitItem()

            val days = (awaitItem() as ReportsUiState.Success).bars
            assertEquals(7, days.size)
            assertEquals(1, days.count { it.amount != "\u2013" }, days.map { it.amount }.toString())
        }
    }

    @Test
    fun aPeriodWithNoRowsAtAllIsEmpty() = runTest {
        val viewModel = viewModel(emptyList())

        viewModel.uiState.test {
            awaitItem()
            assertFalse((awaitItem() as ReportsUiState.Success).hasTransactions)
        }
    }

    /** p34: the parent stays the main read, and its split is listed under it at lower weight. */
    @Test
    fun aParentFiledUnderSubCategoriesListsItsSplitUnderneath() = runTest {
        val viewModel = viewModel(
            transactions = listOf(
                expense(day = 12, satang = 30_000, categoryId = "groceries").copy(subCategoryId = "supermarket"),
                expense(day = 13, satang = 10_000, categoryId = "groceries"),
            ),
            subCategories = flowOf(listOf(SubCategory("supermarket", "groceries", "Supermarket"))),
        )

        viewModel.uiState.test {
            awaitItem()
            val groceries = (awaitItem() as ReportsUiState.Success).categories.single()
            assertEquals("฿400", groceries.amount)
            assertEquals(
                listOf(SubCategorySpendUiModel("Supermarket", "฿300"), SubCategorySpendUiModel("Unsorted", "฿100")),
                groceries.subCategories,
            )
        }
    }

    /** #115: the tab keeps its holder, so a rename has to reach it without a rebuild. */
    @Test
    fun aRenameReachesTheBreakdownWithoutRebuildingTheScreen() = runTest {
        val categories = MutableStateFlow(Category.seed())
        val viewModel = viewModel(listOf(expense(day = 12, satang = 40_000, categoryId = "food")), categories)

        viewModel.uiState.test {
            awaitItem()
            assertEquals(listOf("Food & drink"), (awaitItem() as ReportsUiState.Success).categories.map { it.name })

            categories.value = Category.seed().map { if (it.id == "food") it.copy(name = "Eating out") else it }

            assertEquals(listOf("Eating out"), (awaitItem() as ReportsUiState.Success).categories.map { it.name })
        }
    }

    /** #115: spend in a category added after the screen was built still lands in the breakdown. */
    @Test
    fun spendInANewCategoryKeepsTheBreakdownEqualToTheTotal() = runTest {
        val categories = MutableStateFlow(Category.seed())
        val viewModel = viewModel(
            listOf(
                expense(day = 12, satang = 40_000, categoryId = "food"),
                expense(day = 13, satang = 10_000, categoryId = "pets"),
            ),
            categories,
        )

        viewModel.uiState.test {
            awaitItem()
            val before = awaitItem() as ReportsUiState.Success
            assertEquals(listOf("Food & drink", "Unknown category"), before.categories.map { it.name })

            categories.value = Category.seed() + Category(id = "pets", name = "Pets", icon = "more_horiz")

            val after = awaitItem() as ReportsUiState.Success
            assertEquals(listOf("Food & drink", "Pets"), after.categories.map { it.name })
            assertEquals(100, after.categories.sumOf { it.share })
        }
    }

    @Test
    fun theWeekShowsTheTargetBesideItsCategoryOnly() = runTest {
        val viewModel = viewModel(
            listOf(expense(day = 12, satang = 190_000, categoryId = "food"), expense(day = 12, satang = 30_000, categoryId = "transport")),
            target = WeeklyTarget("food", Satang(250_000)),
        )

        viewModel.uiState.test {
            awaitItem()

            val rows = (awaitItem() as ReportsUiState.Success).categories
            assertEquals("of ฿2,500", rows.first { it.id == "food" }.target)
            assertEquals(null, rows.first { it.id == "transport" }.target)
        }
    }

    @Test
    fun aMonthShowsNoWeeklyTarget() = runTest {
        val viewModel = viewModel(
            listOf(expense(day = 12, satang = 190_000, categoryId = "food")),
            target = WeeklyTarget("food", Satang(250_000)),
        )
        viewModel.show(ReportPeriod.Month)

        viewModel.uiState.test {
            val state = awaitItem()
            val rows = (if (state is ReportsUiState.Success) state else awaitItem() as ReportsUiState.Success).categories
            assertEquals(null, rows.first { it.id == "food" }.target)
        }
    }

    @Test
    fun onTheFirstOfJanuaryTheMonthHoldsOnlyThatDayAndTheWeekReachesBackIntoDecember() = runTest {
        val rows = listOf(spentAt(bangkok(2027, 1, 1, 9), 10_000), spentAt(bangkok(2026, 12, 31, 20), 30_000))
        val viewModel = viewModel(rows, now = bangkok(2027, 1, 1, 12))

        viewModel.uiState.test {
            assertEquals(Satang(40_000), awaitSuccess().total)

            viewModel.show(ReportPeriod.Month)
            val month = awaitSuccess()
            assertEquals("2027-01-01", month.from)
            assertEquals(Satang(10_000), month.total)
        }
    }

    @Test
    fun onTheLastOfMarchLastMonthEndsOnTheLastOfFebruaryAndStillCompares() = runTest {
        val rows = listOf(spentAt(bangkok(2026, 3, 10, 12), 50_000), spentAt(bangkok(2026, 2, 28, 12), 100_000))
        val viewModel = viewModel(rows, now = bangkok(2026, 3, 31, 12))
        viewModel.show(ReportPeriod.Month)

        viewModel.uiState.test {
            val state = awaitSuccess()
            assertEquals(Satang(50_000), state.total)
            assertEquals("50% less than last month", state.delta?.text)
        }
    }

    @Test
    fun aRowJustAfterMidnightBangkokOnMondayCountsInTheWeekBangkokIsIn() = runTest {
        val rows = listOf(spentAt(bangkok(2026, 8, 10, 0, 30), 20_000), spentAt(bangkok(2026, 8, 9, 23, 30), 70_000))
        val viewModel = viewModel(rows)

        viewModel.uiState.test {
            assertEquals(Satang(20_000), awaitSuccess().total)
        }
    }

    private suspend fun TurbineTestContext<ReportsUiState>.awaitSuccess(): ReportsUiState.Success {
        var state = awaitItem()
        while (state !is ReportsUiState.Success) state = awaitItem()
        return state
    }

    private fun viewModel(
        transactions: List<Transaction>,
        categories: Flow<List<Category>> = flowOf(Category.seed()),
        subCategories: Flow<List<SubCategory>> = flowOf(emptyList()),
        target: WeeklyTarget? = null,
        now: Instant = at(day = 14, hour = 12),
        // Most cases here read a week; the screen itself opens on the month (board 14).
        period: ReportPeriod? = ReportPeriod.Week,
    ) = ReportsViewModel(
        getPeriodReport = GetPeriodReportUseCase(
            FakeLedger(transactions),
            homeToday = GetHomeTodayUseCase(
                object : Clock {
                    override fun now(): Instant = now
                },
            ),
            work = Dispatchers.Main,
        ),
        categoryUpdates = categories,
        subCategoryUpdates = subCategories,
        weeklyTarget = flowOf(target),
    ).also { model -> period?.let(model::show) }

    @Test
    fun reportsOpenOnTheMonth() = runTest {
        viewModel(emptyList(), period = null).uiState.test {
            awaitItem()
            assertEquals(ReportPeriod.Month, (awaitItem() as ReportsUiState.Success).period)
            cancelAndIgnoreRemainingEvents()
        }
    }

    /** Reports only reads recent history; the rest of the seam is not its business. */
    private class FakeLedger(transactions: List<Transaction>) : LedgerRepository {
        override val todaysTransactions: StateFlow<LedgerSnapshot> = MutableStateFlow(LedgerSnapshot.Rows(emptyList()))
        override val recentTransactions: StateFlow<LedgerSnapshot> = MutableStateFlow(LedgerSnapshot.Rows(transactions))

        override val allTransactions: StateFlow<LedgerSnapshot> = MutableStateFlow(LedgerSnapshot.Rows(transactions))
        override val sinceLastImportMillis: StateFlow<Long?> = MutableStateFlow(null)
        override val importRuns: StateFlow<List<ImportRun>> = MutableStateFlow(emptyList())

        override val queuedSlips: StateFlow<List<QueuedSlip>> = MutableStateFlow(emptyList())

        /** Reports never deletes, so a call here is a screen reaching past its job. */

        override suspend fun delete(transactionId: String): Unit = error("Reports never deletes")

        override suspend fun restore(transaction: Transaction): Unit = error("Reports never deletes")

        override suspend fun applyEdit(transactionId: String, edit: TransactionEdit): Unit =
            error("Reports never edits")

        override suspend fun record(draft: TransactionDraft) = error("Reports never writes")
    }

    private fun expense(day: Int, satang: Long, categoryId: String) = Transaction(
        id = "$day$satang",
        occurredAtEpochMillis = at(day = day, hour = 12).toEpochMilliseconds(),
        amount = Satang(satang),
        direction = Direction.Expense,
        categoryId = categoryId,
        counterparty = "Somewhere",
    )

    private fun income(day: Int, satang: Long) = Transaction(
        id = "in$day$satang",
        occurredAtEpochMillis = at(day = day, hour = 12).toEpochMilliseconds(),
        amount = Satang(satang),
        direction = Direction.Income,
        categoryId = null,
        counterparty = "Payroll",
    )

    private fun spentAt(instant: Instant, satang: Long) = Transaction(
        id = "at$instant",
        occurredAtEpochMillis = instant.toEpochMilliseconds(),
        amount = Satang(satang),
        direction = Direction.Expense,
        categoryId = "food",
        counterparty = "Somewhere",
    )

    private fun bangkok(year: Int, month: Int, day: Int, hour: Int, minute: Int = 0): Instant =
        LocalDateTime(year, month, day, hour, minute).toInstant(BangkokTime)

    private fun at(day: Int, hour: Int): Instant =
        LocalDateTime(2026, 8, day, hour, 0).toInstant(BangkokTime)
}
