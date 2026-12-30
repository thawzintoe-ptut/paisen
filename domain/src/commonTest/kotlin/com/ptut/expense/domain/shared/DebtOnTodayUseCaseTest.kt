package com.ptut.expense.domain.shared

import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.settings.DEBT_NOT_NOW
import com.ptut.expense.domain.settings.ObserveAppChoicesUseCase
import com.ptut.expense.domain.settings.THAI_SLIPS_SEEN
import com.ptut.expense.domain.settings.appSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

class DebtOnTodayUseCaseTest {
    private var now = Instant.fromEpochMilliseconds(100.days.inWholeMilliseconds)
    private val clock = object : Clock {
        override fun now() = this@DebtOnTodayUseCaseTest.now
    }
    private val settings = appSettings()
    private val asks = PaymentAsksUseCase(ObserveAppChoicesUseCase(settings), settings, clock)

    @Test
    fun `only the largest debt comes out`() = runTest {
        assertEquals("Ko" to 500_00L, debtIn(owing(aye = 240_00, ko = 500_00)))
    }

    @Test
    fun `nothing owed is no debt to pay`() = runTest {
        assertNull(debtIn(owing()))
    }

    /** One quiet line, so the next one does not step forward to take its place. */
    @Test
    fun `not now on the largest leaves nothing`() = runTest {
        val both = owing(aye = 240_00, ko = 500_00)
        putAway(both)

        assertNull(debtIn(both))
    }

    @Test
    fun `a debt put away is back when its amount changes`() = runTest {
        putAway(owing(aye = 240_00))

        assertNull(debtIn(owing(aye = 240_00)))
        assertEquals("Aye" to 300_00L, debtIn(owing(aye = 300_00)))
    }

    /** Rent comes back every month at the same amount, and last month's Not now is not about this one. */
    @Test
    fun `a debt paid off and owed again at the same amount shows again`() = runTest {
        putAway(owing(aye = 240_00))
        assertNull(debtIn(owing()))

        assertEquals("Aye" to 240_00L, debtIn(owing(aye = 240_00)))
    }

    @Test
    fun `groups not read yet forget no not now`() = runTest {
        putAway(owing(aye = 240_00))
        assertNull(debtIn(owing().copy(read = false)))

        assertNull(debtIn(owing(aye = 240_00)))
    }

    @Test
    fun `each debt put away stays away on its own`() = runTest {
        putAway(owing(aye = 240_00))
        putAway(owing(aye = 240_00, ko = 500_00))

        assertNull(debtIn(owing(aye = 240_00)), "Ko was paid, and Aye was put away before")
    }

    @Test
    fun `what is kept for a debt that has gone is forgotten and the other tips stay`() = runTest {
        settings.setPlay(settings.choices.value.play.copy(seenTips = setOf("Run", THAI_SLIPS_SEEN + "r1")))
        putAway(owing(aye = 240_00))
        putAway(owing(ko = 500_00))

        assertEquals(setOf("Run", THAI_SLIPS_SEEN + "r1", "${DEBT_NOT_NOW}flat|ko|50000"), settings.choices.value.play.seenTips)
    }

    /** Three days can pass with the app open, and Today reads the clock again each time it comes back. */
    @Test
    fun `a tick reads the clock again`() = runTest {
        now = Instant.fromEpochMilliseconds(2.days.inWholeMilliseconds)
        val ticks = MutableStateFlow(0)
        val debt = debtOnToday(owing(aye = 240_00))(ticks, owe = true, owed = true)
        assertNull(debt.first())

        now += 1.days
        ticks.value++

        assertEquals("Aye", debt.first()?.debt?.otherName)
    }

    @Test
    fun `what I owe comes first and what I am owed when that is put away`() = runTest {
        val both = owing(ko = 50_00, byAye = 500_00)
        assertEquals("Ko" to 50_00L, debtIn(both))
        putAway(both)

        assertEquals("Aye" to 500_00L, debtIn(both))
    }

    @Test
    fun `not now on the most I am owed leaves nothing`() = runTest {
        val both = owing(byAye = 500_00, byKo = 240_00)
        putAway(both)

        assertNull(debtIn(both))
    }

    /** The same amount with the same person, first one way and then the other. */
    @Test
    fun `not now on what I owe Aye does not hide what Aye owes me`() = runTest {
        putAway(owing(aye = 240_00))
        assertEquals("Aye" to 240_00L, debtIn(owing(byAye = 240_00)))
        putAway(owing(byAye = 240_00))

        assertNull(debtIn(owing(byAye = 240_00)))
        assertEquals("Aye" to 240_00L, debtIn(owing(aye = 240_00)))
    }

    @Test
    fun `someone asked yesterday rests and the next one shows`() = runTest {
        asks.asked("flat", "aye")
        now += 1.days

        assertEquals("Ko" to 240_00L, debtIn(owing(byAye = 500_00, byKo = 240_00)))
        assertNull(debtIn(owing(byAye = 500_00)))
    }

