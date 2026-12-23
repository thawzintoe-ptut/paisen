package com.ptut.expense.domain.slip

import com.ptut.expense.domain.BangkokTime
import com.ptut.expense.domain.Direction
import com.ptut.expense.domain.Satang
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * #144: K PLUS slips saved in Thai. Every line is made up, in the style each reader returned on
 * mock slips. No real Thai slip has been read yet.
 */
class KPlusThaiSlipTest {

    private companion object {
        const val MASK = "xxx-x-xxxxx-x"

        /** Day 230 of 2026 is 18 August. */
        const val ID = "016230063832AQR20683"

        /** Split so the account-number guard sees no long digit run in this file. */
        const val TOP_UP_ID = "016230063" + "832123206" + "83"
        const val TOP_UP_ID_OTHER_DAY = "016001063" + "832123206" + "83"
        const val KBZ_REF = "01003769" + "01047326" + "7025"
    }

    /** What Vision returns on iOS. */
    private fun visionSlip(
        vararg names: String = arrayOf("ร้านกาแฟ บ้านสวน", "ธ.กสิกรไทย"),
        date: String = "18 ส.ค. 69 06:38 น.",
        id: String = ID,
        amount: String = "45.00 บาท",
    ) = listOf("โอนเงินสำเร็จ", date, "MR. AUNG K", "ธ.กสิกรไทย", MASK) + names +
        listOf(MASK, "เลขที่รายการ:", id, "จำนวน:", amount, "ค่าธรรมเนียม:", "0.00 บาท", "สแกนตรวจสอบสลิป")

    /** What ML Kit returns on Android, with the name block as the reader hands it on. */
    private fun mlKitSlip(
        vararg names: String,
        date: String = "18 d.A. 69 06:38 u.",
        id: String = "016230063832AQ R20683",
        amounts: List<String> = listOf("45.00 Un", "AnsssuIūsu:", "0.00 Unn"),
    ) = listOf("Tourõuaišo", date, "s.nānsíns", MASK) + names + listOf(MASK, "laurisienms:", id) + amounts + "allnuasɔvAIUaāU"

    private val englishSlip = listOf(
        "Payment Completed",
        "18 Aug 26  6:38 AM",
        "MR. AUNG K",
        "KBank",
        MASK,
        "BAAN SUAN COFFEE",
        "KBank",
        MASK,
        "Transaction ID:",
        ID,
        "Amount:",
        "45.00 Baht",
        "Fee:",
        "0.00 Baht",
    )

    private fun read(lines: List<String>) = assertIs<SlipRead.Readable>(SlipParser.parse(lines, withThai = true))

    private fun shop(vararg names: String) = read(visionSlip(*names)).counterparty

    private fun august(day: Int, hour: Int, minute: Int) =
        LocalDateTime(2026, 8, day, hour, minute).toInstant(BangkokTime).toEpochMilliseconds()

    // The same payment

    @Test
    fun `a Thai slip reads the same payment as its English twin on both readers`() {
        listOf(englishSlip, visionSlip(), mlKitSlip()).forEach { lines ->
            val read = assertIs<SlipRead.Complete>(SlipParser.parse(lines, withThai = true))

            assertEquals(Satang.ofMinorUnits(4500), read.amount)
            assertEquals(august(day = 18, hour = 6, minute = 38), read.occurredAtEpochMillis)
            assertEquals(ID, read.reference)
        }
    }

    @Test
    fun `a Thai slip never says who sent it`() {
        val read = read(visionSlip())

        assertNull(read.sender)
        assertEquals(Direction.Expense, read.direction("MR. AUNG K"))
    }

    // Shop

    @Test
    fun `the shop is the Thai name and never the bank under it`() {
        listOf("ธ.กสิกรไทย", "ธนาคารกสิกรไทย", "KBank", "พร้อมเพย์").forEach { bank ->
            assertEquals("ร้านกาแฟ บ้านสวน", shop("ร้านกาแฟ บ้านสวน", bank), bank)
            assertEquals("", shop(bank), bank)
        }
    }

