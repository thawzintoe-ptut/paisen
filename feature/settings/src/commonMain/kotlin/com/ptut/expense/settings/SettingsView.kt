package com.ptut.expense.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.Dp
import com.ptut.expense.design.CardFill
import com.ptut.expense.design.CrewKind
import com.ptut.expense.design.CrewMood
import com.ptut.expense.design.MoneyCrew
import com.ptut.expense.design.PtutIcon
import com.ptut.expense.design.PtutRadii
import com.ptut.expense.design.Sizes
import com.ptut.expense.design.SkySizes
import com.ptut.expense.design.Spacing
import com.ptut.expense.design.glassCard
import com.ptut.expense.design.ink
import com.ptut.expense.design.ptut
import com.ptut.expense.design.ptutCrewOn
import com.ptut.expense.design.ptutIcon
import com.ptut.expense.design.raised
import com.ptut.expense.design.skyGround
import com.ptut.expense.design.tappable
import com.ptut.expense.locale.AppText
import com.ptut.expense.locale.LocalCopy
import com.ptut.expense.ui.sky.SkyGroupTitle
import com.ptut.expense.ui.sky.SkyHairline
import com.ptut.expense.ui.sky.SkyIntro
import com.ptut.expense.ui.sky.SkyLargeTitle
import com.ptut.expense.ui.sky.SkyListScreen
import com.ptut.expense.ui.sky.SkyName
import com.ptut.expense.ui.sky.SkySearchField
import com.ptut.expense.ui.sky.SkySwitch
import com.ptut.expense.ui.sky.largeText

/** What a screen reader says about the row the stale-import notice sent the reader to. */
val NEEDS_ATTENTION: String get() = AppText.copy.settings.needsAttention

/**
 * Settings: search, a backup card while one is due, then the topics, each with how it is set now.
 * While there is something in the search field its results stand in for the list.
 *
 * A switch row with a screen behind it, Android's background import (C-4), flips only from its
 * switch, so the row the stale notice points at opens that screen instead of turning the import
 * off (#217). The red dot and spoken mark (#146, K26) sit on the topic first, then on its row.
 */
@Composable
fun SettingsView(
    uiState: SettingsUiState,
    onAction: (SettingsAction) -> Unit,
    modifier: Modifier = Modifier,
    focusRow: SettingsAction? = null,
    /** A switch row's lever, named by its row, so a second switch needs no second callback (#121). */
    onSwitch: (SettingsAction, Boolean) -> Unit = { _, _ -> },
    footer: (@Composable () -> Unit)? = null,
) {
    val text = LocalCopy.current.settings
    val list = rememberLazyListState()
    var query by rememberSaveable { mutableStateOf("") }
    val found = remember(uiState, query) { uiState.found(query) }
    val focusTopic = uiState.topicOf(focusRow)
    val sentFor: (SettingsRowUiModel) -> Boolean = { it.id == focusRow || it.id == focusTopic }
    LazyColumn(
        state = list,
        modifier = modifier.fillMaxSize().skyGround().imePadding(),
        verticalArrangement = Arrangement.spacedBy(Spacing.s12),
    ) {
        item { SkyLargeTitle(text.title, Modifier.padding(top = Spacing.md)) }
        item {
            SkySearchField(
                query = query,
                onSearch = { query = it },
                placeholder = text.search,
                modifier = Modifier.padding(horizontal = Spacing.sm).fillMaxWidth(),
                color = MaterialTheme.ptut.raised,
            )
        }
        when {
            query.isBlank() -> {
                uiState.backupDue?.let { words -> item { BackupCard(words, onClick = { onAction(SettingsAction.ExportLedger) }, modifier = Modifier.padding(horizontal = Spacing.sm)) } }
                settingsCards(uiState.groups, onAction, onSwitch, sentFor = sentFor)
                item { PrivacyLine(text.footer) }
                footer?.let { item { it() } }
            }

            found.isEmpty() -> item { SkyIntro(text.nothingFound, Modifier.padding(top = Spacing.xs).semantics { liveRegion = LiveRegionMode.Polite }) }

            else -> settingsCards(found, onAction, onSwitch, sentFor = sentFor)
        }
        item { Box(Modifier.height(SkySizes.pillClearance)) }
    }
}

/** One topic's page (#101): Settings › Slips, Settings › Advanced and the rest, in the same cards as Settings. */
@Composable
fun SettingsTopicView(
    topic: SettingsAction,
    uiState: SettingsUiState,
    onAction: (SettingsAction) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    focusRow: SettingsAction? = null,
    onSwitch: (SettingsAction, Boolean) -> Unit = { _, _ -> },
) {
    val text = LocalCopy.current.settings
    SkyListScreen(title = uiState.rows.firstOrNull { it.id == topic }?.name.orEmpty(), onBack = onBack, modifier = modifier) {
        if (topic == SettingsAction.Advanced) item { SkyIntro(text.advancedIntro) }
        settingsCards(uiState.pages[topic].orEmpty(), onAction, onSwitch, gap = Spacing.s6) { row -> row.id == focusRow }
    }
}

