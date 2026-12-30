package com.ptut.expense.nav

import com.ptut.expense.agent.AgentInbox
import com.ptut.expense.agent.ProposedAction
import com.ptut.expense.domain.Satang
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant

class ProposedChangeTest {

    private val change = ProposedAction.EditTransaction("coffee", amount = Satang.ofMinorUnits(7_000), memo = "with Mai", occurredAtEpochMillis = 5)
    private val delete = ProposedAction.DeleteTransaction("coffee", asks = true)
    private val find = ProposedAction.FindInHistory("coffee")

    @Test
    fun eachOpensTheScreenThatFinishesIt() {
        assertEquals(PtutRoute.EditTransaction("coffee", amount = "70.00", memo = "with Mai", occurredAt = "5"), change.toRoute())
        assertEquals(PtutRoute.TransactionDetail("coffee", asksToDelete = true), delete.toRoute())
        assertEquals(PtutRoute.Ledger(search = "coffee"), find.toRoute())
    }

    @Test
    fun whatGeminiAsksWaitsForAFormNotFinishedYet() {
        val bill = PtutRoute.AddSharedExpense("couple", amount = "120.00")
        val taxi = PtutRoute.EditTransaction("taxi")

        listOf(change, delete, find).forEach { action ->
            assertFalse(action.fromGemini().waitsFor(sheetOpen = false, openBill = null, openRecord = null))
            assertTrue(action.fromGemini().waitsFor(sheetOpen = true, openBill = null, openRecord = null))
            assertTrue(action.fromGemini().waitsFor(sheetOpen = false, openBill = bill, openRecord = null))
            assertTrue(action.fromGemini().waitsFor(sheetOpen = false, openBill = null, openRecord = taxi))
        }
    }

    @Test
    fun theSameAskSentAgainDoesNotWaitToOpenTwice() {
        assertFalse(change.fromGemini().waitsFor(sheetOpen = false, openBill = null, openRecord = change.toRoute()))
        assertFalse(delete.fromGemini().waitsFor(sheetOpen = false, openBill = null, openRecord = delete.toRoute()))
        assertTrue(delete.fromGemini().waitsFor(sheetOpen = false, openBill = null, openRecord = change.toRoute()))
    }

    /** Quick add's own sheet is open when it hands one over, so waiting for it would never end. */
    @Test
    fun aDeleteTypedInQuickAddDoesNotWait() {
        val typed = AgentInbox.Waiting(ProposedAction.DeleteTransaction("coffee"), id = null) {}

        assertFalse(typed.waitsFor(sheetOpen = true, openBill = null, openRecord = null))
        assertEquals(PtutRoute.TransactionDetail("coffee"), ProposedAction.DeleteTransaction("coffee").toRoute())
    }

    @Test
    fun anExpenseKeptFromThePanelTakesNoFormsPlace() {
        val noodles = ProposedAction.AddTransaction(categoryId = "food", memo = "noodles")
        val kept = AgentInbox.Waiting(noodles, id = 1, saidAt = Instant.fromEpochMilliseconds(5)) {}

        assertFalse(kept.waitsFor(sheetOpen = false, openBill = null, openRecord = null))
        assertTrue(kept.waitsFor(sheetOpen = true, openBill = null, openRecord = null))
        assertTrue(kept.waitsFor(sheetOpen = false, openBill = PtutRoute.AddSharedExpense("couple", amount = "120.00"), openRecord = null))
        assertTrue(kept.waitsFor(sheetOpen = false, openBill = null, openRecord = change.toRoute()))
    }

    /** From a notification or the panel's own button. */
    @Test
    fun anExpenseThePersonTappedForDoesNotWait() {
        val tapped = AgentInbox.Waiting(ProposedAction.AddTransaction(memo = "noodles"), id = 1) {}

        assertFalse(tapped.waitsFor(sheetOpen = true, openBill = null, openRecord = change.toRoute()))
    }

    private fun ProposedAction.fromGemini() = AgentInbox.Waiting(this, id = 1) {}
}
