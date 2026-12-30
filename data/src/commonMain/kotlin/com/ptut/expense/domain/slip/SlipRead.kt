package com.ptut.expense.domain.slip

import com.ptut.expense.domain.Direction
import com.ptut.expense.domain.Satang

/**
 * What the parser could make of one slip. Three outcomes, because the importer does three
 * different things with them: file it, queue it for a human, or refuse it.
 *
 * There is no fourth "probably" state on purpose. FR-7: a field the reader could not make out
 * stays absent rather than carrying a best guess, because a pre-filled figure invites a careless
 * confirm.
 */
sealed interface SlipRead {

    /**
     * The two outcomes that read something. Complete narrows each field to non-null rather than
     * restating it, so a caller that only needs "whatever was read" has one type to take.
     */
    sealed interface Readable : SlipRead {
        /** Empty when the shop did not read (#144); screens name it themselves. */
        val counterparty: String
        val amount: Satang?
        val occurredAtEpochMillis: Long?
        val reference: String?

        /**
         * Fields the parser produced but had to make a judgement to produce. Empty is the common
         * case and the one to design for: of the nineteen recorded slips, eight carry nothing the
         * reader was unsure of at all.
         *
         * Distinct from a null field, which is the reader having failed outright. A marked field
         * holds a value worth showing — it is just worth checking against the picture first.
         */
        val lowConfidence: Set<SlipField>

        /**
         * #26: the name in the sender block, or null when none read. A slip from your own phone names
         * you here; a slip someone sent you names them, and that is how money in is told apart.
         */
        val sender: String?

        /** #33: the currency [amount] is in; its minor units, so kyat (0 digits) reads 29,500 as 29500. */
        val currency: String

        /** #33: a wallet receipt that says the direction itself (a minus sign, a "To" block); null leaves it to #26. */
        val knownDirection: Direction?

        /** J04: the recipient's account as [accountMask] names it, or null when the slip printed none. */
        val recipientAccount: String?
    }

    /**
     * Every field the ledger needs. [reference] is not optional here — it is half of the F3
     * content key, and a row filed without one cannot be recognised as a duplicate later.
     */
    data class Complete(
        override val counterparty: String,
        override val amount: Satang,
        override val occurredAtEpochMillis: Long,
        override val reference: String,
        override val lowConfidence: Set<SlipField> = emptySet(),
        override val sender: String? = null,
        override val currency: String = "THB",
        override val knownDirection: Direction? = null,
        override val recipientAccount: String? = null,
    ) : Readable

    /**
     * A slip worth showing someone. Enough read to ask the reader a question they can answer, and a
     * field did not read, or the slip is another bank's, which [OtherBankSlip] always asks about.
     */
    data class Partial(
        override val counterparty: String,
        override val amount: Satang?,
        override val occurredAtEpochMillis: Long?,
        override val reference: String?,
        override val lowConfidence: Set<SlipField> = emptySet(),
        override val sender: String? = null,
        override val currency: String = "THB",
        override val knownDirection: Direction? = null,
        override val recipientAccount: String? = null,
        /** A layout no real slip has proved yet. It waits in To check whatever read, and no rule files it. */
        val newKind: Boolean = false,
    ) : Readable

    /**
     * Not enough to ask a question about: an English slip whose recipient did not read as a name, or
     * a Thai one that gave its labels and nothing else (#144). A transliteration would be a guess,
     * and the rule engine would then learn a merchant that does not exist.
     */
    data object Unreadable : SlipRead
}

/** Whatever read, as a slip to ask about. With no date the photo's time stands in for it, so that is marked too. */
internal fun SlipRead.asNewKind(): SlipRead = when (this) {
    is SlipRead.Readable -> SlipRead.Partial(
        counterparty = counterparty,
        amount = amount,
        occurredAtEpochMillis = occurredAtEpochMillis,
        reference = reference,
        lowConfidence = if (occurredAtEpochMillis == null) lowConfidence + SlipField.Date else lowConfidence,
        sender = sender,
        currency = currency,
        knownDirection = knownDirection,
        recipientAccount = recipientAccount,
        newKind = true,
    )

    SlipRead.Unreadable -> this
}

/**
 * A field on a slip, named so a low-confidence mark can point at one the confirm screen lets someone
 * check against the picture. [Date] is only ever marked on a [SlipRead.Partial.newKind] slip, the one
 * kind whose date can be changed there.
 */
enum class SlipField { Amount, Counterparty, Reference, Date }
