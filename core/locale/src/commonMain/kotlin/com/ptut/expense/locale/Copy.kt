package com.ptut.expense.locale

/**
 * Every word the app shows, one class per area. Each field defaults to English, so a string not yet
 * translated shows in English rather than as a gap. [BurmeseCopy] takes the wording of the
 * PaiSen Sky Screens MY design wherever it has one; `docs/l10n/` lists the rest for a native reader.
 */
data class Copy(
    val common: CommonCopy = CommonCopy(),
    val shell: ShellCopy = ShellCopy(),
    val calendar: CalendarCopy = CalendarCopy(),
    val language: LanguageCopy = LanguageCopy(),
    val home: HomeCopy = HomeCopy(),
    val add: AddCopy = AddCopy(),
    val talk: TalkCopy = TalkCopy(),
    val receipt: ReceiptCopy = ReceiptCopy(),
    val slips: SlipsCopy = SlipsCopy(),
    val onboarding: OnboardingCopy = OnboardingCopy(),
    val folders: FoldersCopy = FoldersCopy(),
    val reports: ReportsCopy = ReportsCopy(),
    val history: HistoryCopy = HistoryCopy(),
    val record: RecordCopy = RecordCopy(),
    val phrases: PhrasesCopy = PhrasesCopy(),
    val categories: CategoriesCopy = CategoriesCopy(),
    val settings: SettingsCopy = SettingsCopy(),
    val shared: SharedCopy = SharedCopy(),
    /** #82: Thai shows the English until a Thai reader signs it off (D12). */
    val play: PlayCopy = PlayCopy(),
)

val EnglishCopy = Copy()

val BurmeseCopy = Copy(
    common = BurmeseCommon,
    shell = BurmeseShell,
    calendar = BurmeseCalendar,
    language = BurmeseLanguage,
    home = BurmeseHome,
    add = BurmeseAdd,
    talk = BurmeseTalk,
    receipt = BurmeseReceipt,
    slips = BurmeseSlips,
    onboarding = BurmeseOnboarding,
    folders = BurmeseFolders,
    reports = BurmeseReports,
    history = BurmeseHistory,
    record = BurmeseRecord,
    phrases = BurmesePhrases,
    categories = BurmeseCategories,
    settings = BurmeseSettings,
    shared = BurmeseShared,
    play = BurmesePlay,
)

/** An area not listed here shows English until its Thai is written. */
val ThaiCopy = Copy(
    common = ThaiCommon,
    shell = ThaiShell,
    calendar = ThaiCalendar,
    language = ThaiLanguage,
    home = ThaiHome,
    add = ThaiAdd,
    talk = ThaiTalk,
    receipt = ThaiReceipt,
    slips = ThaiSlips,
    onboarding = ThaiOnboarding,
    folders = ThaiFolders,
    reports = ThaiReports,
    history = ThaiHistory,
    record = ThaiRecord,
    phrases = ThaiPhrases,
    categories = ThaiCategories,
    // #113: the jar's words only; other play strings stay English (D12).
    play = PlayCopy(extras = ThaiPlayExtras, reminder = PlayReminderCopy(storyBody = "เรื่องราวของเดือนที่แล้วพร้อมแล้ว เปิดดูไหม", needsNotifications = "การเตือนยังปิดอยู่: การแจ้งเตือนของ PaiSeN ปิดอยู่ในการตั้งค่าเครื่อง")),
    settings = ThaiSettings,
    shared = ThaiShared,
)
