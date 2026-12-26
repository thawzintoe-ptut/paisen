Burmese for Settings, its sub-screens and Categories that the PaiSen Sky Screens MY design does not give word for word, for a native reader to check. Paths are under `composeApp/src/commonMain/kotlin/com/ptut/expense/`; `{name}` marks a value the app fills in.

| English | Burmese | Where |
| --- | --- | --- |
| Your spending stays on this phone. | သင့်အသုံးစရိတ်တွေ ဒီဖုန်းထဲမှာပဲ ရှိတယ်။ | locale/SettingsCopy.kt:118 |
| Slips, totals and reports never leave it, and account numbers on slips are never stored. Only shared groups sync, with the people in them. | စလစ်၊ စုစုပေါင်းနဲ့ အစီရင်ခံစာတွေ ဒီဖုန်းထဲမှာ လုံခြုံပါတယ်။ စလစ်ပေါ်က အကောင့်နံပါတ်တွေကိုလည်း ဘယ်တော့မှ မသိမ်းဘူး။ Shared group တွေကိုပဲ အဖွဲ့ထဲက လူတွေနဲ့ sync လုပ်တယ်။ (corrected by a native reader, 15 Oct) | locale/SettingsCopy.kt:119 |
| Needs your attention | သင် ကြည့်ဖို့ လိုတယ် | locale/SettingsCopy.kt:120 |
| Last import {elapsed} ago | နောက်ဆုံး ထည့်တာ {elapsed} အရင်က | locale/SettingsCopy.kt:126 |
| No import yet | ဘာမှ မထည့်ရသေးဘူး | locale/SettingsCopy.kt:127 |
| Backup file | backup ဖိုင် | locale/SettingsCopy.kt:136 |
| On-device assistant | ဖုန်းထဲက အကူ | locale/SettingsCopy.kt:139 |
| Licences | လိုင်စင်များ | locale/SettingsCopy.kt:140 |
| Fonts, icons and Burmese text | ဖောင့်၊ အိုင်ကွန်နဲ့ မြန်မာစာ | locale/SettingsCopy.kt:141 |
| Send feedback | အကြံပြုချက် ပို့မယ် | locale/SettingsCopy.kt `feedback` |
| PaiSeN feedback ({version}) | PaiSeN အကြံပြုချက် ({version}) | locale/SettingsCopy.kt `feedbackSubject` |
| What happened? | ဘာဖြစ်ခဲ့လဲ ရေးပေးပါ။ | locale/SettingsCopy.kt `feedbackBody` |
| No email app on this phone. Write to {address}. | ဒီဖုန်းမှာ အီးမေးလ်အက်ပ် မရှိဘူး။ {address} ဆီ ရေးပို့ပါ။ | locale/SettingsCopy.kt `noEmailApp` |
| Off · scans when you open the app | ပိတ်ထားတယ် · အက်ပ်ဖွင့်ရင် စစ်တယ် | locale/SettingsCopy.kt:142 |
| last run {elapsed} ago | နောက်ဆုံး စစ်တာ {elapsed} အရင်က | locale/SettingsCopy.kt:143 |
| no run yet | မစစ်ရသေးဘူး | locale/SettingsCopy.kt:144 |
| No folder watched | ဘယ်ဖိုဒါမှ မရွေးရသေးဘူး | locale/SettingsCopy.kt:145 |
| On | ဖွင့်ထားတယ် | locale/SettingsCopy.kt:146 |
| The app looks in your watched folders about every 15 minutes, even when it is closed. Android decides the exact moment, so a slip can take a little longer to appear on a phone that is saving battery. Opening the app always scans straight away. | အက်ပ်ပိတ်ထားရင်တောင် ရွေးထားတဲ့ ဖိုဒါတွေကို 15 မိနစ်လောက်တိုင်း စစ်တယ်။ အချိန်အတိအကျကို Android က ဆုံးဖြတ်တာမို့ ဘက်ထရီ ချွေတာနေတဲ့ ဖုန်းမှာ စလစ်ပေါ်လာဖို့ နည်းနည်း ပိုကြာနိုင်တယ်။ အက်ပ်ဖွင့်ရင်တော့ ချက်ချင်း စစ်တယ်။ | locale/SettingsCopy.kt:147 |
| No album watched | ဘယ်အယ်လ်ဘမ်မှ မရွေးရသေးဘူး | locale/SettingsCopy.kt:150 |
| On each app open | အက်ပ်ဖွင့်တိုင်း | locale/SettingsCopy.kt:151 |
| iOS gives an app no reliable window to work in while it is closed, so there is no schedule to switch here. Your watched albums are read every time you open the app, and whatever K PLUS saved while you were away is picked up then. | အက်ပ်ပိတ်ထားချိန်မှာ iOS က အလုပ်လုပ်ဖို့ ယုံကြည်ရတဲ့ အချိန် မပေးဘူး၊ ဒါကြောင့် ဒီမှာ ဖွင့်ပိတ်စရာ အချိန်ဇယား မရှိဘူး။ ရွေးထားတဲ့ အယ်လ်ဘမ်တွေကို အက်ပ်ဖွင့်တိုင်း ဖတ်တယ်၊ သင်မရှိတုန်း K PLUS သိမ်းထားသမျှကို အဲဒီအချိန်မှာ ယူတယ်။ | locale/SettingsCopy.kt:152 |
| Scan in the background | နောက်ကွယ်မှာ စစ်မယ် | locale/SettingsCopy.kt:155 |
| Off | ပိတ်ထားတယ် | locale/SettingsCopy.kt:156 |
| There is no schedule to switch on this phone, so nothing here can be turned off. | ဒီဖုန်းမှာ ဖွင့်ပိတ်စရာ အချိန်ဇယား မရှိဘူး၊ ဒါကြောင့် ဒီမှာ ပိတ်စရာ ဘာမှ မရှိဘူး။ | locale/SettingsCopy.kt:157 |
| Looking… | ရှာနေတယ်… | locale/SettingsCopy.kt:158 |
| Check for slips now | စလစ် အခု စစ်မယ် | locale/SettingsCopy.kt:159 |
| Turning this off does not stop the app importing. It stops the app looking while it is closed — opening it still reads whatever is waiting. | ဒါကို ပိတ်လည်း အက်ပ်က စလစ်ထည့်တာ မရပ်ဘူး။ အက်ပ်ပိတ်ထားချိန်မှာ မစစ်တော့တာပဲ — အက်ပ်ဖွင့်ရင် စောင့်နေတာတွေကို ဖတ်တုန်းပဲ။ | locale/SettingsCopy.kt:160 |
| Last run {elapsed} ago | နောက်ဆုံး စစ်တာ {elapsed} အရင်က | locale/SettingsCopy.kt:162 |
| Nothing has been imported yet | ဘာမှ မထည့်ရသေးဘူး | locale/SettingsCopy.kt:163 |
| The scan could not run | စစ်လို့ မရဘူး | locale/SettingsCopy.kt:164 |
| The scan could not finish — Activity says why | စစ်တာ မပြီးဘူး — အကြောင်းရင်းကို လှုပ်ရှားမှုမှာ ကြည့်ပါ | locale/SettingsCopy.kt:165 |
| No new slips in your folders | ဖိုဒါတွေထဲမှာ စလစ်အသစ် မရှိဘူး | locale/SettingsCopy.kt:166 |
| Found {found} · filed {filed} · {queued} waiting for you | စလစ် {found} ခု တွေ့တယ် · {filed} ခု ထည့်ပြီး · {queued} ခု စစ်ဖို့ကျန် | locale/SettingsCopy.kt:167 |
| {retention}, then removed from PaiSeN | {retention}ပြီးရင် PaiSeN ထဲက ဖယ်မယ် | `SettingsCopy.kt` thenDeleted |
| A slip the app could not read keeps its picture so you can look at it and fill in what is missing. After that PaiSeN removes its copy. Your gallery photo stays. | အက်ပ်က ဖတ်လို့မရတဲ့ စလစ်ရဲ့ ပုံကို သိမ်းထားတယ်၊ ဒါမှ သင် ကြည့်ပြီး လိုတာ ဖြည့်လို့ရမယ်။ ပြီးရင် PaiSeN ထဲက ဖယ်မယ်။ ဂယ်လာရီထဲက ပုံကတော့ ဒီအတိုင်း ရှိမယ်။ | locale/SettingsCopy.kt:168 |
| No slips are waiting — nothing is being kept | စောင့်နေတဲ့ စလစ် မရှိဘူး — ဘာမှ သိမ်းမထားဘူး | locale/SettingsCopy.kt:170 |
| {held} slips are waiting for you | စလစ် {held} ခု သင့်ကို စောင့်နေတယ် | locale/SettingsCopy.kt:171 |
| A slip that files cleanly is removed from PaiSeN straight away. | အဆင်ပြေပြေ ထည့်ပြီးသွားတဲ့ စလစ်ကို PaiSeN ထဲက ချက်ချင်း ဖယ်တယ်။ | locale/SettingsCopy.kt:172 |
| Slips read best in English. | စလစ်က အင်္ဂလိပ်လိုဆို အဖတ်ရ အကောင်းဆုံး။ | locale/SettingsCopy.kt:173 |
| The reader is set up for English, so a slip printed in Thai comes back part-read or not at all. Set K PLUS to English and fewer slips end up here. | ဖတ်တဲ့စနစ်ကို အင်္ဂလိပ်အတွက် ပြင်ထားတာမို့ ထိုင်းလို ထုတ်ထားတဲ့ စလစ်ကို တစ်ဝက်ပဲ ဖတ်ရတာ ဒါမှမဟုတ် လုံးဝ မဖတ်ရတာ ဖြစ်တတ်တယ်။ K PLUS ကို English ထားရင် ဒီကို ရောက်လာတဲ့ စလစ် နည်းသွားမယ်။ | locale/SettingsCopy.kt:174 |
| Keep them for | ဘယ်လောက်ကြာ သိမ်းမလဲ | locale/SettingsCopy.kt:176 |
| There is no option to keep them for ever. A slip picture carries the account number this app promises never to store, so it always has an end. | အမြဲတမ်း သိမ်းထားလို့ မရဘူး။ စလစ်ပုံမှာ ဒီအက်ပ်က ဘယ်တော့မှ မသိမ်းဘူးလို့ ကတိပေးထားတဲ့ အကောင့်နံပါတ် ပါတာမို့ အမြဲ ဖျက်ရမယ့်ရက် ရှိတယ်။ | locale/SettingsCopy.kt:177 |
| The oldest loses its image today | အဟောင်းဆုံး စလစ်ရဲ့ ပုံကို ဒီနေ့ ဖျက်မယ် | locale/SettingsCopy.kt:179 |
| The oldest has {days} days left | အဟောင်းဆုံး စလစ်မှာ {days} ရက် ကျန်တယ် | locale/SettingsCopy.kt:180 |
| Your transactions and their notes, your categories, sub-categories and shop rules, and the groups kept only on this phone, in one backup file you choose the home for. Groups you share online come back when you sign in. | ငွေစာရင်းတွေနဲ့ သူတို့ရဲ့ မှတ်ချက်၊ အမျိုးအစား၊ အမျိုးအစားခွဲ၊ ဆိုင်စည်းမျဉ်းတွေနဲ့ ဒီဖုန်းထဲမှာပဲ ရှိတဲ့ အဖွဲ့တွေကို သင်ရွေးတဲ့နေရာမှာ backup ဖိုင်တစ်ခုအဖြစ် ရေးမယ်။ အွန်လိုင်း Shared group တွေကတော့ အကောင့် ပြန်ဝင်ရင် ပြန်ရောက်လာမယ်။ (corrected by a native reader, 15 Oct) | locale/SettingsCopy.kt:185 |
| Saved as {fileName} | {fileName} အဖြစ် သိမ်းမယ် | locale/SettingsCopy.kt:183 |
| There will be a file to keep as soon as your history has something in it. | မှတ်တမ်းထဲမှာ တစ်ခုခု ရှိလာတာနဲ့ သိမ်းစရာ ဖိုင် ရှိလာမယ်။ | locale/SettingsCopy.kt:184 |
| Save a copy | မိတ္တူ သိမ်းမယ် | locale/SettingsCopy.kt:185 |
| Nothing is uploaded. The file goes where you put it and nowhere else. | ဘာမှ upload မလုပ်ဘူး။ ဖိုင်က သင်ထားတဲ့နေရာကိုပဲ ရောက်တယ်။ | locale/SettingsCopy.kt:186 |
| Pick a backup file this app exported. You see what it holds first, then what is new is added to what you already have. | ဒီအက်ပ်က ထုတ်ထားတဲ့ backup ဖိုင်ကို ရွေးပါ။ အထဲမှာ ဘာပါလဲ အရင်ပြမယ်၊ ပြီးမှ အသစ်တွေကို ရှိပြီးသားတွေထဲ ပေါင်းထည့်မယ်။ | locale/SettingsCopy.kt:192 |
| Nothing is deleted. | ဘာမှ မဖျက်ဘူး။ | locale/SettingsCopy.kt:188 |
| This adds rows, it never replaces them. A transaction the file and your history both hold is kept once, not twice, and a category this phone already has stays as it is. | အသစ်ပဲ ထည့်တယ်၊ ရှိပြီးသားကို အစားမထိုးဘူး။ ဖိုင်ထဲမှာရော မှတ်တမ်းထဲမှာရော ရှိတဲ့ စာရင်းကို တစ်ခါပဲ သိမ်းတယ်၊ နှစ်ခါ မသိမ်းဘူး။ ဒီဖုန်းမှာ ရှိပြီးသား အမျိုးအစားကလည်း ဒီအတိုင်း ကျန်မယ်။ | locale/SettingsCopy.kt:194 |
| In this file | ဒီဖိုင်ထဲမှာ | locale/SettingsCopy.kt:196 |
| No transactions | ငွေစာရင်း မပါဘူး | locale/SettingsCopy.kt:197 |
| {count} shop rules | ဆိုင်စည်းမျဉ်း {count} ခု | locale/SettingsCopy.kt:198 |
| {count} lost their category | {count} ခုက အမျိုးအစား ပျောက်သွားတယ် | locale/PhrasesCopy.kt:87 |
| Choose a file | ဖိုင် ရွေးမယ် | locale/SettingsCopy.kt:191 |
| A file written by a newer version of the app is refused rather than half read. | အက်ပ် ဗားရှင်းအသစ်က ရေးထားတဲ့ ဖိုင်ကို တစ်ဝက်တစ်ပျက် မဖတ်ဘဲ လက်မခံဘူး။ | locale/SettingsCopy.kt:192 |
| Saved to {place} | {place} မှာ သိမ်းပြီး | locale/SettingsCopy.kt:193 |
| That did not work — nothing was changed | မရဘူး — ဘာမှ မပြောင်းဘူး | locale/SettingsCopy.kt:194 |
| Counting what you have… | ရှိတာတွေ ရေတွက်နေတယ်… | locale/SettingsCopy.kt:195 |
| Nothing to export yet | ထုတ်စရာ မရှိသေးဘူး | locale/SettingsCopy.kt:196 |
| {count} transactions, back to {oldest} | {count} ကြိမ်၊ {oldest} ကစပြီး | locale/SettingsCopy.kt:197 |
| A day in this app runs midnight to midnight in Bangkok. It does not follow your phone, so travelling never moves a payment onto another day. | ဒီအက်ပ်မှာ တစ်ရက်ဆိုတာ ဘန်ကောက်အချိန် သန်းခေါင်ကနေ သန်းခေါင်အထိပဲ။ ဖုန်းအချိန်ကို မလိုက်ဘူး၊ ဒါကြောင့် ခရီးသွားလည်း ငွေပေးချေမှုတစ်ခုကို တခြားနေ့ မရွှေ့ဘူး။ | locale/SettingsCopy.kt:198 |
| Fixed. Changing it would move history between days, and a total that quietly changes is the one thing this app must not do. | ပြောင်းလို့ မရဘူး။ ပြောင်းရင် မှတ်တမ်းတွေ နေ့တစ်နေ့ကနေ တခြားနေ့ကို ရွှေ့သွားမယ်၊ စုစုပေါင်း တိတ်တိတ်လေး ပြောင်းသွားတာက ဒီအက်ပ် လုံးဝ မဖြစ်စေရမယ့်အရာပဲ။ | locale/SettingsCopy.kt:200 |
| The day you are in | သင်ရောက်နေတဲ့ နေ့ | locale/SettingsCopy.kt:202 |
| Reports count into the same days, so a week here is seven Bangkok days however many timezones you crossed inside it. | အစီရင်ခံစာတွေလည်း ဒီနေ့တွေအတိုင်း တွက်တယ်၊ ဒါကြောင့် အချိန်ဇုန် ဘယ်နှစ်ခု ဖြတ်ခဲ့ခဲ့ ဒီမှာ တစ်ပတ်ဆိုတာ ဘန်ကောက် 7 ရက်ပဲ။ | locale/SettingsCopy.kt:203 |
| Type a sentence in Burmese, Thai or English, and the Add sheet fills itself. You still check it and tap Save. | မြန်မာ၊ ထိုင်း ဒါမှမဟုတ် အင်္ဂလိပ်လို စာတစ်ကြောင်း ရိုက်ပါ၊ စရိတ်အသစ် စာမျက်နှာက သူ့ဘာသာ ဖြည့်မယ်။ သင် စစ်ပြီး သိမ်းမယ် ကို နှိပ်ရတုန်းပဲ။ | locale/SettingsCopy.kt:205 |
| It runs on this phone. What you type never leaves it, and the model comes from the app store only on Wi-Fi, only when you ask. | ဒီဖုန်းပေါ်မှာပဲ အလုပ်လုပ်တယ်။ သင်ရိုက်တာ ဒီဖုန်းထဲမှာ လုံခြုံပါတယ်၊ model ကို သင်တောင်းမှ Wi-Fi နဲ့ပဲ app store ကနေ ယူတယ်။ (corrected by a native reader, 15 Oct) | locale/SettingsCopy.kt:207 |
| Download on Wi-Fi | Wi-Fi နဲ့ ဒေါင်းမယ် | locale/SettingsCopy.kt:209 |
| Remove from this phone | ဒီဖုန်းကနေ ဖယ်မယ် | locale/SettingsCopy.kt:210 |
| Short commands like "coffee 60" work without the model. | "coffee 60" လို တိုတိုရိုက်တာက model မပါဘဲ ရတယ်။ | locale/SettingsCopy.kt:211 |
| Not in this build yet | ဒီဗားရှင်းမှာ မပါသေးဘူး | locale/SettingsCopy.kt:212 |
| Not on this phone · {size} | ဒီဖုန်းမှာ မရှိဘူး · {size} | locale/SettingsCopy.kt:213 |
| Downloading · {done} of {size} | ဒေါင်းနေတယ် · {size} ထဲက {done} | locale/SettingsCopy.kt:214 |
| On this phone · {size} | ဒီဖုန်းမှာ ရှိတယ် · {size} | locale/SettingsCopy.kt:215 |
| What ships inside the app, and the terms it ships under. | အက်ပ်ထဲ ပါတဲ့အရာတွေနဲ့ သူတို့ရဲ့ စည်းကမ်းချက်တွေ။ | locale/SettingsCopy.kt:216 |
| The typeface | စာလုံး ဖောင့် | locale/SettingsCopy.kt:217 |
| The figures | ဂဏန်း ဖောင့် | locale/SettingsCopy.kt:218 |
| The icons | အိုင်ကွန်များ | locale/SettingsCopy.kt:219 |
| Reading Burmese typed in Zawgyi | ဇော်ဂျီနဲ့ ရိုက်ထားတဲ့ မြန်မာစာ ဖတ်ဖို့ | locale/SettingsCopy.kt:220 |
| The on-device assistant's model | ဖုန်းထဲက အကူရဲ့ model | locale/SettingsCopy.kt:221 |
| Reorder | အစီအစဉ် ပြင်မယ် | locale/CategoriesCopy.kt:60 |
| Move {name} up | {name} ကို အပေါ်ရွှေ့မယ် | locale/CategoriesCopy.kt:62 |
| Move {name} down | {name} ကို အောက်ရွှေ့မယ် | locale/CategoriesCopy.kt:63 |
| No sub-categories yet / {count} sub-categories | အမျိုးအစားခွဲ မရှိသေးဘူး / အမျိုးအစားခွဲ {count} | locale/CategoriesCopy.kt:64 |
| {subs} · {spent} this month | {subs} · ဒီလ {spent} | locale/CategoriesCopy.kt:65 |
| Close without saving | မသိမ်းဘဲ ပိတ်မယ် | locale/CategoriesCopy.kt:67 |
| Change the icon | အိုင်ကွန် ပြောင်းမယ် | locale/CategoriesCopy.kt:68 |
| Money out | ထွက်ငွေ | locale/CategoriesCopy.kt:69 |
| Money in | ဝင်ငွေ | locale/CategoriesCopy.kt:70 |
| Decides which sheets offer this category. What is already filed here stays exactly as it was recorded. | ဘယ်စာမျက်နှာတွေမှာ ဒီအမျိုးအစားကို ပြမလဲ ဆုံးဖြတ်တယ်။ ဒီထဲမှာ ရှိပြီးသားတွေက မှတ်ထားတဲ့အတိုင်း ကျန်မယ်။ | locale/CategoriesCopy.kt:71 |
| Removing a sub-category keeps its spending in {name}. Nothing is deleted, it just stops being counted separately. | အမျိုးအစားခွဲကို ဖယ်ရင် သူ့အသုံးတွေ {name} ထဲမှာ ကျန်မယ်။ ဘာမှ မဖျက်ဘူး၊ သီးသန့် မတွက်တော့တာပဲ။ | locale/CategoriesCopy.kt:73 |
| Category name | အမျိုးအစား နာမည် | locale/CategoriesCopy.kt:77 |
| More icons | အိုင်ကွန် ထပ်ကြည့်မယ် | locale/CategoriesCopy.kt:78 |
| Colour | အရောင် | locale/CategoriesCopy.kt:79 |
| Rename {name} | {name} ကို နာမည်ပြောင်းမယ် | locale/CategoriesCopy.kt:80 |
| Remove {name} | {name} ကို ဖယ်မယ် | locale/CategoriesCopy.kt:81 |
| Name the sub-category | အမျိုးအစားခွဲ နာမည် | locale/CategoriesCopy.kt:83 |
| Add this sub-category | ဒီအမျိုးအစားခွဲ ထည့်မယ် | locale/CategoriesCopy.kt:84 |
| Choose a colour | အရောင် ရွေးမယ် | locale/CategoriesCopy.kt:85 |
| Keep this one | ဒါပဲ ထားမယ် | locale/CategoriesCopy.kt:86 |
| Choose an icon | အိုင်ကွန် ရွေးမယ် | locale/CategoriesCopy.kt:87 |
| Where should these go? | ဒါတွေကို ဘယ်ရွှေ့မလဲ။ | locale/CategoriesCopy.kt:88 |
| Keep the category | အမျိုးအစား မဖျက်တော့ဘူး | locale/CategoriesCopy.kt:89 |
| Nothing is filed here, so nothing moves. | ဒီထဲမှာ ဘာမှ မရှိဘူး၊ ဒါကြောင့် ဘာမှ မရွှေ့ရဘူး။ | locale/CategoriesCopy.kt:90 |
| You will be asked where its {count} shop rules should go. | ဒီထဲက ဆိုင်စည်းမျဉ်း {count} ခုကို ဘယ်ရွှေ့မလဲ ရွေးရမယ်။ | locale/CategoriesCopy.kt:102 |
| Its {count} shop rules go there too. | ဆိုင်စည်းမျဉ်း {count} ခုလည်း အဲဒီကို ပါသွားမယ်။ | locale/CategoriesCopy.kt:103 |
| Theme colour | မူလအရောင် | locale/CategoriesCopy.kt:94 |
| Teal | စိမ်းပြာ | locale/CategoriesCopy.kt:95 |
| Blue | အပြာ | locale/CategoriesCopy.kt:96 |
| Violet | ခရမ်း | locale/CategoriesCopy.kt:97 |
| Rose | ပန်းရောင် | locale/CategoriesCopy.kt:98 |
| Moss | ရေညှိစိမ်း | locale/CategoriesCopy.kt:99 |
| Slate | မီးခိုးပြာ | locale/CategoriesCopy.kt:100 |

