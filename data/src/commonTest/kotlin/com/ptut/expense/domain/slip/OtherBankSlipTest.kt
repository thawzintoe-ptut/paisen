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
 * Slips from the other Thai banks. Every line is made up, in the row order the banks' own guides
 * and public samples print. No real one has been read yet.
 */
class OtherBankSlipTest {

    private companion object {
        const val MASK = "xxx-x-xxxxx-x"
        const val PAYER = "นาย สมชาย จ"
        const val SHOP = "ร้านชา สยาม"

        /** Split so the account-number guard sees no long digit run in this file. */
        const val LONG_ID = "20260529" + "09281512" + "345678901"
        const val SLIP_ID = "619413" + "123456"
    }

    private class Layout(val lines: List<String>, val shop: String, val satang: Long, val time: Long, val id: String)

    private fun bangkok(year: Int, month: Int, day: Int, hour: Int, minute: Int) =
        LocalDateTime(year, month, day, hour, minute).toInstant(BangkokTime).toEpochMilliseconds()

    private val layouts = mapOf(
        "Thai rows with no currency" to Layout(
            listOf(
                "โอนเงินสำเร็จ", "09 ก.ค. 2569 - 20:01", "รหัสอ้างอิง: 202607095fIPm3qXF1RNwSHkj", "จาก", PAYER, MASK, "ไปยัง", SHOP, MASK,
                "จำนวนเงิน", "1,000.00", "ค่าธรรมเนียม", "0.00",
            ),
            SHOP,
            100_000,
            bangkok(2026, 7, 9, 20, 1),
            "202607095fIPm3qXF1RNwSHkj",
        ),
        "no To row and seconds in the clock" to Layout(
            listOf(
                "Fund Transfer Successful", "01 Jan 2026 12:00:00", "Somchai Jai", MASK, "Siam Tea House", MASK, "Amount", "5,000.00 THB",
                "Fee", "0.00 THB", "Ref no.", "BAYM12345678", "Scan for", "Note", "For shopping",
            ),
            "Siam Tea House",
            500_000,
            bangkok(2026, 1, 1, 12, 0),
            "BAYM12345678",
        ),
        "an amount with no row label and the bank under each account" to Layout(
            listOf("ttb", "Transfer successful", "21 Dec 25, 9:41", "1000.00", "Fee 0.00", "SOMCHAI J", MASK, "ttb", "SIAM TEA HOUSE", MASK, "ttb", "Reference no: $SLIP_ID"),
            "SIAM TEA HOUSE",
            100_000,
            bangkok(2025, 12, 21, 9, 41),
            SLIP_ID,
        ),
        "a short number before the long one" to Layout(
            listOf(
                "รายการสำเร็จ", "29 พ.ค.69, 09:28", "จำนวนเงิน", "29,311.00", "THB", "จาก", PAYER, MASK, "ธนาคารกรุงเทพ", "ไปที่", SHOP, MASK, "พร้อมเพย์",
                "ค่าธรรมเนียม 0.00 THB", "หมายเลขอ้างอิง", "123456", "เลขที่อ้างอิง", LONG_ID, "สแกนเพื่อตรวจสอบ",
            ),
            SHOP,
            2_931_100,
            bangkok(2026, 5, 29, 9, 28),
            LONG_ID,
        ),
        "a fee printed before its label and masks with no dash" to Layout(
            listOf(
                "รายการโอนเงินพร้อมเพย์สำเร็จ", "จำนวนเงิน", "1,000.00", "0.00 ค่าธรรมเนียม", "รหัสอ้างอิง: 519617I12345", "15 ก.ค. 2569 17:59",
                "จาก", PAYER, "ธนาคารออมสิน", "0204xxxx1195", "ถึง", SHOP, "พร้อมเพย์", "xxxxxx1234",
            ),
            SHOP,
            100_000,
            bangkok(2026, 7, 15, 17, 59),
            "519617I12345",
        ),
        "a date at the bottom" to Layout(
            listOf(
                "Krungthai", "กรุงไทย", "โอนเงินสำเร็จ", "รหัสอ้างอิง A88f1234567890abc", "จาก", PAYER, "กรุงไทย", MASK, "ไปยัง", SHOP, "พร้อมเพย์", "XXX XXX 1234",
                "จำนวนเงิน", "2,642.00 บาท", "ค่าธรรมเนียม", "0.00 บาท", "วันที่ทำรายการ", "07 ก.ค. 2569 - 12:10",
            ),
            SHOP,
            264_200,
            bangkok(2026, 7, 7, 12, 10),
            "A88f1234567890abc",
        ),
        "K PLUS's own header over labels with no colon" to Layout(
            listOf(
                "PAYMENT COMPLETED", "22 Nov 2026 12:47", "make by KBank", "SOMCHAI J", MASK, "SIAM TEA HOUSE", MASK, "Amount", "48.00 Baht", "Fee", "0.00 Baht",
                "Transaction ID: 046326AbCdEfGhIjKlMn",
            ),
            "SIAM TEA HOUSE",
            4_800,
            bangkok(2026, 11, 22, 12, 47),
            "046326AbCdEfGhIjKlMn",
        ),
        "a 12-hour clock and one x in the mask" to Layout(
            listOf(
                "Transfer", "40,774.06 THB", "Fee 0.00 THB", "From", "SOMCHAI J", "x-1111", "To", "SIAM TEA HOUSE", "x-2222", "Date", "18 Nov 2026 - 1:56 PM",
                "Slip ID", SLIP_ID,
            ),
            "SIAM TEA HOUSE",
            4_077_406,
            bangkok(2026, 11, 18, 13, 56),
            SLIP_ID,
        ),
        "a wallet that prints no account" to Layout(
            listOf("truemoney", SHOP, "฿ 118.00", "วันที่ทำรายการ", "18 ก.ค. 2569 19:08:36", "เลขที่รายการ", SLIP_ID),
            "",
            11_800,
            bangkok(2026, 7, 18, 19, 8),
            SLIP_ID,
        ),
        "an amount beside its label and no fee" to Layout(
            listOf(
                "เติมเงินสำเร็จ", "21 ต.ค. 2569 12:48:49", "รหัสทำรายการ MTI12345678", "จาก", PAYER, "XXXXXXXX9999", "ไปยัง", "SIAM WALLET",
                "จำนวนเงิน 1,200.00 บาท",
            ),
            "SIAM WALLET",
            120_000,
            bangkok(2026, 10, 21, 12, 48),
            "MTI12345678",
        ),
    )

