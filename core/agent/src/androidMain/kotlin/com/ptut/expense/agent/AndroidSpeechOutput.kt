package com.ptut.expense.agent

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.time.Duration.Companion.seconds

/** The phone's own text-to-speech. Used on the main thread only, as its callbacks are what end each [say]. */
class AndroidSpeechOutput(context: Context) : SpeechOutput {
    private val app = context.applicationContext
    private var engine: TextToSpeech? = null
    private var started: CompletableDeferred<Boolean>? = null

    override suspend fun say(text: String, language: SpeechLanguage) = withContext(Dispatchers.Main.immediate) {
        if (onSilent()) return@withContext
        val tts = engine() ?: return@withContext
        val voice = tts.offlineVoice(language) ?: return@withContext
        // An engine that never says it is done must not leave the panel deaf.
        withTimeoutOrNull(LONGEST_ANSWER) { tts.speak(text, voice) }
        Unit
    }

    override fun close() {
        engine?.shutdown()
        engine = null
        started = null
    }

    private fun onSilent(): Boolean =
        app.getSystemService(AudioManager::class.java)?.ringerMode.let { it != null && it != AudioManager.RINGER_MODE_NORMAL }

    private suspend fun engine(): TextToSpeech? {
        val ready = started ?: CompletableDeferred<Boolean>().also { answer ->
            started = answer
            engine = TextToSpeech(app) { status -> answer.complete(status == TextToSpeech.SUCCESS) }
        }
        return if (withTimeoutOrNull(ENGINE_WAIT) { ready.await() } == true) engine else null
    }

    /** Some engines throw or answer null when asked for their voices. */
    private fun TextToSpeech.offlineVoice(language: SpeechLanguage): Voice? {
        val locale = Locale.forLanguageTag(language.tag)
        return runCatching { voices }.getOrNull().orEmpty()
            .filter { it.locale.sameLanguage(locale) && !it.isNetworkConnectionRequired && TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features.orEmpty() }
            .maxWithOrNull(compareBy({ it.locale.country == locale.country }, { it == defaultVoice }, { it.quality }))
    }

    /** Samsung names its voices by three letters, eng-USA. */
    private fun Locale.sameLanguage(other: Locale): Boolean =
        runCatching { isO3Language == other.isO3Language }.getOrDefault(language == other.language)

    private suspend fun TextToSpeech.speak(text: String, voice: Voice) = suspendCancellableCoroutine { done ->
        val spoken = SpokenOnce { if (done.isActive) done.resume(Unit) }
        setOnUtteranceProgressListener(
            object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) = Unit

                override fun onDone(utteranceId: String?) = spoken.isOver(utteranceId)

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) = spoken.isOver(utteranceId)

                override fun onError(utteranceId: String?, errorCode: Int) = spoken.isOver(utteranceId)

                override fun onStop(utteranceId: String?, interrupted: Boolean) = spoken.isOver(utteranceId)
            },
        )
        setAudioAttributes(AUDIO)
        setVoice(voice)
        if (speak(text, TextToSpeech.QUEUE_FLUSH, null, spoken.id) != TextToSpeech.SUCCESS) spoken.isOver(spoken.id)
        done.invokeOnCancellation { stop() }
    }

    private companion object {
        val ENGINE_WAIT = 3.seconds
        val LONGEST_ANSWER = 15.seconds
        val AUDIO: AudioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANT)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
    }
}
