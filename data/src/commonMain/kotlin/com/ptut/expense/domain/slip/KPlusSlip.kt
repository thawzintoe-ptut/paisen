package com.ptut.expense.domain.slip

import com.ptut.expense.domain.BangkokTime
import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.shared.MAX_AMOUNT_WHOLE_DIGITS
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant

/**
 * K PLUS slip text to a [SlipRead]. Pure: no clock, no storage, no platform.
 *
 * Every K PLUS slip prints the same skeleton, so the parser reads by landmark rather than by line
 * number. The landmarks are the labels the app itself renders, which is what makes them stable:
 *
 * ```
 * Payment Completed          <- header. It names the rail, not the direction: all 19 are money out
 * 14 Aug 26  7:58 PM         <- the one date, in the one format
 * MR. SOMCHAI J              <- sender block: name, bank, masked account
 * KBank
 * xxx-x-xxxxx-x
 * NTT DATA Digital Payment   <- recipient block, variable height
 * STATIC11010296
 * 00
 * Transaction ID:
 * 016200000005CPM00005
 * Amount:
 * 50.00 Baht
 * Fee:
 * 0.00 Baht
 * ```
 */
object KPlusSlip : SlipFormat {

    override fun parse(lines: List<String>): SlipRead {
        val trimmed = lines.map { it.trim() }.filter { it.isNotEmpty() }
        val name = trimmed.counterparty() ?: return SlipRead.Unreadable

        val amount = trimmed.valueAfter(AMOUNT_LABEL)?.let(::parseAmount)
        val occurredAt = trimmed.dateLine()?.let(::parseBangkokInstant)
        val reference = trimmed.referenceAfterLabel()
        val unsure = unsureFields(name, amount)

        val account = trimmed.recipientAccount()

        return if (name.value.isNotEmpty() && amount != null && occurredAt != null && reference != null) {
            SlipRead.Complete(name.value, amount, occurredAt, reference, unsure, sender = trimmed.sender(), recipientAccount = account)
        } else {
            SlipRead.Partial(name.value, amount, occurredAt, reference, unsure, sender = trimmed.sender(), recipientAccount = account)
        }
    }

    /**
     * Whether the text carries a K PLUS label, so an image with no shop read is still a slip (#113).
     * A Thai-only recipient keeps its labels; a chat screenshot has none and is not queued.
     */
    override fun hasSlipLabels(lines: List<String>): Boolean = lines.map { it.trim() }.any { line ->
        line.equals(AMOUNT_LABEL, ignoreCase = true) ||
            line.equals(REFERENCE_LABEL, ignoreCase = true) ||
            line.endsWith(HEADER_SUFFIX, ignoreCase = true)
    }

    override fun recognises(lines: List<String>): Boolean = hasSlipLabels(lines)

    /**
     * #143: a K PLUS slip saved in Thai. The Latin reader drops its Thai labels, but the
     * transaction id prints in Latin either way; Vision on iOS passes the Thai labels on too.
     */
    fun readsAsThaiSlip(lines: List<String>): Boolean {
        val trimmed = lines.map { it.trim() }
        if (printsInEnglish(lines)) return false
        // The reader can put the Thai label's noise on the id's line, so the id need not fill it.
        return trimmed.any { KPLUS_ID_SHAPE.containsMatchIn(it.replace(" ", "")) } ||
            trimmed.count { line -> THAI_LABELS.any { isThaiLabel(line, it) } } >= MIN_THAI_LABELS
    }

    /** [label] alone, or with its value beside it. Other banks print `จำนวนเงิน`, which is a different label. */
    internal fun isThaiLabel(line: String, label: String): Boolean =
        line.startsWith(label) && line.removePrefix(label).trimStart().let { it.isEmpty() || it.first() == ':' || it.first().isDigit() }

    /** An English slip whose labels were lost to glare still prints its amount in Baht. */
    internal fun printsInEnglish(lines: List<String>): Boolean =
        hasSlipLabels(lines) || lines.any { it.trim().endsWith(BAHT_SUFFIX, ignoreCase = true) }

