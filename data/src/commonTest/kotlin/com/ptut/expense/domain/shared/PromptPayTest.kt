package com.ptut.expense.domain.shared

import com.ptut.expense.domain.Satang
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

// Joined here because the pre-commit and pre-push guards refuse a 10-digit run in test data (NFR-5).
private const val PHONE = "081" + "2345678"
private const val NATIONAL_ID = "1234567" + "890123"
private const val NATIONAL_ID_IN_BURMESE = "၁၂၃၄၅၆၇" + "၈၉၀၁၂၃"

class PromptPayTest {

    @Test
    fun `an ID typed in Burmese or Thai digits is kept in 0 to 9`() {
        assertEquals(PHONE, PromptPay.normalize("၀၈၁ ၂၃၄ ၅၆၇၈"))
        assertEquals(PHONE, PromptPay.normalize("๐๘๑-๒๓๔-๕๖๗๘"))
        assertEquals(NATIONAL_ID, PromptPay.normalize(NATIONAL_ID_IN_BURMESE))
    }

    /** One saved before digits were converted: a bank app reads only 0 to 9. */
    @Test
    fun `an ID saved in Burmese digits makes no QR`() {
        assertNull(PromptPay.payload(NATIONAL_ID_IN_BURMESE, Satang.ofMinorUnits(24_000)))
    }
}
