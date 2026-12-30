package com.ptut.expense.agent

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.speech.ModelDownloadListener
import android.speech.RecognitionListener
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import com.ptut.expense.locale.AppText
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.FileInputStream
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * #212 on Android: the on-device recogniser first (Android 12 and later), so a language with a pack
 * stays on the phone. A language with none is heard by the phone's online speech service, usually
 * Google's, and Quick add says so before anyone speaks. Which languages each hears is asked of the
 * phone on Android 13 and later; older phones cannot say.
 *
 * The microphone dialog needs an Activity's launcher, so it asks over [asks] and [settle] brings
 * the answer back, the handshake [com.ptut.expense.platform.photos.LauncherPhotoAccessRequest] uses.
 * Every recogniser call runs on the main thread, which `SpeechRecognizer` requires.
 */
class AndroidSpeechInput(
    context: Context,
    /** The names of the person's categories, for [hintWords]. */
    private val ownWords: suspend () -> List<String> = { emptyList() },
) : SpeechInput {
    private val app = context.applicationContext
    private val choices = app.getSharedPreferences(CHOICES_FILE, Context.MODE_PRIVATE)

    /** Buffered, so an ask is not lost when the Activity has not started collecting yet. */
    private val microphoneAsks = Channel<Unit>(Channel.BUFFERED)
    val asks: Flow<Unit> = microphoneAsks.receiveAsFlow()
    private var microphoneAnswer: CompletableDeferred<Boolean>? = null

    private var active: SpeechRecognizer? = null

    @Volatile
    private var recorder: SentenceRecorder? = null

    /** False once a speech service would not read a recording. Asked again the next time the app starts. */
    @Volatile
    private var readsRecordings = true

    /** While all languages are listened for, music on the phone waits: it would be recorded too. */
    private val quiet = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
        .setAudioAttributes(
            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build(),
        )
        .build()

    private val wordsSoFar = MutableStateFlow("")
    override val hearing: StateFlow<String> = wordsSoFar.asStateFlow()

    private val voiceLevel = MutableStateFlow(0f)
    override val loudness: StateFlow<Float> = voiceLevel.asStateFlow()

    @Volatile
    private var isHeld = false

    /** Android 13's pack request, held until it has reached the speech service: see [askForPack]. */
    private var packRequest: SpeechRecognizer? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    /** Called by the Activity when the microphone dialog closes. */
    fun settle(granted: Boolean) {
        microphoneAnswer?.complete(granted)
        microphoneAnswer = null
    }

    override suspend fun onDeviceLanguages(): Set<SpeechLanguage> = offlineLanguages().heard

    override suspend fun languages(): VoiceLanguages {
        val offline = offlineLanguages()
        val online = onlineLanguages()
        return offline.copy(online = online, hasRecogniser = offline.hasRecogniser || online.isNotEmpty())
    }

    private suspend fun offlineLanguages(): VoiceLanguages = when {
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S -> NO_OFFLINE
        !SpeechRecognizer.isOnDeviceRecognitionAvailable(app) -> NO_OFFLINE
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU -> VoiceLanguages(heard = setOf(SpeechLanguage.English))
        else -> withContext(Dispatchers.Main) { packs() }
    }

    /** Android 12 and older cannot list them, so all three are offered and a miss shows when it listens. */
    private suspend fun onlineLanguages(): Set<SpeechLanguage> = when {
        !SpeechRecognizer.isRecognitionAvailable(app) -> emptySet()
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU -> SpeechLanguage.entries.toSet()
        else -> withContext(Dispatchers.Main) { onlineSupport() }
    }

    /**
     * A service that cannot say what it hears is treated like an older phone's. Google's answers the
     * check twice on Android 14+, once per API version, so only the first answer counts.
     */
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private suspend fun onlineSupport(): Set<SpeechLanguage> = suspendCancellableCoroutine { done ->
        val checker = SpeechRecognizer.createSpeechRecognizer(app)
        checker.checkRecognitionSupport(
            listenIntent(SpeechLanguage.English, offline = false),
            app.mainExecutor,
            object : RecognitionSupportCallback {
                override fun onSupportResult(support: RecognitionSupport) {
                    checker.destroy()
                    if (done.isActive) done.resume(support.onlineLanguages.mapNotNull(SpeechLanguage::of).toSet())
                }

                override fun onError(error: Int) {
                    checker.destroy()
                    if (done.isActive) done.resume(SpeechLanguage.entries.toSet())
                }
            },
        )
        done.invokeOnCancellation { mainHandler.post { checker.destroy() } }
    }

    override suspend fun download(language: SpeechLanguage): VoiceDownload = when {
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU -> VoiceDownload.Failed

        Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> withContext(Dispatchers.Main) { askForPack(language) }

        // No answer in time is not a failure: the phone carries on and the next open reads it as pending.
        else -> withTimeoutOrNull(PACK_ANSWER_WAIT) { withContext(Dispatchers.Main) { fetchPack(language) } } ?: VoiceDownload.Started
    }

    override fun preferredLanguage(): SpeechLanguage =
        choices.getString(KEY_LANGUAGE, null)?.let { saved -> SpeechLanguage.entries.firstOrNull { it.name == saved } }
            ?: SpeechLanguage.of(Locale.getDefault().toLanguageTag())
            ?: SpeechLanguage.English

    override fun rememberLanguage(language: SpeechLanguage) {
        choices.edit().putString(KEY_LANGUAGE, language.name).apply()
    }

    override fun agreedOnline(language: SpeechLanguage): Boolean = choices.getBoolean(KEY_ONLINE_AGREED + language.name, false)

    override fun agreeOnline(language: SpeechLanguage) {
        choices.edit().putBoolean(KEY_ONLINE_AGREED + language.name, true).apply()
    }

    override fun onlineForAll(): Boolean? = if (choices.contains(KEY_ALL_ONLINE)) choices.getBoolean(KEY_ALL_ONLINE, false) else null

    override fun rememberOnlineForAll(agreed: Boolean) {
        choices.edit().putBoolean(KEY_ALL_ONLINE, agreed).apply()
    }

    override fun choseAll(): Boolean = choices.getBoolean(KEY_ALL_CHOSEN, true)

    override fun rememberAll(chosen: Boolean) {
        choices.edit().putBoolean(KEY_ALL_CHOSEN, chosen).apply()
    }

    override suspend fun listen(language: SpeechLanguage): Heard {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return Heard.Nothing
        if (!hasMicrophone() && !askForMicrophone()) return Heard.NoPermission
        val intent = sentenceIntent(language, offline = true)
        return withContext(Dispatchers.Main) { recognise(language, SpeechRecognizer.createOnDeviceSpeechRecognizer(app), intent).heard }
    }

    override suspend fun listenOnline(language: SpeechLanguage): Heard {
        if (!SpeechRecognizer.isRecognitionAvailable(app)) return Heard.Failed(language.unavailableNote)
        if (!hasMicrophone() && !askForMicrophone()) return Heard.NoPermission
        val intent = sentenceIntent(language, offline = false)
        return withContext(Dispatchers.Main) { recognise(language, SpeechRecognizer.createSpeechRecognizer(app), intent).heard }
    }

    override val hearsAtOnce: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && readsRecordings

    /** No service hears all three, and two cannot share the microphone: so it is recorded once and each reads the recording. */
    override suspend fun listenInAll(phone: VoiceLanguages, expectsShort: Boolean, onSaid: () -> Unit): Heard {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return Heard.Nothing
        if (!hasMicrophone() && !askForMicrophone()) return Heard.NoPermission
        app.getSystemService(AudioManager::class.java)?.requestAudioFocus(quiet)
        val sentence = try {
            SentenceRecorder(expectsShort, { isHeld }) { voiceLevel.value = it }.also { recorder = it }.record()
        } finally {
            recorder = null
            voiceLevel.value = 0f
        }
        return when {
            sentence == null -> Heard.Failed(AppText.copy.shell.couldNotHear)

            sentence.isEmpty() -> Heard.Nothing

            else -> {
                onSaid()
                readInAll(sentence, phone)
            }
        }
    }

    override fun rest() {
        app.getSystemService(AudioManager::class.java)?.abandonAudioFocusRequest(quiet)
    }

    /** A service takes one sentence at a time, so the phone's and the online one work side by side, each on its languages in turn. */
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private suspend fun readInAll(sentence: ByteArray, phone: VoiceLanguages): Heard {
        val made = coroutineScope {
            listOf(phone.heard to true, phone.online - phone.heard to false)
                .map { (languages, offline) -> async { languages.map { readIn(it, sentence, offline) } } }
                .awaitAll()
                .flatten()
        }
        val words = made.mapNotNull { one -> (one.heard as? Heard.Words)?.let { HeardIn(one.language, it.text, one.confidence, it.others) } }
        return words.together(preferredLanguage(), failed = made.firstNotNullOfOrNull { it.heard as? Heard.Failed })
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private suspend fun readIn(language: SpeechLanguage, sentence: ByteArray, offline: Boolean): Recognised = withContext(Dispatchers.Main) {
        val intent = sentenceIntent(language, offline)
        val (readEnd, writeEnd) = ParcelFileDescriptor.createPipe()
        val unread = FileInputStream(readEnd.fileDescriptor)
        val giver = SoundGiver(sentence, ParcelFileDescriptor.AutoCloseOutputStream(writeEnd), unread::available)
        val recognizer = if (offline) SpeechRecognizer.createOnDeviceSpeechRecognizer(app) else SpeechRecognizer.createSpeechRecognizer(app)
        try {
            val giving = launch(Dispatchers.IO) { giver.give() }
            val reading = async { recognise(language, recognizer, intent.readingFrom(readEnd), isLive = false) }
            withTimeoutOrNull(FIRST_READ) { reading.join() }
            val longest = (sentence.size / SentenceRecorder.BYTES_PER_SECOND).seconds + ANSWER_WAIT
            val made = if (reading.isCompleted || giver.isRead) withTimeoutOrNull(longest) { reading.await() } else null
            // It opened the microphone instead, and what it heard there is not this sentence.
            val refused = !giver.isRead && made?.error !in ELSEWHERE
            reading.cancel()
            giving.cancel()
            if (refused) readsRecordings = false
            made?.takeUnless { refused } ?: Recognised(language, Heard.Nothing)
        } finally {
            readEnd.close()
        }
    }

    override fun hold(isHeld: Boolean) {
        this.isHeld = isHeld
    }

    /** A Handler rather than the main executor: online listening runs on Android 8, which has none. */
    override fun stop() {
        recorder?.stop()
        mainHandler.post { active?.stopListening() }
    }

    private fun hasMicrophone(): Boolean =
        ContextCompat.checkSelfPermission(app, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    private suspend fun askForMicrophone(): Boolean {
        val pending = CompletableDeferred<Boolean>()
        microphoneAnswer = pending
        microphoneAsks.send(Unit)
        return pending.await()
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private suspend fun packs(): VoiceLanguages = suspendCancellableCoroutine { done ->
        val checker = SpeechRecognizer.createOnDeviceSpeechRecognizer(app)
        checker.checkRecognitionSupport(
            listenIntent(SpeechLanguage.English),
            app.mainExecutor,
            object : RecognitionSupportCallback {
                override fun onSupportResult(support: RecognitionSupport) {
                    checker.destroy()
                    val heard = support.installedOnDeviceLanguages.ours()
                    val downloading = support.pendingOnDeviceLanguages.ours() - heard
                    val downloadable = support.supportedOnDeviceLanguages.ours() - heard - downloading
                    if (done.isActive) done.resume(VoiceLanguages(heard, downloadable, downloading))
                }

                override fun onError(error: Int) {
                    checker.destroy()
                    if (done.isActive) done.resume(VoiceLanguages(heard = emptySet()))
                }
            },
        )
        done.invokeOnCancellation { app.mainExecutor.execute { checker.destroy() } }
    }

    /**
     * Android 13 takes the request and answers nothing. The recogniser queues the request until it
     * connects and destroying it clears that queue, so it is held for [PACK_REQUEST_KEEP] first.
     */
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun askForPack(language: SpeechLanguage): VoiceDownload {
        packRequest?.destroy()
        val recognizer = SpeechRecognizer.createOnDeviceSpeechRecognizer(app)
        packRequest = recognizer
        mainHandler.postDelayed({ releasePackRequest(recognizer) }, PACK_REQUEST_KEEP.inWholeMilliseconds)
        return runCatching { recognizer.triggerModelDownload(listenIntent(language)) }
            .fold(onSuccess = { VoiceDownload.Started }, onFailure = { VoiceDownload.Failed })
    }

    /** A newer request may have replaced [recognizer]; that one has its own release coming. */
    private fun releasePackRequest(recognizer: SpeechRecognizer) {
        if (packRequest !== recognizer) return
        recognizer.destroy()
        packRequest = null
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private suspend fun fetchPack(language: SpeechLanguage): VoiceDownload = suspendCancellableCoroutine { done ->
        val recognizer = SpeechRecognizer.createOnDeviceSpeechRecognizer(app)
        fun finish(result: VoiceDownload) {
            recognizer.destroy()
            if (done.isActive) done.resume(result)
        }
        recognizer.triggerModelDownload(
            listenIntent(language),
            app.mainExecutor,
            object : ModelDownloadListener {
                override fun onProgress(completedPercent: Int) = Unit

                override fun onSuccess() = finish(VoiceDownload.Ready)

                override fun onScheduled() = finish(VoiceDownload.Started)

                override fun onError(error: Int) = finish(VoiceDownload.Failed)
            },
        )
        done.invokeOnCancellation { app.mainExecutor.execute { recognizer.destroy() } }
    }

    private fun List<String>.ours(): Set<SpeechLanguage> = mapNotNull(SpeechLanguage::forPack).toSet()

    /** What one listen came to, with the service's own [error] where it gave one. */
    private class Recognised(val language: SpeechLanguage, val heard: Heard, val confidence: Float? = null, val error: Int? = null)

    /** One listen with [recognizer], on-device or the online service, to the microphone or, not [isLive], to a recording. */
    private suspend fun recognise(
        language: SpeechLanguage,
        recognizer: SpeechRecognizer,
        intent: Intent,
        isLive: Boolean = true,
    ): Recognised = suspendCancellableCoroutine { done ->
        val recording = RecordingWords()
        if (isLive) {
            // The speech service quiets other sound itself.
            rest()
            active = recognizer
            wordsSoFar.value = ""
        }
        fun finish(made: Recognised) {
            release(recognizer)
            if (done.isActive) done.resume(made)
        }
        fun finishRecording() = finish(Recognised(language, recording.words?.let { Heard.Words(it, others = recording.others) } ?: Heard.Nothing, recording.confidence))
        recognizer.setRecognitionListener(
            object : RecognitionListener {
                override fun onResults(results: Bundle) {
                    recording.part(results.words(), results.confidence(), results.guesses().drop(1))
                    finishRecording()
                }

                override fun onSegmentResults(segmentResults: Bundle) = recording.part(segmentResults.words(), segmentResults.confidence(), segmentResults.guesses().drop(1))

                override fun onEndOfSegmentedSession() = finishRecording()

                override fun onError(error: Int) {
                    // Silence after the last part is an error to some services.
                    if (error in NO_MORE_WORDS && recording.words != null && !isLive) return finishRecording()
                    finish(Recognised(language, heardFrom(error, language), error = error))
                }

                override fun onReadyForSpeech(params: Bundle?) = Unit

                override fun onBeginningOfSpeech() = Unit

                override fun onRmsChanged(rmsdB: Float) {
                    if (isLive) voiceLevel.value = ((rmsdB - QUIETEST_RMS) / (LOUDEST_RMS - QUIETEST_RMS)).coerceIn(0f, 1f)
                }

                override fun onBufferReceived(buffer: ByteArray?) = Unit

                override fun onEndOfSpeech() = Unit

                override fun onPartialResults(partialResults: Bundle?) {
                    val words = partialResults?.words()?.trim()
                    // Google's service sends an empty one now and then, between two that have words.
                    if (!isLive) {
                        recording.soFar(words)
                    } else if (!words.isNullOrEmpty()) {
                        wordsSoFar.value = words
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            },
        )
        recognizer.startListening(intent)
        done.invokeOnCancellation { mainHandler.post { release(recognizer) } }
    }

    private fun Bundle.words(): String? = guesses().firstOrNull()

    private fun Bundle.guesses(): List<String> = getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()

    private fun Bundle.confidence(): Float? = getFloatArray(SpeechRecognizer.CONFIDENCE_SCORES)?.firstOrNull()

    /** Cancel before destroy: a recogniser still listening keeps the microphone open until it times out. */
    private fun release(recognizer: SpeechRecognizer) {
        recognizer.cancel()
        recognizer.destroy()
        if (active === recognizer) {
            active = null
            voiceLevel.value = 0f
        }
    }

    private fun heardFrom(error: Int, language: SpeechLanguage): Heard = when (error) {
        SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT, SpeechRecognizer.ERROR_CLIENT -> Heard.Nothing

        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> Heard.NoPermission

        SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ->
            Heard.Failed(language.unavailableNote)

        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> Heard.Failed(AppText.copy.shell.speechBusy)

        // Only online listening reaches the network, so these mean it had none.
        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
        SpeechRecognizer.ERROR_SERVER, SpeechRecognizer.ERROR_SERVER_DISCONNECTED,
        -> Heard.Failed(AppText.copy.shell.voiceNeedsInternet(language.fullName))

        else -> Heard.Failed(AppText.copy.shell.couldNotHear)
    }

    private fun listenIntent(language: SpeechLanguage, offline: Boolean = true): Intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE, language.tag)
        .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, offline)
        .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, GUESSES)
        .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)

    /** [listenIntent] for something said, with the words to expect in it. */
    private suspend fun sentenceIntent(language: SpeechLanguage, offline: Boolean): Intent {
        val intent = listenIntent(language, offline)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return intent
        val own = if (offline) withTimeoutOrNull(OWN_WORDS_WAIT) { ownWords() }.orEmpty() else emptyList()
        return intent.putStringArrayListExtra(RecognizerIntent.EXTRA_BIASING_STRINGS, ArrayList(hintWords(language, staysOnPhone = offline, own)))
    }

    /** As a segmented session, which hands over every part of the sentence. */
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun Intent.readingFrom(sound: ParcelFileDescriptor): Intent = putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, sound)
        .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1)
        .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, SentenceRecorder.ENCODING)
        .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, SentenceRecorder.RATE)
        .putExtra(RecognizerIntent.EXTRA_SEGMENTED_SESSION, RecognizerIntent.EXTRA_AUDIO_SOURCE)

    private companion object {
        const val CHOICES_FILE = "quick_add_voice"
        const val KEY_LANGUAGE = "language"
        const val KEY_ONLINE_AGREED = "online_agreed_"
        const val KEY_ALL_ONLINE = "all_online"
        const val KEY_ALL_CHOSEN = "all_chosen"

        const val GUESSES = 3

        /** The mic must not wait for a table that is still opening. */
        val OWN_WORDS_WAIT = 1.seconds

        /** Android gives no range for these. Google's service sends -2 for silence and about 10 for a loud voice. */
        const val QUIETEST_RMS = -2f
        const val LOUDEST_RMS = 10f

        /** A service that reads a recording has started on it by now, even one that had to be woken first. */
        val FIRST_READ = 4.seconds

        /** How much longer than the sentence itself a service may take to read it. */
        val ANSWER_WAIT = 8.seconds

        val NO_MORE_WORDS = setOf(SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT)

        /** A reason to stop before reading a recording that says nothing about being able to. */
        val ELSEWHERE = setOf(
            SpeechRecognizer.ERROR_NETWORK,
            SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
            SpeechRecognizer.ERROR_SERVER,
            SpeechRecognizer.ERROR_SERVER_DISCONNECTED,
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
            SpeechRecognizer.ERROR_TOO_MANY_REQUESTS,
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS,
            SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
            SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE,
        )

        /** Long enough for the queued request to reach the speech service, short enough to let it go. */
        val PACK_REQUEST_KEEP = 30.seconds

        /** A pack is tens of megabytes; past this the sheet says "downloading" and stops waiting. */
        val PACK_ANSWER_WAIT = 2.minutes

        /** No on-device recogniser; the online service may still hear, which [languages] adds. */
        val NO_OFFLINE = VoiceLanguages(heard = emptySet(), hasRecogniser = false)
    }
}