## UI/UX research changes (new, 16 Oct)

Next steps on errors, Thai shop names, new rows in groups and Undo. Dates now use ၀–၉ in every Burmese label.

| English | Burmese | Where |
| --- | --- | --- |
| The scan could not run. Check that PaiSeN can see your photos, then try again. | စစ်လို့ မရဘူး။ PaiSeN က ဓာတ်ပုံတွေကို ကြည့်ခွင့်ရှိလား စစ်ပြီး ထပ်ကြိုးစားပါ။ | `SettingsCopy.kt:168` |

## App lock (#25, new, 16 Nov)

| English | Burmese | Where |
| --- | --- | --- |
| App lock | အက်ပ် သော့ခတ်မယ် | locale/SettingsCopy.kt `appLock` |
| Fingerprint, face or phone PIN | လက်ဗွေ၊ မျက်နှာ ဒါမှမဟုတ် ဖုန်း PIN | locale/SettingsCopy.kt `appLockValue` |
| PaiSeN is locked | PaiSeN ကို သော့ခတ်ထားတယ် | locale/SettingsCopy.kt `lockedTitle` |
| Unlock to see your spending. | သင့်အသုံးစရိတ်ကို ကြည့်ဖို့ သော့ဖွင့်ပါ။ | locale/SettingsCopy.kt `lockedText` |
| Unlock | သော့ဖွင့်မယ် | locale/SettingsCopy.kt `unlock` |
| Unlock PaiSeN | PaiSeN ကို သော့ဖွင့်မယ် | locale/SettingsCopy.kt `unlockReason` |
| Fingerprint, face or phone PIN. Also hides amounts in notifications. | လက်ဗွေ၊ မျက်နှာ ဒါမှမဟုတ် ဖုန်း PIN။ အသိပေးချက်တွေမှာလည်း ငွေပမာဏ မပြဘူး။ | `AppLockCopy` rowValue |
| Turn off App lock | အက်ပ် သော့ခတ်တာကို ပိတ်မယ် | `AppLockCopy` turnOffReason |
| Save a copy of your ledger | ငွေစာရင်း မိတ္တူ သိမ်းမယ် | `AppLockCopy` exportReason |
| App lock is on. Open PaiSeN to see your spending. | အက်ပ် သော့ခတ်ထားတယ်။ သင့်အသုံးစရိတ်ကို ကြည့်ဖို့ PaiSeN ကို ဖွင့်ပါ။ | `AppLockCopy` spendingHidden |
| A repeat is due tomorrow | ထပ်ခါထပ်ခါ စရိတ်တစ်ခု မနက်ဖြန် လာမယ် | `AppLockCopy` repeatTomorrow |
| Lock PaiSeN? | PaiSeN ကို သော့ခတ်မလား။ | `AppLockCopy` offerTitle |
| Ask for your fingerprint, face or phone PIN when PaiSeN opens. It also hides amounts in notifications. You can change this in Settings. | PaiSeN ဖွင့်တိုင်း လက်ဗွေ၊ မျက်နှာ ဒါမှမဟုတ် ဖုန်း PIN တောင်းမယ်။ အသိပေးချက်တွေမှာလည်း ငွေပမာဏ မပြဘူး။ ဆက်တင်မှာ ပြန်ပြောင်းလို့ရတယ်။ | `AppLockCopy` offerText |
| Turn on App lock | အက်ပ် သော့ခတ်တာကို ဖွင့်မယ် | `AppLockCopy` offerTurnOn |

