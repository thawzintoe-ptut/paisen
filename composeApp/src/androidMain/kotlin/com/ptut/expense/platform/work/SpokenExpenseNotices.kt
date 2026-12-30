package com.ptut.expense.platform.work

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.ptut.expense.agent.ProposedAction
import com.ptut.expense.agent.SpokenExpense
import com.ptut.expense.agent.SpokenGroupExpense
import com.ptut.expense.agent.keepSheet
import com.ptut.expense.agent.openFilledSheetIntent
import com.ptut.expense.agent.openSavedIntent
import com.ptut.expense.di.ledgerOpened
import com.ptut.expense.domain.agent.SpokenExpenseResult
import com.ptut.expense.domain.agent.SpokenUndo
import com.ptut.expense.domain.agent.UndoSpokenExpenseUseCase
import com.ptut.expense.domain.dayLabel
import com.ptut.expense.domain.formatCompact
import com.ptut.expense.domain.runSuspendCatching
import com.ptut.expense.domain.usage.UsageEvent
import com.ptut.expense.domain.usage.UsageKey
import com.ptut.expense.domain.usage.UsageNotice
import com.ptut.expense.locale.AppText
import com.ptut.expense.platform.notify.hideDetailsWhenLocked
import com.ptut.expense.platform.notify.notificationsAllowed
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.koin.core.context.GlobalContext
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

/** A row Gemini saved while the app was not on screen: what it was, a tap that opens it, and Undo. */
internal fun Context.postSpokenSaved(saved: SpokenExpenseResult.Saved) {
    if (!notificationsAllowed()) return
    val id = saved.noticeId
    val undo = Intent(this, SpokenExpenseUndoReceiver::class.java)
        .putExtra(EXTRA_ROW, saved.transactionId)
        .putExtra(EXTRA_NOTICE, id)
    val onUndo = PendingIntent.getBroadcast(this, id, undo, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    val body = "${saved.amount.formatCompact()} · ${saved.filedUnder()}".takeUnless { appLockIsOn() }
    show(id, savedNotice(id, saved.transactionId, body).addAction(0, AppText.copy.common.undo, onUndo))
    usageLog().log(UsageEvent.NoticeShown, mapOf(UsageKey.Kind to UsageNotice.Gemini))
}

/** The category, and the day when it is not today, so a day heard wrong is seen. */
internal fun SpokenExpenseResult.Saved.filedUnder(): String = listOfNotNull(categoryName, day?.dayLabel()).joinToString(" · ")

/**
 * An expense nobody saved yet, kept where a closed app cannot lose it. The intent returned opens the same sheet for
 * whoever asked, notifications or not. The notification goes once the sheet is on screen, however it was opened.
 */
internal fun Context.postSpokenUnfinished(spoken: SpokenExpense, action: ProposedAction.AddTransaction, id: Int): PendingIntent? =
    postUnfinished(id, openFilledSheetIntent(action)?.putExtra(EXTRA_NOTICE, id), spoken.asSaid(action))

/** The same for a group expense, in the person's own words. */
internal fun Context.postGroupUnfinished(spoken: SpokenGroupExpense, action: ProposedAction.AddGroupExpense, id: Int): PendingIntent? {
    val money = listOfNotNull(spoken.amount, spoken.currency).joinToString(" ")
    val said = listOf(money, spoken.description, spoken.group).filterNot(String?::isNullOrBlank).joinToString(" · ")
    return postUnfinished(id, openFilledSheetIntent(action)?.putExtra(EXTRA_NOTICE, id), said)
}

/** A change or a delete nobody confirmed yet. It leaves by itself, so an old question is not answered by mistake. */
internal fun Context.postAboutSaved(title: String, said: String, action: ProposedAction.AboutSaved, id: Int): PendingIntent? =
    postUnfinished(id, openSavedIntent(action)?.putExtra(EXTRA_NOTICE, id), said, title, stays = ProposedAction.AboutSaved.WAITS_FOR)

private fun Context.postUnfinished(
    id: Int,
    sheet: Intent?,
    said: String,
    title: String = AppText.copy.add.spokenFinish,
    stays: Duration? = null,
): PendingIntent? {
    sheet?.putExtra(EXTRA_KIND, UsageNotice.Gemini.wire) ?: return null
    val open = PendingIntent.getActivity(this, id, sheet, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    keepSheet(id, sheet)
    if (notificationsAllowed()) {
        // Not auto-cancelled: Android groups several of these, and a tap on the group would clear them all unopened.
        val unfinished = notice(title, said.takeUnless { appLockIsOn() }, open)
        stays?.let { unfinished.setTimeoutAfter(it.inWholeMilliseconds) }
        show(id, unfinished)
        // With the app open the sheet usually takes it down before it is seen.
        if (!inForeground()) usageLog().log(UsageEvent.NoticeShown, mapOf(UsageKey.Kind to UsageNotice.Gemini))
    }
    return open
}

/** What was read, and the person's own words for what was not: "1.5k · coffee", "60 USD · coffee". */
private fun SpokenExpense.asSaid(action: ProposedAction.AddTransaction): String {
    val money = action.amount?.formatCompact() ?: listOfNotNull(amount, currency).joinToString(" ")
    return listOfNotNull(money, action.memo ?: category).filter(String::isNotBlank).joinToString(" · ")
}

internal fun Context.cancelSpokenNotice(id: Int) = NotificationManagerCompat.from(this).cancel(TAG, id)

/** Null when [this] did not come from a "finish this" notification. */
internal fun Intent.spokenNoticeId(): Int? = if (hasExtra(EXTRA_NOTICE)) getIntExtra(EXTRA_NOTICE, 0) else null

/** Undo on a saved notice. It never opens the app: from Android 12 on, a receiver may not. */
class SpokenExpenseUndoReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val row = intent.getStringExtra(EXTRA_ROW) ?: return
        val id = intent.getIntExtra(EXTRA_NOTICE, 0)
        val running = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                context.undoSpoken(row, id)
            } finally {
                running.finish()
            }
        }
    }
}

