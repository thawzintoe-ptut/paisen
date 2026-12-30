package com.ptut.expense.shared

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.ptut.expense.design.PtutIcon
import com.ptut.expense.design.PtutRadii
import com.ptut.expense.design.SkySizes
import com.ptut.expense.design.Spacing
import com.ptut.expense.design.tappable
import com.ptut.expense.domain.shared.NewMember
import com.ptut.expense.domain.shared.Person
import com.ptut.expense.domain.shared.SharedTextLimits
import com.ptut.expense.locale.LocalCopy
import com.ptut.expense.ui.sky.AskBeforeLeaving
import com.ptut.expense.ui.sky.SkyBottomSheet
import com.ptut.expense.ui.sky.SkyButton
import com.ptut.expense.ui.sky.SkyLoadingRows
import com.ptut.expense.ui.sky.SkyTextAction
import com.ptut.expense.ui.sky.largeText

/** What the sheet asks [SplitWithViewModel] for; each answers with the group the bill goes to. */
data class SplitWithActions(
    val onPerson: (SplitPersonUiModel, onReady: (String) -> Unit) -> Unit,
    val onNew: (members: List<NewMember>, name: String, onReady: (String) -> Unit) -> Unit,
)

/**
 * Asks who a bill is split with, over the screen it came from. People and groups first; with nobody
 * to pick it opens on typing a name.
 */
@Composable
fun SplitWithSheet(
    uiState: SplitWithUiState,
    /** "฿1,180", or null while there is no amount yet. */
    amount: String?,
    actions: SplitWithActions,
    onPicked: (groupId: String) -> Unit,
    onJoinCode: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val text = LocalCopy.current.shared
    // Kept once true: the group made here fills the list, and the sheet must not jump to it while closing.
    var naming by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(uiState.nobodyYet) { if (uiState.nobodyYet) naming = true }
    var joining by rememberSaveable { mutableStateOf(false) }
    val canGoBack = naming && !uiState.nobodyYet && !uiState.busy

    SkyBottomSheet(onDismissRequest = onDismiss) { sheet ->
        AskBeforeLeaving(changed = canGoBack, onAsk = { naming = false })
        val leave: (String) -> Unit = { groupId -> sheet.close { onPicked(groupId) } }
        Text(
            amount?.let(text.split.titleAmount) ?: text.split.title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(top = Spacing.sm),
        )
        if (naming || uiState.nobodyYet) {
            NewNames(
                known = uiState.known,
                busy = uiState.busy,
                onNext = { members, name -> actions.onNew(members, name, leave) },
                onJoinCode = { joining = true },
                onBack = { naming = false }.takeIf { canGoBack },
            )
        } else {
            Choices(
                state = uiState,
                onGroup = leave,
                onPerson = { actions.onPerson(it, leave) },
                onNew = { naming = true },
            )
        }
    }
    // After the sheet, so it opens on top of it.
    if (joining) {
        JoinCodeSheet(
            onJoin = { code ->
                joining = false
                onJoinCode(code)
            },
            onDismiss = { joining = false },
        )
    }
}

@Composable
private fun ColumnScope.Choices(state: SplitWithUiState, onGroup: (String) -> Unit, onPerson: (SplitPersonUiModel) -> Unit, onNew: () -> Unit) {
    val text = LocalCopy.current.shared
    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
        SkyLoadingRows(loading = state.loading, rows = LOADING_ROWS, modifier = Modifier.padding(top = Spacing.sm))
        if (!state.loading) {
            SectionLabel(text.people)
            PeopleGrid(state.people, onPerson = onPerson, onNew = onNew)
        }
        if (state.groups.isNotEmpty()) {
            SectionLabel(text.split.groups)
            state.groups.forEach { group -> GroupChoiceRow(group, onClick = { onGroup(group.id) }) }
        }
    }
}

/** A face per person, and a place for someone new after the last one. */
@Composable
private fun PeopleGrid(people: List<SplitPersonUiModel>, onPerson: (SplitPersonUiModel) -> Unit, onNew: () -> Unit) {
    val text = LocalCopy.current.shared.split
    val columns = if (largeText) GRID_COLUMNS_LARGE_TEXT else GRID_COLUMNS
    // Null is the place for someone new.
    (people + null).chunked(columns).forEach { row ->
        Row(Modifier.fillMaxWidth()) {
            row.forEach { person ->
                val cell = Modifier.weight(1f).tappable(PtutRadii.r12, Role.Button) { if (person != null) onPerson(person) else onNew() }.padding(vertical = Spacing.xs)
                if (person != null) {
                    PersonFace(name = person.name, face = person.face, modifier = cell, spoken = "${person.name}, ${text.justTwo}")
                } else {
                    NewPersonFace(text.someoneNew, modifier = cell)
                }
            }
            repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun SectionLabel(label: String) = Text(
    label,
    style = MaterialTheme.typography.titleSmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = Modifier.padding(top = Spacing.md, bottom = Spacing.xxs),
)

@Composable
private fun GroupChoiceRow(group: SplitGroupUiModel, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = SkySizes.transactionRow)
            .tappable(PtutRadii.r12, Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(Spacing.s12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GroupAvatar(group.name, group.type)
        Column(Modifier.weight(1f)) {
            Text(group.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(group.detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        FacePile(group.faces)
        Icon(PtutIcon.ChevronRight.image, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(SkySizes.cardGlyph))
    }
}

/** Names typed here become a group of two, or a group that starts named after everyone in it. */
@Composable
private fun ColumnScope.NewNames(
    known: List<Person>,
    busy: Boolean,
    onNext: (List<NewMember>, String) -> Unit,
    onJoinCode: () -> Unit,
    onBack: (() -> Unit)?,
) {
    val text = LocalCopy.current.shared
    val chosen = rememberSaveable(saver = NewMembersSaver) { mutableStateListOf<NewMember>() }
    var typed by rememberSaveable { mutableStateOf("") }
    // Null follows the names; typed text stays as it was typed.
    var called by rememberSaveable { mutableStateOf<String?>(null) }
    val members = chosen.withTyped(typed)
    val groupName = called ?: members.joinToString(", ") { it.name }.take(SharedTextLimits.GROUP_NAME)

    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
        Text(
            text.split.typeName,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = Spacing.xs, bottom = Spacing.xs),
        )
        PeoplePicker(people = known, chosen = chosen, typed = typed, onTyped = { typed = it })
        // One person needs no group name: it is theirs.
        if (members.size > 1) {
            Text(text.split.callIt, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = Spacing.md))
            SharedTextField(value = groupName, onValueChange = { called = it.take(SharedTextLimits.GROUP_NAME) }, label = text.split.callIt, modifier = Modifier.padding(top = Spacing.xs))
        }
    }
    SkyButton(
        text.split.next,
        onClick = { onNext(members, groupName.trim()) },
        enabled = members.isNotEmpty() && !busy && (members.size == 1 || groupName.isNotBlank()),
        modifier = Modifier.fillMaxWidth().padding(top = Spacing.lg),
    )
    val second = if (onBack != null) LocalCopy.current.common.back to onBack else text.home.haveInviteCode to onJoinCode
    SkyTextAction(label = second.first, onClick = second.second, enabled = !busy, modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = Spacing.xs))
}

private const val LOADING_ROWS = 3
private const val GRID_COLUMNS = 4
private const val GRID_COLUMNS_LARGE_TEXT = 2
