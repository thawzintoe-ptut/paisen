package com.ptut.expense

import android.app.PendingIntent
import android.content.Context
import com.ptut.expense.agent.AgentEntry
import com.ptut.expense.agent.AgentInbox
import com.ptut.expense.agent.SpokenExpense
import com.ptut.expense.agent.SpokenGroupExpense
import com.ptut.expense.di.ledgerOpened
import com.ptut.expense.domain.agent.SaveSpokenExpenseUseCase
import com.ptut.expense.domain.agent.SpokenExpenseResult
import com.ptut.expense.domain.agent.SpokenUndo
import com.ptut.expense.domain.agent.UndoSpokenExpenseUseCase
import com.ptut.expense.domain.formatCompact
import com.ptut.expense.domain.usage.UsageSource
import com.ptut.expense.locale.AppText
import com.ptut.expense.locale.appLockCopy
import com.ptut.expense.locale.recoveryCopy
import com.ptut.expense.platform.notify.notificationsAllowed
import com.ptut.expense.platform.work.cancelSpokenNotice
import com.ptut.expense.platform.work.filedUnder
import com.ptut.expense.platform.work.inForeground
import com.ptut.expense.platform.work.postGroupUnfinished
import com.ptut.expense.platform.work.postSpokenSaved
import com.ptut.expense.platform.work.postSpokenUnfinished
import com.ptut.expense.ui.ToastMessage
import com.ptut.expense.ui.ToastMessages
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import org.koin.core.Koin
import org.koin.core.context.GlobalContext

/** What Gemini hears back. [sheet] opens the filled sheet; null once saved, or when the open app already shows it. */
class SpokenReply(val saved: Boolean, val message: String, val sheet: PendingIntent?)

/**
 * #213: what Gemini's AppFunctions call, from the debug service in `androidApp`. The Android twin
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
            when {
                result.repeated -> Unit

                inForeground() -> {
                    cancelSpokenNotice(result.noticeId)
                    koin.toastSaved(message, result.transactionId)
                }

                else -> postSpokenSaved(result)
            }
            SpokenReply(saved = true, message, sheet = null)
        }

        is SpokenExpenseResult.NeedsSheet -> SpokenReply(saved = false, AppText.copy.add.spokenNotSaved, offerSheet(spoken, result))
    }
}

/** The app on screen opens the sheet itself, after one already open, so the notification stays until then. */
private fun Context.offerSheet(spoken: SpokenExpense, result: SpokenExpenseResult.NeedsSheet): PendingIntent? {
    val onScreen = inForeground()
    if (onScreen && result.repeated) return null
    val app = applicationContext
    val sheet = app.postSpokenUnfinished(spoken, result.action, result.noticeId)
    // With no notification allowed, the app shows it the next time it is opened.
    if (onScreen || !notificationsAllowed()) AgentInbox.offer(result.action) { app.cancelSpokenNotice(result.noticeId) }
    return sheet.takeUnless { onScreen }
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

/** Leaves the action in `AgentInbox`; the shell opens the sheet that saves it, or asks who the bill is with when no group has that name. */
suspend fun Context.receiveAddSharedExpense(spoken: SpokenGroupExpense): SpokenReply = withContext(NonCancellable) {
    val action = entry()?.sharedExpense(spoken)?.copy(source = UsageSource.GeminiSheet)
        ?: return@withContext SpokenReply(saved = false, recoveryCopy().title, openApp())
    val app = applicationContext
    val notice = app.postGroupUnfinished(spoken, action)
    AgentInbox.offer(action) { app.cancelSpokenNotice(notice) }
    SpokenReply(saved = false, AppText.copy.add.spokenNotSaved, openApp())
}

/** [period] is `today`, `week` or `month`; the answer is the amount the way a sentence shows it, `฿1,250`, or why there is none. */
suspend fun spentIn(period: String): String {
    val entry = entry() ?: return recoveryCopy().title
    return entry.spent(period)?.formatCompact() ?: appLockCopy().spendingHidden
}

/** Null when Room refused the ledger file, which the app then opens on its recovery screen for. */
private fun entry(): AgentEntry? = GlobalContext.get().let { if (it.ledgerOpened()) it.get() else null }

private const val OPEN_APP_REQUEST = 1440