/** Each group's title, then its white card. [sentFor] says the reader was sent here for that row; [gap] adds to the list's own. */
private fun LazyListScope.settingsCards(
    groups: List<SettingsGroupUiModel>,
    onAction: (SettingsAction) -> Unit,
    onSwitch: (SettingsAction, Boolean) -> Unit,
    gap: Dp = Spacing.none,
    sentFor: (SettingsRowUiModel) -> Boolean,
) {
    groups.forEach { group ->
        val key = group.rows.first().id.name
        group.title?.let { title -> item(key = "$key-title") { SkyGroupTitle(title, Modifier.padding(top = gap)) } }
        item(key = key) {
            SettingsCard(
                rows = group.rows,
                onAction = onAction,
                onSwitch = onSwitch,
                sentFor = sentFor,
                modifier = Modifier.padding(horizontal = Spacing.sm).padding(top = if (group.title == null) gap else Spacing.none),
            )
        }
    }
}

/** Rows on one card, the hairline between them starting under their names. On a sheet, pass a flat [color] so the card still shows. */
@Composable
fun SettingsCard(
    rows: List<SettingsRowUiModel>,
    onAction: (SettingsAction) -> Unit,
    modifier: Modifier = Modifier,
    onSwitch: (SettingsAction, Boolean) -> Unit = { _, _ -> },
    sentFor: (SettingsRowUiModel) -> Boolean = { false },
    color: Color? = null,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(if (color == null) Modifier.glassCard() else Modifier.background(color, PtutRadii.card))
            .clip(PtutRadii.card),
    ) {
        rows.forEachIndexed { index, row ->
            if (index > 0) SkyHairline(Modifier.padding(start = Spacing.sm + SkySizes.rowCircle + Spacing.s12, end = Spacing.sm))
            SettingsRow(
                row = row,
                // Marked only while the reason still stands and the reader was sent here for it.
                marked = row.needsAttention && sentFor(row),
                onClick = { onAction(row.id) },
                onSwitch = { on -> onSwitch(row.id, on) },
            )
        }
    }
}

/** One Settings row: its picture on lilac, name and value, then a switch or a chevron. */
@Composable
private fun SettingsRow(
    row: SettingsRowUiModel,
    onClick: () -> Unit,
    marked: Boolean,
    onSwitch: (Boolean) -> Unit,
) {
    val switchedOn = row.switchedOn
    // Most switches have no screen, so their whole row is the switch (#121, #123).
    val wholeRowSwitches = switchedOn != null && !row.id.opensScreen()
    val needsAttention = LocalCopy.current.settings.needsAttention
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = SkySizes.transactionRow)
            .then(if (marked) Modifier.semantics { stateDescription = needsAttention } else Modifier)
            .then(
                if (wholeRowSwitches) {
                    Modifier.semantics { toggleableState = ToggleableState(switchedOn == true) }.tappable(PtutRadii.r12, Role.Switch) { onSwitch(switchedOn != true) }
                } else {
                    Modifier.tappable(PtutRadii.r12, Role.Button, onClick = onClick)
                },
            )
            .padding(horizontal = Spacing.sm, vertical = Spacing.s12),
        horizontalArrangement = Arrangement.spacedBy(Spacing.s12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(SkySizes.rowCircle).background(MaterialTheme.ptut.infoBg, CircleShape)) {
            Icon(ptutIcon(row.icon), contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(SkySizes.rowGlyph))
        }
        Column(modifier = Modifier.weight(1f)) {
            SkyName(row.name, maxLines = Int.MAX_VALUE)
            Text(
                text = row.value,
                style = MaterialTheme.typography.bodyMedium,
                color = if (marked) MaterialTheme.ptut.warnInk else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (marked) {
            // The red dot (K26): Sky's red means stale data, which is what this row can fix.
            Box(Modifier.size(Spacing.xs).clip(CircleShape).background(MaterialTheme.ptut.warn))
        }
        if (switchedOn != null) {
            SkySwitch(
                checked = switchedOn,
                onCheckedChange = if (wholeRowSwitches) null else onSwitch,
                label = row.name.takeUnless { wholeRowSwitches },
            )
        } else {
            Icon(PtutIcon.ChevronRight.image, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(Sizes.settingsTrailing))
        }
    }
}

/** What no backup holds, on the navy of what waits for you. The whole card opens Backup; the pill only says so. */
@Composable
private fun BackupCard(words: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val on = CardFill.Waiting.ink(MaterialTheme.ptut, MaterialTheme.colorScheme)
    val pill: @Composable () -> Unit = {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.heightIn(min = SkySizes.chip).raised().padding(horizontal = Spacing.sm)) {
            Text(LocalCopy.current.settings.saveACopy, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
        }
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .glassCard(fill = CardFill.Waiting)
            .tappable(PtutRadii.card, Role.Button, onClick = onClick)
            .padding(Spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(Spacing.s12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(SkySizes.rowCircle).background(on.inner, CircleShape)) {
            Icon(PtutIcon.Download.image, contentDescription = null, tint = on.ink, modifier = Modifier.size(SkySizes.rowGlyph))
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.s12)) {
            SkyName(words, color = on.ink, maxLines = Int.MAX_VALUE)
            if (largeText) pill()
        }
        if (!largeText) pill()
    }
}

/** NFR-1 as #191 narrowed it, and NFR-5, said once at the end. V2 C20's still character stands beside it. */
@Composable
private fun PrivacyLine(line: String) {
    if (!ptutCrewOn) return SkyIntro(line, Modifier.padding(top = Spacing.xs))
    Row(
        modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.xs).fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Spacing.s12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MoneyCrew(kind = CrewKind.Money, mood = CrewMood.Idle, width = SkySizes.crewSmall)
        Text(line, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
    }
}
