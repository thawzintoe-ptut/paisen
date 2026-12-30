package com.ptut.expense.agent

import com.ptut.expense.domain.HomeTime
import com.ptut.expense.domain.dateIn
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlin.time.Duration
import kotlin.time.Instant

/**
 * #205: what waits for the shell to open, the shape `sync/InviteLinks` gave invite links.
 * Siri, a Shortcut or the Android icon can start the app before anything has drawn, so the action
 * waits here until the graph is ready. Of what the person asks for, a newer one replaces an older one
 * nobody opened, whose `onOpened` then never runs. Sheets Gemini filled all wait, one behind another.
 */
object AgentInbox {
    /** [id] names a sheet Gemini filled, and is null for anything else. [saidAt] is null for one the person tapped. */
    class Waiting(val action: ProposedAction, val id: Int?, val saidAt: Instant? = null, val onOpened: () -> Unit = {}) {
        fun isWanted(now: Instant): Boolean =
            saidAt == null || action !is ProposedAction.AboutSaved || now - saidAt in Duration.ZERO..ProposedAction.AboutSaved.WAITS_FOR
    }

    private val waiting = MutableStateFlow(emptyList<Waiting>())

    /** In the order they open. */
    val pending: StateFlow<List<Waiting>> = waiting

    /** Asked for by the person just now, so it goes before what Gemini left. [id] is that of the notification tapped. */
    fun offer(action: ProposedAction, id: Int? = null, onOpened: () -> Unit = {}) = waiting.update { all ->
        listOf(Waiting(action, id, onOpened = onOpened)) + all.filter { it.id != null && it.id != id }
    }

    /** Filled by Gemini, to open after the ones before it. Left again under the same [id], it keeps its place. */
    fun leave(id: Int, action: ProposedAction, saidAt: Instant? = null, onOpened: () -> Unit) = waiting.update { all ->
        val sheet = Waiting(action, id, saidAt, onOpened)
        if (all.any { it.id == id }) all.map { if (it.id == id) sheet else it } else all + sheet
    }

    /** Only what was [taken] goes: one that came in since still waits, unless it asks for the same thing again. */
    fun consume(taken: Waiting) {
        waiting.update { all -> all.filterNot { it.id == taken.id && (it.id != null || it.action == taken.action) } }
        taken.onOpened()
    }
}

/** The time for a sheet filled at this moment that named no day. Null on the same day, when it still means now. */
fun Instant.whenAnEarlierDay(now: Instant): Long? =
    toEpochMilliseconds().takeIf { it.dateIn(HomeTime) < now.toEpochMilliseconds().dateIn(HomeTime) }
