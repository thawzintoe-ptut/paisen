package com.ptut.expense.shared

import com.ptut.expense.domain.Category
import com.ptut.expense.domain.Home
import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.Separators
import com.ptut.expense.domain.SubCategory
import com.ptut.expense.domain.formatCompact
import com.ptut.expense.domain.groupThousands
import com.ptut.expense.domain.shared.Currencies
import com.ptut.expense.domain.shared.QuickSplit
import com.ptut.expense.domain.shared.SharedGroup
import com.ptut.expense.domain.shared.SplitCheck
import com.ptut.expense.domain.shared.SplitMember
import com.ptut.expense.domain.shared.SplitMode
import com.ptut.expense.domain.shared.WHOLE_PERCENT
import com.ptut.expense.domain.shared.convertOrNull
import com.ptut.expense.domain.shared.dropsShareDecimal
import com.ptut.expense.domain.shared.formatMinor
import com.ptut.expense.domain.shared.formatMinorCompact
import com.ptut.expense.domain.shared.inOddUnitOrder
import com.ptut.expense.domain.shared.money
import com.ptut.expense.domain.shared.moneyFormat
import com.ptut.expense.domain.shared.percentText
import com.ptut.expense.domain.shared.wholeShares
import com.ptut.expense.domain.under
import com.ptut.expense.locale.AppText
import com.ptut.expense.locale.inAppDigits

