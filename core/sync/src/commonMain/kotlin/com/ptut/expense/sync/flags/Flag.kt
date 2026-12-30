package com.ptut.expense.sync.flags

/** The switches Firebase Remote Config can turn on or off in a release build, each with its key and default. */
enum class Flag(val key: String, val default: Boolean) {
    Currencies("currencies_on", default = true),
    Assistant("assistant_on", default = true),
    NoteTone("note_tone_on", default = true),
    Planned("planned_on", default = true),
    SlipGroupDebt("slip_group_debt_on", default = true),
    ThaiLanguage("thai_language_on", default = true),

    /** #82: every play part at once. Each part is also held to debug until checked on a phone (D17). */
    Play("play_on", default = true),

    /** Just-in-time play tips, off for everyone without a release. */
    Tips("tips_on", default = true),

    /** #116: the Should column (voice add, import control, more splitting, year view, thanks). */
    V2("v2_on", default = true),

    /** #116: the Nice column, which is every play screen but the goal jar. */
    Later("later_on", default = true),

    /** Stamps, guesses and challenges (with the run that earns stamps) on from the beta, ahead of [Later]. */
    PlayBeta("play_beta_on", default = true),

    /** #144: K PLUS slips saved in Thai may file themselves. Off in release until three real ones have read right. */
    ThaiSlips("thai_slips_on", default = false),

    /** Slips from other Thai banks, and K PLUS ones in Thai, are read and always asked about. [ThaiSlips] lets the second kind save. */
    OtherBanks("other_banks_on", default = true),

    /** The Pay me card with its PromptPay QR. */
    PayMe("pay_me_on", default = true),

    /** "You owe Aye" on Today, for a group debt that has stood for days. */
    OweOnToday("owe_on_today_on", default = true),

    /** "Aye owes you" on Today, which opens the Pay me card, so it needs [PayMe] too. */
    OwedOnToday("owed_on_today_on", default = true),

    /** A friend's slip offers to record what they paid me back. [SlipGroupDebt] is for a slip I paid. */
    SlipPaidBack("slip_paid_back_on", default = true),

    /** A slip for less than a group debt offers to pay part of it, in the directions the two switches above allow. */
    SlipPartPayment("slip_part_payment_on", default = true),

    /** "No slips found yet" on Today, for someone who allowed photos and got none. */
    NoSlipsHelp("no_slips_help_on", default = true),

    /** A clear expense said to Gemini is saved at once. Off, it only fills the Add sheet. */
    GeminiSave("gemini_save_on", default = false),

    /** A clear expense said to the quick settings tile is saved at once. Off, it only fills the Add sheet. */
    VoiceSave("voice_save_on", default = false),
}

/**
 * The values this launch runs with, read once from the cache. A fetch writes the cache for the
 * next launch, so a switch never changes under an open screen.
 */
class FeatureFlags(private val entries: Map<String, String>) {

    /** A debug build sees everything; a release build takes the cached value, else the default. */
    fun isOn(flag: Flag, debug: Boolean): Boolean = debug || entries[flag.key]?.toBooleanStrictOrNull() ?: flag.default

    companion object {
        val Defaults = FeatureFlags(emptyMap())
    }
}
