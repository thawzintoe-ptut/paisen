package com.ptut.expense.talk

import com.ptut.expense.ViewModelTest
import com.ptut.expense.agent.AgentContext
import com.ptut.expense.agent.AgentEntry
import com.ptut.expense.agent.AgentInbox
import com.ptut.expense.agent.AgentLoop
import com.ptut.expense.agent.AgentReader
import com.ptut.expense.agent.AgentTool
import com.ptut.expense.agent.Heard
import com.ptut.expense.agent.HeardIn
import com.ptut.expense.agent.LanguageModelPort
import com.ptut.expense.agent.ModelReply
import com.ptut.expense.agent.ModelState
import com.ptut.expense.agent.NormaliserSource
import com.ptut.expense.agent.ProposedAction
import com.ptut.expense.agent.SpeechInput
import com.ptut.expense.agent.SpeechLanguage
import com.ptut.expense.agent.SpeechOutput
import com.ptut.expense.agent.UnavailableLanguageModel
import com.ptut.expense.agent.VoiceLanguages
import com.ptut.expense.domain.Category
import com.ptut.expense.domain.Direction
import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.Transaction
import com.ptut.expense.domain.TransactionDraft
import com.ptut.expense.domain.agent.AnswerQuickAddQuestionUseCase
import com.ptut.expense.domain.agent.FindSavedRowUseCase
import com.ptut.expense.domain.agent.ReadSpokenSentenceUseCase
import com.ptut.expense.domain.agent.ReadTalkUseCase
import com.ptut.expense.domain.agent.UndoSpokenExpenseUseCase
import com.ptut.expense.domain.categories.StoredCategories
import com.ptut.expense.domain.ledger.DeleteTransactionUseCase
import com.ptut.expense.domain.ledger.EditTransactionUseCase
import com.ptut.expense.domain.ledger.FakeLedger
import com.ptut.expense.domain.ledger.LedgerRepository
import com.ptut.expense.domain.ledger.LedgerSnapshot
import com.ptut.expense.domain.ledger.RecordTransactionUseCase
import com.ptut.expense.domain.ledger.UndoDeleteTransactionUseCase
import com.ptut.expense.domain.ledger.UndoRecordTransactionUseCase
import com.ptut.expense.domain.usage.UsageEvent
import com.ptut.expense.domain.usage.UsageFlag
import com.ptut.expense.domain.usage.UsageKey
import com.ptut.expense.domain.usage.UsageLog
import com.ptut.expense.domain.usage.UsageReason
import com.ptut.expense.domain.usage.UsageValue
import com.ptut.expense.locale.Language
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** The talking panel, one sentence after another. */
class TalkViewModelTest : ViewModelTest() {

    /** Noon in Bangkok. */
    private val noon = Instant.parse("2026-12-27T05:00:00Z")
    private val coffee = row("c", "coffee", baht = 88, categoryId = "food")
    private val taxi = row("t", "taxi", baht = 85, categoryId = "transport")
    private val speech = TalkedTo()
    private val voice = HeardVoice()
    private val usage = CountedTalk()
    private val ledger = TalkLedger(listOf(coffee, taxi))
    private var readsScreen = false

    @AfterTest
    fun emptyTheInbox() = AgentInbox.pending.value.forEach(AgentInbox::consume)

    @Test
    fun aClearExpenseIsSavedAndItListensOn() = runTest {
        val panel = panel()

        hear("lunch 60")

        val saved = ledger.rows().single { it.id == "new1" }
        assertEquals(baht(60) to "food", saved.amount to saved.categoryId)
        assertEquals(TalkLine("lunch 60", "Saved ฿60 · Food & drink", canUndo = true), panel.lines().last())
        assertEquals("Saved 60 baht, Food & drink", voice.said.last())
        assertEquals(TalkPhase.Listening, panel.uiState.value.phase)
        assertEquals(2, speech.listens.size)
    }

    @Test
    fun itAsksForAMissingAmount() = runTest {
        val panel = panel()

        hear("noodles")
        assertEquals("How much?", panel.lines().last().answer)
        assertEquals(2, ledger.rows().size)

        hear("85 baht")
        assertEquals(baht(85) to "food", ledger.rows().single { it.id == "new1" }.let { it.amount to it.categoryId })
        assertNull(panel.uiState.value.question)
    }

    @Test
    fun itAsksForAMissingCategory() = runTest {
        val panel = panel()

        hear("250")
        assertEquals("What was it for?", panel.lines().last().answer)

        hear("bus")
        assertEquals(baht(250) to "transport", ledger.rows().single { it.id == "new1" }.let { it.amount to it.categoryId })
    }

    @Test
    fun aSentenceItIsNotSureOfIsAskedAboutFirst() = runTest {
        val panel = panel()

        hear("lunch for Mom 120")
        assertEquals("Save it?", panel.lines().last().answer)
        assertEquals("฿120", panel.uiState.value.question?.rows?.single()?.amount)
        assertEquals(2, ledger.rows().size)

        hear("no")
        assertEquals("Okay, nothing changed.", panel.lines().last().answer)
        assertEquals(2, ledger.rows().size)

        hear("lunch for Mom 120", "yes")
        assertEquals(baht(120), ledger.rows().single { it.id == "new1" }.amount)
    }

    @Test
    fun aChangeWaitsForAYesAndUndoPutsItBack() = runTest {
        val panel = panel()

        hear("change coffee to 70")
        assertEquals("Change it?", panel.lines().last().answer)
        assertEquals("฿88 → ฿70", panel.uiState.value.question?.rows?.single()?.amount)
        assertEquals("coffee, 70 baht. Change it?", voice.said.last())
        assertEquals(baht(88), ledger.row("c")?.amount)

        hear("yes")
        assertEquals(baht(70), ledger.row("c")?.amount)
        assertEquals("Changed: coffee, ฿70", panel.lines().last().answer)

        hear("undo")
        assertEquals(baht(88), ledger.row("c")?.amount)
        assertEquals("Undone.", panel.lines().last().answer)
        assertFalse(panel.lines().any { it.canUndo })
    }

    @Test
    fun aDeleteWaitsForAYesAndUndoBringsItBack() = runTest {
        val panel = panel()

        hear("delete the taxi")
        assertEquals("Delete it?", panel.lines().last().answer)
        assertEquals("taxi, 85 baht. Delete it?", voice.said.last())
        assertEquals(taxi, ledger.row("t"))

        hear("delete it")
        assertNull(ledger.row("t"))
        assertEquals(coffee, ledger.row("c"))

        panel.undo()
        advanceUntilIdle()
        assertEquals(taxi, ledger.row("t"))
    }

    @Test
    fun onlyAWholeYesToThatQuestionDoesAnything() = runTest {
        val panel = panel()

        hear("change coffee to 70")
        for (noise in listOf("maybe", "save it", "yes I think so but wait", "hello there", "85")) {
            hear(noise)
            assertEquals(listOf(coffee, taxi), ledger.rows().sortedBy { it.id }, noise)
            assertEquals(TalkAnswers.YesNo, panel.uiState.value.question?.answers, noise)
            if (panel.uiState.value.phase == TalkPhase.Paused) panel.talk()
            advanceUntilIdle()
        }

        hear("yes")
        assertEquals(baht(70), ledger.row("c")?.amount)
    }

    @Test
    fun aYesWithNothingAskedDoesNothing() = runTest {
        panel()

        hear("yes", "ok", "no")

        assertEquals(listOf(coffee, taxi), ledger.rows().sortedBy { it.id })
    }

    @Test
    fun aNoWithTheRightAmountIsAskedAboutAgain() = runTest {
        val panel = panel()

        hear("lunch for Mom 16", "no, 60")
        assertEquals("Save it?", panel.lines().last().answer)
        assertEquals("฿60", panel.uiState.value.question?.rows?.single()?.amount)
        assertEquals(2, ledger.rows().size)

        hear("yes")
        val saved = ledger.rows().single { it.id == "new1" }
        assertEquals(baht(60) to "food", saved.amount to saved.categoryId)
        assertTrue("Mom" in saved.memo.orEmpty(), saved.memo)
    }

    @Test
    fun aNoWithTheRightCategoryIsAskedAboutAgain() = runTest {
        val panel = panel()

        hear("lunch for Mom 120", "no, taxi")

        val asked = panel.uiState.value.question?.rows?.single()
        assertEquals(Triple("taxi", "Today · Transport", "฿120"), Triple(asked?.name, asked?.detail, asked?.amount))
        assertEquals(2, ledger.rows().size)
    }

    @Test
    fun aNoWithTheRightAmountCorrectsAChange() = runTest {
        val panel = panel()

        hear("change coffee to 17", "no, 70")
        assertEquals("Change it?", panel.lines().last().answer)
        assertEquals("฿88 → ฿70", panel.uiState.value.question?.rows?.single()?.amount)
        assertEquals(baht(88), ledger.row("c")?.amount)

        hear("yes")
        assertEquals(baht(70), ledger.row("c")?.amount)
    }

    @Test
    fun aNoWithANumberNeverDeletes() = runTest {
        val panel = panel()

        hear("delete the taxi", "no 75")

        assertEquals("Okay, nothing changed.", panel.lines().last().answer)
        assertNull(panel.uiState.value.question)
        assertEquals(taxi, ledger.row("t"))
    }

    @Test
    fun aNoThatCorrectsNothingIsOnlyANo() = runTest {
        val panel = panel()

        for (no in listOf("no", "no, 120", "no that is wrong", "no, don't save 70")) {
            hear("lunch for Mom 120", no)
            assertEquals("Okay, nothing changed.", panel.lines().last().answer, no)
            assertNull(panel.uiState.value.question, no)
        }
        assertEquals(2, ledger.rows().size)

        hear("change coffee to 17", "no that is wrong")
        assertEquals("Okay, nothing changed.", panel.lines().last().answer)
        assertEquals(coffee, ledger.row("c"))
    }

