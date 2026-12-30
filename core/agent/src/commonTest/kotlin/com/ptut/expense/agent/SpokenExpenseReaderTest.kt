package com.ptut.expense.agent

import com.ptut.expense.domain.Category
import com.ptut.expense.domain.Direction
import com.ptut.expense.domain.Home
import com.ptut.expense.domain.HomeChoice
import com.ptut.expense.domain.HomeMoney
import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.SubCategory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.time.Instant

class SpokenExpenseReaderTest {

    private val reader = SpokenExpenseReader()
    private val now = Instant.parse("2026-12-25T05:00:00Z")
    private val coffee = SubCategory(id = "coffee", categoryId = "food", name = "Coffee")
    private val icedCoffee = SubCategory(id = "iced", categoryId = "food", name = "Iced coffee")

    @AfterTest
    fun backToBaht() = Home.use(HomeChoice.Default)

    @Test
    fun aSeedWordFilesUnderItsCategoryAndStaysAsTheNote() {
        val read = clear(SpokenExpense(amount = "60", category = "coffee"))

        assertEquals("food", read.category.id)
        assertEquals(added(memo = "coffee"), read.action)
    }

    @Test
    fun anOwnCategoryIsUsedAndItsNameIsNotRepeatedAsTheNote() {
        val own = Category("mine", "Coffee", "cafe")

        val read = clear(SpokenExpense(amount = "60", category = "coffee"), categories = Category.seed() + own)

        assertEquals(added(category = "mine"), read.action)
    }

    @Test
    fun anOwnSubCategoryIsUsedAndItsNameIsNotRepeatedAsTheNote() {
        val read = clear(SpokenExpense(amount = "60", category = "coffee"), subCategories = listOf(coffee))

        assertEquals(added(subCategory = "coffee"), read.action)
    }

    @Test
    fun theSubCategoryWithExactlyThatNameIsUsed() {
        val read = clear(SpokenExpense(amount = "60", category = "iced coffee"), subCategories = listOf(coffee, icedCoffee))

        assertEquals("iced", read.action.subCategoryId)
    }

    @Test
    fun aWholeAmountIsRead() {
        assertEquals(Satang.ofMinorUnits(125_050), clear(SpokenExpense(amount = "1,250.50", category = "coffee")).action.amount)
        assertEquals(Satang.ofMinorUnits(6_000), clear(SpokenExpense(amount = "၆၀", category = "coffee")).action.amount)
        assertEquals(Satang.ofMinorUnits(6_000), clear(SpokenExpense(amount = "60 baht", category = "coffee")).action.amount)
        assertEquals(Satang.ofMinorUnits(6_000), clear(SpokenExpense(amount = "฿60", category = "coffee")).action.amount)
    }

    @Test
    fun theHomeCurrencysCodeBesideTheAmountIsRead() {
        for (amount in listOf("60 THB", "THB 60", "60THB", "thb60", "60 บาท")) {
            assertEquals(added(memo = "coffee"), clear(SpokenExpense(amount = amount, category = "coffee")).action, amount)
        }
        Home.use(HomeChoice(HomeMoney("USD", "$", 2), "America/New_York"))
        assertEquals(added(memo = "coffee"), clear(SpokenExpense(amount = "$60", category = "coffee")).action)
        assertNull(unclear(SpokenExpense(amount = "60 THB", category = "coffee")).action.amount)
    }

    @Test
    fun anAmountThatIsNotOnePlainNumberIsLeftForThePerson() {
        for (amount in listOf("1.5k", "60 dollars", "0", "-60", "5 lakh", "60 or 70", "1,50", "60.555", "60 kyat", "", null)) {
            val read = unclear(SpokenExpense(amount = amount, category = "coffee"))

            assertNull(read.action.amount, "read $amount as an amount")
            assertEquals("food", read.action.categoryId)
        }
    }

    @Test
    fun bahtSaidToAKyatLedgerIsNotKyat() {
        useKyat()

        assertNull(unclear(SpokenExpense(amount = "60 baht", category = "coffee")).action.amount)
        assertNull(unclear(SpokenExpense(amount = "฿60", category = "coffee")).action.amount)
        assertEquals(Satang.ofMinorUnits(60), clear(SpokenExpense(amount = "60 kyats", category = "coffee")).action.amount)
        assertEquals(Satang.ofMinorUnits(60), clear(SpokenExpense(amount = "60", category = "coffee", currency = "kyats")).action.amount)
    }

