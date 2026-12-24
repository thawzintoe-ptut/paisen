package com.ptut.expense.home

import com.ptut.expense.domain.MonthPace
import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.TrendDirection
import com.ptut.expense.domain.UsualDay
import com.ptut.expense.domain.WeekPace
import com.ptut.expense.domain.formatCompact
import com.ptut.expense.domain.longName
import com.ptut.expense.domain.trendBetween
import com.ptut.expense.locale.AppText

/**
 * "฿180 less than a usual Friday", or "…your usual Friday" on the receipt (p05, p09). It says
 * less, more or the same, and never a word that judges.
 */
fun UsualDay.differencePhrase(whose: String = "a"): String {
    val phrases = AppText.copy.phrases
    val weekday = day.dayOfWeek.longName()
    return when {
        difference < Satang.Zero -> phrases.lessThanUsual((-difference).formatCompact(), whose, weekday)
        difference > Satang.Zero -> phrases.moreThanUsual(difference.formatCompact(), whose, weekday)
        else -> phrases.sameAsUsual(whose, weekday)
    }
}

/** "8% under a usual Thursday" (p07). A usual day of ฿0 has no percent, so it says the amount instead. */
fun UsualDay.percentPhrase(): String {
    val trend = trendBetween(usual, spent)
    val percent = trend.percent ?: return differencePhrase()
    val phrases = AppText.copy.phrases
    val weekday = day.dayOfWeek.longName()
    return when (trend.direction) {
        TrendDirection.Down -> phrases.percentUnderUsual(-percent, weekday)
        TrendDirection.Up -> phrases.percentOverUsual(percent, weekday)
        TrendDirection.Flat -> phrases.sameAsUsual("a", weekday)
    }
}

/** "Less than a usual Friday": [differencePhrase] with its amount drawn apart, on the badge. */
fun UsualDay.pillPhrase(): String {
    val phrases = AppText.copy.phrases
    val weekday = day.dayOfWeek.longName()
    return when {
        difference < Satang.Zero -> phrases.lessThanUsualDay(weekday)
        difference > Satang.Zero -> phrases.moreThanUsualDay(weekday)
        else -> phrases.sameAsUsual("a", weekday).replaceFirstChar { it.uppercase() }
    }
}

/** "฿210 less", or null when nothing changed. */
fun Satang.shortPhrase(): String? {
    val phrases = AppText.copy.phrases
    return when {
        this < Satang.Zero -> phrases.less((-this).formatCompact())
        this > Satang.Zero -> phrases.more(formatCompact())
        else -> null
    }
}

/** "฿210 less than the same days last week", or null with nothing to say it against. */
fun WeekPace.pacePhrase(): String? {
    val difference = difference ?: return null
    val phrases = AppText.copy.phrases
    return when {
        difference < Satang.Zero -> phrases.lessThanLastWeek((-difference).formatCompact())
        difference > Satang.Zero -> phrases.moreThanLastWeek(difference.formatCompact())
        else -> null
    }
}

/** "฿800 less than your usual by this day", or null until there is a usual month to say it against. */
fun MonthPace.pacePhrase(): String? {
    val difference = difference ?: return null
    val phrases = AppText.copy.phrases
    return when {
        difference < Satang.Zero -> phrases.lessThanUsualByNow((-difference).formatCompact())
        difference > Satang.Zero -> phrases.moreThanUsualByNow(difference.formatCompact())
        else -> phrases.sameAsUsualByNow
    }
}
