package com.ptut.expense.domain.slip

import com.ptut.expense.domain.BangkokTime
import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.shared.MAX_AMOUNT_WHOLE_DIGITS
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlin.math.abs

/**
 * #144: a K PLUS slip saved in Thai. The same skeleton as [KPlusSlip], in Thai:
 *
 * ```
 * โอนเงินสำเร็จ             <- header
 * 18 ส.ค. 69 06:38 น.      <- Buddhist year, 24-hour Bangkok clock
 * MR. AUNG K               <- sender block: name, bank, masked account
 * ธ.กสิกรไทย
 * xxx-x-xxxxx-x
 * ร้านกาแฟ บ้านสวน           <- recipient block
 * ธ.กสิกรไทย
 * xxx-x-xxxxx-x
 * เลขที่รายการ:
 * 016230063832AQR20683
 * จำนวน:
 * 45.00 บาท
 * ค่าธรรมเนียม:
 * 0.00 บาท
 * ```
 *
 * Vision on iOS reads all of it. ML Kit on Android turns the Thai to noise and keeps the digits, so
 * each value is looked for under its label first and by its shape second.
 */
object KPlusThaiSlip : SlipFormat {

    override fun recognises(lines: List<String>): Boolean {
        val tidy = lines.map(::tidy)
        return KPlusSlip.readsAsThaiSlip(tidy) || (!KPlusSlip.printsInEnglish(tidy) && tidy.topUpId() != null)
    }

    override fun hasSlipLabels(lines: List<String>): Boolean = recognises(lines)

    override fun parse(lines: List<String>): SlipRead {
        val tidy = lines.map(::tidy).filter { it.isNotEmpty() }
        val name = tidy.shop() ?: KPlusSlip.ReadName("", wrapped = false)
        val reference = tidy.reference()
        val occurredAt = tidy.printedTime()?.toInstant(reference)
        val amount = tidy.amount(reference)
        val unsure = KPlusSlip.unsureFields(name, amount)

        return when {
            // The bank's other app prints the same Thai labels over an id of its own, so that slip is asked about.
            amount != null && occurredAt != null && reference?.startsWith(ID_START) == true ->
                SlipRead.Complete(name.value, amount, occurredAt, reference, unsure)

            name.value.isEmpty() && amount == null && occurredAt == null && reference == null -> SlipRead.Unreadable

            else -> SlipRead.Partial(name.value, amount, occurredAt, reference, unsure)
        }
    }

    /**
     * Where the recipient's name prints in [lines]: after the sender's account, up to the next account,
     * id or label. Null when no account read. An empty range still says where a name would go.
     */
    private fun nameBlock(lines: List<String>): IntRange? {
        val tidy = lines.map(::tidy)
        val sender = tidy.indexOfFirst { it.isAccount() }
        if (sender == -1) return null
        val start = sender + 1
        val end = (start..tidy.lastIndex).firstOrNull { tidy[it].endsNameBlock() } ?: tidy.size
        return start until end
    }

    /**
     * [lines] from a reader with no Thai model, less the noise it made of the shop's name and bank. A
     * company name printed in English stays, with the legal suffix wrapped under it.
     */
    fun withoutNameNoise(lines: List<String>): List<String> {
        val block = if (recognises(lines)) nameBlock(lines) else null
        if (block == null) return lines
        val name = mutableListOf<String>()
        lines.slice(block).forEach { line ->
            if (isPrintedInEnglish(line) || (name.isNotEmpty() && KPlusSlip.LEGAL_SUFFIX.matches(line.trim()))) name += line
        }
        return lines.take(block.first) + name + lines.drop(block.last + 1)
    }

    private fun List<String>.shop(): KPlusSlip.ReadName? =
        nameBlock(this)?.let { block -> KPlusSlip.shopIn(slice(block).filterNot(::isBankLine)) }

    private fun List<String>.reference(): String? =
        valuesUnder(REFERENCE_LABEL).map { it.compact() }.firstOrNull { REFERENCE_SHAPE.matches(it) && it.any(Char::isDigit) }
            ?: firstNotNullOfOrNull { KPlusSlip.KPLUS_ID_SHAPE.find(it.compact())?.value }
            ?: topUpId()

