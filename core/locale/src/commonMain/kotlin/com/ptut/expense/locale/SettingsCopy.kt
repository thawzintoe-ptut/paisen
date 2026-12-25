package com.ptut.expense.locale

/** Settings, its rows, the screens they open, and what each platform says about importing. */
data class SettingsCopy(
    val title: String = "Settings",
    val privacyTitle: String = "Your spending stays on this phone.",
    val privacyText: String = "Slips, totals and reports never leave it, and account numbers on slips are never stored. Only shared groups sync, with the people in them.",
    val needsAttention: String = "Needs your attention",
    val groupHelp: String = "Help",
    val advanced: String = "Advanced",
    val advancedValue: String = "Today's cards, timezone and more",
    val advancedIntro: String = "Small things most people leave as they are.",
    val groupOnToday: String = "On Today",
    val groupThisPhone: String = "This phone",
    val search: String = "Search settings",
    val nothingFound: String = "No setting matches that",
    // Each topic's line says how it is set now. A null is something this phone or build does not have.
    val topicSlips: String = "Slips",
    val slipsLine: (from: String, importing: Boolean?) -> String = { from, importing -> from + importing.say(on = " · import is on", off = " · import is off") },
    val topicNotifications: String = "Notifications",
    val notificationsLine: (slips: Boolean, eveningAt: String?) -> String = { slips, eveningAt ->
        when {
            slips && eveningAt != null -> "Slips, evening summary at $eveningAt"
            slips -> "Slips"
            eveningAt != null -> "Evening summary at $eveningAt"
            else -> "All off"
        }
    },
    /** On here, and stopped by the phone. */
    val notificationsBlocked: String = "Off until you allow notifications",
    /** Said when a notification switch is tapped on while the phone refuses. */
    val notificationsRefused: String = "Notifications are off for PaiSeN in system settings.",
    val topicMoney: String = "Money",
    val moneyLine: (currency: String?, categories: Int) -> String = { currency, categories ->
        (currency?.let { "$it · " } ?: "") + "$categories ${if (categories == 1) "category" else "categories"}"
    },
    val topicGoals: String = "Goals and play",
    val goalsLine: (goal: String, playing: Boolean?) -> String = { goal, playing -> goal + playing.say(on = " · Play is on", off = " · Play is off") },
    val topicSafety: String = "Safety and privacy",
    val safetyLine: (lastCopy: String?, locked: Boolean?) -> String = { lastCopy, locked ->
        (lastCopy?.let { "Last copy $it" } ?: "Never backed up") + locked.say(on = " · app lock is on", off = " · app lock is off")
    },
    val backupRow: String = "Backup",
    val importLog: String = "Import log",
    val restoreBackup: String = "Restore from a backup",
    val helpRow: String = "Help and feedback",
    val helpValue: String = "Send feedback, licences",
    val footer: String = "Your spending stays on this phone. Only shared groups sync, with the people in them.",
    val goalJarNone: String = "Set a saving goal",
    val photoFolders: String = "Photo folders",
    val backgroundImport: String = "Background import",
    val keepUnreadSlips: String = "Unread slip pictures",
    val thenDeleted: (String) -> String = { retention -> "$retention, then removed from PaiSeN" },
    val activity: String = "Activity",
    val lastImport: (String) -> String = { elapsed -> "Last import $elapsed ago" },
    val noImportYet: String = "No import yet",
    val categoryCounts: (Int, Int) -> String = { c, s ->
        "$c ${if (c == 1) "category" else "categories"} · $s ${if (s == 1) "sub-category" else "sub-categories"}"
    },
    val moodByTimeOfDay: String = "Morning and evening cards",
    val moodValue: String = "Morning recap, evening receipt",
    val shareUsage: String = "Share usage counts",
    val shareUsageValue: String = "Counts like slips filed, never amounts or names",
    val weeklyCheckIn: String = "Weekly check-in",
    val weeklyCheckInValue: String = "Mondays, last week beside a usual one",
    val slipNotices: String = "Slip notifications",
    val slipNoticesValue: String = "When a slip is filed or needs a check",
    val eveningSummary: String = "Evening summary",
    val eveningSummaryValue: String = "Your day each evening, your week on Sundays",
    val eveningTime: String = "Summary time",
    val transparency: String = "Frosted tab bar",
    val transparencyValue: String = "Shows what scrolls under it",
    val appLock: String = "App lock",
    val appLockValue: String = "Fingerprint, face or phone PIN",
    val lockedTitle: String = "PaiSeN is locked",
    val lockedText: String = "Unlock to see your spending.",
    val unlock: String = "Unlock",
    val unlockReason: String = "Unlock PaiSeN",
    val timezone: String = "Timezone",
    val timezoneValue: (zone: String) -> String = { zone -> "$zone · day ends midnight" },
    val exportLedger: String = "Export",
    val exportValue: String = "Backup file",
    val lastCopy: (String) -> String = { day -> "Last copy $day" },
    val onlyOnThisPhone: (Int) -> String = { count -> "${count.grouped()} entries live only on this phone" },
    val sinceLastCopy: (Int) -> String = { count -> "${count.grouped()} entries since your last copy" },
    val importLedger: String = "Import",
    val importValue: String = "Adds what's new, keeps what you have",
    val assistant: String = "On-device assistant",
    val licences: String = "Licences",
    val licencesValue: String = "Fonts and Burmese text",
    val feedback: String = "Send feedback",
    val feedbackSubject: (version: String) -> String = { version -> "PaiSeN feedback ($version)" },
    /** The blank lines are where the person writes; the last two say which build and phone. */
    val feedbackBody: (version: String, device: String) -> String = { version, device -> "What happened?\n\n\n\nPaiSeN $version\n$device" },
    val noEmailApp: (address: String) -> String = { address -> "No email app on this phone. Write to $address." },
    val rateApp: String = "Rate PaiSeN",
    val rateAppValue: String = "On Google Play",
    val shareApp: String = "Share PaiSeN",
    val shareAppValue: String = "Send a friend the link",
    val shareAppText: (link: String) -> String = { link -> "PaiSeN reads bank slips from your photos and keeps track of your spending. $link" },
    val importOff: String = "Off · scans when you open the app",
    val lastRunInRow: (String) -> String = { elapsed -> "last run $elapsed ago" },
    val noRunYet: String = "no run yet",
    val noFolderWatched: String = "No folder watched",
    val importOn: String = "On",
    val androidImportExplanation: String = "The app looks in your watched folders about every 15 minutes, even when " +
        "it is closed. Android decides the exact moment, so a slip can take a little longer to " +
        "appear on a phone that is saving battery. Opening the app always scans straight away.",
    val noAlbumWatched: String = "No album watched",
    val onEachAppOpen: String = "On each app open",
    val iosImportExplanation: String = "iOS gives an app no reliable window to work in while it is closed, so " +
        "there is no schedule to switch here. Your watched albums are read every time you open the " +
        "app, and whatever K PLUS saved while you were away is picked up then.",
    val scanInBackground: String = "Scan in the background",
    val off: String = "Off",
    val noSchedule: String = "There is no schedule to switch on this phone, so nothing here can be turned off.",
    val looking: String = "Looking…",
    val checkNow: String = "Check for slips now",
    val turningOffNote: String = "Turning this off does not stop the app importing. It stops the app " +
        "looking while it is closed. Opening it still reads whatever is waiting.",
    val lastRun: (String) -> String = { elapsed -> "Last run $elapsed ago" },
    val nothingImportedYet: String = "Nothing has been imported yet",
    val scanCouldNotRun: String = "The scan could not run. Check that PaiSeN can see your photos, then try again.",
    val scanCouldNotFinish: String = "The scan could not finish. Activity says why.",
    val noNewSlips: String = "No new slips in your folders",
    val scanFound: (Int, Int, Int) -> String = { found, filed, queued -> "Found $found · filed $filed · $queued waiting for you" },
    val keepIntro: String = "A slip the app could not read keeps its picture so you can look at it and " +
        "fill in what is missing. After that PaiSeN removes its copy. Your gallery photo stays.",
    val keptNone: String = "No slips are waiting",
    val keptWaiting: (Int) -> String = { held -> "$held ${if (held == 1) "slip is" else "slips are"} waiting for you" },
    val cleanSlipDeleted: String = "A slip that files cleanly is removed from PaiSeN straight away.",
    val englishSlipsTitle: String = "Slips read best in English.",
    val englishSlipsText: String = "The reader is set up for English, so a slip printed in Thai comes back " +
        "part-read or not at all. Set K PLUS to English and fewer slips end up here.",
    val keepThemFor: String = "Keep them for",
    val noForever: String = "There is no option to keep them for ever. A slip picture carries the " +
        "account number this app promises never to store, so it always has an end.",
    val oldestLosesImageToday: String = "The oldest loses its image today",
    val oldestDaysLeft: (Int) -> String = { days -> if (days == 1) "The oldest has 1 day left" else "The oldest has $days days left" },
    val exportIntro: String = "Your transactions and their notes, your categories, sub-categories and shop rules, and the " +
        "groups kept only on this phone, in one backup file you choose the home for. Groups you share online come back " +
        "when you sign in. It is plain JSON, so it opens on any computer and does not need this app to be readable.",
    val savedAs: (String) -> String = { fileName -> "Saved as $fileName" },
    val exportEmpty: String = "There will be a file to keep as soon as your history has something in it.",
    val saveACopy: String = "Save a copy",
    val exportFootnote: String = "Nothing is uploaded. The file goes where you put it and nowhere else.",
    val importIntro: String = "Pick a backup file this app exported. You see what it holds first, then what is new is added to what you already have.",
    val nothingDeleted: String = "Nothing is deleted.",
    val importCardText: String = "This adds rows, it never replaces them. A transaction the file and your " +
        "history both hold is kept once, not twice, and a category this phone already has stays as it is.",
    val inThisFile: String = "In this file",
    val fileHoldsNoTransactions: String = "No transactions",
    val shopRuleCount: (Int) -> String = { count -> if (count == 1) "1 shop rule" else "$count shop rules" },
    /** S06: the Advanced row. */
    val shopRules: String = "Shop rules",
    val shopsFiled: (Int) -> String = { count -> if (count == 1) "1 shop filed by itself" else "$count shops filed by themselves" },
    /** Backup format 9: said on the preview, since these replace this phone's rather than adding to them. */
    val fileSettings: String = "settings, which replace this phone's",
    val chooseAFile: String = "Choose a file",
    /** #73: leads the reason a chosen file was refused, as "This file was refused. It was written by…". */
    val fileRefused: String = "This file can't be imported",
    val ledgerUntouched: String = "Nothing in your ledger changed.",
    /** #112: on the Export screen, so a restore is two taps from Settings. */
    val importInstead: String = "Import a backup",
    val lastMerged: String = "Just imported",
    val chooseAnotherFile: String = "Choose another file",
    val savedTo: (String) -> String = { place -> "Saved to $place" },
    val didNotWork: String = "That did not work. Nothing was changed.",
    val licenceNotOpened: String = "This text could not be opened. Try again.",
    val counting: String = "Counting what you have…",
    val nothingToExport: String = "Nothing to export yet",
    val holding: (Int, String) -> String = { count, oldest ->
        "$count ${if (count == 1) "transaction" else "transactions"}, back to $oldest"
    },
    /** #43: the city of the home zone, as this language names it: "Bangkok", "Yangon". */
    val zonePlace: (zone: String) -> String = { zone -> zone.substringAfterLast('/').replace('_', ' ') },
    val timezoneIntro: (place: String) -> String = { place ->
        "A day in this app runs midnight to midnight in $place. It does not follow " +
            "your phone, so travelling never moves a payment onto another day."
    },
    val timezoneFixed: String = "Fixed. Changing it would move history between days, and a total that " +
        "quietly changes is the one thing this app must not do.",
    val dayYouAreIn: String = "The day you are in",
    val timezoneFootnote: (place: String) -> String = { place ->
        "Reports count into the same days, so a week here is seven $place days " +
            "however many timezones you crossed inside it."
    },
    val assistantIntro: String = "Type a sentence in Burmese, Thai or English, and the Add sheet fills itself. " +
        "You still check it and tap Save.",
    val assistantPrivacy: String = "It runs on this phone. What you type never leaves it, and the model " +
        "comes from the app store only on Wi-Fi, only when you ask.",
    val downloadOnWifi: String = "Download on Wi-Fi",
    val removeFromPhone: String = "Remove from this phone",
    val shortCommands: String = "Short commands like \"coffee 60\" work without the model.",
    val modelNotOffered: String = "Not in this build yet",
    val modelNotInstalled: (String) -> String = { size -> "Not on this phone · $size" },
    val modelDownloading: (String, String) -> String = { done, size -> "Downloading · $done of $size" },
    val modelReady: (String) -> String = { size -> "On this phone · $size" },
    val modelWaitingForWifi: String = "Waiting for Wi-Fi",
    val modelNoRoom: String = "Not enough room on this phone",
    val modelStoreOnly: String = "Install the app from Google Play to download it",
    /** #207: a test install, which Play never hands the model. */
    val modelNeedsStore: (String) -> String = { size -> "This copy didn't come from Google Play, so it can't get the $size model" },
    val getFromPlay: String = "Get PaiSen on Google Play",
    val modelNotLoaded: String = "The model could not start. Remove it and download it again",
    val licencesIntro: String = "What ships inside the app, and the terms it ships under.",
    val coversTypeface: String = "The typeface",
    val coversFigures: String = "The figures",
    val coversZawgyi: String = "Reading Burmese typed in Zawgyi",
    val coversModel: String = "The on-device assistant's model",
)

