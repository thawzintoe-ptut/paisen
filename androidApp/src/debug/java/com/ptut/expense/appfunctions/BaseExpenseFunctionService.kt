package com.ptut.expense.appfunctions

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.appfunctions.AppFunctionDeclaration
import androidx.appfunctions.AppFunctionSerializable
import androidx.appfunctions.AppFunctionService
import androidx.appfunctions.AppFunctionServiceEntryPoint
import androidx.appfunctions.AppFunctionStringValueConstraint
import com.ptut.expense.MainActivity
import com.ptut.expense.addSpokenExpense
import com.ptut.expense.agent.SpokenExpense
import com.ptut.expense.agent.SpokenGroupExpense
import com.ptut.expense.receiveAddSharedExpense
import com.ptut.expense.spentIn

/**
 * #213: what Gemini can ask of PaiSeN on Android 16 and later, the same three things Siri can.
 * Each argument is words, so composeApp's `AgentFunctions.kt` reads it as `AgentIntents.kt` reads
 * Siri's. A clear expense is saved at once; a group expense only fills a sheet, and the person taps Save.
 *
 * Debug builds only, until Google's Early Access Program takes the app. KSP generates
 * `ExpenseFunctionService` from this class and `expense_functions.xml` from the KDoc below, which
 * is what Gemini reads, so it stays in English.
 */
@RequiresApi(Build.VERSION_CODES.BAKLAVA)
@AppFunctionServiceEntryPoint(
    serviceName = "ExpenseFunctionService",
    appFunctionXmlFileName = "expense_functions",
)
abstract class BaseExpenseFunctionService : AppFunctionService() {

    /**
     * Adds one expense to PaiSeN, the person's money app on this phone. People also call the app
     * "money", as in "money, add coffee 60"; that word is the app, not a category or a note. Saves
     * at once when the amount and category are clear. Otherwise nothing is saved and a filled sheet
     * is returned to open. The same expense sent again within ten seconds is taken as a repeat and
     * saved once, so for two of the same thing add one expense with the total.
     *
     * @param amount The number the person said, for example "60" or "1250.50". A currency they named goes in currency.
     * @param category What the money was for in the person's own words, for example "coffee" or "taxi".
     * @param note Extra words the person said about it, for example "with Mai". Leave out when there are none.
     * @param day "yesterday", or the day as yyyy-MM-dd when the person named another one. Leave out for today.
     * @param currency The ISO 4217 code of the currency the person named, for example "THB" for baht or
     * "USD" for dollars. Always send it when they named one: without it, five dollars is saved as five
     * of the person's home currency. Leave out only when they named none.
     * @return Whether it was saved, a sentence to tell the person, and the sheet to open when it was not.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun addTransaction(
        amount: String? = null,
        category: String? = null,
        note: String? = null,
        day: String? = null,
        currency: String? = null,
    ): AddedExpense {
        val reply = addSpokenExpense(SpokenExpense(amount, category, note, day, currency))
        return AddedExpense(saved = reply.saved, message = reply.message, intentToOpen = reply.sheet)
    }

    /**
     * Says how much the person spent. Read only: nothing in the app changes.
     *
     * @param period "today", "week" for this week from Monday, or "month" for this month so far.
     * @return The amount spent in that period.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun spendSummary(
        @AppFunctionStringValueConstraint(enumValues = ["today", "week", "month"])
        period: String,
    ): SpendSummary = SpendSummary(spent = spentIn(period), period = period)

    /**
     * Fills in a new shared expense in one of the person's PaiSeN groups for them to check.
     * Nothing is saved until they tap Save in the app.
     *
     * @param group The group's name as said, for example "Chiang Mai trip".
     * @param amount The number the person said, for example "450". A currency they named goes in currency.
     * @param description What the money was for, for example "dinner".
     * @param day "yesterday", or the day as yyyy-MM-dd when the person named another one. Leave out for today.
     * @param currency The ISO 4217 code of the currency the person named, for example "THB" for baht or
     * "USD" for dollars. Always send it when they named one. Leave out only when they named none.
     * @return The filled shared-expense sheet to open.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun addGroupExpense(
        group: String? = null,
        amount: String? = null,
        description: String? = null,
        day: String? = null,
        currency: String? = null,
    ): SheetToOpen {
        receiveAddSharedExpense(SpokenGroupExpense(group, amount, description, day, currency))
        return SheetToOpen(intentToOpen = openApp())
    }

    /** The shell opens whatever `AgentInbox` holds once it has drawn, as it does for Siri. */
    private fun openApp(): PendingIntent = PendingIntent.getActivity(
        this,
        OPEN_SHEET_REQUEST,
        Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private companion object {
        const val OPEN_SHEET_REQUEST = 213
    }
}

/** What happened to the expense. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class AddedExpense(
    /** True only when the expense is stored. */
    val saved: Boolean,
    /** Tell the person this. */
    val message: String,
    /** Opens the filled sheet when the expense was not saved. */
    val intentToOpen: PendingIntent?,
)

/** A sheet in PaiSeN, filled in and waiting for the person to check it and tap Save. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class SheetToOpen(
    /** Opens PaiSeN on the filled sheet. */
    val intentToOpen: PendingIntent,
)

/** What the person spent in one period. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class SpendSummary(
    /** The total spent, as the app shows it, for example "฿1,250". */
    val spent: String,
    /** The period it covers: "today", "week" or "month". */
    val period: String,
)
