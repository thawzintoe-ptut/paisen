package com.ptut.expense.domain.slip

/** How far to read K PLUS slips saved in Thai and slips from other Thai banks. */
enum class ThaiReading(
    /** Slips from other Thai banks are read as well. */
    val otherBanks: Boolean,
) {

    /** As before #144: neither is read, and another bank's slip gives its shop at most. */
    Off(otherBanks = false),

    /** Both are read, and every one waits in To check. */
    Ask(otherBanks = true),

    /** A K PLUS slip in Thai that read in full may save by itself. Another bank's slip still never does. */
    Save(otherBanks = true),

    /** As [Save] for K PLUS, with no other bank read. */
    KPlusOnly(otherBanks = false),
}
