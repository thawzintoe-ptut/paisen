package com.ptut.expense.agent

/**
 * #205: the words [CommandGrammar] knows, in English, Thai and Burmese (Unicode; Zawgyi is
 * converted before it gets here). A word of ASCII letters matches whole words without case; Thai and
 * Burmese have no spaces between words, so their words match anywhere in the text.
 *
 * The eval set (#205) is what tells us which words are missing. Add a word here, not a rule.
 */
object GrammarWords {

    /** Longest first where one contains another: เมื่อวานซืน holds เมื่อวาน. */
    val twoDaysAgo = listOf("day before yesterday", "เมื่อวานซืน", "วานซืน", "တမြန်မနေ့က", "တမြန်မနေ့", "တမြန်နေ့က", "တမြန်နေ့")
    val yesterday = listOf("yesterday", "last night", "เมื่อวานนี้", "เมื่อวาน", "วานนี้", "เมื่อคืน", "မနေ့ည", "မနေ့က", "မနေ့")
    val today = listOf("today", "tonight", "this morning", "วันนี้", "คืนนี้", "เช้านี้", "ဒီနေ့", "ယနေ့", "ဒီည", "ဒီမနက်")

    /** Only the "this …" forms in Thai and Burmese: เดือน alone is inside เงินเดือน, a salary. */
    val week = listOf("this week", "week", "สัปดาห์นี้", "อาทิตย์นี้", "ဒီအပတ်", "ဒီတစ်ပတ်")
    val month = listOf("this month", "month", "เดือนนี้", "ဒီလ")

    /** A question about totals, which reads spend_summary rather than adding a row. */
    val howMuch = listOf("how much", "total", "เท่าไหร่", "เท่าไร", "ทั้งหมด", "ဘယ်လောက်", "စုစုပေါင်း")

    val income = listOf(
        "income", "salary", "wage", "earned", "earn", "received", "got paid", "refund", "bonus", "sold",
        "รายรับ", "เงินเดือน", "ได้รับ", "ได้เงิน", "รับเงิน", "โบนัส", "ขายได้", "เงินคืน",
        "ဝင်ငွေ", "လစာ", "ရငွေ", "ရရှိ", "ဘောနပ်",
    )

    /** A shared group's expense rather than your own. A group's name alone is not enough. */
    val share = listOf("split", "share", "shared", "group", "หาร", "แชร์", "ခွဲ", "မျှ")

    /**
     * Words that change nothing about "coffee 60", for [KnownWords]. Burmese မယ်, will, stays out: "will buy" is not
     * spent. A word missing here only costs a look at the sheet.
     */
    val plain = listOf(
        "i", "my", "a", "an", "the", "for", "on", "of", "spent", "spend", "paid", "pay", "bought", "buy", "cost", "had",
        "add", "new", "expense", "please", "just", "now",
        "ซื้อ", "จ่าย", "ใช้ไป", "ใช้", "กิน", "เติม", "ค่า", "เพิ่ม", "รายจ่าย", "ผม", "ฉัน", "แล้ว", "เมื่อกี้", "ตอนนี้", "ครับ", "ค่ะ", "คะ", "นะ", "ไป",
        "သုံး", "ဝယ်", "သောက်", "ပေး", "ဖိုး", "အတွက်", "ခဲ့", "တယ်", "ပြီ", "ပါ", "လိုက်", "က", "ခုနက", "အခု", "အသုံးစရိတ်", "ထည့်မယ်", "ထည့်",
    )

    /** What people put between two expenses, "coffee 60 and taxi 85". The longest first. */
    val andAlso = listOf("and then", "and", "plus", "then", "also", "แล้วก็", "และ", "กับ", "ก็", "ပြီးတော့", "နဲ့", "ရယ်")

    /** Numbers inside a shop's name, kept out of the amount. */
    val numberedNames = listOf("7-eleven", "7 eleven", "7-11", "7/11", "เซเว่น")

