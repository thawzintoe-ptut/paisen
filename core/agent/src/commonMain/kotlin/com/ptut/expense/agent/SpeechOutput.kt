package com.ptut.expense.agent

/** Reads the talking panel's answers aloud. They name amounts, so only a voice that works with the network off is used. */
interface SpeechOutput {
    /** Returns once [text] has been said, or at once where the phone has no such voice or is on silent. Cancelling stops it. */
    suspend fun say(text: String, language: SpeechLanguage)

    /** Lets the phone's engine go. The next [say] starts it again. */
    fun close() = Unit
}

class SilentSpeechOutput : SpeechOutput {
    override suspend fun say(text: String, language: SpeechLanguage) = Unit
}
