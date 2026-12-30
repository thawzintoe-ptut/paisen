package com.ptut.expense.domain.settings

import com.ptut.expense.domain.EvidenceRetention
import com.ptut.expense.domain.HomeMoney
import com.ptut.expense.domain.WeeklyTarget
import com.ptut.expense.domain.slip.SlipOwner
import com.ptut.expense.locale.NoteTone
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days

/**
 * Every app-wide choice the reader may move (import, mood, app lock, currency and more), as one record.
 *
 * They travel together because one store holds them all, written whole.
 * The defaults are the shipped behaviour: the importer runs, and NFR-4's seven days is what a
 * failed slip's picture gets — a fresh install behaves as it did before this screen existed.
 */
data class AppChoices(
    val backgroundImport: Boolean = true,
    val retention: Duration = EvidenceRetention,
    /** Morning recap and evening receipt by the clock (#121, #122). On, as p21 ships it. */
    val moodByTimeOfDay: Boolean = true,
    /** The nav pill frosted over the list (#123). On, as p21 ships it; off draws it solid. */
    val transparency: Boolean = true,
    /** Fingerprint, face or phone PIN before the ledger shows (#25). Off until switched on. */
    val appLock: Boolean = false,
    /** Monday's card on Today about last week (#20). On, so the check-in is there to find. */
    val weeklyCheckIn: Boolean = true,
    /** #141: a notification when a slip is filed or waits in To check. Per phone, so not in backups. */
    val slipNotices: Boolean = true,
    /** #142, #148: the evening summary and Sunday's week recap. Per phone, so not in backups. */
    val eveningSummary: Boolean = true,
    /** #142: when the evening summary comes, in minutes after midnight home time. */
    val eveningSummaryMinutes: Int = DEFAULT_EVENING_MINUTES,
    /** #149: on how many days Today was opened, and the last of them (ISO date). Per phone. */
    val reviewOpenDays: Int = 0,
    val reviewLastOpenDay: String? = null,
    /** #149: when the review dialog was last asked for, or 0 before the first ask. */
    val reviewAskedAt: Long = 0L,
    /** #146: listed shops (built-in shop list keys) the reader forgot, so their next slip asks again. Per phone. */
    val askedShops: Set<String> = emptySet(),
    /** Rows Gemini added that the reader has opened, so Today stops asking for a check. Per phone. */
    val openedGeminiRows: Set<String> = emptySet(),
    /** #21: the one spend-less target, or null with none set. */
    val weeklyTarget: WeeklyTarget? = null,
    /** #26: your name as slips print it, learned from your own slips or set by hand. */
    val slipOwner: SlipOwner = SlipOwner(),
    /** #22: how the weekly note sounds. */
    val noteTone: NoteTone = NoteTone.Plain,
    /** #22: the Monday (ISO date) whose note the reader hid; that week shows none. */
    val hiddenNoteWeek: String? = null,
    /** #112: the day (ISO date) a backup file was last saved, for the Backup row; null before the first. */
    val lastExportOn: String? = null,
    /** #115: launch counts go out unless the reader turns them off. */
    val shareUsage: Boolean = true,
    /** #115: a random id for this install's counts, made on the first send; never tied to a person. */
    val usageId: String? = null,
    /** #115: the day (ISO date) today_opened was last sent, so it goes once a day. */
    val usageDay: String? = null,
    /** Once-a-day counts already sent, each "day|key"; only today's are kept. */
    val usageSentToday: Set<String> = emptySet(),
    /** #115: when the last session started, so crashes since then are counted once. */
    val usageSessionAt: Long = 0L,
    /**
     * #41: a copy of the ledger's home currency and zone, read at launch before the database is
     * open. Null on every phone set up before #41, which is baht and Bangkok.
     */
    val homeCurrency: String? = null,
    val homeZone: String? = null,
    /** #83: Settings › Play. */
    val play: PlayChoices = PlayChoices(),
)

