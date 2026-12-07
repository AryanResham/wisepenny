package com.aryan.expensetracker.core.prefs

import com.aryan.expensetracker.core.config.AppConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeSettingTest {

    @Test
    fun aSavedLightOrDarkIsKeptWhateverThePhoneShows() {
        assertEquals(AppConfig.THEME_DARK, resolveThemeMode(AppConfig.THEME_DARK, isPhoneDark = false))
        assertEquals(AppConfig.THEME_LIGHT, resolveThemeMode(AppConfig.THEME_LIGHT, isPhoneDark = true))
    }

    // the retired SYSTEM value, an unset pref and garbage are all fixed once to the phone's current theme
    @Test
    fun anythingElseTakesThePhonesThemeOnce() {
        for (stored in listOf("SYSTEM", "", "garbage")) {
            assertEquals(AppConfig.THEME_DARK, resolveThemeMode(stored, isPhoneDark = true))
            assertEquals(AppConfig.THEME_LIGHT, resolveThemeMode(stored, isPhoneDark = false))
        }
    }

    @Test
    fun onlyDarkIsDark() {
        assertTrue(isDarkMode(AppConfig.THEME_DARK))
        assertFalse(isDarkMode(AppConfig.THEME_LIGHT))
    }
}
