package com.aryan.expensetracker.feature.settings

import com.aryan.expensetracker.core.config.AppConfig
import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsTextTest {

    @Test
    fun theSwitchMapsToLightOrDark() {
        assertEquals(AppConfig.THEME_DARK, themeModeFor(isDark = true))
        assertEquals(AppConfig.THEME_LIGHT, themeModeFor(isDark = false))
    }

    @Test
    fun aBlankNameFallsBackToYouAndANameIsTrimmed() {
        assertEquals("You", profileNameOf(""))
        assertEquals("Aryan", profileNameOf("  Aryan "))
    }

    @Test
    fun theInitialIsTheFirstLetterUppercased() {
        assertEquals("A", profileInitialOf("aryan"))
        assertEquals("Y", profileInitialOf(""))
    }

    @Test
    fun aKeyShowsOnlyItsLastFourCharacters() {
        assertEquals("•••• 1234", maskedKeyOf("AIzaSyABCD1234"))
        assertEquals("••••", maskedKeyOf("abc"))
    }

    @Test
    fun bankNamesFollowTheConfigOrder() {
        assertEquals("HDFC, Union Bank", bankNamesOf(setOf("union", "hdfc")))
        assertEquals("None", bankNamesOf(emptySet()))
    }

    @Test
    fun messageCountsReadAsSingularOrPlural() {
        assertEquals("1 message found in inbox", messagesFoundText(1))
        assertEquals("12 messages found in inbox", messagesFoundText(12))
    }

    @Test
    fun onlyBanksThatSentSomethingAreDetected() {
        assertEquals(listOf("union"), detectedBanksOf(mapOf("hdfc" to 0, "union" to 3)))
    }

    // permission first, then the switch, then what the inbox holds
    @Test
    fun theCaptureSubtitleCoversEveryCase() {
        assertEquals("SMS permission is off. Tap to allow.", captureSubtitleOf(CaptureLine(false, true, listOf("hdfc"))))
        assertEquals("Off. New bank SMS are not read.", captureSubtitleOf(CaptureLine(true, false, listOf("hdfc"))))
        assertEquals("No bank SMS found yet", captureSubtitleOf(CaptureLine(true, true, emptyList())))
        assertEquals("HDFC, Union Bank detected", captureSubtitleOf(CaptureLine(true, true, listOf("hdfc", "union"))))
    }
}
