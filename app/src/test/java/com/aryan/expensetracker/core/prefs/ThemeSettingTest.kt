package com.aryan.expensetracker.core.prefs

import com.aryan.expensetracker.core.config.AppConfig
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeSettingTest {

    @Test
    fun aPinnedThemeIgnoresThePhone() {
        assertTrue(isDarkFor(AppConfig.THEME_DARK, isSystemDark = false))
        assertFalse(isDarkFor(AppConfig.THEME_LIGHT, isSystemDark = true))
    }

    @Test
    fun systemFollowsThePhoneBothWays() {
        assertTrue(isDarkFor(AppConfig.THEME_SYSTEM, isSystemDark = true))
        assertFalse(isDarkFor(AppConfig.THEME_SYSTEM, isSystemDark = false))
    }

    // a stored value we do not know is treated as SYSTEM
    @Test
    fun anUnknownModeFollowsThePhone() {
        assertTrue(isDarkFor("garbage", isSystemDark = true))
        assertFalse(isDarkFor("garbage", isSystemDark = false))
    }
}
