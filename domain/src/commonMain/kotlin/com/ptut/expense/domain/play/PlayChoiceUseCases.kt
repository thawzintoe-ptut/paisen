package com.ptut.expense.domain.play

import com.ptut.expense.domain.settings.AppSettings
import com.ptut.expense.domain.settings.FIRST_FIND_SEEN
import com.ptut.expense.domain.settings.ObserveAppChoicesUseCase
import com.ptut.expense.domain.settings.PlayChoices
import com.ptut.expense.domain.settings.THAI_SLIPS_SEEN
import com.ptut.expense.domain.today.GetHomeTodayUseCase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import kotlin.time.Clock

/** #83: p22's switches as they change. */
class ObservePlayChoicesUseCase(private val choices: ObserveAppChoicesUseCase) {
    operator fun invoke(): Flow<PlayChoices> = choices().map { it.play }.distinctUntilChanged()

    /** The switches as they stand, for a screen's first frame. */
    fun now(): PlayChoices = choices().value.play
}

/** #83: one switch changed against the stored set, which is written whole. */
class SetPlayChoicesUseCase(private val settings: AppSettings) {
    operator fun invoke(change: (PlayChoices) -> PlayChoices) = settings.setPlay(change(settings.choices.value.play))
}

/**
 * #83: whether [PlayPart] shows now: the build offers it and the reader's switches let it. The
 * master switch changes at runtime, so this is a flow rather than a value read once.
 */
class ObservePlayOnUseCase(
    private val choices: ObserveAppChoicesUseCase,
    private val gate: PlayGate = PlayGate.Off,
) {
    operator fun invoke(part: PlayPart): Flow<Boolean> =
        choices().map { gate.offers(part) && it.play.allows(part) }.distinctUntilChanged()

    /** The money crew: this build's play switch and the reader's main Play switch, no sub-switch. */
    fun crew(): Flow<Boolean> = choices().map { gate.flagOn && it.play.on }.distinctUntilChanged()

    /** For a screen built once: the answer as it stands. */
    fun now(part: PlayPart): Boolean = gate.offers(part) && choices().value.play.allows(part)

    /** Whether this build offers [part] at all, before the reader's switches. */
    fun offered(part: PlayPart): Boolean = gate.offers(part)

    /** #102: the day first run ended, or null on a phone that finished it before #102. */
    fun welcomedOn(): Flow<LocalDate?> = choices().map { it.play.welcomedOn?.let(LocalDate::parse) }.distinctUntilChanged()

    /** Whether [tip] shows now: the build and switches allow it and the reader has not seen it. */
    fun tip(tip: PlayTip): Flow<Boolean> = choices().map { it.play.shows(tip, gate) }.distinctUntilChanged()

    /** Whether this build shows tips at all (the `tips_on` flag). */
    fun tipsOffered(): Boolean = gate.tipsOn && gate.flagOn
}

/** #102: first run ended today; Today's first week counts from here. */
class MarkWelcomedUseCase(private val settings: AppSettings, private val homeToday: GetHomeTodayUseCase) {
    operator fun invoke() = settings.setPlay(settings.choices.value.play.copy(welcomedOn = homeToday().toString()))
}

/**
 * #145: "We found N slips" and the first slip's cheer belong to the first week, once each install.
 * Got it is kept with the tips, so it rides the same settings record and backup.
 */
class FirstFindUseCase(
    private val choices: ObserveAppChoicesUseCase,
    private val settings: AppSettings,
    private val clock: Clock = Clock.System,
) {
    /** The day ticks too, so a Today left open goes past day seven without the card. */
    operator fun invoke(): Flow<Boolean> =
        combine(choices(), homeMoments(clock)) { it, today -> it.play.firstFindDue(today) }.distinctUntilChanged()

    fun done() = settings.setPlay(settings.choices.value.play.let { it.copy(seenTips = it.seenTips + FIRST_FIND_SEEN) })

    private fun PlayChoices.firstFindDue(today: LocalDate): Boolean {
        val welcomed = welcomedOn?.let(LocalDate::parse) ?: return false
        return FIRST_FIND_SEEN !in seenTips && today < welcomed.plus(FIRST_WEEK_DAYS, DateTimeUnit.DAY)
    }
}

/** #143: Not now on the Thai slips card, kept per import run, so a later run of Thai slips asks again. */
class ThaiSlipsNoticeUseCase(private val choices: ObserveAppChoicesUseCase, private val settings: AppSettings) {
    /** The run whose card was put away, or null. */
    fun dismissedRun(): Flow<String?> =
        choices().map { it.play.seenTips.firstOrNull { tip -> tip.startsWith(THAI_SLIPS_SEEN) }?.removePrefix(THAI_SLIPS_SEEN) }.distinctUntilChanged()

    fun dismiss(runId: String) = settings.setPlay(
        settings.choices.value.play.let { play ->
            play.copy(seenTips = play.seenTips.filterNot { it.startsWith(THAI_SLIPS_SEEN) }.toSet() + (THAI_SLIPS_SEEN + runId))
        },
    )
}
