package com.ptut.expense.agent

import java.util.UUID

/** One sentence said aloud. Android also tells its listener when an older sentence was cut off, a moment too late. */
internal class SpokenOnce(private val onOver: () -> Unit) {
    val id: String = UUID.randomUUID().toString()

    fun isOver(utteranceId: String?) {
        if (utteranceId == id) onOver()
    }
}