    /** Seed category ids to their words. A category the reader made is matched by its own name. */
    val categories: Map<String, List<String>> = mapOf(
        "food" to listOf(
            "food", "lunch", "dinner", "breakfast", "brunch", "coffee", "tea", "drink", "drinks", "meal",
            "restaurant", "snack", "noodles", "rice", "beer", "cafe", "grab food", "foodpanda",
            "อาหาร", "ข้าว", "กาแฟ", "ชานม", "ชา", "ก๋วยเตี๋ยว", "มื้อ", "เครื่องดื่ม", "ขนม", "ส้มตำ", "เบียร์",
            "စား", "ထမင်း", "ကော်ဖီ", "လက်ဖက်ရည်", "မုန့်", "မုန့်ဖိုး", "ညစာ", "နေ့လည်စာ", "နေ့လယ်စာ", "မနက်စာ", "ခေါက်ဆွဲ", "ဘီယာ",
        ),
        "groceries" to listOf(
            "groceries", "grocery", "supermarket", "market", "7-eleven", "7 eleven", "7-11", "7/11", "lotus", "lotuss", "big c", "makro",
            "ซูเปอร์", "ตลาด", "เซเว่น", "โลตัส", "บิ๊กซี", "แม็คโคร", "ของใช้",
            "ဈေး", "ကုန်စုံ", "စူပါမားကတ်",
        ),
        "transport" to listOf(
            "taxi", "grab", "bolt", "bts", "mrt", "bus", "train", "fuel", "petrol", "transport", "motorbike",
            "fare", "ferry", "flight", "toll",
            "แท็กซี่", "แกร็บ", "รถไฟฟ้า", "บีทีเอส", "รถเมล์", "รถไฟ", "น้ำมัน", "ค่ารถ", "วิน", "เรือ", "ทางด่วน",
            "တက္ကစီ", "ဘတ်စ်ကား", "ကားခ", "ဓာတ်ဆီ", "ရထား", "ဆိုင်ကယ်",
        ),
        "bills" to listOf(
            "bill", "bills", "rent", "electricity", "electric", "water bill", "internet", "wifi", "phone bill",
            "utilities", "insurance", "subscription", "netflix", "spotify",
            "ค่าไฟ", "ค่าน้ำ", "ค่าเช่า", "ค่าเน็ต", "อินเทอร์เน็ต", "ค่าโทรศัพท์", "ค่าโทร", "บิล", "ประกัน",
            "မီးဖိုး", "ရေဖိုး", "အိမ်လခ", "အခန်းခ", "ဖုန်းဘေ", "အင်တာနက်", "ဘေလ်",
        ),
        "shopping" to listOf(
            "shopping", "clothes", "shirt", "shoes", "shopee", "lazada", "uniqlo", "gift", "mall",
            "ช้อปปิ้ง", "เสื้อ", "รองเท้า", "ช็อปปี้", "ลาซาด้า", "ของขวัญ", "ห้าง",
            "အဝတ်", "ဖိနပ်", "ရှော့ပင်း", "လက်ဆောင်", "အင်္ကျီ",
        ),
        "income" to listOf(
            "salary", "income", "wage", "bonus", "refund",
            "เงินเดือน", "รายรับ", "โบนัส", "เงินคืน",
            "လစာ", "ဝင်ငွေ", "ဘောနပ်",
        ),
    )

    /** The last expense added, not the name of one. */
    val last = listOf(
        "last one", "latest one", "last", "latest",
        "รายการล่าสุด", "อันล่าสุด", "ล่าสุด", "อันสุดท้าย", "สุดท้าย",
        "နောက်ဆုံးတစ်ခု", "နောက်ဆုံးဟာ", "နောက်ဆုံး",
    )

    /** The same said with a pronoun. Only when it is the whole name: ဒါ is inside ဆိုဒါ, soda. */
    val it = listOf("it", "this", "that", "this one", "that one", "อันนี้", "อันนั้น", "ဒါ", "အဲဒါ", "ဒီဟာ", "အဲဒီဟာ")

    /** Before the right value of an expense: "no, it was yesterday". */
    val itWas = listOf("it was", "that was", "this was", "it is", "it's", "that's")

    /** What a sentence about a saved expense wants done, for [SavedAskReader]. English and Thai start with it, Burmese ends with it. */
    val change = listOf("change", "edit", "แก้ไข", "แก้", "เปลี่ยน", "ပြင်", "ပြောင်း")
    val move = listOf("move", "ย้าย", "ရွှေ့")
    val delete = listOf("delete", "remove", "ลบ", "ဖျက်")

