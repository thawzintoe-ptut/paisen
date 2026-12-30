package com.ptut.expense.agent

import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

class AgentInboxTest {

    @Test
    fun theTilesAskRunsOutAfterAMinute() {
        val asked = Instant.parse("2026-12-26T05:00:00Z")
        val ask = ProposedAction.SayExpense(asked)

        assertTrue(ask.isWanted(asked + 40.seconds))
        assertFalse(ask.isWanted(asked + 5.minutes))
        assertFalse(ask.isWanted(asked - 5.minutes))
    }

    @Test
    fun aDeleteNobodyOpenedRunsOutButOneTheyTappedDoesNot() {
        val said = Instant.parse("2026-12-26T05:00:00Z")
        val delete = ProposedAction.DeleteTransaction("coffee", asks = true)
        val coffee = ProposedAction.AddTransaction(memo = "coffee")

        assertTrue(AgentInbox.Waiting(delete, id = 1, saidAt = said).isWanted(said + 9.minutes))
        assertFalse(AgentInbox.Waiting(delete, id = 1, saidAt = said).isWanted(said + 11.minutes))
        assertTrue(AgentInbox.Waiting(delete, id = 1).isWanted(said + 11.minutes))
        assertTrue(AgentInbox.Waiting(coffee, id = 1, saidAt = said).isWanted(said + 11.minutes))
    }

    private val opened = mutableListOf<String>()

    @AfterTest
    fun empty() = repeat(3) { open() }

    @Test
    fun whatWaitedIsToldOnceItIsOpened() {
        AgentInbox.offer(ProposedAction.AddTransaction(memo = "coffee")) { opened += "coffee" }
        assertEquals(emptyList(), opened)

        open()
        open()

        assertEquals(listOf("coffee"), opened)
    }

    @Test
    fun whatANewerOneReplacedIsNeverOpened() {
        AgentInbox.offer(ProposedAction.AddTransaction(memo = "coffee")) { opened += "coffee" }
        AgentInbox.offer(ProposedAction.AddTransaction(memo = "taxi")) { opened += "taxi" }

        open()

        assertEquals(listOf("taxi"), opened)
    }

    @Test
    fun oneThatArrivesWhileAnotherIsOpeningStillWaits() {
        AgentInbox.offer(ProposedAction.AddTransaction(memo = "coffee")) { opened += "coffee" }
        val opening = assertNotNull(AgentInbox.pending.value.firstOrNull())
        AgentInbox.offer(ProposedAction.AddTransaction(memo = "taxi")) { opened += "taxi" }

        AgentInbox.consume(opening)
        assertEquals(listOf("coffee"), opened)

        open()
        assertEquals(listOf("coffee", "taxi"), opened)
    }

    @Test
    fun everySheetGeminiLeftOpensInItsTurn() {
        leave(1, "coffee")
        leave(2, "taxi")

        repeat(3) { open() }

        assertEquals(listOf("coffee", "taxi"), opened)
    }

    /** Read from the phone each time the app comes back, so one still waiting is left again. */
    @Test
    fun oneLeftAgainKeepsItsPlaceAndOpensOnce() {
        leave(1, "coffee")
        leave(2, "taxi")
        leave(1, "coffee")

        repeat(3) { open() }

        assertEquals(listOf("coffee", "taxi"), opened)
    }

    @Test
    fun whatThePersonAsksForOpensBeforeWhatGeminiLeft() {
        leave(1, "coffee")
        AgentInbox.offer(ProposedAction.ScanSlips) { opened += "slips" }

        repeat(2) { open() }

        assertEquals(listOf("slips", "coffee"), opened)
    }

    @Test
    fun aTappedNotificationOpensItsOwnSheetFirstAndOnce() {
        leave(1, "coffee")
        leave(2, "taxi")
        AgentInbox.offer(ProposedAction.AddTransaction(memo = "taxi"), id = 2) { opened += "taxi" }

        repeat(3) { open() }

        assertEquals(listOf("taxi", "coffee"), opened)
    }

    @Test
    fun twoAlikeAreStillTwo() {
        leave(1, "coffee")
        leave(2, "coffee")

        repeat(3) { open() }

        assertEquals(listOf("coffee", "coffee"), opened)
    }

    @Test
    fun aSheetOpenedTheNextDayKeepsTheDayItWasSaid() {
        val lateEvening = Instant.parse("2026-12-26T16:50:00Z")

        assertNull(lateEvening.whenAnEarlierDay(now = lateEvening + 5.minutes))
        assertEquals(lateEvening.toEpochMilliseconds(), lateEvening.whenAnEarlierDay(now = lateEvening + 15.minutes))
    }

    private fun leave(id: Int, memo: String) = AgentInbox.leave(id, ProposedAction.AddTransaction(memo = memo)) { opened += memo }

    private fun open() = AgentInbox.pending.value.firstOrNull()?.let(AgentInbox::consume) ?: Unit
}