    /** A top-up's id has no letters to know it by, so it counts only when it carries the printed day and time. */
    private fun List<String>.topUpId(): String? {
        val printed = printedTime() ?: return null
        return mapNotNull { TOP_UP_ID_SHAPE.find(it.compact())?.value }.firstOrNull { printed.dateIn(it) != null }
    }

    /**
     * The figure under the amount's label. With the label lost, the first figure below the id, and only
     * when the fee's figure is there too: one figure alone may be the fee.
     */
    private fun List<String>.amount(reference: String?): Satang? {
        val labelled = valuesUnder(AMOUNT_LABEL).firstOrNull()?.let { FIGURE.find(it) }
        if (labelled != null) return parseAmount(labelled.value)

        val id = indexOfFirst { reference != null && reference in it.compact() }
        if (id == -1) return null
        val figures = drop(id + 1).mapNotNull { FIGURE.find(it)?.value }
        return if (figures.size >= AMOUNT_AND_FEE) parseAmount(figures.first()) else null
    }

    /** What the reader put beside [label], then the lines below it. */
    private fun List<String>.valuesUnder(label: String): List<String> {
        val index = indexOfFirst { KPlusSlip.isThaiLabel(it, label) }
        if (index == -1) return emptyList()
        val beside = this[index].substringAfter(':', "").trim()
        return (listOf(beside) + drop(index + 1).take(VALUE_SEARCH_DEPTH)).filter { it.isNotEmpty() }
    }

    /** The date line as it printed. [month] is null when the reader lost the Thai letters. */
    private data class PrintedTime(val year: Int, val month: Int?, val day: Int, val hour: Int, val minute: Int)

    private fun List<String>.printedTime(): PrintedTime? = firstNotNullOfOrNull { line ->
        val day = DAY_SHAPE.find(line)?.value ?: return@firstNotNullOfOrNull null
        val match = YEAR_AND_CLOCK.find(line.compact()) ?: return@firstNotNullOfOrNull null
        val (year, hour, minute) = match.destructured
        PrintedTime(
            year = BUDDHIST_CENTURY + year.toInt() - BUDDHIST_YEARS_AHEAD,
            month = (MONTHS.indexOf(line.substringBefore(':').filter { it in KPlusSlip.THAI }) + 1).takeIf { it > 0 },
            day = day.toInt(),
            hour = hour.replace('O', '0').toInt(),
            minute = minute.replace('O', '0').toInt(),
        )
    }

    /** The shapes let 31 February and 26:38 through. A date that never was is a misread, not a crash. */
    private fun PrintedTime.toInstant(id: String?): Long? = runCatching {
        val date = if (month != null) LocalDate(year, month, day) else id?.let { dateIn(it) }
        date?.let { LocalDateTime(it, LocalTime(hour, minute)).toInstant(BangkokTime).toEpochMilliseconds() }
    }.getOrNull()

    /** The day [id] carries, or null unless its year, day of the month and time all match what printed. */
    private fun PrintedTime.dateIn(id: String): LocalDate? {
        val (yearDigit, dayOfYear, idHour, idMinute) = ID_TIME.matchAt(id, 0)?.destructured ?: return null
        val date = LocalDate(year, 1, 1).plus(dayOfYear.toInt() - 1, DateTimeUnit.DAY)
        val minutesApart = abs((idHour.toInt() - hour) * MINUTES_PER_HOUR + idMinute.toInt() - minute)
        val agrees = yearDigit.toInt() == year % 10 && date.year == year && date.day == day && minutesApart <= MAX_MINUTES_APART
        return date.takeIf { agrees }
    }

    /** `1,387.50` to satang, counted and never divided (FR-9). Zero is the fee's figure, never a payment. */
    private fun parseAmount(figure: String): Satang? {
        if (!AMOUNT_SHAPE.matches(figure)) return null
        val (baht, satang) = figure.replace(",", "").split('.')
        if (baht.length > MAX_AMOUNT_WHOLE_DIGITS) return null
        return (baht.toLong() * SATANG_PER_BAHT + satang.toLong()).takeIf { it > 0 }?.let(Satang::ofMinorUnits)
    }