    @Test
    fun aCorrectionInOtherMoneyIsNotTakenForTheLedgersOwn() = runTest {
        val panel = panel()

        hear("lunch for Mom 120", "no, 60 dollars")
        assertEquals("How much in THB?", panel.lines().last().answer)

        hear("2000")
        assertEquals("฿2,000", panel.uiState.value.question?.rows?.single()?.amount)
    }

    @Test
    fun aCorrectionIsHeardInAnyLanguage() = runTest {
        hearsAll(agreed = true)
        val panel = panel()

        hear(inEach("lunch for Mom 16"))
        hear(inEach("ma ho boo", "โมโฮบู 70", "မဟုတ်ဘူး ၆၀"))

        assertEquals("Save it?", panel.lines().last().answer)
        assertEquals("฿60", panel.uiState.value.question?.rows?.single()?.amount)
    }

    @Test
    fun changeAsksWhatItShouldBe() = runTest {
        val panel = panel()
        hear("lunch for Mom 16")
        assertEquals(TalkAnswers.YesOrChange, panel.uiState.value.question?.answers)

        panel.correct()
        advanceUntilIdle()
        assertEquals("What should it be?", panel.lines().last().answer)
        assertEquals(TalkPhase.Listening, panel.uiState.value.phase)
        assertEquals(baht(16), panel.unsaved().singleOrNull()?.amount)

        hear("60")
        assertEquals("Save it?", panel.lines().last().answer)
        assertEquals("฿60", panel.uiState.value.question?.rows?.single()?.amount)

        hear("yes")
        assertEquals(baht(60) to "food", ledger.rows().single { it.id == "new1" }.let { it.amount to it.categoryId })
    }

    @Test
    fun anExpenseToCorrectCanBeFinishedInTheApp() = runTest {
        val panel = panel()
        hear("lunch for Mom 16")

        panel.correct()
        panel.openApp()
        advanceUntilIdle()

        assertEquals(baht(16), (AgentInbox.pending.value.single().action as ProposedAction.AddTransaction).amount)
    }

    @Test
    fun changeIsNotOfferedForADelete() = runTest {
        val panel = panel()
        hear("delete the taxi")
        assertEquals(TalkAnswers.YesNo, panel.uiState.value.question?.answers)

        panel.correct()
        advanceUntilIdle()
        assertEquals("Delete it?", panel.lines().last().answer)
    }

    @Test
    fun twoExpensesInOneSentenceAreSavedTogether() = runTest {
        val panel = panel()

        hear("coffee 60 and taxi 85")
        assertEquals("Save both?", panel.lines().last().answer)
        val asked = panel.uiState.value.question
        assertEquals(listOf("฿60", "฿85") to TalkAnswers.YesNo, asked?.rows?.map { it.amount } to asked?.answers)
        assertEquals("coffee, 60 baht. taxi, 85 baht. Save both?", voice.said.last())
        assertEquals(2, ledger.rows().size)

        hear("yes")
        assertEquals("Saved 2 expenses, ฿145", panel.lines().last().answer)
        assertEquals(listOf(baht(60) to "food", baht(85) to "transport"), listOf("new1", "new2").map { id -> ledger.row(id).let { it?.amount to it?.categoryId } })

        panel.undo()
        advanceUntilIdle()
        assertEquals("Undone.", panel.lines().last().answer)
        assertEquals(2, ledger.rows().size)
    }

    @Test
    fun oneOfTwoThatIsNotSavedTakesTheOtherBack() = runTest {
        val panel = panel()
        ledger.room = 1

        hear("coffee 60 and taxi 85", "yes")

        assertEquals("That did not go through. Try again.", panel.lines().last().answer)
        assertEquals(2, ledger.rows().size)
        assertFalse(panel.lines().last().canUndo)
    }

    @Test
    fun aNoToSeveralSavesNone() = runTest {
        val panel = panel()

        hear("coffee 60, taxi 85 and rent 900")
        assertEquals("Save all 3?", panel.lines().last().answer)

        hear("no")
        assertEquals("Okay, nothing changed.", panel.lines().last().answer)
        assertEquals(2, ledger.rows().size)
    }

    @Test
    fun aNumberDoesNotSayWhichOfSeveralIsWrong() = runTest {
        val panel = panel()

        hear("coffee 60 and taxi 85", "no, 70")

        assertEquals("Say yes or no", panel.lines().last().answer)
        assertEquals(2, panel.uiState.value.question?.rows?.size)
        assertEquals(2, ledger.rows().size)
    }

    @Test
    fun severalLeftUnsavedAreAllKept() = runTest {
        val panel = panel()

        hear("coffee 60 and taxi 85")
        assertEquals(listOf(baht(60), baht(85)), panel.unsaved().map { it.amount })

        hear("yes")
        assertTrue(panel.unsaved().isEmpty())
    }

    @Test
    fun severalExpensesTakeThePlaceOfAnOpenQuestion() = runTest {
        val panel = panel()

        hear("noodles", "coffee 60 and taxi 85")
        assertEquals("Save both?", panel.lines().last().answer)

        hear("no")
        hear("lunch for Mom 16", "no, coffee 60 and taxi 85")
        assertEquals("Save both?", panel.lines().last().answer)
    }

    @Test
    fun theLanguageThatHeardBothExpensesIsBelieved() = runTest {
        hearsAll(agreed = true)
        val panel = panel()

        hear(inEach("กาแฟ 60", "coffee 60 and taxi 85"))

        assertEquals("Save both?", panel.lines().last().answer)
        assertEquals("coffee 60 and taxi 85", panel.lines().last().said)
    }

    @Test
    fun aHoldThatFirstHasToAskIsOver() = runTest {
        hearsAll(agreed = null)
        val panel = panel()

        panel.press()
        advanceUntilIdle()
        panel.hold()

        assertFalse(speech.isHeld)
        assertFalse(panel.uiState.value.isHeld)
        assertEquals(TalkAnswers.YesNo, panel.uiState.value.question?.answers)
    }

    @Test
    fun theExampleOfACorrectionIsNeverTheAmountItself() = runTest {
        val panel = panel()

        hear("lunch for Mom 16")
        assertEquals("Say yes, or “no, 60”", panel.uiState.value.question?.hint)

        hear("no, 60")
        assertEquals("Say yes, or “no, 70”", panel.uiState.value.question?.hint)

        hear("wwqq")
        assertEquals("Say yes, or “no, 70”", panel.lines().last().answer)
    }

    @Test
    fun aSecondGuessThatMakesSenseIsAskedAbout() = runTest {
        val panel = panel()

        hear(Heard.Words("coughy 60", others = listOf("cough he 60", "coffee 60")))

        assertEquals("Save it?", panel.lines().last().answer)
        assertEquals("coffee 60", panel.lines().last().said)
        assertEquals(2, ledger.rows().size)
    }

    @Test
    fun aSecondGuessInAnyLanguageIsAskedAbout() = runTest {
        hearsAll(agreed = true)
        val panel = panel()

        hear(Heard.Words("wwqq", inEach = listOf(HeardIn(SpeechLanguage.English, "wwqq"), HeardIn(SpeechLanguage.Thai, "กาแพ", others = listOf("กาแฟ 60")))))

        assertEquals("Save it?", panel.lines().last().answer)
        assertEquals("฿60", panel.uiState.value.question?.rows?.single()?.amount)
    }

    @Test
    fun aFirstGuessThatMakesSenseIsBelieved() = runTest {
        val panel = panel()

        hear(Heard.Words("coffee 60", others = listOf("coffee 16")))

        assertEquals("Saved ฿60 · Food & drink", panel.lines().last().answer)
    }

    @Test
    fun aSecondGuessNeverAnswersAQuestionOrChangesARow() = runTest {
        val panel = panel()

        hear("delete the taxi")
        hear(Heard.Words("yass", others = listOf("yes", "coffee 60")))
        assertEquals("Delete it?" to "Say yes or no", panel.uiState.value.question.let { if (it?.deletes == true) "Delete it?" else "" } to panel.lines().last().answer)

        panel.talk()
        hear("no")
        hear(Heard.Words("wwqq", others = listOf("delete the taxi")))
        assertNull(panel.uiState.value.question)
        assertEquals(taxi, ledger.row("t"))
    }

    @Test
    fun whatWentWrongIsCountedWithoutTheWords() = runTest {
        val panel = panel()

        hear("wwqq qqww")
        panel.talk()
        hear("lunch for Mom 16", "no, 60", "yes")
        panel.undo()
        advanceUntilIdle()
        hear("lunch for Mom 16")
        panel.correct()
        advanceUntilIdle()
        panel.close()

        assertEquals(
            listOf(UsageReason.NotUnderstood, UsageReason.Corrected, UsageReason.Undone, UsageReason.Corrected, UsageReason.LeftUnsaved),
            usage.missed,
        )
    }

    @Test
    fun aMicThatDoesNotWorkIsCounted() = runTest {
        panel()

        hear(Heard.NoPermission)
        assertEquals(listOf(UsageReason.NoMicrophone), usage.missed)

        panel()
        hear(Heard.Failed("No internet"))
        assertEquals(UsageReason.SpeechFailed, usage.missed.last())

        panel()
        speech.hearing.value = "cof"
        hear(Heard.Nothing)
        assertEquals(UsageReason.NotHeard, usage.missed.last())
    }

    @Test
    fun anExpenseWalkedAwayFromIsCountedOnce() = runTest {
        val panel = panel()
        hear("noodles")

        assertEquals("food", panel.leave().single().categoryId)
        assertEquals(listOf(UsageReason.LeftUnsaved), usage.missed)
    }

    @Test
    fun aSentenceThatWorkedCountsNothingWrong() = runTest {
        val panel = panel()

        hear("coffee 60", "how much today", "delete the taxi", "no")
        panel.close()

        assertTrue(usage.missed.isEmpty())
        assertEquals(1, usage.adds)
    }

