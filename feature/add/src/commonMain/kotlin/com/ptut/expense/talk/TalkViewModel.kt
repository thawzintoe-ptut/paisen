package com.ptut.expense.talk

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ptut.expense.add.words
import com.ptut.expense.agent.AgentInbox
import com.ptut.expense.agent.Heard
import com.ptut.expense.agent.HeardIn
import com.ptut.expense.agent.ProposedAction
import com.ptut.expense.agent.ReadCall
import com.ptut.expense.agent.ShortAnswer
import com.ptut.expense.agent.SpeechInput
import com.ptut.expense.agent.SpeechLanguage
import com.ptut.expense.agent.SpeechOutput
import com.ptut.expense.agent.VoiceLanguages
import com.ptut.expense.domain.Category
import com.ptut.expense.domain.Home
import com.ptut.expense.domain.HomeTime
import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.Separators
import com.ptut.expense.domain.SubCategory
import com.ptut.expense.domain.TransactionDraft
import com.ptut.expense.domain.agent.AnswerQuickAddQuestionUseCase
import com.ptut.expense.domain.agent.FindSavedRowUseCase
import com.ptut.expense.domain.agent.ReadSentence
import com.ptut.expense.domain.agent.ReadTalkUseCase
import com.ptut.expense.domain.agent.SavedRow
import com.ptut.expense.domain.agent.SpokenUndo
import com.ptut.expense.domain.agent.TalkReading
import com.ptut.expense.domain.agent.UndoSpokenExpenseUseCase
import com.ptut.expense.domain.agent.Unfinished
import com.ptut.expense.domain.agent.isWhole
import com.ptut.expense.domain.agent.over
import com.ptut.expense.domain.asEdit
import com.ptut.expense.domain.dateIn
import com.ptut.expense.domain.dayLabel
import com.ptut.expense.domain.filedUnder
import com.ptut.expense.domain.formatCompact
import com.ptut.expense.domain.ledger.DeleteTransactionUseCase
import com.ptut.expense.domain.ledger.EditTransactionUseCase
import com.ptut.expense.domain.ledger.RecordTransactionUseCase
import com.ptut.expense.domain.ledger.UndoDeleteTransactionUseCase
import com.ptut.expense.domain.plainDigits
import com.ptut.expense.domain.runSuspendCatching
import com.ptut.expense.domain.spokenCompact
import com.ptut.expense.domain.usage.UsageEvent
import com.ptut.expense.domain.usage.UsageKey
import com.ptut.expense.domain.usage.UsageLog
import com.ptut.expense.domain.usage.UsageReason
import com.ptut.expense.domain.usage.UsageSource
import com.ptut.expense.locale.AppText
import com.ptut.expense.locale.TalkCopy
import com.ptut.expense.ui.Haptics
import com.ptut.expense.ui.ScreenReader
import com.ptut.expense.ui.inTableLanguage
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/**
 * The panel the widget and the tile open over the home screen: it listens, answers and listens again, and waits for a
 * tap once it did not understand. A clear new expense is saved at once. A change or a delete waits for a yes, said or tapped, and each one can be undone.
 */
