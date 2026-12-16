package com.ptut.expense.ui.play

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import com.ptut.expense.design.PlaySizes
import com.ptut.expense.design.PtutIcon
import com.ptut.expense.design.PtutRadii
import com.ptut.expense.design.Sizes
import com.ptut.expense.design.Spacing
import com.ptut.expense.design.ptut
import com.ptut.expense.design.ptutType
import com.ptut.expense.domain.play.DayMark
import com.ptut.expense.domain.play.PlayRun
import com.ptut.expense.locale.AppText
import com.ptut.expense.ui.sky.SkyButton
import com.ptut.expense.ui.sky.SkyButtonKind

/** One day on the run card's week: its letter, how it reads, and what a screen reader says. */
data class DayDotUiModel(val letter: String, val mark: DayMark, val label: String, val waiting: Int?)

/** #85: the run card. [stampId] is today's face-down stamp, which the card turns over. */
data class PlayStripUiModel(
    val eyebrow: String,
    val runTitle: String,
    val freezes: String?,
    val dots: List<DayDotUiModel>,
    val nextLine: String,
    val stampsLabel: String,
    val stampId: String?,
    val turnLabel: String,
)

/** The run card for [run], with today's face-down [stampWaiting] and the slips still [queued]. */
fun PlayRun.strip(stampWaiting: String?, queued: Int): PlayStripUiModel {
    val run = this
    val text = AppText.copy.play.run
    val weekdays = AppText.copy.calendar.weekdays
    val dots = run.week.mapIndexed { index, mark ->
        val day = weekdays[index]
        DayDotUiModel(
            letter = text.weekLetters[index],
            mark = mark,
            label = when (mark) {
                DayMark.Cleared -> text.dayCleared(day)
                DayMark.Frozen -> text.dayFrozen(day)
                DayMark.Missed -> text.dayMissed(day)
                DayMark.Today -> text.dayToday(day, queued)
                DayMark.Ahead -> text.dayAhead(day)
            },
            waiting = queued.takeIf { mark == DayMark.Today && it > 0 },
        )
    }
    val next = when {
        run.todayCleared && stampWaiting != null -> text.clearToday
        run.todayCleared -> text.keptToday
        queued > 0 -> text.next(queued, run.length + 1)
        else -> text.startLine
    }
    return PlayStripUiModel(
        eyebrow = text.eyebrow,
        runTitle = text.days(run.length),
        freezes = run.freezes.takeIf { it > 0 }?.let(text.freezes),
        dots = dots,
        nextLine = next,
        stampsLabel = text.stamps,
        stampId = stampWaiting,
        turnLabel = text.turnStamp,
    )
}

/** #85, the run card on Today and on the empty slip tray: the run, its freezes, the week and the next step. */
@Composable
fun PlayRunCard(
    strip: PlayStripUiModel,
    onOpenStamps: () -> Unit,
    onTurnStamp: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(PtutRadii.r20)
            .background(scheme.tertiaryContainer)
            .padding(Spacing.sm),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.s12)) {
            Column(Modifier.weight(1f)) {
                Text(strip.eyebrow.uppercase(), style = MaterialTheme.ptutType.eyebrow, color = scheme.onSurfaceVariant)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.s10)) {
                    Text(strip.runTitle, style = MaterialTheme.typography.titleLarge, color = scheme.onSurface)
                    strip.freezes?.let { FreezeToken(it) }
                }
            }
            SkyButton(label = strip.stampsLabel, onClick = onOpenStamps, kind = SkyButtonKind.Outline)
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = Spacing.s12),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            strip.dots.forEach { DayDot(it) }
        }
        Text(
            text = strip.nextLine,
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurfaceVariant,
            modifier = Modifier.padding(top = Spacing.s12),
        )
        strip.stampId?.let { id ->
            SkyButton(
                label = strip.turnLabel,
                onClick = { onTurnStamp(id) },
                modifier = Modifier.fillMaxWidth().padding(top = Spacing.s12),
            )
        }
    }
}

/** A freeze is a sky pill with ink words: a thing kept, never a warning. */
@Composable
private fun FreezeToken(label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.s6),
        modifier = Modifier
            .heightIn(min = PlaySizes.token)
            .clip(CircleShape)
            .background(MaterialTheme.ptut.accent)
            .padding(horizontal = Spacing.s10),
    ) {
        Icon(PtutIcon.VerifiedUser.image, contentDescription = null, tint = MaterialTheme.ptut.accentOn, modifier = Modifier.size(Sizes.statusGlyph))
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.ptut.accentOn)
    }
}

/** A missed day is a plain blank, never red (R7). Today wears an ink ring with a gap of page inside it. */
@Composable
private fun DayDot(dot: DayDotUiModel) {
    val scheme = MaterialTheme.colorScheme
    val (fill, ink) = when (dot.mark) {
        DayMark.Cleared -> scheme.primary to scheme.onPrimary
        DayMark.Frozen -> MaterialTheme.ptut.accent to MaterialTheme.ptut.accentOn
        DayMark.Missed, DayMark.Today, DayMark.Ahead -> scheme.surfaceContainerHigh to scheme.onSurfaceVariant
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.xxs),
        modifier = Modifier.clearAndSetSemantics { contentDescription = dot.label },
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(PlaySizes.dayDot)
                .then(
                    if (dot.mark == DayMark.Today) {
                        Modifier.border(PlaySizes.dayRing, scheme.primary, CircleShape).padding(PlaySizes.dayRing * 2)
                    } else {
                        Modifier
                    },
                )
                .clip(CircleShape)
                .background(fill),
        ) {
            when {
                dot.mark == DayMark.Cleared -> Icon(PtutIcon.Check.image, contentDescription = null, tint = ink, modifier = Modifier.size(Sizes.statusGlyph))
                dot.mark == DayMark.Frozen -> Icon(PtutIcon.VerifiedUser.image, contentDescription = null, tint = ink, modifier = Modifier.size(Sizes.statusGlyph))
                dot.waiting != null -> Text("${dot.waiting}", style = MaterialTheme.typography.labelSmall, color = ink)
            }
        }
        Text(dot.letter, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
    }
}
