package com.ptut.expense.domain.settings

/** #121: the morning recap and evening receipt by the clock. */
class SetMoodByTimeOfDayUseCase(private val settings: AppSettings) {
    operator fun invoke(on: Boolean) = settings.setMoodByTimeOfDay(on)
}

/** #123: the nav pill frosted over the list, or drawn solid. */
class SetTransparencyUseCase(private val settings: AppSettings) {
    operator fun invoke(on: Boolean) = settings.setTransparency(on)
}

/** #20: Monday's look back at last week on Today. */

/** #112: the Backup row's "Last copy" day, written when a backup file lands. */
class MarkExportedUseCase(private val settings: AppSettings) {
    operator fun invoke(day: String) = settings.markExported(day)
}

/** #115: the Share usage counts switch. */
class SetShareUsageUseCase(private val settings: AppSettings) {
    operator fun invoke(on: Boolean) = settings.setShareUsage(on)
}

class SetWeeklyCheckInUseCase(private val settings: AppSettings) {
    operator fun invoke(on: Boolean) = settings.setWeeklyCheckIn(on)
}

/** #141 */
class SetSlipNoticesUseCase(private val settings: AppSettings) {
    operator fun invoke(on: Boolean) = settings.setSlipNotices(on)
}

/** #142, #148: one switch for the evening summary and Sunday's recap. */
class SetEveningSummaryUseCase(private val settings: AppSettings) {
    operator fun invoke(on: Boolean) = settings.setEveningSummary(on)

    fun at(minutes: Int) = settings.setEveningSummaryMinutes(minutes)
}

/** #26: your name as slips print it; null or blank starts learning it again. */
class SetSlipOwnerUseCase(private val settings: AppSettings) {
    operator fun invoke(name: String?) = settings.setSlipOwner(name)
}

/**
 * #25: on only after the phone's own check passes, so a failed check cannot lock anyone out.
 * True once the lock is on.
 */
class EnableAppLockUseCase(private val settings: AppSettings) {
    suspend operator fun invoke(authenticate: suspend () -> Boolean): Boolean {
        if (!authenticate()) return false
        settings.setAppLock(true)
        return true
    }
}

/** Off only after the same check, or whoever holds the open phone could take the lock away. True once it is off. */
class DisableAppLockUseCase(private val settings: AppSettings) {
    suspend operator fun invoke(authenticate: suspend () -> Boolean): Boolean {
        if (!authenticate()) return false
        settings.setAppLock(false)
        return true
    }
}
