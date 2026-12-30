package com.ptut.expense.locale

/**
 * The words for a ledger that would not open and for the crash-report prompt. Read through
 * [recoveryCopy], so it needs no field on [Copy]. Thai reads the English until a Thai reader signs it off.
 */
data class RecoveryCopy(
    val title: String = "Your ledger could not open",
    val body: String = "Nothing was deleted. A copy of the file is kept on this phone. Pick what to do next.",
    val export: String = "Export the file",
    val lockTitle: String = "Lock the file, then share it",
    val lockText: String = "It holds every amount, name and note. Share it only with someone helping you, and send the password separately. PaiSeN cannot import this file.",
    val startFresh: String = "Start fresh (your old file is kept)",
    val restore: String = "Restore from a backup",
    /** Settings › Safety and privacy, while such a ledger is on the phone. */
    val oldLedger: String = "Old ledger",
    val oldLedgerValue: String = "PaiSeN could not open it. Share or delete it.",
    val oldLedgerIntro: String = "PaiSeN could not open this ledger, so it is kept on this phone. It is not in your totals.",
    val keptSince: (day: String) -> String = { "Kept since $it" },
    val deleteOldTitle: String = "Delete this old ledger?",
    val deleteOldText: String = "You cannot get it back. The ledger you use now stays as it is.",
    val crashTitle: String = "PaiSeN closed unexpectedly last time. Share a report?",
    val crashBody: String = "The report has the app version, the phone model and where the app stopped. No amounts, names or notes.",
    val share: String = "Share",
    val notNow: String = "Not now",
)

val BurmeseRecovery = RecoveryCopy(
    title = "စာရင်းကို ဖွင့်လို့ မရဘူး",
    body = "ဘာမှ မဖျက်ရသေးဘူး။ ဖိုင်ရဲ့ မိတ္တူကို ဒီဖုန်းထဲမှာ သိမ်းထားတယ်။ ဆက်လုပ်မယ့်ဟာကို ရွေးပါ။",
    export = "ဖိုင်ကို ထုတ်မယ်",
    lockTitle = "ဖိုင်ကို သော့ခတ်ပြီးမှ ပို့ပါ",
    lockText = "ဒီဖိုင်ထဲမှာ ငွေပမာဏ၊ နာမည်၊ မှတ်စု အားလုံး ပါတယ်။ သင့်ကို ကူညီနေတဲ့သူဆီကိုပဲ ပို့ပါ။ စကားဝှက်ကို သပ်သပ် ပို့ပါ။ PaiSeN က ဒီဖိုင်ကို ပြန်သွင်းလို့ မရဘူး။",
    startFresh = "အသစ်က စမယ် (ဖိုင်အဟောင်းကို သိမ်းထားမယ်)",
    restore = "Backup ကနေ ပြန်ယူမယ်",
    oldLedger = "စာရင်းအဟောင်း",
    oldLedgerValue = "PaiSeN က ဖွင့်လို့ မရခဲ့ဘူး။ ပို့လို့ ဒါမှမဟုတ် ဖျက်လို့ ရတယ်။",
    oldLedgerIntro = "PaiSeN က ဒီစာရင်းကို ဖွင့်လို့ မရလို့ ဒီဖုန်းထဲမှာ သိမ်းထားတယ်။ သင့်စုစုပေါင်းတွေထဲမှာ မပါဘူး။",
    keptSince = { "$it ကတည်းက သိမ်းထားတယ်" },
    deleteOldTitle = "ဒီစာရင်းအဟောင်းကို ဖျက်မလား။",
    deleteOldText = "ပြန်ယူလို့ မရတော့ဘူး။ အခုသုံးနေတဲ့ စာရင်းကတော့ ဒီအတိုင်း ရှိနေမယ်။",
    crashTitle = "PaiSeN က အရင်တစ်ခေါက် ရုတ်တရက် ပိတ်သွားတယ်။ Report ပို့မလား။",
    crashBody = "Report ထဲမှာ app version၊ ဖုန်းအမျိုးအစားနဲ့ app ရပ်သွားတဲ့နေရာပဲ ပါတယ်။ ငွေပမာဏ၊ နာမည်၊ မှတ်စု မပါဘူး။",
    share = "ပို့မယ်",
    notNow = "နောက်မှ",
)

fun recoveryCopy(): RecoveryCopy = when (AppText.language.value) {
    Language.Burmese -> BurmeseRecovery
    else -> RecoveryCopy()
}