/** #83: Settings › Play (p22). [on] is the master switch; the rest are its sub-switches. */
data class PlayChoices(
    val on: Boolean = true,
    val run: Boolean = true,
    val guess: Boolean = true,
    val challenges: Boolean = true,
    /** D5: every group sees this member's stamps and awards. Synced to each group as the opt-out. */
    val groupStamps: Boolean = true,
    val shareAmounts: Boolean = false,
    val weeklyReminder: Boolean = false,
    /** Just-in-time tips: on until Skip all tips. [seenTips] holds each tip's name once its Got it is tapped. */
    val tips: Boolean = true,
    val seenTips: Set<String> = emptySet(),
    /** #102: the ISO day first run ended. Games and stamps stay off Today for its first seven days; null on older phones. */
    val welcomedOn: String? = null,
)

/** #145: kept in [PlayChoices.seenTips] once the first find's card is put away, or a restore brought rows in. */
const val FIRST_FIND_SEEN: String = "first_find"

/** #142: 20:00. */
const val DEFAULT_EVENING_MINUTES: Int = 20 * 60
private const val MINUTES_IN_DAY = 24 * 60
private const val OPENED_ROWS_KEPT = 50

/** #143: kept in [PlayChoices.seenTips] as this prefix plus the import run whose Thai card got Not now. */
const val THAI_SLIPS_SEEN: String = "thai_slips:"

/** Kept in [PlayChoices.seenTips] once "No slips found yet" got Not now. */
const val NO_SLIPS_SEEN: String = "no_slips"

/** Kept in [PlayChoices.seenTips] as this prefix plus a group debt and its amount, once its line on Today got Not now. */
const val DEBT_NOT_NOW: String = "debt:"

/** Kept in [PlayChoices.seenTips] as this prefix plus a group, the member I asked to pay me back, and when. */
const val PAYMENT_ASKED: String = "asked:"

/**
 * Where [AppChoices] survives a process death. `SharedPreferences` on Android,
 * `NSUserDefaults` on iOS — the whole record either way, so a half-written pair is not a state.
 *
 * Read synchronously for the reason [com.ptut.expense.onboarding.OnboardingFlag] is: the importer
 * asks whether it may run before any screen exists to await an answer.
 */
interface AppSettingsStore {

    fun read(): AppChoices

    fun write(choices: AppChoices)
}

/**
 * What "Keep failed slips" offers, shortest first.
 *
 * There is no "keep for ever". A slip picture carries the account number NFR-1 promises is never
 * stored, so the promise is what bounds this list — thirty days is a long retry window, and
 * indefinite is a different promise.
 */
val RetentionChoices: List<Duration> = listOf(3.days, EvidenceRetention, 14.days, 30.days)

/**
 * The live copy of [AppChoices], shared by everything that reads one.
 *
 * A `single` holding a flow rather than a getter, for the reason [com.ptut.expense.onboarding.Onboarding]
 * is one: several callers need the same answer and two of them write it. The sweep asks how long a
 * picture lives, the schedule asks whether it may run, and two screens change both.
 */
class AppSettings(private val store: AppSettingsStore) {

    private val current = MutableStateFlow(store.read())
    private val writing = MutableStateFlow(false)

    val choices: StateFlow<AppChoices> = current.asStateFlow()

    fun setBackgroundImport(running: Boolean) = update { it.copy(backgroundImport = running) }

    fun setRetention(retention: Duration) = update { it.copy(retention = retention) }

    fun setMoodByTimeOfDay(on: Boolean) = update { it.copy(moodByTimeOfDay = on) }

    fun setTransparency(on: Boolean) = update { it.copy(transparency = on) }

    fun setAppLock(on: Boolean) = update { it.copy(appLock = on) }

    fun setWeeklyCheckIn(on: Boolean) = update { it.copy(weeklyCheckIn = on) }

    fun setSlipNotices(on: Boolean) = update { it.copy(slipNotices = on) }

    fun setEveningSummary(on: Boolean) = update { it.copy(eveningSummary = on) }

