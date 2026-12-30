package com.ptut.expense.agent

import com.ptut.expense.locale.AppText
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * #212: the languages Quick add's mic can listen in, by the tag both recognisers take, the short
 * name the switch shows and the full name a sentence uses. Apple has no Burmese locale, so an
 * iPhone never hears [Burmese].
 */
enum class SpeechLanguage(val tag: String, val label: String, val fullName: String, internal val letters: CharRange? = null) {
    English("en-US", "EN", "English"),
    Thai("th-TH", "ไทย", "ไทย", letters = '\u0E00'..'\u0E7F'),
    Burmese("my-MM", "မြန်မာ", "မြန်မာ", letters = '\u1000'..'\u109F'),
    ;

    /** Said where this phone has no offline pack for the language. */
    val unavailableNote: String get() = AppText.copy.shell.voiceUnavailable(fullName)

    companion object {
        /** The language a tag such as `th`, `th-TH` or `my_MM` names, or null for one we do not hear. */
        fun of(tag: String): SpeechLanguage? {
            val language = tag.substringBefore('-').substringBefore('_').lowercase()
            return entries.firstOrNull { it.tag.substringBefore('-') == language }
        }

        /**
         * The language an offline pack is for, region included. The mic listens in [tag], so an
         * en-GB pack on the phone cannot answer for en-US.
         */
        fun forPack(tag: String): SpeechLanguage? = entries.firstOrNull { it.tag.equals(tag.replace('_', '-'), ignoreCase = true) }
    }
}

/** What one listen came to. Speech comes back in Unicode, so Burmese words need no Zawgyi pass. */
sealed interface Heard {
    /**
     * After a [SpeechInput.listenInAll], [inEach] is what every language made of the sentence, [text] first, and
     * [unheard] says why one of them could not listen, such as no internet for Burmese. [others] as in [HeardIn].
     */
    data class Words(val text: String, val inEach: List<HeardIn> = emptyList(), val unheard: String? = null, val others: List<String> = emptyList()) : Heard

    /** Silence, or the person stopped before saying anything the phone could read. */
    data object Nothing : Heard

    /** The person said no to the microphone, now or earlier. */
    data object NoPermission : Heard

    /** The recogniser failed. [reason] is said to the person as it is. */
    data class Failed(val reason: String) : Heard
}

/**
 * What one language made of a sentence. [confidence] is null where its service gave none. [others] are its next guesses,
 * the likeliest first.
 */
data class HeardIn(val language: SpeechLanguage, val text: String, val confidence: Float? = null, val others: List<String> = emptyList()) {
    /** Thai or Burmese written mostly in English letters. It may be a brand, or English it could not follow: "coffee 1615" for "coffee 61 baht". */
    val isInOtherLetters: Boolean
        get() = language.letters?.let { own -> text.count { it in 'a'..'z' || it in 'A'..'Z' } > text.count { it in own && !it.isDigit() } } ?: false
}

/**
 * The surest first, and one in other letters last. Without a number it ranks in the middle, and [preferred] wins a tie.
 * [failed] is one that could not listen.
 */
fun List<HeardIn>.together(preferred: SpeechLanguage, failed: Heard.Failed? = null): Heard {
    if (isEmpty()) return failed ?: Heard.Nothing
    val sorted = sortedWith(compareBy<HeardIn> { it.isInOtherLetters }.thenByDescending { it.confidence ?: MIDDLE }.thenByDescending { it.language == preferred })
    return Heard.Words(sorted.first().text, inEach = sorted, unheard = failed?.reason)
}

private const val MIDDLE = 0.5f

/** How the phone can hear each language: with its own pack, or online through its speech service. */
data class VoiceLanguages(
    /** Packs on the phone now: the mic listens in these with the network off. */
    val heard: Set<SpeechLanguage>,
    /** Packs the phone can download when asked. */
    val downloadable: Set<SpeechLanguage> = emptySet(),
    /** Packs the phone is downloading now. */
    val downloading: Set<SpeechLanguage> = emptySet(),
    /** What the phone's online speech service hears. The voice then goes to that service, usually Google. */
    val online: Set<SpeechLanguage> = emptySet(),
    /** False where the phone has no recogniser at all, so there is nothing to explain. */
    val hasRecogniser: Boolean = true,
)

