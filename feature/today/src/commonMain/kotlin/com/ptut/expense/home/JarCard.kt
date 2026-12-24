package com.ptut.expense.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import com.ptut.expense.design.CardFill
import com.ptut.expense.design.PtutIcon
import com.ptut.expense.design.PtutRadii
import com.ptut.expense.design.Sizes
import com.ptut.expense.design.Spacing
import com.ptut.expense.design.glassCard
import com.ptut.expense.design.ink
import com.ptut.expense.design.ptut
import com.ptut.expense.design.ptutType
import com.ptut.expense.design.tappable
import com.ptut.expense.ui.play.PlayMeter
import com.ptut.expense.ui.sky.SkyButton
import com.ptut.expense.ui.sky.SkyButtonKind
import com.ptut.expense.ui.sky.SkyRollingNumber
import com.ptut.expense.ui.sky.SkyTextAction

/** J01: the jar card. Its head opens the jar; on a good day the leftover is one button away. */
@Composable
internal fun JarCard(
    jar: JarCardUiModel,
    onOpen: (ShelfItemUiModel) -> Unit,
    onPutIn: (goalId: String) -> Unit,
    onNotToday: (goalId: String) -> Unit,
    modifier: Modifier = Modifier,
    fill: CardFill = CardFill.Clear,
) {
    val on = fill.ink(MaterialTheme.ptut, MaterialTheme.colorScheme)
    val waiting = fill == CardFill.Waiting
    Column(
        modifier = modifier
            .fillMaxWidth()
            .glassCard(fill = fill)
            .padding(Spacing.s18),
        verticalArrangement = Arrangement.spacedBy(Spacing.s12),
    ) {
        Row(
            // Square: a round corner would cut the first letter of the name.
            modifier = Modifier.fillMaxWidth().tappable(RectangleShape, Role.Button) { onOpen(jar.open) },
            horizontalArrangement = Arrangement.spacedBy(Spacing.s12),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.s2)) {
                Text(jar.name, style = MaterialTheme.typography.labelLarge, color = on.quiet)
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
                    SkyRollingNumber(
                        text = "${jar.saved.symbol}${jar.saved.whole}${jar.saved.fraction}",
                        style = MaterialTheme.typography.titleLarge.copy(fontFamily = MaterialTheme.ptutType.rowAmount.fontFamily, fontWeight = FontWeight.Normal),
                        color = on.ink,
                        modifier = Modifier.clearAndSetSemantics { contentDescription = "${jar.saved.symbol}${jar.saved.whole}${jar.saved.fraction} ${jar.ofTarget}" },
                    )
                    Text(jar.ofTarget, style = MaterialTheme.typography.bodyMedium, color = on.quiet)
                }
            }
            Icon(PtutIcon.ChevronRight.image, contentDescription = null, tint = on.quiet, modifier = Modifier.size(Sizes.settingsTrailing))
        }
        PlayMeter(fraction = jar.fraction, label = jar.label, track = on.inner, fill = on.ink)
        jar.plan?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = on.quiet) }
        jar.thisWeek?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = on.quiet) }
        jar.nudge?.let { nudge ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics(mergeDescendants = true) {}
                    .clip(PtutRadii.r16)
                    .background(MaterialTheme.ptut.raised)
                    .padding(horizontal = Spacing.s14, vertical = Spacing.s12),
                horizontalArrangement = Arrangement.spacedBy(Spacing.s10),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(PtutIcon.AutoAwesome.image, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(Sizes.settingsTrailing))
                Text(nudge.boldening(jar.nudgeAmount), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            }
        }
        jar.putIn?.let { SkyButton(label = it, onClick = { onPutIn(jar.goalId) }, modifier = Modifier.fillMaxWidth(), kind = if (waiting) SkyButtonKind.Second else SkyButtonKind.Ink) }
        jar.notToday?.let { SkyTextAction(label = it, onClick = { onNotToday(jar.goalId) }, enabled = true, modifier = Modifier.align(Alignment.CenterHorizontally), ink = on.ink) }
        jar.countsFinal?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = on.quiet) }
    }
}

/** J01: the amount inside the nudge is the part to read, so it is set bold where it appears. */
private fun String.boldening(part: String?): AnnotatedString = buildAnnotatedString {
    val at = part?.let { indexOf(it) } ?: -1
    if (part == null || at < 0) {
        append(this@boldening)
        return@buildAnnotatedString
    }
    append(substring(0, at))
    withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(part) }
    append(substring(at + part.length))
}