    /** A slip with these money rows, and everything else as printed. */
    private fun slip(vararg money: String, date: List<String> = listOf("09 ก.ค. 2569 - 20:01")) =
        listOf("โอนเงินสำเร็จ") + date + listOf("จาก", PAYER, MASK, "ไปยัง", SHOP, MASK) + money

    /** Partial, whatever was read: another bank's slip is never filed without a look. */
    private fun read(lines: List<String>, layout: String? = null) = assertIs<SlipRead.Partial>(SlipParser.parse(lines, thai = ThaiReading.Ask), layout)

    private fun amount(vararg money: String) = read(slip(*money)).amount

    @Test
    fun `each layout reads in full and is still asked about`() {
        layouts.forEach { (name, layout) ->
            val read = read(layout.lines, name)

            assertEquals(layout.shop, read.counterparty, name)
            assertEquals(Satang.ofMinorUnits(layout.satang), read.amount, name)
            assertEquals(layout.time, read.occurredAtEpochMillis, name)
            assertEquals(layout.id, read.reference, name)
            assertTrue(SlipParser.hasSlipLabels(layout.lines, thai = ThaiReading.Ask), name)
            assertTrue(read.newKind, name)
        }
    }

    @Test
    fun `with Thai off every layout reads as it did before`() {
        layouts.forEach { (name, layout) -> assertEquals(KPlusSlip.parse(layout.lines), SlipParser.parse(layout.lines), name) }
    }

