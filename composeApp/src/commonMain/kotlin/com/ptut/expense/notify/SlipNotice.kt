package com.ptut.expense.notify

import com.ptut.expense.domain.Category
import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.formatCompact
import com.ptut.expense.importer.ImportSummary
import com.ptut.expense.locale.AppText

/** #141: one notification about a run. [body] is null when App lock hides it. [fixId] is the one slip a Fix opens; null for several. */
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
 * notice replaces the last one, so it counts what waits, not only this run's.
 */
fun ImportSummary.toCheckNotice(waiting: Int = queued): SlipNotice? =
    waiting.coerceAtLeast(queued).takeIf { queued > 0 }?.let { SlipNotice(AppText.copy.slips.noticeToCheckTitle(it), AppText.copy.slips.noticeToCheckBody) }
