package com.ptut.expense.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ptut.expense.design.CrewKind
import com.ptut.expense.design.CrewMood
import com.ptut.expense.design.MoneyCrew
import com.ptut.expense.design.SkySizes
import com.ptut.expense.design.Spacing
import com.ptut.expense.design.glassCard
import com.ptut.expense.domain.MoneyParts
import com.ptut.expense.ui.sky.SkyButton
import com.ptut.expense.ui.sky.SkyRollingAmount
import com.ptut.expense.ui.sky.SkyTextAction
import com.ptut.expense.ui.sky.skyDialogArrive

/**
 * A rare win at full screen: the crew around a full jar, one line and one button. It stays until
 * the reader closes it, so nothing about it depends on being quick enough to read a toast.
 */
@Composable
fun JarFullMoment(jar: String, amount: MoneyParts, words: JarFullWords, onDone: () -> Unit, onStartJar: () -> Unit) {
    Dialog(onDismissRequest = onDone, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .skyDialogArrive(from = ARRIVE_FROM)
                .background(MaterialTheme.colorScheme.tertiaryContainer)
                .safeDrawingPadding()
                .padding(horizontal = Spacing.sm, vertical = Spacing.md),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.fillMaxWidth().glassCard().padding(Spacing.s20)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.lg),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.Bottom,
                ) {
                    MoneyCrew(kind = CrewKind.Money, mood = CrewMood.Idle, width = SkySizes.crewBeside)
                    MoneyCrew(kind = CrewKind.Jar, mood = CrewMood.Cheer, width = SkySizes.crewMoment, level = 1f)
                    MoneyCrew(kind = CrewKind.Bank, mood = CrewMood.Idle, width = SkySizes.crewBeside)
                }
            }
            Text(
                text = jar,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = Spacing.lg, start = Spacing.md, end = Spacing.md),
            )
            // V2 C04: the goal's amount rolls up from nothing, then the one line that says it.
            SkyRollingAmount(
                symbol = "${amount.symbol} ",
                whole = amount.whole,
                fraction = amount.fraction,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(top = Spacing.xs),
            )
            Text(
                text = words.headline,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = Spacing.sm, start = Spacing.md, end = Spacing.md).semantics { heading() },
            )
            Spacer(Modifier.weight(1f))
            SkyButton(label = words.done, onClick = onDone, modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.xs))
            SkyTextAction(label = words.startJar, onClick = onStartJar, enabled = true, modifier = Modifier.padding(top = Spacing.xs))
        }
    }
}

/** The moment's three lines of copy, read by the caller so this file needs no locale. */
class JarFullWords(val headline: String, val done: String, val startJar: String)

/** It grows in from just under its size, as the slip viewer does. */
private const val ARRIVE_FROM = 0.96f
