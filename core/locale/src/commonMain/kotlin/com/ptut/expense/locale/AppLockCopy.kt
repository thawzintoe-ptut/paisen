package com.ptut.expense.locale

/**
 * Words for what App lock covers outside the lock screen. Its own file, read through [appLockCopy], as
 * [BackupPasswordCopy] is. A language with no entry here reads the English.
 */
data class AppLockCopy(
    val rowValue: String = "Fingerprint, face or phone PIN. Also hides amounts in notifications.",
    /** Said on the phone's own prompt. */
    val turnOffReason: String = "Turn off App lock",
    val exportReason: String = "Save a copy of your ledger",
    /** Siri's and Gemini's answer to "how much did I spend". */
    val spendingHidden: String = "App lock is on. Open PaiSeN to see your spending.",
    val repeatTomorrow: String = "A repeat is due tomorrow",
    /** The offer right after first run. */
    val offerTitle: String = "Lock PaiSeN?",
    val offerText: String = "Ask for your fingerprint, face or phone PIN when PaiSeN opens. It also hides amounts in notifications. You can change this in Settings.",
    val offerTurnOn: String = "Turn on App lock",
)

private val Burmese = AppLockCopy(
    rowValue = "လက်ဗွေ၊ မျက်နှာ ဒါမှမဟုတ် ဖုန်း PIN။ အသိပေးချက်တွေမှာလည်း ငွေပမာဏ မပြဘူး။",
    turnOffReason = "အက်ပ် သော့ခတ်တာကို ပိတ်မယ်",
    exportReason = "ငွေစာရင်း မိတ္တူ သိမ်းမယ်",
    spendingHidden = "အက်ပ် သော့ခတ်ထားတယ်။ သင့်အသုံးစရိတ်ကို ကြည့်ဖို့ PaiSeN ကို ဖွင့်ပါ။",
    repeatTomorrow = "ထပ်ခါထပ်ခါ စရိတ်တစ်ခု မနက်ဖြန် လာမယ်",
    offerTitle = "PaiSeN ကို သော့ခတ်မလား။",
    offerText = "PaiSeN ဖွင့်တိုင်း လက်ဗွေ၊ မျက်နှာ ဒါမှမဟုတ် ဖုန်း PIN တောင်းမယ်။ အသိပေးချက်တွေမှာလည်း ငွေပမာဏ မပြဘူး။ ဆက်တင်မှာ ပြန်ပြောင်းလို့ရတယ်။",
    offerTurnOn = "အက်ပ် သော့ခတ်တာကို ဖွင့်မယ်",
)

private val Thai = AppLockCopy(
    rowValue = "ลายนิ้วมือ ใบหน้า หรือ PIN ของโทรศัพท์ และซ่อนยอดเงินในการแจ้งเตือนด้วย",
    turnOffReason = "ปิดล็อกแอป",
    exportReason = "บันทึกสำเนาข้อมูลของคุณ",
    spendingHidden = "ล็อกแอปเปิดอยู่ เปิด PaiSeN เพื่อดูการใช้จ่ายของคุณ",
    repeatTomorrow = "มีรายการประจำที่จะถึงกำหนดพรุ่งนี้",
    offerTitle = "ล็อก PaiSeN ไหม",
    offerText = "ขอลายนิ้วมือ ใบหน้า หรือ PIN ของโทรศัพท์เมื่อเปิด PaiSeN และซ่อนยอดเงินในการแจ้งเตือนด้วย เปลี่ยนได้ในการตั้งค่า",
    offerTurnOn = "เปิดล็อกแอป",
)

fun appLockCopy(): AppLockCopy = when (AppText.language.value) {
    Language.Burmese -> Burmese
    Language.Thai -> Thai
    else -> AppLockCopy()
}
