package com.ptut.expense.agent

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/**
 * #205: one action waiting for the shell to open, the shape `sync/InviteLinks` gave invite links.
 * Siri, a Shortcut or the Android icon can start the app before anything has drawn, so the action
 * waits here until the graph is ready. A newer one replaces an older one nobody opened, whose
 * `onOpened` then never runs.
 */
object AgentInbox {
    class Waiting(val action: ProposedAction, val onOpened: () -> Unit)

    private val waiting = MutableStateFlow<Waiting?>(null)
    val pending: StateFlow<Waiting?> = waiting

    fun offer(action: ProposedAction, onOpened: () -> Unit = {}) {
        waiting.value = Waiting(action, onOpened)
    }

    /** Only what was [taken] goes: one that came in since still waits, unless it asks for the same thing again. */
    fun consume(taken: Waiting) {
        waiting.update { now -> now?.takeUnless { it.action == taken.action } }
        taken.onOpened()
    }
}
