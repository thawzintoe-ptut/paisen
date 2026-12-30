package com.ptut.expense.shared

import com.ptut.expense.domain.Category
import com.ptut.expense.domain.SubCategory
import com.ptut.expense.domain.categories.CategoryChips
import com.ptut.expense.domain.categories.chips
import com.ptut.expense.domain.shared.Currency
import com.ptut.expense.domain.shared.QuickSplit
import com.ptut.expense.domain.shared.SplitMode

/** [name] is "You" for you, and [face] keeps the name behind it. [detail] is #218's line under a Percent or Shares field: the amount, and a dropped decimal. */
data class SplitRowUiModel(val memberId: String, val name: String, val face: MemberFace, val text: String, val part: String, val detail: String? = null)

data class SplitUiModel(
    val title: String,
    val mode: SplitMode,
    val rows: List<SplitRowUiModel>,
    /** p29's check card, or null when the split adds up. */
    val leftTitle: String?,
    val leftBody: String?,
    val giveToLabel: String?,
    val progress: Float,
    val complete: Boolean,
)

/** One tap in the Paid by and split sheet: who paid and how it splits, with what that means for you. */
data class QuickRowUiModel(
    val payerId: String,
    val choice: QuickSplit,
    val label: String,
    val result: String?,
    /** The result is money you owe, so the view paints it in the owe colour. */
    val owe: Boolean,
    val selected: Boolean,
)

/** One person in a group of three or more: their part, or null while there is no amount or they are out of it. */
data class QuickPersonUiModel(
    val memberId: String,
    val name: String,
    val face: MemberFace,
    val amount: String?,
    val included: Boolean,
    /** False for the last one in, since a bill is always split with someone, and in a split set by hand. */
    val canChange: Boolean,
)

data class PayerChipUiModel(val memberId: String, val name: String, val selected: Boolean)

/** The card for who paid and how it splits. */
sealed interface QuickSplitUiModel {

    /** A group of two: one line on the card, and a row per choice in the sheet behind it. */
    data class Rows(
        /** The card's line: the chosen row's words, or payer and mode for a split set by hand. */
        val summary: String,
        /** Empty when you are one of the two, since the four rows name the payer themselves. */
        val chips: List<PayerChipUiModel>,
        val rows: List<QuickRowUiModel>,
        /** Under More options: the modes behind it, or the split set by hand. */
        val moreHint: String,
        val moreSelected: Boolean,
    ) : QuickSplitUiModel

    /** Three or more: a face each, on the card itself. */
    data class Faces(
        val payerFace: MemberFace,
        /** Equally for any equal split, also one that leaves someone out, which the form keeps as Shares. */
        val mode: SplitMode,
        val people: List<QuickPersonUiModel>,
    ) : QuickSplitUiModel
}

sealed interface AddExpenseUiState {
    /** The groups are not read yet; "gone" waits for the real answer, as on the group's own screen. */
    data object Loading : AddExpenseUiState

    data object Missing : AddExpenseUiState

    data class Ready(
        val form: ExpenseForm,
        val isEdit: Boolean,
        val groupLine: String,
        val currencies: List<Currency>,
        val amountShown: String,
        /** "≈ ฿2,560 at ฿1.38 per 1,000 ₫, saved with the expense", or null in the group's own money (#48). */
        val groupMoneyLine: String?,
        val rateUnitLabel: String?,
        val categories: List<Category>,
        val categoryUsage: Map<String, Int> = emptyMap(),
        /** The chosen category's own, or none, which draws no box (#111). */
        val subCategories: List<SubCategory> = emptyList(),
        val categoryName: String?,
        val categoryIcon: String?,
        val payers: List<SplitRowUiModel>,
        val payerName: String,
        val splitLabel: String,
        val resultLine: String?,
        /** Which way [resultLine] goes for you. Settled when no money moves. */
        val resultTone: BalanceTone,
        /** The result line's second half, "you are owed ฿320", which the save toast says once more. */
        val meaning: String? = null,
        val split: SplitUiModel,
        val quick: QuickSplitUiModel,
        val canSave: Boolean,
        /** #186: why the locked fields can't change here, or null when nothing is locked. */
        val lockedLine: String? = null,
        /** #216: what is missing while Save is dark, or null. */
        val hint: String? = null,
        /** "The full ฿1,180 also goes in your History", when saving writes a row there. */
        val historyLine: String? = null,
        /** #214: something differs from how the screen opened, so leaving asks first. */
        val changed: Boolean = false,
    ) : AddExpenseUiState {
        val chips: CategoryChips get() = categories.chips(categories.firstOrNull { it.id == form.categoryId }, categoryUsage)
    }
}
