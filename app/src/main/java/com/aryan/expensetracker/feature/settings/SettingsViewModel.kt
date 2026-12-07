package com.aryan.expensetracker.feature.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.aryan.expensetracker.BuildConfig
import com.aryan.expensetracker.core.AppContainer
import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.prefs.AppPrefs
import com.aryan.expensetracker.core.prefs.ThemeSetting
import com.aryan.expensetracker.core.prefs.isDarkMode
import com.aryan.expensetracker.core.result.AppResult
import com.aryan.expensetracker.pipeline.capture.InboxBankCounter
import com.aryan.expensetracker.pipeline.capture.InboxCatchUpScheduler
import com.aryan.expensetracker.pipeline.capture.InboxRestart
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val NOTICE_REREAD = "Reading your inbox again. New rows appear in the log."
private const val NOTICE_DELETED = "All data deleted. Reading your inbox again."
private const val NOTICE_DELETE_FAILED = "Could not delete. Nothing was changed."

data class SettingsDeps(
    val appPrefs: AppPrefs,
    val themeSetting: ThemeSetting,
    val bankCounter: InboxBankCounter,
    val inboxRestart: InboxRestart,
    val dataReset: DataReset,
    val hasBuiltInKey: Boolean,
    val appContext: Context,
)

data class SettingsUiState(
    val name: String = "",
    val isDarkMode: Boolean = false,
    val isCaptureOn: Boolean = true,
    val hasSmsPermission: Boolean = false,
    val bankCounts: Map<String, Int> = emptyMap(),
    val disabledBankIds: Set<String> = emptySet(),
    val savedKey: String = "",
    val isKeyShown: Boolean = false,
    val hasBuiltInKey: Boolean = false,
    val notice: String? = null,
)

class SettingsViewModel(private val deps: SettingsDeps) : ViewModel() {
    private val appPrefs = deps.appPrefs
    private val uiState = MutableStateFlow(SettingsUiState(hasBuiltInKey = deps.hasBuiltInKey))
    val state: StateFlow<SettingsUiState> = uiState

    // on every resume: the user may have changed permissions, switched banks or got new sms meanwhile
    fun refresh(hasPermission: Boolean) {
        uiState.update {
            it.copy(
                name = appPrefs.getProfileName(),
                isDarkMode = isDarkMode(deps.themeSetting.mode.value),
                isCaptureOn = appPrefs.isSmsCaptureOn(),
                hasSmsPermission = hasPermission,
                disabledBankIds = appPrefs.getDisabledBankIds(),
                savedKey = appPrefs.getGeminiApiKey(),
            )
        }
        viewModelScope.launch {
            val counts = deps.bankCounter.countByBank()
            val bankCounts = if (counts is AppResult.Success) counts.data else emptyMap()
            uiState.update { it.copy(bankCounts = bankCounts) }
        }
    }

    fun rename(name: String) {
        val trimmed = name.trim().take(AppConfig.PROFILE_NAME_MAX_CHARS)
        appPrefs.setProfileName(trimmed)
        uiState.update { it.copy(name = trimmed) }
    }

    fun setDarkMode(isDark: Boolean) {
        deps.themeSetting.set(themeModeFor(isDark))
        uiState.update { it.copy(isDarkMode = isDark) }
    }

    // the read mark did not move while off, so a normal catch-up picks up everything that arrived meanwhile
    fun setCaptureOn(isOn: Boolean) {
        appPrefs.setSmsCaptureOn(isOn)
        uiState.update { it.copy(isCaptureOn = isOn) }
        if (isOn) InboxCatchUpScheduler.enqueue(deps.appContext)
    }

    // a blank key clears the saved one, so the build's key (if any) applies again
    fun saveKey(key: String) {
        val trimmed = key.trim()
        appPrefs.setGeminiApiKey(trimmed)
        uiState.update { it.copy(savedKey = trimmed, isKeyShown = false) }
    }

    fun toggleKeyShown() {
        uiState.update { it.copy(isKeyShown = !it.isKeyShown) }
    }

    fun reReadInbox() {
        deps.inboxRestart.restart()
        uiState.update { it.copy(notice = NOTICE_REREAD) }
    }

    // prefs are reset by the delete, so the screen re-reads them afterwards; the key and theme survive it
    fun deleteAll() {
        viewModelScope.launch {
            val result = deps.dataReset.deleteEverything()
            val notice = if (result is AppResult.Success) NOTICE_DELETED else NOTICE_DELETE_FAILED
            refresh(uiState.value.hasSmsPermission)
            uiState.update { it.copy(notice = notice) }
        }
    }

    companion object {
        fun factory(container: AppContainer, appContext: Context): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val deps = SettingsDeps(
                    container.appPrefs, container.themeSetting, container.bankCounter, container.inboxRestart,
                    container.dataReset, BuildConfig.GEMINI_API_KEY.isNotBlank(), appContext,
                )
                SettingsViewModel(deps)
            }
        }
    }
}
