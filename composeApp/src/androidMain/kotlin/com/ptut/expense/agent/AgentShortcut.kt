package com.ptut.expense.agent

import android.content.Context
import android.content.Intent
import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.shared.Currencies
import com.ptut.expense.domain.usage.UsageSource
import com.ptut.expense.onboarding.Onboarding
import com.ptut.expense.platform.work.cancelSpokenNotice
import com.ptut.expense.platform.work.scanForSlipsNow
import com.ptut.expense.platform.work.spokenNoticeId
import org.koin.core.context.GlobalContext

/**
 * #206: the icon's two shortcuts, and the App Actions feature that names the same two
 * (`res/xml/shortcuts.xml` in androidApp). Each leaves an action in [AgentInbox] for the shell.
 *
 * Scan slips also asks for a run now: an app that was already open scanned when it opened, not
 * since. Before first run is answered there is no access to scan with, so it only opens the queue.
 */
fun Context.receiveAgentShortcut(intent: Intent) {
    val feature = intent.getStringExtra(EXTRA_FEATURE)
    when {
        intent.action == ACTION_ADD_EXPENSE || feature == FEATURE_ADD_EXPENSE -> {
            val app = applicationContext
            val notice = intent.spokenNoticeId()
            intent.filledSheet()?.let { sheet -> AgentInbox.offer(sheet) { notice?.let(app::cancelSpokenNotice) } }
        }

        intent.action == ACTION_SCAN_SLIPS || feature == FEATURE_SCAN_SLIPS -> {
            if (GlobalContext.get().get<Onboarding>().isFinished.value) scanForSlipsNow()
            AgentInbox.offer(ProposedAction.ScanSlips)
        }
    }
}

/** The launch intent that opens the Add sheet as [action] fills it, in a new process too. Null when the app has no launcher. */
internal fun Context.openFilledSheetIntent(action: ProposedAction.AddTransaction): Intent? =
    packageManager.getLaunchIntentForPackage(packageName)?.apply {
        setAction(ACTION_ADD_EXPENSE)
        putExtra(EXTRA_FILLED, true)
        action.amount?.let { putExtra(EXTRA_AMOUNT, it.toMinorUnits()) }
        putExtra(EXTRA_CATEGORY, action.categoryId)
        putExtra(EXTRA_SUB_CATEGORY, action.subCategoryId)
        putExtra(EXTRA_NOTE, action.memo)
        action.occurredAtEpochMillis?.let { putExtra(EXTRA_TIME, it) }
        putExtra(EXTRA_SOURCE, action.source?.wire)
    }

/** The same for a group's sheet. */
internal fun Context.openFilledSheetIntent(action: ProposedAction.AddGroupExpense): Intent? =
    packageManager.getLaunchIntentForPackage(packageName)?.apply {
        setAction(ACTION_ADD_EXPENSE)
        putExtra(EXTRA_FILLED, true)
        putExtra(EXTRA_FOR_GROUP, true)
        putExtra(EXTRA_GROUP, action.groupId)
        action.amount?.let { putExtra(EXTRA_AMOUNT, it.toMinorUnits()) }
        action.amountDigits?.let { putExtra(EXTRA_DIGITS, it) }
        putExtra(EXTRA_CURRENCY, action.currency)
        putExtra(EXTRA_NOTE, action.description)
        action.occurredAtEpochMillis?.let { putExtra(EXTRA_TIME, it) }
        putExtra(EXTRA_SOURCE, action.source?.wire)
    }

/**
 * An empty sheet for the plain shortcut. Null for a filled one opened again from Recents, which would offer an old expense twice.
 * Any app can send this, so decimals that no currency has are dropped: the sheet cannot write an amount with them.
 */
private fun Intent.filledSheet(): ProposedAction? {
    if (!getBooleanExtra(EXTRA_FILLED, false)) return ProposedAction.AddTransaction()
    if (flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return null
    val amount = getLongExtra(EXTRA_AMOUNT, 0).takeIf { it > 0 }?.let(Satang::ofMinorUnits)
    val occurredAt = getLongExtra(EXTRA_TIME, 0).takeIf { it > 0 }
    val source = UsageSource.entries.firstOrNull { it.wire == getStringExtra(EXTRA_SOURCE) }
    if (getBooleanExtra(EXTRA_FOR_GROUP, false)) {
        val digits = getIntExtra(EXTRA_DIGITS, NO_DIGITS).takeIf { digits -> Currencies.all.any { it.digits == digits } }
        return ProposedAction.AddGroupExpense(
            groupId = getStringExtra(EXTRA_GROUP),
            amount = amount,
            description = getStringExtra(EXTRA_NOTE),
            amountDigits = digits,
            currency = getStringExtra(EXTRA_CURRENCY)?.takeIf { code -> Currencies.all.any { it.code == code } },
            occurredAtEpochMillis = occurredAt,
            source = source,
        )
    }
    return ProposedAction.AddTransaction(
        amount = amount,
        categoryId = getStringExtra(EXTRA_CATEGORY),
        subCategoryId = getStringExtra(EXTRA_SUB_CATEGORY),
        memo = getStringExtra(EXTRA_NOTE),
        occurredAtEpochMillis = occurredAt,
        source = source,
    )
}

private const val ACTION_ADD_EXPENSE = "com.ptut.expense.action.ADD_EXPENSE"
private const val ACTION_SCAN_SLIPS = "com.ptut.expense.action.SCAN_SLIPS"

/** App Actions passes the matched shortcut's id as `feature` (inline inventory). */
private const val EXTRA_FEATURE = "feature"
private const val FEATURE_ADD_EXPENSE = "add_expense"
private const val FEATURE_SCAN_SLIPS = "scan_slips"

private const val EXTRA_FILLED = "add-filled"
private const val EXTRA_FOR_GROUP = "add-for-group"
private const val EXTRA_GROUP = "add-group"
private const val EXTRA_AMOUNT = "add-amount"
private const val EXTRA_DIGITS = "add-digits"
private const val NO_DIGITS = -1
private const val EXTRA_CURRENCY = "add-currency"
private const val EXTRA_CATEGORY = "add-category"
private const val EXTRA_SUB_CATEGORY = "add-sub-category"
private const val EXTRA_NOTE = "add-note"
private const val EXTRA_TIME = "add-time"
private const val EXTRA_SOURCE = "add-source"
