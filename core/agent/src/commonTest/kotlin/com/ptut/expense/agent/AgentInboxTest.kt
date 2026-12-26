package com.ptut.expense.agent

import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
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

    private val opened = mutableListOf<String>()

    @AfterTest
    fun empty() = open()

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
        val opening = assertNotNull(AgentInbox.pending.value)
        AgentInbox.offer(ProposedAction.AddTransaction(memo = "taxi")) { opened += "taxi" }

        AgentInbox.consume(opening)
        assertEquals(listOf("coffee"), opened)

        open()
        assertEquals(listOf("coffee", "taxi"), opened)
    }

    private fun open() = AgentInbox.pending.value?.let(AgentInbox::consume) ?: Unit
}
