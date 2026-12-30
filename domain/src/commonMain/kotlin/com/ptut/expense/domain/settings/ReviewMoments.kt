package com.ptut.expense.domain.settings

import com.ptut.expense.domain.HomeTime
import com.ptut.expense.domain.usage.UsageEvent
import com.ptut.expense.domain.usage.UsageLog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days

/** #149: a review ask waiting for the shell, which holds the screen the dialog needs. */
object ReviewAsks {
    private val pending = MutableStateFlow(false)
    val due: StateFlow<Boolean> = pending.asStateFlow()

    fun offer() {
        pending.value = true
    }

    fun consume() {
        pending.value = false
    }
}

/**
 * #149: asks for a store review only after a good moment — Today opened on seven days, a group
 * settled up, or a slip that put money in a jar. Never on the first day, and at most once in 90 days.
 */
class ReviewMomentsUseCase(
    private val settings: AppSettings,
    private val usage: UsageLog = UsageLog.None,
    private val clock: Clock = Clock.System,
) {
    fun todayOpened() {
        settings.recordOpenDay(clock.now().toLocalDateTime(HomeTime).date.toString())
        if (settings.choices.value.reviewOpenDays >= OPEN_DAYS) goodMoment()
    }

    fun goodMoment() {
        val choices = settings.choices.value
        val now = clock.now().toEpochMilliseconds()
        if (choices.reviewOpenDays < MIN_OPEN_DAYS) return
        if (choices.reviewAskedAt != 0L && now - choices.reviewAskedAt < ASK_GAP.inWholeMilliseconds) return
        settings.markReviewAsked(now)
        usage.log(UsageEvent.ReviewAsked)
        ReviewAsks.offer()
    }
}

private const val OPEN_DAYS = 7

/** Two days of opens means this is not the first day. */
private const val MIN_OPEN_DAYS = 2
private val ASK_GAP = 90.days