    @Test
    fun aHeldMicListensUntilItIsLetGo() = runTest {
        val panel = quietPanel()

        panel.press()
        advanceUntilIdle()
        assertEquals(TalkPhase.Listening, panel.uiState.value.phase)
        assertTrue(speech.isHeld)

        panel.hold()
        assertTrue(panel.uiState.value.isHeld)

        panel.letGo()
        advanceUntilIdle()
        assertEquals(1, speech.stops)
        assertFalse(speech.isHeld)
        assertFalse(panel.uiState.value.isHeld)
    }

    @Test
    fun aQuickTouchGoesOnListening() = runTest {
        val panel = quietPanel()

        panel.press()
        advanceUntilIdle()
        panel.letGo()
        advanceUntilIdle()

        assertEquals(TalkPhase.Listening, panel.uiState.value.phase)
        assertEquals(0, speech.stops)
        assertFalse(speech.isHeld)
    }

    @Test
    fun aQuickTouchOnAnOpenMicEndsTheSentence() = runTest {
        hearsAll(agreed = true)
        val panel = panel()

        panel.press()
        panel.letGo()
        advanceUntilIdle()

        assertEquals(1, speech.stops)
        assertEquals(TalkPhase.Paused, panel.uiState.value.phase)
    }

    @Test
    fun holdingAnOpenMicKeepsTheSentenceBegun() = runTest {
        hearsAll(agreed = true)
        val panel = panel()

        panel.press()
        panel.hold()
        advanceUntilIdle()
        assertTrue(speech.isHeld)
        assertEquals(1, speech.allListens.size)

        panel.letGo()
        advanceUntilIdle()
        assertEquals(1, speech.stops)
    }

    @Test
    fun aCancelledHoldDropsWhatWasSaidAndKeepsTheQuestion() = runTest {
        hearsAll(agreed = true)
        val panel = panel()
        hear("noodles")

        panel.press()
        panel.hold()
        panel.cancelHold()
        advanceUntilIdle()

        assertEquals(TalkPhase.Paused, panel.uiState.value.phase)
        assertEquals("How much?", panel.lines().last().answer)
        assertEquals(0, speech.open)
        assertFalse(speech.isHeld)
        assertFalse(panel.uiState.value.isHeld)
        assertNull(panel.uiState.value.end)
    }

    @Test
    fun aFingerLeftOnTheMicDoesNotHoldTheNextSentence() = runTest {
        val panel = quietPanel()
        panel.press()
        panel.hold()
        advanceUntilIdle()

        // It ends by itself once it is too long.
        hear("lunch 60")
        assertEquals(TalkPhase.Listening, panel.uiState.value.phase)
        assertFalse(speech.isHeld)
        assertFalse(panel.uiState.value.isHeld)

        panel.letGo()
        advanceUntilIdle()
        assertEquals(TalkPhase.Listening, panel.uiState.value.phase)
        assertEquals(0, speech.stops)
    }

    @Test
    fun holdIsOfferedOnlyWhileAllLanguagesAreHeard() = runTest {
        hearsAll(agreed = true)
        val panel = panel()
        assertTrue(panel.uiState.value.offersHold)

        panel.speak(SpeechLanguage.English)
        advanceUntilIdle()
        assertFalse(panel.uiState.value.offersHold)
    }

    @Test
    fun aNewRequestDropsTheQuestion() = runTest {
        val panel = panel()

        hear("delete the taxi", "lunch 60")
        assertNull(panel.uiState.value.question)

        hear("yes")
        assertEquals(taxi, ledger.row("t"))
    }

    @Test
    fun twoThatFitAreChosenByAmountThenAskedAbout() = runTest {
        ledger.rewrite(listOf(coffee, taxi, row("e", "taxi", baht = 60, categoryId = "transport", at = noon - 1.hours)))
        val panel = panel()

        hear("delete the taxi")
        assertEquals(listOf("t", "e"), panel.uiState.value.question?.rows?.map { it.id })
        assertEquals(TalkAnswers.Pick, panel.uiState.value.question?.answers)

        hear("the 60 one")
        assertEquals("Delete it?", panel.lines().last().answer)
        assertEquals("฿60", panel.uiState.value.question?.rows?.single()?.amount)

        hear("yes")
        assertNull(ledger.row("e"))
        assertEquals(taxi, ledger.row("t"))
    }

    @Test
    fun aTappedRowIsAskedAboutToo() = runTest {
        ledger.rewrite(listOf(coffee, taxi, row("e", "taxi", baht = 60, categoryId = "transport", at = noon - 1.hours)))
        val panel = panel()
        hear("delete the taxi")

        panel.pick("t")
        advanceUntilIdle()
        assertEquals(taxi, ledger.row("t"))
        assertEquals("฿85", panel.uiState.value.question?.rows?.single()?.amount)

        panel.agree()
        panel.agree()
        advanceUntilIdle()
        assertNull(ledger.row("t"))
        assertEquals(listOf("t"), ledger.deletes)
        assertEquals(TalkPhase.Listening, panel.uiState.value.phase)
    }

    @Test
    fun aChangeWithNoNewValueAsksForIt() = runTest {
        val panel = panel()

        hear("change coffee")
        assertEquals("What should it be?", panel.lines().last().answer)

        hear("70")
        assertEquals("Change it?", panel.lines().last().answer)

        hear("yes")
        assertEquals(baht(70), ledger.row("c")?.amount)
    }

    @Test
    fun aChangeThatChangesNothingSaysSo() = runTest {
        val panel = panel()

        hear("change coffee to 88")

        assertEquals("It already says that.", panel.lines().last().answer)
        assertNull(panel.uiState.value.question)
    }

    @Test
    fun anExpenseThatIsNotThereIsSaidSo() = runTest {
        val panel = panel()

        hear("delete the pizza")

        assertEquals("I can't find that expense.", panel.lines().last().answer)
    }

    @Test
    fun aQuestionIsAnswered() = runTest {
        val panel = panel()

        hear("how much today")

        assertEquals("Spent ฿173 today", panel.lines().last().answer)
        assertEquals("Spent 173 baht today", voice.said.last())
    }

    @Test
    fun undoTakesOutWhatWasJustSaved() = runTest {
        val panel = panel()

        hear("lunch 60", "undo")
        assertNull(ledger.row("new1"))

        hear("undo")
        assertEquals("There is nothing to undo.", panel.lines().last().answer)
    }

    @Test
    fun aRowOthersSeeIsNeverChangedHere() = runTest {
        val panel = panel(shared = setOf("t"))

        hear("delete the taxi")
        assertEquals("This one is in a shared group. Open it in PaiSeN?", panel.lines().last().answer)

        hear("yes")
        assertEquals(taxi, ledger.row("t"))
        assertEquals(ProposedAction.DeleteTransaction("t", asks = true), AgentInbox.pending.value.single().action)
        assertEquals(TalkEnd.OpenApp, panel.uiState.value.end)
    }

    @Test
    fun aGroupExpenseOpensTheApp() = runTest {
        val panel = panel()

        hear("share 300 with trip")

        assertEquals(baht(300), (AgentInbox.pending.value.single().action as ProposedAction.AddGroupExpense).amount)
        assertEquals(TalkEnd.OpenApp, panel.uiState.value.end)
    }

    @Test
    fun aHalfReadExpenseCanBeFinishedInTheApp() = runTest {
        val panel = panel()
        hear("noodles")

        panel.openApp()
        advanceUntilIdle()

        assertEquals("food", (AgentInbox.pending.value.single().action as ProposedAction.AddTransaction).categoryId)
        assertEquals(TalkEnd.OpenApp, panel.uiState.value.end)
    }

    @Test
    fun stopClosesItWithNothingChanged() = runTest {
        val panel = panel()

        hear("delete the taxi", "stop")

        assertEquals(TalkEnd.Close, panel.uiState.value.end)
        assertEquals(taxi, ledger.row("t"))
        assertEquals(2, speech.listens.size)
    }

    @Test
    fun aQuietListenIsNotRepeatedAndTenQuietSecondsCloseIt() = runTest {
        val panel = panel()

        speech.next.trySend {
            delay(5.seconds)
            Heard.Nothing
        }
        advanceTimeBy(6.seconds)
        assertEquals(TalkPhase.Paused, panel.uiState.value.phase)
        assertNull(panel.uiState.value.end)

        advanceTimeBy(5.seconds)
        assertEquals(TalkEnd.Close, panel.uiState.value.end)
        assertEquals(1, speech.listens.size)
    }

    @Test
    fun aTapAfterAQuietListenKeepsItOpen() = runTest {
        val panel = panel()

        speech.next.trySend { Heard.Nothing }
        advanceTimeBy(1.seconds)
        panel.talk()
        advanceTimeBy(30.seconds)

        assertNull(panel.uiState.value.end)
        assertEquals(TalkPhase.Listening, panel.uiState.value.phase)
    }

    @Test
    fun quietDoesNotCloseItOnAHalfFinishedExpense() = runTest {
        val panel = panel()

        hear("noodles")
        silence(11.seconds)
        assertNull(panel.uiState.value.end)
        assertEquals(TalkPhase.Paused, panel.uiState.value.phase)

        panel.talk()
        hear("85 baht")
        assertEquals(baht(85) to "food", ledger.rows().single { it.id == "new1" }.let { it.amount to it.categoryId })
    }

    @Test
    fun anExpenseNotSavedYetIsKeptWhenThePersonLeaves() = runTest {
        val panel = panel()

        hear("noodles")
        assertEquals("food", panel.unsaved().singleOrNull()?.categoryId)

        hear("lunch for Mom 120")
        assertEquals("Save it?", panel.lines().last().answer)
        assertEquals(listOf(null, baht(120)), panel.unsaved().map { it.amount })
    }

