package com.aryan.expensetracker.feature.settings

import com.aryan.expensetracker.core.config.AppConfig
import java.util.Locale

// what the capture row's subtitle depends on
data class CaptureLine(val hasPermission: Boolean, val isOn: Boolean, val detected: List<String>)

// the switch's state as the stored theme value; there is no "follow the phone" any more
fun themeModeFor(isDark: Boolean): String = if (isDark) AppConfig.THEME_DARK else AppConfig.THEME_LIGHT

fun profileNameOf(stored: String): String = stored.trim().ifBlank { AppConfig.PROFILE_FALLBACK_NAME }

fun profileInitialOf(stored: String): String = profileNameOf(stored).take(1).uppercase(Locale.ROOT)

// only the tail of a saved key is ever shown masked; a key too short to have a tail shows the mask alone
fun maskedKeyOf(key: String): String {
    if (key.length <= AppConfig.API_KEY_VISIBLE_TAIL) return AppConfig.API_KEY_MASK
    return "${AppConfig.API_KEY_MASK} ${key.takeLast(AppConfig.API_KEY_VISIBLE_TAIL)}"
}

// display names in AppConfig.BANKS order, whatever order the ids came in
fun bankNamesOf(ids: Collection<String>): String {
    val names = ArrayList<String>()
    for (bank in AppConfig.BANKS) {
        if (bank.id in ids) names.add(bank.displayName)
    }
    return if (names.isEmpty()) "None" else names.joinToString(", ")
}

// bank ids that sent at least one sms, in AppConfig.BANKS order
fun detectedBanksOf(counts: Map<String, Int>): List<String> {
    val detected = ArrayList<String>()
    for (bank in AppConfig.BANKS) {
        if ((counts[bank.id] ?: 0) > 0) detected.add(bank.id)
    }
    return detected
}

fun messagesFoundText(count: Int): String =
    if (count == 1) "1 message found in inbox" else "$count messages found in inbox"

// permission first, because without it neither the switch nor the counts mean anything
fun captureSubtitleOf(input: CaptureLine): String {
    if (!input.hasPermission) return "SMS permission is off. Tap to allow."
    if (!input.isOn) return "Off. New bank SMS are not read."
    if (input.detected.isEmpty()) return "No bank SMS found yet"
    return "${bankNamesOf(input.detected)} detected"
}
