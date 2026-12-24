package com.ptut.expense.ui.sky

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import com.ptut.expense.design.SkySizes
import com.ptut.expense.design.Spacing
import com.ptut.expense.design.ptut
import com.ptut.expense.design.ptutType

/** The line over a large amount: "Spent today". */
@Composable
fun SkyNumberHead(label: String, modifier: Modifier = Modifier) {
    Text(label, style = MaterialTheme.ptutType.sectionTitle, color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center, modifier = modifier)
}

/**
 * One sentence under a large amount, on a white pill. [change], "▼ ฿220", leads it: green when [good],
 * and in ink, never red, when not.
 */
@Composable
fun SkyPill(text: String, modifier: Modifier = Modifier, icon: ImageVector? = null, change: String? = null, good: Boolean = false) {
    val ink = MaterialTheme.colorScheme.onSurface
    val lead = if (good) MaterialTheme.ptut.ok else ink
    Row(
        modifier = modifier.background(MaterialTheme.ptut.raised, CircleShape).padding(horizontal = Spacing.sm, vertical = Spacing.xs),
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        icon?.let { Icon(it, contentDescription = null, tint = ink, modifier = Modifier.size(SkySizes.chipGlyph)) }
        Text(
            text = buildAnnotatedString {
                change?.let { withStyle(SpanStyle(color = lead)) { append("$it ") } }
                append(text)
            },
            style = MaterialTheme.typography.labelLarge,
            color = ink,
            textAlign = TextAlign.Center,
        )
    }
}
