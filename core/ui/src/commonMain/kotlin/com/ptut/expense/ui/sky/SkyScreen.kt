package com.ptut.expense.ui.sky

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.ptut.expense.design.SkySizes
import com.ptut.expense.design.Spacing
import com.ptut.expense.design.skyGround

/**
 * A pushed Sky screen with no artboard of its own (#172): the top bar over a list on the
 * sky, ending clear of the pill's space. The screens built on it share one shape.
 *
 * [bottomBar] holds the screen's actions under the list, in reach of the thumb, the way Photo
 * folders' Save sits (UX pass, Nov 2026): the list scrolls above it and the bar stays put.
 */
@Composable
fun SkyListScreen(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
    bottomBar: (@Composable () -> Unit)? = null,
    /** False while the screen loads; the rows then fade in under the bar instead of popping. */
    ready: Boolean = true,
    content: LazyListScope.() -> Unit,
) {
    val list = rememberLazyListState()
    Column(
        modifier = modifier
            .fillMaxSize()
            .skyGround()
            .then(if (bottomBar == null) Modifier else Modifier.navigationBarsPadding())
            .imePadding(),
    ) {
        SkyTopBar(title = title, onBack = onBack, trailing = trailing)
        LazyColumn(
            state = list,
            modifier = (if (bottomBar == null) Modifier else Modifier.weight(1f)).skyArrive(ready),
            verticalArrangement = Arrangement.spacedBy(SkySizes.cardGap),
        ) {
            content()
            if (bottomBar == null) item { Box(Modifier.height(SkySizes.pillClearance)) }
        }
        bottomBar?.invoke()
    }
}

/** The line under a Sky screen's title that says what the screen is for. Ink: quiet grey fails on the top of the sky. */
@Composable
fun SkyIntro(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = modifier.padding(horizontal = Spacing.md),
    )
}

/** A small heading over a group of rows on a Sky screen. */
@Composable
fun SkyGroupTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = modifier.padding(horizontal = Spacing.md).padding(top = Spacing.xs),
    )
}
