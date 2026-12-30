package com.ptut.expense.domain.slip

import com.ptut.expense.domain.BangkokTime
import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.shared.Currencies
import com.ptut.expense.domain.shared.MAX_AMOUNT_WHOLE_DIGITS
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.toInstant

/**
 * A slip from any other Thai bank, read by what they share: a masked account or a success header,
 * a figure, a date, a reference. Their labels and row order differ, and no real one has been read
 * yet, so this never returns [SlipRead.Complete]: every such slip waits in To check.
 */
object OtherBankSlip : SlipFormat {

    override fun recognises(lines: List<String>): Boolean {
        val tidy = lines.map(::tidy)
        if (tidy.any { FOREIGN_MONEY.containsMatchIn(it) || KPlusSlip.KPLUS_ID_SHAPE.containsMatchIn(it.replace(" ", "")) }) return false
        if (tidy.none { FIGURE.containsMatchIn(it) || WHOLE_BAHT.containsMatchIn(it) }) return false
        // A shop receipt masks a card or member number too, so a mask with no dash needs the header as well.
        val headed = tidy.any { HEADER.containsMatchIn(it) } && tidy.any { it.isMasked() || REFERENCE_ROW.matches(it) }
        // A reader with no Thai loses the header and every label, so two accounts or the wallet's name stand in.
        val unlabelled = tidy.any { DATE.containsMatchIn(it) } && (tidy.count { it.isMasked() } > 1 || tidy.any { WALLET_NAME.matches(it) })
        return headed || unlabelled || tidy.any { it.isMasked() && '-' in it }
    }

    override fun hasSlipLabels(lines: List<String>): Boolean = recognises(lines)

    /** The K PLUS bank's other app. Its header ends as K PLUS's does, so [SlipParser] asks this first. */
    fun isSisterApp(lines: List<String>): Boolean = lines.any { SISTER_APP.matches(it.trim()) } && recognises(lines)

    /**
     * A failed or a later transfer, a code to be paid with, a bill still to pay, or an account page: all
     * print a figure and an account, and no money moved. Only a reader that reads Thai can tell in Thai.
     */
    fun isNoPayment(lines: List<String>): Boolean {
        val tidy = lines.map(::tidy)
        // A note the payer typed prints lower down, and "rent in advance" is a payment.
        val top = tidy.takeWhile { !it.isMasked() }
        val paid = tidy.any { DONE.containsMatchIn(it) || REFERENCE_ROW.matches(it) }
        // `If a payment fails, call us` is small print, and a slip that failed prints no success of its own.
        val failed = tidy.any { FAILED.containsMatchIn(it) } && tidy.none { DONE.containsMatchIn(it) && !FAILED.containsMatchIn(it) }
        return failed || top.any { LATER.containsMatchIn(it) } || (!paid && tidy.any { NOT_YET.containsMatchIn(it) })
    }

    /** One account and a figure are an account page too, which is all a reader with no Thai gets of one. */
    fun showsAPayment(lines: List<String>): Boolean {
        val tidy = lines.map(::tidy)
        return tidy.count { it.isMasked() } > 1 ||
            tidy.any { DONE.containsMatchIn(it) || REFERENCE_ROW.matches(it) || PAYEE_ROW.matches(it) || DATE.containsMatchIn(it) }
    }

    override fun parse(lines: List<String>): SlipRead {
        val tidy = lines.map(::tidy).filter { it.isNotEmpty() }
        val name = tidy.shop() ?: KPlusSlip.ReadName("", wrapped = false)
        val amount = tidy.amount()
        val occurredAt = tidy.firstNotNullOfOrNull(::instant)
            ?: tidy.zipWithNext { date, clock -> "$date $clock" }.firstNotNullOfOrNull(::instant)
        val reference = tidy.reference()

        val nothingRead = name.value.isEmpty() && amount == null && occurredAt == null && reference == null
        return if (nothingRead) {
            SlipRead.Unreadable
        } else {
            SlipRead.Partial(name.value, amount, occurredAt, reference, KPlusSlip.unsureFields(name, amount), sender = tidy.sender())
        }
    }

    /** The name in the `From` row, or right above the first account where the bank prints no such row. */
    private fun List<String>.sender(): String? {
        val account = indexOfFirst { it.isMasked() }
        val payee = indexOfFirst { PAYEE_ROW.matches(it) }
        val row = indexOfFirst { PAYER_ROW.matches(it) }
        val block = when {
            // Apple's reader gives a name taller than its label first.
            row != -1 -> drop(row + 1).takeWhile { !it.isMasked() && !PAYEE_ROW.matches(it) }.ifEmpty { listOfNotNull(getOrNull(row - 1)?.takeIf(::isName)) }

            account == -1 || payee in 0 until account -> return null

            else -> listOfNotNull(take(account).lastOrNull { !it.isBank() })
        }
        return KPlusSlip.shopIn(block.names(this))?.value
    }

