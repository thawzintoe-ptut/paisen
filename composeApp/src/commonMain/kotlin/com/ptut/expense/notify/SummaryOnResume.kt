package com.ptut.expense.notify

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ptut.expense.domain.runSuspendCatching
import com.ptut.expense.domain.settings.AppSettings
import kotlinx.coroutines.flow.MutableStateFlow
import org.koin.compose.getKoin

/** #142: an open is a look at the day, so each resume plans the summaries again, as the switch does. */
@Composable
internal fun SummaryOnResume() {
    val koin = getKoin()
    val plan = remember(koin) { koin.getOrNull<PlanEveningSummaryUseCase>() } ?: return
    val settings = remember(koin) { koin.getOrNull<AppSettings>() }
    val choices by (settings?.choices ?: remember { MutableStateFlow(null) }).collectAsStateWithLifecycle()
    var resumes by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(plan) {
        resumes++
        onPauseOrDispose { }
    }
    LaunchedEffect(plan, resumes, choices?.eveningSummary, choices?.eveningSummaryMinutes) {
        runSuspendCatching { plan() }
    }
}
