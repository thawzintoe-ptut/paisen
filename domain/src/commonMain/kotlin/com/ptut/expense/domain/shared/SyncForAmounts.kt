package com.ptut.expense.domain.shared

import com.ptut.expense.sync.SyncHealth
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/** How long an ask or a payment waits for the group before it goes on with the amounts it has. */
val ASK_SYNC_WAIT = 5.seconds

/** How long the screen may take to show what a finished sync brought. */
val ASK_SETTLE = 300.milliseconds

private val SIGNED_OUT = setOf(SyncHealth.SignedOut, SyncHealth.EndingElsewhere)

/** Syncs the group before money is asked for or paid. True when the amounts on screen are then the ones everybody sees. */
suspend fun syncForAmounts(groupId: String, observeSyncStatus: ObserveSyncStatusUseCase, syncGroupNow: SyncGroupNowUseCase): Boolean {
    val status = observeSyncStatus(groupId)
    if (status.first().health == SyncHealth.Local) return true
    // Signed out, a sync has nothing to fail at and brings nothing down.
    if (!syncGroupNow(groupId) || status.first().health in SIGNED_OUT) return false
    delay(ASK_SETTLE)
    return true
}

/** [syncForAmounts] for a screen outside the groups, as Check slip before it records a payment. */
class SyncForAmountsUseCase(private val sync: suspend (groupId: String) -> Boolean = { true }) {
    constructor(observeSyncStatus: ObserveSyncStatusUseCase, syncGroupNow: SyncGroupNowUseCase) : this({ groupId ->
        syncForAmounts(groupId, observeSyncStatus, syncGroupNow)
    })

    suspend operator fun invoke(groupId: String): Boolean = sync(groupId)
}