    /** One space between words, and one spelling for the two vowels a reader may return in halves. */
    internal fun tidy(line: String): String = line.trim()
        .replace(SPACES, " ")
        .replace("\u0E4D\u0E32", "\u0E33")
        .replace("\u0E40\u0E40", "\u0E41")

    private fun String.compact(): String = replace(" ", "")

    private fun String.isAccount(): Boolean = KPlusSlip.MASKED_ID_SHAPE.matches(compact())

    private fun String.endsNameBlock(): Boolean = isAccount() ||
        KPlusSlip.KPLUS_ID_SHAPE.containsMatchIn(compact()) ||
        TOP_UP_ID_SHAPE.containsMatchIn(compact()) ||
        KPlusSlip.THAI_LABELS.any(::startsWith)

    /** Mostly capitals, as K PLUS prints a company. Noise in plain letters mixes its cases: `UNyiwunu`. */
    internal fun isPrintedInEnglish(line: String): Boolean {
        val letters = line.filter(Char::isLetter)
        return ENGLISH_NAME.matches(line.trim()) && !CASE_NOISE.containsMatchIn(line) && letters.count(Char::isUpperCase) >= letters.length * MIN_CAPITALS
    }

    /** The bank prints under the name. Left in, it would become the shop whenever the name did not read. */
    internal fun isBankLine(line: String): Boolean =
        BANK_PREFIXES.any(line::startsWith) || BANK_LINES.any { it.equals(line.compact(), ignoreCase = true) }

    private const val REFERENCE_LABEL = "เลขที่รายการ"
    private const val AMOUNT_LABEL = "จำนวน"
    private const val ID_START = "01"
    private const val VALUE_SEARCH_DEPTH = 3
    private const val AMOUNT_AND_FEE = 2
    private const val SATANG_PER_BAHT = 100L

    /** Not all: the reader returns `Co.` for `CO.` now and then. */
    private const val MIN_CAPITALS = 0.8
    private const val MINUTES_PER_HOUR = 60

    /** The id is stamped when the payment starts, the slip's clock when it ends. */
    private const val MAX_MINUTES_APART = 5

    /** The slip prints `69` for 2569, which is 2026. */
    private const val BUDDHIST_CENTURY = 2500
    private const val BUDDHIST_YEARS_AHEAD = 543

    private val SPACES = Regex("""\s+""")

    /** Plain letters only, with one word long enough not to be a scrap of noise. */
    private val ENGLISH_NAME = Regex("""[A-Za-z0-9 .,&'()_/\-]*[A-Z]{4}[A-Za-z0-9 .,&'()_/\-]*""")

    /** `51N0N5nFANN`: one small letter inside a run of capitals and digits is a Thai word misread. */
    private val CASE_NOISE = Regex("""[A-Z\d]{2}[a-z][A-Z]{2}""")

    private val BANK_PREFIXES = listOf("ธ.", "ธนาคาร")
    private val BANK_LINES = listOf("พร้อมเพย์", "KBank")

    /** `ม.ค.` to `ธ.ค.` without their dots, which a reader drops or moves. */
    internal val MONTHS = listOf("มค", "กพ", "มีค", "เมย", "พค", "มิย", "กค", "สค", "กย", "ตค", "พย", "ธค")

    private val DAY_SHAPE = Regex("""^\d{1,2}(?!\d)""")

    /** `6906:38` once the spaces are gone. A reader can split the clock (`1 8:28`) or read a zero as `O`. */
    private val YEAR_AND_CLOCK = Regex("""(\d{2})([\dO]{2}):([\dO]{2})""")

    /** `01`, the year's last digit, the day of the year, the hour and the minute. */
    private val ID_TIME = Regex("""01(\d)(\d{3})(\d{2})(\d{2})""")
    private val TOP_UP_ID_SHAPE = Regex("""(?<![A-Za-z0-9])01\d{18}(?![A-Za-z0-9])""")
    private val REFERENCE_SHAPE = Regex("""[A-Za-z0-9]{8,}""")

    /** Anything that looks like money, misread or not, so a bad figure stops the search for one. */
    private val FIGURE = Regex("""(?<![\dA-Za-z.,])\d[\d,.]*[.,]\d{2}(?!\d)""")
    internal val AMOUNT_SHAPE = Regex("""(?:\d{1,3}(?:,\d{3})+|\d+)\.\d{2}""")
}