/** Add expense's screen, worked out from the form, the group and its [members]. No coroutines, no repository. */
internal class AddExpenseUiMapper(
    private val categories: List<Category>,
    private val isEdit: Boolean,
    private val subCategories: List<SubCategory> = emptyList(),
    private val categoryUsage: Map<String, Int> = emptyMap(),
) {

    /** [everyone] is who could be in the split; [members] is who the form's own mode covers. */
    fun ready(group: SharedGroup, form: ExpenseForm, members: List<SplitMember>, everyone: List<SplitMember> = members): AddExpenseUiState.Ready {
        val text = AppText.copy.shared.expense
        val you = AppText.copy.common.you
        val amount = form.amountMinor()
        val inGroup = form.inGroupMoney(group)
        val own = !form.loaded || form.currency.code == group.currency
        val symbol = group.money.symbol
        val check = form.checkIn(group, members)
        val payerId = form.payerMemberId ?: group.meMemberId
        val category = categories.firstOrNull { it.id == form.categoryId }
        val unit = form.currency.rateUnit
        val missing = missingFor(group, form, amount, inGroup, check)
        val meaning = if (check?.complete == true && inGroup != null) meaning(group, form, check, inGroup) else null

        return AddExpenseUiState.Ready(
            form = form,
            isEdit = isEdit,
            groupLine = text.groupLine(group.name, members.size),
            currencies = Currencies.all,
            amountShown = form.amountText.ifEmpty { "0" }.inAppDigits(),
            // The rate stands in its field above, and the line under Save asks for it while it is missing.
            groupMoneyLine = inGroup?.takeUnless { own }?.let { "≈ ${it.formatCompact(group.moneyFormat())}" },
            rateUnitLabel = if (own) null else text.ratePer(symbol, formatUnit(unit), form.currency.code),
            categories = categories,
            categoryUsage = categoryUsage,
            subCategories = subCategories.under(form.categoryId),
            categoryName = category?.name,
            categoryIcon = category?.icon,
            payers = members.map { SplitRowUiModel(it.id, name = group.displayName(it.id), face = group.face(it.id), text = "", part = "") },
            payerName = payerId?.let { group.displayName(it) } ?: you,
            splitLabel = text.splitLabel(form.splitMode.label(), members.size),
            resultLine = resultLine(group, form, check, inGroup),
            resultTone = meaning?.second ?: BalanceTone.Settled,
            meaning = meaning?.first,
            split = splitModel(group, form, members, check, amount),
            quick = if (everyone.size > 2) facesModel(group, form, members, everyone) else rowsModel(group, form, members),
            canSave = form.loaded && !form.saving && missing == null,
            lockedLine = if (form.locked) text.locked else null,
            hint = missing.takeIf { form.loaded && !form.saving },
            historyLine = inGroup?.takeIf { missing == null }?.let { historyLine(group, form, it) },
        )
    }

    /** As the repository decides it: a new bill I paid writes my own row, and a purchase someone else paid takes it out. */
    private fun historyLine(group: SharedGroup, form: ExpenseForm, inGroup: Satang): String? {
        val text = AppText.copy.shared.expense
        val payer = form.payerMemberId ?: group.meMemberId ?: return null
        return when {
            isEdit -> null
            form.locked -> text.leavesHistory(group.displayName(payer)).takeIf { group.paidByOther(payer) }
            else -> text.alsoInHistory(inGroup.formatCompact(group.moneyFormat())).takeIf { group.isMe(payer) && group.currency == Home.money.code }
        }
    }

    /** #216: the first thing Save still needs, in the order the form asks for it; null when nothing. */
    private fun missingFor(group: SharedGroup, form: ExpenseForm, amount: Long?, inGroup: Satang?, check: SplitCheck?): String? {
        val text = AppText.copy.shared.expense
        return when {
            amount == null || amount <= 0 -> text.hintAmount

            inGroup == null -> text.hintRate(group.currency)

            form.categoryId == null -> text.hintCategory

            check?.complete != true -> text.hintSplit

            // A group with no "you" name has no default payer, and Save would do nothing.
            form.payerMemberId == null && group.meMemberId == null -> text.hintPayer

            else -> null
        }
    }

    /** "₫462,500 each · you owe Tom ฿640" (p28): the split, and what it means for you. */
    private fun resultLine(group: SharedGroup, form: ExpenseForm, check: SplitCheck?, inGroup: Satang?): String? {
        if (check == null || !check.complete || inGroup == null) return null
        val part = check.parts.values.takeIf { it.size > 1 }?.distinct()?.singleOrNull()
        val meaning = meaning(group, form, check, inGroup)?.first
        // Two people sharing equally, or someone else paying: what you owe or are owed is that one part, so it is said once.
        val saidOnce = part != null && meaning != null && form.currency.code == group.currency && part == myPart(group, form, check)
        val each = part?.takeUnless { saidOnce }?.let { AppText.copy.shared.expense.each(formatMinorCompact(it, form.currency)) }
        return listOfNotNull(each, meaning).joinToString(Separators.DOT)
    }

    /** What [meaning] counts, in the expense's money: my share, or the others' when I paid. */
    private fun myPart(group: SharedGroup, form: ExpenseForm, check: SplitCheck): Long? {
        val me = group.meMemberId ?: return null
        val mine = check.parts[me] ?: 0L
        return if ((form.payerMemberId ?: me) == me) form.amountMinor()?.minus(mine) else mine
    }

    /** What a complete split means for this phone's member, and which way the money goes. */
    private fun meaning(group: SharedGroup, form: ExpenseForm, check: SplitCheck, inGroup: Satang): Pair<String, BalanceTone>? {
        val me = group.meMemberId ?: return null
        val amount = form.amountMinor() ?: return null
        val text = AppText.copy.shared
        val payer = form.payerMemberId ?: me
        val money = group.moneyFormat()
        val myShareMinor = check.parts[me] ?: 0L
        val myShare = if (amount == 0L) Satang.Zero else convertOrNull(myShareMinor, form.currency, form.rateIn(group), group.money) ?: return null
        return when {
            payer == me && myShareMinor < amount -> text.expense.owedAmount((inGroup - myShare).formatCompact(money)) to BalanceTone.Owed
            payer != me && myShareMinor > 0 -> text.expense.oweTo(group.displayName(payer), myShare.formatCompact(money)) to BalanceTone.Owe
            payer != me -> text.expense.notInThis to BalanceTone.Settled
            else -> text.allYours to BalanceTone.Settled
        }
    }

    /** A group of two: four rows that name the payer. A locked payer (#186) leaves out the other one's. */
    private fun rowsModel(group: SharedGroup, form: ExpenseForm, members: List<SplitMember>): QuickSplitUiModel.Rows {
        val copy = AppText.copy
        val text = copy.shared.expense
        val ordered = members.inOddUnitOrder()
        val payerId = form.payerMemberId ?: group.meMemberId ?: ordered.firstOrNull()?.id.orEmpty()
        val current = form.quickIn(group, members)
        val named = ordered.size == 2 && ordered.first().isMe
        val payers = if (form.payerLocked) ordered.filter { it.id == payerId } else ordered

        fun label(payer: SplitMember, choice: QuickSplit): String = when {
            choice == QuickSplit.Equally && payer.isMe -> text.quickYouEqual
            choice == QuickSplit.Equally -> text.quickOtherEqual(group.displayName(payer.id))
            payer.isMe -> text.quickYouFull
            else -> text.quickOtherFull(group.displayName(payer.id))
        }

        fun row(payer: SplitMember, choice: QuickSplit): QuickRowUiModel {
            val tried = form.withQuick(payer.id, choice, members)
            val check = tried.checkIn(group, members)?.takeIf { it.complete }
            val inGroup = tried.inGroupMoney(group)
            val meaning = if (check != null && inGroup != null) meaning(group, tried, check, inGroup) else null
            return QuickRowUiModel(
                payerId = payer.id,
                choice = choice,
                label = when {
                    named -> label(payer, choice)
                    choice == QuickSplit.Equally -> text.splitLabel(copy.shared.modeEqually, members.size)
                    else -> text.quickFull
                },
                result = meaning?.first,
                owe = meaning?.second == BalanceTone.Owe,
                selected = current == choice && payer.id == payerId,
            )
        }

        val choices = if (ordered.size > 1) QuickSplit.entries else listOf(QuickSplit.Equally)
        val shown = if (named) payers else payers.filter { it.id == payerId }
        val chosen = ordered.firstOrNull { it.id == payerId }
        val paid = if (chosen == null || chosen.isMe) copy.shared.repeat.youPaid else copy.shared.repeat.paid(group.displayName(chosen.id))
        val byHand = "$paid${Separators.DOT}${text.splitLabel(form.splitMode.label(), members.size)}"
        return QuickSplitUiModel.Rows(
            summary = if (current != null && chosen != null) label(chosen, current) else byHand,
            chips = if (named) emptyList() else payers.map { PayerChipUiModel(it.id, group.displayName(it.id), it.id == payerId) },
            rows = shown.flatMap { payer -> choices.map { row(payer, it) } },
            moreHint = if (current == null) {
                text.splitLabel(form.splitMode.label(), members.size)
            } else {
                listOf(SplitMode.Exact, SplitMode.Percent, SplitMode.Shares).joinToString(Separators.DOT) { it.label() }
            },
            moreSelected = current == null,
        )
    }

    /** Three or more: who is in an equal split, or each part of one set by hand. */
    private fun facesModel(group: SharedGroup, form: ExpenseForm, members: List<SplitMember>, everyone: List<SplitMember>): QuickSplitUiModel.Faces {
        val among = form.equalAmong(group, members)
        val check = form.checkIn(group, members)
        val complete = check?.complete == true
        return QuickSplitUiModel.Faces(
            payerFace = group.face((form.payerMemberId ?: group.meMemberId).orEmpty()),
            mode = if (among != null) SplitMode.Equally else form.splitMode,
            people = everyone.inOddUnitOrder().map { person ->
                val part = check?.parts?.get(person.id)?.takeIf { it > 0 }
                // While parts are still being typed, a missing one is not yet someone left out.
                val included = if (among != null) person.id in among else part != null || !complete
                QuickPersonUiModel(
                    memberId = person.id,
                    name = group.displayName(person.id),
                    face = group.face(person.id),
                    amount = part?.let { formatMinorCompact(it, form.currency) },
                    included = included,
                    canChange = among != null && (!included || among.size > 1),
                )
            },
        )
    }

    private fun splitModel(group: SharedGroup, form: ExpenseForm, members: List<SplitMember>, check: SplitCheck?, amount: Long?): SplitUiModel {
        val total = amount ?: 0L
        val left = check?.left ?: 0L
        val showCheck = check != null && !check.complete && (form.splitMode == SplitMode.Exact || form.splitMode == SplitMode.Percent)
        val lastName = form.lastEdited?.let { group.displayName(it) }
        val text = AppText.copy.shared.expense
        return SplitUiModel(
            title = text.splitTitle(formatMinor(total, form.currency)),
            mode = form.splitMode,
            rows = members.map { member ->
                SplitRowUiModel(
                    memberId = member.id,
                    name = group.displayName(member.id),
                    face = group.face(member.id),
                    text = form.weightTexts[member.id].orEmpty(),
                    part = check?.parts?.get(member.id)?.let { formatMinor(it, form.currency) } ?: formatMinor(0, form.currency),
                    detail = weightDetail(group, form, form.weightTexts[member.id].orEmpty(), check?.parts?.get(member.id) ?: 0L).takeIf { amount != null },
                )
            },
            leftTitle = if (!showCheck) {
                null
            } else if (form.splitMode == SplitMode.Exact) {
                if (left >= 0) text.leftToAssign(formatMinor(left, form.currency)) else text.tooMuch(formatMinor(-left, form.currency))
            } else {
                if (left >= 0) text.leftToAssign(shownPercent(left)) else text.tooMuch(shownPercent(-left))
            },
            leftBody = if (!showCheck) {
                null
            } else if (form.splitMode == SplitMode.Exact) {
                text.splitSoFar(formatMinor(check?.assigned ?: 0, form.currency), formatMinor(total, form.currency))
            } else {
                text.splitSoFar(shownPercent(check?.assigned ?: 0), shownPercent(WHOLE_PERCENT))
            },
            giveToLabel = if (showCheck && lastName != null && left > 0) text.giveTo(lastName) else null,
            progress = when {
                check == null -> 0f
                check.target > 0 -> (check.assigned.coerceAtLeast(0).toFloatRatio(check.target))
                else -> if (check.complete) 1f else 0f
            },
            complete = check?.complete == true,
        )
    }

    /**
     * #218: under a Percent or Shares field, what that person pays ("฿320", or "$12.00 · ≈ ฿410"),
     * and "1.5 counts as 1" when Shares drops a decimal.
     */
    private fun weightDetail(group: SharedGroup, form: ExpenseForm, typed: String, partMinor: Long): String? {
        if (form.splitMode != SplitMode.Percent && form.splitMode != SplitMode.Shares) return null
        val pays = listOfNotNull(
            formatMinor(partMinor, form.currency),
            form.rateIn(group)?.let { rate -> convertOrNull(partMinor, form.currency, rate, group.money)?.let { "≈ ${it.formatCompact(group.moneyFormat())}" } },
        ).joinToString(Separators.DOT)
        val dropped = form.splitMode == SplitMode.Shares && dropsShareDecimal(typed)
        return if (dropped) "${AppText.copy.shared.expense.countsAs(typed.inAppDigits(), wholeShares(typed).toString().inAppDigits())}${Separators.DOT}$pays" else pays
    }
}

fun SplitMode.label(): String {
    val text = AppText.copy.shared
    return when (this) {
        SplitMode.Equally -> text.modeEqually
        SplitMode.Exact -> text.modeExact
        SplitMode.Percent -> text.modePercent
        SplitMode.Shares -> text.modeShares
    }
}

private fun formatUnit(unit: Long): String = groupThousands(unit).inAppDigits()

private fun shownPercent(basisPoints: Long): String = "${percentText(basisPoints).inAppDigits()}%"

/** A progress bar's fill, the one place a count meets a float: nothing spendable comes back out. */
private fun Long.toFloatRatio(of: Long): Float = if (of <= 0L) 0f else (this * PROGRESS_STEPS / of).coerceIn(0L, PROGRESS_STEPS) / PROGRESS_STEPS_F

private const val PROGRESS_STEPS = 1_000L
private const val PROGRESS_STEPS_F = 1_000f
