package com.ptut.expense.agent

import com.ptut.expense.domain.Category
import com.ptut.expense.domain.Direction
import com.ptut.expense.domain.Home
import com.ptut.expense.domain.HomeChoice
import com.ptut.expense.domain.HomeMoney
import com.ptut.expense.domain.HomeTime
import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.SubCategory
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toLocalDateTime
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Instant

class SpokenSentenceTest {

    private val now = Instant.parse("2026-12-26T05:00:00Z")

    @AfterTest
    fun backToBaht() = Home.use(HomeChoice.Default)

    @Test
    fun anAmountAndOneCategoryAreClearInAnyOrder() {
        for (said in listOf("coffee 60", "60 coffee", "Coffee 60.", "add expense coffee 60", "spent 60 baht on coffee", "coffee ฿60", "coffee for 60 baht", "I bought a coffee, 60 THB")) {
            val read = clear(said)

            assertEquals(baht(60), read.amount, said)
            assertEquals("food", read.categoryId, said)
            assertEquals(Direction.Expense, read.direction, said)
            assertEquals("coffee", read.memo?.lowercase(), said)
            assertNull(read.occurredAtEpochMillis, said)
        }
    }

    @Test
    fun thaiAndBurmeseSentencesAreRead() {
        for (said in listOf("กาแฟ 60 บาท", "กาแฟ60บาท", "ซื้อกาแฟ 60", "ค่ากาแฟ ๖๐ บาท", "อาหาร 60", "ကော်ဖီ ၆၀", "ကော်ဖီ ၆၀ ဘတ်", "ကော်ဖီ 60 သုံးတယ်", "ကော်ဖီ ၆၀ ဝယ်တယ်", "ကော်ဖီ ၆၀ဝယ်တယ်", "กาแฟ 60 วันนี้", "ကော်ဖီ ၆၀ ခုနက")) {
            val read = clear(said)

            assertEquals(baht(60), read.amount, said)
            assertEquals("food", read.categoryId, said)
        }
        assertEquals("transport", clear("ค่าแท็กซี่ 120").categoryId)
        assertEquals("bills", clear("ค่าไฟ 900 บาท").categoryId)
        assertEquals("transport", clear("ค่าน้ำมัน 500").categoryId)
        assertEquals("transport", clear("เติมน้ำมัน 500 บาท").categoryId)
        assertEquals("food", clear("ထမင်း ၁၂၀ဝယ်စားတယ်").categoryId)
        assertEquals(baht(120), clear("ထမင်း ၁၂၀ဝယ်စားတယ်").amount)
        assertEquals("transport", clear("ဘတ်စ်ကား ၂၀").categoryId)
    }

    @Test
    fun wholeThousandsAndSatangAreRead() {
        assertEquals(baht(1_250), clear("groceries 1,250").amount)
        assertEquals(Satang.ofMinorUnits(6_050), clear("coffee 60.50 baht").amount)
        assertEquals(baht(5), clear("coffee 5 baht").amount)
    }

    @Test
    fun aNumberInAShopsNameIsNotTheAmount() {
        for (said in listOf("7-11 60", "7 Eleven 60", "เซเว่น 60 บาท")) {
            val read = clear(said)

            assertEquals(baht(60), read.amount, said)
            assertEquals("groceries", read.categoryId, said)
        }
    }

    @Test
    fun moreThanOneNumberOrPartOfOneIsNotClear() = unclear(
        "2 coffee 120", "coffee 60 food 80", "coffee 1.5k", "coffee 1,50", "coffee 60.555", "coffee -60", "coffee 5%", "coffee 10:30",
        "coffee 2 thousand", "coffee 2 hundred baht", "กาแฟ 2 พัน", "กาแฟ 2 ร้อย บาท", "ကော်ဖီ ၂ ထောင်", "ကော်ဖီ ၃ ရာ", "a hundred 60 coffee",
        "rent 15 K", "rent 15 grand", "ค่าเช่า 15 เค", "rent 12 and a half thousand", "taxi two hundred and 50", "coffee 100 and twenty", "กาแฟ 60 บาทห้าสิบสตางค์",
    )