    /** Answers to the talking panel, for [ShortAnswer]. ရတယ် stays out of yes: it is also "never mind". */
    val yes = listOf(
        "yes", "yeah", "yep", "ok", "okay", "sure", "right", "correct",
        "ใช่", "ได้", "ตกลง", "โอเค",
        "ဟုတ်ကဲ့", "ဟုတ်တယ်", "ဟုတ်ပြီ", "ဟုတ်", "အင်း", "အိုကေ",
    )
    val no = listOf(
        "no", "nope", "don't", "do not", "cancel", "keep it", "never mind",
        "ไม่", "ยกเลิก",
        "ဟင့်အင်း", "မဟုတ်ဘူး", "မဟုတ်ပါဘူး", "မဟုတ်", "မလိုဘူး", "မလုပ်နဲ့", "မလုပ်ပါနဲ့", "မလုပ်ဘူး", "မလုပ်တော့ဘူး",
        "မဖျက်နဲ့", "မဖျက်ပါနဲ့", "မဖျက်ဘူး", "မပြင်နဲ့", "မပြင်ပါနဲ့", "မပြင်ဘူး", "မသိမ်းနဲ့", "မသိမ်းပါနဲ့", "မသိမ်းဘူး",
    )

    /** The no that may go on with what it should be, "no, 70". The longest first. "Cancel" and "don't" only refuse. */
    val notThat = listOf("nope", "no", "ไม่ใช่", "ไม่", "ဟင့်အင်း", "မဟုတ်ပါဘူး", "မဟုတ်ဘူး", "မဟုတ်")
    val undo = listOf("undo", "undo it", "undo that", "take it back", "เลิกทำ", "ย้อนกลับ", "ပြန်ယူမယ်", "ပြန်ယူ")
    val stop = listOf(
        "stop", "stop listening", "done", "i'm done", "finished", "that's all", "that is all", "close", "bye", "goodbye", "thanks", "thank you",
        "หยุด", "พอแล้ว", "เสร็จแล้ว", "ปิด", "ขอบคุณ",
        "ပြီးပြီ", "ရပ်", "တော်ပြီ", "ပိတ်", "ပိတ်မယ်", "ကျေးဇူး", "ကျေးဇူးတင်ပါတယ်", "ကျေးဇူးတင်တယ်",
    )
    val save = listOf("save", "บันทึก", "သိမ်း")

    /** Politeness around such a sentence. */
    val askingFirst = listOf("can you", "could you", "i want to", "i need to", "please", "กรุณา", "ช่วย", "อยาก", "ขอ")
    val asking = listOf("please", "thanks", "thank you", "ครับ", "ค่ะ", "คะ", "นะ", "หน่อย", "ให้", "ด้วย", "ออก", "ทิ้ง")

    /** What may follow a Burmese verb that asks. Past forms, ခဲ့ and တယ်, stay out: ဖုန်းပြင်တယ် is a phone that was repaired. */
    val burmeseAsking = listOf("ချင်တယ်", "ချင်", "ပေး", "ပါ", "လိုက်", "မယ်", "တော့", "ပစ်", "ဆင်", "နော်", "ဦး")

    /** What follows a new value or category in Burmese: ဘေလ်ထဲကို, into Bills. */
    val burmeseInto = listOf("ထဲ", "ကို", "သို့", "လို့", "အဖြစ်")

    /** The part of an expense to change, beside its name: "the price of coffee". */
    val field = listOf("price", "amount", "cost", "category", "note", "date", "ราคา", "ยอด", "หมวดหมู่", "หมวด", "วันที่", "วัน", "ဈေးနှုန်း", "ဈေး", "ပမာဏ")

    /** English words that say nothing about the row, dropped from the note. */
    val englishFiller = setOf(
        "i", "my", "a", "an", "the", "for", "on", "at", "in", "to", "with", "of", "and",
        "spent", "spend", "paid", "pay", "bought", "buy", "cost", "add", "expense", "got",
    )

    /** Thai verbs a command starts with: ซื้อกาแฟ is กาแฟ bought. */
    val thaiLeadingVerbs = listOf("ซื้อ", "จ่าย", "ใช้ไป", "ใช้", "เพิ่ม")
    val thaiTrailingParticles = listOf("ครับ", "ค่ะ", "คะ", "นะ", "ไป")