## Money in from slips (#26, new, 16 Nov)

| English | Burmese | Where |
| --- | --- | --- |
| Money in from | ဝင်ငွေ ပေးသူ | locale/IncomeSlipCopy.kt `moneyInFrom` |
| Your name on slips | စလစ်ပေါ်က သင့်နာမည် | locale/IncomeSlipCopy.kt `ownerRow` |
| Not learned yet | မသိရသေးဘူး | locale/IncomeSlipCopy.kt `ownerUnknown` |
| As K PLUS prints you as the sender, like MR. THAW Z. A slip that names you as the recipient is filed as money in. Leave it empty and PaiSeN learns it again from your own slips. | K PLUS က ပေးပို့သူအဖြစ် ထုတ်တဲ့အတိုင်း၊ ဥပမာ MR. THAW Z။ သင့်ကို လက်ခံသူအဖြစ် ဖော်ပြထားတဲ့ စလစ်ကို ဝင်ငွေအဖြစ် သိမ်းမယ်။ ဗလာထားရင် သင့်ကိုယ်ပိုင် စလစ်တွေကနေ PaiSeN ပြန်သင်ယူမယ်။ | locale/IncomeSlipCopy.kt `ownerHint` |
| Save | သိမ်းမယ် | locale/IncomeSlipCopy.kt `save` |
| Cancel | မလုပ်တော့ဘူး | locale/IncomeSlipCopy.kt `cancel` |