    @Test
    fun aNumberThatIsNotMoneyIsNotTheAmount() = unclear(
        "taxi to soi 11", "taxi to terminal 21", "lunch at 12", "lunch for 2", "coffee 2 cups", "dinner 12 people", "lunch 12 pm", "coffee 2 cups sixty baht",
        "แท็กซี่ ซอย 11", "กาแฟ 2 แก้ว", "อาหาร 12 คน", "ကော်ဖီ ၂ ခွက်", "ထမင်း ၁၂ ယောက်",
        "lunch for 12", "lunch with 12 friends", "beer 12 cans", "เบียร์ 12 กระป๋อง", "ข้าว 12.30 น.", "lunch 12.30", "rice 500 grams", "tea 50 percent sugar",
        "taxi to Sukhumvit 39", "shoes size 42", "อินเทอร์เน็ต 12 เดือน", "ဘီယာ ၁၂ ဗူး",
    )

    @Test
    fun bahtHeardAsBotIsBaht() {
        assertEquals(Satang.ofMinorUnits(1_600), clear("lunch 16 bot").amount)
        assertEquals(Satang.ofMinorUnits(6_050), clear("Coffee 60.50 bot").amount)
        assertEquals(Satang.ofMinorUnits(6_100), clear("coffee 61 part").amount)
        assertEquals(Satang.ofMinorUnits(8_800), clear("88 Bog coffee").amount)
        unclear("coffee bot 60", "bot 60", "2 part coffee 60")

        Home.use(HomeChoice(HomeMoney("MMK", "K", 0), "Asia/Yangon"))
        unclear("coffee 500 bot")
    }

    @Test
    fun otherMoneyIsNotClear() {
        unclear(
            "coffee 60 dollars", "coffee $60", "coffee €60", "coffee 60 euros", "coffee 60 USD", "coffee 60 kyat",
            "กาแฟ 60 ดอลลาร์", "ကော်ဖီ ၆၀ ကျပ်", "ကော်ဖီ ၆၀ ဒေါ်လာ",
            "coffee 12 bucks", "กาแฟ 12 เหรียญ", "coffee 60 HKD", "coffee 60 RM", "coffee 60 pesos", "อาหาร 60 กีบ", "coffee 5000 K", "coffee K 5000",
        )

        Home.use(HomeChoice(HomeMoney("MMK", "K", 0), "Asia/Yangon"))
        unclear("coffee 60 baht", "coffee ฿60")
        assertEquals(500, clear("coffee 500 kyat").amount?.toMinorUnits())
        assertEquals(500, clear("coffee 500 kyats").amount?.toMinorUnits())

        Home.use(HomeChoice(HomeMoney("USD", "$", 2), "America/New_York"))
        assertEquals(550, clear("coffee $5.50").amount?.toMinorUnits())
        unclear("coffee €5.50", "coffee 5.50 baht")
    }

    @Test
    fun otherMoneyIsTakenOutOfTheSentence() {
        for ((said, left) in listOf(
            "ကော်ဖီ ၆၀ ကျပ်" to "ကော်ဖီ ၆၀",
            "coffee 5 dollars" to "coffee 5",
            "coffee $5" to "coffee 5",
            "coffee 5 USD" to "coffee 5",
            "coffee 5 euros" to "coffee 5",
            "กาแฟ 5 ดอลลาร์" to "กาแฟ 5",
            "ကော်ဖီ ၅ ဒေါ်လာ" to "ကော်ဖီ ၅",
        )) {
            assertEquals(left, said.withoutOtherMoney()?.trim()?.replace("  ", " "), said)
        }
        for (said in listOf("coffee 60", "coffee 60 baht", "ကော်ဖီ ၆၀ ဘတ်", "Europe trip 900", "dollar store 60")) assertNull(said.withoutOtherMoney(), said)

        Home.use(HomeChoice(HomeMoney("SGD", "S$", 2), "Asia/Singapore"))
        assertNull("coffee 5 dollars".withoutOtherMoney())
        assertNotNull("coffee 60 baht".withoutOtherMoney())
    }