    @Test
    fun nothingIsKeptOnceItIsSavedClosedOrOpenedInTheApp() = runTest {
        val panel = panel()
        assertTrue(panel.unsaved().isEmpty())

        hear("lunch 60")
        assertTrue(panel.unsaved().isEmpty())

        hear("noodles")
        panel.openApp()
        assertTrue(panel.unsaved().isEmpty())
    }

    @Test
    fun withAScreenReaderTheMicOpensOnATapOnly() = runTest {
        readsScreen = true
        val panel = panel()
        assertEquals(TalkPhase.Paused, panel.uiState.value.phase)

        panel.talk()
        hear("noodles")
        assertEquals("How much?", panel.lines().last().answer)
        assertEquals(TalkPhase.Paused, panel.uiState.value.phase)

        panel.talk()
        hear("85 baht")
        assertEquals(TalkPhase.Paused, panel.uiState.value.phase)

        panel.undo()
        advanceUntilIdle()
        assertEquals("Undone.", panel.lines().last().answer)
        assertEquals(TalkPhase.Paused, panel.uiState.value.phase)
        assertEquals(2, speech.listens.size)
        assertNull(panel.uiState.value.end)
    }

    @Test
    fun wordsItCouldNotCatchAreNotSilence() = runTest {
        val panel = panel()

        speech.hearing.value = "cof"
        silence(11.seconds)

        assertNull(panel.uiState.value.end)
        assertEquals(TalkPhase.Paused, panel.uiState.value.phase)
        assertEquals("Didn't catch that. Say it again.", panel.lines().last().answer)
    }

    @Test
    fun wordsShowWhileTheyAreSaid() = runTest {
        val panel = panel()

        speech.hearing.value = "coffee six"
        runCurrent()

        assertEquals("coffee six", panel.uiState.value.hearing)
    }

    @Test
    fun wordsLeftFromAnEarlierListenAreNotShown() = runTest {
        speech.hearing.value = "old words"
        speech.canAfter = CompletableDeferred()

        assertEquals("", panel().uiState.value.hearing)
    }

    @Test
    fun aTapOnTheMicStopsAQuietListen() = runTest {
        val panel = panel()

        panel.talk()
        advanceUntilIdle()
        assertEquals(TalkPhase.Paused, panel.uiState.value.phase)
        assertEquals(1, speech.listens.size)

        panel.talk()
        advanceUntilIdle()
        assertEquals(TalkPhase.Listening, panel.uiState.value.phase)
    }

    @Test
    fun whatItDoesNotUnderstandIsSaidOnceAndTheMicWaitsForATap() = runTest {
        val panel = panel()

        hear("so then he said")
        assertEquals(TalkPhase.Paused, panel.uiState.value.phase)
        assertEquals(1, speech.listens.size)
        assertEquals(1, voice.said.size)

        panel.talk()
        hear("lunch 60")
        assertEquals(3, ledger.rows().size)
        assertEquals(TalkPhase.Listening, panel.uiState.value.phase)
    }

    @Test
    fun noMicrophoneSaysWhatToDoAndATapTriesAgain() = runTest {
        val panel = panel()

        hear(Heard.NoPermission)
        assertEquals(TalkPhase.Paused, panel.uiState.value.phase)
        assertEquals("Allow the microphone in Settings to say it. Typing still works.", panel.lines().last().answer)

        panel.talk()
        hear("lunch 60")
        assertEquals(3, ledger.rows().size)
    }

    @Test
    fun aVoiceThatFailsLeavesAWayToType() = runTest {
        val panel = panel()

        hear(Heard.Failed("Could not hear that. Type it instead."))
        assertEquals(TalkAnswers.Say, panel.uiState.value.question?.answers)

        panel.openApp()
        assertEquals(ProposedAction.AddTransaction(), AgentInbox.pending.value.single().action)
        assertEquals(TalkEnd.OpenApp, panel.uiState.value.end)
    }

    @Test
    fun aLanguageHeardOnlineAsksBeforeTheMicOpens() = runTest {
        speech.can = VoiceLanguages(heard = emptySet(), online = setOf(SpeechLanguage.Burmese))
        speech.preferred = SpeechLanguage.Burmese
        val panel = panel()

        assertEquals(emptyList(), speech.listens)
        assertEquals(TalkAnswers.YesNo, panel.uiState.value.question?.answers)

        panel.agree()
        advanceUntilIdle()
        assertEquals(listOf(SpeechLanguage.Burmese to true), speech.listens)
        assertTrue(speech.agreedOnline(SpeechLanguage.Burmese))
    }

    @Test
    fun aTapBeforeThePhoneSaysWhatItHearsDoesNotOfferOnline() = runTest {
        val known = CompletableDeferred<Unit>()
        speech.canAfter = known
        val panel = panel()

        panel.talk()
        advanceUntilIdle()
        assertNull(panel.uiState.value.question)

        known.complete(Unit)
        advanceUntilIdle()
        assertEquals(listOf(SpeechLanguage.English to false), speech.listens)
        assertEquals(listOf(SpeechLanguage.English), panel.uiState.value.languages)
    }

    @Test
    fun aPhoneThatCannotHearTheLanguageSaysSo() = runTest {
        speech.can = VoiceLanguages(heard = setOf(SpeechLanguage.Thai))
        val panel = panel()

        assertEquals(TalkPhase.Paused, panel.uiState.value.phase)
        assertEquals(emptyList(), speech.listens)
        assertTrue(panel.lines().last().answer.orEmpty().isNotEmpty())
    }

    @Test
    fun sayingNoToOnlineLeavesTheMicClosed() = runTest {
        speech.can = VoiceLanguages(heard = emptySet(), online = setOf(SpeechLanguage.Burmese))
        speech.preferred = SpeechLanguage.Burmese
        val panel = panel()

        panel.decline()
        advanceUntilIdle()

        assertEquals(emptyList(), speech.listens)
        assertEquals(TalkPhase.Paused, panel.uiState.value.phase)
        assertFalse(speech.agreedOnline(SpeechLanguage.Burmese))
    }

    @Test
    fun everyLanguageIsHeardWithNoneChosen() = runTest {
        hearsAll(agreed = true)
        val panel = panel()
        assertNull(panel.uiState.value.language)
        assertTrue(panel.uiState.value.offersAll)

        hear(inEach("coffee chow say", "กอฟี่", "ကော်ဖီ ၆၀"))

        assertEquals(baht(60) to "ကော်ဖီ", ledger.rows().single { it.id == "new1" }.let { it.amount to it.memo })
        assertEquals("ကော်ဖီ ၆၀", panel.lines().last().said)
        assertEquals(List(2) { SpeechLanguage.entries.toSet() }, speech.allListens)
        assertEquals(emptyList(), speech.listens)
    }

    @Test
    fun sendingEverySentenceOnlineIsAskedOnce() = runTest {
        hearsAll(agreed = null)
        val panel = panel()
        assertEquals(emptyList(), speech.allListens)
        assertEquals(TalkAnswers.YesNo, panel.uiState.value.question?.answers)

        panel.agree()
        advanceUntilIdle()
        assertEquals(true, speech.allOnline)
        assertEquals(1, speech.allListens.size)

        assertNull(panel().uiState.value.question)
    }

    @Test
    fun sayingNoToThatListensInOneLanguageAndIsNotAskedAgain() = runTest {
        hearsAll(agreed = null)
        val panel = panel()

        panel.decline()
        advanceUntilIdle()
        assertEquals(false, speech.allOnline)
        assertEquals(TalkPhase.Paused, panel.uiState.value.phase)
        assertEquals(SpeechLanguage.English, panel.uiState.value.language)

        val next = panel()
        assertNull(next.uiState.value.question)
        assertEquals(listOf(SpeechLanguage.English to false), speech.listens)

        // The switch still offers it, and asks again.
        next.speak(null)
        advanceUntilIdle()
        assertEquals(TalkAnswers.YesNo, next.uiState.value.question?.answers)
        assertEquals(emptyList(), speech.allListens)
    }

    @Test
    fun nothingIsAskedWhereThePhoneHearsThemAllItself() = runTest {
        hearsAll(agreed = null)
        speech.can = VoiceLanguages(heard = setOf(SpeechLanguage.English, SpeechLanguage.Thai))
        val panel = panel()

        assertNull(panel.uiState.value.question)
        assertEquals(1, speech.allListens.size)
    }

    @Test
    fun languagesThatDisagreeOnTheAmountAskFirst() = runTest {
        hearsAll(agreed = true)
        val panel = panel()

        hear(inEach("lunch 16", "ထမင်း ၆၀"))

        assertEquals(2, ledger.rows().size)
        assertEquals("Save it?", panel.lines().last().answer)
        assertEquals("฿16", panel.uiState.value.question?.rows?.single()?.amount)
    }

    @Test
    fun aBareNumberHeardDifferentlyAsksFirst() = runTest {
        hearsAll(agreed = true)
        val panel = panel()

        hear(inEach("lunch 16", "60"))

        assertEquals(2, ledger.rows().size)
        assertEquals("Save it?", panel.lines().last().answer)
    }

    @Test
    fun aNewExpenseIsNotSavedAtOnceWhenAnotherLanguageHeardADelete() = runTest {
        hearsAll(agreed = true)
        val panel = panel()

        hear(inEach("lunch 60", "delete the taxi"))

        assertEquals(2, ledger.rows().size)
        assertEquals("Save it?", panel.lines().last().answer)
    }

    @Test
    fun aNoInAnyLanguageBeatsAYesInAnother() = runTest {
        hearsAll(agreed = true)
        val panel = panel()

        hear("delete the taxi")
        hear(inEach("yes", "ไม่"))

        assertEquals(taxi, ledger.row("t"))
        assertEquals("Okay, nothing changed.", panel.lines().last().answer)
    }