    private fun isName(line: String): Boolean =
        !line.isBank() && listOf(REFERENCE_ROW, DATE, FIGURE, DONE).none { it.containsMatchIn(line) }

    /** These lines without their bank lines, and without the noise a Latin reader makes of a Thai slip. */
    private fun List<String>.names(slip: List<String>): List<String> {
        val noise = slip.none { line -> line.any { it in KPlusSlip.THAI } || KPlusSlip.ROW_LABEL.matches(line) }
        return filterNot { it.isBank() || (noise && !KPlusThaiSlip.isPrintedInEnglish(it)) }
    }

    /** The first name under the `To` row, or under the sender's account where the bank prints no such row. */
    private fun List<String>.shop(): KPlusSlip.ReadName? {
        val starts = listOf(indexOfFirst { PAYEE_ROW.matches(it) }, indexOfFirst { it.isMasked() }).filter { it != -1 }
        return starts.firstNotNullOfOrNull { start ->
            val block = drop(start + 1)
                .takeWhile { !it.isMasked() && !FIGURE.containsMatchIn(it) && !REFERENCE_ROW.matches(it) }
            KPlusSlip.shopIn(block.names(this))
        }
    }

    /**
     * The figure beside the amount's own label, else the one figure above zero that no fee or balance row
     * claims. Two of those, or one that may have lost digits, could be a discount, so the amount stays empty.
     */
    private fun List<String>.amount(): Satang? {
        firstNotNullOfOrNull { AMOUNT_BESIDE.matchEntire(it)?.groupValues?.get(1)?.let(::satang) }
            ?.takeIf { it > 0 }?.let { return Satang.ofMinorUnits(it) }
        // `Amount 300` or a bare `300`: maybe the amount, with nothing that says it is money.
        val bare = indices.filter { BARE_NUMBER.matches(this[it]) }
        if (any { SPLIT_FIGURE.containsMatchIn(it) || BARE_AMOUNT.matches(it) } || bare.any { isByAmountLabel(it) }) return null

        val figures = flatMapIndexed { at, line -> line.figures().map { at to (satang(it) ?: return null) } }
        val paid = figures.filter { (at, value) -> value > 0 && !this[at].isFeeOrBalance() }
        val value = paid.map { it.second }.distinct().singleOrNull() ?: return null
        val sure = if (figures.size == 1) {
            loneFigureIsAmount(figures.single().first)
        } else {
            paid.any { (at, _) -> isByAmountLabel(at) || (bare.isEmpty() && !isByFeeOrBalance(at)) }
        }
        return Satang.ofMinorUnits(value).takeIf { sure }
    }

    private fun String.figures(): List<String> =
        FIGURE.findAll(this).map { it.value }.toList() + listOf(WHOLE_BAHT, SIGNED_BAHT).flatMap { shape -> shape.findAll(this).map { "${it.groupValues[1]}.00" } }

    /** One figure on the whole slip can be the fee of an amount that did not read. */
    private fun List<String>.loneFigureIsAmount(at: Int): Boolean =
        none { FEE.containsMatchIn(it) } && (BAHT_SIGN in this[at] || isByAmountLabel(at))

    private fun List<String>.isByAmountLabel(at: Int): Boolean =
        listOf(at - 1, at + 1).any { AMOUNT_ROW.matches(getOrNull(it).orEmpty()) }

    /** The value of a fee or a balance whose label prints on a line of its own. */
    private fun List<String>.isByFeeOrBalance(at: Int): Boolean {
        val above = getOrNull(at - 1).orEmpty()
        val below = getOrNull(at + 1).orEmpty()
        return (above.isFeeOrBalance() && above.figures().isEmpty()) || (BALANCE.containsMatchIn(below) && below.figures().isEmpty())
    }

    private fun String.isFeeOrBalance(): Boolean = FEE.containsMatchIn(this) || BALANCE.containsMatchIn(this)

    private fun satang(figure: String): Long? =
        if (!KPlusThaiSlip.AMOUNT_SHAPE.matches(figure) || figure.substringBefore('.').count(Char::isDigit) > MAX_AMOUNT_WHOLE_DIGITS) {
            null
        } else {
            figure.filter(Char::isDigit).toLongOrNull()
        }

