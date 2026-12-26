package com.ptut.expense.agent

import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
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
    fun empty() = AgentInbox.consume()

    @Test
    fun whatWaitedIsToldOnceItIsOpened() {
        AgentInbox.offer(ProposedAction.AddTransaction(memo = "coffee")) { opened += "coffee" }
        assertEquals(emptyList(), opened)

        AgentInbox.consume()
        AgentInbox.consume()

        assertEquals(listOf("coffee"), opened)
    }

    @Test
    fun whatANewerOneReplacedIsNeverOpened() {
        AgentInbox.offer(ProposedAction.AddTransaction(memo = "coffee")) { opened += "coffee" }
        AgentInbox.offer(ProposedAction.AddTransaction(memo = "taxi")) { opened += "taxi" }

        AgentInbox.consume()

        assertEquals(listOf("taxi"), opened)
    }
}
