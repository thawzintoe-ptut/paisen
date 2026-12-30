package com.ptut.expense.shared

import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.runComposeUiTest
import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.shared.PromptPay
import com.ptut.expense.locale.AppText
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class PayMeCardPictureTest {

    /** A bank app finds the code by its three corner squares, so a rounded edge must not cut them. */
    @Test
    fun theQrKeepsItsThreeCorners() = runComposeUiTest {
        val amount = Satang.ofMinorUnits(24_000)
        val payload = assertNotNull(PromptPay.payload("081" + "2345678", amount))
        setContent {
            PayMeCardPicture(
                PayMeCard(payerName = "Aye", groupName = "Flat 12", amount = "฿240.00", maskedId = "••••••5678", qrPayload = payload, words = "", inviteLink = null),
            )
        }

        val qr = onNodeWithContentDescription(AppText.copy.shared.payment.qrDescription).captureToImage().toPixelMap()
        val near = qr.width / 100
        val right = qr.width - 1 - near
        val bottom = qr.height - 1 - near

        listOf(near to near, right to near, near to bottom).forEach { (x, y) ->
            assertTrue(qr[x, y].luminance() < 0.5f, "the corner at $x, $y is cut off")
        }
    }
}