## Home currency and home time zone (16 Nov, not yet checked)

| English | Burmese | Where |
|---|---|---|
| Change | ပြောင်းမယ် | `CurrencyCopy` change |
| Home currency | အဓိက ငွေကြေး | `CurrencyCopy` homeTitle |
| Every total counts in this currency. Days start at midnight, {zone} time. | စုစုပေါင်းတွေ အားလုံးကို ဒီငွေနဲ့ တွက်တယ်။ နေ့တစ်နေ့က {zone} အချိန် သန်းခေါင်မှာ စတယ်။ | `CurrencyCopy` homeIntro |
| Your ledger already has entries, so changing this converts every amount. | မှတ်တမ်းတွေ ရှိနေပြီမို့ ဒါကို ပြောင်းရင် ပမာဏ အားလုံးကို ပြောင်းတွက်ရမယ်။ | `CurrencyCopy` homeHasRows |
| Change to {code}? | {code} ကို ပြောင်းမလား | `CurrencyCopy` convertTitle |
| Every amount converts at this rate. Each entry keeps its old amount and the rate beside it. | ပမာဏ အားလုံးကို ဒီနှုန်းနဲ့ ပြောင်းတွက်မယ်။ မှတ်တမ်းတိုင်းမှာ အရင်ပမာဏနဲ့ နှုန်းကို ဘေးမှာ ထားမယ်။ | `CurrencyCopy` convertBody |
| {from} becomes {to} | {from} က {to} ဖြစ်မယ် | `CurrencyCopy` convertExample |
| Export a backup first | အရင် backup ထုတ်မယ် | `CurrencyCopy` backupFirst |
| Nothing changed. The entries could not be converted. | ဘာမှ မပြောင်းဘူး။ မှတ်တမ်းတွေကို ပြောင်းတွက်လို့ မရဘူး။ | `CurrencyCopy` convertFailed |
| This file counts in {file}. This phone counts in {here}. | ဒီဖိုင်က {file} နဲ့ တွက်ထားတယ်။ ဒီဖုန်းက {here} နဲ့ တွက်တယ်။ | `PhrasesCopy` backupOtherHome |
| Timezone screen: "Bangkok" is now the home zone's place | ဘန်ကောက် / ရန်ကုန် | `SettingsCopy` zonePlace |
| A {code} slip needs a rate | {code} စလစ်အတွက် ငွေလဲနှုန်း လိုတယ် | `CurrencyCopy` rateNeeded |
| Rate needed | နှုန်း လိုတယ် | `CurrencyCopy` reasonRate |
| one needs a rate / {n} need a rate | နှုန်းလိုတာ {n} ခု | `CurrencyCopy` slipsNeedRate |
| Saved as {home} | {home} အဖြစ် သိမ်းမယ် | `CurrencyCopy` savedAs (was inBaht) |
| Every total counts in this currency. Days start at midnight, {zone} time. | (unchanged) {zone} is now the place, "ရန်ကုန်", not "Asia/Yangon" | `CurrencyCopy` homeIntro |

