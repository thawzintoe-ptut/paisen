package com.ptut.expense.appfunctions

import android.app.PendingIntent
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.appfunctions.AppFunctionDeclaration
import androidx.appfunctions.AppFunctionSerializable
import androidx.appfunctions.AppFunctionService
import androidx.appfunctions.AppFunctionServiceEntryPoint
import com.ptut.expense.SpokenReply
import com.ptut.expense.addSpokenExpense
import com.ptut.expense.agent.SpokenExpense
import com.ptut.expense.agent.SpokenGroupExpense
import com.ptut.expense.askToDeleteExpense
import com.ptut.expense.editSavedExpense
import com.ptut.expense.receiveAddSharedExpense
import com.ptut.expense.scanSlipsScreen

/**
 * #213: what Gemini can ask of PaiSeN on Android 16 and later. Each argument is words, so
 * composeApp's `AgentFunctions.kt` reads it as `AgentIntents.kt` reads Siri's. With `gemini_save_on`
 * a clear expense is saved at once; anything else only fills a sheet, and the person taps Save. A saved
 * expense is never changed or deleted from here: Google allows only functions that destroy nothing.
 *
 * Nothing here says what was spent: Google asks functions not to return financial details. Keep every
 * function in this class: with a second service, calls to both failed on Android 16.
 *
 * KSP generates `ExpenseFunctionService` from this class and `expense_functions.xml` from the KDoc
 * below, which is what Gemini reads, so it stays in English.
 */
@RequiresApi(Build.VERSION_CODES.BAKLAVA)
@AppFunctionServiceEntryPoint(
    serviceName = "ExpenseFunctionService",
    appFunctionXmlFileName = "expense_functions",
)
abstract class BaseExpenseFunctionService : AppFunctionService() {

    /**
     * Adds one expense to PaiSeN, the person's money app on this phone. People also call the app
     * "money", as in "money, add coffee 60"; that word is the app, not a category or a note. Often
     * nothing is saved yet, and a filled sheet is returned for the person to check and save. Say the
     * expense is saved only when saved is true. The same expense sent again within ten seconds is taken
     * as a repeat, so for two of the same thing add one expense with the total. To correct an expense
     * that is already saved, use editTransaction instead.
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
    ): AddedExpense = addSpokenExpense(SpokenExpense(amount, category, note, day, currency)).toAddedExpense()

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
     * @return That it is not saved yet, a sentence to tell the person, and the filled sheet to open.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun addGroupExpense(
        group: String? = null,
        amount: String? = null,
        description: String? = null,
        day: String? = null,
        currency: String? = null,
    ): AddedExpense = receiveAddSharedExpense(SpokenGroupExpense(group, amount, description, day, currency)).toAddedExpense()

    /**
     * Opens one saved expense in PaiSeN with the person's changes filled in, as in "change my coffee to
     * 70" or "the taxi was yesterday". Nothing changes until they check it and tap Save in the app, so
     * never say that it is changed. When PaiSeN cannot tell which expense they mean, it shows them a
     * list to pick from. Not for an expense that addTransaction answered is not saved yet: tell them to
     * correct that one in the sheet PaiSeN opens.
     *
     * @param expense What the person calls the saved expense, its name only, for example "coffee". Leave
     * out expense, expenseAmount and expenseDay only when they mean the last one they added with you.
     * @param expenseAmount The amount it has now, when they said it, for example "60" in "change the 60 baht coffee to 70".
     * @param expenseDay The day it has now, when they said it: "today", "yesterday", or yyyy-MM-dd.
     * @param newAmount The amount it should have, for example "70". A currency they named goes in currency.
     * @param newCategory What the money was for instead, in the person's own words, for example "groceries".
     * @param newNote The note it should have in place of the old one, for example "with Mai".
     * @param newDay The day it should have: "today", "yesterday", or yyyy-MM-dd.
     * @param currency The ISO 4217 code of the currency the person named for the new amount, for example
     * "THB" for baht. Always send it when they named one. Leave out only when they named none.
     * Leave out every new value they did not ask to change.
     * @return That nothing has changed yet, a sentence to tell the person, and the screen to open.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun editTransaction(
        expense: String? = null,
        expenseAmount: String? = null,
        expenseDay: String? = null,
        newAmount: String? = null,
        newCategory: String? = null,
        newNote: String? = null,
        newDay: String? = null,
        currency: String? = null,
    ): ExpenseToCheck = editSavedExpense(
        which = SpokenExpense(amount = expenseAmount, category = expense, day = expenseDay),
        to = SpokenExpense(newAmount, newCategory, newNote, newDay, currency),
    ).toExpenseToCheck()

    /**
     * Opens one saved expense in PaiSeN and asks the person there whether to delete it. This deletes
     * nothing: only their own tap on Delete in the app does, so never say that it is deleted. When
     * PaiSeN cannot tell which expense they mean, it shows them a list to pick from. Not for an expense
     * that addTransaction answered is not saved yet: they only close the sheet PaiSeN opens.
     *
     * @param expense What the person calls the saved expense, its name only, for example "coffee". Leave
     * out all three only when they mean the last one they added with you.
     * @param expenseAmount The amount it has, when they said it, for example "85" in "delete the 85 baht taxi".
     * @param expenseDay The day it has, when they said it: "today", "yesterday", or yyyy-MM-dd.
     * @return That nothing has changed yet, a sentence to tell the person, and the screen to open.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun askToDeleteTransaction(
        expense: String? = null,
        expenseAmount: String? = null,
        expenseDay: String? = null,
    ): ExpenseToCheck = askToDeleteExpense(SpokenExpense(amount = expenseAmount, category = expense, day = expenseDay)).toExpenseToCheck()

    /**
     * Looks for new bank slips in the person's photos and shows the ones waiting to be checked in
     * PaiSeN. The slips are read inside the app, and nothing about them is returned.
     *
     * @return The screen to open, which starts the search.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun scanSlips(): SlipsScreen = SlipsScreen(intentToOpen = scanSlipsScreen())

    private fun SpokenReply.toAddedExpense() = AddedExpense(saved = saved, message = message, intentToOpen = sheet)

    private fun SpokenReply.toExpenseToCheck() = ExpenseToCheck(message = message, intentToOpen = sheet)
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

/** A saved expense that waits for the person's own tap. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class ExpenseToCheck(
    /** Tell the person this. */
    val message: String,
    /** Opens the expense, or a list to pick it from. Null when the open app already shows it. */
    val intentToOpen: PendingIntent?,
)

/** Where new slips show up. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class SlipsScreen(
    /** Opens the slips waiting to be checked, and starts looking for new ones. */
    val intentToOpen: PendingIntent?,
)