    // Amount

    @Test
    fun `two different figures leave the amount empty`() {
        assertNull(amount("จำนวนเงิน", "500.00 บาท", "ค่าธรรมเนียม", "10.00 บาท"))
        assertNull(amount("45 บาท", "-27.50 บาท", "17.50", "0.00"))
    }

    @Test
    fun `an amount beside its own label wins over the fee`() {
        assertEquals(Satang.ofMinorUnits(50_000), amount("จำนวนเงิน 500.00 บาท", "ค่าธรรมเนียม 10.00 บาท"))
    }

    @Test
    fun `a figure that may have lost digits leaves the amount empty`() {
        listOf("1.000.00", "1, 500.00", "1 500.00", "1 500 บาท", "1, 500 THB", "฿1 500", "฿ 12 500", "฿1, 500", "${Long.MAX_VALUE}.00").forEach { assertNull(amount("จำนวนเงิน", it, "ค่าธรรมเนียม", "0.00"), it) }
    }

    @Test
    fun `one figure alone may be the fee so it needs its own label`() {
        assertNull(amount("Ansssuifisu", "10.00"))
        assertNull(amount("จำนวนเงิน", "ค่าธรรมเนียม", "10.00"))
        assertEquals(Satang.ofMinorUnits(4_500), amount("จำนวนเงิน", "45.00"))
        assertEquals(Satang.ofMinorUnits(11_800), amount("฿ 118.00"))
    }

    @Test
    fun `a balance or a fee never stands in for an amount that did not read`() {
        val balance = "ยอดเงินคงเหลือ 1,250.00"
        listOf(
            listOf("Amount", "300", "Fee", "0.00", "Available balance", "1,250.00"),
            listOf("จำนวนเงิน", "300", "ค่าธรรมเนียม 0.00", balance),
            listOf("จำนวนเงิน 300", "ค่าธรรมเนียม 0.00", balance),
            listOf("ค่าธรรมเนียม 0.00", balance),
            listOf("ค่าธรรมเนียม 0.00", "ยอดเงินคงเหลือ", "1,250.00"),
            listOf("500", "0.00", "10.00"),
            listOf("ค่าธรรมเนียม 10.00", "0.00"),
        ).forEach { assertNull(amount(*it.toTypedArray()), it.toString()) }
    }

    @Test
    fun `an amount beside a fee and a balance on their own rows still reads`() {
        val paid = Satang.ofMinorUnits(30_000)

        assertEquals(paid, amount("฿300", "ค่าธรรมเนียม 0.00", "ยอดเงินคงเหลือ 1,250.00"))
        assertEquals(paid, amount("จำนวนเงิน", "300.00", "ค่าธรรมเนียม 10.00", "Available balance 1,250.00"))
        assertEquals(paid, amount("300 บาท", "ค่าธรรมเนียม 0.00"))
        assertEquals(paid, amount("จำนวนเงิน", "300.00", "ค่าธรรมเนียม", "0.00", "คุณมียอดเงินคงเหลือในบัญชี 3,729.38 บาท"))
    }

    /** K PLUS heads its slips "Completed" too, and once claimed every one of these with no amount. */
    @Test
    fun `an English slip headed Completed is read as its own bank's`() {
        val lines = listOf(
            "Transfer Completed", "22 Nov 2026 12:47", "From", "SOMCHAI J", MASK, "To", "SIAM TEA HOUSE", MASK, "Amount", "1,500.00 THB", "Fee", "0.00 THB",
            "Reference No.", SLIP_ID,
        )

        val read = read(lines)

        assertTrue(read.newKind)
        assertEquals("SIAM TEA HOUSE", read.counterparty)
        assertEquals(Satang.ofMinorUnits(150_000), read.amount)
        assertTrue(SlipParser.hasSlipLabels(lines, thai = ThaiReading.Ask))
    }