## Design v2 (#73), not reviewed yet

| English | Burmese | Where |
|---|---|---|
| This file was refused. | ဒီဖိုင်ကို လက်မခံဘူး။ | `SettingsCopy` fileRefused |
| Your ledger is untouched. | သင့်မှတ်တမ်းကို ဘာမှ မထိဘူး။ | `SettingsCopy` ledgerUntouched |
| Nothing from this file was imported. | ဒီဖိုင်ထဲက ဘာမှ မထည့်ဘူး။ | `SettingsCopy` nothingImported |
| Choose another file | နောက်ဖိုင် ရွေးမယ် | `SettingsCopy` chooseAnotherFile |

## Settings regrouped (Hick's law pass, 22 Nov), not reviewed yet

| English | Burmese | Where |
|---|---|---|
| Backup | Backup | `SettingsCopy` backupRow |
| Import log | ထည့်သွင်း မှတ်တမ်း | `SettingsCopy` importLog |
| Restore from a backup | Backup ကနေ ပြန်ယူမယ် | `SettingsCopy` restoreBackup |
| Help and feedback | အကူအညီနဲ့ အကြံပြုချက် | `SettingsCopy` helpRow |
| Send feedback, licences | အကြံပြုချက် ပို့မယ်၊ လိုင်စင်များ | `SettingsCopy` helpValue |
| Your spending stays on this phone. Only shared groups sync, with the people in them. | သင့်အသုံးစရိတ်တွေ ဒီဖုန်းထဲမှာပဲ ရှိတယ်။ Shared group တွေကိုပဲ အဖွဲ့ထဲက လူတွေနဲ့ sync လုပ်တယ်။ | `SettingsCopy` footer (two reviewed sentences joined) |

