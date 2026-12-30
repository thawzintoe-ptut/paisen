package com.ptut.expense.locale

/**
 * Words for a backup's password: Export, Import and first run's restore. Its own file, read through
 * [backupPasswordCopy], so it needs no field on [Copy]. A language with no entry here reads the English.
 */
data class BackupPasswordCopy(
    val password: String = "Password",
    val again: String = "Type it again",
    val show: String = "Show",
    val hide: String = "Hide",
    /** iPhone's password keyboard has no Thai or Burmese, so the letters are English ones. */
    val rule: String = "8 or more English letters, numbers or symbols, so any phone can type it.",
    val differ: String = "The two passwords are not the same.",
    val keepTitle: String = "Keep this password safe.",
    val keepText: String = "If you forget it, nobody can open this file. PaiSeN cannot either.",
    val saveWithout: String = "Save without a password",
    val withoutText: String = "Anyone who gets this file can read it, with every amount and note. It opens on any computer, without this app.",
    val locking: String = "Locking your file…",
    val neededTitle: String = "This file has a password",
    val neededText: String = "Type the password you chose when you saved it.",
    /** Said for a damaged file too: the two look the same. */
    val wrong: String = "That password did not open this file.",
    val open: String = "Open",
    val opening: String = "Opening…",
)

private val Burmese = BackupPasswordCopy(
    password = "စကားဝှက်",
    again = "ထပ်ရိုက်ပါ",
    show = "ပြမယ်",
    hide = "ဖျောက်မယ်",
    rule = "အင်္ဂလိပ်စာလုံး၊ ဂဏန်း၊ သင်္ကေတ ၈ လုံးနဲ့ အထက်။ ဒါမှ ဘယ်ဖုန်းမှာမဆို ရိုက်လို့ရမယ်။",
    differ = "စကားဝှက် နှစ်ခု မတူဘူး။",
    keepTitle = "ဒီစကားဝှက်ကို မှတ်ထားပါ။",
    keepText = "မေ့သွားရင် ဒီဖိုင်ကို ဘယ်သူမှ ဖွင့်လို့ မရတော့ဘူး။ PaiSeN လည်း မဖွင့်နိုင်ဘူး။",
    saveWithout = "စကားဝှက်မပါဘဲ သိမ်းမယ်",
    withoutText = "ဒီဖိုင်ကို ရတဲ့သူတိုင်း ငွေပမာဏနဲ့ မှတ်ချက် အားလုံးကို ဖတ်လို့ရမယ်။ ဒီအက်ပ် မလိုဘဲ ဘယ်ကွန်ပျူတာမှာမဆို ဖွင့်လို့ရတယ်။",
    locking = "ဖိုင်ကို သော့ခတ်နေတယ်…",
    neededTitle = "ဒီဖိုင်မှာ စကားဝှက် ရှိတယ်",
    neededText = "သိမ်းတုန်းက ရွေးခဲ့တဲ့ စကားဝှက်ကို ရိုက်ပါ။",
    wrong = "ဒီစကားဝှက်နဲ့ ဖိုင်ကို ဖွင့်လို့ မရဘူး။",
    open = "ဖွင့်မယ်",
    opening = "ဖွင့်နေတယ်…",
)

private val Thai = BackupPasswordCopy(
    password = "รหัสผ่าน",
    again = "พิมพ์อีกครั้ง",
    show = "แสดง",
    hide = "ซ่อน",
    rule = "ตัวอักษรอังกฤษ ตัวเลข หรือสัญลักษณ์ 8 ตัวขึ้นไป เพื่อให้พิมพ์ได้บนโทรศัพท์ทุกเครื่อง",
    differ = "รหัสผ่านสองช่องไม่ตรงกัน",
    keepTitle = "จำรหัสผ่านนี้ไว้ให้ดี",
    keepText = "ถ้าลืม จะไม่มีใครเปิดไฟล์นี้ได้ แม้แต่ PaiSeN",
    saveWithout = "บันทึกโดยไม่ใช้รหัสผ่าน",
    withoutText = "ใครก็ตามที่ได้ไฟล์นี้จะอ่านยอดเงินและโน้ตได้ทั้งหมด ไฟล์เปิดได้บนคอมพิวเตอร์ทุกเครื่องโดยไม่ต้องใช้แอปนี้",
    locking = "กำลังล็อกไฟล์…",
    neededTitle = "ไฟล์นี้มีรหัสผ่าน",
    neededText = "พิมพ์รหัสผ่านที่คุณตั้งไว้ตอนบันทึก",
    wrong = "รหัสผ่านนี้เปิดไฟล์ไม่ได้",
    open = "เปิด",
    opening = "กำลังเปิด…",
)

fun backupPasswordCopy(): BackupPasswordCopy = when (AppText.language.value) {
    Language.Burmese -> Burmese
    Language.Thai -> Thai
    else -> BackupPasswordCopy()
}
