package com.aryan.expensetracker.core.prefs

import com.aryan.expensetracker.core.config.AppConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

// the theme choice as observable state: Settings writes it, MainActivity recolours on the next frame, no restart
class ThemeSetting(private val appPrefs: AppPrefs) {
    private val modeState = MutableStateFlow(appPrefs.getThemeMode())
    val mode: StateFlow<String> = modeState

    fun set(mode: String) {
        appPrefs.setThemeMode(mode)
        modeState.value = mode
    }
}

// SYSTEM follows the phone; an unknown stored value is treated as SYSTEM
fun isDarkFor(mode: String, isSystemDark: Boolean): Boolean {
    if (mode == AppConfig.THEME_DARK) return true
    if (mode == AppConfig.THEME_LIGHT) return false
    return isSystemDark
}
