package com.ptut.expense.platform.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.ptut.expense.data.local.PtutDatabaseContext
import com.ptut.expense.locale.AppText
import com.ptut.expense.locale.appLockCopy
import kotlinx.coroutines.CompletableDeferred
import java.util.concurrent.TimeUnit

/** #182 on Android: one WorkManager job per repeat, posting a local notification when it runs. */
private class AndroidRepeatReminders(private val context: Context, private val kind: ReminderKind) : RepeatReminders {

    /** "repeat-reminder" for repeats, as before #83, so nothing scheduled by an older build is orphaned. */
    private val tag = "${kind.tag}$TAG_SUFFIX"

    override fun allowed(): Boolean = context.notificationsAllowed()

    override suspend fun replaceAll(plans: List<ReminderPlan>) {
        val work = WorkManager.getInstance(context)
        work.cancelAllWorkByTag(tag)
        val now = System.currentTimeMillis()
        plans.filter { it.atEpochMillis > now }.forEach { plan ->
            work.enqueueUniqueWork(
                "$tag-${plan.id}",
                ExistingWorkPolicy.REPLACE,
                OneTimeWorkRequestBuilder<RepeatReminderWorker>()
                    .setInitialDelay(plan.atEpochMillis - now, TimeUnit.MILLISECONDS)
                    .setInputData(workDataOf(KEY_ID to plan.id, KEY_TITLE to plan.title, KEY_BODY to plan.body, KEY_KIND to kind.name))
                    .addTag(tag)
                    .build(),
            )
        }
    }
}

/** Posts one reminder. WorkManager builds it by reflection, so everything it needs is in its input. */
class RepeatReminderWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {

    override suspend fun doWork(): Result {
        val context = applicationContext
        if (!context.notificationsAllowed()) return Result.success()
        val manager = context.getSystemService(NotificationManager::class.java)
        val kind = ReminderKind.entries.firstOrNull { it.name == inputData.getString(KEY_KIND) } ?: ReminderKind.Repeat
        val channel = if (kind == ReminderKind.Play) PLAY_CHANNEL else CHANNEL
        val channelName = if (kind == ReminderKind.Play) AppText.copy.play.reminder.channel else AppText.copy.folders.repeatsChannel
        manager.createNotificationChannel(NotificationChannel(channel, channelName, NotificationManager.IMPORTANCE_DEFAULT))
        val open = context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
            PendingIntent.getActivity(context, 0, it, PendingIntent.FLAG_IMMUTABLE)
        }
        val id = inputData.getString(KEY_ID).orEmpty()
        val title = inputData.getString(KEY_TITLE)
        val notification = NotificationCompat.Builder(context, channel)
            .setSmallIcon(context.applicationInfo.icon)
            .setContentTitle(title)
            .setContentText(inputData.getString(KEY_BODY))
            .setContentIntent(open)
            .setAutoCancel(true)
            // A repeat's own title names what it is for, "Rent repeats tomorrow".
            .hideDetailsWhenLocked(context, channel, if (kind == ReminderKind.Play) title.orEmpty() else appLockCopy().repeatTomorrow)
            .build()
        @Suppress("MissingPermission")
        NotificationManagerCompat.from(context).notify(id.hashCode(), notification)
        return Result.success()
    }
}

fun Context.notificationsAllowed(): Boolean {
    val granted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    return granted && NotificationManagerCompat.from(this).areNotificationsEnabled()
}

actual fun repeatReminders(context: PtutDatabaseContext, kind: ReminderKind): RepeatReminders = AndroidRepeatReminders(context.applicationContext, kind)

/** Android 13 and later ask; older versions only have the app-wide switch in system settings. */
@Composable
actual fun rememberNotificationAsk(): NotificationAsk {
    val context = LocalContext.current
    val pending = remember { arrayOfNulls<CompletableDeferred<Boolean>>(1) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        pending[0]?.complete(granted)
        pending[0] = null
    }
    return remember(context, launcher) {
        object : NotificationAsk {
            override suspend fun request(): Boolean {
                if (allowed()) return true
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false
                val answer = CompletableDeferred<Boolean>()
                pending[0] = answer
                launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
                return answer.await() && allowed()
            }

            override suspend fun allowed(): Boolean = context.notificationsAllowed()
        }
    }
}

private const val TAG_SUFFIX = "-reminder"
private const val CHANNEL = "repeats"
private const val PLAY_CHANNEL = "play"
private const val KEY_KIND = "kind"
private const val KEY_ID = "id"
private const val KEY_TITLE = "title"
private const val KEY_BODY = "body"
