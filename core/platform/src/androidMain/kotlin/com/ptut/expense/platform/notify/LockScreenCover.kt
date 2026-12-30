package com.ptut.expense.platform.notify

import android.content.Context
import androidx.core.app.NotificationCompat

/**
 * Amounts and names wait for the phone to unlock: the lock screen shows [title] alone, which must name neither.
 * Every notice takes this, App lock or not; with App lock on, the notice itself names neither as well.
 */
fun NotificationCompat.Builder.hideDetailsWhenLocked(context: Context, channel: String, title: String): NotificationCompat.Builder =
    setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setPublicVersion(
        NotificationCompat.Builder(context, channel).setSmallIcon(context.applicationInfo.icon).setContentTitle(title).build(),
    )
