package com.ptut.expense.agent

import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

class AgentInboxTest {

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
