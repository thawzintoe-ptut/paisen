package com.ptut.expense.review

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.runComposeUiTest
import com.ptut.expense.design.PtutTheme
import com.ptut.expense.domain.ReviewReason
import com.ptut.expense.domain.Satang
import com.ptut.expense.ui.DisplayAmount
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class ReviewViewTest {

    @Test
    fun aHeldSlipSaysWhoMayBePayingWhom() = runComposeUiTest {
        val paid = QueuedSlipUi("q1", "MR. AUNG K", "14 Aug", DisplayAmount.of(Satang(6_000)), ReviewReason.GroupPayment)
        val paidBack = paid.copy(id = "q2", merchant = "MS. AYE C", moneyIn = true)
        setContent {
            PtutTheme { ReviewView(state = ReviewUiState(listOf(paid, paidBack), retentionNote = "", filedAutomatically = 0), onOpenSlip = {}, onDiscard = {}, onOpenStamps = {}, onTurnStamp = {}, onBack = {}) }
        }

        onNodeWithText("Paying a friend back?", useUnmergedTree = true).assertExists()
        onNodeWithText("A friend paying you back?", useUnmergedTree = true).assertExists()
    }
}
