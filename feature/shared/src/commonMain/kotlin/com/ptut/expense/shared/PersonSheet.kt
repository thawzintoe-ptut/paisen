package com.ptut.expense.shared

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import com.ptut.expense.design.PtutIcon
import com.ptut.expense.design.PtutRadii
import com.ptut.expense.design.SkySizes
import com.ptut.expense.design.Spacing
import com.ptut.expense.design.glassCard
import com.ptut.expense.design.tappable
import com.ptut.expense.locale.LocalCopy
import com.ptut.expense.ui.sky.SkyBottomSheet
import com.ptut.expense.ui.sky.SkyButton
import com.ptut.expense.ui.sky.SkyButtonKind
import com.ptut.expense.ui.sky.SkyButtonPair
import com.ptut.expense.ui.sky.SkyGroupedCard
import com.ptut.expense.ui.sky.SkyName

/** What can be done with a person. Only archiving leaves this phone. */
data class PersonManage(
    val onSetArchived: (personIds: List<String>, archived: Boolean) -> Unit = { _, _ -> },
    val onAnswerSame: (one: String, other: String, same: Boolean) -> Unit = { _, _, _ -> },
    val onSeparate: (id: String) -> Unit = {},
    val onSetHidden: (id: String, hidden: Boolean) -> Unit = { _, _ -> },
)

/** One person: join them with another row or take them apart, hide, and archive when they exist on their own here. */
@Composable
internal fun PersonSheet(row: PeopleRowUiModel, others: List<SamePersonChoiceUiModel>, manage: PersonManage, onDismiss: () -> Unit) {
    var joining by rememberSaveable(row.key) { mutableStateOf(false) }
    if (joining) {
        SamePersonSheet(row.name, others, onPick = { manage.onAnswerSame(row.id, it, true) }, onDismiss = onDismiss)
        return
    }
    val text = LocalCopy.current.shared.person
    SkyBottomSheet(onDismissRequest = onDismiss) { sheet ->
        fun act(change: () -> Unit): () -> Unit = {
            sheet.close {
                onDismiss()
                change()
            }
        }
        SkyName(row.name, style = MaterialTheme.typography.titleLarge, maxLines = Int.MAX_VALUE, modifier = Modifier.padding(top = Spacing.sm))
        row.joined?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = Spacing.xxs))
        }
        // Room under the card too, or the scroll cuts its shadow off.
        Column(Modifier.verticalScroll(rememberScrollState()).padding(top = Spacing.md, bottom = Spacing.md)) {
            SkyGroupedCard(
                rows = buildList<@Composable () -> Unit> {
                    if (row.joined != null) {
                        add { MenuRow(PtutIcon.ContentCut, text.separate, onClick = act { manage.onSeparate(row.id) }, value = text.separateBody, chevron = false) }
                    }
                    if (others.isNotEmpty()) {
                        add { MenuRow(PtutIcon.GroupAdd, text.samePersonAs, onClick = { sheet.close { joining = true } }, value = text.samePersonAsBody) }
                    }
                    if (row.hidden) {
                        add { MenuRow(PtutIcon.Notifications, text.showAgain, onClick = act { manage.onSetHidden(row.id, false) }, value = text.showAgainBody(row.name), chevron = false) }
                    } else if (row.canHide) {
                        add { MenuRow(PtutIcon.NotificationsPaused, text.hide, onClick = act { manage.onSetHidden(row.id, true) }, value = text.hideBody, chevron = false) }
                    }
                    if (row.personIds.isNotEmpty()) {
                        val label = if (row.archived) text.bringBack else text.archive(row.name)
                        val body = if (row.archived) text.bringBackBody(row.name) else text.archiveBody(row.name)
                        add { MenuRow(PtutIcon.Inbox, label, onClick = act { manage.onSetArchived(row.personIds, !row.archived) }, value = body, chevron = false) }
                    }
                },
            )
        }
    }
}

/** Everyone else, to say which of them is [name] under another name. */
@Composable
private fun SamePersonSheet(name: String, others: List<SamePersonChoiceUiModel>, onPick: (id: String) -> Unit, onDismiss: () -> Unit) {
    val text = LocalCopy.current.shared.person
    SkyBottomSheet(onDismissRequest = onDismiss) { sheet ->
        Text(text.whoIsSame(name), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(top = Spacing.sm))
        Text(text.joinOnlyHere, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = Spacing.xxs))
        Column(Modifier.verticalScroll(rememberScrollState()).padding(top = Spacing.sm)) {
            others.forEach { other ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = SkySizes.transactionRow)
                        .tappable(PtutRadii.r12, Role.Button) {
                            sheet.close {
                                onDismiss()
                                onPick(other.id)
                            }
                        },
                    horizontalArrangement = Arrangement.spacedBy(Spacing.s12),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MemberAvatar(other.name)
                    Column(Modifier.weight(1f)) {
                        SkyName(other.name)
                        Text(other.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

/** "Two people are called Aye. Same person?", where they are, and what a yes changes. */
@Composable
internal fun SamePersonCard(question: SamePersonQuestionUiModel, onAnswer: (same: Boolean) -> Unit, modifier: Modifier = Modifier) {
    val text = LocalCopy.current.shared.person
    Column(modifier.fillMaxWidth().glassCard().padding(Spacing.sm)) {
        Text(question.title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        Text(
            "${question.line} ${text.joinOnlyHere}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = Spacing.xxs),
        )
        SkyButtonPair(
            second = { SkyButton(text.notSame, onClick = { onAnswer(false) }, kind = SkyButtonKind.Second, small = true) },
            main = { SkyButton(text.yesJoin, onClick = { onAnswer(true) }, small = true) },
            modifier = Modifier.padding(top = Spacing.sm),
        )
    }
}
