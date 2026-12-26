package com.ptut.expense.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ptut.expense.domain.settings.EnableAppLockUseCase
import com.ptut.expense.domain.usage.UsageEvent
import com.ptut.expense.domain.usage.UsageFlag
import com.ptut.expense.domain.usage.UsageKey
import com.ptut.expense.domain.usage.UsageLog
import com.ptut.expense.domain.usage.UsageSetting
import com.ptut.expense.domain.usage.UsageStep
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** App lock, offered once between first run and Today. Either answer ends it; a cancelled check does not. */
class LockOfferViewModel(
    private val onboarding: Onboarding,
    private val enableAppLock: EnableAppLockUseCase,
    private val usage: UsageLog = UsageLog.None,
) : ViewModel() {

    private var check: Job? = null

    init {
        usage.log(UsageEvent.OnboardingStep, mapOf(UsageKey.Step to UsageStep.Lock))
    }

    /** [onTurnedOn] runs before Today opens, so the check just passed is not asked for again. */
    fun turnOn(authenticate: suspend () -> Boolean, onTurnedOn: () -> Unit = {}) {
        if (check?.isActive == true) return
        check = viewModelScope.launch {
            if (!enableAppLock(authenticate)) return@launch
            usage.log(UsageEvent.SettingChanged, mapOf(UsageKey.Setting to UsageSetting.AppLock), mapOf(UsageFlag.On to true))
            onTurnedOn()
            onboarding.lockAnswered()
        }
    }

    /** Drops a check still open, so it cannot turn the lock on after a no. */
    fun notNow() {
        check?.cancel()
        onboarding.lockAnswered()
    }
}