    /** Beside its label, or the line under or above it. A bank that prints a short number first has the long one lower down. */
    private fun List<String>.reference(): String? = indices.firstNotNullOfOrNull { row ->
        REFERENCE_ROW.matchEntire(this[row])?.let { label ->
            // A value taller than its label is read first. With one on both sides, either could be the biller's.
            val above = getOrNull(row - 1).takeUnless { REFERENCE_LABEL.matchesAt(getOrNull(row - 2).orEmpty(), 0) }
            label.groupValues[1].asReference() ?: listOfNotNull(above?.asReference(), getOrNull(row + 1)?.asReference()).singleOrNull()
        }
    }

    private fun String.asReference(): String? = replace(" ", "").takeIf { REFERENCE_SHAPE.matches(it) && it.any(Char::isDigit) }

    private fun instant(line: String): Long? {
        val (day, monthName, year, hour, minute, marker) = DATE.find(line)?.destructured ?: return null
        val month = monthName.filter { it.isLetter() || it in KPlusSlip.THAI }.lowercase()
            .let { maxOf(KPlusSlip.MONTHS.indexOf(it), KPlusThaiSlip.MONTHS.indexOf(it)) + 1 }
        // The shape lets 31 February and 26:01 through. A date that never was is a misread, not a crash.
        return runCatching {
            val hourOfDay = if (marker.isEmpty()) hour.toInt() else KPlusSlip.hourOfDay(hour.toInt(), marker)
            LocalDateTime(commonYear(year.toInt()), month, day.toInt(), hourOfDay, minute.toInt()).toInstant(BangkokTime).toEpochMilliseconds()
        }.getOrNull()
    }

    /** `2569`, `69`, `2026` and `26` are one year. Two digits from 60 up are Buddhist: 2560 is 2017. */
    private fun commonYear(printed: Int): Int = when {
        printed >= FIRST_BUDDHIST_YEAR -> printed - BUDDHIST_YEARS_AHEAD
        printed >= CENTURY -> printed
        printed >= FIRST_BUDDHIST_SHORT -> BUDDHIST_CENTURY + printed - BUDDHIST_YEARS_AHEAD
        else -> YEAR_2000 + printed
    }

    /** The round logo beside a name reads as `•`, and `฿` as `B` where the reader has no Thai. */
    private fun tidy(line: String): String =
        KPlusThaiSlip.tidy(line).replace(LOGO, "").replace(BAHT_AS_B, BAHT_SIGN)

    private fun String.isMasked(): Boolean =
        KPlusSlip.ACCOUNT_LINE.matches(this) || (KPlusSlip.MASKED_ID_SHAPE.matches(this) && any { it in "xX*" }) || WALLET_ID.matches(this)

    private fun String.isBank(): Boolean = KPlusThaiSlip.isBankLine(this) || BANKS.any { it.equals(this, ignoreCase = true) }

    private val BAHT_SIGN = Currencies.of("THB").symbol
    private const val YEAR_2000 = 2000
    private const val CENTURY = 100
    private const val BUDDHIST_CENTURY = 2500
    private const val BUDDHIST_YEARS_AHEAD = 543
    private const val FIRST_BUDDHIST_YEAR = 2400
    private const val FIRST_BUDDHIST_SHORT = 60

