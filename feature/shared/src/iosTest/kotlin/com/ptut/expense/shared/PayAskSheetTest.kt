package com.ptut.expense.shared

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.test.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import com.ptut.expense.design.PtutTheme
import com.ptut.expense.domain.HomeMoney
import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.shared.PromptPay
import com.ptut.expense.domain.usage.UsageAsk
import com.ptut.expense.locale.AppText
import com.ptut.expense.locale.Language
import com.ptut.expense.locale.LocalCopy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class PayAskSheetTest {

    private val text = AppText.copy.shared.settle
    private val open = PayAskUiState(AYE, checking = false)

    @Test
    fun theSheetSaysWhatTheCardGivesAway() = runComposeUiTest {
        var ask: PayAsk by mutableStateOf(card())
        show { PayAskSheet(listOf(debt(ask)), PayAskActions(open)) }

        onNodeWithText(text.cardHoldsId).assertExists()
        onNodeWithText(text.cardHoldsIdAndLink).assertDoesNotExist()

        ask = card(LINK)
        waitForIdle()
        onNodeWithText(text.cardHoldsIdAndLink).assertExists()
        onNodeWithText(text.cardHoldsId).assertDoesNotExist()
    }

    /** The card may scroll there; what it gives away and Send may not. */
    @Test
    fun aSmallPhoneWithLargerTextStillShowsWhatTheCardGivesAway() = runSkikoComposeUiTest(size = Size(360f, 640f), density = Density(1f, fontScale = 1.3f)) {
        show { PayAskSheet(listOf(debt(card(LINK))), PayAskActions(open.copy(maybeOld = true))) }

        onNodeWithText(text.cardHoldsIdAndLink).assertIsDisplayed()
        onNodeWithText(text.askMaybeOld).assertIsDisplayed()
        onNodeWithContentDescription(text.sendCard).assertIsDisplayed()
    }

    @Test
    fun theCardSitsInTheMiddleOfTheSheet() = runComposeUiTest {
        show { PayAskSheet(listOf(debt(card())), PayAskActions(open)) }

        val qr = onNodeWithContentDescription(AppText.copy.shared.payment.qrDescription).getUnclippedBoundsInRoot()
        val send = onNodeWithContentDescription(text.sendCard).getUnclippedBoundsInRoot()
        assertEquals((send.left + send.right).value / 2, (qr.left + qr.right).value / 2, absoluteTolerance = 1f)
    }

    @Test
    fun sendWaitsWhileTheAmountIsChecked() = runComposeUiTest {
        var asking by mutableStateOf(open.copy(checking = true))
        show { PayAskSheet(listOf(debt(card())), PayAskActions(asking)) }

        onNodeWithContentDescription(text.sendCard).assertIsNotEnabled()
        onNodeWithText(text.askChecking).assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion))

        asking = open.copy(maybeOld = true)
        waitForIdle()
        onNodeWithContentDescription(text.sendCard).assertIsEnabled()
        onNodeWithText(text.askMaybeOld).assertExists()

        asking = open
        waitForIdle()
        onNodeWithText(text.askMaybeOld).assertDoesNotExist()
        onNodeWithText(text.askChecking).assertDoesNotExist()
    }

    @Test
    fun aGroupInAnotherMoneySendsWords() = runComposeUiTest {
        var asking by mutableStateOf(open.copy(checking = true))
        show { PayAskSheet(listOf(debt(PayAsk.Text("Aye, your part in Flat 12 is K24,000."))), PayAskActions(asking)) }

        onNodeWithText("Aye, your part in Flat 12 is K24,000.").assertExists()
        onNodeWithContentDescription(text.sendMessage).assertIsNotEnabled()
        onNodeWithContentDescription(AppText.copy.shared.payment.qrDescription).assertDoesNotExist()

        asking = open
        waitForIdle()
        onNodeWithContentDescription(text.sendMessage).assertIsEnabled()
    }

    @Test
    fun aSavedPromptPayIdTurnsTheSameAskIntoTheCard() = runComposeUiTest {
        var ask: PayAsk by mutableStateOf(PayAsk.NeedsPromptPay(WORDS))
        show { PayAskSheet(listOf(debt(ask)), PayAskActions(open)) }

        onNodeWithText(AppText.copy.shared.detail.myPromptPay).assertExists()
        onNodeWithContentDescription(text.sendCard).assertDoesNotExist()

        ask = card()
        waitForIdle()
        onNodeWithText(AppText.copy.shared.detail.myPromptPay).assertDoesNotExist()
        onNodeWithContentDescription(text.sendCard).assertIsEnabled()
    }

    @Test
    fun withNoPromptPayIdWordsCanStillBeSent() = runComposeUiTest {
        var asking by mutableStateOf(open.copy(checking = true))
        show { PayAskSheet(listOf(debt(PayAsk.NeedsPromptPay(WORDS))), PayAskActions(asking)) }

        onNodeWithContentDescription(text.messageInstead).performClick()
        waitForIdle()
        onNodeWithText(AppText.copy.shared.detail.myPromptPay).assertDoesNotExist()
        onNodeWithText(WORDS).assertIsDisplayed()
        onNodeWithContentDescription(text.sendMessage).assertIsNotEnabled()

        asking = open
        waitForIdle()
        onNodeWithContentDescription(text.sendMessage).assertIsEnabled()
    }

    @Test
    fun sendingTheCardSharesItsPictureAndItsWordsOnce() = runComposeUiTest {
        val banks = SharedPictures()
        val sent = mutableListOf<UsageAsk>()
        show { PayAskSheet(listOf(debt(card(LINK))), PayAskActions(open, onSent = { sent += it }), banks = banks) }

        val send = onNodeWithContentDescription(text.sendCard)
        send.performClick()
        send.performClick()
        waitUntil { sent.isNotEmpty() }
        waitForIdle()

        val (png, words) = banks.shared.single()
        assertEquals(PNG_START, png.take(PNG_START.size))
        assertEquals("$WORDS\n$LINK", words)
        assertEquals(listOf(UsageAsk.Card), sent)
    }

    @Test
    fun aCardWhoseLinkHasEndedGoesWithoutItAndSaysSo() = runComposeUiTest {
        val banks = SharedPictures()
        show { PayAskSheet(listOf(debt(card(LINK))), PayAskActions(open.copy(linkEnded = true)), banks = banks) }
        onNodeWithText(text.cardHoldsId).assertExists()
        onNodeWithText(text.cardHoldsIdAndLink).assertDoesNotExist()

        onNodeWithContentDescription(text.sendCard).performClick()
        waitUntil { banks.shared.isNotEmpty() }

        assertEquals(WORDS, banks.shared.single().second)
    }

    @Test
    fun aSecondTapOnSendOpensNoSecondShareSheet() = runComposeUiTest {
        val shared = mutableListOf<String>()
        show { PayAskSheet(listOf(debt(PayAsk.Text(WORDS))), PayAskActions(open), shareText = { shared += it }) }
        mainClock.autoAdvance = false
        val send = onNodeWithContentDescription(text.sendMessage)

        send.performClick()
        mainClock.advanceTimeBy(SHARE_COVERS.inWholeMilliseconds / 2)
        send.performClick()
        mainClock.advanceTimeBy(SHARE_COVERS.inWholeMilliseconds)
        assertEquals(listOf(WORDS), shared)

        send.performClick()
        mainClock.advanceTimeBy(SHARE_COVERS.inWholeMilliseconds)
        assertEquals(listOf(WORDS, WORDS), shared)
    }

    @Test
    fun anIdThatDidNotSaveSaysSoInItsSheet() = runComposeUiTest {
        var asking by mutableStateOf(open)
        show { PayAskSheet(listOf(debt(PayAsk.NeedsPromptPay(WORDS))), PayAskActions(asking)) }
        onNodeWithText(AppText.copy.common.notDone).assertDoesNotExist()

        asking = open.copy(idNotSaved = true)
        waitForIdle()

        onNodeWithText(AppText.copy.common.notDone).assertIsDisplayed().assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion))
    }

    @Test
    fun whoPaysWhomAsksOnlyForADebtOwedToMe() = runComposeUiTest {
        var asked: String? = null
        var ask: PayAskActions? by mutableStateOf(PayAskActions(onAsk = { asked = it }))
        show { WhoPaysWhomView(uiState = twoDebts(), onBack = {}, onSimplify = {}, onSettle = { _, _ -> }, ask = ask) }

        onAllNodesWithContentDescription(text.askToPay("Bo")).assertCountEquals(0)
        onNodeWithContentDescription(text.askToPay("Aye")).performClick()
        assertEquals(AYE, asked)

        ask = null
        waitForIdle()
        onAllNodesWithContentDescription(text.askToPay("Aye")).assertCountEquals(0)
    }

    /** Read after the button by TalkBack and VoiceOver, as it stands under it. */
    @Test
    fun whenILastAskedStandsUnderTheButtonInEveryLanguage() = runSkikoComposeUiTest(size = Size(360f, 640f), density = Density(1f, fontScale = 2f)) {
        var language by mutableStateOf(Language.English)
        show {
            CompositionLocalProvider(LocalCopy provides language.copy) {
                AskToPayButton(debt(card()).copy(asked = language.copy.shared.settle.asked(12)), PayAskActions())
            }
        }

        listOf(Language.English, Language.Burmese, Language.Thai).forEach { next ->
            language = next
            waitForIdle()
            val words = next.copy.shared.settle
            val line = onNodeWithText(words.asked(12)).assertIsDisplayed().getUnclippedBoundsInRoot()
            assertTrue(line.top >= onNodeWithContentDescription(words.askToPay("Aye")).getUnclippedBoundsInRoot().bottom, "$next: the line is not under the button")
            assertTrue(line.right.value <= 360f, "$next: the line runs off the screen")
        }
    }

    @Test
    fun aDebtNeverAskedForSaysNothingUnderTheButton() = runComposeUiTest {
        show { AskToPayButton(debt(card()), PayAskActions()) }

        onNodeWithText("Asked", substring = true).assertDoesNotExist()
    }

    @Test
    fun theBalancesTabAsksToo() = runComposeUiTest {
        var asked: String? = null
        var tabs by mutableStateOf(GroupTabsState(selected = GroupTab.Balances, balances = twoDebts(), ask = PayAskActions(onAsk = { asked = it })))
        show {
            GroupDetailView(uiState = group(), onBack = {}, onSettleUp = { _, _ -> }, onBalances = {}, onAddExpense = {}, onOpenExpense = {}, tabs = tabs)
        }

        onNodeWithContentDescription(text.askToPay("Aye")).performClick()
        assertEquals(AYE, asked)

        tabs = tabs.copy(ask = PayAskActions(open))
        waitForIdle()
        onNodeWithContentDescription(text.sendCard).assertExists()

        tabs = tabs.copy(selected = GroupTab.Expenses)
        waitForIdle()
        onNodeWithContentDescription(text.sendCard).assertDoesNotExist()
    }

    @Test
    fun recordAPaymentOffersOneAsk() = runComposeUiTest {
        var asked: String? = null
        var ask: PayAskActions? by mutableStateOf(PayAskActions(onAsk = { asked = it }))
        show {
            RecordPaymentView(uiState = payment(), onClose = {}, onAmount = {}, onMethod = {}, onTime = {}, onRecord = {}, ask = ask, askCard = debt(card()))
        }

        onAllNodesWithContentDescription(text.askToPay("Aye")).assertCountEquals(1)
        onNodeWithContentDescription(text.askToPay("Aye")).performScrollTo().performClick()
        assertEquals(AYE, asked)

        ask = PayAskActions(open)
        waitForIdle()
        onNodeWithContentDescription(text.sendCard).assertIsEnabled()
    }

    @Test
    fun recordAPaymentKeepsItsWordsWhileTheCardIsOff() = runComposeUiTest {
        show {
            RecordPaymentView(uiState = payment(), onClose = {}, onAmount = {}, onMethod = {}, onTime = {}, onRecord = {}, askCard = debt(card()))
        }

        onAllNodesWithContentDescription(text.askToPay("Aye")).assertCountEquals(1)
    }

    private fun payment() = RecordPaymentUiState.Ready(
        form = PaymentForm(amountText = "100", loaded = true),
        fromName = "Aye",
        fromAvatar = MemberFace("Aye"),
        toName = "You",
        toAvatar = MemberFace("You"),
        groupName = "Flat 12",
        symbol = "฿",
        fullBalanceLine = "",
        afterThis = "",
        buttonLabel = "Record ฿100",
        canSave = true,
        askToPay = AskToPayUiModel(label = text.askToPay("Aye"), message = "Aye, your part in Flat 12 is ฿240.00."),
    )

    private fun ComposeUiTest.show(content: @Composable () -> Unit) = setContent { PtutTheme { content() } }

    private fun card(inviteLink: String? = null) = PayAsk.Card(
        PayMeCard(
            payerName = "Aye",
            groupName = "Flat 12",
            amount = "฿240.00",
            maskedId = "••••••5678",
            qrPayload = assertNotNull(PromptPay.payload("081" + "2345678", Satang.ofMinorUnits(24_000))),
            words = WORDS,
            inviteLink = inviteLink,
        ),
    )

    private fun debt(ask: PayAsk?, fromId: String = AYE, name: String = "Aye") = PaymentCardUiModel(
        fromId = fromId,
        toId = "me",
        fromAvatar = MemberFace(name),
        fromIsMe = false,
        toAvatar = MemberFace("You"),
        toIsMe = ask != null,
        sentence = "$name pays you",
        amount = "฿240.00",
        tone = BalanceTone.Owed,
        fromName = name,
        ask = ask,
    )

    private fun twoDebts() = WhoPaysWhomUiState.Loaded(
        groupName = "Flat 12",
        headline = "2 payments",
        pairwiseCount = 2,
        simplifiedCount = 2,
        simplify = false,
        cards = listOf(debt(card()), debt(ask = null, fromId = "bo", name = "Bo")),
        currencyNote = null,
        firstMine = null,
    )

    private fun group() = GroupDetailUiState.Loaded(
        groupId = "g",
        name = "Flat 12",
        members = emptyList(),
        balanceLabel = "You are owed",
        balance = Satang.ofMinorUnits(24_000),
        tone = BalanceTone.Owed,
        spendLine = "",
        money = HomeMoney("THB", "฿", 2),
        settled = false,
        settleUp = null,
        balanceChip = null,
        hasActivity = true,
        memberLine = "2 people",
        days = emptyList(),
    )

    /** The share sheet, keeping what it was given. */
    private class SharedPictures : BankApps {
        val shared = mutableListOf<Pair<ByteArray, String?>>()
        override val canList = false
        override fun installed(): List<BankApp> = emptyList()
        override fun open(app: BankApp) = Unit
        override suspend fun savePng(png: ByteArray, name: String) = false
        override fun sharePng(png: ByteArray, text: String?) {
            shared += png to text
        }
    }

    private companion object {
        const val AYE = "aye"

        /** Every PNG file begins so. */
        val PNG_START = listOf(0x89, 0x50, 0x4E, 0x47).map { it.toByte() }
        const val WORDS = "Aye, your part in Flat 12 is ฿240.00."
        const val LINK = "https://example.com/join/ABC234XYZ"
    }
}
