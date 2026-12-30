package com.ptut.expense.play

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ptut.expense.domain.SUBSCRIPTION_STOP_MILLIS
import com.ptut.expense.domain.play.ObservePlayChoicesUseCase
import com.ptut.expense.domain.play.ObservePlayOnUseCase
import com.ptut.expense.domain.play.PlanPlayReminderUseCase
import com.ptut.expense.domain.play.PlayPart
import com.ptut.expense.domain.play.PlayTip
import com.ptut.expense.domain.play.SetPlayChoicesUseCase
import com.ptut.expense.domain.play.SetStampsOffUseCase
import com.ptut.expense.domain.runSuspendCatching
import com.ptut.expense.domain.settings.DEBT_NOT_NOW
import com.ptut.expense.domain.settings.FIRST_FIND_SEEN
import com.ptut.expense.domain.settings.PAYMENT_ASKED
import com.ptut.expense.domain.settings.PlayChoices
import com.ptut.expense.domain.settings.THAI_SLIPS_SEEN
import com.ptut.expense.locale.AppText
import com.ptut.expense.locale.PlaySettingsCopy
import com.ptut.expense.ui.ToastMessage
import com.ptut.expense.ui.ToastMessages
import com.ptut.expense.ui.ToastTone
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** p22's switches. The row's identity, as `SettingsAction` is for Settings. */
enum class PlaySetting { Master, Run, Guess, Challenges, GroupStamps, ShareAmounts, WeeklyReminder, Tips }

data class PlaySettingRowUiModel(val id: PlaySetting, val name: String, val line: String, val on: Boolean)

data class PlaySettingsGroupUiModel(val title: String, val rows: List<PlaySettingRowUiModel>)

/** [groups] and [footer] are empty while the master is off: p22 then shows the master alone. */
data class PlaySettingsUiState(
    val title: String,
    val master: PlaySettingRowUiModel,
    val groups: List<PlaySettingsGroupUiModel>,
    val footer: String?,
    /** "See all tips again" under the Help and tips group; null while tips are not offered or play is off. */
    val tipsAgain: TipsAgainUiModel? = null,
)

data class TipsAgainUiModel(val name: String, val line: String)

/**
 * #83, Settings › Play (p22). A row shows only when this build offers its part (D17), and every
 * switch writes the stored set at once, so there is nothing to save.
 */
