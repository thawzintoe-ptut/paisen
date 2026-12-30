package com.ptut.expense.recovery

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ptut.expense.data.local.LedgerGate
import com.ptut.expense.data.local.OldLedger
import com.ptut.expense.data.local.PtutDatabase
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The ledgers that would not open and are still on the phone. Sharing one is [RecoveryExportViewModel]'s. */
class OldLedgersViewModel(
    private val gate: LedgerGate<PtutDatabase>,
    private val work: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {

    val ledgers: StateFlow<List<OldLedger>> = gate.oldLedgers

    private val failed = MutableStateFlow(false)
    val deleteFailed: StateFlow<Boolean> = failed.asStateFlow()

    init {
        viewModelScope.launch(work) { gate.dropSpares() }
    }

    fun delete(ledger: OldLedger) {
        viewModelScope.launch { failed.value = !withContext(work) { gate.deleteOld(ledger) } }
    }
}