val BurmeseSettings = SettingsCopy(
    title = "ဆက်တင်",
    privacyTitle = "သင့်အသုံးစရိတ်တွေ ဒီဖုန်းထဲမှာပဲ ရှိတယ်။",
    privacyText = "စလစ်၊ စုစုပေါင်းနဲ့ အစီရင်ခံစာတွေ ဒီဖုန်းထဲမှာ လုံခြုံပါတယ်။ စလစ်ပေါ်က အကောင့်နံပါတ်တွေကိုလည်း ဘယ်တော့မှ မသိမ်းဘူး။ Shared group တွေကိုပဲ အဖွဲ့ထဲက လူတွေနဲ့ sync လုပ်တယ်။",
    needsAttention = "သင် ကြည့်ဖို့ လိုတယ်",
    groupHelp = "အကူအညီ",
    advanced = "အဆင့်မြင့်",
    advancedValue = "ဒီနေ့ ကတ်တွေ၊ အချိန်ဇုန်နဲ့ အခြား",
    advancedIntro = "လူအများစု မပြောင်းဘဲ ထားတဲ့ အသေးအဖွဲလေးတွေပါ။",
    groupOnToday = "ဒီနေ့ စာမျက်နှာမှာ",
    groupThisPhone = "ဒီဖုန်း",
    search = "ဆက်တင် ရှာမယ်",
    nothingFound = "ကိုက်တဲ့ ဆက်တင် မရှိဘူး",
    topicSlips = "စလစ်",
    slipsLine = { from, importing -> from + importing.say(on = " · နောက်ကွယ်က ထည့်နေတယ်", off = " · နောက်ကွယ်က မထည့်ဘူး") },
    topicNotifications = "အသိပေးချက်",
    notificationsLine = { slips, eveningAt ->
        when {
            slips && eveningAt != null -> "စလစ်၊ ညနေ အနှစ်ချုပ် $eveningAt"
            slips -> "စလစ်"
            eveningAt != null -> "ညနေ အနှစ်ချုပ် $eveningAt"
            else -> "အားလုံး ပိတ်ထားတယ်"
        }
    },
    notificationsBlocked = "အသိပေးချက် ခွင့်မပြုမချင်း ပိတ်ထားမယ်",
    notificationsRefused = "ဖုန်းဆက်တင်မှာ PaiSeN အတွက် အသိပေးချက်တွေ ပိတ်ထားတယ်။",
    topicMoney = "ငွေ",
    moneyLine = { currency, categories -> (currency?.let { "$it · " } ?: "") + "အမျိုးအစား ${categories.inMyanmarDigits()}" },
    topicGoals = "ပန်းတိုင်နဲ့ ကစားစရာ",
    goalsLine = { goal, playing -> goal + playing.say(on = " · ကစားစရာ ဖွင့်ထားတယ်", off = " · ကစားစရာ ပိတ်ထားတယ်") },
    topicSafety = "လုံခြုံရေးနဲ့ ကိုယ်ရေးအချက်အလက်",
    safetyLine = { lastCopy, locked ->
        (lastCopy?.let { "နောက်ဆုံး သိမ်းခဲ့တာ $it" } ?: "backup မလုပ်ရသေးဘူး") + locked.say(on = " · အက်ပ် သော့ခတ်ထားတယ်", off = " · အက်ပ် သော့မခတ်ထားဘူး")
    },
    backupRow = "Backup",
    importLog = "ထည့်သွင်း မှတ်တမ်း",
    restoreBackup = "Backup ကနေ ပြန်ယူမယ်",
    helpRow = "အကူအညီနဲ့ အကြံပြုချက်",
    helpValue = "အကြံပြုချက် ပို့မယ်၊ လိုင်စင်များ",
    footer = "သင့်အသုံးစရိတ်တွေ ဒီဖုန်းထဲမှာပဲ ရှိတယ်။ Shared group တွေကိုပဲ အဖွဲ့ထဲက လူတွေနဲ့ sync လုပ်တယ်။",
    goalJarNone = "စုဆောင်းမယ့် ပန်းတိုင် ထားမယ်",
    photoFolders = "ဓာတ်ပုံဖိုဒါများ",
    backgroundImport = "နောက်ကွယ်က ထည့်မယ်",
    keepUnreadSlips = "မဖတ်ရသေးတဲ့ စလစ်ပုံတွေ",
    thenDeleted = { retention -> "${retention}ပြီးရင် PaiSeN ထဲက ဖယ်မယ်" },
    activity = "လှုပ်ရှားမှု",
    lastImport = { elapsed -> "နောက်ဆုံး ထည့်တာ လွန်ခဲ့တဲ့ ${elapsed}က" },
    noImportYet = "ဘာမှ မထည့်ရသေးဘူး",
    categoryCounts = { c, s -> "အမျိုးအစား ${c.inMyanmarDigits()} · အမျိုးအစားခွဲ ${s.inMyanmarDigits()}" },
    moodByTimeOfDay = "မနက်နဲ့ ညနေ ကတ်တွေ",
    moodValue = "မနက် အနှစ်ချုပ်၊ ညနေ ဘောက်ချာ",
    shareUsage = "အသုံးပြုမှု အရေအတွက် မျှဝေမယ်",
    shareUsageValue = "စလစ် ဘယ်နှခု မှတ်လဲလို အရေအတွက်ပဲ၊ ငွေပမာဏ နာမည် မပါဘူး",
    weeklyCheckIn = "အပတ်စဉ် အနှစ်ချုပ်",
    weeklyCheckInValue = "တနင်္လာနေ့တိုင်း ပြီးခဲ့တဲ့ အပတ်ကို ပုံမှန် တစ်ပတ်နဲ့ ယှဉ်ပြတယ်",
    slipNotices = "စလစ် အသိပေးချက်",
    slipNoticesValue = "စလစ် သိမ်းတဲ့အခါ ဒါမှမဟုတ် စစ်ဖို့ လိုတဲ့အခါ",
    eveningSummary = "ညနေ အနှစ်ချုပ်",
    eveningSummaryValue = "ညနေတိုင်း ဒီနေ့၊ တနင်္ဂနွေတိုင်း ဒီအပတ်",
    eveningTime = "အနှစ်ချုပ် အချိန်",
    transparency = "မှုန်ဝါးတဲ့ tab bar",
    transparencyValue = "အောက်မှာ ရွေ့နေတာတွေ မြင်ရတယ်",
    appLock = "အက်ပ် သော့ခတ်မယ်",
    appLockValue = "လက်ဗွေ၊ မျက်နှာ ဒါမှမဟုတ် ဖုန်း PIN",
    lockedTitle = "PaiSeN ကို သော့ခတ်ထားတယ်",
    lockedText = "သင့်အသုံးစရိတ်ကို ကြည့်ဖို့ သော့ဖွင့်ပါ။",
    unlock = "သော့ဖွင့်မယ်",
    unlockReason = "PaiSeN ကို သော့ဖွင့်မယ်",
    timezone = "အချိန်ဇုန်",
    timezoneValue = { zone -> "$zone · သန်းခေါင်မှာ နေ့ကုန်" },
    zonePlace = { zone -> placeIn(zone, bangkok = "ဘန်ကောက်", yangon = "ရန်ကုန်") },
    exportLedger = "ထုတ်မယ်",
    exportValue = "backup ဖိုင်",
    lastCopy = { day -> "နောက်ဆုံး သိမ်းခဲ့တာ $day" },
    onlyOnThisPhone = { count -> "စာရင်း ${count.grouped().inMyanmarDigits()} ခုက ဒီဖုန်းထဲမှာပဲ ရှိတယ်" },
    sinceLastCopy = { count -> "နောက်ဆုံး သိမ်းပြီးကတည်းက စာရင်း ${count.grouped().inMyanmarDigits()} ခု" },
    importLedger = "သွင်းမယ်",
    importValue = "အသစ်တွေကို ထည့်မယ်၊ ရှိပြီးသားကို ထားမယ်",
    assistant = "ဖုန်းထဲက အကူ",
    licences = "လိုင်စင်များ",
    licencesValue = "ဖောင့်နဲ့ မြန်မာစာ",
    feedback = "အကြံပြုချက် ပို့မယ်",
    feedbackSubject = { version -> "PaiSeN အကြံပြုချက် ($version)" },
    feedbackBody = { version, device -> "ဘာဖြစ်ခဲ့လဲ ရေးပေးပါ။\n\n\n\nPaiSeN $version\n$device" },
    noEmailApp = { address -> "ဒီဖုန်းမှာ အီးမေးလ်အက်ပ် မရှိဘူး။ $address ဆီ ရေးပို့ပါ။" },
    rateApp = "PaiSeN ကို အဆင့်ပေးမယ်",
    rateAppValue = "Google Play မှာ",
    shareApp = "PaiSeN ကို မျှဝေမယ်",
    shareAppValue = "သူငယ်ချင်းကို လင့်ခ် ပို့မယ်",
    shareAppText = { link -> "PaiSeN က ဓာတ်ပုံထဲက ဘဏ်စလစ်တွေကို ဖတ်ပြီး အသုံးစရိတ်ကို မှတ်ပေးတယ်။ $link" },
    importOff = "ပိတ်ထားတယ် · အက်ပ်ဖွင့်ရင် စစ်တယ်",
    lastRunInRow = { elapsed -> "နောက်ဆုံး စစ်တာ လွန်ခဲ့တဲ့ ${elapsed}က" },
    noRunYet = "မစစ်ရသေးဘူး",
    noFolderWatched = "ဘယ်ဖိုဒါမှ မရွေးရသေးဘူး",
    importOn = "ဖွင့်ထားတယ်",
    androidImportExplanation = "အက်ပ်ပိတ်ထားရင်တောင် ရွေးထားတဲ့ ဖိုဒါတွေကို ၁၅ မိနစ်လောက်တိုင်း စစ်တယ်။ " +
        "အချိန်အတိအကျကို Android က ဆုံးဖြတ်တာမို့ ဘက်ထရီ ချွေတာနေတဲ့ ဖုန်းမှာ စလစ်ပေါ်လာဖို့ " +
        "နည်းနည်း ပိုကြာနိုင်တယ်။ အက်ပ်ဖွင့်ရင်တော့ ချက်ချင်း စစ်တယ်။",
    noAlbumWatched = "ဘယ်အယ်လ်ဘမ်မှ မရွေးရသေးဘူး",
    onEachAppOpen = "အက်ပ်ဖွင့်တိုင်း",
    iosImportExplanation = "အက်ပ်ပိတ်ထားချိန်မှာ iOS က အလုပ်လုပ်ဖို့ ယုံကြည်ရတဲ့ အချိန် မပေးဘူး၊ " +
        "ဒါကြောင့် ဒီမှာ ဖွင့်ပိတ်စရာ အချိန်ဇယား မရှိဘူး။ ရွေးထားတဲ့ အယ်လ်ဘမ်တွေကို အက်ပ်ဖွင့်တိုင်း ဖတ်တယ်၊ " +
        "သင်မရှိတုန်း K PLUS သိမ်းထားသမျှကို အဲဒီအချိန်မှာ ယူတယ်။",
    scanInBackground = "နောက်ကွယ်မှာ စစ်မယ်",
    off = "ပိတ်ထားတယ်",
    noSchedule = "ဒီဖုန်းမှာ ဖွင့်ပိတ်စရာ အချိန်ဇယား မရှိဘူး၊ ဒါကြောင့် ဒီမှာ ပိတ်စရာ ဘာမှ မရှိဘူး။",
    looking = "ရှာနေတယ်…",
    checkNow = "စလစ် အခု စစ်မယ်",
    turningOffNote = "ဒါကို ပိတ်လည်း အက်ပ်က စလစ်ထည့်တာ မရပ်ဘူး။ အက်ပ်ပိတ်ထားချိန်မှာ မစစ်တော့တာပဲ။ " +
        "အက်ပ်ဖွင့်ရင် စောင့်နေတာတွေကို ဖတ်တုန်းပဲ။",
    lastRun = { elapsed -> "နောက်ဆုံး စစ်တာ လွန်ခဲ့တဲ့ ${elapsed}က" },
    nothingImportedYet = "ဘာမှ မထည့်ရသေးဘူး",
    scanCouldNotRun = "စစ်လို့ မရဘူး။ PaiSeN က ဓာတ်ပုံတွေကို ကြည့်ခွင့်ရှိလား စစ်ပြီး ထပ်ကြိုးစားပါ။",
    scanCouldNotFinish = "စစ်တာ မပြီးဘူး။ အကြောင်းရင်းကို လှုပ်ရှားမှုမှာ ကြည့်ပါ",
    noNewSlips = "ဖိုဒါတွေထဲမှာ စလစ်အသစ် မရှိဘူး",
    scanFound = { found, filed, queued -> "စလစ် ${found.inMyanmarDigits()} ခု တွေ့တယ် · ${filed.inMyanmarDigits()} ခု ထည့်ပြီး · ${queued.inMyanmarDigits()} ခု စစ်ဖို့ကျန်" },
    keepIntro = "အက်ပ်က ဖတ်လို့မရတဲ့ စလစ်ရဲ့ ပုံကို သိမ်းထားတယ်၊ ဒါမှ သင် ကြည့်ပြီး လိုတာ ဖြည့်လို့ရမယ်။ " +
        "ပြီးရင် PaiSeN ထဲက ဖယ်မယ်။ ဂယ်လာရီထဲက ပုံကတော့ ဒီအတိုင်း ရှိမယ်။",
    keptNone = "စောင့်နေတဲ့ စလစ် မရှိဘူး",
    keptWaiting = { held -> "စလစ် ${held.inMyanmarDigits()} ခု သင့်ကို စောင့်နေတယ်" },
    cleanSlipDeleted = "အဆင်ပြေပြေ ထည့်ပြီးသွားတဲ့ စလစ်ကို PaiSeN ထဲက ချက်ချင်း ဖယ်တယ်။",
    englishSlipsTitle = "စလစ်က အင်္ဂလိပ်လိုဆို အဖတ်ရ အကောင်းဆုံး။",
    englishSlipsText = "ဖတ်တဲ့စနစ်ကို အင်္ဂလိပ်အတွက် ပြင်ထားတာမို့ ထိုင်းလို ထုတ်ထားတဲ့ စလစ်ကို တစ်ဝက်ပဲ ဖတ်ရတာ " +
        "ဒါမှမဟုတ် လုံးဝ မဖတ်ရတာ ဖြစ်တတ်တယ်။ K PLUS ကို English ထားရင် ဒီကို ရောက်လာတဲ့ စလစ် နည်းသွားမယ်။",
    keepThemFor = "ဘယ်လောက်ကြာ သိမ်းမလဲ",
    noForever = "အမြဲတမ်း သိမ်းထားလို့ မရဘူး။ စလစ်ပုံမှာ ဒီအက်ပ်က ဘယ်တော့မှ မသိမ်းဘူးလို့ ကတိပေးထားတဲ့ " +
        "အကောင့်နံပါတ် ပါတာမို့ အမြဲ ဖျက်ရမယ့်ရက် ရှိတယ်။",
    oldestLosesImageToday = "အဟောင်းဆုံး စလစ်ရဲ့ ပုံကို ဒီနေ့ ဖျက်မယ်",
    oldestDaysLeft = { days -> "အဟောင်းဆုံး စလစ်မှာ ${days.inMyanmarDigits()} ရက် ကျန်တယ်" },
    exportIntro = "ငွေစာရင်းတွေနဲ့ သူတို့ရဲ့ မှတ်ချက်၊ အမျိုးအစား၊ အမျိုးအစားခွဲ၊ ဆိုင်စည်းမျဉ်းတွေနဲ့ ဒီဖုန်းထဲမှာပဲ ရှိတဲ့ " +
        "အဖွဲ့တွေကို သင်ရွေးတဲ့နေရာမှာ backup ဖိုင်တစ်ခုအဖြစ် ရေးမယ်။ အွန်လိုင်း Shared group တွေကတော့ အကောင့် ပြန်ဝင်ရင် " +
        "ပြန်ရောက်လာမယ်။ ရိုးရိုး JSON မို့ ဘယ်ကွန်ပျူတာမှာမဆို ဖွင့်လို့ရတယ်၊ ဖတ်ဖို့ ဒီအက်ပ် မလိုဘူး။",
    savedAs = { fileName -> "$fileName အဖြစ် သိမ်းမယ်" },
    exportEmpty = "မှတ်တမ်းထဲမှာ တစ်ခုခု ရှိလာတာနဲ့ သိမ်းစရာ ဖိုင် ရှိလာမယ်။",
    saveACopy = "မိတ္တူ သိမ်းမယ်",
    exportFootnote = "ဘာမှ upload မလုပ်ဘူး။ ဖိုင်က သင်ထားတဲ့နေရာကိုပဲ ရောက်တယ်။",
    importIntro = "ဒီအက်ပ်က ထုတ်ထားတဲ့ backup ဖိုင်ကို ရွေးပါ။ အထဲမှာ ဘာပါလဲ အရင်ပြမယ်၊ ပြီးမှ အသစ်တွေကို ရှိပြီးသားတွေထဲ ပေါင်းထည့်မယ်။",
    nothingDeleted = "ဘာမှ မဖျက်ဘူး။",
    importCardText = "အသစ်ပဲ ထည့်တယ်၊ ရှိပြီးသားကို အစားမထိုးဘူး။ ဖိုင်ထဲမှာရော မှတ်တမ်းထဲမှာရော ရှိတဲ့ စာရင်းကို " +
        "တစ်ခါပဲ သိမ်းတယ်၊ နှစ်ခါ မသိမ်းဘူး။ ဒီဖုန်းမှာ ရှိပြီးသား အမျိုးအစားကလည်း ဒီအတိုင်း ကျန်မယ်။",
    inThisFile = "ဒီဖိုင်ထဲမှာ",
    fileHoldsNoTransactions = "ငွေစာရင်း မပါဘူး",
    shopRuleCount = { count -> "ဆိုင်စည်းမျဉ်း ${count.inMyanmarDigits()} ခု" },
    shopRules = "ဆိုင်စည်းမျဉ်း",
    shopsFiled = { count -> "ဆိုင် ${count.inMyanmarDigits()} ခု အလိုလို စီထားတယ်" },
    fileSettings = "ဆက်တင်တွေ၊ ဒီဖုန်းက ဆက်တင်ကို အစားထိုးမယ်",
    chooseAFile = "ဖိုင် ရွေးမယ်",
    fileRefused = "ဒီဖိုင်ကို ထည့်လို့ မရဘူး",
    ledgerUntouched = "သင့်မှတ်တမ်းထဲက ဘာမှ မပြောင်းဘူး။",
    importInstead = "backup ထည့်မယ်",
    lastMerged = "အခုပဲ ထည့်ခဲ့တာ",
    chooseAnotherFile = "နောက်ဖိုင် ရွေးမယ်",
    savedTo = { place -> "$place မှာ သိမ်းပြီး" },
    didNotWork = "မရဘူး။ ဘာမှ မပြောင်းဘူး",
    licenceNotOpened = "ဒီစာကို ဖွင့်လို့ မရဘူး။ ထပ်ကြိုးစားပါ။",
    counting = "ရှိတာတွေ ရေတွက်နေတယ်…",
    nothingToExport = "ထုတ်စရာ မရှိသေးဘူး",
    holding = { count, oldest -> "${count.inMyanmarDigits()} ကြိမ်၊ $oldest ကစပြီး" },
    timezoneIntro = { place ->
        "ဒီအက်ပ်မှာ တစ်ရက်ဆိုတာ ${place}အချိန် သန်းခေါင်ကနေ သန်းခေါင်အထိပဲ။ ဖုန်းအချိန်ကို မလိုက်ဘူး၊ " +
            "ဒါကြောင့် ခရီးသွားလည်း ငွေပေးချေမှုတစ်ခုကို တခြားနေ့ မရွှေ့ဘူး။"
    },
    timezoneFixed = "ပြောင်းလို့ မရဘူး။ ပြောင်းရင် မှတ်တမ်းတွေ နေ့တစ်နေ့ကနေ တခြားနေ့ကို ရွှေ့သွားမယ်၊ " +
        "စုစုပေါင်း တိတ်တိတ်လေး ပြောင်းသွားတာက ဒီအက်ပ် လုံးဝ မဖြစ်စေရမယ့်အရာပဲ။",
    dayYouAreIn = "သင်ရောက်နေတဲ့ နေ့",
    timezoneFootnote = { place ->
        "အစီရင်ခံစာတွေလည်း ဒီနေ့တွေအတိုင်း တွက်တယ်၊ ဒါကြောင့် အချိန်ဇုန် ဘယ်နှစ်ခု ဖြတ်ခဲ့ခဲ့ " +
            "ဒီမှာ တစ်ပတ်ဆိုတာ $place ၇ ရက်ပဲ။"
    },
    assistantIntro = "မြန်မာ၊ ထိုင်း ဒါမှမဟုတ် အင်္ဂလိပ်လို စာတစ်ကြောင်း ရိုက်ပါ၊ စရိတ်အသစ် စာမျက်နှာက သူ့ဘာသာ ဖြည့်မယ်။ " +
        "သင် စစ်ပြီး သိမ်းမယ် ကို နှိပ်ရတုန်းပဲ။",
    assistantPrivacy = "ဒီဖုန်းပေါ်မှာပဲ အလုပ်လုပ်တယ်။ သင်ရိုက်တာ ဒီဖုန်းထဲမှာ လုံခြုံပါတယ်၊ model ကို " +
        "သင်တောင်းမှ Wi-Fi နဲ့ပဲ app store ကနေ ယူတယ်။",
    downloadOnWifi = "Wi-Fi နဲ့ ဒေါင်းမယ်",
    removeFromPhone = "ဒီဖုန်းကနေ ဖယ်မယ်",
    shortCommands = "\"coffee 60\" လို တိုတိုရိုက်တာက model မပါဘဲ ရတယ်။",
    modelNotOffered = "ဒီဗားရှင်းမှာ မပါသေးဘူး",
    modelNotInstalled = { size -> "ဒီဖုန်းမှာ မရှိဘူး · $size" },
    modelDownloading = { done, size -> "ဒေါင်းနေတယ် · $size ထဲက $done" },
    modelReady = { size -> "ဒီဖုန်းမှာ ရှိတယ် · $size" },
    modelWaitingForWifi = "Wi-Fi ကို စောင့်နေတယ်",
    modelNoRoom = "ဖုန်းထဲမှာ နေရာ မလောက်ဘူး",
    modelStoreOnly = "ဒေါင်းဖို့ Google Play ကနေ app ကို ထည့်ပါ",
    modelNeedsStore = { size -> "ဒီ app ကို Google Play ကနေ မထည့်ထားလို့ $size model ကို ယူလို့ မရဘူး" },
    getFromPlay = "Google Play မှာ PaiSen ကို ယူမယ်",
    modelNotLoaded = "model မစနိုင်ဘူး။ ဖယ်ပြီး ပြန်ဒေါင်းပါ",
    licencesIntro = "အက်ပ်ထဲ ပါတဲ့အရာတွေနဲ့ သူတို့ရဲ့ စည်းကမ်းချက်တွေ။",
    coversTypeface = "စာလုံး ဖောင့်",
    coversFigures = "ဂဏန်း ဖောင့်",
    coversZawgyi = "ဇော်ဂျီနဲ့ ရိုက်ထားတဲ့ မြန်မာစာ ဖတ်ဖို့",
    coversModel = "ဖုန်းထဲက အကူရဲ့ model",
)