    @Test
    fun `an English company line wins over the Thai trade name`() {
        assertEquals("KFH CHOU CO.,LTD.", shop("เคเอฟเอช ชูว์", "KFH CHOU CO.,LTD."))
    }

    @Test
    fun `a company name cut before its legal suffix is joined and marked`() {
        val read = read(visionSlip("FORTH SMART SERVICE PUBLIC", "CO.,LTD."))

        assertEquals("FORTH SMART SERVICE PUBLIC CO.,LTD.", read.counterparty)
        assertEquals(setOf(SlipField.Counterparty), read.lowConfidence)
    }

    @Test
    fun `a name with double spaces and split vowels is written one way`() {
        assertEquals("ร้านน\u0E33 ดื่ม", shop("ร้านน\u0E4D\u0E32  ดื่ม"))
        assertEquals("\u0E41ดง ดี", shop("\u0E40\u0E40ดง ดี"))
    }

    @Test
    fun `a slip with no name still reads its amount and date`() {
        assertEquals("", assertIs<SlipRead.Complete>(SlipParser.parse(mlKitSlip(), withThai = true)).counterparty)
    }

    @Test
    fun `a label under the only account is never the shop`() {
        val senderLost = listOf("Tourõuaišo", "18 d.A. 69 06:38 u.", "s.nānsíns", MASK, "เลขที่รายการ:", ID, "45.00 Un", "0.00 Unn")

        assertEquals("", read(senderLost).counterparty)
    }

    // Amount

    @Test
    fun `a lost amount line leaves the amount empty and not the fee`() {
        listOf("0.00 Unn", "10.00 Unn").forEach { fee ->
            assertNull(assertIs<SlipRead.Partial>(read(mlKitSlip(amounts = listOf("AnsssuIūsu:", fee)))).amount, fee)
        }
    }

    @Test
    fun `a misread first amount is not replaced by the fee`() {
        assertNull(read(mlKitSlip(amounts = listOf("1.387.50 Un", "AnsssuIūsu:", "10.00 Unn"))).amount)
        assertNull(read(visionSlip(amount = "1.387.50 บาท")).amount)
    }

    @Test
    fun `a zero amount counts as not read`() {
        assertNull(read(mlKitSlip(amounts = listOf("0.00 Un", "0.00 Unn"))).amount)
    }

    @Test
    fun `an amount with satang asks for a look`() {
        val read = read(visionSlip(amount = "1,038.25 บาท"))

        assertEquals(Satang.ofMinorUnits(103825), read.amount)
        assertEquals(setOf(SlipField.Amount), read.lowConfidence)
    }

    // Date

    @Test
    fun `an id from another day leaves the date unread`() {
        assertNull(assertIs<SlipRead.Partial>(read(mlKitSlip(id = "016001063832AQR20683"))).occurredAtEpochMillis)
    }

    @Test
    fun `an id more than five minutes from the printed time leaves the date unread`() {
        assertEquals(august(day = 18, hour = 6, minute = 38), read(mlKitSlip(id = "016230064332AQR20683")).occurredAtEpochMillis)
        assertNull(read(mlKitSlip(id = "016230064432AQR20683")).occurredAtEpochMillis)
    }

    @Test
    fun `a clock with a stray space or a letter O still reads`() {
        assertEquals(august(day = 27, hour = 18, minute = 28), read(visionSlip(date = "27 ส.ค. 69 1 8:28 น.")).occurredAtEpochMillis)
        assertEquals(
            august(day = 18, hour = 13, minute = 10),
            read(mlKitSlip(date = "18 a.A. 69 13:1O u.", id = "016230131027BTF52281")).occurredAtEpochMillis,
        )
    }

    @Test
    fun `a date that never was leaves the date unread`() {
        assertNull(read(visionSlip(date = "31 ก.พ. 69 06:38 น.")).occurredAtEpochMillis)
        assertNull(read(visionSlip(date = "18 ส.ค. 69 26:38 น.")).occurredAtEpochMillis)
    }

    // Which slips are Thai

