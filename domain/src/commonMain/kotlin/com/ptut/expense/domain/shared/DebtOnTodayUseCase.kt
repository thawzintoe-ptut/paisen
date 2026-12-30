package com.ptut.expense.domain.shared

import com.ptut.expense.domain.settings.AppSettings
import com.ptut.expense.domain.settings.DEBT_NOT_NOW
import com.ptut.expense.domain.settings.ObserveAppChoicesUseCase
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days

/** [askedDaysAgo] is null when I never asked, or when the debt was paid off since. */
data class DebtOnToday(val debt: StandingDebt, val askedDaysAgo: Int? = null)

/** The one debt Today mentions: my largest to pay that has stood for days, or else the largest owed to me. */
class DebtOnTodayUseCase(
    private val observeSnapshot: ObserveSharedSnapshotUseCase,
    private val choices: ObserveAppChoicesUseCase,
    private val settings: AppSettings,
    private val asks: PaymentAsksUseCase,
    private val clock: Clock = Clock.System,
    private val work: CoroutineDispatcher = Dispatchers.Default,
) {
    /**
     * [owe] and [owed] switch on money I owe and money owed to me. The clock is read again on each
     * of [ticks], since the days can pass with the app open.
     */
    operator fun invoke(ticks: Flow<Int>, owe: Boolean, owed: Boolean): Flow<DebtOnToday?> {
        // Null until the groups are read, or every debt put away would look paid.
        val standing = combine(observeSnapshot(), asks(), ticks) { snapshot, asked, _ -> if (snapshot.read) snapshot.standing(asked) else null }
            .distinctUntilChanged().flowOn(work).onEach { debts -> debts?.let(::forgetGone) }
        val putAway = choices().map { it.play.seenTips }.distinctUntilChanged()
        return combine(standing, putAway) { debts, tips ->
            // Put away, the largest hides the smaller ones too: one quiet line, not a list to work through.
            fun List<Standing>.largest() = firstOrNull()?.takeUnless { it.line.debt.key in tips }?.line
            val (toMe, mine) = debts.orEmpty().partition { it.line.debt.owedToMe }
            mine.takeIf { owe }?.largest() ?: toMe.takeIf { owed }?.filterNot { it.resting }?.largest()
        }.distinctUntilChanged()
    }

    /** Hides [debt] until its amount changes or it is paid off. */
    fun notNow(debt: StandingDebt) {
        val play = settings.choices.value.play
        settings.setPlay(play.copy(seenTips = play.seenTips + debt.key))
    }

    /** [resting] is an ask so new that saying it again would only push me to ask twice. */
    private data class Standing(val line: DebtOnToday, val resting: Boolean)

    private fun SharedSnapshot.standing(asked: Map<Pair<String, String>, PaymentAsk>): List<Standing> {
        val now = clock.now().toEpochMilliseconds()
        return standingDebts(now).map { debt ->
            val ask = asked[debt.groupId to debt.fromMemberId]?.takeIf { debt.owedToMe && askStands(debt.groupId, debt.fromMemberId, it.atEpochMillis) }
            Standing(DebtOnToday(debt, ask?.daysAgo), resting = ask != null && now - ask.atEpochMillis < RESTS_AFTER_ASK)
        }
    }

    /** Next month's rent is the same amount again, and a Not now on the last one is not about it. */
    private fun forgetGone(standing: List<Standing>) {
        val keys = standing.mapTo(mutableSetOf()) { it.line.debt.key }
        val play = settings.choices.value.play
        val kept = play.seenTips.filterTo(mutableSetOf()) { !it.startsWith(DEBT_NOT_NOW) || it in keys }
        if (kept != play.seenTips) settings.setPlay(play.copy(seenTips = kept))
    }

    private val StandingDebt.key: String
        get() = "$DEBT_NOT_NOW$groupId|${if (owedToMe) "from:$fromMemberId" else toMemberId}|${amount.toMinorUnits()}"

    private companion object {
        val RESTS_AFTER_ASK: Long = 3.days.inWholeMilliseconds
    }
}
