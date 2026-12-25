package com.ptut.expense

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ptut.expense.nav.PtutRoute
import com.ptut.expense.shared.SplitWithActions
import com.ptut.expense.shared.SplitWithSheet
import com.ptut.expense.shared.SplitWithViewModel
import org.koin.compose.viewmodel.koinViewModel

/** A bill waiting for a group. Its [bill] has no group yet, or the one it would leave when the group is being changed. */
data class SplitDraft(
    val bill: PtutRoute.AddSharedExpense,
    /** "฿1,180", for the sheet's title. */
    val amount: String? = null,
    /** Quick add stepped aside for this, and comes back when nobody is picked. */
    val fromAdd: Boolean = false,
)

/** The "who with" sheet over whatever is on screen. The bill opens in the group that was picked or made. */
@Composable
internal fun SplitWithHost(draft: SplitDraft, onOpen: (PtutRoute.AddSharedExpense) -> Unit, onJoinCode: (String) -> Unit, onDismiss: () -> Unit) {
    val split = koinViewModel<SplitWithViewModel>()
    val state by split.uiState.collectAsStateWithLifecycle()
    SplitWithSheet(
        uiState = state,
        amount = draft.amount,
        actions = SplitWithActions(onPerson = split::splitWith, onNew = split::splitWithNew),
        onPicked = { groupId -> onOpen(draft.bill.copy(groupId = groupId)) },
        onJoinCode = onJoinCode,
        onDismiss = onDismiss,
    )
}

/** The draft as strings, so it outlives a rotation and Android killing the process. */
internal val SplitDraftSaver: Saver<SplitDraft?, Any> = listSaver(
    save = { draft ->
        draft?.bill?.run {
            listOf(
                draft.amount, draft.fromAdd.toString(), groupId, transactionId, amount, description,
                currency, occurredAt, categoryId, subCategoryId, note, rate,
            )
        }.orEmpty()
    },
    restore = { saved ->
        SplitDraft(
            amount = saved[0],
            fromAdd = saved[1].toBoolean(),
            bill = PtutRoute.AddSharedExpense(
                groupId = saved[2].orEmpty(),
                transactionId = saved[3],
                amount = saved[4],
                description = saved[5],
                currency = saved[6],
                occurredAt = saved[7],
                categoryId = saved[8],
                subCategoryId = saved[9],
                note = saved[10],
                rate = saved[11],
            ),
        )
    },
)