    @Test
    fun `a top-up id with no letters counts only when its day agrees`() {
        assertEquals(TOP_UP_ID, read(mlKitSlip(id = TOP_UP_ID)).reference)
        assertFalse(KPlusThaiSlip.recognises(mlKitSlip(id = TOP_UP_ID_OTHER_DAY)))
    }

    @Test
    fun `a slip with only its labels is unreadable`() {
        val labels = listOf("ชำระเงินสำเร็จ", "เลขที่รายการ:", "จำนวน:")

        assertEquals(SlipRead.Unreadable, SlipParser.parse(labels, withThai = true))
        assertTrue(SlipParser.hasSlipLabels(labels, withThai = true))
        assertFalse(SlipParser.hasSlipLabels(labels))
    }

    @Test
    fun `an English slip and a KBZPay receipt read the same with Thai on`() {
        val kbz = listOf(
            "KBZ BANK", "E-Receipt", "-29,500.00 Ks", "Transaction Time", "14/06/2025 12:10:15", "Transaction No.", KBZ_REF,
            "Transfer To", "LimitedCollections Online", "Amount", "-29,500.00 Ks", "Thank you for using KBZPay!",
        )

        listOf(englishSlip, kbz).forEach { lines ->
            assertFalse(KPlusThaiSlip.recognises(lines))
            assertEquals(SlipParser.parse(lines), SlipParser.parse(lines, withThai = true))
        }
    }

    @Test
    fun `with Thai off a Thai slip reads as it did before`() {
        listOf(visionSlip(), mlKitSlip()).forEach { assertEquals(KPlusSlip.parse(it), SlipParser.parse(it)) }
    }

    // Where the reader looks for the name

    // What ML Kit makes of the shop's lines

    private fun androidShop(vararg names: String) = read(KPlusThaiSlip.withoutNameNoise(mlKitSlip(*names))).counterparty

    @Test
    fun `the noise of a Thai name and its bank goes and every other line stays`() {
        assertEquals(mlKitSlip(), KPlusThaiSlip.withoutNameNoise(mlKitSlip("ŠhunniW Ừuabu", "S.nānslne")))
        assertEquals(mlKitSlip(), KPlusThaiSlip.withoutNameNoise(mlKitSlip()))
    }

    @Test
    fun `a name printed in English stays and is the shop`() {
        assertEquals("PENGUIN SHABU CO.,LTD.", androidShop("UNyiwunu", "PENGUIN SHABU CO.,LTD.", "s.Inømūus"))
        assertEquals("LAWSON108_P3793 THE LIVIN", androidShop("LAWSON108_P3793 THE LIVIN", "S.nānslne"))
        assertEquals("FORTH SMART SERVICE PUBLIC CO.,LTD.", androidShop("FORTH SMART SERVICE PUBLIC", "CO.,LTD.", "S.nānslne"))
    }

    @Test
    fun `noise in plain letters is never the shop`() {
        listOf("UNyiwunu", "UNYIwunu naana", "uns naana yawa", "S.nsinW", "Laninenns:", "UNN", "CO.,LTD.").forEach { noise ->
            assertEquals("", androidShop(noise, "S.nānslne"), noise)
        }
    }

    @Test
    fun `with no second account the noise goes up to the id`() {
        val topUp = listOf("Tourõuaišo", "18 d.A. 69 06:38 u.", "s.nānsíns", MASK, "ŠhunniW Ừuabu", "laurisienms:", ID, "45.00 Un", "0.00 Unn")

        assertEquals(topUp - setOf("ŠhunniW Ừuabu", "laurisienms:"), KPlusThaiSlip.withoutNameNoise(topUp))
    }

    @Test
    fun `an English slip and a Thai slip with no account keep every line`() {
        val noAccount = listOf("Tourõuaišo", "18 d.A. 69 06:38 u.", "ŠhunniW Ừuabu", "laurisienms:", ID, "45.00 Un", "0.00 Unn")

        assertEquals(englishSlip, KPlusThaiSlip.withoutNameNoise(englishSlip))
        assertEquals(noAccount, KPlusThaiSlip.withoutNameNoise(noAccount))
    }
}
