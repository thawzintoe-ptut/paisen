package com.ptut.expense.agent

import com.ptut.expense.domain.Category
import com.ptut.expense.domain.Direction
import com.ptut.expense.domain.Home
import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.SubCategory
import com.ptut.expense.domain.forDirection
import com.ptut.expense.domain.shared.Currencies
import com.ptut.expense.domain.shared.SharedGroup
import com.ptut.expense.domain.shared.moneyFormat
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * #206: what Siri and the Shortcuts app hand over. Their arguments are words, so
 * they go through the same normaliser and grammar a typed sentence does, and each one ends as a
 * [ProposedAction] in [AgentInbox]. Nothing saves here: the sheet that opens does, after Confirm.
 *
 * [categories], [subCategories], [groups] and [hidesTotals] are read on each call, because a Shortcut can run long
 * after launch.
 */
class AgentEntry(
    private val normaliser: NormaliserSource,
    private val reader: AgentReader,
    private val categories: () -> List<Category>,
    private val subCategories: () -> List<SubCategory>,
    private val groups: suspend () -> List<SharedGroup>,
    /** True while App lock is on: whoever holds the open phone could ask for the total. */
    private val hidesTotals: () -> Boolean,
    private val now: () -> Instant = Clock.System::now,
    private val grammar: CommandGrammar = CommandGrammar(),
) {

    /**
     * Siri's "Add expense": an amount as Swift formatted it, and a category and note as spoken. The
     * category word may name a sub-category, which brings its parent.
     */
    suspend fun addExpense(amount: String?, category: String?, note: String?) {
        val text = normaliser.get()
        val spending = categories().forDirection(Direction.Expense)
        val choice = category?.let(text::normalise)?.let { grammar.choiceIn(it, spending, subCategories()) }
        AgentInbox.offer(
            ProposedAction.AddTransaction(
                amount = amount?.let(grammar::amountOf),
                categoryId = choice?.category?.id,
                subCategoryId = choice?.subCategory?.id,
                memo = note?.let(text::normalise)?.ifEmpty { null },
            ),
        )
    }

    /** "Add shared expense": a group by its name, which Siri hears as words, not as an id. */
    suspend fun addSharedExpense(group: String?, amount: String?, description: String?) =
        AgentInbox.offer(sharedExpense(SpokenGroupExpense(group, amount, description)))

    /** The same, only read: Gemini's needs its notification up before the sheet can open and take it down. */
    suspend fun sharedExpense(spoken: SpokenGroupExpense): ProposedAction.AddGroupExpense {
        val text = normaliser.get()
        val name = spoken.group?.let(text::normalise).orEmpty()
        val all = groups()
        val match = all.firstOrNull { it.name.equals(name, ignoreCase = true) }
            ?: all.firstOrNull { name.isNotEmpty() && it.name.contains(name, ignoreCase = true) }
        val own = match?.moneyFormat() ?: Home.money
        val money = Currencies.all.firstOrNull { it.code.equals(spoken.currency?.trim(), ignoreCase = true) }?.toHomeMoney() ?: own
        val amount = grammar.saidAmount(spoken.amount, spoken.currency, money, text)
        val at = now()
        return ProposedAction.AddGroupExpense(
            groupId = match?.id,
            amount = amount,
            description = spoken.description?.let(text::normalise)?.ifEmpty { null },
            amountDigits = money.digits,
            currency = money.code.takeIf { amount != null && it != own.code },
            occurredAtEpochMillis = grammar.saidDay(spoken.day, text, at)?.asRowTime(at),
        )
    }

    /**
     * "How much did I spend": answered in place, read only, with no sheet. [period] is what Siri and Gemini say:
     * `today`, `week` or `month`, and anything else is today. Null while App lock hides it.
     */
    suspend fun spent(period: String): Satang? =
        if (hidesTotals()) null else reader.spent(SpendWindow.entries.firstOrNull { it.name.equals(period, ignoreCase = true) } ?: SpendWindow.Today)
}
