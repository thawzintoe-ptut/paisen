package com.ptut.expense.agent

import com.ptut.expense.domain.Category
import com.ptut.expense.domain.Home
import com.ptut.expense.domain.HomeChoice
import com.ptut.expense.domain.HomeMoney
import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.SubCategory
import com.ptut.expense.domain.shared.GroupType
import com.ptut.expense.domain.shared.SharedGroup
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.time.Instant

class CommandGrammarTest {

    private val grammar = CommandGrammar()
    private val now = Instant.parse("2026-10-15T05:00:00Z")
    private val treats = Category("treats", "Treats", "cake")
    private val coffee = SubCategory(id = "coffee", categoryId = "food", name = "Coffee")
    private val thaiCoffee = SubCategory(id = "thai-coffee", categoryId = "food", name = "กาแฟ")
    private val burmeseCoffee = SubCategory(id = "burmese-coffee", categoryId = "food", name = "ကော်ဖီ")

    private fun added(text: String, subCategories: List<SubCategory>, categories: List<Category> = Category.seed()) =
        assertIs<GrammarReading.Full>(grammar.read(text, categories, emptyList(), now, subCategories)).call as ProposedAction.AddTransaction

    @Test
    fun aSubCategoryNamedInEnglishIsPickedUnderItsCategory() {
        val call = added("coffee 60", listOf(coffee))

        assertEquals("food", call.categoryId)
        assertEquals("coffee", call.subCategoryId)
    }

    @Test
    fun thisYearBesideTheAmountIsNotTheAmount() {
        assertEquals(Satang.ofMinorUnits(6_000), added("coffee 60 on 15 Oct 2026", listOf(coffee)).amount)
        assertEquals(Satang.ofMinorUnits(6_000), added("coffee 60 2569", listOf(coffee)).amount)
        assertEquals(Satang.ofMinorUnits(202_600), added("coffee 2026", listOf(coffee)).amount)
    }

    @Test
    fun aSubCategoryNamedInThaiIsPicked() {
        assertEquals("thai-coffee", added("กาแฟ 60", listOf(thaiCoffee)).subCategoryId)
    }

    @Test
    fun aSubCategoryNamedInBurmeseIsPicked() {
        assertEquals("burmese-coffee", added("ကော်ဖီ 60", listOf(burmeseCoffee)).subCategoryId)
    }

    @Test
    fun theSubCategorysOwnParentWinsOverTheSeedWords() {
        val mine = SubCategory(id = "my-coffee", categoryId = "treats", name = "Coffee")

        val call = added("coffee 60", listOf(mine), categories = Category.seed() + treats)

        assertEquals("treats", call.categoryId)
        assertEquals("my-coffee", call.subCategoryId)
    }

    @Test
    fun aSubCategoryUnderAnotherNamedCategoryIsLeftUnpicked() {
        val call = added("transport coffee 60", listOf(coffee))

        assertEquals("transport", call.categoryId)
        assertNull(call.subCategoryId)
    }

    @Test
    fun aNoteThatOnlyRepeatsTheSubCategoryIsNoNote() {
        assertNull(added("coffee 60", listOf(coffee)).memo)
    }

    /** "1,250.555" was read as 1,250.55 with a 5 left over in the name. */
    @Test
    fun anAmountWithMoreDecimalsThanTheMoneyIsLeftToTheReader() {
        for (said in listOf("coffee 1,250.555", "coffee 60.1234", "1250.555 coffee")) {
            val reading = assertIs<GrammarReading.Partial>(grammar.read(said, Category.seed(), emptyList(), now), said)

            assertEquals(setOf("amount"), reading.missing, said)
            val call = assertIs<ProposedAction.AddTransaction>(reading.call, said)
            assertNull(call.amount, said)
            assertEquals("coffee", call.memo, said)
        }
    }

    // #45

    private fun inKyat(test: () -> Unit) {
        Home.use(HomeChoice(HomeMoney("MMK", "K", 0), "Asia/Yangon"))
        try {
            test()
        } finally {
            Home.use(HomeChoice.Default)
        }
    }

    @Test
    fun aKyatLedgerReadsSixtyAsSixtyKyat() = inKyat {
        assertEquals(Satang.ofMinorUnits(60), added("ကော်ဖီ 60", listOf(burmeseCoffee)).amount)
        assertEquals(Satang.ofMinorUnits(1_250), grammar.amountOf("1,250"))
    }

    @Test
    fun aKyatLedgerRefusesAFractionKyatDoesNotHave() = inKyat {
        assertNull(grammar.amountOf("60.5"))
    }

    @Test
    fun aKyatWordIsDroppedLikeABahtWord() {
        assertEquals("coffee 60", TextNormaliser(zawgyi = null).normalise("coffee 60 kyat").trim())
        assertEquals("ကော်ဖီ 60", TextNormaliser(zawgyi = null).normalise("ကော်ဖီ 60 ကျပ်").trim())
    }

    @Test
    fun aWaTypedForZeroReadsAsZeroOnlyBesideADigit() {
        assertEquals("ကော်ဖီ 100", TextNormaliser(zawgyi = null).normalise("ကော်ဖီ ၁ဝဝ"))
        assertEquals("tea 50", TextNormaliser(zawgyi = null).normalise("tea 5ဝ"))
        assertEquals("ဝယ် ဝ", TextNormaliser(zawgyi = null).normalise("ဝယ် ဝ"))
    }

    // #48

    private fun shared(text: String, group: SharedGroup) =
        assertIs<GrammarReading.Full>(grammar.read(text, Category.seed(), listOf(group), now)).call as ProposedAction.AddGroupExpense

    @Test
    fun aGroupAmountIsReadInTheGroupsMoneyNotTheLedgers() = inKyat {
        val call = shared("share 5000 with Trip", group("Trip", "MMK"))

        assertEquals(Satang.ofMinorUnits(5_000), call.amount)
        assertEquals(0, call.amountDigits)
    }

    @Test
    fun aBahtGroupInAKyatLedgerKeepsItsTwoDecimals() = inKyat {
        val call = shared("share 60.50 with Trip", group("Trip", "THB"))

        assertEquals(Satang.ofMinorUnits(6_050), call.amount)
        assertEquals(2, call.amountDigits)
    }

    private fun group(name: String, currency: String) = SharedGroup(
        id = name.lowercase(),
        name = name,
        type = GroupType.Trip,
        icon = "trip",
        simplifyDebts = true,
        createdAtEpochMillis = 0,
        meMemberId = null,
        members = emptyList(),
        currency = currency,
    )
}
