package com.ptut.expense.agent

import com.ptut.expense.domain.Direction
import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.usage.UsageSource
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/** What a sentence asked for: one [AgentTool] with its arguments, every id already checked (#205). */
sealed interface ToolCall {
    val tool: AgentTool
}

/** A read tool. It runs at once and changes nothing. */
sealed interface ReadCall : ToolCall {
    data class SpendSummary(val window: SpendWindow) : ReadCall {
        override val tool: AgentTool get() = AgentTool.SpendSummary
    }

    data class FindTransactions(
        val text: String? = null,
        val categoryId: String? = null,
        val window: SpendWindow? = null,
    ) : ReadCall {
        override val tool: AgentTool get() = AgentTool.FindTransactions
    }
}

/**
 * What the shell opens, through [AgentInbox]. Nothing here is ever written by the agent: each one
 * fills the sheet a person would have used by hand, and that sheet's own Save is what stores it. Only [SayExpense]
 * may do without that tap, when the sentence is clear.
 */
sealed interface ProposedAction {

    /**
     * The quick settings tile: the Add sheet with its mic on. The ask runs out, so an app unlocked later does not
     * start to listen on its own.
     */
    data class SayExpense(val askedAt: Instant) : ProposedAction {
        fun isWanted(now: Instant): Boolean = now - askedAt in Duration.ZERO..WAITS_FOR

        private companion object {
            val WAITS_FOR = 1.minutes
        }
    }

    /** Every field may be missing. The Add sheet opens with what was read and asks for the rest. */
    data class AddTransaction(
        val amount: Satang? = null,
        val direction: Direction = Direction.Expense,
        val categoryId: String? = null,
        /** Under [categoryId] only, and only when the words named one of the reader's own (#111). */
        val subCategoryId: String? = null,
        val memo: String? = null,
        val occurredAtEpochMillis: Long? = null,
        /** Who filled the sheet, for its usage count. Null when it was the person. */
        val source: UsageSource? = null,
    ) : ProposedAction, ToolCall {
        override val tool: AgentTool get() = AgentTool.AddTransaction
    }

    /** Opens the row's Edit screen: the category is changed and saved there. */
    data class Recategorise(val transactionId: String, val categoryId: String) : ProposedAction, ToolCall {
        override val tool: AgentTool get() = AgentTool.Recategorise
    }

    /** About a row already saved. Left by Gemini it runs out, so an old delete question does not come up by itself. */
    sealed interface AboutSaved : ProposedAction {
        companion object {
            val WAITS_FOR = 10.minutes
        }
    }

    /** Opens the row's Edit screen with these filled in. What is null stays as the row has it. */
    data class EditTransaction(
        val transactionId: String,
        val amount: Satang? = null,
        val categoryId: String? = null,
        val subCategoryId: String? = null,
        val memo: String? = null,
        val occurredAtEpochMillis: Long? = null,
    ) : AboutSaved

    /** Opens History, for the person to pick the row when the words fit none or more than one. Null searches for nothing. */
    data class FindInHistory(val search: String?) : AboutSaved

    /**
     * Opens the row's record. FR-21: a delete is confirmed on the record's own screen and nowhere else.
     * [asks] opens it with that question already up.
     */
    data class DeleteTransaction(val transactionId: String, val asks: Boolean = false) : AboutSaved, ToolCall {
        override val tool: AgentTool get() = AgentTool.DeleteTransaction
    }

    /** [groupId] is null when no group matched; the shell then opens Shared to pick one. */
    data class AddGroupExpense(
        val groupId: String?,
        val amount: Satang? = null,
        val description: String? = null,
        /** #48: the decimals [amount] was read with, the group's own, so the sheet types it back the same way. */
        val amountDigits: Int? = null,
        /** The code [amount] was said in, when the group counts in another one. */
        val currency: String? = null,
        val occurredAtEpochMillis: Long? = null,
        /** Set when an assistant filled the sheet, which then waits for one already open. */
        val source: UsageSource? = null,
    ) : ProposedAction, ToolCall {
        override val tool: AgentTool get() = AgentTool.AddGroupExpense
    }

    /** Without both members the shell opens the group, where Who pays whom names them. */
    data class RecordPayment(
        val groupId: String,
        val fromMemberId: String? = null,
        val toMemberId: String? = null,
    ) : ProposedAction, ToolCall {
        override val tool: AgentTool get() = AgentTool.RecordPayment
    }

    data class AddRepeat(val groupId: String) : ProposedAction, ToolCall {
        override val tool: AgentTool get() = AgentTool.AddRepeat
    }

    /** The Android icon's "Scan slips" (#206): read the watched folders now and open what needs a look. Not a tool. */
    data object ScanSlips : ProposedAction
}

/** The periods a person names out loud. Every one is counted on Bangkok's calendar (FR-19). */
enum class SpendWindow { Today, Week, Month }