    @Test
    fun `someone asked three days ago is back and says when`() = runTest {
        asks.asked("flat", "aye")
        now += 3.days

        val shown = assertNotNull(lineIn(owing(byAye = 500_00, byKo = 240_00)))
        assertEquals("Aye" to 3, shown.debt.otherName to shown.askedDaysAgo)
    }

    /** The ask was about last month's rent, so this month's neither rests nor says it was asked for. */
    @Test
    fun `an ask for a debt that was paid says nothing about the next one`() = runTest {
        now = Instant.fromEpochMilliseconds(1.days.inWholeMilliseconds)
        asks.asked("flat", "aye")
        now = Instant.fromEpochMilliseconds(8.days.inWholeMilliseconds)
        val rent = owing(byAye = 240_00)
        val paidThenOwedAgain = rent.copy(
            expenseVersions = rent.expenseVersions + rent.expenseVersions.single().copy(id = "rent", versionId = "rent-v1", createdAtEpochMillis = 4.days.inWholeMilliseconds),
            payments = listOf(ayePaidMe(Satang.ofMinorUnits(240_00), at = 3.days.inWholeMilliseconds)),
        )

        val shown = assertNotNull(lineIn(paidThenOwedAgain))
        assertEquals("Aye" to null, shown.debt.otherName to shown.askedDaysAgo)
    }

    @Test
    fun `each direction has its own switch`() = runTest {
        val both = owing(ko = 50_00, byAye = 500_00)

        assertEquals("Ko", lineIn(both, owed = false)?.debt?.otherName)
        assertEquals("Aye", lineIn(both, owe = false)?.debt?.otherName)
        assertNull(lineIn(owing(byAye = 500_00), owed = false))
    }

    /** Switched back on, the line would nag about a debt already put away. */
    @Test
    fun `a switch that is off forgets no not now`() = runTest {
        val owed = owing(byAye = 500_00)
        putAway(owed)
        lineIn(owed, owed = false)

        assertNull(debtIn(owed))
    }

    private suspend fun lineIn(snapshot: SharedSnapshot, owe: Boolean = true, owed: Boolean = true): DebtOnToday? =
        debtOnToday(snapshot)(flowOf(0), owe, owed).first()

    private suspend fun debtIn(snapshot: SharedSnapshot): Pair<String, Long>? =
        lineIn(snapshot)?.debt?.let { it.otherName to it.amount.toMinorUnits() }

    private suspend fun putAway(snapshot: SharedSnapshot) = debtOnToday(snapshot).notNow(assertNotNull(lineIn(snapshot)).debt)

    private fun debtOnToday(snapshot: SharedSnapshot) = DebtOnTodayUseCase(
        observeSnapshot = ObserveSharedSnapshotUseCase(RecordingSharedRepository(snapshot)),
        choices = ObserveAppChoicesUseCase(settings),
        settings = settings,
        asks = asks,
        clock = clock,
        work = Dispatchers.Unconfined,
    )

    /** What I owe each of them in Flat 12 and what each owes me, in satang, written on day zero. */
    private fun owing(aye: Long = 0, ko: Long = 0, byAye: Long = 0, byKo: Long = 0) = SharedSnapshot(
        groups = listOf(
            SharedGroup(
                id = "flat",
                name = "Flat 12",
                type = GroupType.Flat,
                icon = "home",
                simplifyDebts = false,
                createdAtEpochMillis = 0,
                meMemberId = "me",
                members = listOf("me" to "Min", "aye" to "Aye", "ko" to "Ko").map { (id, name) -> Member(id = id, groupId = "flat", name = name, personId = null) },
            ),
        ),
        people = emptyList(),
        expenseVersions = listOf(Triple("aye", "me", aye), Triple("ko", "me", ko), Triple("me", "aye", byAye), Triple("me", "ko", byKo))
            .filter { (_, _, satang) -> satang > 0 }
            .map { (payer, sharer, satang) -> paidFor(payer, sharer, Satang.ofMinorUnits(satang)) },
        payments = emptyList(),
        links = emptyMap(),
    )

    private fun ayePaidMe(amount: Satang, at: Long) = SharedPayment(
        id = "pay",
        groupId = "flat",
        fromMemberId = "aye",
        toMemberId = "me",
        amount = amount,
        method = PaymentMethod.PromptPay,
        occurredAtEpochMillis = at,
        authorMemberId = "me",
        createdAtEpochMillis = at,
    )

    private fun paidFor(payer: String, sharer: String, amount: Satang) = SharedExpense(
        id = "$payer-for-$sharer",
        versionId = "$payer-for-$sharer-v1",
        version = 1,
        groupId = "flat",
        description = "Dinner",
        occurredAtEpochMillis = 0,
        categoryId = null,
        subCategoryId = null,
        note = null,
        currency = "THB",
        amountMinor = amount.toMinorUnits(),
        rate = null,
        satang = amount,
        payerMemberId = payer,
        splitMode = SplitMode.Equally,
        shares = listOf(Share(sharer, 1, amount.toMinorUnits(), amount)),
        authorMemberId = payer,
        createdAtEpochMillis = 0,
        removed = false,
    )
}
