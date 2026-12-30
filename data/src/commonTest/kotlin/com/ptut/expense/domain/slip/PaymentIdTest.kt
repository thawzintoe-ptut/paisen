package com.ptut.expense.domain.slip

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PaymentIdTest {

    @Test
    fun `a label or an amount in place of the id is not a payment id`() {
        listOf("Fee:", "Verify Slip", "60.00 Baht", "Scan for", "").forEach { assertFalse(it.isPaymentId(), it) }
        assertTrue("016200000007AQR00007".isPaymentId())
    }

    @Test
    fun `a top-up id of digits alone is a payment id`() {
        assertTrue(("016230063" + "832123206" + "83").isPaymentId())
    }

    @Test
    fun `a short code or a word with few digits is not a payment id`() {
        listOf("0162000007A", "VERIFYSLIP1234567", "016200 000007AQR00007").forEach { assertFalse(it.isPaymentId(), it) }
        assertTrue("0162000A0007".isPaymentId())
    }
}
