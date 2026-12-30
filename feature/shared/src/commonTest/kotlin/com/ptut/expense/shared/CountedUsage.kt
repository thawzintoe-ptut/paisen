package com.ptut.expense.shared

import com.ptut.expense.domain.usage.UsageEvent
import com.ptut.expense.domain.usage.UsageFlag
import com.ptut.expense.domain.usage.UsageKey
import com.ptut.expense.domain.usage.UsageLog
import com.ptut.expense.domain.usage.UsageValue

/** Every count sent, with the values it went out with. */
internal class CountedUsage : UsageLog {
    val events = mutableListOf<Pair<UsageEvent, Map<UsageKey, UsageValue>>>()

    override fun log(event: UsageEvent, flags: Map<UsageFlag, Boolean>) = log(event, emptyMap(), flags)

    override fun log(event: UsageEvent, values: Map<UsageKey, UsageValue>, flags: Map<UsageFlag, Boolean>) {
        events += event to values
    }
}
