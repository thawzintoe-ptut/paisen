package com.ptut.expense.shared

import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.formatCompact
import com.ptut.expense.domain.shared.ReminderWords
import com.ptut.expense.domain.shared.SharedGroup
import com.ptut.expense.domain.shared.moneyFormat
import com.ptut.expense.locale.AppText
import com.ptut.expense.locale.appLockCopy

/** #182: "Rent repeats tomorrow", in the language the app is in when the reminders are planned. */
class RepeatReminderWords(private val hidesDetails: () -> Boolean) : ReminderWords {
    override fun title(description: String): String =
        if (hidesDetails()) appLockCopy().repeatTomorrow else AppText.copy.shared.repeat.reminderTitle(description)

    override fun body(amount: Satang, group: SharedGroup): String =
        if (hidesDetails()) "" else AppText.copy.shared.repeat.reminderBody(amount.formatCompact(group.moneyFormat()), group.name)
}
