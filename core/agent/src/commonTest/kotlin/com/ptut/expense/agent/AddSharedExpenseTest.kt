package com.ptut.expense.agent

import com.ptut.expense.domain.HomeTime
import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.ledger.FakeLedger
import com.ptut.expense.domain.shared.GroupType
import com.ptut.expense.domain.shared.SharedGroup
import com.ptut.expense.domain.shared.SharedSnapshot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toLocalDateTime
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

class AddSharedExpenseTest {

    private val snapshot = MutableStateFlow(SharedSnapshot.Empty)
    private val entry = AgentEntry(
        normaliser = NormaliserSource { null },
        reader = AgentReader(FakeLedger(emptyList())),
        categories = { emptyList() },
        subCategories = { emptyList() },
        groups = { snapshot.loadedGroups() },
        hidesTotals = { false },
        now = { Instant.parse("2026-12-26T05:00:00Z") },
    )

    @AfterTest
    fun emptyTheInbox() = AgentInbox.pending.value.forEach(AgentInbox::consume)

    @Test
    fun aGroupSaidToAClosedAppIsFoundOnceTheGroupsLoad() = runTest {
        askForDinner()
        advanceTimeBy(1.seconds)
        runCurrent()
        assertNull(AgentInbox.pending.value.firstOrNull())

        snapshot.value = SharedSnapshot.Empty.copy(groups = listOf(couple))
        runCurrent()

        assertEquals("couple", offered().groupId)
        assertEquals(Satang.ofMinorUnits(45_000), offered().amount)
    }

    @Test
    fun loadedGroupsNeedNoWait() = runTest {
        snapshot.value = SharedSnapshot.Empty.copy(groups = listOf(couple))

        entry.addSharedExpense("couple", "450", "dinner")

        assertEquals("couple", offered().groupId)
        assertEquals(0, currentTime)
    }

    @Test
    fun withNoGroupsTheSheetStillOpensAfterThreeSeconds() = runTest {
        entry.addSharedExpense("Couple", "450", "dinner")

        assertNull(offered().groupId)
        assertEquals(3.seconds.inWholeMilliseconds, currentTime)
    }

    @Test
    fun aGroupExpenseOnlyReadIsNotOfferedYet() = runTest {
        snapshot.value = SharedSnapshot.Empty.copy(groups = listOf(couple))

        val read = entry.sharedExpense(SpokenGroupExpense("couple", "450", "dinner"))

        assertEquals("couple", read.groupId)
        assertEquals("dinner", read.description)
        assertNull(AgentInbox.pending.value.firstOrNull())
    }

    @Test
    fun anAmountThatIsNotOneNumberInTheGroupsMoneyIsLeftForThePerson() = runTest {
        snapshot.value = SharedSnapshot.Empty.copy(groups = listOf(couple, couple.copy(id = "trip", name = "Yangon", currency = "MMK")))

        for (amount in listOf("1.5k", "1,50", "50 dollars", "$50", "2 x 450", "-450", "450 kyats")) {
            assertNull(entry.sharedExpense(SpokenGroupExpense("Couple", amount)).amount, amount)
        }
        for (currency in listOf("XAU", "dollars", "THB or USD")) {
            assertNull(entry.sharedExpense(SpokenGroupExpense("Couple", "50", currency = currency)).amount, currency)
        }
        for (amount in listOf("450", "450.00", "450 baht", "฿450", "၄၅၀")) {
            assertEquals(Satang.ofMinorUnits(45_000), entry.sharedExpense(SpokenGroupExpense("Couple", amount, currency = "THB")).amount, amount)
        }
        assertEquals(Satang.ofMinorUnits(5_000), entry.sharedExpense(SpokenGroupExpense("Yangon", "5,000 kyats", currency = "MMK")).amount)
    }

    @Test
    fun anAmountSaidInAnotherCurrencyKeepsThatCurrency() = runTest {
        snapshot.value = SharedSnapshot.Empty.copy(groups = listOf(couple, couple.copy(id = "trip", name = "Yangon", currency = "MMK")))
        suspend fun read(group: String, amount: String, currency: String?) =
            entry.sharedExpense(SpokenGroupExpense(group, amount, currency = currency)).let { Triple(it.amount?.toMinorUnits(), it.amountDigits, it.currency) }

        assertEquals(Triple(5_000L, 2, "USD"), read("Couple", "50", "USD"))
        assertEquals(Triple(5_000L, 2, "USD"), read("Couple", "$50", "usd"))
        assertEquals(Triple(5_000L, 0, "JPY"), read("Couple", "5,000", "JPY"))
        assertEquals(Triple(50_000L, 2, "THB"), read("Yangon", "500", "THB"))
        assertEquals(Triple(5_000L, 2, "USD"), read("Office", "50", "USD"))
        assertEquals(Triple(45_000L, 2, null), read("Couple", "450", "THB"))
        assertEquals(Triple(45_000L, 2, null), read("Couple", "450", null))
        assertNull(read("Couple", "50 baht", "USD").first)
        assertNull(read("Couple", "1.5k", "USD").third)
    }

    @Test
    fun aBillFromYesterdayKeepsItsDay() = runTest {
        snapshot.value = SharedSnapshot.Empty.copy(groups = listOf(couple))

        fun dayOf(read: ProposedAction.AddGroupExpense) =
            read.occurredAtEpochMillis?.let { Instant.fromEpochMilliseconds(it).toLocalDateTime(HomeTime).date }

        assertEquals(LocalDate(2026, 12, 25), dayOf(entry.sharedExpense(SpokenGroupExpense("Couple", "450", day = "yesterday"))))
        assertEquals(LocalDate(2026, 12, 20), dayOf(entry.sharedExpense(SpokenGroupExpense("Couple", "450", day = "2026-12-20"))))
        for (day in listOf(null, "", "2026-12-26", "2027-01-05", "someday")) assertNull(dayOf(entry.sharedExpense(SpokenGroupExpense("Couple", "450", day = day))), day)
    }

    private fun TestScope.askForDinner() = launch { entry.addSharedExpense("Couple", "450", "dinner") }

    private fun offered() = assertIs<ProposedAction.AddGroupExpense>(AgentInbox.pending.value.firstOrNull()?.action)

    private val couple = SharedGroup(
        id = "couple",
        name = "Couple",
        type = GroupType.entries.first(),
        icon = "heart",
        simplifyDebts = true,
        createdAtEpochMillis = 0,
        meMemberId = null,
        members = emptyList(),
        currency = "THB",
    )
}
