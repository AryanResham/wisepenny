package com.aryan.expensetracker.core.prefs

import android.content.Context
import android.content.SharedPreferences
import com.aryan.expensetracker.core.config.AppConfig

private const val KEY_LAST_SEEN_SMS_AT = "lastSeenSmsAt"
private const val KEY_BACKFILL_DONE = "backfillDone"
private const val KEY_LLM_CALLS_TODAY = "llmCallsToday"
private const val KEY_LLM_CALLS_DATE = "llmCallsDate"
private const val KEY_LLM_FALLBACK_COUNT = "llmFallbackCount"
private const val KEY_NOTICE_RESCAN_VERSION = "noticeRescanVersion"
private const val KEY_SMS_TIME_FIX_DONE = "smsTimeFixDone"
private const val KEY_BALANCE_REMINDER_ON = "balanceReminderOn"
private const val KEY_LAST_BALANCE_REMINDER_MONTH = "lastBalanceReminderMonth"
private const val KEY_BANK_SET_VERSION = "bankSetVersion"
private const val KEY_THEME_MODE = "themeMode"
private const val KEY_PROFILE_NAME = "profileName"
private const val KEY_GEMINI_API_KEY = "geminiApiKey"
private const val KEY_SMS_CAPTURE_ON = "smsCaptureOn"
private const val KEY_DISABLED_BANK_IDS = "disabledBankIds"

class AppPrefs(context: Context) {

    private val preferences: SharedPreferences =
        context.getSharedPreferences(AppConfig.PREFS_NAME, Context.MODE_PRIVATE)

    fun getLastSeenSmsAt(): Long = preferences.getLong(KEY_LAST_SEEN_SMS_AT, 0L)

    fun setLastSeenSmsAt(timestamp: Long) {
        preferences.edit().putLong(KEY_LAST_SEEN_SMS_AT, timestamp).apply()
    }

    fun isBackfillDone(): Boolean = preferences.getBoolean(KEY_BACKFILL_DONE, false)

    fun setBackfillDone(done: Boolean) {
        preferences.edit().putBoolean(KEY_BACKFILL_DONE, done).apply()
    }

    fun isSmsTimeFixDone(): Boolean = preferences.getBoolean(KEY_SMS_TIME_FIX_DONE, false)

    fun setSmsTimeFixDone(done: Boolean) {
        preferences.edit().putBoolean(KEY_SMS_TIME_FIX_DONE, done).apply()
    }

    fun getLlmCallsToday(): Int = preferences.getInt(KEY_LLM_CALLS_TODAY, 0)

    fun setLlmCallsToday(count: Int) {
        preferences.edit().putInt(KEY_LLM_CALLS_TODAY, count).apply()
    }

    fun getLlmCallsDate(): String = preferences.getString(KEY_LLM_CALLS_DATE, "").orEmpty()

    fun setLlmCallsDate(date: String) {
        preferences.edit().putString(KEY_LLM_CALLS_DATE, date).apply()
    }

    fun getLlmFallbackCount(): Int = preferences.getInt(KEY_LLM_FALLBACK_COUNT, 0)

    fun getNoticeRescanVersion(): Int = preferences.getInt(KEY_NOTICE_RESCAN_VERSION, 0)

    fun setNoticeRescanVersion(version: Int) {
        preferences.edit().putInt(KEY_NOTICE_RESCAN_VERSION, version).apply()
    }

    fun isBalanceReminderOn(): Boolean = preferences.getBoolean(KEY_BALANCE_REMINDER_ON, false)

    fun setBalanceReminderOn(isOn: Boolean) {
        preferences.edit().putBoolean(KEY_BALANCE_REMINDER_ON, isOn).apply()
    }

    // "2026-12" once that month's reminder went out (or was skipped), so it posts at most once a month
    fun getLastBalanceReminderMonth(): String = preferences.getString(KEY_LAST_BALANCE_REMINDER_MONTH, "").orEmpty()

    fun setLastBalanceReminderMonth(month: String) {
        preferences.edit().putString(KEY_LAST_BALANCE_REMINDER_MONTH, month).apply()
    }

    // 1 is an install from before this key existed; lower than AppConfig.BANK_SET_VERSION means a bank was added
    fun getBankSetVersion(): Int = preferences.getInt(KEY_BANK_SET_VERSION, 1)

    fun setBankSetVersion(version: Int) {
        preferences.edit().putInt(KEY_BANK_SET_VERSION, version).apply()
    }

    // "" until ThemeSetting resolves it to LIGHT or DARK on first launch
    fun getThemeMode(): String = preferences.getString(KEY_THEME_MODE, "").orEmpty()

    fun setThemeMode(mode: String) {
        preferences.edit().putString(KEY_THEME_MODE, mode).apply()
    }

    fun getProfileName(): String = preferences.getString(KEY_PROFILE_NAME, "").orEmpty()

    fun setProfileName(name: String) {
        preferences.edit().putString(KEY_PROFILE_NAME, name).apply()
    }

    // the key saved in Settings; never logged
    fun getGeminiApiKey(): String = preferences.getString(KEY_GEMINI_API_KEY, "").orEmpty()

    fun setGeminiApiKey(key: String) {
        preferences.edit().putString(KEY_GEMINI_API_KEY, key).apply()
    }

    fun isSmsCaptureOn(): Boolean = preferences.getBoolean(KEY_SMS_CAPTURE_ON, true)

    fun setSmsCaptureOn(isOn: Boolean) {
        preferences.edit().putBoolean(KEY_SMS_CAPTURE_ON, isOn).apply()
    }

    // copied, because the set getStringSet returns must never be modified
    fun getDisabledBankIds(): Set<String> =
        preferences.getStringSet(KEY_DISABLED_BANK_IDS, emptySet())?.toSet() ?: emptySet()

    fun setDisabledBankIds(ids: Set<String>) {
        preferences.edit().putStringSet(KEY_DISABLED_BANK_IDS, ids.toSet()).apply()
    }

    // Delete all data: everything goes except the theme and the saved key, which are settings, not data
    fun clearForReset() {
        // Step 1: keep what survives; bankSetVersion too, or the next launch would re-read a second time
        val themeMode = getThemeMode()
        val apiKey = getGeminiApiKey()
        val bankSetVersion = getBankSetVersion()
        // Step 2: everything else goes, including the read mark and backfill done, so the inbox is read from scratch
        preferences.edit().clear().commit()
        // Step 3: put the kept values back
        preferences.edit()
            .putString(KEY_THEME_MODE, themeMode)
            .putString(KEY_GEMINI_API_KEY, apiKey)
            .putInt(KEY_BANK_SET_VERSION, bankSetVersion)
            .commit()
    }

    // a lifetime tally, never reset: a sudden rise is the warning that a bank format changed
    fun incrementLlmFallbackCount() {
        preferences.edit().putInt(KEY_LLM_FALLBACK_COUNT, getLlmFallbackCount() + 1).apply()
    }
}
