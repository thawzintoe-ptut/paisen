package com.ptut.expense.settings

import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.WeeklyTarget
import com.ptut.expense.domain.settings.AppChoices
import com.ptut.expense.domain.settings.AppSettingsStore
import com.ptut.expense.domain.settings.PlayChoices
import com.ptut.expense.domain.slip.SlipOwner
import com.ptut.expense.locale.NoteTone
import com.ptut.expense.platform.files.documentsDirectory
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath
import platform.Foundation.NSUserDefaults
import kotlin.time.Duration.Companion.days

private const val BACKGROUND_IMPORT = "ptut-background-import"
private const val RETENTION_DAYS = "ptut-retention-days"
private const val MOOD_BY_TIME_OF_DAY = "ptut-mood-by-time-of-day"
private const val TRANSPARENCY = "ptut-transparency"
private const val APP_LOCK = "ptut-app-lock"
private const val WEEKLY_CHECK_IN = "ptut-weekly-check-in"
private const val SLIP_NOTICES = "ptut-slip-notices"
private const val EVENING_SUMMARY = "ptut-evening-summary"
private const val EVENING_MINUTES = "ptut-evening-summary-minutes"
private const val REVIEW_OPEN_DAYS = "ptut-review-open-days"
private const val REVIEW_LAST_OPEN_DAY = "ptut-review-last-open-day"
private const val REVIEW_ASKED_AT = "ptut-review-asked-at"
private const val ASKED_SHOPS = "ptut-asked-shops"
private const val OPENED_GEMINI_ROWS = "ptut-opened-gemini-rows"
private const val TARGET_CATEGORY = "ptut-weekly-target-category"
private const val TARGET_SATANG = "ptut-weekly-target-satang"
private const val OWNER_NAME = "ptut-slip-owner-name"
private const val OWNER_CANDIDATE = "ptut-slip-owner-candidate"
private const val OWNER_SEEN = "ptut-slip-owner-seen"
private const val NOTE_TONE = "ptut-note-tone"
private const val HIDDEN_NOTE_WEEK = "ptut-hidden-note-week"
private const val LAST_EXPORT_ON = "ptut-last-export-on"
private const val SHARE_USAGE = "ptut-share-usage"
private const val USAGE_ID = "ptut-usage-id"
private const val USAGE_DAY = "ptut-usage-day"
private const val USAGE_SENT_TODAY = "ptut-usage-sent-today"
private const val USAGE_SESSION_AT = "ptut-usage-session-at"

// "Add starts in" was dropped; the next write clears what older builds saved.
private const val ADD_CURRENCY = "ptut-add-currency"
private const val HOME_CURRENCY = "ptut-home-currency"
private const val HOME_ZONE = "ptut-home-zone"

// "-2": the first key holds the off every fresh install wrote by itself; Play now starts on.
private const val PLAY_ON = "ptut-play-on-2"
private const val PLAY_RUN = "ptut-play-run"
private const val PLAY_GUESS = "ptut-play-guess"
private const val PLAY_CHALLENGES = "ptut-play-challenges"
private const val PLAY_GROUP_STAMPS = "ptut-play-group-stamps"
private const val PLAY_SHARE_AMOUNTS = "ptut-play-share-amounts"
private const val PLAY_WEEKLY_REMINDER = "ptut-play-weekly-reminder"
private const val PLAY_TIPS = "ptut-play-tips"
private const val PLAY_SEEN_TIPS = "ptut-play-seen-tips"
private const val PLAY_WELCOMED_ON = "ptut-play-welcomed-on"
private const val OWNER_FILE = "slip-owner.json"
private const val NAME_FIELD = "name"
private const val CANDIDATE_FIELD = "candidate"

/**
 * The iOS half of [AppSettingsStore]. Every key is written together, so a zero retention read back
 * from `integerForKey` means nobody has written one — `NSUserDefaults` answers 0 for a missing key and
 * has no way to tell that apart from a stored 0, which is not a retention this app offers.
 *
 * M13: the slip owner's real name lives in [ownerFile] under Documents, which iCloud and computer
 * backups skip; `NSUserDefaults` is in those backups.
 */