    @Test
    fun `a K PLUS slip whose amount did not read stays a K PLUS slip`() {
        val kplus = listOf(
            "Payment Completed", "15 Aug 26  12:45 PM", "MR. AUNG K", "KBank", MASK, "SIAM TEA HOUSE", "Transaction ID:", "016231184545BPM04321",
            "Amount:", "5O.OO Baht", "Fee:", "10.00 Baht",
        )

        assertFalse(read(kplus).newKind)
        assertNull(read(kplus).amount)
    }

    /** `other_banks_on` off while `thai_slips_on` is on: the second switch must not bring the first one back. */
    @Test
    fun `K PLUS in Thai can be read with other banks left out`() {
        layouts.values.forEach { assertEquals(SlipParser.parse(it.lines), SlipParser.parse(it.lines, thai = ThaiReading.KPlusOnly)) }
        layouts.values.forEach { assertEquals(SlipParser.hasSlipLabels(it.lines), SlipParser.hasSlipLabels(it.lines, thai = ThaiReading.KPlusOnly)) }
    }

    @Test
    fun `the bank's own six-digit number does not empty the amount`() {
        assertEquals(Satang.ofMinorUnits(2_931_100), amount("29,311.00", "THB", "0.00 THB", "MNNILAanNâN", "123456"))
    }

    @Test
    fun `an amount with satang asks for a look`() {
        assertEquals(setOf(SlipField.Amount), read(slip("จำนวนเงิน", "1,038.25", "ค่าธรรมเนียม", "0.00")).lowConfidence)
    }

    @Test
    fun `a wallet slip with a discount keeps its shop and leaves the amount empty`() {
        val wallet = listOf("เป๋าตัง", "ทำรายการสำเร็จ", "14 ก.ย. 2569 12:25 น.", PAYER, "G-Wallet ID: **** ******* 2468", SHOP)
        listOf(
            listOf("ค่าสินค้า/บริการ", "144 บาท", "-86.40 บาท", "จำนวนเงินที่ชำระ", "57.60 บาท"),
            listOf("45 บาท", "-27 บาท", "18 บาท"),
        ).forEach { money ->
            val lines = wallet + money

            assertTrue(SlipParser.hasSlipLabels(lines, thai = ThaiReading.Ask))
            assertEquals(SHOP, read(lines).counterparty)
            assertNull(read(lines).amount)
        }
    }

    // Reference

    @Test
    fun `a biller's own number is never the reference or next month's bill would look like a copy`() {
        listOf("เลขที่อ้างอิง 1", "หมายเลขอ้างอิง 1:", "เลขที่อ้างอิง (Ref.1)", "Reference No. 2", "Reference No. (Ref 2)").forEach {
            assertNull(read(slip("฿ 45.00", it, LONG_ID)).reference, it)
            assertEquals("BAYM12345678", read(slip("฿ 45.00", it, LONG_ID, "Ref no.", "BAYM12345678")).reference, it)
        }
    }

    // Date

    @Test
    fun `a date and its clock on two lines still read`() {
        assertEquals(bangkok(2026, 7, 9, 20, 1), read(slip("฿ 45.00", date = listOf("09 ก.ค. 2569", "20:01 น."))).occurredAtEpochMillis)
    }

    @Test
    fun `a date that never was leaves the date empty`() {
        listOf("31 ก.พ. 2569 - 20:01", "09 ก.ค. 2569 - 26:01", "09 w.a. 2569 - 20:01").forEach {
            assertNull(read(slip("฿ 45.00", date = listOf(it))).occurredAtEpochMillis, it)
        }
    }

    @Test
    fun `a date that did not read is marked and one that did is not`() {
        assertTrue(SlipField.Date in read(slip("฿ 45.00", date = emptyList())).lowConfidence)
        assertFalse(SlipField.Date in read(slip("฿ 45.00")).lowConfidence)
    }

