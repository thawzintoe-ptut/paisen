package com.ptut.expense.ui.sky

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import com.ptut.expense.design.SkySizes
import com.ptut.expense.design.Spacing

/** Expense / Income (p10): a chip each, the chosen one charcoal. They wrap when larger text or a longer language needs the room. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SkySegmentedToggle(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    FlowRow(modifier = modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(Spacing.s6)) {
        options.forEachIndexed { index, option ->
            SkyTab(label = option, selected = index == selected, onClick = { onSelect(index) })
        }
    }
}

/**
 * Home's Today / Week / Month (p05): equal columns on a hairline, the chosen word in ink with an ink
 * line under it, as wide as the word and 6 more a side.
 */
@Composable
fun SkyUnderlineTabs(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val rule = MaterialTheme.colorScheme.outlineVariant
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .selectableGroup()
            .drawBehind {
                val weight = SkySizes.hairline.toPx()
                drawRect(rule, topLeft = Offset(0f, size.height - weight), size = Size(size.width, weight))
            },
    ) {
        options.forEachIndexed { index, option ->
            val chosen = index == selected
            Box(
                contentAlignment = Alignment.BottomCenter,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .heightIn(min = SkySizes.tab)
                    .selectable(selected = chosen, role = Role.Tab, onClick = { onSelect(index) }),
            ) {
                // Width is the word's, so the line under it can fill this column and match.
                Column(modifier = Modifier.width(IntrinsicSize.Max).fillMaxHeight()) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = Spacing.s6),
                    ) {
                        Text(
                            text = option,
                            style = MaterialTheme.typography.titleSmall,
                            color = if (chosen) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(SkySizes.tabUnderline)
                            .background(if (chosen) MaterialTheme.colorScheme.primary else Color.Transparent),
                    )
                }
            }
        }
    }
}
