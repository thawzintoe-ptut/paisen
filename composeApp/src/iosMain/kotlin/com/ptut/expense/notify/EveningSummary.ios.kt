package com.ptut.expense.notify

import com.ptut.expense.data.local.PtutDatabaseContext
import com.ptut.expense.domain.HomeTime
import com.ptut.expense.home.summaryLater
import com.ptut.expense.platform.notify.ReminderKind
import com.ptut.expense.platform.notify.ReminderPlan
import com.ptut.expense.platform.notify.repeatReminders
import kotlinx.datetime.toLocalDateTime

/**
 * #142 on iOS: nothing runs at the time, so a week of summaries is set ahead with words that point
 * to the app. Each open sets them again, which is also how an open after 18:00 skips today.
 */
actual fun eveningSummarySchedule(context: PtutDatabaseContext): EveningSummarySchedule {
    val reminders = repeatReminders(context, ReminderKind.Evening)
    return EveningSummarySchedule { times ->
        reminders.replaceAll(
            times.map { at ->
                val day = at.toLocalDateTime(HomeTime).date
                val words = summaryLater(day)
                ReminderPlan(id = "summary-$day", title = words.title, body = words.body, atEpochMillis = at.toEpochMilliseconds())
            },
        )
    }
}