    /**
     * Where this parser had to choose, rather than where an image was poor.
     *
     * That distinction is the whole limit of the feature. The nineteen recorded slips carry an
     * `uncertain` list each, and most of it is capture quality — the same LAWSON merchant is
     * marked on one photo and clean on the next three. Nothing in the text can recover that; it
     * needs per-block confidence from the reader itself, which lands with #17 and #18.
     *
     * So this marks only what the text can prove: two rules, both pointing at a decision made
     * above. Eight of the nineteen come back with nothing marked, which is the intended shape.
     */
    internal fun unsureFields(name: ReadName, amount: Satang?): Set<SlipField> = buildSet {
        // FR-9's own trap. A misread decimal on `.00` is still `.00`; on `28.25` it is a
        // different number, and satang is where this app has promised to be exact.
        if (amount != null && amount.toMinorUnits() % SATANG_PER_BAHT != 0L) add(SlipField.Amount)

        // [joinWrappedName] chose to glue two lines. Its own reason for being careful is that
        // gluing the wrong pair invents a merchant the rule engine will never match again.
        if (name.wrapped) add(SlipField.Counterparty)
    }

    /** The line after [label]: a value sits directly under the label that names it. */
    private fun List<String>.valueAfter(label: String): String? {
        val index = indexOfFirst { it.equals(label, ignoreCase = true) }
        return if (index == -1 || index + 1 > lastIndex) null else this[index + 1]
    }

    /**
     * The transaction id, read under `Transaction ID:` and never hunted for above it.
     *
     * A bill slip prints the biller's own number above this label, sometimes wrapped across two
     * lines, and a parser that hunts for a reference-shaped line there files half a number. Below
     * it, the QR caption (`Scan for`) can sort between label and id, so the first id-shaped line
     * wins, with any space the reader put inside it removed. With none, the next line stands.
     */
    private fun List<String>.referenceAfterLabel(): String? {
        val index = indexOfFirst { it.equals(REFERENCE_LABEL, ignoreCase = true) }
        if (index == -1) return null
        val below = drop(index + 1)
        return below.take(REFERENCE_SEARCH_DEPTH)
            .map { it.replace(" ", "") }
            .firstOrNull { REFERENCE_SHAPE.matches(it) && it.any(Char::isDigit) }
            ?: below.firstOrNull()
    }

    /** The date is the first line that parses as one. The header sits above it and never will. */
    private fun List<String>.dateLine(): String? = take(HEADER_SEARCH_DEPTH)
        .firstOrNull { DATE_SHAPE.matches(it) }

    /**
     * The recipient's name, from the block that starts after the sender's own masked account.
     *
     * Position is the only thing separating the two blocks — a transfer repeats the same
     * name/bank/account shape for both — so the first account-shaped line is the sender's, and
     * anything a parser finds above it belongs to the person holding the phone.
     *
     * Within the block only the first two lines are candidates. K PLUS prints the display name
     * first and at most one alternate-script or company line under it; everything below is codes,
     * bank names and account numbers.
     */
    private fun List<String>.counterparty(): ReadName? {
        val senderAccount = indexOfFirst { MASKED_ID_SHAPE.matches(it) }
        if (senderAccount == -1) return null

        val below = subList(senderAccount + 1, size).takeWhile { !it.equals(REFERENCE_LABEL, ignoreCase = true) }
        val block = below.takeWhile { !AMOUNT_ROW.matches(it) }.let { it.drop(it.bannerLines()) }
        // Rows with no name among them are still a slip, so it waits in To check rather than being dropped.
        return shopIn(block) ?: NO_NAME.takeIf { below.take(NAME_RUN_DEPTH).any { it.isSlipRow() } }
    }

    /** An account, a label, an amount or a date: a row every slip prints, and never a name. */
    private fun String.isSlipRow(): Boolean =
        ACCOUNT_LINE.matches(this) || ROW_LABEL.matches(this) || MONEY_ROW.matches(this) || DATE_ROW.matchesAt(this, 0)

