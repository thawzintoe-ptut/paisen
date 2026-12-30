package com.ptut.expense.agent

import android.content.Context
import android.content.Intent
import com.ptut.expense.platform.work.cancelSpokenNotice
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * A sheet Gemini filled, or an expense left unsaved in the talking panel, kept on the phone until it opens: a
 * notification may be off, swiped away or gone with a restart. Stored as the intent a notification holds, so both are read the same way.
 */
internal fun Context.keepSheet(id: Int, sheet: Intent) {
    // Committed at once: Android may close the process right after Gemini has its answer.
    keptSheets().edit().putString(id.toString(), sheet.toUri(Intent.URI_INTENT_SCHEME)).commit()
}

/** Called each time the app comes to the front. The oldest opens first, and the rest after it. */
internal fun Context.offerKeptSheets() {
    val app = applicationContext
    keptSheets().all
        .mapNotNull { (id, uri) -> runCatching { id.toInt() to Intent.parseUri(uri as String, Intent.URI_INTENT_SCHEME) }.getOrNull() }
        .sortedBy { (_, sheet) -> sheet.saidAt() }
        .forEach { (id, sheet) -> sheet.filledSheet()?.let { app.offerKept(id, it, Instant.fromEpochMilliseconds(sheet.saidAt())) } }
}

/** One that ran out goes here, before it can take the place of the same one tapped just now. */
private fun Context.offerKept(id: Int, action: ProposedAction, saidAt: Instant) {
    val wanted = AgentInbox.Waiting(action, id, saidAt).isWanted(Clock.System.now())
    if (wanted) AgentInbox.leave(id, action, saidAt) { finishSheet(id) } else finishSheet(id)
}

/** The sheet is on screen, or its expense is saved after all: its notification and its kept copy both go. */
internal fun Context.finishSheet(id: Int) {
    cancelSpokenNotice(id)
    keptSheets().edit().remove(id.toString()).apply()
}

private fun Context.keptSheets() = getSharedPreferences(FILE, Context.MODE_PRIVATE)

private const val FILE = "gemini-sheets"