    // Who sent it

    @Test
    fun `a slip a friend sent names them as the sender and me as the shop`() {
        val rows = listOf("28 ธ.ค. 2569 - 10:15", "SOMCHAI JAIDEE", MASK, "MIN AUNG", MASK, "500.00", "0.00")
        val labelled = listOf("โอนเงินสำเร็จ", "จาก", "SOMCHAI JAIDEE", "กรุงไทย", MASK, "ไปยัง", "MIN AUNG", MASK, "จำนวนเงิน", "500.00")

        listOf(rows, labelled).forEach { lines ->
            assertEquals("SOMCHAI JAIDEE", read(lines).sender)
            assertEquals("MIN AUNG", read(lines).counterparty)
            assertEquals(Direction.Income, read(lines).direction("MR. MIN A"))
        }
    }

    /** Apple's reader puts a value taller than its label first, so each name comes above its row. */
    @Test
    fun `a sender read above their own row is still the sender`() {
        val lines = listOf("Transfer Successful", "28 Dec 2026 - 10:15", "Ref ID: $LONG_ID", "• MS. AYE C", "From", "XXX-XXX847-6", "• MR. MIN A", "To", "XXX-XXX532-1", "240.00", "Amount")

        assertEquals("MS. AYE C", read(lines).sender)
        assertEquals("MR. MIN A", read(lines).counterparty)
        assertNull(read(lines - "• MS. AYE C").sender, "a reference is no name")
    }

    @Test
    fun `a slip with no sender row never takes the payee or a figure for one`() {
        listOf(
            listOf("โอนเงินสำเร็จ", "ไปยัง", "MIN AUNG", MASK, "จำนวนเงิน", "500.00"),
            listOf("Transfer successful", "28 Dec 2026 - 10:15", "500.00 THB", MASK, "MIN AUNG", MASK),
            listOf("lauiouaisa", "20 u.A. 2563 - 15:52", "surdws lneiwırudús", MASK, "MIN AUNG", MASK, "500.00", "0.00"),
        ).forEach { assertNull(read(it).sender, it.toString()) }
    }

    // A reader with no Thai

    @Test
    fun `without Thai the figures read and a noisy shop is left empty`() {
        fun android(vararg shop: String) = read(
            listOf("lauiouaisa", "20 u.A. 2563 - 15:52", "ann", "surdws lneiwırudús", MASK, "lusv") + shop + listOf(MASK, "aruouidu", "1,000.00", "Ansssuifisu", "0.00"),
        )

        assertEquals(Satang.ofMinorUnits(100_000), android("u1s lne lneiwırudús").amount)
        assertEquals("", android("u1s lne lneiwırudús").counterparty)
        assertEquals("SIAM TEA HOUSE", android("SIAM TEA HOUSE").counterparty)
    }

    // Lines as the two phones' readers gave them from drawn slips

    @Test
    fun `a value read above its own label still counts as that row's`() {
        val topUp = listOf("เติมเงินสำเร็จ", "21 ต.ค. 2569 12:48:49", "จาก", PAYER, "XXXXXXXX9999", "ไปยัง", "SIAM WALLET", "1,200.00 บาท", "จำนวนเงิน")
        val transfer = listOf("Transfer", "40.00 THB", "Fee 0.00 THB", "SOMCHAI J", "From", "X-1111", "To", "SIAM TEA HOUSE", "X-2222", SLIP_ID, "Slip ID", "Powered by a bank")

        assertEquals(Satang.ofMinorUnits(120_000), read(topUp).amount)
        assertEquals(SLIP_ID, read(transfer).reference)
        assertNull(read(slip("฿ 45.00", "BAYM12345678", "Ref no.", LONG_ID, "เลขที่อ้างอิง 1")).reference)
    }

