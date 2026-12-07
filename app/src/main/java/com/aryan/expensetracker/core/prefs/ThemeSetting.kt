package com.aryan.expensetracker.core.prefs

import android.content.Context
import android.content.res.Configuration
import com.aryan.expensetracker.core.config.AppConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

// the theme as observable state: Settings flips it, MainActivity recolours on the next frame, no restart
class ThemeSetting(private val appPrefs: AppPrefs, isPhoneDark: Boolean) {
    private val modeState = MutableStateFlow(resolveStoredMode(isPhoneDark))
    val mode: StateFlow<String> = modeState

    fun set(mode: String) {
        appPrefs.setThemeMode(mode)
        modeState.value = mode
    }

    // an old "follow the phone" choice, or none yet, is fixed once to what the phone shows now and saved
    private fun resolveStoredMode(isPhoneDark: Boolean): String {
        val stored = appPrefs.getThemeMode()
        val resolved = resolveThemeMode(stored, isPhoneDark)
        if (resolved != stored) appPrefs.setThemeMode(resolved)
        return resolved
    }
}

// only LIGHT and DARK survive; anything else (the retired SYSTEM, unset, garbage) takes the phone's current theme
fun resolveThemeMode(stored: String, isPhoneDark: Boolean): String {
    if (stored == AppConfig.THEME_LIGHT || stored == AppConfig.THEME_DARK) return stored
    return if (isPhoneDark) AppConfig.THEME_DARK else AppConfig.THEME_LIGHT
}

fun isDarkMode(mode: String): Boolean = mode == AppConfig.THEME_DARK

fun isPhoneInDarkMode(context: Context): Boolean =
    (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
