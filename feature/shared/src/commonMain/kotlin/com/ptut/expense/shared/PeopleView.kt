package com.ptut.expense.shared

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.ptut.expense.design.PtutIcon
import com.ptut.expense.design.PtutRadii
import com.ptut.expense.design.Sizes
import com.ptut.expense.design.SkySizes
import com.ptut.expense.design.Spacing
import com.ptut.expense.design.ptut
import com.ptut.expense.design.ptutType
import com.ptut.expense.design.tappable
import com.ptut.expense.locale.LocalCopy
import com.ptut.expense.ui.sky.SkyAmount
import com.ptut.expense.ui.sky.SkyDashedAddRow
import com.ptut.expense.ui.sky.SkyListScreen
import com.ptut.expense.ui.sky.SkyName
import com.ptut.expense.ui.sky.SkySearchField
import com.ptut.expense.ui.sky.skyItem

/**
 * #141, after Sky p31: search, one row per person with their groups and one balance across them,
 * the dashed ADD PERSON row, then the settled and quiet people folded under "Not active". Tapping a person opens
 * [PersonSheet]. Two rows with one name are asked about, one pair at a time.
 */
@Composable
fun PeopleView(
    uiState: PeopleUiState,
    onBack: () -> Unit,
    onSearch: (String) -> Unit,
    manage: PersonManage,
    onAddPerson: (name: String, personId: String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val text = LocalCopy.current.shared
    var picked by rememberSaveable { mutableStateOf<String?>(null) }
    var adding by rememberSaveable { mutableStateOf(false) }
    // Null until they choose: open when it holds everything there is to see.
    var fold by rememberSaveable { mutableStateOf<Boolean?>(null) }
    val unfolded = fold ?: (uiState.rows.isEmpty() || uiState.query.isNotBlank())

    SkyListScreen(title = text.people, onBack = onBack, modifier = modifier) {
        item {
            SkySearchField(
                query = uiState.query,
                onSearch = onSearch,
                placeholder = text.person.search,
                color = MaterialTheme.ptut.raised,
                modifier = Modifier.padding(horizontal = Spacing.sm),
            )
        }
        if (uiState.rows.isEmpty() && uiState.inactive.isEmpty() && !uiState.loading) {
            item {
                Text(
                    if (uiState.query.isBlank()) text.person.noPeople else text.person.noMatch,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.sm),
                )
            }
        }
        peopleRows(uiState.rows, onPick = { picked = it })
        uiState.question?.let { question ->
            item(key = QUESTION) {
                SamePersonCard(question, onAnswer = { same -> manage.onAnswerSame(question.one, question.other, same) }, modifier = skyItem().padding(horizontal = Spacing.sm))
            }
        }
        item {
            SkyDashedAddRow(label = text.addPerson, onClick = { adding = true }, modifier = Modifier.padding(horizontal = Spacing.sm))
        }
        if (uiState.inactive.isNotEmpty()) {
            item(key = NOT_ACTIVE) {
                FoldHeader(text.person.notActive(uiState.inactive.size), open = unfolded, onClick = { fold = !unfolded }, modifier = skyItem().padding(horizontal = Spacing.sm))
            }
            if (unfolded) peopleRows(uiState.inactive, onPick = { picked = it })
        }
    }

    (uiState.rows + uiState.inactive).firstOrNull { it.key == picked }?.let { row ->
        PersonSheet(row, others = uiState.everyone.filterNot { it.person == row.person }, manage = manage, onDismiss = { picked = null })
    }

    if (adding) {
        NewPersonSheet(
            people = uiState.knownPeople,
            onAdd = { name, personId ->
                adding = false
                onAddPerson(name, personId)
            },
            onDismiss = { adding = false },
        )
    }
}

private fun LazyListScope.peopleRows(rows: List<PeopleRowUiModel>, onPick: (key: String) -> Unit) = items(rows, key = { it.key }) { row ->
    PeopleRow(row, onClick = { onPick(row.key) }, modifier = skyItem().padding(horizontal = Spacing.sm))
}

/** A section title that opens and closes the rows under it, and says so to a screen reader. */
@Composable
private fun FoldHeader(title: String, open: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val toggle = {
        onClick()
        true
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = Sizes.minTouchTarget)
            .tappable(PtutRadii.r12, Role.Button, onClick = onClick)
            .semantics { if (open) collapse(action = toggle) else expand(action = toggle) },
        horizontalArrangement = Arrangement.spacedBy(Spacing.xxs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.ptutType.sectionTitle, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
        val chevron = if (open) PtutIcon.ChevronUp else PtutIcon.ChevronDown
        Icon(chevron.image, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(SkySizes.cardGlyph))
    }
}

@Composable
private fun PeopleRow(row: PeopleRowUiModel, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .tappable(PtutRadii.r22, Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) {}
            .heightIn(min = SkySizes.transactionRow),
        horizontalArrangement = Arrangement.spacedBy(Spacing.s12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // #201: only the picture fades; the words keep full contrast.
        MemberAvatar(row.name, modifier = if (row.archived) Modifier.alpha(ARCHIVED_ALPHA) else Modifier)
        Column(Modifier.weight(1f)) {
            SkyName(row.name)
            Text(row.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(row.word, style = MaterialTheme.typography.bodySmall, color = row.tone.ink())
            // The amount keeps its whole width; the name gives way with "…".
            if (row.tone != BalanceTone.Settled) SkyAmount(row.amount, color = row.tone.ink())
        }
    }
}

/** Faded, not hidden: an archived person still owes or is owed what their past splits say. */
private const val ARCHIVED_ALPHA = 0.6f

private const val NOT_ACTIVE = "not-active"

private const val QUESTION = "same-person"
