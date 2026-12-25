package com.ptut.expense.nav

import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import com.ptut.expense.domain.usage.UsageScreen
import kotlin.reflect.KClass

/**
 * Which screen a route counts as. Only the route's type is read, never its arguments, so a
 * transaction, slip, group or shop id in a route cannot reach a count.
 */
internal val usageScreens: List<Pair<KClass<out PtutRoute>, UsageScreen>> = listOf(
    PtutRoute.Today::class to UsageScreen.Today,
    PtutRoute.Reports::class to UsageScreen.Reports,
    PtutRoute.Ledger::class to UsageScreen.History,
    PtutRoute.LedgerSlice::class to UsageScreen.History,
    PtutRoute.DayReceipt::class to UsageScreen.History,
    PtutRoute.Settings::class to UsageScreen.Settings,
    PtutRoute.SettingsTopic::class to UsageScreen.Settings,
    PtutRoute.SettingsAdvanced::class to UsageScreen.Advanced,
    PtutRoute.Review::class to UsageScreen.ToCheck,
    PtutRoute.ConfirmSlip::class to UsageScreen.CheckSlip,
    PtutRoute.TransactionDetail::class to UsageScreen.Detail,
    PtutRoute.EditTransaction::class to UsageScreen.Edit,
    PtutRoute.ShopRule::class to UsageScreen.Rules,
    PtutRoute.Categories::class to UsageScreen.Categories,
    PtutRoute.EditCategory::class to UsageScreen.Categories,
    PtutRoute.Activity::class to UsageScreen.ImportLog,
    PtutRoute.ExportData::class to UsageScreen.Backup,
    PtutRoute.ImportData::class to UsageScreen.Backup,
    PtutRoute.Shared::class to UsageScreen.Shared,
    PtutRoute.SharedGroup::class to UsageScreen.Group,
    PtutRoute.AddSharedExpense::class to UsageScreen.Group,
    PtutRoute.WhoPaysWhom::class to UsageScreen.Group,
    PtutRoute.RecordPayment::class to UsageScreen.Group,
    PtutRoute.PlaySettings::class to UsageScreen.Play,
    PtutRoute.GoalJar::class to UsageScreen.GoalJar,
)

internal fun NavDestination.usageScreen(): UsageScreen =
    usageScreens.firstOrNull { (route, _) -> hasRoute(route) }?.second ?: UsageScreen.Other
