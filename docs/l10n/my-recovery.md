# Burmese review: a ledger that will not open, and the crash-report prompt

Written 2026-11-21 without a native reader. Every line below needs a native read. Path: `core/locale/src/commonMain/kotlin/com/ptut/expense/locale/RecoveryCopy.kt`.

| English | Burmese | Where |
|---|---|---|
| Your ledger could not open | စာရင်းကို ဖွင့်လို့ မရဘူး | RecoveryCopy.kt `title` |
| Nothing was deleted. A copy of the file is kept on this phone. Pick what to do next. | ဘာမှ မဖျက်ရသေးဘူး။ ဖိုင်ရဲ့ မိတ္တူကို ဒီဖုန်းထဲမှာ သိမ်းထားတယ်။ ဆက်လုပ်မယ့်ဟာကို ရွေးပါ။ | RecoveryCopy.kt `body` |
| Export the file | ဖိုင်ကို ထုတ်မယ် | RecoveryCopy.kt `export` |
| Lock the file, then share it | ဖိုင်ကို သော့ခတ်ပြီးမှ ပို့ပါ | RecoveryCopy.kt `lockTitle` |
| It holds every amount, name and note. Share it only with someone helping you, and send the password separately. PaiSeN cannot import this file. | ဒီဖိုင်ထဲမှာ ငွေပမာဏ၊ နာမည်၊ မှတ်စု အားလုံး ပါတယ်။ သင့်ကို ကူညီနေတဲ့သူဆီကိုပဲ ပို့ပါ။ စကားဝှက်ကို သပ်သပ် ပို့ပါ။ PaiSeN က ဒီဖိုင်ကို ပြန်သွင်းလို့ မရဘူး။ | RecoveryCopy.kt `lockText` |
| Start fresh (your old file is kept) | အသစ်က စမယ် (ဖိုင်အဟောင်းကို သိမ်းထားမယ်) | RecoveryCopy.kt `startFresh` |
| Restore from a backup | Backup ကနေ ပြန်ယူမယ် | RecoveryCopy.kt `restore` |
| Old ledger | စာရင်းအဟောင်း | RecoveryCopy.kt `oldLedger` |
| PaiSeN could not open it. Share or delete it. | PaiSeN က ဖွင့်လို့ မရခဲ့ဘူး။ ပို့လို့ ဒါမှမဟုတ် ဖျက်လို့ ရတယ်။ | RecoveryCopy.kt `oldLedgerValue` |
| PaiSeN could not open this ledger, so it is kept on this phone. It is not in your totals. | PaiSeN က ဒီစာရင်းကို ဖွင့်လို့ မရလို့ ဒီဖုန်းထဲမှာ သိမ်းထားတယ်။ သင့်စုစုပေါင်းတွေထဲမှာ မပါဘူး။ | RecoveryCopy.kt `oldLedgerIntro` |
| Kept since 3 Nov 2026 | ၃ နိုဝင်ဘာ ၂၀၂၆ ကတည်းက သိမ်းထားတယ် | RecoveryCopy.kt `keptSince` |
| Delete this old ledger? | ဒီစာရင်းအဟောင်းကို ဖျက်မလား။ | RecoveryCopy.kt `deleteOldTitle` |
| You cannot get it back. The ledger you use now stays as it is. | ပြန်ယူလို့ မရတော့ဘူး။ အခုသုံးနေတဲ့ စာရင်းကတော့ ဒီအတိုင်း ရှိနေမယ်။ | RecoveryCopy.kt `deleteOldText` |
| PaiSeN closed unexpectedly last time. Share a report? | PaiSeN က အရင်တစ်ခေါက် ရုတ်တရက် ပိတ်သွားတယ်။ Report ပို့မလား။ | RecoveryCopy.kt `crashTitle` |
| The report has the app version, the phone model and where the app stopped. No amounts, names or notes. | Report ထဲမှာ app version၊ ဖုန်းအမျိုးအစားနဲ့ app ရပ်သွားတဲ့နေရာပဲ ပါတယ်။ ငွေပမာဏ၊ နာမည်၊ မှတ်စု မပါဘူး။ | RecoveryCopy.kt `crashBody` |
| Share | ပို့မယ် | RecoveryCopy.kt `share` |
| Not now | နောက်မှ | RecoveryCopy.kt `notNow` |
