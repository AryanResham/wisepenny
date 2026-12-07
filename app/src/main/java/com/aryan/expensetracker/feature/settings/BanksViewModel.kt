package com.aryan.expensetracker.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.aryan.expensetracker.core.AppContainer
import com.aryan.expensetracker.core.prefs.AppPrefs
import com.aryan.expensetracker.core.result.AppResult
import com.aryan.expensetracker.pipeline.capture.InboxBankCounter
import com.aryan.expensetracker.pipeline.capture.InboxRestart
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

// counts is null while counting; hasPermission false means the counts could not be read at all
data class BanksUiState(
    val counts: Map<String, Int>? = null,
    val hasPermission: Boolean = true,
    val disabledBankIds: Set<String> = emptySet(),
)

class BanksViewModel(
    private val appPrefs: AppPrefs,
    private val bankCounter: InboxBankCounter,
    private val inboxRestart: InboxRestart,
) : ViewModel() {
    private val uiState = MutableStateFlow(BanksUiState(disabledBankIds = appPrefs.getDisabledBankIds()))
    val state: StateFlow<BanksUiState> = uiState

    fun refresh() {
        uiState.update { it.copy(counts = null, disabledBankIds = appPrefs.getDisabledBankIds()) }
        viewModelScope.launch {
            val result = bankCounter.countByBank()
            if (result is AppResult.Success) {
                uiState.update { it.copy(counts = result.data, hasPermission = true) }
            } else {
                uiState.update { it.copy(counts = emptyMap(), hasPermission = false) }
            }
        }
    }

    // a bank switched off was skipped while the read mark moved on, so switching it on re-reads; hashes stop repeats
    fun setBankOn(id: String, isOn: Boolean) {
        val disabled = if (isOn) appPrefs.getDisabledBankIds() - id else appPrefs.getDisabledBankIds() + id
        appPrefs.setDisabledBankIds(disabled)
        uiState.update { it.copy(disabledBankIds = disabled) }
        if (isOn) inboxRestart.restart()
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer { BanksViewModel(container.appPrefs, container.bankCounter, container.inboxRestart) }
        }
    }
}
