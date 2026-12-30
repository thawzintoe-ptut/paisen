package com.ptut.expense.importer

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** A slip shared in by hand that waits in To check with nothing read. [inThai]: a K PLUS slip saved in Thai. */
data class UnreadSlip(val slipId: String, val inThai: Boolean)

/** The share can land before the shell is on screen, so the offer to type the slip in waits here for it. */
object UnreadSlips {
    private val pending = MutableStateFlow<UnreadSlip?>(null)
    val pendingSlip: StateFlow<UnreadSlip?> = pending.asStateFlow()

    fun offer(slip: UnreadSlip) {
        pending.value = slip
    }

    fun consume() {
        pending.value = null
    }
}