    @Test
    fun anotherCurrencyIsLeftForThePerson() {
        for (currency in listOf("USD", "dollars", "kyat", "THB or USD")) {
            assertNull(unclear(SpokenExpense(amount = "60", category = "coffee", currency = currency)).action.amount, currency)
        }
    }

    @Test
    fun theHomeCurrencyOrNoneIsFine() {
        assertEquals(added(memo = "coffee"), clear(SpokenExpense(amount = "60", category = "coffee", currency = "thb")).action)
        assertEquals(added(memo = "coffee"), clear(SpokenExpense(amount = "60", category = "coffee", currency = " ")).action)
        for (currency in listOf("baht", "Baht", "บาท", "฿")) {
            assertEquals(added(memo = "coffee"), clear(SpokenExpense(amount = "60", category = "coffee", currency = currency)).action, currency)
        }
    }

    @Test
    fun wordsForTwoCategoriesPickNeither() {
        val read = unclear(SpokenExpense(amount = "60", category = "lunch at the market"))

        assertEquals(added(category = null, memo = "lunch at the market"), read.action)
    }

    @Test
    fun aCategoryNameBesideAWordForAnotherPicksNeither() {
        assertNull(unclear(SpokenExpense(amount = "60", category = "grocery shopping")).action.categoryId)
    }

    @Test
    fun anExactSubCategoryNameWinsOverACategoryInsideIt() {
        val foodShopping = SubCategory(id = "weekly", categoryId = "groceries", name = "Food shopping")

        val read = clear(SpokenExpense(amount = "60", category = "food shopping"), subCategories = listOf(foodShopping))

        assertEquals(added(category = "groceries", subCategory = "weekly"), read.action)
    }

    @Test
    fun anOwnCategoryStillWinsOverTheSeedWordForTheSameThing() {
        val own = Category("mine", "Coffee", "cafe")

        val read = clear(SpokenExpense(amount = "60", category = "iced coffee"), categories = Category.seed() + own)

        assertEquals(added(category = "mine", memo = "iced coffee"), read.action)
    }

    @Test
    fun aThaiOrBurmeseWordCountsOnlyWhereAWordStarts() {
        assertEquals("food", clear(SpokenExpense(amount = "60", category = "กาแฟเย็น")).category.id)
        assertEquals("food", clear(SpokenExpense(amount = "60", category = "ကော်ဖီ")).category.id)
        // Toys, which holds the word for eating.
        assertNull(unclear(SpokenExpense(amount = "60", category = "ကစားစရာ")).action.categoryId)
    }

    @Test
    fun lunchIsReadInBothBurmeseSpellings() {
        for (lunch in listOf("နေ့လည်စာ", "နေ့လယ်စာ")) {
            assertEquals("food", clear(SpokenExpense(amount = "60", category = lunch)).category.id, lunch)
        }
    }

    @Test
    fun moneyComingBackIsLeftForThePerson() {
        unclear(SpokenExpense(amount = "60", category = "coffee refund"))
        unclear(SpokenExpense(amount = "60", category = "coffee", note = "refund"))
    }

    @Test
    fun anExactCategoryNameWinsOverOneInsideIt() {
        val food = Category("plain", "Food", "restaurant")

        val read = clear(SpokenExpense(amount = "60", category = "food & drink"), categories = Category.seed() + food)

        assertEquals(added(), read.action)
    }

    @Test
    fun anUnknownWordIsKeptAsTheNote() {
        assertEquals(added(category = null, memo = "zzz"), unclear(SpokenExpense(amount = "60", category = "zzz")).action)
    }

    @Test
    fun theNoteNamesTheCategoryWhenNothingElseDoes() {
        assertEquals(added(memo = "coffee"), clear(SpokenExpense(amount = "60", note = "coffee")).action)
    }

    @Test
    fun theThingBoughtAndTheNoteAreBothKept() {
        assertEquals(added(memo = "coffee with Mai"), clear(SpokenExpense(amount = "60", category = "coffee", note = "with Mai")).action)
        assertEquals(added(category = null, memo = "zzz with Mai"), unclear(SpokenExpense(amount = "60", category = "zzz", note = "with Mai")).action)
    }

    @Test
    fun aWordSaidInBothIsKeptOnce() {
        assertEquals(added(memo = "Iced coffee with Mai"), clear(SpokenExpense(amount = "60", category = "coffee", note = "Iced coffee with Mai")).action)
        assertEquals(added(memo = "iced coffee"), clear(SpokenExpense(amount = "60", category = "iced coffee", note = "Coffee")).action)
    }