## Settings by topic (25 Dec), not reviewed yet

Each topic's row on Settings says how it is set now. {folders} and {goal} are names the reader chose.

| English | Burmese | Where |
|---|---|---|
| Today's cards, timezone and more | ဒီနေ့ ကတ်တွေ၊ အချိန်ဇုန်နဲ့ အခြား | `SettingsCopy` advancedValue |
| Small things most people leave as they are. | လူအများစု မပြောင်းဘဲ ထားတဲ့ အသေးအဖွဲလေးတွေပါ။ | `SettingsCopy` advancedIntro |
| On Today | ဒီနေ့ စာမျက်နှာမှာ | `SettingsCopy` groupOnToday |
| This phone | ဒီဖုန်း | `SettingsCopy` groupThisPhone |
| Search settings | ဆက်တင် ရှာမယ် | `SettingsCopy` search |
| No setting matches that | ကိုက်တဲ့ ဆက်တင် မရှိဘူး | `SettingsCopy` nothingFound |
| Slips | စလစ် | `SettingsCopy` topicSlips |
| {folders} · import is on | {folders} · နောက်ကွယ်က ထည့်နေတယ် | `SettingsCopy` slipsLine |
| {folders} · import is off | {folders} · နောက်ကွယ်က မထည့်ဘူး | `SettingsCopy` slipsLine |
| Notifications | အသိပေးချက် | `SettingsCopy` topicNotifications |
| Slips, evening summary at 20:00 | စလစ်၊ ညနေ အနှစ်ချုပ် 20:00 | `SettingsCopy` notificationsLine |
| Evening summary at 20:00 | ညနေ အနှစ်ချုပ် 20:00 | `SettingsCopy` notificationsLine |
| All off | အားလုံး ပိတ်ထားတယ် | `SettingsCopy` notificationsLine |
| Off until you allow notifications | အသိပေးချက် ခွင့်မပြုမချင်း ပိတ်ထားမယ် | `SettingsCopy` notificationsBlocked |
| Notifications are off for PaiSeN in system settings. | ဖုန်းဆက်တင်မှာ PaiSeN အတွက် အသိပေးချက်တွေ ပိတ်ထားတယ်။ | `SettingsCopy` notificationsRefused |
| Money | ငွေ | `SettingsCopy` topicMoney |
| THB · 8 categories | THB · အမျိုးအစား ၈ | `SettingsCopy` moneyLine |
| Goals and play | ပန်းတိုင်နဲ့ ကစားစရာ | `SettingsCopy` topicGoals |
| {goal} · Play is on | {goal} · ကစားစရာ ဖွင့်ထားတယ် | `SettingsCopy` goalsLine |
| {goal} · Play is off | {goal} · ကစားစရာ ပိတ်ထားတယ် | `SettingsCopy` goalsLine |
| Safety and privacy | လုံခြုံရေးနဲ့ ကိုယ်ရေးအချက်အလက် | `SettingsCopy` topicSafety |
| Last copy Sun 1 Nov · app lock is on | နောက်ဆုံး သိမ်းခဲ့တာ … · အက်ပ် သော့ခတ်ထားတယ် | `SettingsCopy` safetyLine |
| Never backed up · app lock is off | backup မလုပ်ရသေးဘူး · အက်ပ် သော့မခတ်ထားဘူး | `SettingsCopy` safetyLine |
| Unread slip pictures | မဖတ်ရသေးတဲ့ စလစ်ပုံတွေ | `SettingsCopy` keepUnreadSlips (was "Keep unread slips") |
| Morning and evening cards | မနက်နဲ့ ညနေ ကတ်တွေ | `SettingsCopy` moodByTimeOfDay (was "Mood by time of day") |
| Frosted tab bar | မှုန်ဝါးတဲ့ tab bar | `SettingsCopy` transparency (was "Transparency") |
| Shows what scrolls under it | အောက်မှာ ရွေ့နေတာတွေ မြင်ရတယ် | `SettingsCopy` transparencyValue (was "Frosted nav bar") |
| Weekly note tone | အပတ်စဉ် မှတ်ချက် လေသံ | `NoteCopy` toneTitle (was "Note tone") |
| Not signed in | အကောင့် မဝင်ရသေးဘူး | `SharedAccountCopy` signedOut |
| Password | စကားဝှက် | `BackupPasswordCopy` password |
| Type it again | ထပ်ရိုက်ပါ | `BackupPasswordCopy` again |
| Show | ပြမယ် | `BackupPasswordCopy` show |
| Hide | ဖျောက်မယ် | `BackupPasswordCopy` hide |
| 8 or more English letters, numbers or symbols, so any phone can type it. | အင်္ဂလိပ်စာလုံး၊ ဂဏန်း၊ သင်္ကေတ ၈ လုံးနဲ့ အထက်။ ဒါမှ ဘယ်ဖုန်းမှာမဆို ရိုက်လို့ရမယ်။ | `BackupPasswordCopy` rule |
| The two passwords are not the same. | စကားဝှက် နှစ်ခု မတူဘူး။ | `BackupPasswordCopy` differ |
| Keep this password safe. | ဒီစကားဝှက်ကို မှတ်ထားပါ။ | `BackupPasswordCopy` keepTitle |
| If you forget it, nobody can open this file. PaiSeN cannot either. | မေ့သွားရင် ဒီဖိုင်ကို ဘယ်သူမှ ဖွင့်လို့ မရတော့ဘူး။ PaiSeN လည်း မဖွင့်နိုင်ဘူး။ | `BackupPasswordCopy` keepText |
| Save without a password | စကားဝှက်မပါဘဲ သိမ်းမယ် | `BackupPasswordCopy` saveWithout |
| Anyone who gets this file can read it, with every amount and note. It opens on any computer, without this app. | ဒီဖိုင်ကို ရတဲ့သူတိုင်း ငွေပမာဏနဲ့ မှတ်ချက် အားလုံးကို ဖတ်လို့ရမယ်။ ဒီအက်ပ် မလိုဘဲ ဘယ်ကွန်ပျူတာမှာမဆို ဖွင့်လို့ရတယ်။ | `BackupPasswordCopy` withoutText |
| Locking your file… | ဖိုင်ကို သော့ခတ်နေတယ်… | `BackupPasswordCopy` locking |
| This file has a password | ဒီဖိုင်မှာ စကားဝှက် ရှိတယ် | `BackupPasswordCopy` neededTitle |
| Type the password you chose when you saved it. | သိမ်းတုန်းက ရွေးခဲ့တဲ့ စကားဝှက်ကို ရိုက်ပါ။ | `BackupPasswordCopy` neededText |
| That password did not open this file. | ဒီစကားဝှက်နဲ့ ဖိုင်ကို ဖွင့်လို့ မရဘူး။ | `BackupPasswordCopy` wrong |
| Open | ဖွင့်မယ် | `BackupPasswordCopy` open |
| Opening… | ဖွင့်နေတယ်… | `BackupPasswordCopy` opening |
