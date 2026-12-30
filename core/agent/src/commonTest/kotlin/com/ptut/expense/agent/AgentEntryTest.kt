package com.ptut.expense.agent

import com.ptut.expense.domain.Direction
import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.Transaction
import com.ptut.expense.domain.ledger.FakeLedger
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Clock
import kotlin.time.Instant

class AgentEntryTest {

    private val noon = Instant.parse("2026-12-25T05:00:00Z")
    private var appLock = false

    private val entry = AgentEntry(
        normaliser = NormaliserSource { null },
        reader = AgentReader(FakeLedger(listOf(lunch())), clock = At(noon)),
        categories = { emptyList() },
        subCategories = { emptyList() },
        groups = { emptyList() },
        hidesTotals = { appLock },
    )

    @Test
    fun theTotalIsAnsweredWhileAppLockIsOff() = runTest {
        assertEquals(Satang.ofMinorUnits(8_500), entry.spent("today"))
    }

    @Test
    fun noTotalLeavesTheAppWhileAppLockIsOnAndTheSwitchIsReadEachTime() = runTest {
        appLock = true
        assertNull(entry.spent("today"))
        assertNull(entry.spent("month"))

        appLock = false
        assertEquals(Satang.ofMinorUnits(8_500), entry.spent("today"))
    }

    private fun lunch() = Transaction(
        id = "lunch",
        amount = Satang.ofMinorUnits(8_500),
        direction = Direction.Expense,
        categoryId = "food",
        counterparty = "Cafe",
        occurredAtEpochMillis = noon.toEpochMilliseconds(),
    )

    private class At(private val instant: Instant) : Clock {
        override fun now(): Instant = instant
    }
}
