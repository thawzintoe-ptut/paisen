package com.ptut.expense.domain.shared

import com.ptut.expense.domain.HomeTime
import com.ptut.expense.domain.dateIn
import com.ptut.expense.domain.play.homeDays
import com.ptut.expense.domain.settings.AppSettings
import com.ptut.expense.domain.settings.ObserveAppChoicesUseCase
import com.ptut.expense.domain.settings.PAYMENT_ASKED
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlin.time.Clock

/** [daysAgo] counts home days, so an ask just before midnight was yesterday just after it. */
data class PaymentAsk(val atEpochMillis: Long, val daysAgo: Int)

/** Who I asked to pay me back, and when. Kept on this phone only: nobody in the group sees it. */
class PaymentAsksUseCase(
    private val choices: ObserveAppChoicesUseCase,
    private val settings: AppSettings,
    private val clock: Clock = Clock.System,
) {
    /** My last ask, by group id and member id. */
    operator fun invoke(): Flow<Map<Pair<String, String>, PaymentAsk>> =
        combine(choices().map { it.play.seenTips }.distinctUntilChanged(), homeDays(clock)) { tips, today -> tips.mapNotNull { readAsk(it, today) }.toMap() }
            .distinctUntilChanged()

    fun asked(groupId: String, fromMemberId: String) {
        val key = "$PAYMENT_ASKED$groupId|$fromMemberId|"
        val play = settings.choices.value.play
        settings.setPlay(play.copy(seenTips = play.seenTips.filterNot { it.startsWith(key) }.toSet() + "$key${clock.now().toEpochMilliseconds()}"))
    }

    /** Null for an ask from a day that has not come: the phone's date was wrong then, and would hold the line back for as long. */
    private fun readAsk(tip: String, today: LocalDate): Pair<Pair<String, String>, PaymentAsk>? {
        if (!tip.startsWith(PAYMENT_ASKED)) return null
        val parts = tip.removePrefix(PAYMENT_ASKED).split('|')
        val at = parts.getOrNull(2)?.toLongOrNull() ?: return null
        val daysAgo = at.dateIn(HomeTime).daysUntil(today).takeIf { it >= 0 } ?: return null
        return (parts[0] to parts[1]) to PaymentAsk(at, daysAgo)
    }
}