    private val LOGO = Regex("""^[•●·]\s*""")
    private val FEE = Regex("""ค่าธรรมเนียม|\bfee\b""", RegexOption.IGNORE_CASE)
    private val BALANCE = Regex("""ยอดเงินคงเหลือ|ยอดคงเหลือ|ยอดเงินที่ใช้ได้|\bbalance\b""", RegexOption.IGNORE_CASE)
    private val BAHT_AS_B = Regex("""\bB(?=\d[\d,]*[.,]\d{2}\b)""")
    private val WALLET_NAME = Regex("truemoney", RegexOption.IGNORE_CASE)
    private val WALLET_ID = Regex("""G-?Wallet [I|l]D\s*:?[\s*xX\d-]+""", RegexOption.IGNORE_CASE)
    private val HEADER = Regex("สำเร็จ|success|completed|truemoney", RegexOption.IGNORE_CASE)
    private val SISTER_APP = Regex("make(?: by KBank)?")
    private val DONE = Regex("สำเร็จ|success|completed", RegexOption.IGNORE_CASE)
    private val FAILED = Regex(
        """ไม่สำเร็จ|ล้มเหลว|unsuccessful|not successful|\b(?:transfer|payment|transaction|top-?up)(?: has| was)? (?:failed|declined|cancell?ed)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val LATER = Regex("""ตั้งเวลา|(?:โอนเงิน|ชำระเงิน|รายการ)ล่วงหน้า|\bscheduled\b""", RegexOption.IGNORE_CASE)
    private val NOT_YET = Regex(
        "ยอดเงินคงเหลือ|ยอดคงเหลือ|ยอดเงินที่ใช้ได้|ครบกำหนด|ยอดที่ต้องชำระ|ค้างชำระ|เพื่อโอน|เพื่อรับเงิน|เพื่อชำระ|เพื่อจ่าย|QR รับเงิน|" +
            "(?:available|current) balance|amount due|due date|minimum payment|scan to (?:pay|transfer)|my qr",
        RegexOption.IGNORE_CASE,
    )
    private val PAYER_ROW = Regex("(?:from|จาก):?", RegexOption.IGNORE_CASE)
    private val PAYEE_ROW = Regex("(?:to|ไปยัง|ไปที่|ไป|ถึง):?", RegexOption.IGNORE_CASE)
    private val BANKS = listOf("ttb", "SCB", "Krungthai", "Krungsri", "Bangkok Bank", "PromptPay", "กรุงไทย", "กรุงศรี", "กสิกรไทย", "ไทยพาณิชย์", "ออมสิน")

    /** Filed as baht, any of these would be a wrong amount. */
    private val FOREIGN_MONEY = Regex("""\b(?:Ks|MMK|Kyats?|USD|EUR|GBP|JPY|SGD|MYR|CNY)\b|[$€£¥]""", RegexOption.IGNORE_CASE)

    private val REFERENCE_LABEL = Regex(
        "(?:ref(?:erence)?\\.? ?(?:no|code|id)|transaction id|slip id|รหัสอ้างอิง|เลขที่รายการ|เลขที่อ้างอิง|หมายเลขอ้างอิง|รหัสทำรายการ|เลขที่สลิป)",
        RegexOption.IGNORE_CASE,
    )

    /** The label, then its value when it shares the line. `เลขที่อ้างอิง 1` is the biller's own number, not this payment's. */
    private val REFERENCE_ROW = Regex(
        REFERENCE_LABEL.pattern +
            """(?!\.?\s*\(?(?:ref\.?\s*)?[12](?!\d))\.?\s*:?\s*(.*)""",
        RegexOption.IGNORE_CASE,
    )
    private val REFERENCE_SHAPE = Regex("[A-Za-z0-9]{8,}")

    private val AMOUNT_ROW = Regex("(?:จำนวนเงิน|จำนวน|amount):?", RegexOption.IGNORE_CASE)
    private val AMOUNT_BESIDE = Regex("""(?:จำนวนเงิน|จำนวน|amount)\s*:?\s*(\d[\d,.]*)\s*(?:บาท|THB|Baht)?""", RegexOption.IGNORE_CASE)

    /** Anything that looks like money, misread or not, so a bad figure empties the amount. */
    private val FIGURE = Regex("""(?<![\dA-Za-z.,])\d[\d,.]*[.,]\d{2}(?![\d.,]*\d)""")
    private val WHOLE_BAHT = Regex("""(?<![\d.,])(\d[\d,]*)\s*(?:บาท|THB|Baht)""", RegexOption.IGNORE_CASE)

    private val SIGNED_BAHT = Regex(BAHT_SIGN + """\s*(\d[\d,]*)(?![\d.,])""")

    /** Six digits and no comma is a bank's own slip number, never an amount. */
    private val BARE_NUMBER = Regex("""[1-9]\d{0,2}(?:,\d{3})+|[1-9]\d{1,4}""")
    private val BARE_AMOUNT = Regex("""(?:จำนวนเงิน|จำนวน|amount)\s*:?\s*[\d,]+""", RegexOption.IGNORE_CASE)

    /** `1, 500.00`, `1 500 บาท` or `฿1 500`: a space the reader put inside a figure. Read as printed it would be 500, or 1. */
    private val SPLIT_FIGURE = Regex(
        """\d[,.]?\s+\d{3}(?:,\d{3})*(?:[.,]\d{2}(?!\d)|\s*(?:บาท|THB|Baht))|$BAHT_SIGN\s*\d{1,3}[,.]?\s+\d{3}(?!\d)""",
        RegexOption.IGNORE_CASE,
    )

    private val DATE = Regex("""(\d{1,2})\s*(\D{2,8}?)\s*(\d{4}|\d{2})[\s,\-]+(\d{1,2}):(\d{2})(?::\d{2})?\s*([AaPp][Mm])?""")
}