class TalkViewModel(
    private val speech: SpeechInput,
    private val voice: SpeechOutput,
    private val read: ReadTalkUseCase,
    private val answerQuestion: AnswerQuickAddQuestionUseCase,
    private val findRow: FindSavedRowUseCase,
    private val recordTransaction: RecordTransactionUseCase,
    private val undoRecord: UndoSpokenExpenseUseCase,
    private val editTransaction: EditTransactionUseCase,
    private val deleteTransaction: DeleteTransactionUseCase,
    private val undoDelete: UndoDeleteTransactionUseCase,
    private val categories: () -> List<Category>,
    private val subCategories: () -> List<SubCategory>,
    private val haptics: Haptics = Haptics(),
    private val usageLog: UsageLog = UsageLog.None,
    private val screenReader: ScreenReader = ScreenReader { false },
    private val now: () -> Instant = Clock.System::now,
) : ViewModel() {

    /** What the last question was about. */
    private sealed interface Waiting {
        data class Online(val language: SpeechLanguage) : Waiting
        data object OnlineForAll : Waiting
        data class HalfRow(val row: ProposedAction.AddTransaction, val said: String) : Waiting
        data class NewValue(val transactionId: String) : Waiting
        data class Choice(val choices: List<ProposedAction.AboutSaved>) : Waiting
        data class ToSave(val row: ProposedAction.AddTransaction) : Waiting

        /** [ToSave] after "Change": what is wrong with the row is still to be said. */
        data class ToFix(val row: ProposedAction.AddTransaction) : Waiting
        data class ToSaveAll(val rows: List<ProposedAction.AddTransaction>) : Waiting
        data class ToChange(val change: ProposedAction.EditTransaction) : Waiting
        data class ToDelete(val transactionId: String) : Waiting
        data class ToOpen(val action: ProposedAction) : Waiting

        /** The voice did not work: only typing in the app is left. */
        data object ToType : Waiting
    }

    private val state = MutableStateFlow(TalkUiState(language = speech.preferredLanguage()))
    val uiState: StateFlow<TalkUiState> = state.asStateFlow()

    /** Null until the phone's speech service has said what it can hear. */
    private var phoneHears: VoiceLanguages? = null
    private var waiting: Waiting? = null

    /** New expenses whose question gave way to another. Each is asked about again once nothing else is. */
    private var setAside: List<Waiting> = emptyList()

    /** One of them asked about again right after something was done here: "undo" is then about what was done. */
    private var askedAfter: Waiting? = null

    /** Whether something was done here since the person last said anything or tapped No. */
    private var isJustDone = false

    /** The languages the last request was understood in. Empty when only one was listened for. */
    private var askedIn: Set<SpeechLanguage> = emptySet()

    /** Undoes the last thing done here. */
    private var takeBack: (suspend () -> SpokenUndo)? = null

    /** The one thing going on: a tap ends it and starts the next. */
    private var turn: Job? = null
    private var missed = false
    private var stopAsked = false

    private enum class Touch { OpensTheMic, OnAnOpenMic }

    /** What the finger on the mic did, until it lifts or the sentence is over. */
    private var touch: Touch? = null

    /** For the ring around the mic. Apart from [uiState], as it changes twenty times a second. */
    val loudness: StateFlow<Float> = speech.loudness

    init {
        // Before the first listen it still holds the last words of an earlier one.
        viewModelScope.launch { speech.hearing.collect { words -> state.update { if (it.phase == TalkPhase.Listening) it.copy(hearing = words) else it } } }
    }

    /** Once per panel: a turned phone draws it again and must not start over. */
    fun start() {
        if (turn == null) next { listenOn() }
    }

    /** The mic: ends the sentence being said, cuts an answer short, or starts to listen again. */
    fun talk() {
        if (state.value.phase == TalkPhase.Listening) {
            stopAsked = true
            speech.stop()
        } else {
            listenNow()
        }
    }

    /** The person is about to speak, so a question to come back to is only shown. */
    private fun listenNow() = next {
        askAgain()
        listen()
    }

    /** Listens in one language, or in all of them for null, now and the next time the panel opens. */
    fun speak(language: SpeechLanguage?) {
        if (language == state.value.language) return
        language?.let(speech::rememberLanguage)
        if (state.value.offersAll) speech.rememberAll(language == null)
        if (waiting is Waiting.Online || waiting == Waiting.OnlineForAll) forget()
        state.update { it.copy(language = language) }
        next { listenOn() }
    }

    fun agree() {
        val asked = waiting ?: return
        // Before the turn starts, so a second tap finds nothing to agree to.
        forget()
        next {
            agreeTo(asked)
            listenOn()
        }
    }

    fun decline() {
        val asked = waiting ?: return
        forget()
        if (asked is Waiting.Online || asked == Waiting.OnlineForAll) {
            if (asked == Waiting.OnlineForAll) {
                speech.rememberOnlineForAll(false)
                state.update { it.copy(language = speech.preferredLanguage()) }
            }
            return next {
                askAgain()?.let { aloud(it) }
                pause()
            }
        }
        isJustDone = false
        next {
            say(plain { nothingChanged })
            listenOn()
        }
    }

    /** The other answer to "Save it?": the next words, or the app, put right what is wrong. */
    fun correct() {
        val asked = waiting as? Waiting.ToSave ?: return
        // Before the turn starts, so a tap on "Open PaiSeN" right after it finds the row.
        val question = askWhatIsWrong(asked)
        next {
            aloud(question)
            listenOn()
        }
    }

    private fun askWhatIsWrong(asked: Waiting.ToSave): TalkWords {
        countMissed(UsageReason.Corrected)
        return askFor(Waiting.ToFix(asked.row), plain { changeToWhat })
    }

    /** A finger on the mic. It listens from here on, since people speak as they press; [hold] or [letGo] says which touch it was. */
    fun press() {
        touch = if (state.value.phase == TalkPhase.Listening) Touch.OnAnOpenMic else Touch.OpensTheMic
        speech.hold(true)
        if (touch == Touch.OpensTheMic) listenNow()
    }

    /** The finger stayed, so this is no tap: the sentence ends when it lifts, whatever the pauses. */
    fun hold() {
        if (touch != null) state.update { it.copy(isHeld = true) }
    }

    /** After a hold the sentence is over. After a tap it is over only where the mic was open before. */
    fun letGo() {
        val ends = state.value.isHeld || touch == Touch.OnAnOpenMic
        endTouch()
        if (ends && state.value.phase == TalkPhase.Listening) talk()
    }

    /** The finger slid off the mic, or tapped Cancel: what was said goes unread, and a question asked before stays. */
    fun cancelHold() {
        val drops = state.value.isHeld || touch == Touch.OpensTheMic
        endTouch()
        if (!drops) return
        turn?.cancel()
        pause()
    }

    private fun endTouch() {
        touch = null
        speech.hold(false)
        state.update { it.copy(isHeld = false) }
    }

    fun pick(transactionId: String) {
        val choice = (waiting as? Waiting.Choice)?.choices?.firstOrNull { it.rowId == transactionId } ?: return
        next {
            askAbout(choice)
            listenOn()
        }
    }

    fun undo() {
        if (takeBack == null) return
        next {
            undoLast()
            listenOn()
        }
    }

    /** Leaves a half-read expense for the Add sheet to finish, or opens an empty one to type in. */
    fun openApp() {
        when (val asked = waiting) {
            is Waiting.HalfRow -> open(asked.row)
            is Waiting.ToFix -> open(asked.row)
            is Waiting.NewValue -> open(ProposedAction.EditTransaction(asked.transactionId))
            Waiting.ToType -> open(ProposedAction.AddTransaction())
            else -> end(TalkEnd.OpenApp)
        }
    }

    fun close() = end(TalkEnd.Close)

    /** What the person walked away from before it was saved. Nothing once they closed the panel themselves. */
    fun unsaved(): List<ProposedAction.AddTransaction> = when (state.value.end) {
        null -> setAside + listOfNotNull(waiting)

        // What was asked last went to the app.
        TalkEnd.OpenApp -> setAside

        TalkEnd.Close -> emptyList()
    }.flatMap { it.newRows() }

    private fun Waiting.newRows(): List<ProposedAction.AddTransaction> = when (this) {
        is Waiting.HalfRow -> listOf(row)
        is Waiting.ToSave -> listOf(row)
        is Waiting.ToFix -> listOf(row)
        is Waiting.ToSaveAll -> rows
        else -> emptyList()
    }

    /** Another request takes the place of the open question, but never of a new expense in it. One [saidAgain] in full is the same one. */
    private fun keep(asked: Waiting?, saidAgain: List<ProposedAction.AddTransaction> = emptyList()) {
        val left = asked?.newRows().orEmpty().filterNot { row -> saidAgain.any(row::isSameAs) }
        setAside += when {
            left.isEmpty() -> return
            asked !is Waiting.ToSaveAll -> listOfNotNull(asked)
            left.size == 1 -> listOf(Waiting.ToSave(left.single()))
            else -> listOf(Waiting.ToSaveAll(left))
        }
    }

    /** Back to a new expense another request came between, by its name: "How much?" alone could be about either. */
    private fun askAgain(): TalkWords? {
        if (waiting != null || state.value.end != null) return null
        val kept = setAside.lastOrNull() ?: return null
        setAside = setAside.dropLast(1)
        askedAfter = kept.takeIf { isJustDone }
        return when (kept) {
            is Waiting.HalfRow -> askFor(kept, kept.row.named { if (kept.row.amount == null) howMuch else whatFor })
            is Waiting.ToFix -> askFor(kept, kept.row.named { changeToWhat })
            is Waiting.ToSave -> askToSave(kept)
            is Waiting.ToSaveAll -> askAboutAll(kept)
            else -> null
        }
    }

    private fun ProposedAction.AddTransaction.named(words: TalkCopy.() -> String) = inBoth { money ->
        listOfNotNull(memo ?: categoryOf(this)?.name ?: amount?.let(money), AppText.copy.talk.words()).joinToString(Separators.DOT)
    }

    /** [unsaved], for the app to keep, as the person goes to it or to another app. */
    fun leave(): List<ProposedAction.AddTransaction> = unsaved().also {
        if (it.isNotEmpty()) countMissed(UsageReason.LeftUnsaved)
        setAside = emptyList()
    }

    override fun onCleared() {
        // The mic outlives the panel, and would wait for a finger that is gone.
        speech.hold(false)
        speech.rest()
        voice.close()
    }

    private fun next(block: suspend () -> Unit) {
        if (state.value.end != null) return
        turn?.cancel()
        // The mic closed with the turn.
        state.update { it.copy(phase = TalkPhase.Busy, hearing = "") }
        turn = viewModelScope.launch { block() }
    }

    private fun end(how: TalkEnd) {
        if (how == TalkEnd.Close && unsaved().isNotEmpty()) countMissed(UsageReason.LeftUnsaved)
        turn?.cancel()
        endTouch()
        speech.rest()
        state.update { it.copy(phase = TalkPhase.Paused, end = how) }
    }

    /** Listens by itself, but not over a screen reader: the mic would take the answer it reads for a new expense. */
    private suspend fun listenOn() {
        if (!screenReader.isOn()) return listen()
        if (phoneHears == null) whatThePhoneHears()
        askAgain()?.let { aloud(it) }
        pause()
    }

    /** One sentence after another, until it is stopped, nobody speaks, or it needs the person's tap. */
    private suspend fun listen() {
        if (waiting == Waiting.ToType) forget()
        val phone = phoneHears ?: whatThePhoneHears()
        while (state.value.end == null) {
            val language = state.value.language
            if (language == null && !speech.hearsAtOnce) return hearOne()
            if (!mayListen(language, phone)) return
            askAgain()?.let { aloud(it) }
            stopAsked = false
            missed = false
            val from = now()
            var isSaid = false
            state.update { it.copy(phase = TalkPhase.Listening) }
            val heard = when (language) {
                null -> speech.listenInAll(phone, expectsShort = waiting?.isYesOrNo() == true) {
                    isSaid = true
                    endTouch()
                    state.update { it.copy(phase = TalkPhase.Reading) }
                }

                in phone.heard -> speech.listen(language)

                else -> speech.listenOnline(language)
            }
            endTouch()
            // Only one language at a time shows its words so far. With all of them, these are left from an earlier listen.
            val spoke = isSaid || heard is Heard.Words || (language != null && speech.hearing.value.isNotEmpty())
            state.update { it.copy(phase = TalkPhase.Busy, hearing = "") }
            when (heard) {
                is Heard.Words -> answer(heard, language ?: speech.preferredLanguage())

                Heard.Nothing -> when {
                    language == null && !speech.hearsAtOnce -> continue

                    spoke -> {
                        countMissed(UsageReason.NotHeard)
                        miss { didNotCatch }
                    }

                    stopAsked -> return pause()

                    else -> return closeAfterQuiet(from)
                }

                Heard.NoPermission -> {
                    countMissed(UsageReason.NoMicrophone)
                    return pause(AppText.copy.add.allowMicrophone)
                }

                is Heard.Failed -> {
                    countMissed(UsageReason.SpeechFailed)
                    return pause(heard.reason)
                }
            }
            // Listening again would only say it again, and a room full of talk would keep the mic open.
            if (missed || screenReader.isOn()) {
                askAgain()?.let { aloud(it) }
                return pause()
            }
        }
    }

    /**
     * The mic stays off: some services give up within a second, and each restart beeps. A tap ends the wait. With a
     * question open it does not close: "taxi" would be lost while the person pays for it.
     */
    private suspend fun closeAfterQuiet(from: Instant) {
        pause()
        if (waiting != null) return
        delay(CLOSES_AFTER - (now() - from))
        end(TalkEnd.Close)
    }

    private suspend fun whatThePhoneHears(): VoiceLanguages = speech.languages().also { hears ->
        phoneHears = hears
        val languages = SpeechLanguage.entries.filter { it in hears.heard || it in hears.online }
        val all = speech.hearsAtOnce && languages.size > 1
        // Chose one, or said no to sending every sentence.
        val one = !all || !speech.choseAll() || (languages.needOnline(hears) && speech.onlineForAll() == false)
        state.update { it.copy(languages = languages, offersAll = all, language = if (one) it.language else null) }
    }

    /** The speech service would not read a recording, so it hears one language at a time. */
    private suspend fun hearOne() {
        state.update { it.copy(offersAll = false, language = speech.preferredLanguage()) }
        say(plain { oneAtATime }, keepsQuestion = true)
        pause()
    }

    /** Asks or explains, and says no, where the mic may not open yet. Null is every language. */
    private fun mayListen(language: SpeechLanguage?, phone: VoiceLanguages): Boolean {
        val text = AppText.copy
        when {
            language == null ->
                if (state.value.languages.needOnline(phone) && speech.onlineForAll() != true) askToGoOnline(Waiting.OnlineForAll, text.talk.onlineForAll) else return true

            language !in state.value.languages -> pause(language.unavailableNote)

            language !in phone.heard && !speech.agreedOnline(language) -> askToGoOnline(Waiting.Online(language), text.add.voiceOnline(language.fullName))

            else -> return true
        }
        return false
    }

    private fun List<SpeechLanguage>.needOnline(phone: VoiceLanguages) = any { it !in phone.heard }

    private fun askToGoOnline(about: Waiting, words: String) {
        keep(waiting)
        ask(about, TalkWords(words), TalkQuestion(answers = TalkAnswers.YesNo, yes = AppText.copy.add.listenOnline, no = AppText.copy.common.cancel, hint = AppText.copy.talk.sayYesOrNo))
        pause()
    }

    /** A question asked before stays, whatever is wrong with the mic: a tap still answers it. */
    private fun pause(why: String? = null) {
        endTouch()
        speech.rest()
        why?.let { if (waiting == null) ask(Waiting.ToType, TalkWords(it), TalkQuestion(answers = TalkAnswers.Say)) else show(TalkWords(it)) }
        state.update { it.copy(phase = TalkPhase.Paused) }
    }

    private suspend fun answer(heard: Heard.Words, language: SpeechLanguage) {
        val asked = waiting
        isJustDone = false
        state.update { it.copy(lines = it.lines + TalkLine(said = heard.text)) }
        val inEach = heard.inEach.ifEmpty { listOf(HeardIn(language, heard.text, others = heard.others)) }
        val short = shortAnswer(inEach, asked)
        // A second guess may start a new expense, but not in place of an answer.
        val mayGuess = asked !is Waiting.Choice && asked?.isYesOrNo() != true
        val requests = inEach.filter { ShortAnswer.of(it.text)?.answers(asked) != true }.map { if (mayGuess) it else it.copy(others = emptyList()) }
        val best = if (requests.isEmpty()) null else runSuspendCatching { read.best(requests, asked?.unfinished(), asked?.about()) }.getOrElse { ReadSentence(requests.first().text, TalkReading.NotRead) }
        // Heard in several languages, a whole request is no chance match, as a lone "yes" may be.
        if (best != null && (short == null || best.reading.isWhole)) {
            nowSaid(best.said)
            if (best.reading.isWhole) askedIn = heard.inEach.filter { it.text == best.said }.map { it.language }.toSet()
            // "No, 70" may sound like fuel for 70 in another language, and nobody would be asked.
            val reading = best.reading.let { if (short == ShortAnswer.No && it is TalkReading.Add) it.copy(clear = false) else it }
            return answer(reading, asked, heard.unheard)
        }
        if (short == null) return notUnderstood(asked)
        if (short == ShortAnswer.No) {
            corrected(inEach, asked)?.let { (said, reading) ->
                nowSaid(said)
                countMissed(UsageReason.Corrected)
                return answer(reading, asked, heard.unheard, corrects = true)
            }
            // Which of them is wrong it does not say, and a plain no would drop the right one too.
            if (asked is Waiting.ToSaveAll && inEach.any { ShortAnswer.afterNo(it.text)?.any(Char::isDigit) == true }) return notUnderstood(asked)
        }
        nowSaid(inEach.first { ShortAnswer.of(it.text) == short }.text)
        when (short) {
            ShortAnswer.Stop -> end(TalkEnd.Close)

            ShortAnswer.Undo -> if (asked == null || asked === askedAfter) undoLast() else say(plain { nothingChanged })

            ShortAnswer.No -> say(plain { nothingChanged })

            else -> {
                forget()
                asked?.let { agreeTo(it) }
            }
        }
    }

    /** "No, 70", in the first language that made sense of it. */
    private suspend fun corrected(inEach: List<HeardIn>, asked: Waiting?): ReadSentence? {
        val wrong = when (asked) {
            is Waiting.HalfRow -> Unfinished.WrongRow(asked.row)
            is Waiting.ToSave, is Waiting.ToFix, is Waiting.ToChange, is Waiting.ToSaveAll -> asked.about()
            else -> null
        }
        if (wrong == null) return null
        return inEach.firstNotNullOfOrNull { heard ->
            val said = ShortAnswer.afterNo(heard.text) ?: return@firstNotNullOfOrNull null
            runSuspendCatching { read.corrected(said, wrong) }.getOrNull()?.let { ReadSentence(heard.text, it) }
        }
    }

    /** The one that changes least, when languages differ: a no before anything, a yes last and never out of a long sentence. */
    private fun shortAnswer(inEach: List<HeardIn>, asked: Waiting?): ShortAnswer? {
        val answers = inEach.mapNotNull { heard -> ShortAnswer.of(heard.text)?.takeIf { it.answers(asked) }?.let { heard.language to it } }
        return listOf(ShortAnswer.No, ShortAnswer.Stop, ShortAnswer.Undo).firstOrNull { answer -> answers.any { it.second == answer } }
            ?: answers.firstOrNull { (language, _) -> asked?.changesSaved() != true || askedIn.isEmpty() || language in askedIn }?.second
                ?.takeIf { inEach.all { it.text.length <= LONGEST_YES } }
    }

    /** A yes to these must be in the language of the request: ใช่, yes, is also how Thai hears an English "chai". */
    private fun Waiting.changesSaved() = this is Waiting.ToChange || this is Waiting.ToDelete

    /** Whether it means anything now: "yes" does only to a question. */
    private fun ShortAnswer.answers(asked: Waiting?): Boolean = when (this) {
        ShortAnswer.Stop, ShortAnswer.Undo -> true
        ShortAnswer.No -> asked != null
        else -> asked != null && agreesTo(asked)
    }

    private fun nowSaid(words: String) = state.update { it.copy(lines = it.lines.dropLast(1) + it.lines.last().copy(said = words)) }

    private fun ShortAnswer.agreesTo(asked: Waiting): Boolean = when (asked) {
        is Waiting.ToSave, is Waiting.ToSaveAll -> this == ShortAnswer.Yes || this == ShortAnswer.Save
        is Waiting.ToChange -> this == ShortAnswer.Yes || this == ShortAnswer.Change
        is Waiting.ToDelete -> this == ShortAnswer.Yes || this == ShortAnswer.Delete
        is Waiting.ToOpen -> this == ShortAnswer.Yes
        is Waiting.Online, Waiting.OnlineForAll, is Waiting.HalfRow, is Waiting.ToFix, is Waiting.NewValue, is Waiting.Choice, Waiting.ToType -> false
    }

    private fun Waiting.unfinished(): Unfinished? = when (this) {
        is Waiting.HalfRow -> Unfinished.NewRow(row, said)
        is Waiting.ToFix -> Unfinished.WrongRow(row)
        is Waiting.NewValue -> Unfinished.NewValue(transactionId)
        else -> null
    }

    /** What "it" is while this is asked. */
    private fun Waiting.about(): Unfinished? = when (this) {
        is Waiting.HalfRow, is Waiting.ToFix, is Waiting.NewValue -> unfinished()
        is Waiting.ToSave -> Unfinished.WrongRow(row)
        is Waiting.ToSaveAll -> Unfinished.WrongRows(rows)
        is Waiting.ToChange -> Unfinished.WrongChange(change)
        is Waiting.ToDelete -> Unfinished.NewValue(transactionId)
        is Waiting.ToOpen -> (action as? ProposedAction.AboutSaved)?.rowId?.let(Unfinished::NewValue)
        is Waiting.Choice -> Unfinished.SomeSaved
        is Waiting.Online, Waiting.OnlineForAll, Waiting.ToType -> null
    }

    /** [corrects], it takes the place of the row [asked] about, as every answer to "What should it be?" does. */
    private suspend fun answer(reading: TalkReading, asked: Waiting?, unheard: String?, corrects: Boolean = false) {
        val open = asked.takeUnless { corrects || (asked is Waiting.ToFix && reading is TalkReading.Several) }
        when (reading) {
            is TalkReading.Add -> when {
                asked is Waiting.Choice && reading.row.categoryId == null -> chooseByAmount(asked, reading.row.amount)

                // "85" does not answer "Delete it?", and is no request of its own.
                asked?.isYesOrNo() == true && !reading.isWhole -> notUnderstood(asked)

                else -> {
                    if (!reading.isAnswer) keep(open, saidAgain = listOf(reading.row))
                    add(reading)
                }
            }

            is TalkReading.Several -> {
                keep(open, saidAgain = reading.rows)
                aloud(askAboutAll(Waiting.ToSaveAll(reading.rows)) ?: return notFound())
            }

            is TalkReading.Saved -> {
                keep(open)
                offer(reading.choices)
            }

            is TalkReading.Question -> {
                keep(open)
                answer(reading.call)
            }

            is TalkReading.Elsewhere -> {
                keep(open)
                open(reading.action)
            }

            TalkReading.ChangeNew -> if (asked is Waiting.ToSave) aloud(askWhatIsWrong(asked)) else notUnderstood(asked)

            TalkReading.DropNew -> say(plain { nothingChanged })

            TalkReading.NotRead -> {
                if (unheard == null) return notUnderstood(asked)
                countMissed(UsageReason.SpeechFailed)
                miss(TalkWords(unheard))
            }
        }
    }

    private fun Waiting.isYesOrNo() =
        this is Waiting.ToSave || this is Waiting.ToSaveAll || this is Waiting.ToChange || this is Waiting.ToDelete || this is Waiting.ToOpen

    /** What to say instead of something it could not use. */
    private fun Waiting?.hint(): TalkCopy.() -> String = when {
        this is Waiting.ToSave -> ({ sayYesOrFix(row.otherAmount()) })
        this?.isYesOrNo() == true -> ({ sayYesOrNo })
        else -> ({ notUnderstood })
    }

    /** An example that repeats the row's own amount would correct nothing. */
    private fun ProposedAction.AddTransaction.otherAmount(): Int =
        if (amount?.plainDigits()?.substringBefore('.') == "$EXAMPLE") EXAMPLE + 10 else EXAMPLE

    private fun categoryOf(row: ProposedAction.AddTransaction) = categories().firstOrNull { it.id == row.categoryId }

    private suspend fun notUnderstood(asked: Waiting?) {
        countMissed(UsageReason.NotUnderstood)
        miss(asked.hint())
    }

    /** Only that it went wrong, and how: never the words. */
    private fun countMissed(how: UsageReason) = usageLog.log(UsageEvent.VoiceMissed, mapOf(UsageKey.Reason to how))

    /** A question asked before stays: the next words may still answer it. */
    private suspend fun miss(words: TalkCopy.() -> String) = miss(plain(words))

    private suspend fun miss(words: TalkWords) {
        missed = true
        say(words, keepsQuestion = true)
    }

    private suspend fun add(reading: TalkReading.Add) {
        val category = categoryOf(reading.row)
        val amount = reading.row.amount
        when {
            amount == null -> aloud(askFor(Waiting.HalfRow(reading.row, reading.said), plain { if (reading.inOtherMoney) howMuchIn(Home.money.code) else howMuch }))
            category == null -> aloud(askFor(Waiting.HalfRow(reading.row, reading.said), plain { whatFor }))
            reading.clear -> save(reading.row)
            else -> aloud(askToSave(Waiting.ToSave(reading.row)) ?: return notFound())
        }
    }

    private fun askToSave(about: Waiting.ToSave): TalkWords? {
        val category = categoryOf(about.row) ?: return null
        return askYesNo(about, rows().unsaved(about.row, category), about.row.amount ?: return null) { saveIt }
    }

    private fun askAboutAll(about: Waiting.ToSaveAll): TalkWords? {
        val shown = about.rows.map { row -> rows().unsaved(row, categoryOf(row) ?: return null) to (row.amount ?: return null) }
        return askYesNo(about, shown) { saveAll(about.rows.size) }
    }

    private suspend fun offer(choices: List<ProposedAction.AboutSaved>) {
        when (choices.size) {
            0 -> notFound()

            1 -> askAbout(choices.single())

            else -> {
                val names = rows()
                val shown = choices.mapNotNull { choice -> choice.rowId?.let { findRow(it) } }.take(SHOWN).map { names.row(it.row) }
                val words = plain { whichOne }
                ask(Waiting.Choice(choices), words, TalkQuestion(shown, TalkAnswers.Pick))
                aloud(words)
            }
        }
    }

    private suspend fun chooseByAmount(asked: Waiting.Choice, amount: Satang?) =
        offer(asked.choices.filter { choice -> choice.rowId?.let { findRow(it) }?.row?.amount == amount })

    private suspend fun askAbout(choice: ProposedAction.AboutSaved) {
        val saved = choice.rowId?.let { findRow(it) } ?: return notFound()
        // Others see their copy of it, and only the app asks about that.
        if (saved.isShared) return aloud(askYesNo(Waiting.ToOpen(choice), rows().row(saved.row), saved.row.amount) { inGroup })
        when (choice) {
            is ProposedAction.DeleteTransaction -> aloud(askYesNo(Waiting.ToDelete(choice.transactionId), rows().row(saved.row), saved.row.amount) { deleteIt })
            is ProposedAction.EditTransaction -> askAboutChange(choice, saved)
            is ProposedAction.FindInHistory -> open(choice)
        }
    }

    private suspend fun askAboutChange(change: ProposedAction.EditTransaction, saved: SavedRow) {
        val after = change.over(saved.row)
        when {
            change == ProposedAction.EditTransaction(change.transactionId) -> aloud(askFor(Waiting.NewValue(change.transactionId), plain { changeToWhat }))
            after.asEdit() == saved.row.asEdit() -> say(plain { sameAlready })
            else -> aloud(askYesNo(Waiting.ToChange(change), rows().changed(saved.row, after), after.amount) { changeIt })
        }
    }

    private suspend fun notFound() = say(plain { notFound })

    private suspend fun answer(call: ReadCall) {
        val answer = answerQuestion(call)?.getOrNull() ?: return say(TalkWords(AppText.copy.common.notDone))
        say(inBoth { money -> answer.words(money) })
    }

    private suspend fun agreeTo(asked: Waiting) {
        when (asked) {
            is Waiting.Online -> speech.agreeOnline(asked.language)
            Waiting.OnlineForAll -> speech.rememberOnlineForAll(true)
            is Waiting.ToSave -> save(asked.row)
            is Waiting.ToSaveAll -> saveAll(asked.rows)
            is Waiting.ToChange -> change(asked.change)
            is Waiting.ToDelete -> delete(asked.transactionId)
            is Waiting.ToOpen -> open(asked.action)
            is Waiting.HalfRow, is Waiting.ToFix, is Waiting.NewValue, is Waiting.Choice, Waiting.ToType -> Unit
        }
    }

    private suspend fun save(row: ProposedAction.AddTransaction) = write {
        val category = categoryOf(row) ?: return@write null
        val draft = row.draft() ?: return@write null
        val id = recordTransaction(draft)
        countAdded()
        Done(inBoth { money -> listOfNotNull(AppText.copy.add.saved(money(draft.amount), category.name), row.day()).joinToString(Separators.DOT) }) {
            undoRecord(id)
        }
    }

    /** All or none: one saved alone would be easy to miss, and to say again. */
    private suspend fun saveAll(rows: List<ProposedAction.AddTransaction>) = write {
        val drafts = rows.map { it.draft() ?: return@write null }
        val saved = mutableListOf<String>()
        runSuspendCatching { drafts.forEach { saved += recordTransaction(it) } }.onFailure { failed ->
            saved.forEach { undoRecord(it) }
            throw failed
        }
        saved.forEach { _ -> countAdded() }
        val total = Satang.ofMinorUnits(drafts.sumOf { it.amount.toMinorUnits() })
        val day = rows.map { it.day() }.distinct().singleOrNull()
        Done(inBoth { money -> listOfNotNull(AppText.copy.talk.savedAll(rows.size, money(total)), day).joinToString(Separators.DOT) }) {
            undoRecord(saved)
        }
    }

    private fun countAdded() = usageLog.log(UsageEvent.ExpenseAdded, mapOf(UsageKey.Source to UsageSource.Tile))

    private fun ProposedAction.AddTransaction.day(): String? = occurredAtEpochMillis?.dateIn(HomeTime)?.dayLabel()

    private fun ProposedAction.AddTransaction.draft(): TransactionDraft? {
        val category = categoryOf(this) ?: return null
        return TransactionDraft(
            amount = amount ?: return null,
            direction = direction.filedUnder(category),
            categoryId = category.id,
            subCategoryId = subCategoryId,
            occurredAtEpochMillis = occurredAtEpochMillis,
            memo = memo,
        )
    }

    private suspend fun change(change: ProposedAction.EditTransaction) = write {
        // Read again: the row may have changed since the question.
        val before = findRow(change.transactionId)?.takeUnless { it.isShared }?.row ?: return@write null
        val after = change.over(before)
        editTransaction(before, after.asEdit(), categories().map { it.inTableLanguage() })
        val name = rows().name(after)
        Done(inBoth { money -> AppText.copy.talk.changed(name, money(after.amount)) }) {
            val current = findRow(before.id)?.takeUnless { it.isShared }?.row?.takeIf { it.asEdit() == after.asEdit() }
            current?.let { editTransaction(it, before.asEdit(), categories().map { each -> each.inTableLanguage() }) }
            if (current == null) SpokenUndo.Changed else SpokenUndo.Removed
        }
    }

    private suspend fun delete(transactionId: String) = write {
        val row = findRow(transactionId)?.takeUnless { it.isShared }?.row ?: return@write null
        val receipt = deleteTransaction(row, alsoRemoveShared = false)
        val name = rows().name(row)
        Done(inBoth { money -> listOf(AppText.copy.record.deleted(name), money(row.amount)).joinToString(Separators.DOT) }) {
            undoDelete(receipt)
            SpokenUndo.Removed
        }
    }

    private class Done(val words: TalkWords, val undo: suspend () -> SpokenUndo)

    /** A tap must not cut a write from the line that says it was made. [block] is null for a row that is gone by now. */
    private suspend fun write(block: suspend () -> Done?) {
        forget()
        val words = withContext(NonCancellable) {
            val done = runSuspendCatching { block() }
            val made = done.getOrNull()
            when {
                done.isFailure -> TalkWords(AppText.copy.common.notDone).also(::show)

                made == null -> plain { notFound }.also(::show)

                else -> {
                    takeBack = made.undo
                    isJustDone = true
                    haptics.saved()
                    made.words.also { show(it, canUndo = true) }
                }
            }
        }
        aloud(words)
    }

    private suspend fun undoLast() {
        keep(waiting)
        val undo = takeBack ?: return say(plain { nothingToUndo })
        takeBack = null
        countMissed(UsageReason.Undone)
        forget()
        val words = withContext(NonCancellable) {
            val done = runSuspendCatching { undo() }.getOrNull()
            // One that failed can be tried again, one that was changed since cannot.
            if (done == null) {
                takeBack = undo
                isJustDone = true
            } else {
                state.update { current -> current.copy(lines = current.lines.map { it.copy(canUndo = false) }) }
            }
            when (done) {
                null -> TalkWords(AppText.copy.common.notDone)
                SpokenUndo.Changed -> plain { changedSince }
                SpokenUndo.Removed, SpokenUndo.Gone -> plain { undone }
            }.also(::show)
        }
        aloud(words)
    }

    private fun open(action: ProposedAction) {
        AgentInbox.offer(action)
        end(TalkEnd.OpenApp)
    }

    private fun askFor(about: Waiting, question: TalkWords): TalkWords {
        ask(about, question, TalkQuestion(answers = TalkAnswers.Say))
        return question
    }

    /** Aloud the row goes first, for someone who is not looking: "taxi, 85 baht. Delete it?" */
    private fun askYesNo(about: Waiting, row: TalkRowUiModel, amount: Satang, words: TalkCopy.() -> String) = askYesNo(about, listOf(row to amount), words)

    private fun askYesNo(about: Waiting, rows: List<Pair<TalkRowUiModel, Satang>>, words: TalkCopy.() -> String): TalkWords {
        val text = AppText.copy.talk
        val question = TalkWords(text.words(), aloud = rows.joinToString("") { (row, amount) -> "${row.name}, ${amount.spokenCompact()}. " } + text.words())
        val fixes = about is Waiting.ToSave
        ask(
            about,
            question,
            TalkQuestion(
                rows = rows.map { (row, _) -> row },
                answers = if (fixes) TalkAnswers.YesOrChange else TalkAnswers.YesNo,
                yes = text.yes,
                no = if (fixes) text.change else text.no,
                hint = about.hint()(text),
                deletes = about is Waiting.ToDelete,
            ),
        )
        return question
    }

    private fun ask(about: Waiting, words: TalkWords, question: TalkQuestion) {
        show(words)
        waiting = about
        state.update { it.copy(question = question) }
    }

    private fun forget() {
        waiting = null
        state.update { it.copy(question = null) }
    }

    private suspend fun say(words: TalkWords, keepsQuestion: Boolean = false) {
        if (!keepsQuestion) forget()
        show(words)
        aloud(words)
    }

    /** Answers the sentence just heard, or stands alone after a tap. Only the newest line offers Undo. */
    private fun show(words: TalkWords, canUndo: Boolean = false) = state.update { current ->
        val open = current.lines.lastOrNull()?.takeIf { it.answer == null }
        val before = if (open != null) current.lines.dropLast(1) else current.lines
        val kept = if (canUndo) before.map { it.copy(canUndo = false) } else before
        current.copy(lines = (kept + TalkLine(open?.said, words.shown, canUndo)).takeLast(KEPT))
    }

    /** In the app's language, as the answers are written in it, whatever language was spoken. */
    private suspend fun aloud(words: TalkWords) =
        voice.say(words.aloud, SpeechLanguage.of(AppText.language.value.tag) ?: SpeechLanguage.English)

    private fun rows() = TalkRows(categories(), subCategories(), now())

    private val ProposedAction.AboutSaved.rowId: String?
        get() = when (this) {
            is ProposedAction.EditTransaction -> transactionId
            is ProposedAction.DeleteTransaction -> transactionId
            is ProposedAction.FindInHistory -> null
        }

    private companion object {
        val CLOSES_AFTER = 10.seconds
        const val SHOWN = 3
        const val EXAMPLE = 60

        /** "Yes, delete it please", in letters: Thai and Burmese put no space between words. */
        const val LONGEST_YES = 30
        const val KEPT = 20
    }
}

/** Said once more, in full or with one part put right: "noodles", then "noodles 85". Lunch and dinner at one price are two. */
private fun ProposedAction.AddTransaction.isSameAs(again: ProposedAction.AddTransaction): Boolean {
    if (categoryId != null && categoryId != again.categoryId) return false
    val name = memo.orEmpty()
    val said = again.memo.orEmpty()
    val isSameName = categoryId != null && name.equals(said, ignoreCase = true)
    return isSameName || (amount != null && amount == again.amount && (name.contains(said, ignoreCase = true) || said.contains(name, ignoreCase = true)))
}

/** One answer, as it is drawn and as it is said: "฿60" is not a word. */
private class TalkWords(val shown: String, val aloud: String = shown)

private fun plain(words: TalkCopy.() -> String) = TalkWords(AppText.copy.talk.words())

private fun inBoth(words: (money: (Satang) -> String) -> String) =
    TalkWords(words { it.formatCompact() }, words { it.spokenCompact() }.replace(Separators.DOT, ", "))