class UserDefaultsAppSettingsStore(
    private val defaults: NSUserDefaults = NSUserDefaults.standardUserDefaults,
    private val ownerFile: Path = requireNotNull(documentsDirectory().path) { "iOS documents directory has no path" }.toPath() / OWNER_FILE,
) : AppSettingsStore {

    private val files = FileSystem.SYSTEM

    override fun read(): AppChoices {
        moveOwnerOutOfDefaults()
        val shipped = AppChoices()
        val owner = readOwner()
        val storedDays = defaults.integerForKey(RETENTION_DAYS).toInt()
        return AppChoices(
            backgroundImport = defaults.objectForKey(BACKGROUND_IMPORT)
                ?.let { defaults.boolForKey(BACKGROUND_IMPORT) }
                ?: shipped.backgroundImport,
            retention = if (storedDays > 0) storedDays.days else shipped.retention,
            moodByTimeOfDay = defaults.objectForKey(MOOD_BY_TIME_OF_DAY)
                ?.let { defaults.boolForKey(MOOD_BY_TIME_OF_DAY) }
                ?: shipped.moodByTimeOfDay,
            transparency = defaults.objectForKey(TRANSPARENCY)
                ?.let { defaults.boolForKey(TRANSPARENCY) }
                ?: shipped.transparency,
            appLock = defaults.boolForKey(APP_LOCK),
            weeklyCheckIn = defaults.objectForKey(WEEKLY_CHECK_IN)
                ?.let { defaults.boolForKey(WEEKLY_CHECK_IN) }
                ?: shipped.weeklyCheckIn,
            slipNotices = defaults.objectForKey(SLIP_NOTICES)?.let { defaults.boolForKey(SLIP_NOTICES) } ?: shipped.slipNotices,
            eveningSummary = defaults.objectForKey(EVENING_SUMMARY)?.let { defaults.boolForKey(EVENING_SUMMARY) } ?: shipped.eveningSummary,
            eveningSummaryMinutes = defaults.objectForKey(EVENING_MINUTES)
                ?.let { defaults.integerForKey(EVENING_MINUTES).toInt() }
                ?: shipped.eveningSummaryMinutes,
            reviewOpenDays = defaults.integerForKey(REVIEW_OPEN_DAYS).toInt(),
            reviewLastOpenDay = defaults.stringForKey(REVIEW_LAST_OPEN_DAY),
            reviewAskedAt = defaults.integerForKey(REVIEW_ASKED_AT),
            askedShops = defaults.stringForKey(ASKED_SHOPS).toTipSet(),
            openedGeminiRows = defaults.stringForKey(OPENED_GEMINI_ROWS).toTipSet(),
            weeklyTarget = defaults.stringForKey(TARGET_CATEGORY)?.let { id ->
                defaults.integerForKey(TARGET_SATANG).takeIf { it > 0L }?.let { WeeklyTarget(id, Satang.ofMinorUnits(it)) }
            },
            slipOwner = owner.copy(seen = defaults.integerForKey(OWNER_SEEN).toInt()),
            noteTone = NoteTone.entries.firstOrNull { it.name == defaults.stringForKey(NOTE_TONE) } ?: shipped.noteTone,
            hiddenNoteWeek = defaults.stringForKey(HIDDEN_NOTE_WEEK),
            lastExportOn = defaults.stringForKey(LAST_EXPORT_ON),
            shareUsage = defaults.objectForKey(SHARE_USAGE)?.let { defaults.boolForKey(SHARE_USAGE) } ?: shipped.shareUsage,
            usageId = defaults.stringForKey(USAGE_ID),
            usageDay = defaults.stringForKey(USAGE_DAY),
            usageSentToday = defaults.stringForKey(USAGE_SENT_TODAY).toTipSet(),
            usageSessionAt = defaults.integerForKey(USAGE_SESSION_AT),
            homeCurrency = defaults.stringForKey(HOME_CURRENCY),
            homeZone = defaults.stringForKey(HOME_ZONE),
            play = shipped.play.let { play ->
                PlayChoices(
                    on = readPlayOn(),
                    run = readBool(PLAY_RUN, play.run),
                    guess = readBool(PLAY_GUESS, play.guess),
                    challenges = readBool(PLAY_CHALLENGES, play.challenges),
                    groupStamps = readBool(PLAY_GROUP_STAMPS, play.groupStamps),
                    shareAmounts = readBool(PLAY_SHARE_AMOUNTS, play.shareAmounts),
                    weeklyReminder = readBool(PLAY_WEEKLY_REMINDER, play.weeklyReminder),
                    tips = readBool(PLAY_TIPS, play.tips),
                    seenTips = defaults.stringForKey(PLAY_SEEN_TIPS).toTipSet(),
                    welcomedOn = defaults.stringForKey(PLAY_WELCOMED_ON),
                )
            },
        )
    }

    /** `boolForKey` answers false for a missing key, so a switch that ships on reads its default until written. */
    private fun readBool(key: String, shipped: Boolean): Boolean =
        defaults.objectForKey(key)?.let { defaults.boolForKey(key) } ?: shipped

    private fun readPlayOn(): Boolean = if (defaults.objectForKey(PLAY_ON) != null) defaults.boolForKey(PLAY_ON) else true

    override fun write(choices: AppChoices) {
        moveOwnerOutOfDefaults()
        defaults.setBool(choices.backgroundImport, BACKGROUND_IMPORT)
        defaults.setInteger(choices.retention.inWholeDays, RETENTION_DAYS)
        defaults.setBool(choices.moodByTimeOfDay, MOOD_BY_TIME_OF_DAY)
        defaults.setBool(choices.transparency, TRANSPARENCY)
        defaults.setBool(choices.appLock, APP_LOCK)
        defaults.setBool(choices.weeklyCheckIn, WEEKLY_CHECK_IN)
        defaults.setBool(choices.slipNotices, SLIP_NOTICES)
        defaults.setBool(choices.eveningSummary, EVENING_SUMMARY)
        defaults.setInteger(choices.eveningSummaryMinutes.toLong(), EVENING_MINUTES)
        defaults.setInteger(choices.reviewOpenDays.toLong(), REVIEW_OPEN_DAYS)
        writeOptional(choices.reviewLastOpenDay, REVIEW_LAST_OPEN_DAY)
        defaults.setInteger(choices.reviewAskedAt, REVIEW_ASKED_AT)
        defaults.setObject(choices.askedShops.joinToString(TIP_SEPARATOR), ASKED_SHOPS)
        defaults.setObject(choices.openedGeminiRows.joinToString(TIP_SEPARATOR), OPENED_GEMINI_ROWS)
        writeOwner(choices.slipOwner.name, choices.slipOwner.candidate)
        defaults.setInteger(choices.slipOwner.seen.toLong(), OWNER_SEEN)
        defaults.setObject(choices.noteTone.name, NOTE_TONE)
        writeOptional(choices.hiddenNoteWeek, HIDDEN_NOTE_WEEK)
        writeOptional(choices.lastExportOn, LAST_EXPORT_ON)
        defaults.setBool(choices.shareUsage, SHARE_USAGE)
        writeOptional(choices.usageId, USAGE_ID)
        writeOptional(choices.usageDay, USAGE_DAY)
        defaults.setObject(choices.usageSentToday.joinToString(TIP_SEPARATOR), USAGE_SENT_TODAY)
        defaults.setInteger(choices.usageSessionAt, USAGE_SESSION_AT)
        defaults.removeObjectForKey(ADD_CURRENCY)
        writeOptional(choices.homeCurrency, HOME_CURRENCY)
        writeOptional(choices.homeZone, HOME_ZONE)
        defaults.setBool(choices.play.on, PLAY_ON)
        defaults.setBool(choices.play.run, PLAY_RUN)
        defaults.setBool(choices.play.guess, PLAY_GUESS)
        defaults.setBool(choices.play.challenges, PLAY_CHALLENGES)
        defaults.setBool(choices.play.groupStamps, PLAY_GROUP_STAMPS)
        defaults.setBool(choices.play.shareAmounts, PLAY_SHARE_AMOUNTS)
        defaults.setBool(choices.play.weeklyReminder, PLAY_WEEKLY_REMINDER)
        defaults.setBool(choices.play.tips, PLAY_TIPS)
        defaults.setObject(choices.play.seenTips.joinToString(TIP_SEPARATOR), PLAY_SEEN_TIPS)
        writeOptional(choices.play.welcomedOn, PLAY_WELCOMED_ON)
        val target = choices.weeklyTarget
        if (target == null) {
            defaults.removeObjectForKey(TARGET_CATEGORY)
            defaults.removeObjectForKey(TARGET_SATANG)
        } else {
            defaults.setObject(target.categoryId, TARGET_CATEGORY)
            defaults.setInteger(target.amount.toMinorUnits(), TARGET_SATANG)
        }
    }

    private fun writeOptional(value: String?, key: String) {
        if (value == null) defaults.removeObjectForKey(key) else defaults.setObject(value, key)
    }

    /** Builds before M13 kept the name in `NSUserDefaults`; it moves once, and a file already there wins. */
    private fun moveOwnerOutOfDefaults() {
        val name = defaults.stringForKey(OWNER_NAME)
        val candidate = defaults.stringForKey(OWNER_CANDIDATE)
        if (name == null && candidate == null) return
        if (files.exists(ownerFile) || writeOwner(name, candidate)) {
            defaults.removeObjectForKey(OWNER_NAME)
            defaults.removeObjectForKey(OWNER_CANDIDATE)
        }
    }

    /** A missing or unreadable file reads as no owner learned yet, as a fresh install does. */
    private fun readOwner(): SlipOwner = runCatching {
        val fields = Json.parseToJsonElement(files.read(ownerFile) { readUtf8() }).jsonObject
        SlipOwner(
            name = fields[NAME_FIELD]?.jsonPrimitive?.contentOrNull,
            candidate = fields[CANDIDATE_FIELD]?.jsonPrimitive?.contentOrNull,
        )
    }.getOrDefault(SlipOwner())

    private fun writeOwner(name: String?, candidate: String?): Boolean = runCatching {
        if (name == null && candidate == null) {
            files.delete(ownerFile)
        } else {
            val fields = buildJsonObject {
                name?.let { put(NAME_FIELD, JsonPrimitive(it)) }
                candidate?.let { put(CANDIDATE_FIELD, JsonPrimitive(it)) }
            }
            files.write(ownerFile) { writeUtf8(fields.toString()) }
        }
    }.isSuccess
}
