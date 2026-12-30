package com.ptut.expense.notify

import com.ptut.expense.domain.Category
import com.ptut.expense.domain.QueuedSlip
import com.ptut.expense.domain.ReviewReason
import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.formatCompact
import com.ptut.expense.importer.ImportSummary
import com.ptut.expense.locale.AppText
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.seconds

/** #141: one notification about a run. [body] is null when App lock hides it, or the title says it all. [fixId] is the one slip a Fix opens; null for several. */
data class SlipNotice(val title: String, val body: String?, val fixId: String? = null)

/** What a run filed: one slip by name, several as a count and a total; null when it filed none. [hideDetails] keeps the title alone. */
fun ImportSummary.filedNotice(categories: List<Category>, hideDetails: Boolean): SlipNotice? {
    val text = AppText.copy.slips
    val one = filedSlips.singleOrNull()
    return when {
        filedSlips.isEmpty() -> null

        one != null -> SlipNotice(
            title = text.noticeOneTitle,
            body = listOfNotNull(one.amount.formatCompact(), one.counterparty.trim(), categories.firstOrNull { it.id == one.categoryId }?.name)
                .joinToString(" · ")
                .takeUnless { hideDetails },
            fixId = one.transactionId,
        )

        else -> SlipNotice(
            title = text.noticeManyTitle(filedSlips.size),
            body = text.noticeManyBody(filedSlips.fold(Satang(0L)) { sum, slip -> sum + slip.amount }.formatCompact()).takeUnless { hideDetails },
        )
    }
}

/**
 * After a run that queued slips, how many wait in To check in all; null when it queued none. The
 * notice replaces the last one, so it counts what waits, not only this run's. With [newKinds] waiting it
 * says no more than the count: those never file themselves.
 */
fun ImportSummary.toCheckNotice(waiting: Int = queued, newKinds: Boolean = false): SlipNotice? =
    waiting.coerceAtLeast(queued).takeIf { queued > 0 }
        ?.let { SlipNotice(AppText.copy.slips.noticeToCheckTitle(it), AppText.copy.slips.noticeToCheckBody.takeUnless { newKinds }) }

/**
 * [toCheckNotice] from the list itself. A process the system just started has it empty until the database answers, so
 * this waits for it to hold as many as this run queued. Never seen, they still count, and the notice promises nothing about them.
 */
suspend fun ImportSummary.toCheckNotice(queue: Flow<List<QueuedSlip>>): SlipNotice? {
    if (queued == 0) return null
    val waiting = withTimeoutOrNull(QUEUE_WAIT) { queue.first { it.size >= queued } } ?: return toCheckNotice(newKinds = true)
    return toCheckNotice(waiting.size, newKinds = newKinds > 0 || waiting.any { it.reason == ReviewReason.NewKind })
}

private val QUEUE_WAIT = 3.seconds
