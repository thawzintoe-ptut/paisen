package com.ptut.expense.recovery

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ptut.expense.domain.backup.RescueFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class RecoveryExportUiState(
    /** True from the tap until the file is ready, so a second tap starts nothing. */
    val busy: Boolean = false,
    /** True while the password locks the file, which takes a second or more. */
    val locking: Boolean = false,
    val failed: Boolean = false,
)

/** Sends out a ledger that did not open: the phone's own check, then the password, then the caller shares the file. */
class RecoveryExportViewModel(
    private val readLedger: () -> ByteArray?,
    /** The phone's own check while App lock is on. True when nothing has to be asked. */
    private val ownerPresent: suspend () -> Boolean,
    private val work: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {

    private val state = MutableStateFlow(RecoveryExportUiState())
    val uiState: StateFlow<RecoveryExportUiState> = state.asStateFlow()

    private var export: Job? = null

    fun export(password: String, onLocked: (ByteArray) -> Unit) {
        if (export?.isActive == true) return
        state.value = RecoveryExportUiState(busy = true)
        export = viewModelScope.launch {
            var failed = false
            try {
                if (!ownerPresent()) return@launch
                state.value = RecoveryExportUiState(busy = true, locking = true)
                onLocked(withContext(work) { RescueFile.lock(checkNotNull(readLedger()) { "No ledger was kept" }, password) })
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                failed = true
            } finally {
                state.value = RecoveryExportUiState(failed = failed)
            }
        }
    }

    /** The sheet was closed, so a file still being locked is not shared after all. */
    fun cancel() {
        export?.cancel()
        state.value = RecoveryExportUiState()
    }
}
