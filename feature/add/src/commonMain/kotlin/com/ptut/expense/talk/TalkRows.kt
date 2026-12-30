package com.ptut.expense.talk

import com.ptut.expense.agent.ProposedAction
import com.ptut.expense.domain.Category
import com.ptut.expense.domain.HomeTime
import com.ptut.expense.domain.Separators
import com.ptut.expense.domain.SubCategory
import com.ptut.expense.domain.Transaction
import com.ptut.expense.domain.dateIn
import com.ptut.expense.domain.dayLabel
import com.ptut.expense.domain.formatCompact
import com.ptut.expense.locale.AppText
import com.ptut.expense.ui.displayName
import com.ptut.expense.ui.filedAs
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.minus
import kotlin.time.Instant

/** Names the rows the panel asks about, as every list in the app names them. */
internal class TalkRows(private val categories: List<Category>, private val subCategories: List<SubCategory>, private val now: Instant) {

    fun row(row: Transaction): TalkRowUiModel = changed(row, row)

    /** What a change does to a row: "฿88 → ฿70". */
    fun changed(before: Transaction, after: Transaction) = TalkRowUiModel(
        id = after.id,
        name = name(after),
        detail = listOf(
            change(day(before.occurredAtEpochMillis), day(after.occurredAtEpochMillis)),
            change(before.filedAs(categories, subCategories), after.filedAs(categories, subCategories)),
        ).joinToString(Separators.DOT),
        amount = change(before.amount.formatCompact(), after.amount.formatCompact()),
    )

    /** A row not saved yet, under the category it would go to. */
    fun unsaved(row: ProposedAction.AddTransaction, category: Category) = TalkRowUiModel(
        id = "",
        name = row.memo ?: category.name,
        detail = listOf(day(row.occurredAtEpochMillis), category.name).joinToString(Separators.DOT),
        amount = row.amount?.formatCompact().orEmpty(),
    )

    fun name(row: Transaction): String = row.displayName(categories, subCategories)

    private fun change(before: String, after: String): String = if (before == after) after else "$before → $after"

    private fun day(epochMillis: Long?): String {
        val today = now.toEpochMilliseconds().dateIn(HomeTime)
        return when (val day = epochMillis?.dateIn(HomeTime) ?: today) {
            today -> AppText.copy.common.today
            today.minus(1, DateTimeUnit.DAY) -> AppText.copy.common.yesterday
            else -> day.dayLabel()
        }
    }
}