    @Test
    fun noAmountOrNoSingleCategoryIsNotClear() = unclear(
        "", "coffee", "60", "coffee sixty", "wwqq 60", "coffee and taxi 60", "grocery shopping 60",
        "ชาร์จรถ 200", "น้ำมันพืช 60 บาท", "ค่าน้ำแข็ง 20 บาท", "စားပွဲ ၂၅၀၀", "coffee table 2500", "dog food 350", "rent a car 900",
    )

    @Test
    fun moneyInQuestionsAndGroupsAreNotClear() = unclear(
        "coffee refund 60", "salary 60000", "how much coffee 60", "total coffee 60", "split coffee 60", "share lunch 60 with group", "delete coffee 60", "cancel coffee 60",
        "Tom paid me back 200 for dinner", "got 200 back for dinner", "Tom owes me 200 for lunch", "taxi reimbursement 300", "คืนเงิน อาหาร 200", "เสื้อ ขายไป 500",
        "ဖိနပ် ရောင်းရ ၅၀၀", "ကော်ဖီဖိုး ၆၀ ပြန်ရတယ်", "grocery budget 5000", "remind me to pay rent 8000", "edit coffee 60", "I didn't buy coffee 60",
        "splitting dinner 900 with Tom", "dinner 900 divided by three", "แก้ กาแฟ 60", "ကော်ဖီ ၆၀ ပြင်", "ကော်ဖီ ၆၀ ဝယ်မယ်",
        "ลบ กาแฟ 60", "หาร กาแฟ 60", "ကော်ဖီ ၆၀ ခွဲ", "ကော်ဖီ ၆၀ ဖျက်",
    )

    @Test
    fun onlyDaysItCanCountAreClear() {
        assertEquals(LocalDate(2026, 12, 25), clear("coffee 60 yesterday").day())
        assertEquals(LocalDate(2026, 12, 25), clear("dinner 60 last night").day())
        assertEquals(LocalDate(2026, 12, 24), clear("กาแฟ 60 เมื่อวานซืน").day())
        assertEquals(LocalDate(2026, 12, 25), clear("မနေ့က ကော်ဖီ ၆၀").day())
        assertEquals(LocalDate(2026, 12, 24), clear("coffee 60 day before yesterday").day())
        assertEquals(LocalDate(2026, 12, 24), clear("တမြန်မနေ့က ကော်ဖီ ၆၀").day())
        assertEquals(LocalDate(2026, 12, 25), clear("กาแฟ 60 วานนี้").day())
        assertNull(clear("coffee 60 today").occurredAtEpochMillis)

        unclear(
            "coffee 60 on Monday", "coffee 60 last week", "coffee 60 this month", "coffee 60 tomorrow", "coffee 60 in December", "กาแฟ 60 วันจันทร์", "ကော်ဖီ ၆၀ တနင်္လာနေ့",
            "ค่าไฟ 900 เดือนก่อน", "กาแฟ 60 อาทิตย์ก่อน", "กาแฟ 60 มะรืน", "အရင်လက မီးဖိုး ၉၀၀", "ဟိုနေ့က ကော်ဖီ ၆၀", "dinner 500 on the weekend", "dinner 500 Sat",
            "coffee 60 two days back", "coffee 60 today yesterday",
        )
    }