    @Test
    fun aYesInOneLanguageIsEnoughWhenTheOthersHeardLittle() = runTest {
        hearsAll(agreed = true)
        panel()

        ledger.rewrite(listOf(coffee, taxi.copy(memo = "တက္ကစီ")))
        hear(inEach("tech KC pet paper", "တက္ကစီ ဖျက်ပေးပါ"))
        hear(inEach("hope K", "ဟုတ်ကဲ့"))

        assertNull(ledger.row("t"))
    }

    /** English "chai" and Thai ใช่ are the same sound. */
    @Test
    fun aYesInAnotherLanguageThanTheRequestDeletesNothing() = runTest {
        hearsAll(agreed = true)
        val panel = panel()

        hear(inEach("delete the taxi", "ดีลีท เดอะ แท็กซี่"))
        hear(inEach("chai", "ใช่"))
        assertEquals(taxi, ledger.row("t"))
        assertEquals("Say yes or no", panel.lines().last().answer)
        assertEquals(TalkAnswers.YesNo, panel.uiState.value.question?.answers)

        panel.talk()
        advanceUntilIdle()
        hear(inEach("ใช่"))
        assertEquals(taxi, ledger.row("t"))

        panel.agree()
        advanceUntilIdle()
        assertNull(ledger.row("t"))
    }

    @Test
    fun aYesInTheLanguageOfTheRequestDeletes() = runTest {
        hearsAll(agreed = true)
        panel()

        ledger.rewrite(listOf(coffee, taxi.copy(memo = "แท็กซี่")))
        hear(inEach("lob taxi", "ลบแท็กซี่"))
        hear(inEach("chai", "ใช่"))

        assertNull(ledger.row("t"))
    }

    @Test
    fun aYesInAnyLanguageSavesANewExpense() = runTest {
        hearsAll(agreed = true)
        panel()

        hear(inEach("lunch for Mom 120"))
        hear(inEach("chai", "ใช่"))

        assertEquals(baht(120), ledger.row("new1")?.amount)
    }

    /** Google's Burmese service wrote "coffee 1615" for "coffee 61 baht" said in English. */
    @Test
    fun anAmountOnlyALanguageInOtherLettersHeardIsAskedAbout() = runTest {
        hearsAll(agreed = true)
        val panel = panel()

        hear(Heard.Words("coffee 1615", inEach = listOf(HeardIn(SpeechLanguage.Burmese, "coffee 1615"))))

        assertEquals(2, ledger.rows().size)
        assertEquals("Save it?", panel.lines().last().answer)
        assertEquals("฿1,615", panel.uiState.value.question?.rows?.single()?.amount)
    }

    @Test
    fun anAmountTwoLanguagesHeardIsSavedAtOnce() = runTest {
        hearsAll(agreed = true)
        panel()

        hear(Heard.Words("coffee ၆၁", inEach = listOf(HeardIn(SpeechLanguage.Burmese, "coffee ၆၁"), HeardIn(SpeechLanguage.Thai, "กาแฟ 61"))))

        assertEquals(baht(61), ledger.row("new1")?.amount)
    }

    @Test
    fun aBurmeseExpenseIsNamedWithoutTheEndOfItsSentence() = runTest {
        hearsAll(agreed = true)
        panel()

        hear(inEach("tummy in ta ya", "ทมิน", "ထမင်း ၁၂၃ ဘတ် စားလိုက်တော့"))
        hear(inEach("hope K", "โฮเค", "ဟုတ်ကဲ့"))

        assertEquals(baht(123) to "ထမင်း", ledger.row("new1")?.let { it.amount to it.memo })
    }

    @Test
    fun aBurmeseSentenceTheOthersCouldNotReadIsSavedAtOnce() = runTest {
        hearsAll(agreed = true)
        panel()

        hear(inEach("tummy in ta ya", "ทมิน", "ထမင်း ၁၂၃ ဘတ်"))

        assertEquals(baht(123), ledger.row("new1")?.amount)
    }

    @Test
    fun otherMoneyIsNeverTakenForTheLedgersOwn() = runTest {
        for (said in listOf("ကော်ဖီ ၆၀ ကျပ်", "coffee 60 dollars", "coffee $60")) {
            ledger.rewrite(emptyList())
            val panel = panel()

            hear(said)
            assertEquals("How much in THB?", panel.lines().last().answer, said)
            assertNull(panel.uiState.value.question?.rows?.firstOrNull(), said)

            hear("180 baht", "yes")
            val saved = ledger.rows().single()
            assertEquals(baht(180) to "food", saved.amount to saved.categoryId, said)
            assertFalse("dollar" in saved.memo.orEmpty(), saved.memo)
            panel.close()
        }
    }

    @Test
    fun otherMoneyAnsweredToHowMuchIsAskedAgain() = runTest {
        val panel = panel()

        hear("noodles", "60 kyat")

        assertEquals("How much in THB?", panel.lines().last().answer)
        assertEquals(2, ledger.rows().size)
    }

    @Test
    fun otherMoneyHeardInOneLanguageBeatsAPlainAmountInAnother() = runTest {
        hearsAll(agreed = true)
        val panel = panel()

        hear(inEach("coffee 60", "ကော်ဖီ ၆၀ ကျပ်"))

        assertEquals("How much in THB?", panel.lines().last().answer)
        assertEquals(2, ledger.rows().size)
    }

    @Test
    fun aShortAnswerIsExpectedOnlyToAYesOrNoQuestion() = runTest {
        hearsAll(agreed = true)
        panel()

        hear("delete the taxi", "yes")

        assertEquals(listOf(false, true, false), speech.expectedShort)
    }

    @Test
    fun otherSoundWaitsOnlyWhileItListensAndAnswers() = runTest {
        hearsAll(agreed = true)
        val panel = panel()
        assertFalse(speech.isResting)

        hear("lunch 60")
        assertFalse(speech.isResting)

        hear("blue sky")
        assertEquals(TalkPhase.Paused, panel.uiState.value.phase)
        assertTrue(speech.isResting)

        panel.talk()
        advanceUntilIdle()
        assertFalse(speech.isResting)

        panel.close()
        assertTrue(speech.isResting)
    }

    @Test
    fun aYesIsNotTakenFromALongSentence() = runTest {
        hearsAll(agreed = true)
        val panel = panel()

        hear("delete the taxi")
        hear(inEach("yes", "yes well I think so but let me look first"))

        assertEquals(taxi, ledger.row("t"))
        assertEquals("Say yes or no", panel.lines().last().answer)
    }

    @Test
    fun aWholeRequestBeatsAYesHeardInAnotherLanguage() = runTest {
        hearsAll(agreed = true)
        panel()

        hear("delete the taxi")
        hear(inEach("yes", "ထမင်း ၁၂၃"))

        assertEquals(taxi, ledger.row("t"))
        assertEquals(baht(123), ledger.row("new1")?.amount)
    }

    @Test
    fun aHalfRowIsFinishedInAnyLanguage() = runTest {
        hearsAll(agreed = true)
        panel()

        hear("noodles")
        hear(inEach("shake sir bar", "၈၅ ဘတ်"))

        assertEquals(baht(85) to "food", ledger.rows().single { it.id == "new1" }.let { it.amount to it.categoryId })
    }

    @Test
    fun aServiceThatWillNotReadARecordingIsHeardOneLanguageAtATime() = runTest {
        hearsAll(agreed = true)
        val panel = panel()

        speech.next.trySend {
            speech.hearsAtOnce = false
            Heard.Nothing
        }
        advanceUntilIdle()

        assertEquals(SpeechLanguage.English, panel.uiState.value.language)
        assertFalse(panel.uiState.value.offersAll)
        assertEquals("This phone hears one language at a time. Choose yours above, then say it again.", panel.lines().single().answer)
        assertEquals(TalkPhase.Paused, panel.uiState.value.phase)
        assertNull(panel.uiState.value.end)

        panel.talk()
        advanceUntilIdle()
        assertEquals(listOf(SpeechLanguage.English to false), speech.listens)
        assertEquals(1, speech.allListens.size)
    }

    @Test
    fun theMicIsShownAsClosedWhileTheLanguagesRead() = runTest {
        hearsAll(agreed = true)
        val panel = panel()
        val read = CompletableDeferred<Unit>()

        speech.next.trySend {
            speech.onSaid()
            read.await()
            Heard.Words("lunch 60")
        }
        advanceUntilIdle()
        assertEquals(TalkPhase.Reading, panel.uiState.value.phase)

        read.complete(Unit)
        advanceUntilIdle()
        assertEquals("Saved ฿60 · Food & drink", panel.lines().single().answer)
        assertEquals(TalkPhase.Listening, panel.uiState.value.phase)
    }

    @Test
    fun wordsNoLanguageCouldReadAreNotSilence() = runTest {
        hearsAll(agreed = true)
        val panel = panel()

        speech.next.trySend {
            speech.onSaid()
            Heard.Nothing
        }
        advanceUntilIdle()

        assertEquals(1, panel.lines().size)
        assertEquals(TalkPhase.Paused, panel.uiState.value.phase)
        assertNull(panel.uiState.value.end)
    }

    @Test
    fun aLanguageThatNeededTheInternetSaysSoWhenNothingWasUnderstood() = runTest {
        hearsAll(agreed = true)
        val panel = panel()

        hear(Heard.Words("kappy chow say", unheard = "Burmese needs the internet"))
        assertEquals("Burmese needs the internet", panel.lines().last().answer)
        assertEquals(TalkPhase.Paused, panel.uiState.value.phase)

        panel.talk()
        advanceUntilIdle()
        hear(Heard.Words("lunch 60", unheard = "Burmese needs the internet"))
        assertEquals("Saved ฿60 · Food & drink", panel.lines().last().answer)
    }

