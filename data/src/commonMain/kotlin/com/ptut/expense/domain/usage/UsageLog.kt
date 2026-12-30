package com.ptut.expense.domain.usage

/**
 * #115: the launch numbers, as events with a name and small whole-number flags. There is no field
 * for text or money, so no event can carry an amount, a shop, a reference or a person's name.
 */
enum class UsageEvent(val wire: String) {
    SlipFiled("slip_filed"),
    SlipChecked("slip_checked"),
    ExpenseAdded("expense_added"),
    JarMoneyIn("jar_money_in"),
    GroupCreated("group_created"),

    /** Someone joined through an invite; opening a group they were already in is not counted. */
    GroupJoined("group_joined"),

    /** With [UsageKey.Source]: typed in, or from a slip that closed a debt. */
    PaymentRecorded("payment_recorded"),

    /** The share sheet opened to ask for money, with [UsageKey.Kind]. Whether it was sent is not known. */
    PaymentAsked("payment_asked"),

    /** Sent at most once a day, however often Today opens. */
    TodayOpened("today_opened"),

    /** #149: the review dialog was asked for. A count only; whether it showed is the store's. */
    ReviewAsked("review_asked"),

    /** #128: Reports opened from Today's category line, so the hero card's door can be counted. */
    ReportsOpened("reports_opened"),
    AppStarted("app_started"),

    /** First run ended, by Start or by a restore. Sent once per install. */
    OnboardingFinished("onboarding_finished"),

    /** One per crash report written since the last launch; the report itself stays on the phone. */
    AppCrashed("app_crashed"),

    /** First run: a step came on screen, with [UsageKey.Step]. */
    OnboardingStep("onboarding_step"),

    /** First run: the photo question was answered, with [UsageKey.Answer]. */
    PhotoAccess("photo_access"),

    /** A screen came on top, with [UsageKey.Screen]. */
    ScreenViewed("screen_viewed"),

    /** An import met slips: [UsageKey.Filed], [UsageKey.Queued], [UsageKey.Unreadable], [UsageKey.Thai] as ranges. */
    ImportFound("import_found"),

    /** An import stopped, with [UsageKey.Reason]; once a day per reason. */
    ImportFailed("import_failed"),

    /** To check opened, with [UsageKey.Waiting] as a range. */
    ToCheckOpened("to_check_opened"),

    /** A shop's rule was forgotten, so its slips are asked about again. */
    ShopForgotten("shop_forgotten"),

    /** #146: a row the built-in shop list filed was moved to another category. */
    ListedShopRefiled("listed_shop_refiled"),

    /** A notification was posted, with [UsageKey.Kind]. */
    NoticeShown("notice_shown"),

    /** A notification or one of its buttons was tapped, with [UsageKey.Kind]. */
    NoticeOpened("notice_opened"),

    /** A card on Today that can be put away, with [UsageKey.Card] and [UsageKey.Action]. */
    CardAction("card_action"),

    /** A Settings switch was turned, with [UsageKey.Setting] and [UsageFlag.On]. */
    SettingChanged("setting_changed"),

    /** Something said to the talking panel went wrong, with [UsageKey.Reason]. Never what was said. */
    VoiceMissed("voice_missed"),
}

/** The few yes/no facts an event may carry, each 0 or 1. */
enum class UsageFlag(val wire: String) {
    /** slip_filed: through Check slip rather than by itself. */
    Checked("checked"),

    /** slip_checked: the amount or the shop was changed before Confirm. */
    Edited("edited"),

    /** slip_checked: another bank's slip, or a K PLUS one in Thai. Never which bank. */
    NewKind("new_kind"),

    /** jar_money_in: from a transfer slip rather than "I moved it". */
    FromSlip("from_slip"),

    /** reports_opened: from Today's category line rather than the Reports tab. */
    FromToday("from_today"),

    /** onboarding_finished: by restoring a backup, so this is not a new reader. */
    Restored("restored"),

    /** onboarding_finished: photo access was allowed, so slips can file themselves. */
    SlipsAllowed("slips_allowed"),

    /** setting_changed: the switch is now on. */
    On("on"),
}

/** The names a fixed-list property may go out under. */
enum class UsageKey(val wire: String) {
    Step("step"),
    Answer("answer"),
    Screen("screen"),
    Reason("reason"),
    Kind("kind"),
    Card("card"),
    Action("action"),
    Setting("setting"),
    Filed("filed"),
    Queued("queued"),
    Unreadable("unreadable"),
    Thai("thai"),
    Waiting("waiting"),
    Source("source"),
}

