package com.ptut.expense.domain

import com.ptut.expense.domain.slip.SlipField
import kotlinx.datetime.TimeZone

/** Why a slip stopped short of being filed. Each reason asks the reader a different question. */
enum class ReviewReason {
    NewMerchant,
    AmountUnclear,

    /** No shop read, but the text has slip labels (#113). The stored name is read back with `valueOf`. */
    Unreadable,

    /** #33: a slip in kyat (or another currency) with no saved rate yet; Check slip asks for one. */
    RateNeeded,

    /** For exactly what you owe someone it names in a shared group, or a payment to them already there. */
    GroupPayment,

    /** Another bank's slip, or a K PLUS one in Thai: read as far as it goes, and never filed without a look. */
    NewKind,
}

/**
 * A slip the importer read but would not file on its own.
 *
 * [amount] is null when the reader could not make out the number. It stays null rather than
 * carrying a best guess: a pre-filled figure invites a careless confirm, which is the exact
 * failure FR-7 exists to prevent.
 */
data class QueuedSlip(
    val id: String,
    /** Empty when the slip read no shop: [ReviewReason.Unreadable], or a Thai slip (#144). Screens name it themselves. */
    val merchant: String,
    val occurredAtEpochMillis: Long,
    val note: String,
    val amount: Satang?,
    val reason: ReviewReason,
    /** NFR-4 counts the seven days from when the picture was taken, not from the import. */
    val capturedAtEpochMillis: Long,
    /**
     * Fields the parser produced but had to judge. Empty on most slips, and the confirm screen
     * is built for empty — of the nineteen recorded slips, eight carry no doubt at all.
     */
    val lowConfidence: Set<SlipField> = emptySet(),
    /** The watched folder the slip came from, carried onto the row it becomes (#170). */
    val sourceFolder: String? = null,
    /** #26: money in when the slip names you as the recipient. */
    val direction: Direction = Direction.Expense,
    /** #33: [amount] is in this currency's minor units; kyat slips wait here for a rate. */
    val currency: String = "THB",
)

/** "14 Aug 19:41 · ref 0142K9" — enough for the reader to match the row to a paper slip. */
fun QueuedSlip.metaLine(zone: TimeZone = HomeTime): String =
    "${occurredAtEpochMillis.dateIn(zone).dayAndMonth()} ${occurredAtEpochMillis.timeOfDayIn(zone)}" +
        note.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()