    @Test
    fun theModelIsAskedAboutOneHearingOnlyAndNotOnceOneMakesSense() = runTest {
        hearsAll(agreed = true)
        val model = CountedModel()
        panel(model = model)

        hear(inEach("coffee chow say", "กอฟี่", "ထမင်း ၆၀"))
        assertEquals(0, model.asked.size)

        hear(inEach("blue sky", "บลูสกาย", "ဘလူးစကိုင်း"))
        assertEquals(setOf("blue sky"), model.asked.toSet())
    }

    @Test
    fun aChosenLanguageIsKeptUntilAllIsChosenAgain() = runTest {
        hearsAll(agreed = true)
        val panel = panel()
        assertNull(panel.uiState.value.language)

        panel.speak(SpeechLanguage.English)
        advanceUntilIdle()
        assertEquals(listOf(SpeechLanguage.English to false), speech.listens)
        panel.close()

        val next = panel()
        assertEquals(SpeechLanguage.English, next.uiState.value.language)
        assertTrue(next.uiState.value.offersAll)
        assertEquals(1, speech.allListens.size)

        next.speak(null)
        advanceUntilIdle()
        assertEquals(2, speech.allListens.size)
        next.close()

        assertNull(panel().uiState.value.language)
    }

    @Test
    fun aLanguageChosenWhereAllIsNotOfferedDoesNotTurnAllOff() = runTest {
        speech.can = VoiceLanguages(heard = setOf(SpeechLanguage.English, SpeechLanguage.Thai))
        val panel = panel()

        panel.speak(SpeechLanguage.Thai)
        advanceUntilIdle()

        assertTrue(speech.all)
    }

    @Test
    fun anotherLanguageIsKeptAndHeardAtOnce() = runTest {
        speech.can = VoiceLanguages(heard = setOf(SpeechLanguage.English, SpeechLanguage.Thai))
        val panel = panel()

        panel.speak(SpeechLanguage.Thai)
        advanceUntilIdle()

        assertEquals(SpeechLanguage.Thai, speech.preferred)
        assertEquals(SpeechLanguage.Thai to false, speech.listens.last())
        assertEquals(1, speech.open)
    }

    @Test
    fun itDoesNotListenToItsOwnVoice() = runTest {
        val panel = panel()
        val talking = CompletableDeferred<Unit>()
        voice.until = talking

        hear("lunch 60")
        assertEquals(1, speech.listens.size)

        // A tap on the mic cuts the answer short.
        panel.talk()
        advanceUntilIdle()
        assertEquals(2, speech.listens.size)
        assertEquals(0, voice.talking)
    }

    @Test
    fun aSaveThatFailsSaysSo() = runTest {
        val panel = panel()
        ledger.full = true

        hear("lunch 60")

        assertEquals("That did not go through. Try again.", panel.lines().last().answer)
        assertFalse(panel.lines().last().canUndo)
        assertEquals(TalkPhase.Listening, panel.uiState.value.phase)
    }

    @Test
    fun burmeseDoesTheWholeJob() = runTest {
        ledger.rewrite(listOf(coffee.copy(memo = "ကော်ဖီ"), taxi.copy(memo = "တက္ကစီ")))
        panel()

        hear("ထမင်း ၁၂၃", "ကော်ဖီကို ၇၀ ပြင်ပေးပါ", "ဟုတ်ကဲ့", "တက္ကစီ ဖျက်ပေးပါ", "ဖျက်ပါ")

        assertEquals(baht(123), ledger.row("new1")?.amount)
        assertEquals(baht(70), ledger.row("c")?.amount)
        assertNull(ledger.row("t"))
    }

    @Test
    fun everyExampleItShowsIsUnderstood() = runTest {
        for (language in Language.entries) {
            ledger.rewrite(listOf(coffee.copy(memo = mapOf(Language.Burmese to "ကော်ဖီ", Language.Thai to "กาแฟ")[language] ?: "coffee")))
            val panel = panel()
            for (example in language.copy.talk.examples) {
                hear(example)
                assertFalse(panel.lines().last().answer in listOf("I didn't understand that. Try: coffee 60", "I can't find that expense.", "How much?"), example)
                panel.decline()
                advanceUntilIdle()
            }
            panel.close()
        }
    }

    @Test
    fun aVoiceThatFailsKeepsTheExpenseNotSavedYet() = runTest {
        val panel = panel()
        hear("noodles")

        hear(Heard.Failed("No internet."))
        assertEquals("No internet.", panel.lines().last().answer)
        assertEquals("food", panel.unsaved().singleOrNull()?.categoryId)

        panel.openApp()
        assertEquals("food", (AgentInbox.pending.value.single().action as ProposedAction.AddTransaction).categoryId)
    }

    @Test
    fun aVoiceThatFailsLeavesTheQuestionToATap() = runTest {
        val panel = panel()
        hear("lunch for Mom 120")

        hear(Heard.NoPermission)
        assertEquals(TalkAnswers.YesOrChange, panel.uiState.value.question?.answers)

        panel.agree()
        advanceUntilIdle()
        assertEquals(baht(120), ledger.row("new1")?.amount)
    }

    @Test
    fun askingToGoOnlineKeepsTheExpenseNotSavedYet() = runTest {
        speech.can = VoiceLanguages(heard = setOf(SpeechLanguage.English), online = setOf(SpeechLanguage.Burmese))
        for (agrees in listOf(true, false)) {
            val panel = panel()
            hear("lunch for Mom 120")

            panel.speak(SpeechLanguage.Burmese)
            advanceUntilIdle()
            assertEquals(TalkAnswers.YesNo, panel.uiState.value.question?.answers)
            assertEquals(baht(120), panel.unsaved().singleOrNull()?.amount)

            if (agrees) panel.agree() else panel.decline()
            advanceUntilIdle()
            assertEquals("Save it?", panel.lines().last().answer)
            assertEquals("฿120", panel.uiState.value.question?.rows?.single()?.amount)
            assertEquals(if (agrees) TalkPhase.Listening else TalkPhase.Paused, panel.uiState.value.phase)

            panel.close()
            speech.preferred = SpeechLanguage.English
            speech.forgetAgreed()
        }
    }

    @Test
    fun aButtonClosesTheMicAndATapOpensItAgainOverTheAnswer() = runTest {
        val panel = panel()
        hear("lunch for Mom 120")
        voice.until = CompletableDeferred()

        panel.correct()
        advanceUntilIdle()
        assertEquals(TalkPhase.Busy, panel.uiState.value.phase)
        assertEquals(0, speech.open)

        panel.talk()
        advanceUntilIdle()
        assertEquals(TalkPhase.Listening, panel.uiState.value.phase)
        assertEquals(1, speech.open)
    }

    @Test
    fun aNewExpenseDoesNotDropTheUnfinishedOne() = runTest {
        val panel = panel()

        hear("noodles", "taxi 85")
        assertEquals(baht(85) to "transport", ledger.row("new1")?.let { it.amount to it.categoryId })
        assertEquals("noodles · How much?", panel.lines().last().answer)
        assertEquals("noodles, How much?", voice.said.last())
        assertEquals("food", panel.unsaved().singleOrNull()?.categoryId)

        hear("60 baht")
        assertEquals(baht(60) to "food", ledger.row("new2")?.let { it.amount to it.categoryId })
        assertNull(panel.uiState.value.question)
        assertTrue(panel.unsaved().isEmpty())
    }

    @Test
    fun anotherRequestDoesNotDropTheUnfinishedOne() = runTest {
        for (request in listOf("how much today", "delete the pizza")) {
            val panel = panel()

            hear("lunch for Mom 120", request)

            assertEquals("Save it?", panel.lines().last().answer, request)
            assertEquals("฿120", panel.uiState.value.question?.rows?.single()?.amount, request)
            panel.close()
        }
    }

    @Test
    fun aDeleteIsAskedAboutBeforeTheExpenseItCameBetween() = runTest {
        val panel = panel()

        hear("lunch for Mom 120", "delete the taxi")
        assertEquals("Delete it?", panel.lines().last().answer)
        assertEquals(baht(120), panel.unsaved().singleOrNull()?.amount)

        hear("yes")
        assertNull(ledger.row("t"))
        assertEquals("Save it?", panel.lines().last().answer)
        assertEquals(listOf(coffee), ledger.rows())
    }

    @Test
    fun theUnfinishedOneIsKeptWhenAnotherRequestOpensTheApp() = runTest {
        val panel = panel()

        hear("noodles", "share 300 with trip")

        assertEquals(TalkEnd.OpenApp, panel.uiState.value.end)
        assertEquals("food", panel.leave().singleOrNull()?.categoryId)
        assertTrue(panel.leave().isEmpty())
    }

    @Test
    fun theSameExpenseSaidAgainInFullIsNotAskedAboutTwice() = runTest {
        for ((first, again) in listOf("noodles" to "noodles 85", "250" to "bus 250", "lunch for Mom 120" to "lunch 120", "coffee 60 and taxi 85" to "coffee 60 and taxi 90")) {
            val panel = panel()

            hear(first, again)
            if (panel.uiState.value.question != null) hear("yes")

            assertNull(panel.uiState.value.question, again)
            assertTrue(panel.unsaved().isEmpty(), again)
            panel.close()
        }
    }

    @Test
    fun itIsTheExpenseInTheQuestion() = runTest {
        for (said in listOf("change it to 70", "change the price to 70", "edit that to 70 baht", "แก้เป็น 70", "แก้อันนี้เป็น 70 บาท", "ဒါကို ၇၀ ပြင်ပေးပါ")) {
            for (afterChange in listOf(false, true)) {
                val panel = panel()
                hear("lunch for Mom 120")
                if (afterChange) panel.correct()
                advanceUntilIdle()

                hear(said)

                assertEquals("Save it?", panel.lines().last().answer, said)
                assertEquals("lunch Mom" to "฿70", panel.uiState.value.question?.rows?.single()?.let { it.name to it.amount }, said)
                panel.close()
            }
        }
        assertEquals(listOf(coffee, taxi), ledger.rows().sortedBy { it.id })
    }