val ThaiSettings = SettingsCopy(
    title = "ตั้งค่า",
    privacyTitle = "การใช้จ่ายของคุณอยู่ในโทรศัพท์เครื่องนี้",
    privacyText = "สลิป ยอดรวม และรายงานไม่ออกจากโทรศัพท์ และไม่เคยเก็บเลขบัญชีบนสลิป มีเพียงกลุ่มที่ซิงก์กับคนในกลุ่ม",
    needsAttention = "รอคุณจัดการ",
    groupHelp = "ความช่วยเหลือ",
    advanced = "ขั้นสูง",
    advancedValue = "การ์ดในหน้าวันนี้ เขตเวลา และอื่น ๆ",
    advancedIntro = "รายละเอียดเล็ก ๆ ที่คนส่วนใหญ่ไม่ต้องปรับ",
    groupOnToday = "ในหน้าวันนี้",
    groupThisPhone = "โทรศัพท์เครื่องนี้",
    search = "ค้นหาการตั้งค่า",
    nothingFound = "ไม่พบการตั้งค่าที่ตรงกัน",
    topicSlips = "สลิป",
    slipsLine = { from, importing -> from + importing.say(on = " · เปิดนำเข้าอยู่", off = " · ปิดนำเข้าอยู่") },
    topicNotifications = "การแจ้งเตือน",
    notificationsLine = { slips, eveningAt ->
        when {
            slips && eveningAt != null -> "สลิป และสรุปตอนเย็น $eveningAt"
            slips -> "สลิป"
            eveningAt != null -> "สรุปตอนเย็น $eveningAt"
            else -> "ปิดทั้งหมด"
        }
    },
    notificationsBlocked = "ปิดอยู่จนกว่าจะอนุญาตการแจ้งเตือน",
    notificationsRefused = "การแจ้งเตือนของ PaiSeN ปิดอยู่ในการตั้งค่าเครื่อง",
    topicMoney = "เงิน",
    moneyLine = { currency, categories -> (currency?.let { "$it · " } ?: "") + "$categories หมวดหมู่" },
    topicGoals = "เป้าหมายและ Play",
    goalsLine = { goal, playing -> goal + playing.say(on = " · เปิด Play อยู่", off = " · ปิด Play อยู่") },
    topicSafety = "ความปลอดภัยและความเป็นส่วนตัว",
    safetyLine = { lastCopy, locked ->
        (lastCopy?.let { "สำรองล่าสุด $it" } ?: "ยังไม่เคยสำรอง") + locked.say(on = " · ล็อกแอปอยู่", off = " · ไม่ได้ล็อกแอป")
    },
    backupRow = "สำรองข้อมูล",
    importLog = "บันทึกการนำเข้า",
    restoreBackup = "กู้คืนจากไฟล์สำรอง",
    helpRow = "ความช่วยเหลือและความคิดเห็น",
    helpValue = "ส่งความคิดเห็น สัญญาอนุญาต",
    footer = "การใช้จ่ายของคุณอยู่ในโทรศัพท์เครื่องนี้ มีเพียงกลุ่มที่ซิงก์กับคนในกลุ่ม",
    goalJarNone = "ตั้งเป้าหมายการออม",
    photoFolders = "โฟลเดอร์รูป",
    backgroundImport = "นำเข้าเบื้องหลัง",
    keepUnreadSlips = "รูปสลิปที่อ่านไม่ได้",
    thenDeleted = { retention -> "$retention แล้วลบออกจาก PaiSeN" },
    activity = "กิจกรรม",
    lastImport = { elapsed -> "นำเข้าล่าสุดเมื่อ ${elapsed}ที่แล้ว" },
    noImportYet = "ยังไม่ได้นำเข้า",
    categoryCounts = { c, s -> "$c หมวดหมู่ · $s หมวดหมู่ย่อย" },
    moodByTimeOfDay = "การ์ดตอนเช้าและตอนเย็น",
    moodValue = "สรุปตอนเช้า ใบเสร็จตอนเย็น",
    shareUsage = "แชร์จำนวนการใช้งาน",
    shareUsageValue = "นับเช่นจำนวนสลิปที่บันทึก ไม่มีจำนวนเงินหรือชื่อ",
    weeklyCheckIn = "สรุปรายสัปดาห์",
    weeklyCheckInValue = "วันจันทร์ เทียบสัปดาห์ที่แล้วกับสัปดาห์ปกติ",
    slipNotices = "แจ้งเตือนสลิป",
    slipNoticesValue = "เมื่อบันทึกสลิป หรือมีสลิปรอตรวจ",
    eveningSummary = "สรุปตอนเย็น",
    eveningSummaryValue = "สรุปวันนี้ทุกเย็น สรุปสัปดาห์ทุกวันอาทิตย์",
    eveningTime = "เวลาสรุป",
    transparency = "แถบแท็บแบบฝ้า",
    transparencyValue = "เห็นสิ่งที่เลื่อนอยู่ข้างใต้",
    appLock = "ล็อกแอป",
    appLockValue = "ลายนิ้วมือ ใบหน้า หรือ PIN ของโทรศัพท์",
    lockedTitle = "PaiSeN ล็อกอยู่",
    lockedText = "ปลดล็อกเพื่อดูการใช้จ่ายของคุณ",
    unlock = "ปลดล็อก",
    unlockReason = "ปลดล็อก PaiSeN",
    timezone = "เขตเวลา",
    timezoneValue = { zone -> "$zone · วันสิ้นสุดตอนเที่ยงคืน" },
    zonePlace = { zone -> placeIn(zone, bangkok = "กรุงเทพฯ", yangon = "ย่างกุ้ง") },
    exportLedger = "ส่งออก",
    exportValue = "ไฟล์สำรอง",
    lastCopy = { day -> "สำรองล่าสุด $day" },
    onlyOnThisPhone = { count -> "${count.grouped()} รายการอยู่ในเครื่องนี้เท่านั้น" },
    sinceLastCopy = { count -> "${count.grouped()} รายการตั้งแต่สำรองครั้งล่าสุด" },
    importLedger = "นำเข้า",
    importValue = "เพิ่มรายการใหม่ เก็บของที่มีไว้",
    assistant = "ผู้ช่วยในเครื่อง",
    licences = "สัญญาอนุญาต",
    licencesValue = "ฟอนต์ และข้อความภาษาพม่า",
    feedback = "ส่งความคิดเห็น",
    feedbackSubject = { version -> "ความคิดเห็นเกี่ยวกับ PaiSeN ($version)" },
    feedbackBody = { version, device -> "เกิดอะไรขึ้น\n\n\n\nPaiSeN $version\n$device" },
    noEmailApp = { address -> "โทรศัพท์เครื่องนี้ไม่มีแอปอีเมล เขียนถึง $address" },
    rateApp = "ให้คะแนน PaiSeN",
    rateAppValue = "บน Google Play",
    shareApp = "แชร์ PaiSeN",
    shareAppValue = "ส่งลิงก์ให้เพื่อน",
    shareAppText = { link -> "PaiSeN อ่านสลิปธนาคารจากรูปภาพ แล้วจดรายจ่ายให้คุณ $link" },
    importOff = "ปิด · สแกนเมื่อคุณเปิดแอป",
    lastRunInRow = { elapsed -> "ทำงานล่าสุด ${elapsed}ที่แล้ว" },
    noRunYet = "ยังไม่เคยทำงาน",
    noFolderWatched = "ไม่ได้ติดตามโฟลเดอร์ใด",
    importOn = "เปิด",
    androidImportExplanation = "แอปจะดูโฟลเดอร์ที่ติดตามประมาณทุก 15 นาที แม้ปิดแอปอยู่ Android เป็นผู้กำหนดเวลาที่แน่นอน " +
        "สลิปจึงอาจแสดงช้าขึ้นเล็กน้อยในโทรศัพท์ที่ประหยัดแบตเตอรี่ การเปิดแอปจะสแกนทันทีเสมอ",
    noAlbumWatched = "ไม่ได้ติดตามอัลบั้มใด",
    onEachAppOpen = "ทุกครั้งที่เปิดแอป",
    iosImportExplanation = "iOS ไม่ให้เวลาที่แน่นอนแก่แอปในการทำงานขณะปิดอยู่ จึงไม่มีตารางเวลาให้เปิดปิดที่นี่ " +
        "แอปจะอ่านอัลบั้มที่ติดตามทุกครั้งที่คุณเปิดแอป และจะรับสลิปที่ K PLUS บันทึกไว้ระหว่างนั้น",
    scanInBackground = "สแกนเบื้องหลัง",
    off = "ปิด",
    noSchedule = "โทรศัพท์เครื่องนี้ไม่มีตารางเวลาให้เปิด จึงไม่มีอะไรให้ปิดที่นี่",
    looking = "กำลังดู…",
    checkNow = "ตรวจหาสลิปตอนนี้",
    turningOffNote = "การปิดตัวเลือกนี้ไม่ได้หยุดการนำเข้า แต่หยุดการดูขณะที่แอปปิดอยู่ " +
        "เมื่อเปิดแอป แอปยังอ่านสลิปที่รออยู่",
    lastRun = { elapsed -> "ทำงานล่าสุด ${elapsed}ที่แล้ว" },
    nothingImportedYet = "ยังไม่ได้นำเข้าอะไร",
    scanCouldNotRun = "สแกนไม่ได้ ตรวจสอบว่า PaiSeN เห็นรูปของคุณ แล้วลองอีกครั้ง",
    scanCouldNotFinish = "สแกนไม่เสร็จ ดูสาเหตุได้ในกิจกรรม",
    noNewSlips = "ไม่มีสลิปใหม่ในโฟลเดอร์ของคุณ",
    scanFound = { found, filed, queued -> "พบ $found · บันทึก $filed · รอคุณ $queued" },
    keepIntro = "สลิปที่แอปอ่านไม่ได้จะเก็บรูปไว้ให้คุณดูและกรอกส่วนที่ขาด " +
        "หลังจากนั้น PaiSeN จะลบสำเนาของตัวเอง รูปในแกลเลอรีของคุณยังอยู่",
    keptNone = "ไม่มีสลิปที่รออยู่ จึงไม่ได้เก็บอะไรไว้",
    keptWaiting = { held -> "มีสลิป $held ใบรอคุณอยู่" },
    cleanSlipDeleted = "สลิปที่บันทึกเรียบร้อยจะลบออกจาก PaiSeN ทันที",
    englishSlipsTitle = "สลิปภาษาอังกฤษอ่านได้ดีที่สุด",
    englishSlipsText = "ตัวอ่านสลิปตั้งไว้สำหรับภาษาอังกฤษ สลิปที่พิมพ์เป็นภาษาไทยจึงอ่านได้ไม่ครบหรืออ่านไม่ได้เลย " +
        "ตั้ง K PLUS เป็นภาษาอังกฤษ แล้วสลิปที่ต้องมาอยู่ตรงนี้จะน้อยลง",
    keepThemFor = "เก็บไว้นาน",
    noForever = "ไม่มีตัวเลือกให้เก็บไว้ตลอดไป รูปสลิปมีเลขบัญชีที่แอปนี้สัญญาว่าจะไม่เก็บ จึงต้องมีวันหมดอายุเสมอ",
    oldestLosesImageToday = "สลิปที่เก่าที่สุดจะลบรูปวันนี้",
    oldestDaysLeft = { days -> "สลิปที่เก่าที่สุดเหลืออีก $days วัน" },
    exportIntro = "รายการและโน้ต หมวดหมู่ หมวดหมู่ย่อย กฎของร้าน และกลุ่มที่อยู่ในโทรศัพท์เครื่องนี้เท่านั้น " +
        "รวมอยู่ในไฟล์สำรองไฟล์เดียวที่คุณเลือกที่เก็บเอง กลุ่มที่แชร์ออนไลน์จะกลับมาเมื่อคุณลงชื่อเข้าใช้ " +
        "ไฟล์เป็น JSON ธรรมดา เปิดได้บนคอมพิวเตอร์ทุกเครื่องโดยไม่ต้องใช้แอปนี้",
    savedAs = { fileName -> "บันทึกเป็น $fileName" },
    exportEmpty = "จะมีไฟล์ให้เก็บทันทีที่ประวัติของคุณมีรายการ",
    saveACopy = "บันทึกสำเนา",
    exportFootnote = "ไม่มีการอัปโหลด ไฟล์จะอยู่ที่ที่คุณเลือกเท่านั้น",
    importIntro = "เลือกไฟล์สำรองที่ส่งออกจากแอปนี้ คุณจะเห็นสิ่งที่อยู่ในไฟล์ก่อน แล้วรายการใหม่จะถูกเพิ่มเข้ากับสิ่งที่คุณมีอยู่",
    nothingDeleted = "ไม่มีอะไรถูกลบ",
    importCardText = "การนำเข้าจะเพิ่มรายการ ไม่แทนที่ รายการที่มีทั้งในไฟล์และในประวัติจะเก็บไว้ครั้งเดียว " +
        "และหมวดหมู่ที่โทรศัพท์เครื่องนี้มีอยู่แล้วจะคงเดิม",
    inThisFile = "ในไฟล์นี้",
    fileHoldsNoTransactions = "ไม่มีรายการ",
    shopRuleCount = { count -> "กฎของร้าน $count ข้อ" },
    shopRules = "กฎของร้าน",
    shopsFiled = { count -> "$count ร้านจัดหมวดเอง" },
    fileSettings = "การตั้งค่า ซึ่งจะแทนที่ของเครื่องนี้",
    chooseAFile = "เลือกไฟล์",
    fileRefused = "นำเข้าไฟล์นี้ไม่ได้",
    ledgerUntouched = "ไม่มีอะไรในประวัติของคุณเปลี่ยน",
    importInstead = "นำเข้าไฟล์สำรอง",
    lastMerged = "เพิ่งนำเข้า",
    chooseAnotherFile = "เลือกไฟล์อื่น",
    savedTo = { place -> "บันทึกไปที่ $place แล้ว" },
    didNotWork = "ไม่สำเร็จ ไม่มีอะไรเปลี่ยนแปลง",
    licenceNotOpened = "เปิดข้อความนี้ไม่ได้ ลองอีกครั้ง",
    counting = "กำลังนับสิ่งที่คุณมี…",
    nothingToExport = "ยังไม่มีอะไรให้ส่งออก",
    holding = { count, oldest -> "$count รายการ ย้อนไปถึง $oldest" },
    timezoneIntro = { place ->
        "วันในแอปนี้เริ่มและจบตอนเที่ยงคืนตามเวลา$place ไม่ได้ตามเวลาของโทรศัพท์ " +
            "การเดินทางจึงไม่ย้ายรายการไปอยู่วันอื่น"
    },
    timezoneFixed = "ตั้งตายตัว การเปลี่ยนจะย้ายประวัติข้ามวัน และยอดรวมที่เปลี่ยนเองโดยไม่บอกคือสิ่งเดียวที่แอปนี้ต้องไม่ทำ",
    dayYouAreIn = "วันที่คุณอยู่ตอนนี้",
    timezoneFootnote = { place -> "รายงานนับตามวันเดียวกัน หนึ่งสัปดาห์ที่นี่จึงเป็นเจ็ดวันตามเวลา$place ไม่ว่าคุณจะข้ามเขตเวลากี่เขต" },
    assistantIntro = "พิมพ์ประโยคเป็นภาษาพม่า ไทย หรืออังกฤษ แล้วหน้าเพิ่มรายการจะกรอกให้เอง คุณยังต้องตรวจและแตะบันทึก",
    assistantPrivacy = "ผู้ช่วยทำงานในโทรศัพท์เครื่องนี้ สิ่งที่คุณพิมพ์ไม่ออกไปไหน " +
        "และโมเดลจะดาวน์โหลดจากสโตร์แอปผ่าน Wi-Fi เมื่อคุณขอเท่านั้น",
    downloadOnWifi = "ดาวน์โหลดผ่าน Wi-Fi",
    removeFromPhone = "ลบออกจากโทรศัพท์เครื่องนี้",
    shortCommands = "คำสั่งสั้น ๆ อย่าง \"กาแฟ 60\" ใช้ได้โดยไม่ต้องมีโมเดล",
    modelNotOffered = "ยังไม่มีในเวอร์ชันนี้",
    modelNotInstalled = { size -> "ยังไม่มีในโทรศัพท์ · $size" },
    modelDownloading = { done, size -> "กำลังดาวน์โหลด · $done จาก $size" },
    modelReady = { size -> "อยู่ในโทรศัพท์ · $size" },
    modelWaitingForWifi = "กำลังรอ Wi-Fi",
    modelNoRoom = "พื้นที่ในโทรศัพท์ไม่พอ",
    modelStoreOnly = "ติดตั้งแอปจาก Google Play เพื่อดาวน์โหลด",
    modelNeedsStore = { size -> "แอปนี้ไม่ได้ติดตั้งจาก Google Play จึงรับโมเดล $size ไม่ได้" },
    getFromPlay = "รับ PaiSen บน Google Play",
    modelNotLoaded = "เริ่มโมเดลไม่ได้ ลบแล้วดาวน์โหลดใหม่",
    licencesIntro = "สิ่งที่มากับแอป และเงื่อนไขที่ใช้",
    coversTypeface = "แบบอักษร",
    coversFigures = "ตัวเลข",
    coversZawgyi = "การอ่านภาษาพม่าที่พิมพ์ด้วย Zawgyi",
    coversModel = "โมเดลของผู้ช่วยในเครื่อง",
)

/** The two homes this app names in Burmese and Thai; any other zone keeps its English city. */
private fun placeIn(zone: String, bangkok: String, yangon: String): String = when (zone) {
    "Asia/Bangkok" -> bangkok
    "Asia/Yangon", "Asia/Rangoon" -> yangon
    else -> zone.substringAfterLast('/').replace('_', ' ')
}

/** The part of a topic's line that is on or off; nothing where the phone or build has no such switch. */
private fun Boolean?.say(on: String, off: String): String = when (this) {
    null -> ""
    true -> on
    false -> off
}
