package com.ptut.expense.locale

/** The sheet that asks who a bill is split with: a group, a person, or new names. */
data class SharedSplitCopy(
    val title: String = "Split a bill with",
    val titleAmount: (String) -> String = { amount -> "Split $amount with" },
    val groups: String = "Groups",
    val justTwo: String = "Just the two of you",
    val someoneNew: String = "Someone new",
    val typeName: String = "Type a name. They don't need the app.",
    val callIt: String = "Call it",
    val next: String = "Next",
)

val BurmeseSharedSplit = SharedSplitCopy(
    title = "ဘယ်သူနဲ့ ဘေလ်ခွဲမလဲ",
    titleAmount = { amount -> "$amount ကို ဘယ်သူနဲ့ ခွဲမလဲ" },
    groups = "အဖွဲ့များ",
    justTwo = "သင်တို့ နှစ်ယောက်တည်း",
    someoneNew = "လူသစ်",
    typeName = "နာမည် ရိုက်ထည့်ပါ။ သူတို့မှာ အက်ပ် မရှိလည်း ရတယ်။",
    callIt = "အဖွဲ့နာမည်",
    next = "ရှေ့ဆက်မယ်",
)

val ThaiSharedSplit = SharedSplitCopy(
    title = "หารบิลกับใคร",
    titleAmount = { amount -> "หาร $amount กับใคร" },
    groups = "กลุ่ม",
    justTwo = "แค่คุณสองคน",
    someoneNew = "คนใหม่",
    typeName = "พิมพ์ชื่อ เขาไม่ต้องมีแอปก็ได้",
    callIt = "ตั้งชื่อว่า",
    next = "ถัดไป",
)