    @Test
    fun expensesSaidTogetherAreReadApart() {
        for (said in listOf(
            "coffee 60 and taxi 85",
            "coffee 60 taxi 85",
            "Coffee 60, taxi 85.",
            "60 coffee and 85 taxi",
            "I spent 60 baht on coffee and 85 baht on taxi",
            "coffee 60 baht then taxi 85 baht",
            "กาแฟ 60 แท็กซี่ 85",
            "กาแฟ 60 บาทและแท็กซี่ 85 บาท",
            "กาแฟ 60 บาทแท็กซี่ 85 บาท",
            "กาแฟ 60 แล้วก็แท็กซี่ 85",
            "ကော်ဖီ ၆၀ နဲ့ တက္ကစီ ၈၅",
            "ကော်ဖီ ၆၀ ဘတ် ပြီးတော့ တက္ကစီ ၈၅ ဘတ်",
        )) {
            assertEquals(listOf(baht(60) to "food", baht(85) to "transport"), several(said)?.map { it.amount to it.categoryId }, said)
        }
    }

    @Test
    fun twoOfOneCategoryAndMoreThanTwoAreReadToo() {
        assertEquals(listOf("coffee" to baht(60), "lunch" to baht(120)), several("coffee 60 and lunch 120")?.map { it.memo to it.amount })
        assertEquals(listOf(60L, 85, 900).map(::baht), several("coffee 60, taxi 85 and rent 900")?.map { it.amount })
        assertEquals(listOf(60L, 45).map(::baht), several("7-11 60 and coffee 45")?.map { it.amount })
    }

    @Test
    fun aDaySaidOnceIsTheDayOfAll() {
        for (said in listOf("yesterday coffee 60 and taxi 85", "coffee 60 and taxi 85 yesterday")) {
            assertEquals(List(2) { LocalDate(2026, 12, 25) }, several(said)?.map { it.day() }, said)
        }
        assertEquals(listOf(null, LocalDate(2026, 12, 25)), several("coffee 60 today and taxi 85 yesterday")?.map { row -> row.takeIf { it.occurredAtEpochMillis != null }?.day() })
    }

    @Test
    fun whatMayBeOneExpenseIsNotReadAsSeveral() {
        for (said in listOf(
            "coffee 60", "2 coffee 120", "coffee 60 85", "coffee 60 and wwqq 85", "coffee 60 or taxi 85", "coffee 60 not 85", "taxi to soi 11 85",
            "coffee 60 dollars and taxi 85", "coffee 60 lunch 80 tea", "salary 60000 and coffee 60", "total coffee 60 taxi 85",
            "yesterday coffee 60 today taxi 85 rent 900", "coffee 11 tea 12 taxi 13 rent 14 shoes 15",
        )) {
            assertNull(several(said), said)
        }
    }

    @Test
    fun anOwnCategoryOrSubCategoryIsUsed() {
        val snacks = Category("mine", "ค่าขนม", "cafe")
        assertEquals("mine", clear("ค่าขนม 60", categories = Category.seed() + snacks).categoryId)

        val coffee = clear("coffee 60", subCategories = listOf(SubCategory(id = "coffee", categoryId = "food", name = "Coffee")))
        assertEquals("coffee", coffee.subCategoryId)
        assertNull(coffee.memo)
    }

    private fun baht(whole: Long) = Satang.ofMinorUnits(whole * 100)

    private fun ProposedAction.AddTransaction.day(): LocalDate =
        Instant.fromEpochMilliseconds(assertNotNull(occurredAtEpochMillis)).toLocalDateTime(HomeTime).date

    private fun clear(
        said: String,
        categories: List<Category> = Category.seed(),
        subCategories: List<SubCategory> = emptyList(),
    ): ProposedAction.AddTransaction = assertNotNull(read(said, categories, subCategories), "not clear: $said")

    private fun several(said: String) =
        SpokenExpenseReader().readSeveral(said, TextNormaliser(zawgyi = null), Category.seed(), emptyList(), now)

    private fun unclear(vararg said: String) = said.forEach { assertNull(read(it), "taken as clear: $it") }

    private fun read(said: String, categories: List<Category> = Category.seed(), subCategories: List<SubCategory> = emptyList()) =
        SpokenExpenseReader().readSentence(said, TextNormaliser(zawgyi = null), categories, subCategories, now)
}