    /** The shop in the recipient's own lines. [KPlusThaiSlip] asks too, so both languages file under one name. */
    internal fun shopIn(lines: List<String>): ReadName? {
        val block = lines.dropWhile { ROW_LABEL.matches(it) }
        // #23: a Thai trade name often sits above the English company name. The English one stays the
        // shop, so a reader that sees Thai files under the same rule as one that does not.
        val names = block.take(NAME_RUN_DEPTH).takeWhile { it.readsAsName() || it.readsAsThaiName() }
        val latin = names.indexOfFirst { it.readsAsName() }
        val thai = names.indexOfFirst { it.readsAsThaiName() }
        val candidate = when {
            latin != -1 -> latin
            thai != -1 -> return ReadName(block[thai], wrapped = false)
            else -> block.take(NAME_CANDIDATE_DEPTH).indexOfFirst { it.readsAsName() }
        }
        if (candidate == -1) return null

        val name = block.joinWrappedName(candidate)
        return if (name.value.isReaderNoise()) block.accountHolder() ?: name else name
    }

    /**
     * J04: the recipient's masked account, the second account-shaped line, above the amount. A shop
     * paid by QR prints a PromptPay id there instead, which the mask keeps as well; only a transfer
     * to one of the reader's own accounts is ever matched against it.
     */
    private fun List<String>.recipientAccount(): String? {
        val senderAccount = indexOfFirst { MASKED_ID_SHAPE.matches(it) }
        if (senderAccount == -1) return null
        return subList(senderAccount + 1, size)
            .takeWhile { !it.equals(AMOUNT_LABEL, ignoreCase = true) }
            .firstOrNull { MASKED_ID_SHAPE.matches(it) }
            ?.let(::accountMask)
    }

    /**
     * #26: the first name in the sender block, between the date and the sender's masked account.
     * The K+ logo reads as one letter and the bank as `KBank`, both after or shorter than the name.
     */
    private fun List<String>.sender(): String? {
        val account = indexOfFirst { MASKED_ID_SHAPE.matches(it) }
        val date = indexOfFirst { DATE_SHAPE.matches(it) }
        if (account == -1 || date == -1 || date >= account) return null
        return subList(date + 1, account).firstOrNull { it.readsAsName() && !it.isReaderNoise() }
    }

    /**
     * #23: a PromptPay shop prints its Thai name, its QR id, then the account holder in English
     * capitals with no spaces (`MRSOMCHAIPRASERT`). A Latin-only reader turns the Thai name into
     * noise, and the holder is the one readable name left.
     */
    private fun List<String>.accountHolder(): ReadName? =
        take(NAME_RUN_DEPTH).firstOrNull { ACCOUNT_HOLDER.matches(it) }?.let { ReadName(it, wrapped = false) }

    /**
     * How many noise lines a banner beside the sender left above the recipient (K PLUS's THAILAND
     * 2026). All of them go when a name follows. When the first readable line is a bank, service
     * or code line instead, the noise right above it is a Thai-only name, and only that one stays.
     */
    private fun List<String>.bannerLines(): Int {
        val readable = indexOfFirst { !it.isReaderNoise() }
        if (readable <= 0) return 0
        val below = getOrNull(readable + 1)
        val isName = this[readable].readsAsName() && (below == null || !MASKED_ID_SHAPE.matches(below))
        return if (isName) readable else readable - 1
    }

    /** [wrapped] records that the name came from two lines, so the caller can say it is unsure. */
    internal data class ReadName(val value: String, val wrapped: Boolean)

    /**
     * A company name that ran out of width continues on the next line — `FORTH SMART SERVICE
     * PUBLIC` then `CO.,LTD.`. Only a bare legal suffix counts as that continuation: the line
     * under a merchant is far more often a second, complete name (`SAHA LAWSON CO.,LTD.` under
     * `LAWSON108_P3793 THE LIVIN`) or the recipient's bank, and joining those glues two
     * different things into one merchant the rule engine will never match again.
     */
    private fun List<String>.joinWrappedName(start: Int): ReadName {
        val name = this[start]
        val continuation = getOrNull(start + 1) ?: return ReadName(name, wrapped = false)
        return if (LEGAL_SUFFIX.matches(continuation)) {
            ReadName("$name $continuation", wrapped = true)
        } else {
            ReadName(name, wrapped = false)
        }
    }

