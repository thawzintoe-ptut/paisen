package com.ptut.expense.shared

import com.ptut.expense.domain.Category
import com.ptut.expense.domain.SubCategory
import com.ptut.expense.domain.shared.Member
import com.ptut.expense.domain.shared.SharedGroup
import com.ptut.expense.domain.shared.SplitMode
import com.ptut.expense.domain.shared.membersToSplit
import com.ptut.expense.domain.shared.money
import com.ptut.expense.locale.AppText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull

class AddExpenseUiMapperTest {

    private val categories = Category.seed()
    private val mapper = AddExpenseUiMapper(categories, isEdit = false)

    @Test
    fun `exact shares that miss the total say so`() {
        val split = ready(form(amount = "100", mode = SplitMode.Exact, weights = mapOf("me" to "30", "aye" to "30"))).split

        assertNotNull(split.leftTitle)
        assertEquals(false, split.complete)
    }

    @Test
    fun `a percent split short of a hundred says what is left and saves nothing`() {
        val ready = ready(form(amount = "100", mode = SplitMode.Percent, weights = mapOf("me" to "60")))

        assertEquals(false, ready.split.complete)
        assertEquals(false, ready.canSave)
        assertEquals(AppText.copy.shared.expense.leftToAssign("40%"), ready.split.leftTitle)
    }

    @Test
    fun `a share with a decimal says 1 point 5 counts as 1`() {
        val ready = ready(form(amount = "90", mode = SplitMode.Shares, weights = mapOf("me" to "1.5", "aye" to "1")))

        val mine = ready.split.rows.single { it.memberId == "me" }
        assertEquals("1.5 counts as 1 · ฿45.00", mine.detail)
    }

    /** TalkBack read "You's percent". */
    @Test
    fun `the reader's own field is read aloud as theirs`() {
        val label = AppText.copy.shared.expense.weightLabel

        assertEquals("Your percent", label(AppText.copy.common.you, SplitMode.Percent.label()))
        assertEquals("Aye's percent", label("Aye", SplitMode.Percent.label()))
    }

    @Test
    fun `an equal split that does not divide hands the odd satang to one person`() {
        val bo = Member(id = "bo", groupId = "g1", name = "Bo", personId = null)
        val ready = ready(form(amount = "100"), group = flat12.copy(members = flat12.members + bo))

        assertEquals(listOf("฿33.33", "฿33.33", "฿33.34"), ready.split.rows.map { it.part }.sorted())
        assertEquals("you are owed ฿66.66", ready.resultLine)
    }

    /** The form keeps "all but Mali" as one share each, but to the reader it is still an equal split. */
    @Test
    fun `leaving someone out still reads as split equally`() {
        val faces = faces(form(amount = "100", mode = SplitMode.Shares, weights = mapOf("me" to "1", "aye" to "1")))

        assertEquals(SplitMode.Equally, faces.mode)
        assertEquals(mapOf("me" to "฿50", "aye" to "฿50", "mali" to null), faces.people.associate { it.memberId to it.amount })
        assertEquals(listOf("mali"), faces.people.filterNot { it.included }.map { it.memberId })
    }

    @Test
    fun `the last person in the split cannot be taken out`() {
        val faces = faces(form(amount = "100", mode = SplitMode.Shares, weights = mapOf("aye" to "1")))

        assertEquals(mapOf("me" to true, "aye" to false, "mali" to true), faces.people.associate { it.memberId to it.canChange })
    }

    @Test
    fun `an exact split shows its parts and no face can change it`() {
        val faces = faces(form(amount = "100", mode = SplitMode.Exact, weights = mapOf("me" to "70", "aye" to "30")))

        assertEquals(SplitMode.Exact, faces.mode)
        assertEquals(mapOf("me" to "฿70", "aye" to "฿30", "mali" to null), faces.people.associate { it.memberId to it.amount })
        assertEquals(emptyList(), faces.people.filter { it.canChange })
    }

    @Test
    fun `an exact split still being typed leaves nobody out`() {
        val faces = faces(form(amount = "100", mode = SplitMode.Exact, weights = mapOf("me" to "70")))

        assertEquals(emptyList(), faces.people.filterNot { it.included })
    }

    @Test
    fun `a face is drawn from the stored name and yours still says You`() {
        val me = faces(form(amount = "100")).people.single { it.memberId == "me" }

        assertEquals(AppText.copy.common.you to "Ko Ko", me.name to me.face.name)
    }

    @Test
    fun `two people with one name are told apart wherever the bill names them`() {
        val ready = ready(form(amount = "90"), group = twoThaws)
        val told = mapOf("me" to AppText.copy.common.you, "thaw1" to "Thaw", "thaw2" to "Thaw (2)")

        assertEquals(told, ready.payers.associate { it.memberId to it.name })
        assertEquals(told, assertIs<QuickSplitUiModel.Faces>(ready.quick).people.associate { it.memberId to it.name })
        assertEquals(told, ready.split.rows.associate { it.memberId to it.name })
        // The picture still comes from the stored name, so it is the same on every screen.
        assertEquals(listOf("Thaw", "Thaw"), ready.payers.filter { it.memberId != "me" }.map { it.face.name })
    }

    @Test
    fun `a group of two keeps its rows`() {
        assertIs<QuickSplitUiModel.Rows>(ready(form(amount = "100")).quick)
    }

    private fun faces(form: ExpenseForm) = assertIs<QuickSplitUiModel.Faces>(ready(form, group = flatOfThree).quick)

    private fun form(amount: String, mode: SplitMode = SplitMode.Equally, weights: Map<String, String> = emptyMap()) = ExpenseForm(
        currency = flat12.money,
        amountText = amount,
        categoryId = categories.first().id,
        payerMemberId = "me",
        splitMode = mode,
        weightTexts = weights,
        loaded = true,
    )

    @Test
    fun `the chips lead with the chosen category and then the most used`() {
        val used = AddExpenseUiMapper(categories, isEdit = false, categoryUsage = mapOf("transport" to 5, "other" to 3, "bills" to 1))

        val chips = ready(form(amount = "100").copy(categoryId = "food"), mapper = used).chips

        assertEquals(listOf("food", "transport", "other", "bills"), chips.shown.map { it.id })
    }

    @Test
    fun `only the chosen category's own sub-categories are offered`() {
        val coffee = SubCategory("coffee", categoryId = "food", name = "Coffee")
        val bts = SubCategory("bts", categoryId = "transport", name = "BTS")
        val mapper = AddExpenseUiMapper(categories, isEdit = false, subCategories = listOf(coffee, bts))

        assertEquals(listOf(bts), ready(form(amount = "100").copy(categoryId = "transport"), mapper = mapper).subCategories)
        assertEquals(emptyList(), ready(form(amount = "100").copy(categoryId = "bills"), mapper = mapper).subCategories)
    }

    private fun ready(form: ExpenseForm, group: SharedGroup = flat12, mapper: AddExpenseUiMapper = this.mapper) =
        mapper.ready(group, form, group.membersToSplit(form.splitMode, sharers = emptySet()))
}
