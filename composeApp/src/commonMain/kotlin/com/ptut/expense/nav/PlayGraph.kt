package com.ptut.expense.nav

import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.ptut.expense.domain.play.PlayTip
import com.ptut.expense.play.ChallengeView
import com.ptut.expense.play.ChallengeViewModel
import com.ptut.expense.play.CloseMonthView
import com.ptut.expense.play.CloseMonthViewModel
import com.ptut.expense.play.DailyQuestionView
import com.ptut.expense.play.DailyQuestionViewModel
import com.ptut.expense.play.GoalJarView
import com.ptut.expense.play.GoalJarViewModel
import com.ptut.expense.play.GuessView
import com.ptut.expense.play.GuessViewModel
import com.ptut.expense.play.JarSheetActions
import com.ptut.expense.play.MoneyScoreView
import com.ptut.expense.play.MoneyScoreViewModel
import com.ptut.expense.play.MonthStoryView
import com.ptut.expense.play.MonthStoryViewModel
import com.ptut.expense.play.PlaySettingsView
import com.ptut.expense.play.PlaySettingsViewModel
import com.ptut.expense.play.StampBookView
import com.ptut.expense.play.StampBookViewModel
import com.ptut.expense.play.StampRevealView
import com.ptut.expense.play.StampRevealViewModel
import com.ptut.expense.shared.rememberBankApps
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** Play's screens (#82). */
internal fun NavGraphBuilder.playRoutes(nav: NavHostController) {
    composable<PtutRoute.PlaySettings> { entry ->
        val play = koinViewModel<PlaySettingsViewModel>()
        val state by play.uiState.collectAsStateWithLifecycle()
        PlaySettingsView(uiState = state, onSet = play::set, onBack = { nav.popFrom(entry) }, onShowTipsAgain = play::showTipsAgain, onReminderRefused = play::reminderRefused)
    }

    composable<PtutRoute.StampReveal> { entry ->
        val stampId = entry.toRoute<PtutRoute.StampReveal>().stampId
        val reveal = koinViewModel<StampRevealViewModel> { parametersOf(stampId) }
        val state by reveal.uiState.collectAsStateWithLifecycle()
        StampRevealView(uiState = state, onTurn = reveal::turn, onDone = { nav.popFrom(entry) }, onBack = { nav.popFrom(entry) }, tip = playTip(PlayTip.Stamp))
    }

    composable<PtutRoute.StampBook> { entry ->
        val book = koinViewModel<StampBookViewModel>()
        val state by book.uiState.collectAsStateWithLifecycle()
        StampBookView(uiState = state, onBack = { nav.popFrom(entry) })
    }

    composable<PtutRoute.DailyQuestion> { entry ->
        val question = koinViewModel<DailyQuestionViewModel>()
        val state by question.uiState.collectAsStateWithLifecycle()
        DailyQuestionView(
            uiState = state,
            onPick = question::pick,
            onOpenStamp = { nav.navigate(PtutRoute.StampReveal(it)) { launchSingleTop = true } },
            onBack = { nav.popFrom(entry) },
        )
    }

    composable<PtutRoute.Guess> { entry ->
        val monday = entry.toRoute<PtutRoute.Guess>().monday
        val guess = koinViewModel<GuessViewModel> { parametersOf(monday) }
        val state by guess.uiState.collectAsStateWithLifecycle()
        GuessView(
            tip = playTip(PlayTip.Guess),
            uiState = state,
            onNudge = guess::nudge,
            onSet = guess::set,
            onReveal = guess::reveal,
            onSeeWeek = { from, to -> nav.navigate(PtutRoute.LedgerSlice(from, to)) { launchSingleTop = true } },
            onBack = { nav.popFrom(entry) },
        )
    }

    composable<PtutRoute.WeekChallenge> { entry ->
        val challenge = koinViewModel<ChallengeViewModel>()
        val state by challenge.uiState.collectAsStateWithLifecycle()
        ChallengeView(uiState = state, onPick = challenge::pick, onBack = { nav.popFrom(entry) })
    }

    composable<PtutRoute.GoalJar> { entry ->
        val route = entry.toRoute<PtutRoute.GoalJar>()
        // Koin's parameters do not carry a null, so a missing one travels as "".
        val jar = koinViewModel<GoalJarViewModel> { parametersOf(route.goalId.orEmpty(), route.name.orEmpty(), route.target.orEmpty(), route.putIn) }
        val state by jar.uiState.collectAsStateWithLifecycle()
        val banks = rememberBankApps()
        val kPlus = remember(banks) { banks.find(K_PLUS) }
        GoalJarView(
            tip = playTip(PlayTip.Jar),
            uiState = state,
            onName = jar::setName,
            onTarget = jar::setTarget,
            onSave = jar::save,
            onEdit = jar::edit,
            onPutIn = jar::openPutIn,
            onRemoveDeposit = jar::remove,
            onArchive = { jar.archive { nav.popFrom(entry) } },
            onBack = { nav.popFrom(entry) },
            sheet = JarSheetActions(
                onDismiss = jar::dismissSheet,
                onPick = jar::pick,
                onMoved = jar::moved,
                // J03: no button where this phone has no K PLUS; the slip still fills the jar.
                onOpenBank = kPlus?.let { app -> { banks.open(app) } },
                onPickAccount = jar::pickAccount,
                onUseAccount = jar::useAccount,
            ),
            onFillFrom = jar::fillFrom,
            onChangeAccount = jar::changeAccount,
        )
    }

    composable<PtutRoute.MonthStory> { entry ->
        val month = entry.toRoute<PtutRoute.MonthStory>().month
        val story = koinViewModel<MonthStoryViewModel> { parametersOf(month) }
        val state by story.uiState.collectAsStateWithLifecycle()
        MonthStoryView(uiState = state, onNext = { if (!story.next()) nav.popFrom(entry) }, onBack = { nav.popFrom(entry) })
    }

    composable<PtutRoute.CloseMonth> { entry ->
        val month = entry.toRoute<PtutRoute.CloseMonth>().month
        val close = koinViewModel<CloseMonthViewModel> { parametersOf(month) }
        val state by close.uiState.collectAsStateWithLifecycle()
        CloseMonthView(
            uiState = state,
            onNext = close::next,
            onSeal = close::seal,
            onOpenSlips = { nav.navigate(PtutRoute.Review) { launchSingleTop = true } },
            onBack = { nav.popFrom(entry) },
        )
    }

    composable<PtutRoute.MoneyScore> { entry ->
        val score = koinViewModel<MoneyScoreViewModel>()
        val state by score.uiState.collectAsStateWithLifecycle()
        MoneyScoreView(uiState = state, onBack = { nav.popFrom(entry) })
    }
}

/** The bank app J03 opens, by the name [rememberBankApps] lists it under. */
private const val K_PLUS = "K PLUS"
