package com.ptut.expense

import android.app.PendingIntent
import android.content.Context
import com.ptut.expense.agent.AgentEntry
import com.ptut.expense.agent.AgentInbox
import com.ptut.expense.agent.ProposedAction
import com.ptut.expense.agent.SpokenExpense
import com.ptut.expense.agent.SpokenGroupExpense
import com.ptut.expense.agent.finishSheet
import com.ptut.expense.agent.openScanSlipsIntent
import com.ptut.expense.di.ledgerOpened
import com.ptut.expense.domain.agent.SaveSpokenExpenseUseCase
import com.ptut.expense.domain.agent.SpokenExpenseResult
import com.ptut.expense.domain.agent.SpokenUndo
import com.ptut.expense.domain.agent.UndoSpokenExpenseUseCase
import com.ptut.expense.domain.formatCompact
import com.ptut.expense.domain.usage.UsageSource
import com.ptut.expense.locale.AppText
import com.ptut.expense.locale.recoveryCopy
import com.ptut.expense.platform.work.filedUnder
import com.ptut.expense.platform.work.inForeground
import com.ptut.expense.platform.work.postAboutSaved
import com.ptut.expense.platform.work.postGroupUnfinished
import com.ptut.expense.platform.work.postSpokenSaved
import com.ptut.expense.platform.work.postSpokenUnfinished
import com.ptut.expense.ui.ToastMessage
import com.ptut.expense.ui.ToastMessages
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import org.koin.core.Koin
import org.koin.core.context.GlobalContext
import kotlin.time.Clock

/** What Gemini hears back. [sheet] opens the filled sheet; null once saved, or when the open app already shows it. */
class SpokenReply(val saved: Boolean, val message: String, val sheet: PendingIntent?)

/**
 * #213: what Gemini's AppFunctions call, from the service in `androidApp`. The Android twin
 * of `AgentIntents.kt` on iOS. `androidApp` carries no Koin, so it reaches the graph through here,
 * the way [receiveSharedSlip] does.
 *
 * A clear expense is saved here; anything else waits in a filled sheet. Not cancelled halfway: Gemini may stop waiting
 * once the row is written, and the person still has to be told.
 */
suspend fun Context.addSpokenExpense(spoken: SpokenExpense): SpokenReply = withContext(NonCancellable) {
    val koin = GlobalContext.get()
    if (!koin.ledgerOpened()) return@withContext SpokenReply(saved = false, recoveryCopy().title, openApp())
    when (val result = koin.get<SaveSpokenExpenseUseCase>()(spoken)) {
        is SpokenExpenseResult.Saved -> {
            val message = AppText.copy.add.saved(result.amount.formatCompact(), result.filedUnder())
            if (!result.repeated) {
                finishSheet(result.noticeId)
                if (inForeground()) koin.toastSaved(message, result.transactionId) else postSpokenSaved(result)
            }
            SpokenReply(saved = true, message, sheet = null)
        }

        is SpokenExpenseResult.NeedsSheet -> SpokenReply(
            saved = false,
            AppText.copy.add.spokenNotSaved,
            // Said again to the open app, which already has the sheet.
            if (result.repeated && inForeground()) null else offerSheet(result.noticeId, result.action, postSpokenUnfinished(spoken, result.action, result.noticeId)),
        )
    }
}

/** The app on screen opens the sheet itself, after one already open. Any other time [sheet] does, for whoever asked. */
private fun Context.offerSheet(id: Int, action: ProposedAction, sheet: PendingIntent?): PendingIntent? {
    // Looked at last: an app opened while the sheet was being kept has not read it.
    if (!inForeground()) return sheet
    val app = applicationContext
    AgentInbox.leave(id, action, saidAt = Clock.System.now()) { app.finishSheet(id) }
    return null
}

private suspend fun Koin.toastSaved(message: String, transactionId: String) {
    val toasts = get<ToastMessages>()
    val undo = get<UndoSpokenExpenseUseCase>()
    // A row changed since is not taken out, and the toast says the Undo was not done.
    toasts.show(ToastMessage(message, action = toasts.undo { check(undo(transactionId) != SpokenUndo.Changed) }))
}

private fun Context.openApp(): PendingIntent? = packageManager.getLaunchIntentForPackage(packageName)?.let {
    PendingIntent.getActivity(this, OPEN_APP_REQUEST, it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
}

/** The sheet that opens saves it, or asks who the bill is with when no group has that name. The words are its id: asked again, it replaces itself. */
suspend fun Context.receiveAddSharedExpense(spoken: SpokenGroupExpense): SpokenReply = withContext(NonCancellable) {
    val action = entry()?.sharedExpense(spoken)?.copy(source = UsageSource.GeminiSheet)
        ?: return@withContext SpokenReply(saved = false, recoveryCopy().title, openApp())
    val id = spoken.hashCode()
    SpokenReply(saved = false, AppText.copy.add.spokenNotSaved, offerSheet(id, action, postGroupUnfinished(spoken, action, id)))
}

/** Opens the Edit screen with [to] filled in. Only its Save changes the expense. */
suspend fun Context.editSavedExpense(which: SpokenExpense, to: SpokenExpense): SpokenReply {
    val said = listOf(which.inWords(), to.inWords()).filter(String::isNotEmpty).joinToString(" → ")
    return askAboutSaved(AppText.copy.add.spokenCheck, said, id = ("edit" to which to to).hashCode()) { changeExpense(which, to) }
}

/** Opens the expense with the question the app always asks before a delete. */
suspend fun Context.askToDeleteExpense(which: SpokenExpense): SpokenReply =
    askAboutSaved(AppText.copy.record.deletePurchase, which.inWords(), id = ("delete" to which).hashCode()) { deleteExpense(which) }

/** The answer is the same whether the expense was found or not, so Gemini learns nothing about the ledger from it. */
private suspend fun Context.askAboutSaved(title: String, said: String, id: Int, read: suspend AgentEntry.() -> ProposedAction.AboutSaved): SpokenReply =
    withContext(NonCancellable) {
        val action = entry()?.read() ?: return@withContext SpokenReply(saved = false, recoveryCopy().title, openApp())
        SpokenReply(saved = false, AppText.copy.add.spokenNotChanged, offerSheet(id, action, postAboutSaved(title, said, action, id)))
    }

private fun SpokenExpense.inWords(): String =
    listOf(category, note, listOfNotNull(amount, currency).joinToString(" "), day).filterNot(String?::isNullOrBlank).joinToString(" · ")

/** The screen the icon's Scan slips shortcut opens. The scan starts there, so Gemini alone starts nothing. */
fun Context.scanSlipsScreen(): PendingIntent? = openScanSlipsIntent()?.let {
    PendingIntent.getActivity(this, SCAN_SLIPS_REQUEST, it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
}

/** Null when Room refused the ledger file, which the app then opens on its recovery screen for. */
private fun entry(): AgentEntry? = GlobalContext.get().let { if (it.ledgerOpened()) it.get() else null }

private const val OPEN_APP_REQUEST = 1440
private const val SCAN_SLIPS_REQUEST = 1442