    /** What closes a Burmese sentence, for [BurmeseNames]. */
    val burmeseClosings = listOf("တယ်", "သည်", "ပြီ", "မယ်", "မည်", "၏")

    /** Particles that may stand right after a noun too. */
    val burmeseEndings = listOf("ခဲ့", "လိုက်", "တော့", "ပြီး", "ထား", "ကြ", "ပါ", "ပဲ", "ဘဲ")

    /** Only after a verb or another particle: ကွန်ပျူတာ, a computer, ends in တာ. */
    val burmeseAfterVerb = listOf("တာ", "ရ", "နေ", "လာ", "သွား", "မိ", "ပစ်", "လို့", "ဖို့", "ဦး", "ရှင်")

    /** The same, or as a word of its own: "ကော်ဖီ ၆၀ လေ". */
    val burmeseLastWords = listOf("လေ", "နော်", "ပေါ့", "ဗျာ", "ဗျ", "ရှင့်", "ကွာ", "နဲ့", "နှင့်", "မှာ", "က")

    /** The object marker, "for", and the plural of speech. */
    val burmeseAfterNoun = listOf("ကို", "အတွက်", "တွေ")

    /** What was done with the money, or with what it bought. */
    val burmeseVerbs = listOf("ဝယ်", "ဝယ်ယူ", "သုံး", "သုံးစွဲ", "စား", "သောက်", "ပေး", "ပေးချေ", "ထည့်", "သွားဝယ်", "သွားစား", "သွားသောက်")

    /** Verbs only where a particle follows: ကုန် is goods as well. */
    val burmeseVerbsBeforeEnding = listOf("ကုန်", "ကုန်ကျ", "ကျ", "ကျသင့်", "ဖြစ်", "စီး", "ဖြည့်", "ကျွေး", "သွား", "ဆောင်", "ကြည့်")

    /** Verbs that stay, since the noun alone would be something else: ဆံပင်ညှပ် is a haircut and ဆံပင် is hair. */
    val burmeseVerbsInNames = listOf("ညှပ်", "လျှော်", "ပြင်", "ငှား", "ပို့", "ထိုး", "ကုသ", "လုပ်")

    /** Nouns, and verbs that say what it was, that end as one of the words above does: ဟိုတယ်, a hotel, in တယ်. */
    val burmeseNouns = listOf(
        "ဟိုတယ်", "ဟော်တယ်", "မော်တယ်", "ကာရာမယ်", "အလှမယ်", "အမယ်",
        "ဧည့်သည်", "ဈေးသည်", "စျေးသည်", "ကုန်သည်", "ခရီးသည်", "ပန်းသည်", "ငါးသည်", "ဇနီးသည်", "ခင်ပွန်းသည်",
        "မြေပဲ", "ကုလားပဲ", "စားတော်ပဲ", "မတ်ပဲ", "ထောပတ်ပဲ", "စူပါ", "ဒိုင်ပါ", "ပေပါ", "ပါပါ", "လက်တော့", "လပ်တော့", "ဆလိုက်",
        "အစ်ကို", "အကို", "ကိုကို", "တာကို", "ရန်ကုန်", "တစ်စီး", "ရထား", "လက်ဆောင်", "ကစား", "ပြန်ရ",
    )

    /** Burmese words that say nothing about the row: just now, I, and "worth" beside an amount. */
    val burmeseFiller = setOf("ခုနက", "စောစောက", "အခု", "ကျွန်တော်", "ကျွန်မ", "ကျနော်", "ကျမ", "ငါ", "ဖိုး")

    /** Common spellings, to the one in the dictionary. */
    val burmeseSpelling = mapOf(
        "စျေး" to "ဈေး", "နေ့လည်စာ" to "နေ့လယ်စာ", "ဓါတ်" to "ဓာတ်", "လဘက်" to "လက်ဖက်", "လက်ဘက်" to "လက်ဖက်",
        "မုံ့" to "မုန့်", "အကျီ" to "အင်္ကျီ", "ဘတ်စကား" to "ဘတ်စ်ကား", "တက္ကဆီ" to "တက္ကစီ",
    )
}