class PlaySettingsViewModel(
    private val observeChoices: ObservePlayChoicesUseCase,
    private val setChoices: SetPlayChoicesUseCase,
    /** Whether this build offers a part (D17), before the reader's switches. */
    private val playOn: ObservePlayOnUseCase,
    /** D5: the group opt-out follows the switch to every group. Null in a graph with no shared groups. */
    private val setStampsOff: SetStampsOffUseCase? = null,
    /** D15: the weekly reminder is planned again whenever a switch it depends on moves. */
    private val planReminder: PlanPlayReminderUseCase? = null,
    private val toasts: ToastMessages? = null,
) : ViewModel() {

    val uiState: StateFlow<PlaySettingsUiState> = observeChoices()
        .map(::state)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(SUBSCRIPTION_STOP_MILLIS), state(observeChoices.now()))

    fun set(setting: PlaySetting, on: Boolean) {
        write(setting, on)
        // The master switch sits above both: off, the groups hear the opt-out and the reminder is dropped.
        if (setting in STAMP_SETTINGS) setStampsOff?.let { apply -> follow(setting, on) { apply() } }
        if (setting in REMINDER_SETTINGS) planReminder?.let { plan -> follow(setting, on) { plan() } }
    }

    /** The phone refused notifications, so the reminder switch stays off and says why. */
    fun reminderRefused() {
        viewModelScope.launch { toasts?.show(ToastMessage(AppText.copy.play.reminder.needsNotifications, tone = ToastTone.Error)) }
    }

    /** A switch whose follow-up failed goes back, so it never shows a state the groups or reminder lack. */
    private fun follow(setting: PlaySetting, on: Boolean, work: suspend () -> Unit) {
        viewModelScope.launch {
            runSuspendCatching { work() }.onFailure {
                write(setting, !on)
                toasts?.show(ToastMessage(AppText.copy.common.notDone, tone = ToastTone.Error))
            }
        }
    }

    private fun write(setting: PlaySetting, on: Boolean) {
        setChoices { choices ->
            when (setting) {
                PlaySetting.Master -> choices.copy(on = on)
                PlaySetting.Run -> choices.copy(run = on)
                PlaySetting.Guess -> choices.copy(guess = on)
                PlaySetting.Challenges -> choices.copy(challenges = on)
                PlaySetting.GroupStamps -> choices.copy(groupStamps = on)
                PlaySetting.ShareAmounts -> choices.copy(shareAmounts = on)
                PlaySetting.WeeklyReminder -> choices.copy(weeklyReminder = on)
                PlaySetting.Tips -> choices.copy(tips = on)
            }
        }
    }

    /** Every tip shows again, and tips come back on if they were skipped. */

    /** What was put away on Today and when I asked a friend to pay are kept with the tips but are not tips (#145, #143). */
    fun showTipsAgain() = setChoices {
        it.copy(tips = true, seenTips = it.seenTips.filterTo(HashSet()) { tip -> NOT_TIPS.any(tip::startsWith) })
    }

    private fun offered(part: PlayPart): Boolean = playOn.offered(part)

    private fun state(choices: PlayChoices, text: PlaySettingsCopy = AppText.copy.play.settings): PlaySettingsUiState {
        val master = PlaySettingRowUiModel(
            id = PlaySetting.Master,
            name = text.title,
            line = if (choices.on) text.masterOn else text.masterOff,
            on = choices.on,
        )
        if (!choices.on) return PlaySettingsUiState(text.title, master, groups = emptyList(), footer = null)
        val groups = listOf(
            PlaySettingsGroupUiModel(
                text.onToday,
                listOfNotNull(
                    PlaySettingRowUiModel(PlaySetting.Run, text.run, text.runLine, choices.run).takeIf { offered(PlayPart.Run) },
                    PlaySettingRowUiModel(PlaySetting.Guess, text.guess, text.guessLine, choices.guess).takeIf { offered(PlayPart.Guess) },
                    PlaySettingRowUiModel(PlaySetting.Challenges, text.challenges, text.challengesLine, choices.challenges)
                        .takeIf { offered(PlayPart.Challenge) },
                ),
            ),
            PlaySettingsGroupUiModel(
                text.inGroups,
                listOfNotNull(
                    PlaySettingRowUiModel(PlaySetting.GroupStamps, text.groupStamps, text.groupStampsLine, choices.groupStamps)
                        .takeIf { offered(PlayPart.AllSquare) || offered(PlayPart.Awards) },
                ),
            ),
            PlaySettingsGroupUiModel(
                text.sharing,
                listOfNotNull(
                    PlaySettingRowUiModel(PlaySetting.ShareAmounts, text.shareAmounts, text.shareAmountsLine, choices.shareAmounts)
                        .takeIf { offered(PlayPart.Story) || offered(PlayPart.TripRecap) },
                    PlaySettingRowUiModel(PlaySetting.WeeklyReminder, text.reminder, text.reminderLine, choices.weeklyReminder)
                        .takeIf { offered(PlayPart.Reminder) },
                ),
            ),
        ).filter { it.rows.isNotEmpty() }
        val tipsText = AppText.copy.play.tips
        val tips = PlaySettingsGroupUiModel(tipsText.group, listOf(PlaySettingRowUiModel(PlaySetting.Tips, tipsText.show, tipsText.showLine, choices.tips)))
            .takeIf { playOn.tipsOffered() && PlayTip.entries.any { offered(it.part) } }
        return PlaySettingsUiState(
            title = text.title,
            master = master,
            groups = groups + listOfNotNull(tips),
            footer = text.footer,
            tipsAgain = tips?.let { TipsAgainUiModel(tipsText.again, tipsText.againLine) },
        )
    }
}

private val NOT_TIPS = setOf(FIRST_FIND_SEEN, THAI_SLIPS_SEEN, DEBT_NOT_NOW, PAYMENT_ASKED)

private val STAMP_SETTINGS = setOf(PlaySetting.Master, PlaySetting.GroupStamps)

/** The reminder only fires for a week with a guess to make, so Guess going off drops it too. */
private val REMINDER_SETTINGS = setOf(PlaySetting.Master, PlaySetting.Guess, PlaySetting.WeeklyReminder)
