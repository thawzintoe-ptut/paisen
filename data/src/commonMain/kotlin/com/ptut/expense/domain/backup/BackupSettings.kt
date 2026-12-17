package com.ptut.expense.domain.backup

import com.ptut.expense.domain.Satang
import com.ptut.expense.domain.WeeklyTarget
import com.ptut.expense.domain.settings.AppChoices
import com.ptut.expense.domain.settings.FIRST_FIND_SEEN
import com.ptut.expense.domain.settings.PlayChoices
import com.ptut.expense.domain.settings.RetentionChoices
import com.ptut.expense.domain.slip.SlipOwner
import com.ptut.expense.locale.Language
import com.ptut.expense.locale.NoteTone
import kotlinx.serialization.Serializable
import kotlin.time.Duration.Companion.days

/**
 * Format 9: the reader's choices in Settings. A restore replaces this phone's with them. Usage
 * ids, the last backup day and the app lock stay with the phone; the home travels in [LedgerBackup].
 * Two keep the safer side: an opt-out of usage counts, and a slip name the file lacks.
 */
@Serializable
data class BackupSettings(
    val backgroundImport: Boolean = true,
    val retentionDays: Int? = null,
    val moodByTimeOfDay: Boolean = true,
    val transparency: Boolean = true,
    val weeklyCheckIn: Boolean = true,
    val weeklyTargetCategoryId: String? = null,
    val weeklyTargetMinor: Long? = null,
    val slipOwnerName: String? = null,
    val slipOwnerCandidate: String? = null,
    val slipOwnerSeen: Int = 0,
    val noteTone: String? = null,
    val hiddenNoteWeek: String? = null,
    val shareUsage: Boolean = true,
    /** A [Language.tag]; null when the phone's own language decides. */
    val language: String? = null,
    val play: BackupPlayChoices = BackupPlayChoices(),
)

@Serializable
data class BackupPlayChoices(
    val on: Boolean = true,
    val run: Boolean = true,
    val guess: Boolean = true,
    val challenges: Boolean = true,
    val groupStamps: Boolean = true,
    val shareAmounts: Boolean = false,
    val weeklyReminder: Boolean = false,
    val tips: Boolean = true,
    val seenTips: List<String> = emptyList(),
    val welcomedOn: String? = null,
)

/** Mirrors `currency_rate`: [home] per one [currency], as an exact decimal. */
@Serializable
data class BackupRate(val currency: String, val home: String, val rateUnscaled: Long, val rateScale: Int, val updatedAtEpochMillis: Long)

/** Mirrors `seen_account`: a masked account of the reader's own, never the full number. */
@Serializable
data class BackupSeenAccount(val mask: String, val holder: String, val seenCount: Int, val lastSeenEpochMillis: Long)

fun AppChoices.toBackup(language: Language?) = BackupSettings(
    backgroundImport = backgroundImport,
    retentionDays = retention.inWholeDays.toInt(),
    moodByTimeOfDay = moodByTimeOfDay,
    transparency = transparency,
    weeklyCheckIn = weeklyCheckIn,
    weeklyTargetCategoryId = weeklyTarget?.categoryId,
    weeklyTargetMinor = weeklyTarget?.amount?.raw,
    slipOwnerName = slipOwner.name,
    slipOwnerCandidate = slipOwner.candidate,
    slipOwnerSeen = slipOwner.seen,
    noteTone = noteTone.name,
    hiddenNoteWeek = hiddenNoteWeek,
    shareUsage = shareUsage,
    language = language?.tag,
    play = BackupPlayChoices(
        on = play.on,
        run = play.run,
        guess = play.guess,
        challenges = play.challenges,
        groupStamps = play.groupStamps,
        shareAmounts = play.shareAmounts,
        weeklyReminder = play.weeklyReminder,
        tips = play.tips,
        seenTips = play.seenTips.sorted(),
        welcomedOn = play.welcomedOn,
    ),
)

/**
 * This phone's choices with the file's in their place. A value no build writes keeps the phone's,
 * and a weekly target on a category this phone does not hold is dropped, as a row's category is.
 */
fun AppChoices.restoredFrom(file: BackupSettings, knownCategories: Set<String>): AppChoices {
    val retention = file.retentionDays?.days?.takeIf { it in RetentionChoices } ?: retention
    val target = file.weeklyTargetCategoryId?.takeIf { it in knownCategories }?.let { id ->
        file.weeklyTargetMinor?.let { WeeklyTarget(categoryId = id, amount = Satang(it)) }
    }
    return copy(
        backgroundImport = file.backgroundImport,
        retention = retention,
        moodByTimeOfDay = file.moodByTimeOfDay,
        transparency = file.transparency,
        weeklyCheckIn = file.weeklyCheckIn,
        weeklyTarget = target,
        // A name this phone has learned stays when the file has none: without it every slip reads as money out.
        slipOwner = if (file.slipOwnerName == null && slipOwner.name != null) slipOwner else SlipOwner(file.slipOwnerName, file.slipOwnerCandidate, file.slipOwnerSeen),
        noteTone = NoteTone.entries.firstOrNull { it.name == file.noteTone } ?: noteTone,
        hiddenNoteWeek = file.hiddenNoteWeek,
        // An opt-out on either side wins, so a restore never turns usage counts back on.
        shareUsage = shareUsage && file.shareUsage,
        play = PlayChoices(
            on = file.play.on,
            run = file.play.run,
            guess = file.play.guess,
            challenges = file.play.challenges,
            groupStamps = file.play.groupStamps,
            shareAmounts = file.play.shareAmounts,
            weeklyReminder = file.play.weeklyReminder,
            tips = file.play.tips,
            // #145: restored rows were not found by this phone, so they get no "We found" card.
            seenTips = file.play.seenTips.toSet() + FIRST_FIND_SEEN,
            welcomedOn = file.play.welcomedOn,
        ),
    )
}
