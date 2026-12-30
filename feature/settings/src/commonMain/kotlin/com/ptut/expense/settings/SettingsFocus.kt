package com.ptut.expense.settings

import com.ptut.expense.domain.ImportFix

/**
 * The lever that owns each fix, in one place so Today's notice and Settings cannot disagree about
 * which row the reader was sent to.
 */
fun ImportFix.owningRow(): SettingsAction = when (this) {
    ImportFix.GrantPhotoAccess, ImportFix.AllowAllPhotos -> SettingsAction.SlipSource
    ImportFix.ResumeWatching -> SettingsAction.BackgroundImport
}

/**
 * Whether the row opens a screen. The two switches flip in place (#121, #123). The app module maps
 * each row that opens one to its route, in `SettingsRoutes.kt`.
 */
fun SettingsAction.opensScreen(): Boolean = when (this) {
    SettingsAction.MoodByTimeOfDay, SettingsAction.WeeklyCheckIn, SettingsAction.SlipNotices, SettingsAction.EveningSummary, SettingsAction.EveningTime, SettingsAction.Transparency, SettingsAction.AppLock, SettingsAction.ShareUsage, SettingsAction.SlipOwner, SettingsAction.NoteTone -> false

    SettingsAction.Slips,
    SettingsAction.Notifications,
    SettingsAction.Money,
    SettingsAction.Goals,
    SettingsAction.Safety,
    SettingsAction.Advanced,
    SettingsAction.SlipSource,
    SettingsAction.BackgroundImport,
    SettingsAction.KeepFailedSlips,
    SettingsAction.Activity,
    SettingsAction.Categories,
    SettingsAction.ShopRules,
    SettingsAction.ExportLedger,
    SettingsAction.ImportLedger,
    SettingsAction.OldLedger,
    SettingsAction.Timezone,
    SettingsAction.HomeCurrency,
    SettingsAction.Language,
    SettingsAction.Assistant,
    // The phone's own "add this" question opens over Settings.
    SettingsAction.AddWidget,
    SettingsAction.AddTile,
    SettingsAction.Feedback,
    SettingsAction.RateApp,
    SettingsAction.ShareApp,
    SettingsAction.Licences,
    SettingsAction.Play,
    SettingsAction.GoalJar,
    // Sheets over Settings, with no switch on the row, so the row's tap opens them.
    SettingsAction.SharedAccount,
    SettingsAction.Help,
    -> true
}