/**
 * A property's value. Every one is a word from a list below or a count already turned into a range,
 * so no value can carry an amount, a shop, a reference or a name.
 */
sealed interface UsageValue {
    val wire: String
}

/** A count, sent as its range only: "0", "1", "2-5", "6-20" or "21+". */
class UsageCount(count: Int) : UsageValue {
    override val wire: String = when {
        count <= 0 -> "0"
        count == 1 -> "1"
        count <= 5 -> "2-5"
        count <= 20 -> "6-20"
        else -> "21+"
    }

    override fun equals(other: Any?) = other is UsageCount && other.wire == wire

    override fun hashCode() = wire.hashCode()

    override fun toString() = "UsageCount($wire)"
}

enum class UsageStep(override val wire: String) : UsageValue {
    Promise("promise"),
    Slips("slips"),
    Goal("goal"),

    /** The App lock offer, right after first run. */
    Lock("lock"),
}

enum class UsageAnswer(override val wire: String) : UsageValue { Granted("granted"), Denied("denied"), Skipped("skipped") }

enum class UsageScreen(override val wire: String) : UsageValue {
    Today("today"),
    Reports("reports"),
    Shared("shared"),
    Settings("settings"),
    Advanced("advanced"),
    History("history"),
    ToCheck("to_check"),
    CheckSlip("check_slip"),
    Edit("edit"),
    Add("add"),
    Rules("rules"),
    Categories("categories"),
    Play("play"),
    Group("group"),
    Detail("detail"),
    ImportLog("import_log"),
    Backup("backup"),
    GoalJar("goal_jar"),
    Other("other"),
}

enum class UsageReason(override val wire: String) : UsageValue {
    PhotoDenied("photo_denied"),
    NoAnswer("no_answer"),
    Other("other"),

    /** voice_missed: words that came to nothing, or that a person had to put right, take back or leave. */
    NotHeard("not_heard"),
    NotUnderstood("not_understood"),
    Corrected("corrected"),
    Undone("undone"),
    LeftUnsaved("left_unsaved"),
    NoMicrophone("no_microphone"),
    SpeechFailed("speech_failed"),
}

enum class UsageNotice(override val wire: String) : UsageValue {
    Filed("filed"),
    ToCheck("to_check"),
    Fix("fix"),
    Evening("evening"),
    Week("week"),
    Gemini("gemini"),
}

/** expense_added: how the row came in, and for Gemini and the tile whether it still took SAVE. One typed by hand names no source. */
enum class UsageSource(override val wire: String) : UsageValue {
    Gemini("gemini"),
    GeminiSheet("gemini_sheet"),
    Tile("tile"),
    TileSheet("tile_sheet"),
}

/** payment_recorded: typed into Record a payment, or a slip that closed a debt. */
enum class UsagePayment(override val wire: String) : UsageValue { Form("form"), Slip("slip") }

/** payment_asked: the Pay me card with its QR, or words only. */
enum class UsageAsk(override val wire: String) : UsageValue { Card("card"), Text("text") }

enum class UsageCard(override val wire: String) : UsageValue { FirstFind("first_find"), ThaiSlips("thai_slips"), NoSlips("no_slips"), GroupDebt("group_debt"), OwedToMe("owed_to_me") }

enum class UsageCardAction(override val wire: String) : UsageValue { Shown("shown"), Check("check"), Folder("folder"), Picture("picture"), Dismiss("dismiss") }

enum class UsageSetting(override val wire: String) : UsageValue {
    SlipNotices("slip_notices"),
    EveningSummary("evening_summary"),
    WeeklyCheckIn("weekly_check_in"),
    AppLock("app_lock"),
}

/**
 * What every count says about where it came from: the build, the platform and the language. Never the
 * person, the phone's name or the place.
 */
class UsageContext(val appVersion: String = "", val platform: String = "", val language: () -> String = { "" })

interface UsageLog {
    /** Never throws and never waits: a count that cannot be sent is dropped. */
    fun log(event: UsageEvent, flags: Map<UsageFlag, Boolean> = emptyMap())

    /** [log] with fixed-list [values]; a log with nowhere to send keeps only the flags. */
    fun log(event: UsageEvent, values: Map<UsageKey, UsageValue>, flags: Map<UsageFlag, Boolean> = emptyMap()) = log(event, flags)

    /** Whether this build sends anything at all, so Settings can leave out a switch that does nothing. */
    val sends: Boolean get() = false

    companion object {
        /** A build or a test graph with nowhere to send. */
        val None: UsageLog = object : UsageLog {
            override fun log(event: UsageEvent, flags: Map<UsageFlag, Boolean>) = Unit
        }
    }
}
