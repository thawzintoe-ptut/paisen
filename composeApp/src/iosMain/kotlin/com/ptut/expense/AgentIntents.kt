package com.ptut.expense

import com.ptut.expense.agent.AgentEntry
import com.ptut.expense.di.ledgerOpened
import com.ptut.expense.domain.formatCompact
import com.ptut.expense.locale.recoveryCopy
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import org.koin.mp.KoinPlatform

/**
 * #206: what `AgentIntents.swift` calls. Siri and the Shortcuts app speak words, so each argument is
 * a String and Kotlin reads it; Swift never decides which category or group was meant.
 *
 * The two that open a sheet only leave it in `AgentInbox`, which the shell opens once it has drawn.
 */
private val intentScope = MainScope()

/** "Add expense": [amount] is the number Swift formatted with two decimals, or null. */
fun receiveAddExpense(amount: String?, category: String?, note: String?) {
    val entry = entry() ?: return
    intentScope.launch { entry.addExpense(amount, category, note) }
}

/** "Add shared expense": [group] is the name as spoken. */
fun receiveAddSharedExpense(group: String?, amount: String?, description: String?) {
    val entry = entry() ?: return
    intentScope.launch { entry.addSharedExpense(group, amount, description) }
}

/**
 * "How much did I spend": answered without opening the app. [period] is `today`, `week` or `month`;
 * [completion] gets the amount the way a sentence shows it, `฿1,250`. Swift writes the sentence
 * around it in the phone's language. Null when the ledger did not open: [ledgerUnopenedLine] says so.
 */
fun spendSummary(period: String, completion: (String?) -> Unit) {
    val entry = entry() ?: return completion(null)
    intentScope.launch { completion(entry.spent(period).formatCompact()) }
}

fun ledgerUnopenedLine(): String = recoveryCopy().title

/** Null when Room refused the ledger file: the app then opens on its recovery screen, with nothing to add to. */
private fun entry(): AgentEntry? {
    graphStarted
    val koin = KoinPlatform.getKoin()
    return if (koin.ledgerOpened()) koin.get() else null
}
