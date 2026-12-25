package com.ptut.expense.platform.work

import android.app.ActivityManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.ptut.expense.domain.Category
import com.ptut.expense.domain.usage.UsageEvent
import com.ptut.expense.domain.usage.UsageKey
import com.ptut.expense.domain.usage.UsageLog
import com.ptut.expense.domain.usage.UsageNotice
import com.ptut.expense.home.TodayLink
import com.ptut.expense.home.TodayLinks
import com.ptut.expense.importer.ImportSummary
import com.ptut.expense.locale.AppText
import com.ptut.expense.notify.SlipNotice
import com.ptut.expense.notify.filedNotice
import com.ptut.expense.notify.toCheckNotice
import com.ptut.expense.platform.notify.notificationsAllowed
import org.koin.mp.KoinPlatform

/**
 * #141: after a background run, one quiet notification for what was filed and one for what waits
 * in To check. With the app open the toast on Today already says it, so nothing is posted then.
 */
internal fun Context.postSlipNotices(summary: ImportSummary, categories: List<Category>, waiting: Int) {
    if (!notificationsAllowed() || inForeground()) return
    val manager = getSystemService(NotificationManager::class.java)
    manager.createNotificationChannel(NotificationChannel(CHANNEL, AppText.copy.slips.noticeChannel, NotificationManager.IMPORTANCE_LOW))
    summary.filedNotice(categories)?.let { post(FILED_ID, it, UsageNotice.Filed, fix = it.fixId) }
    summary.toCheckNotice(waiting)?.let { post(TO_CHECK_ID, it, UsageNotice.ToCheck, check = true) }
}

/** Fix, Check or the body, as a launch of the app carrying where to open. */
fun receiveSlipNotice(intent: Intent) {
    UsageNotice.entries.firstOrNull { it.wire == intent.getStringExtra(EXTRA_KIND) }?.let { kind ->
        usageLog().log(UsageEvent.NoticeOpened, mapOf(UsageKey.Kind to kind))
    }
    when (intent.getStringExtra(EXTRA_OPEN)) {
        OPEN_FIX -> intent.getStringExtra(EXTRA_TRANSACTION)?.let { TodayLinks.offer(TodayLink.Edit(it)) }
        OPEN_CHECK -> TodayLinks.offer(TodayLink.Review)
        OPEN_TODAY -> TodayLinks.offer(TodayLink.Today)
    }
}

private fun Context.post(id: Int, notice: SlipNotice, kind: UsageNotice, fix: String? = null, check: Boolean = false) {
    val text = AppText.copy.slips
    val builder = NotificationCompat.Builder(this, CHANNEL)
        .setSmallIcon(applicationInfo.icon)
        .setContentTitle(notice.title)
        .setContentText(notice.body)
        .setContentIntent(open(OPEN_TODAY, id, kind))
        .setAutoCancel(true)
        .hideDetailsWhenLocked(this, CHANNEL, notice.title)
    fix?.let { builder.addAction(0, text.noticeFix, open(OPEN_FIX, id + 1, UsageNotice.Fix, it)) }
    if (check) builder.addAction(0, text.noticeCheck, open(OPEN_CHECK, id + 1, UsageNotice.ToCheck))
    @Suppress("MissingPermission")
    NotificationManagerCompat.from(this).notify(id, builder.build())
    usageLog().log(UsageEvent.NoticeShown, mapOf(UsageKey.Kind to kind))
}

internal fun Context.open(where: String, requestCode: Int, kind: UsageNotice, transactionId: String? = null): PendingIntent? =
    packageManager.getLaunchIntentForPackage(packageName)?.let { launch ->
        launch.putExtra(EXTRA_OPEN, where).putExtra(EXTRA_TRANSACTION, transactionId).putExtra(EXTRA_KIND, kind.wire)
        PendingIntent.getActivity(this, requestCode, launch, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

/**
 * Amounts and shop names wait for the phone to unlock: the lock screen shows [title] alone, which
 * names no money. App lock promises the same privacy, and a notification must not break it.
 */
internal fun NotificationCompat.Builder.hideDetailsWhenLocked(context: Context, channel: String, title: String): NotificationCompat.Builder =
    setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setPublicVersion(
        NotificationCompat.Builder(context, channel).setSmallIcon(context.applicationInfo.icon).setContentTitle(title).build(),
    )

/** #142: a tap that opens Today, for the evening summary too. */
internal fun Context.openTodayIntent(requestCode: Int, kind: UsageNotice): PendingIntent? = open(OPEN_TODAY, requestCode, kind)

/** Null in a graph without sync, as in the iOS UI tests; then nothing is counted. */
internal fun usageLog(): UsageLog = KoinPlatform.getKoinOrNull()?.getOrNull<UsageLog>() ?: UsageLog.None

internal fun inForeground(): Boolean =
    ActivityManager.RunningAppProcessInfo().also(ActivityManager::getMyMemoryState).importance <=
        ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND

private const val CHANNEL = "slips"
private const val FILED_ID = 1410
private const val TO_CHECK_ID = 1420
private const val EXTRA_OPEN = "slip-notice-open"
private const val EXTRA_TRANSACTION = "slip-notice-transaction"
internal const val EXTRA_KIND = "slip-notice-kind"
internal const val OPEN_FIX = "fix"
private const val OPEN_CHECK = "check"
private const val OPEN_TODAY = "today"