    @Test
    fun itCanBeGivenAnotherCategoryDayOrMoney() = runTest {
        val panel = panel()

        hear("lunch for Mom 120", "change it to taxi")
        assertEquals("taxi" to "Today · Transport", panel.uiState.value.question?.rows?.single()?.let { it.name to it.detail })

        hear("change it to yesterday")
        assertEquals("Yesterday · Transport", panel.uiState.value.question?.rows?.single()?.detail)

        hear("change it to 5 dollars")
        assertEquals("How much in THB?", panel.lines().last().answer)
    }

    @Test
    fun itIsTheSavedExpenseInTheQuestionToo() = runTest {
        val panel = panel()

        hear("change taxi", "change it to 70")
        assertEquals("taxi" to "฿85 → ฿70", panel.uiState.value.question?.rows?.single()?.let { it.name to it.amount })

        hear("change it to 75")
        assertEquals("taxi" to "฿85 → ฿75", panel.uiState.value.question?.rows?.single()?.let { it.name to it.amount })

        hear("please delete it")
        assertEquals("Delete it?", panel.lines().last().answer)
        assertEquals("taxi", panel.uiState.value.question?.rows?.single()?.name)

        hear("change it to 80")
        assertEquals("taxi" to "฿85 → ฿80", panel.uiState.value.question?.rows?.single()?.let { it.name to it.amount })
    }

    @Test
    fun itSaysNothingWhereMoreThanOneIsMeant() = runTest {
        ledger.rewrite(listOf(coffee, taxi, row("e", "taxi", baht = 60, categoryId = "transport", at = noon - 1.hours)))
        val panel = panel()

        hear("coffee 60 and taxi 85", "change it to 70")
        assertEquals("Say yes or no", panel.lines().last().answer)
        assertEquals(2, panel.uiState.value.question?.rows?.size)

        panel.decline()
        advanceUntilIdle()
        hear("delete the taxi", "delete it")
        assertEquals(TalkAnswers.Pick, panel.uiState.value.question?.answers)
        assertEquals(3, ledger.rows().size)
    }

    @Test
    fun sayingChangeAsksWhatItShouldBe() = runTest {
        for (said in listOf("change", "change it", "please change it", "แก้", "ပြင်မယ်")) {
            val panel = panel()

            hear("lunch for Mom 120", said)

            assertEquals("What should it be?", panel.lines().last().answer, said)
            assertEquals(baht(120), panel.unsaved().singleOrNull()?.amount, said)
            panel.close()
        }
    }

    @Test
    fun deleteItAtANewExpenseIsOnlyANo() = runTest {
        for (first in listOf("lunch for Mom 120", "noodles", "coffee 60 and taxi 85")) {
            for (said in listOf("delete it", "please delete it", "delete", "ลบ", "ลบอันนี้", "ဖျက်ပေးပါ")) {
                val panel = panel()

                hear(first, said)

                assertEquals("Okay, nothing changed.", panel.lines().last().answer, "$first, $said")
                assertNull(panel.uiState.value.question, "$first, $said")
                assertTrue(panel.unsaved().isEmpty(), "$first, $said")
                panel.close()
            }
        }
        assertEquals(listOf(coffee, taxi), ledger.rows().sortedBy { it.id })
    }

    @Test
    fun undoAtAQuestionDropsOnlyTheQuestion() = runTest {
        val panel = panel()

        for (request in listOf("dinner for Mom 120", "noodles", "delete the taxi")) {
            hear("lunch 60", request, "undo")

            assertEquals("Okay, nothing changed.", panel.lines().last().answer, request)
            assertNull(panel.uiState.value.question, request)
        }
        assertEquals(5, ledger.rows().size)

        hear("undo")
        assertEquals("Undone.", panel.lines().last().answer)
        assertEquals(4, ledger.rows().size)
    }

    @Test
    fun undoStillTakesBackTheSaveThatCameBetween() = runTest {
        for (undoes in listOf<TestScope.(TalkViewModel) -> Unit>({ hear("undo") }, { it.undo() })) {
            val panel = panel()

            hear("noodles", "taxi 85")
            undoes(panel)
            advanceUntilIdle()

            assertEquals(2, ledger.rows().size)
            assertEquals("noodles · How much?", panel.lines().last().answer)
            panel.close()
        }
    }

    @Test
    fun undoTakesBackASaveThatCameBetweenSeveral() = runTest {
        val panel = panel()

        hear("coffee 60 and taxi 85", "bus 20", "undo")

        assertEquals(2, ledger.rows().size)
        assertEquals(2, panel.uiState.value.question?.rows?.size)
    }

    @Test
    fun undoLeavesAnOlderSaveAloneAfterAnotherRequest() = runTest {
        val panel = panel()

        hear("lunch 60", "dinner for Mom 120", "how much today", "undo")

        assertEquals("Okay, nothing changed.", panel.lines().last().answer)
        assertEquals(3, ledger.rows().size)
    }

    @Test
    fun aPressOverAnAnswerListensAtOnce() = runTest {
        val panel = panel()
        hear("noodles")
        voice.until = CompletableDeferred()
        hear("taxi 85")
        val before = voice.said.size

        panel.press()
        advanceUntilIdle()

        assertEquals(1, speech.open)
        assertEquals("noodles · How much?", panel.lines().last().answer)
        assertEquals(before, voice.said.size)
    }

    @Test
    fun undoAfterATapOverTheAnswerIsAboutTheSave() = runTest {
        val panel = panel()
        hear("noodles")
        voice.until = CompletableDeferred()
        hear("taxi 85")

        panel.talk()
        hear("undo")

        assertEquals(2, ledger.rows().size)
        assertEquals("food", panel.unsaved().singleOrNull()?.categoryId)
    }

    @Test
    fun undoAfterANoIsNotAboutAnOlderSave() = runTest {
        val panel = panel()
        hear("noodles", "lunch for Mom 120", "taxi 85")

        panel.decline()
        advanceUntilIdle()
        hear("undo")

        assertEquals(3, ledger.rows().size)
        assertTrue(panel.unsaved().isEmpty())
    }

    @Test
    fun twoExpensesThatCostTheSameAreBothKept() = runTest {
        val panel = panel()

        hear("lunch for Mom 120", "dinner for Dad 120")

        assertEquals(listOf("lunch Mom", "dinner Dad"), panel.unsaved().map { it.memo })
    }

    @Test
    fun aNoWithOnlyTheRightDayIsAskedAboutAgain() = runTest {
        for (said in listOf("no, yesterday", "no it was yesterday", "ไม่ใช่ เมื่อวาน", "မဟုတ်ဘူး မနေ့က")) {
            val panel = panel()

            hear("lunch for Mom 120", said)

            assertEquals("Save it?", panel.lines().last().answer, said)
            assertEquals("Yesterday · Food & drink", panel.uiState.value.question?.rows?.single()?.detail, said)
            panel.close()
        }
    }

    @Test
    fun aDayAloneSaysWhatIsWrongOrMissing() = runTest {
        val panel = panel()
        hear("lunch for Mom 120")
        panel.correct()
        advanceUntilIdle()

        hear("yesterday")
        assertEquals("Yesterday · Food & drink", panel.uiState.value.question?.rows?.single()?.detail)

        hear("no, today")
        assertEquals("Today · Food & drink", panel.uiState.value.question?.rows?.single()?.detail)

        hear("no")
        hear("noodles", "yesterday")
        assertEquals("How much?", panel.lines().last().answer)
        hear("60 baht")
        assertEquals("Saved ฿60 · Food & drink · Sat 26 Dec", panel.lines().last().answer)
    }

    @Test
    fun aNoAfterChangeCorrectsToo() = runTest {
        val panel = panel()
        hear("lunch for Mom 120")
        panel.correct()
        advanceUntilIdle()

        hear("no, 70")

        assertEquals("Save it?", panel.lines().last().answer)
        assertEquals("฿70", panel.uiState.value.question?.rows?.single()?.amount)
    }

    @Test
    fun aNoWithTheRightWordsKeepsAHalfReadExpense() = runTest {
        val panel = panel()

        hear("noodles", "no, taxi")

        assertEquals("How much?", panel.lines().last().answer)
        assertEquals("transport", panel.unsaved().singleOrNull()?.categoryId)
    }

    @Test
    fun nothingIsSavedAtOnceWhereALanguageHeardANo() = runTest {
        hearsAll(agreed = true)
        val panel = panel()
        hear(inEach("lunch for Mom 120"))

        hear(inEach("no, 70", "น้ำมัน 70"))

        assertEquals(2, ledger.rows().size)
        assertEquals("Save it?", panel.lines().last().answer)
        assertTrue(baht(120) in panel.unsaved().map { it.amount })
    }

    @Test
    fun severalAreUndoneTogetherOrNotAtAll() = runTest {
        val panel = panel()
        hear("coffee 60 and taxi 85", "yes")
        ledger.rewrite(ledger.rows().map { if (it.id == "new2") it.copy(editedAt = 9L) else it })

        hear("undo")

        assertEquals(4, ledger.rows().size)
        assertEquals("I can't undo that. It was changed since.", panel.lines().last().answer)
        assertFalse(panel.lines().any { it.canUndo })
    }

    @Test
    fun anUndoThatFailsCanBeTriedAgain() = runTest {
        val panel = panel()
        hear("coffee 60 and taxi 85", "yes")
        ledger.stuck = "new2"

        hear("undo")
        assertEquals("That did not go through. Try again.", panel.lines().last().answer)

        ledger.stuck = null
        panel.undo()
        advanceUntilIdle()
        assertEquals("Undone.", panel.lines().last().answer)
        assertEquals(2, ledger.rows().size)
    }

    @Test
    fun aHoldEndsWithThePanel() = runTest {
        val panel = quietPanel()
        panel.press()
        panel.hold()
        advanceUntilIdle()

        panel.close()

        assertFalse(speech.isHeld)
        assertFalse(panel.uiState.value.isHeld)
    }

