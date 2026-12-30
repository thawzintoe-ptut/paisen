package com.ptut.expense.talk

import com.ptut.expense.agent.SpeechLanguage

data class TalkUiState(
    /** The one it listens in, or null while it hears all of [languages]. */
    val language: SpeechLanguage?,
    /** What this phone can hear, for the switch. */
    val languages: List<SpeechLanguage> = emptyList(),
    /** The switch offers all of them at once. */
    val offersAll: Boolean = false,
    val phase: TalkPhase = TalkPhase.Busy,
    /** The words so far of the sentence being said. */
    val hearing: String = "",
    val lines: List<TalkLine> = emptyList(),
    /** What the last line asked, until it is answered. */
    val question: TalkQuestion? = null,
    /** Set once, when the panel is to go. */
    val end: TalkEnd? = null,
    /** A finger stays on the mic, so a pause does not end the sentence. */
    val isHeld: Boolean = false,
) {
    /** Only what is recorded here can wait for a finger: in one language the phone's own service hears the end. */
    val offersHold: Boolean get() = offersAll && language == null
}

enum class TalkPhase {
    Listening,

    /** The sentence is said and the mic is closed, but the words are not back yet. */
    Reading,

    /** Saving or answering. */
    Busy,

    /** Not listening until the mic is tapped. */
    Paused,
}

/** One turn. [said] is null for a line nobody asked for, and [answer] while it is still being read. */
data class TalkLine(val said: String?, val answer: String? = null, val canUndo: Boolean = false)

data class TalkQuestion(
    val rows: List<TalkRowUiModel> = emptyList(),
    val answers: TalkAnswers,
    val yes: String = "",
    val no: String = "",
    /** What to say to it, under the mic. */
    val hint: String = "",
    /** The yes takes something away, so it is drawn as every other delete is. */
    val deletes: Boolean = false,
)

enum class TalkAnswers {
    YesNo,

    /** The other button says what is wrong, as "no, 60" does. */
    YesOrChange,

    /** One of the rows, tapped or named by its amount. */
    Pick,

    /** Said, or finished on the Add sheet. */
    Say,
}

data class TalkRowUiModel(val id: String, val name: String, val detail: String, val amount: String)

enum class TalkEnd {
    Close,

    /** What to open waits in the agent's inbox. */
    OpenApp,
}