    /** #23: two Thai letters make a name for a reader that reads Thai; ML Kit never returns any. */
    private fun String.readsAsThaiName(): Boolean = count { it in THAI } >= MIN_NAME_LETTERS && !isSlipRow()

    /**
     * Latin letters are the test because C-3 ships no Thai model: a line the reader cannot read
     * is not a name it may guess at. A reference code carries letters too, so a bare run of
     * capitals and digits is excluded — `QN33507WI0187725Y` is not a merchant. So is the text in a
     * recipient's icon: the PromptPay logo reads as `Prompt Pay`, a shop icon as one letter.
     */
    private fun String.readsAsName(): Boolean =
        count { it in 'a'..'z' || it in 'A'..'Z' } >= MIN_NAME_LETTERS &&
            !CODE_SHAPE.matches(this) &&
            !isSlipRow() &&
            !replace(" ", "").startsWith(PROMPTPAY, ignoreCase = true)

    /**
     * FR-9: satang are counted, never divided. `1,387.50` becomes 138750, and the comma is
     * stripped before the split rather than after, so the thousands are not silently dropped.
     * A second point is a misread comma (`1.387.50`), so the amount stays unread for review.
     * So does nothing or less: that is the fee's figure, never a payment.
     */
    private fun parseAmount(line: String): Satang? {
        val digits = line.substringBefore(BAHT_SUFFIX).trim().replace(",", "")
        if (digits.count { it == '.' } > 1) return null
        if (digits.substringBefore('.').length > MAX_AMOUNT_WHOLE_DIGITS) return null
        val baht = digits.substringBefore('.').takeIf { it.all(Char::isDigit) }?.toLongOrNull() ?: return null
        val satang = when (val fraction = digits.substringAfter('.', missingDelimiterValue = "")) {
            "" -> 0L
            else -> fraction.padEnd(2, '0').take(2).toLongOrNull() ?: return null
        }
        return (baht * SATANG_PER_BAHT + satang).takeIf { it > 0 }?.let(Satang::ofMinorUnits)
    }

    /**
     * FR-19: `15 Aug 26  1:06 AM` is a Bangkok wall clock, so it is resolved in Bangkok. Read as
     * UTC it would land on the 14th and bucket into the wrong day.
     */
    private fun parseBangkokInstant(line: String, zone: TimeZone = BangkokTime): Long? {
        val match = DATE_SHAPE.matchEntire(line) ?: return null
        val (day, monthName, year, hour, minute, marker) = match.destructured

        val month = MONTHS.indexOf(monthName.lowercase()) + 1
        if (month == 0) return null

        // The shape lets "31 Feb" and "13:06 PM" through. A date that never was is a misread, not a crash.
        return runCatching {
            LocalDateTime(
                year = YEAR_2000 + year.toInt(),
                month = month,
                day = day.toInt(),
                hour = hourOfDay(hour.toInt(), marker),
                minute = minute.toInt(),
            ).toInstant(zone).toEpochMilliseconds()
        }.getOrNull()
    }

    /** 12 AM is midnight and 12 PM is noon — the two the naive `+12` gets backwards. */
    internal fun hourOfDay(hour: Int, marker: String): Int = when {
        marker.equals("AM", ignoreCase = true) -> if (hour == NOON) 0 else hour
        else -> if (hour == NOON) NOON else hour + NOON
    }

    /** `016231184545BPM04321`: twelve digits, the rail's three letters, five digits. */
    internal val KPLUS_ID_SHAPE = Regex("""(?<![A-Za-z0-9])\d{12}[A-Z]{3}\d{5}(?![A-Za-z0-9])""")

    /** The Thai slip's transaction id, amount and fee labels. Two of them, so one Thai word on a chat is not enough. */
    internal val THAI_LABELS = listOf("เลขที่รายการ", "จำนวน", "ค่าธรรมเนียม")
    private const val MIN_THAI_LABELS = 2