    /** #149: counts [day] once, however often Today opens on it. */
    fun recordOpenDay(day: String) = update {
        if (it.reviewLastOpenDay == day) it else it.copy(reviewOpenDays = it.reviewOpenDays + 1, reviewLastOpenDay = day)
    }

    fun markReviewAsked(atEpochMillis: Long) = update { it.copy(reviewAskedAt = atEpochMillis) }

    fun askShop(key: String) = update { it.copy(askedShops = it.askedShops + key) }

    /** Undo of [askShop]. */
    fun stopAskingShop(key: String) = update { it.copy(askedShops = it.askedShops - key) }

    /** Today only draws recent rows, so the oldest ids drop out. */
    fun openGeminiRow(id: String) = update { it.copy(openedGeminiRows = (it.openedGeminiRows + id).toList().takeLast(OPENED_ROWS_KEPT).toSet()) }

    fun setEveningSummaryMinutes(minutes: Int) = update { it.copy(eveningSummaryMinutes = minutes.coerceIn(0, MINUTES_IN_DAY - 1)) }

    /** Null clears it. A target on another category replaces the old one: there is only ever one. */
    fun setWeeklyTarget(target: WeeklyTarget?) = update { it.copy(weeklyTarget = target) }

    /** #26: a sender read off a slip the bank app saved, so it is yours. */
    fun learnSlipOwner(sender: String) = update { it.copy(slipOwner = it.slipOwner.learnFrom(sender)) }

    /** #26: set by hand, or cleared to start learning again. */

    /** #22 */
    fun setNoteTone(tone: NoteTone) = update { it.copy(noteTone = tone) }

    /** #22: hides the note for the week starting [monday]; a new week shows its own. */
    fun hideNoteWeek(monday: String) = update { it.copy(hiddenNoteWeek = monday) }

    /** #112: a backup file was saved on [day]. */
    fun markExported(day: String) = update { it.copy(lastExportOn = day) }

    /** #115 */
    fun setShareUsage(on: Boolean) = update { it.copy(shareUsage = on) }

    fun setUsageId(id: String) = update { it.copy(usageId = id) }

    fun setUsageDay(day: String) = update { it.copy(usageDay = day) }

    fun markUsageSent(day: String, key: String) = update { choices ->
        choices.copy(usageSentToday = choices.usageSentToday.filterTo(mutableSetOf()) { it.startsWith("$day|") } + "$day|$key")
    }

    fun setUsageSessionAt(epochMillis: Long) = update { it.copy(usageSessionAt = epochMillis) }

    /**
     * #41: the weekly target was typed in the old home's money, so a new home clears it, unless
     * #47 [converted] it along with the rows. One write, so a death cannot split the two.
     */
    fun setHome(currency: String, zone: String, converted: WeeklyTarget? = null) = update {
        // Null is a phone set up before #41, which was baht.
        val moved = (it.homeCurrency ?: HomeMoney.Baht.code) != currency
        it.copy(homeCurrency = currency, homeZone = zone, weeklyTarget = if (moved) converted else it.weeklyTarget)
    }

    /** #83: the switches are written whole, as [setWeeklyTarget] writes its target. */
    fun setPlay(play: PlayChoices) = update { it.copy(play = play) }

    /** Backup format 9: a restore writes the file's choices in one go. */
    fun restore(change: (AppChoices) -> AppChoices) = update(change)

    fun setSlipOwner(name: String?) = update { it.copy(slipOwner = SlipOwner(name = name?.trim()?.takeIf(String::isNotEmpty))) }

    /**
     * Written before it is announced, like the first-run flag. If the process dies between the two
     * the reader finds the old answer, which is the harmless way round — a screen showing a choice
     * the sweep never got told about is not.
     */
    private fun update(change: (AppChoices) -> AppChoices) {
        // The importer writes from a background thread, so one write waits for the other to finish.
        while (!writing.compareAndSet(expect = false, update = true)) Unit
        try {
            val next = change(current.value)
            if (next == current.value) return
            store.write(next)
            current.value = next
        } finally {
            writing.value = false
        }
    }
}
