package com.ptut.expense.add

import com.ptut.expense.agent.SpendWindow
import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.agent.QuickAnswer
import com.ptut.expense.domain.formatCompact
import com.ptut.expense.locale.AppText

/** The answer to a question, for the Add sheet to draw and the talking panel to say too. [money] writes the amount. */
internal fun QuickAnswer.words(money: (Satang) -> String = { it.formatCompact() }): String = when (this) {
    is QuickAnswer.Spent -> window.spentLine(money(amount))
    is QuickAnswer.Found -> AppText.copy.add.rowsMatch(count)
}

private fun SpendWindow.spentLine(amount: String): String = when (this) {
    SpendWindow.Today -> AppText.copy.add.spentToday(amount)
    SpendWindow.Week -> AppText.copy.add.spentThisWeek(amount)
    SpendWindow.Month -> AppText.copy.add.spentThisMonth(amount)
}