    private const val REFERENCE_LABEL = "Transaction ID:"
    private const val AMOUNT_LABEL = "Amount:"

    /** `Payment Completed` or `Transfer Completed`: the header names the rail, so only the end is shared. */
    private const val HEADER_SUFFIX = "Completed"
    private const val BAHT_SUFFIX = "Baht"
    private const val SATANG_PER_BAHT = 100L
    private const val YEAR_2000 = 2000
    private const val NOON = 12

    /** The date sits directly under the header; searching further would find nothing but codes. */
    private const val HEADER_SEARCH_DEPTH = 4
    private const val NAME_CANDIDATE_DEPTH = 2

    /** #23: Thai trade names, then the English company name: as deep as the run of names goes. */
    private const val NAME_RUN_DEPTH = 3
    internal val THAI = '\u0E00'..'\u0E7F'

    /** `MRSOMCHAIPRASERT`: a title glued to the holder's name, all capitals. */
    private val ACCOUNT_HOLDER = Regex("""(MR|MRS|MS|MISS)[A-Z]{4,}""")

    /** The QR caption, the id, and the caption's second line: as far below the label as the id sits. */
    private const val REFERENCE_SEARCH_DEPTH = 3

    /** A shop icon reads as a single letter; no payee name is that short. */
    private const val MIN_NAME_LETTERS = 2
    private const val PROMPTPAY = "PromptPay"

    internal val MONTHS = listOf(
        "jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec",
    )

    private val DATE_SHAPE =
        Regex("""(\d{1,2})\s+([A-Za-z]{3})\s+(\d{2})\s+(\d{1,2}):(\d{2})\s*([AaPp][Mm])""")

    /**
     * An account, PromptPay phone or national id, masked or not. Loose on purpose: the reader adds
     * or drops a mask character (`XXX-X-X0415-xX`), and only the line's position matters.
     */
    internal val MASKED_ID_SHAPE = Regex("""[\dxX*]+(?:-[\dxX*]+)+""")

    /** A masked number as any bank prints it. Its x's are letters, so without this it reads as a name. */
    internal val ACCOUNT_LINE = Regex("""(?=.*[xX*]{2})[\dxX*OoIl .\-]{6,}""")

    /** The row labels other banks print among the names and figures, with the figure when it shares the line. */
    private const val ROW_VALUE = """\s*:?(?:\s*[\d,.]+\s*(?:THB|Baht|บาท)?)?"""
    private val AMOUNT_ROW = Regex("(?:amount|จำนวนเงิน|จำนวน)$ROW_VALUE", RegexOption.IGNORE_CASE)
    internal val ROW_LABEL =
        Regex("(?:to|from|amount|fee|จาก|ไปยัง|ไปที่|ไป|ถึง|จำนวนเงิน|จำนวน|ค่าธรรมเนียม)$ROW_VALUE", RegexOption.IGNORE_CASE)

    /** `29.00 UNN` and `13 n.a. 2569 - 13:05`: a reader with no Thai leaves letters that would pass for a name. */
    private val MONEY_ROW = Regex("""-?\d[\d,]*[.,]\d{2}\s*[^\d\s]{2,4}""")
    private val DATE_ROW = Regex("""\d{1,2}\s*\D{2,8}?\s*\d{2,4}[\s,\-]+\d{1,2}:\d{2}""")
    private val NO_NAME = ReadName("", wrapped = false)

    /** A transaction id once its spaces are gone; the caller also wants a digit, which words lack. */
    private val REFERENCE_SHAPE = Regex("""[A-Za-z0-9]{8,}""")

    /** A bare run of capitals and digits with no spaces — a reference, never a merchant. */
    private val CODE_SHAPE = Regex("""[A-Z0-9._\-]*\d[A-Z0-9._\-]*""")

    /** Only these join to the line above. Anything else under a name is a different thing. */
    internal val LEGAL_SUFFIX =
        Regex("""(co\.,?\s*ltd\.?|company\s+limited|limited|ltd\.?|pcl\.?|inc\.?)""", RegexOption.IGNORE_CASE)
}