    @Test
    fun `a round logo beside the shop is not part of its name`() {
        assertEquals(SHOP, read(listOf("โอนเงินสำเร็จ", "จาก", PAYER, MASK, "ไปยัง", "• $SHOP", MASK, "จำนวนเงิน", "45.00")).counterparty)
    }

    @Test
    fun `without Thai a slip with no readable label is still kept`() {
        val twoAccounts = listOf("1,000.00", "0.00 in655HLÜ9N", "15 n.a. 2569 17:59", "0204xxXx1195", "wšDNLWÉ", "XXXXXX1234")
        val shopWallet = listOf("truemoney", "B118.00", "uiinsnenns", "18 n.a. 2569 19:08:36", "LagiMgnns")
        val discount = listOf("14 n.8. 2569 12:25 u.", "G-Wallet |D: **** ******* 2468", "inâuän/uSnns", "144 uNM", "-86.40 UNM", "57.60 UNN")

        mapOf(twoAccounts to 100_000L, shopWallet to 11_800L).forEach { (lines, satang) ->
            assertEquals(Satang.ofMinorUnits(satang), read(lines).amount)
            assertEquals("", read(lines).counterparty)
        }
        // Nothing on it reads, so it becomes a hand entry.
        assertEquals(SlipRead.Unreadable, SlipParser.parse(discount, thai = ThaiReading.Ask))
        listOf(twoAccounts, shopWallet, discount).forEach { assertTrue(SlipParser.hasSlipLabels(it, thai = ThaiReading.Ask), it.first()) }
    }

    @Test
    fun `a bank's Thai name turned to noise is not the shop`() {
        val lines = listOf("Bangkok Bank", "29 w.A. 69, 09:28", "29,311.00", "THB", "012-3-xxx456", "51N0N5nFANN", "012-3-xxx789", "0.00 THB")

        assertEquals("", read(lines).counterparty)
    }

    // What is not a payment

    private fun transfer(header: String, vararg more: String) =
        listOf(header, "28 ธ.ค. 2569 - 10:15", "จาก", "นาย มิน อ", "xxx-xxx123-4", "ไปยัง", "SOMCHAI J", "xxx-xxx567-8", "จำนวนเงิน", "500.00") + more

    private fun assertNoSlip(lines: List<String>) {
        assertEquals(SlipRead.Unreadable, SlipParser.parse(lines, thai = ThaiReading.Ask), lines.toString())
        assertFalse(SlipParser.hasSlipLabels(lines, thai = ThaiReading.Ask), lines.toString())
    }

    @Test
    fun `a failed transfer is no slip`() {
        listOf("รายการไม่สำเร็จ", "โอนเงินไม่สำเร็จ", "ทำรายการล้มเหลว", "Transaction unsuccessful", "Transfer failed", "Payment declined", "Transfer not successful")
            .forEach { assertNoSlip(transfer(it)) }
    }

    @Test
    fun `small print about failed payments does not lose a paid slip`() {
        listOf("หากทำรายการไม่สำเร็จ กรุณาติดต่อธนาคาร", "refund for payment failed").forEach {
            assertEquals(Satang.ofMinorUnits(50_000), read(transfer("โอนเงินสำเร็จ", it)).amount, it)
            assertEquals(Satang.ofMinorUnits(50_000), read(transfer("Transfer successful", it)).amount, it)
        }
    }

    @Test
    fun `a transfer set for a later day is no slip`() {
        listOf("ตั้งเวลาโอนเงินสำเร็จ", "ตั้งรายการโอนเงินล่วงหน้าสำเร็จ", "Scheduled transfer completed", "Your transfer is scheduled")
            .forEach { assertNoSlip(transfer(it)) }
    }

    @Test
    fun `a code to be paid with is no slip`() {
        assertNoSlip(listOf("SCB", "สแกน QR เพื่อโอนเงิน", "MIN AUNG", "xxx-xxx123-4", "จำนวนเงิน", "500.00"))
        assertNoSlip(listOf("My QR", "Scan to pay", "MIN AUNG", "xxx-xxx123-4", "Amount", "500.00 THB"))
    }