private suspend fun Context.undoSpoken(row: String, id: Int) {
    val koin = GlobalContext.get()
    usageLog().log(UsageEvent.NoticeOpened, mapOf(UsageKey.Kind to UsageNotice.Gemini))
    val undone = if (koin.ledgerOpened()) runSuspendCatching { koin.get<UndoSpokenExpenseUseCase>()(row) }.getOrNull() else null
    when (undone) {
        SpokenUndo.Removed, SpokenUndo.Gone -> cancelSpokenNotice(id)
        SpokenUndo.Changed -> show(id, savedNotice(id, row, AppText.copy.add.spokenChanged))
        null -> show(id, savedNotice(id, row, AppText.copy.common.notDone))
    }
}

private fun Context.savedNotice(id: Int, row: String, body: String?): NotificationCompat.Builder =
    notice(AppText.copy.add.spokenSaved, body, open(OPEN_FIX, id, UsageNotice.Gemini, row)).setAutoCancel(true).setTimeoutAfter(SAVED_STAYS.inWholeMilliseconds)

private fun Context.notice(title: String, body: String?, onTap: PendingIntent?): NotificationCompat.Builder {
    getSystemService(NotificationManager::class.java)
        .createNotificationChannel(NotificationChannel(CHANNEL, AppText.copy.add.spokenChannel, NotificationManager.IMPORTANCE_LOW))
    return NotificationCompat.Builder(this, CHANNEL)
        .setSmallIcon(applicationInfo.icon)
        .setContentTitle(title)
        .setContentText(body)
        .setContentIntent(onTap)
        .hideDetailsWhenLocked(this, CHANNEL, title)
}

@Suppress("MissingPermission")
private fun Context.show(id: Int, notice: NotificationCompat.Builder) = NotificationManagerCompat.from(this).notify(TAG, id, notice.build())

private const val CHANNEL = "gemini"
private const val TAG = "gemini"
private const val EXTRA_ROW = "spoken-row"
private const val EXTRA_NOTICE = "spoken-notice"
private val SAVED_STAYS = 10.minutes
