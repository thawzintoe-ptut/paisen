package com.ptut.expense.settings

import com.ptut.expense.domain.ImportFix
import com.ptut.expense.nav.PtutRoute

/** Settings, opened at the row that owns this fix rather than at the top of the screen. */
fun ImportFix.settingsRoute(): PtutRoute.Settings = PtutRoute.Settings(owningRow().name)

/** The row [PtutRoute.Settings] was opened at, or null when the bar opened it. */
fun PtutRoute.Settings.focusedRow(): SettingsAction? = focusRow.toSettingsAction()

/** The row Advanced was opened for, carried on from Settings (#101). */
fun PtutRoute.SettingsAdvanced.focusedRow(): SettingsAction? = focusRow.toSettingsAction()

private fun String?.toSettingsAction(): SettingsAction? = this?.let { name -> SettingsAction.entries.firstOrNull { it.name == name } }

/**
 * Where each row goes.
 *
 * Exhaustive on purpose: a row added to [SettingsAction] without a destination is a compile error
 * here rather than a tap that does nothing on a screen where every other row opens something.
 */
fun SettingsAction.destination(): PtutRoute? = when (this) {
    // The graph adds the open goal's id, which the row's state holds.
    SettingsAction.GoalJar -> PtutRoute.GoalJar()

    SettingsAction.Advanced -> PtutRoute.SettingsAdvanced()

    SettingsAction.SlipSource -> PtutRoute.PhotoFolders

    SettingsAction.BackgroundImport -> PtutRoute.BackgroundImport

    SettingsAction.KeepFailedSlips -> PtutRoute.KeepFailedSlips

    SettingsAction.Activity -> PtutRoute.Activity

    SettingsAction.Categories, SettingsAction.ShopRules -> PtutRoute.Categories

    // Switches with no screen behind them: the row's tap flips it (#121, #123).
    SettingsAction.MoodByTimeOfDay, SettingsAction.WeeklyCheckIn, SettingsAction.SlipNotices, SettingsAction.EveningSummary, SettingsAction.EveningTime, SettingsAction.Transparency, SettingsAction.AppLock, SettingsAction.ShareUsage, SettingsAction.SlipOwner, SettingsAction.NoteTone -> null

    SettingsAction.ExportLedger -> PtutRoute.ExportData

    SettingsAction.ImportLedger -> PtutRoute.ImportData

    SettingsAction.Timezone -> PtutRoute.Timezone

    SettingsAction.HomeCurrency -> PtutRoute.HomeCurrency

    SettingsAction.Language -> PtutRoute.Language

    SettingsAction.Assistant -> PtutRoute.AssistantModel

    // No screen: the shell opens the phone's mail app with [feedbackMail].
    SettingsAction.Feedback -> null

    // No screen: the store app, or the share sheet with the store link.
    SettingsAction.RateApp, SettingsAction.ShareApp -> null

    SettingsAction.Licences -> PtutRoute.Licences

    SettingsAction.Play -> PtutRoute.PlaySettings

    // Sheets over Settings, not screens: the sign-in sheet, and the small help list.
    SettingsAction.SharedAccount, SettingsAction.Help -> null
}