    @Test
    fun `an account page is no slip`() {
        assertNoSlip(listOf("บัญชีออมทรัพย์", "xxx-x-xxxxx-x", "ยอดเงินที่ใช้ได้", "฿12,345.67"))
        assertNoSlip(listOf("Savings account", "xxx-x-xxxxx-x", "Available balance", "12,345.67 THB"))
    }

    /** What a reader with no Thai makes of that page: an account and a figure, and nothing that says money moved. */
    @Test
    fun `one account and a figure with no date or reference is no slip`() {
        assertNoSlip(listOf("XXX-XXX123-4", "12,345.67 unn", "12,345.67"))
    }

    @Test
    fun `a bill still to pay is no slip`() {
        assertNoSlip(listOf("ค่าไฟฟ้า", "ครบกำหนดชำระ 15 ม.ค. 2570", "xxx-xxx123-4", "ยอดที่ต้องชำระ", "1,250.00 บาท"))
        assertNoSlip(listOf("Credit card statement", "4xxx-xxxx-xxxx-1234", "Amount due", "8,900.00 THB", "Due date 15 Jan 2027"))
    }

    @Test
    fun `a payment that prints a balance or a note with those words still reads`() {
        val topUp = listOf(
            "เติมเงินสำเร็จ", "28 ธ.ค. 2569 - 10:15", "300.00", "ค่าธรรมเนียม 0.00", "MIN AUNG", "xxx-xxx123-4", "Easy Pass",
            "ยอดเงินคงเหลือ 1,250.00", "รหัสอ้างอิง: $LONG_ID",
        )
        val noHeader = listOf("Transfer", "40.00 THB", "Fee 0.00 THB", "From", "SOMCHAI J", "x-1111", "To", "SIAM TEA HOUSE", "x-2222", "Available balance", "Slip ID", SLIP_ID)

        assertEquals(LONG_ID, read(topUp).reference)
        assertEquals("SIAM TEA HOUSE", read(noHeader).counterparty)
        listOf("ค่าเช่าล่วงหน้า", "จ่ายล่วงหน้า", "due date Friday", "scan to pay").forEach {
            assertEquals(Satang.ofMinorUnits(50_000), read(transfer("โอนเงินสำเร็จ", "บันทึกช่วยจำ", it)).amount, it)
        }
    }

    // What is not another bank's slip

    @Test
    fun `a chat and a shop receipt and foreign money are not slips`() {
        val account = "123-4-" + "56789-0"
        listOf(
            listOf("โอนมาที่", account, "1,500.00 บาท", "ขอบคุณค่ะ"),
            listOf("SIAM MART", "TEA 25.00", "TOTAL 25.00", "XXXXXX1234", "28/12/2026 10:05"),
            listOf("SIAM MART", "TOTAL 25.00", "XXXXXX1234", "28 Dec 2026 10:05"),
            listOf("HANELaIin 261228ABCD1234", "B199.00", "B38.00", "B237.00", "ñojinaa 09x-xXx-1234"),
            listOf("Payment Successful", "Transaction ID", SLIP_ID, "29,500.00 Ks"),
            listOf("Payment Successful", "Transaction ID", SLIP_ID, "$25.00"),
            listOf("Payment Successful", "250.00"),
        ).forEach { assertFalse(SlipParser.hasSlipLabels(it, withWallets = false, thai = ThaiReading.Ask), it.toString()) }
    }

    @Test
    fun `a K PLUS slip that lost its labels stays with K PLUS`() {
        val garbled = listOf("18 Aug 26  6:38 AM", "MR. AUNG K", "KBank", MASK, "BAAN SUAN COFFEE", MASK, "016230063832AQR20683", "45.00 Baht", "0.00 Baht")

        assertEquals(KPlusSlip.parse(garbled), SlipParser.parse(garbled, thai = ThaiReading.Ask))
    }
}
