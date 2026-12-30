package com.ptut.expense.di

import com.ptut.expense.data.local.LedgerGate
import com.ptut.expense.data.local.OldLedger
import com.ptut.expense.data.local.PtutDatabase
import com.ptut.expense.locale.appLockCopy
import com.ptut.expense.platform.lock.AppLock
import com.ptut.expense.platform.lock.DeviceAuth
import com.ptut.expense.platform.lock.passes
import com.ptut.expense.recovery.OldLedgersViewModel
import com.ptut.expense.recovery.RecoveryExportViewModel
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.core.scope.Scope
import org.koin.dsl.module

/** The screen shown instead of the shell when the ledger did not open, and the one for the ledgers kept since. */
val recoveryModule: Module = module {
    viewModel { asked ->
        // The old ledger that was picked, or none on the recovery screen.
        val picked = asked.getOrNull<OldLedger>()
        RecoveryExportViewModel(
            readLedger = { get<LedgerGate<PtutDatabase>>().run { if (picked == null) exportKeptCopy() else exportOld(picked) } },
            ownerPresent = ownerCheck(),
        )
    }
    viewModel { OldLedgersViewModel(gate = get<LedgerGate<PtutDatabase>>()) }
}

/** Before a file with the whole ledger leaves the app. Asks nothing while App lock is off. */
internal fun Scope.ownerCheck(): suspend () -> Boolean = { !get<AppLock>().isOn || get<DeviceAuth>().passes(appLockCopy().exportReason) }
