package com.ptut.expense.nav

import com.ptut.expense.agent.ProposedAction
import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.usage.UsageSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ProposedGroupExpenseTest {

    private val dinner = ProposedAction.AddGroupExpense(
        groupId = "couple",
        amount = Satang.ofMinorUnits(45_000),
        description = "dinner",
        amountDigits = 2,
        source = UsageSource.GeminiSheet,
    )
    private val coffee = ProposedAction.AddTransaction(memo = "coffee", source = UsageSource.GeminiSheet)

    @Test
    fun whatGeminiSendsWaitsForAnOpenSheet() {
        assertTrue(dinner.waitsFor(sheetOpen = true, openBill = null))
        assertTrue(coffee.waitsFor(sheetOpen = true, openBill = null))
        assertFalse(dinner.waitsFor(sheetOpen = false, openBill = null))
        assertFalse(coffee.waitsFor(sheetOpen = false, openBill = null))
    }

    @Test
    fun aGroupExpenseWaitsForAnotherOneNotSavedYet() {
        val lunch = PtutRoute.AddSharedExpense("couple", amount = "120.00", description = "lunch")

        assertTrue(dinner.waitsFor(sheetOpen = false, openBill = lunch))
        assertTrue(dinner.copy(groupId = null).waitsFor(sheetOpen = false, openBill = lunch))
        assertFalse(coffee.waitsFor(sheetOpen = false, openBill = lunch))
    }

    @Test
    fun theSameGroupExpenseAskedAgainDoesNotWaitToOpenTwice() {
        assertFalse(dinner.waitsFor(sheetOpen = false, openBill = dinner.toBill()))
    }

    /** "Yesterday" takes the time it was said, which is later the second time. */
    @Test
    fun oneFromYesterdayAskedAgainAMinuteLaterIsTheSame() {
        val open = dinner.copy(occurredAtEpochMillis = YESTERDAY).toBill()
        val aMinuteLater = dinner.copy(occurredAtEpochMillis = YESTERDAY + 60_000)
        val aDayLater = dinner.copy(occurredAtEpochMillis = YESTERDAY + 86_400_000)

        assertTrue(open.isSameAs(aMinuteLater.toBill()))
        assertFalse(aMinuteLater.waitsFor(sheetOpen = false, openBill = open))
        assertFalse(open.isSameAs(aDayLater.toBill()))
        assertTrue(aDayLater.waitsFor(sheetOpen = false, openBill = open))
        assertFalse(open.isSameAs(dinner.toBill()))
    }

    @Test
    fun whatThePersonAsksInTheAppOrThroughSiriNeverWaits() {
        assertFalse(dinner.copy(source = null).waitsFor(sheetOpen = true, openBill = PtutRoute.AddSharedExpense("couple")))
        assertFalse(coffee.copy(source = null).waitsFor(sheetOpen = true, openBill = null))
    }

    @Test
    fun aBillKeepsItsDay() {
        assertEquals(YESTERDAY.toString(), dinner.copy(occurredAtEpochMillis = YESTERDAY).toBill().occurredAt)
    }

    @Test
    fun aBillWithNoGroupKeepsItsAmountAndItsMoney() {
        val bill = dinner.copy(groupId = null).toBill()

        assertEquals("450.00", bill.amount)
        assertEquals("THB", bill.currency)
        assertEquals(null, dinner.toBill().currency)
    }

    @Test
    fun aBillSaidInDollarsOpensInDollars() {
        assertEquals("USD", dinner.copy(currency = "USD").toBill().currency)
        assertEquals("USD", dinner.copy(groupId = null, currency = "USD").toBill().currency)
        assertFalse(dinner.toBill().isSameAs(dinner.copy(currency = "USD").toBill()))
    }

    private companion object {
        /** 25 December 2025, 12:00 in Bangkok. */
        const val YESTERDAY = 1_766_638_800_000
    }
}