/** What asking the phone for a pack came to. */
enum class VoiceDownload {
    /** The pack is on the phone. */
    Ready,

    /** The phone took the request and finishes it on its own, often once on Wi-Fi. */
    Started,
    Failed,
}

/**
 * #212: speech to text for Quick add. A language with an offline pack is heard on the phone; one
 * without, on Android, through the phone's online speech service, and the sheet says so. No audio is
 * kept by this app: each platform drops it once the words are read.
 */
interface SpeechInput {
    /** The languages this phone can hear with the network off. Empty where it hears none. */
    suspend fun onDeviceLanguages(): Set<SpeechLanguage>

    /** [onDeviceLanguages] plus the packs the phone could fetch. Only Android 13 and later can say. */
    suspend fun languages(): VoiceLanguages = onDeviceLanguages().let { heard -> VoiceLanguages(heard, hasRecogniser = heard.isNotEmpty()) }

    /** Asks the phone to fetch [language]'s pack. The phone downloads it, so this app makes no request. */
    suspend fun download(language: SpeechLanguage): VoiceDownload = VoiceDownload.Failed

    /** The language chosen last, or else the phone's own when it is one of ours. */
    fun preferredLanguage(): SpeechLanguage

    fun rememberLanguage(language: SpeechLanguage)

    /** True once the person said yes, on this phone, to [language] being heard online. Asked once per language. */
    fun agreedOnline(language: SpeechLanguage): Boolean = false

    fun agreeOnline(language: SpeechLanguage) = Unit

    /** Asks for the microphone on first use, then listens until the person stops talking. */
    suspend fun listen(language: SpeechLanguage): Heard

    /** [listen] through the online speech service, for a language with no offline pack. */
    suspend fun listenOnline(language: SpeechLanguage): Heard = listen(language)

    /** Whether [listenInAll] works here: it needs a speech service that reads a recording. */
    val hearsAtOnce: Boolean get() = false

    /**
     * One sentence, heard in every language [phone] can, or one word such as "yes" where [expectsShort]. [onSaid] is
     * called once it was said and the mic is closed; reading it takes a while longer. Nothing, with [hearsAtOnce] now
     * false, where the service would not. Other sound on the phone waits until [rest].
     */
    suspend fun listenInAll(phone: VoiceLanguages, expectsShort: Boolean, onSaid: () -> Unit): Heard = Heard.Nothing

    /** No more listening for now, so music may go on. */
    fun rest() = Unit

    /** False once the person chose one language over all of them. */
    fun choseAll(): Boolean = true

    fun rememberAll(chosen: Boolean) = Unit

    /** Whether every sentence may go online, whatever its language, so all can be heard at once. Null until asked. */
    fun onlineForAll(): Boolean? = null

    fun rememberOnlineForAll(agreed: Boolean) = Unit

    /** The words so far while one [listen] runs, empty before the first. A platform that has none to show leaves it empty. */
    val hearing: StateFlow<String> get() = NO_WORDS

    /**
     * While the person holds the mic, a [listenInAll] goes on through every pause, up to a limit, until [stop]. It may be
     * called before the listen starts, and in the middle of one.
     */
    fun hold(isHeld: Boolean) = Unit

    /** How loud the voice is while it listens, from 0 for a quiet room to 1. */
    val loudness: StateFlow<Float> get() = SILENCE

    /** Ends a listen early; it still returns what was heard so far. */
    fun stop()
}

private val NO_WORDS: StateFlow<String> = MutableStateFlow("")
private val SILENCE: StateFlow<Float> = MutableStateFlow(0f)

/** A build or a phone with no on-device recogniser. Quick add shows no mic. */
class UnavailableSpeechInput : SpeechInput {
    override suspend fun onDeviceLanguages(): Set<SpeechLanguage> = emptySet()

    override fun preferredLanguage(): SpeechLanguage = SpeechLanguage.English

    override fun rememberLanguage(language: SpeechLanguage) = Unit

    override suspend fun listen(language: SpeechLanguage): Heard = Heard.Nothing

    override fun stop() = Unit
}