    @Test
    fun theCategorysOwnNameIsNotAddedToTheNote() {
        for (category in listOf("Food & drink", "food and drink", "Food")) {
            assertEquals(added(memo = "coffee"), clear(SpokenExpense(amount = "60", category = category, note = "coffee")).action, category)
        }
        val sub = clear(SpokenExpense(amount = "60", category = "coffee", note = "with Mai"), subCategories = listOf(coffee))
        assertEquals(added(subCategory = "coffee", memo = "with Mai"), sub.action)
    }

    @Test
    fun theAppsOwnNameIsNeitherNoteNorCategory() {
        assertEquals(added(memo = "coffee"), clear(SpokenExpense(amount = "60", category = "coffee", note = "money")).action)
        assertEquals(added(memo = "coffee"), clear(SpokenExpense(amount = "60", category = "Money", note = "coffee")).action)
        assertEquals(added(category = null), unclear(SpokenExpense(amount = "60", category = "PaiSeN")).action)
    }

    @Test
    fun aCategoryReallyCalledMoneyStillWorks() {
        val money = Category("mine", "Money", "payments")

        val read = clear(SpokenExpense(amount = "60", category = "money"), categories = Category.seed() + money)

        assertEquals(added(category = "mine"), read.action)
    }

    @Test
    fun savingIsLeftForThePersonToConfirm() {
        val read = unclear(SpokenExpense(amount = "60", category = "savings"))

        assertEquals(added(category = "savings"), read.action)
    }

    @Test
    fun incomeIsNeverSavedAsAnExpense() {
        assertNull(unclear(SpokenExpense(amount = "60", category = "salary")).action.categoryId)
    }

    @Test
    fun anEarlierDayKeepsTheTimeItIsNow() {
        val read = clear(SpokenExpense(amount = "60", category = "coffee", day = "2026-12-24"))

        assertEquals(Instant.parse("2026-12-24T05:00:00Z").toEpochMilliseconds(), read.action.occurredAtEpochMillis)
    }

    @Test
    fun todayNeedsNoTime() {
        assertNull(clear(SpokenExpense(amount = "60", category = "coffee", day = "2026-12-25")).action.occurredAtEpochMillis)
    }

    @Test
    fun aDaySaidInWordsIsRead() {
        assertEquals(added(memo = "coffee"), clear(SpokenExpense(amount = "60", category = "coffee", day = "today")).action)
        for ((day, date) in listOf("Yesterday" to "2026-12-24", "เมื่อวาน" to "2026-12-24", "day before yesterday" to "2026-12-23")) {
            val read = clear(SpokenExpense(amount = "60", category = "coffee", day = day))
            assertEquals(Instant.parse("${date}T05:00:00Z").toEpochMilliseconds(), read.action.occurredAtEpochMillis, day)
        }
    }

    @Test
    fun aDayAheadLongAgoOrUnreadableIsLeftForThePerson() {
        for (day in listOf("2026-12-26", "2569-12-24", "2025-12-24", "tomorrow", "yesterday or today")) {
            assertEquals(added(memo = "coffee"), unclear(SpokenExpense(amount = "60", category = "coffee", day = day)).action, day)
        }
    }

    private fun read(spoken: SpokenExpense, categories: List<Category>, subCategories: List<SubCategory>) =
        reader.read(spoken, TextNormaliser(zawgyi = null), categories, subCategories, now)

    private fun clear(
        spoken: SpokenExpense,
        categories: List<Category> = Category.seed(),
        subCategories: List<SubCategory> = emptyList(),
    ) = assertIs<SpokenReading.Clear>(read(spoken, categories, subCategories), "$spoken")

    private fun unclear(spoken: SpokenExpense) = assertIs<SpokenReading.Unclear>(read(spoken, Category.seed(), emptyList()), "$spoken")

    private fun added(category: String? = "food", subCategory: String? = null, memo: String? = null) = ProposedAction.AddTransaction(
        amount = Satang.ofMinorUnits(6_000),
        direction = Direction.Expense,
        categoryId = category,
        subCategoryId = subCategory,
        memo = memo,
    )

    private fun useKyat() = Home.use(HomeChoice(HomeMoney("MMK", "K", 0), "Asia/Yangon"))
}
