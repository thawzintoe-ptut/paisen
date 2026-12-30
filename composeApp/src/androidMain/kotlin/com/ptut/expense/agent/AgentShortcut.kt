package com.ptut.expense.agent

import android.content.Context
import android.content.Intent
import com.ptut.expense.domain.Direction
import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.shared.Currencies
import com.ptut.expense.domain.usage.UsageSource
import com.ptut.expense.onboarding.Onboarding
import com.ptut.expense.platform.work.scanForSlipsNow
import com.ptut.expense.platform.work.spokenNoticeId
import org.koin.core.context.GlobalContext
import kotlin.time.Clock
import kotlin.time.Instant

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
        intent.action == ACTION_ADD_EXPENSE || intent.action == ACTION_SAVED_EXPENSE || feature == FEATURE_ADD_EXPENSE -> {
            val app = applicationContext
            val notice = intent.spokenNoticeId()
            intent.filledSheet()?.let { sheet -> AgentInbox.offer(sheet, notice) { notice?.let(app::finishSheet) } }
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
        putExtra(EXTRA_DIRECTION, action.direction.name)
        action.amount?.let { putExtra(EXTRA_AMOUNT, it.toMinorUnits()) }
        putExtra(EXTRA_CATEGORY, action.categoryId)
        putExtra(EXTRA_SUB_CATEGORY, action.subCategoryId)
        putExtra(EXTRA_NOTE, action.memo)
        action.occurredAtEpochMillis?.let { putExtra(EXTRA_TIME, it) }
        putExtra(EXTRA_SAID_AT, System.currentTimeMillis())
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
        putExtra(EXTRA_SAID_AT, System.currentTimeMillis())
        putExtra(EXTRA_SOURCE, action.source?.wire)
    }

/** The launch intent for a saved expense Gemini was asked to change, delete or find. */
internal fun Context.openSavedIntent(action: ProposedAction.AboutSaved): Intent? =
    packageManager.getLaunchIntentForPackage(packageName)?.apply {
        setAction(ACTION_SAVED_EXPENSE)
        putExtra(EXTRA_FILLED, true)
        putExtra(EXTRA_SAID_AT, System.currentTimeMillis())
        when (action) {
            is ProposedAction.EditTransaction -> {
                putExtra(EXTRA_ROW, action.transactionId)
                action.amount?.let { putExtra(EXTRA_AMOUNT, it.toMinorUnits()) }
                putExtra(EXTRA_CATEGORY, action.categoryId)
                putExtra(EXTRA_SUB_CATEGORY, action.subCategoryId)
                putExtra(EXTRA_NOTE, action.memo)
                action.occurredAtEpochMillis?.let { putExtra(EXTRA_TIME, it) }
            }

            is ProposedAction.DeleteTransaction -> putExtra(EXTRA_ROW, action.transactionId).putExtra(EXTRA_DELETE, action.asks)

            is ProposedAction.FindInHistory -> putExtra(EXTRA_SEARCH, action.search)
        }
    }

/** The launch intent behind the Scan slips shortcut. Null when the app has no launcher. */
internal fun Context.openScanSlipsIntent(): Intent? =
    packageManager.getLaunchIntentForPackage(packageName)?.setAction(ACTION_SCAN_SLIPS)

/**
 * An empty sheet for the plain shortcut. Null for a filled one opened again from Recents, which would offer an old expense twice.
 * Any app can send this, so decimals that no currency has are dropped: the sheet cannot write an amount with them.
 */
internal fun Intent.filledSheet(): ProposedAction? {
    if (!getBooleanExtra(EXTRA_FILLED, false)) return ProposedAction.AddTransaction()
    if (flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return null
    if (action == ACTION_SAVED_EXPENSE) return aboutSaved()
    val amount = saidAmount()
    // With no day named it means now, so one opened on a later day keeps the day it was said.
    val occurredAt = getLongExtra(EXTRA_TIME, 0).takeIf { it > 0 }
        ?: saidAt().takeIf { it > 0 }?.let { Instant.fromEpochMilliseconds(it).whenAnEarlierDay(Clock.System.now()) }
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
        // A sheet kept by an older version names none, and was then always an expense.
        direction = Direction.entries.firstOrNull { it.name == getStringExtra(EXTRA_DIRECTION) } ?: Direction.Expense,
        amount = amount,
        categoryId = getStringExtra(EXTRA_CATEGORY),
        subCategoryId = getStringExtra(EXTRA_SUB_CATEGORY),
        memo = getStringExtra(EXTRA_NOTE),
        occurredAtEpochMillis = occurredAt,
        source = source,
    )
}

/** Another app can send this too, and still only the person's own tap on Save or Delete does anything. */
private fun Intent.aboutSaved(): ProposedAction.AboutSaved {
    val row = getStringExtra(EXTRA_ROW) ?: return ProposedAction.FindInHistory(getStringExtra(EXTRA_SEARCH))
    if (hasExtra(EXTRA_DELETE)) return ProposedAction.DeleteTransaction(row, asks = getBooleanExtra(EXTRA_DELETE, false))
    return ProposedAction.EditTransaction(
        transactionId = row,
        amount = saidAmount(),
        categoryId = getStringExtra(EXTRA_CATEGORY),
        subCategoryId = getStringExtra(EXTRA_SUB_CATEGORY),
        memo = getStringExtra(EXTRA_NOTE),
        occurredAtEpochMillis = getLongExtra(EXTRA_TIME, 0).takeIf { it > 0 },
    )
}

private fun Intent.saidAmount(): Satang? = getLongExtra(EXTRA_AMOUNT, 0).takeIf { it > 0 }?.let(Satang::ofMinorUnits)

internal fun Intent.saidAt(): Long = getLongExtra(EXTRA_SAID_AT, 0)

private const val ACTION_ADD_EXPENSE = "com.ptut.expense.action.ADD_EXPENSE"
private const val ACTION_SAVED_EXPENSE = "com.ptut.expense.action.SAVED_EXPENSE"
private const val ACTION_SCAN_SLIPS = "com.ptut.expense.action.SCAN_SLIPS"

/** App Actions passes the matched shortcut's id as `feature` (inline inventory). */
private const val EXTRA_FEATURE = "feature"
private const val FEATURE_ADD_EXPENSE = "add_expense"
private const val FEATURE_SCAN_SLIPS = "scan_slips"

private const val EXTRA_FILLED = "add-filled"
private const val EXTRA_FOR_GROUP = "add-for-group"
private const val EXTRA_GROUP = "add-group"
private const val EXTRA_DIRECTION = "add-direction"
private const val EXTRA_AMOUNT = "add-amount"
private const val EXTRA_DIGITS = "add-digits"
private const val NO_DIGITS = -1
private const val EXTRA_CURRENCY = "add-currency"
private const val EXTRA_CATEGORY = "add-category"
private const val EXTRA_SUB_CATEGORY = "add-sub-category"
private const val EXTRA_NOTE = "add-note"
private const val EXTRA_TIME = "add-time"
private const val EXTRA_SAID_AT = "add-said-at"
private const val EXTRA_SOURCE = "add-source"
private const val EXTRA_ROW = "saved-row"
private const val EXTRA_DELETE = "saved-delete"
private const val EXTRA_SEARCH = "saved-search"
