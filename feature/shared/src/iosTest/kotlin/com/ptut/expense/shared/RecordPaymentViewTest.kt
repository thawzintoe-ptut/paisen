package com.ptut.expense.shared

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.runComposeUiTest
import com.ptut.expense.design.PtutTheme
import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.shared.PromptPay
import com.ptut.expense.locale.AppText
import kotlin.test.Test
import kotlin.test.assertNotNull

@OptIn(ExperimentalTestApi::class)
class RecordPaymentViewTest {

    private val text = AppText.copy.shared

    @Test
    fun theQrsPlaceSaysTheAmountIsCheckedAndThenShowsIt() = runComposeUiTest {
        var state by mutableStateOf(paying(qr = null).copy(checking = true))
        setContent { PtutTheme { RecordPaymentView(uiState = state, onClose = {}, onAmount = {}, onMethod = {}, onTime = {}, onRecord = {}) } }

        onNodeWithText(text.settle.askChecking).performScrollTo().assertIsDisplayed()
        onNodeWithContentDescription(text.payment.qrDescription).assertDoesNotExist()
        onNodeWithContentDescription("Record ฿240").assertIsEnabled()

        state = paying()
        waitForIdle()
        onNodeWithText(text.settle.askChecking).assertDoesNotExist()
        onNodeWithText(text.settle.askMaybeOld).assertDoesNotExist()
        onNodeWithContentDescription(text.payment.qrDescription).performScrollTo().assertIsDisplayed()

        state = paying().copy(maybeOld = true)
        waitForIdle()
        onNodeWithText(text.settle.askMaybeOld).performScrollTo().assertIsDisplayed()
    }

    /** With no QR due there is nothing to wait for, so nothing is said. */
    @Test
    fun aPaymentWithNoPromptPaySaysNothingOfTheCheck() = runComposeUiTest {
        var state by mutableStateOf(paying(qr = null).copy(promptPayLine = null, checking = true))
        setContent { PtutTheme { RecordPaymentView(uiState = state, onClose = {}, onAmount = {}, onMethod = {}, onTime = {}, onRecord = {}) } }

        onNodeWithText(text.settle.askChecking).assertDoesNotExist()
        state = state.copy(checking = false, maybeOld = true)
        waitForIdle()
        onNodeWithText(text.settle.askMaybeOld).assertDoesNotExist()
    }

    /** The saved picture asks for the old amount, so the word that it is saved goes with it. */
    @Test
    fun aNewAmountAsksForItsQrToBeSavedAgain() = runComposeUiTest {
        var state by mutableStateOf(paying())
        setContent { PtutTheme { RecordPaymentView(uiState = state, onClose = {}, onAmount = {}, onMethod = {}, onTime = {}, onRecord = {}, banks = SavingBanks) } }
        onNodeWithContentDescription(text.payment.openMyBank).performScrollTo().performClick()
        waitUntil { onAllNodesWithText(text.payment.qrSaved).fetchSemanticsNodes().isNotEmpty() }

        state = paying(qr = assertNotNull(PromptPay.payload("081" + "2345678", Satang.ofMinorUnits(14_000))))
        waitForIdle()

        onNodeWithText(text.payment.qrSaved).assertDoesNotExist()
    }

    /** Saves every picture and lists no bank, as a phone with none installed. */
    private object SavingBanks : BankApps {
        override val canList = false
        override fun installed(): List<BankApp> = emptyList()
        override fun open(app: BankApp) = Unit
        override suspend fun savePng(png: ByteArray, name: String) = true
        override fun sharePng(png: ByteArray, text: String?) = Unit
    }

    private fun paying(qr: String? = assertNotNull(PromptPay.payload("081" + "2345678", Satang.ofMinorUnits(24_000)))) = RecordPaymentUiState.Ready(
        form = PaymentForm(amountText = "240", loaded = true),
        fromName = "You",
        fromAvatar = MemberFace("You"),
        toName = "Aye",
        toAvatar = MemberFace("Aye"),
        groupName = "Flat 12",
        symbol = "฿",
        fullBalanceLine = "",
        afterThis = "",
        buttonLabel = "Record ฿240",
        canSave = true,
        promptPayQr = qr,
        promptPayLine = "Pay Aye by PromptPay",
    )
}