    @Test
    fun wordsOfAnEarlierListenAreNotTakenForSpeech() = runTest {
        hearsAll(agreed = true)
        speech.hearing.value = "coffee 60"
        val panel = panel()

        silence(5.seconds)

        assertEquals(TalkEnd.Close, panel.uiState.value.end)
        assertTrue(usage.missed.isEmpty())
    }

    @Test
    fun aSavedExpenseToChangeCanBeOpenedInTheApp() = runTest {
        val panel = panel()
        hear("change taxi")

        panel.openApp()

        assertEquals(ProposedAction.EditTransaction("t"), AgentInbox.pending.value.single().action)
        assertEquals(TalkEnd.OpenApp, panel.uiState.value.end)
    }

    /** English with a pack, the other two online. */
    private fun hearsAll(agreed: Boolean?) {
        speech.can = VoiceLanguages(heard = setOf(SpeechLanguage.English), online = SpeechLanguage.entries.toSet())
        speech.hearsAtOnce = true
        speech.allOnline = agreed
    }

    /** All languages, with the mic closed after a quiet listen. */
    private fun TestScope.quietPanel(): TalkViewModel {
        hearsAll(agreed = true)
        val panel = panel()
        speech.next.trySend { Heard.Nothing }
        runCurrent()
        assertEquals(TalkPhase.Paused, panel.uiState.value.phase)
        return panel
    }

    /** One sentence as several languages wrote it down, the surest first. */
    private fun inEach(vararg heard: String) = Heard.Words(heard.first(), inEach = heard.map { HeardIn(it.language(), it) })

    private fun String.language(): SpeechLanguage = when {
        any { it in 'ก'..'๛' } -> SpeechLanguage.Thai
        any { it in 'က'..'႟' } -> SpeechLanguage.Burmese
        else -> SpeechLanguage.English
    }

    private fun TalkViewModel.lines() = uiState.value.lines

    private fun TestScope.hear(vararg said: String) = said.forEach { hear(Heard.Words(it)) }

    private fun TestScope.hear(heard: Heard) {
        speech.next.trySend { heard }
        advanceUntilIdle()
    }

    private fun TestScope.silence(lasting: kotlin.time.Duration) {
        speech.next.trySend {
            delay(lasting)
            Heard.Nothing
        }
        advanceUntilIdle()
    }

    private fun TestScope.panel(shared: Set<String> = emptySet(), model: LanguageModelPort = UnavailableLanguageModel()): TalkViewModel {
        val clock = { noon + currentTime.milliseconds }
        val normaliser = NormaliserSource { null }
        val reader = AgentReader(
            ledger,
            object : Clock {
                override fun now() = clock()
            },
        )
        return TalkViewModel(
            speech = speech,
            voice = voice,
            read = ReadTalkUseCase(
                entry = AgentEntry(normaliser, reader, { Category.seed() }, { emptyList() }, { emptyList() }, { false }, clock),
                readClear = ReadSpokenSentenceUseCase(normaliser, { StoredCategories(Category.seed(), emptyList()) }, { true }, clock),
                loop = AgentLoop(normaliser, model, { AgentContext(Category.seed(), emptyList(), emptyList(), emptySet(), clock()) }),
            ),
            answerQuestion = AnswerQuickAddQuestionUseCase(reader),
            findRow = FindSavedRowUseCase(ledger, isShared = { it in shared }),
            recordTransaction = RecordTransactionUseCase(ledger),
            undoRecord = UndoSpokenExpenseUseCase(ledger, null, UndoRecordTransactionUseCase(ledger)),
            editTransaction = EditTransactionUseCase(ledger),
            deleteTransaction = DeleteTransactionUseCase(ledger),
            undoDelete = UndoDeleteTransactionUseCase(ledger),
            categories = { Category.seed() },
            subCategories = { emptyList() },
            screenReader = { readsScreen },
            usageLog = usage,
            now = clock,
        ).also {
            it.start()
            advanceUntilIdle()
        }
    }

    private fun baht(whole: Long) = Satang.ofMinorUnits(whole * 100)

    private fun row(id: String, memo: String, baht: Long, categoryId: String, at: Instant = noon) = Transaction(
        id = id,
        occurredAtEpochMillis = at.toEpochMilliseconds(),
        amount = baht(baht),
        direction = Direction.Expense,
        categoryId = categoryId,
        counterparty = null,
        memo = memo,
    )
}

private class CountedTalk : UsageLog {
    val missed = mutableListOf<UsageReason>()
    var adds = 0

    override fun log(event: UsageEvent, flags: Map<UsageFlag, Boolean>) = log(event, emptyMap(), flags)

    override fun log(event: UsageEvent, values: Map<UsageKey, UsageValue>, flags: Map<UsageFlag, Boolean>) {
        if (event == UsageEvent.ExpenseAdded) adds++
        if (event == UsageEvent.VoiceMissed) missed += values.getValue(UsageKey.Reason) as UsageReason
    }
}

/** Hears what a test sends to [next], and waits when nothing was said. */
private class TalkedTo : SpeechInput {
    var can = VoiceLanguages(heard = setOf(SpeechLanguage.English))

    /** Set, the phone says what it can hear only once this is done. */
    var canAfter: CompletableDeferred<Unit>? = null
    var preferred = SpeechLanguage.English
    val next = Channel<suspend () -> Heard>(Channel.UNLIMITED)
    val listens = mutableListOf<Pair<SpeechLanguage, Boolean>>()
    private val agreed = mutableSetOf<SpeechLanguage>()

    /** How many listens run at once. */
    var open = 0

    override val hearing = MutableStateFlow("")

    override suspend fun onDeviceLanguages() = can.heard

    override suspend fun languages(): VoiceLanguages {
        canAfter?.await()
        return can
    }

    override fun preferredLanguage() = preferred

    override fun rememberLanguage(language: SpeechLanguage) {
        preferred = language
    }

    override fun agreedOnline(language: SpeechLanguage) = language in agreed

    override fun agreeOnline(language: SpeechLanguage) {
        agreed += language
    }

    fun forgetAgreed() = agreed.clear()

    override var hearsAtOnce = false
    var allOnline: Boolean? = null
    val allListens = mutableListOf<Set<SpeechLanguage>>()

    override fun onlineForAll() = allOnline

    override fun rememberOnlineForAll(agreed: Boolean) {
        allOnline = agreed
    }

    /** For a test to say when the sentence is over. */
    var onSaid: () -> Unit = {}

    var all = true

    override fun choseAll() = all

    override fun rememberAll(chosen: Boolean) {
        all = chosen
    }

    val expectedShort = mutableListOf<Boolean>()
    var isResting = false

    override fun rest() {
        isResting = true
    }

    override suspend fun listenInAll(phone: VoiceLanguages, expectsShort: Boolean, onSaid: () -> Unit): Heard {
        this.onSaid = onSaid
        expectedShort += expectsShort
        isResting = false
        allListens += phone.heard + phone.online
        return heardNext()
    }

    override suspend fun listen(language: SpeechLanguage) = listen(language, online = false)

    override suspend fun listenOnline(language: SpeechLanguage) = listen(language, online = true)

    private suspend fun listen(language: SpeechLanguage, online: Boolean): Heard {
        listens += language to online
        return heardNext()
    }

    private suspend fun heardNext(): Heard {
        open++
        try {
            return next.receive()()
        } finally {
            open--
        }
    }

    var stops = 0
    var isHeld = false

    override fun hold(isHeld: Boolean) {
        this.isHeld = isHeld
    }

    override fun stop() {
        stops++
        next.trySend { Heard.Nothing }
    }
}

/** Ready, and never finds anything to do. */
private class CountedModel(private val none: LanguageModelPort = UnavailableLanguageModel()) : LanguageModelPort by none {
    val asked = mutableListOf<String>()
    override val state = MutableStateFlow<ModelState>(ModelState.Ready(sizeBytes = 1))

    override suspend fun call(text: String, tools: List<AgentTool>, feedback: String?): ModelReply? {
        asked += text
        return null
    }
}

private class HeardVoice : SpeechOutput {
    val said = mutableListOf<String>()
    var talking = 0

    /** Set, each answer goes on until this is done. */
    var until: CompletableDeferred<Unit>? = null

    override suspend fun say(text: String, language: SpeechLanguage) {
        said += text
        talking++
        try {
            until?.await()
        } finally {
            talking--
        }
    }
}

/** A [FakeLedger] that can be written to, and can fail to. */
private class TalkLedger(rows: List<Transaction>, private val held: FakeLedger = FakeLedger(rows)) : LedgerRepository by held {
    val deletes = mutableListOf<String>()
    var full = false

    /** How many more rows fit. */
    var room = Int.MAX_VALUE
    private var added = 0

    fun rows(): List<Transaction> = (held.allTransactions.value as LedgerSnapshot.Rows).transactions

    fun row(id: String): Transaction? = rows().firstOrNull { it.id == id }

    fun rewrite(rows: List<Transaction>) = held.rewrite(rows)

    /** The one row that cannot be taken out. */
    var stuck: String? = null

    override suspend fun delete(transactionId: String) {
        check(transactionId != stuck) { "disk full" }
        deletes += transactionId
        held.delete(transactionId)
    }

    override suspend fun record(draft: TransactionDraft): String {
        check(!full && added < room) { "disk full" }
        val id = "new${++added}"
        held.rewrite(
            rows() + Transaction(
                id = id,
                occurredAtEpochMillis = draft.occurredAtEpochMillis ?: Instant.parse("2026-12-27T05:00:00Z").toEpochMilliseconds(),
                amount = draft.amount,
                direction = draft.direction,
                categoryId = draft.categoryId,
                counterparty = null,
                source = draft.source,
                memo = draft.memo,
            ),
        )
        return id
    }
}
