package com.aryan.expensetracker.feature.balances

import android.content.Context
import android.util.Log
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.prefs.AppPrefs
import java.time.YearMonth
import java.util.concurrent.TimeUnit

// the toggle's effect, behind an interface so the view model test needs no WorkManager
interface BalanceReminder {
    fun isOn(): Boolean
    fun setOn(isOn: Boolean)
}

private const val TAG = "BalanceReminder"
private const val UNIQUE_WORK_NAME = "balance-reminder"

class WorkManagerBalanceReminder(
    private val context: Context,
    private val appPrefs: AppPrefs,
) : BalanceReminder {

    override fun isOn(): Boolean = appPrefs.isBalanceReminderOn()

    // turning it on marks this month as handled, so the first reminder is next month's 1st
    override fun setOn(isOn: Boolean) {
        appPrefs.setBalanceReminderOn(isOn)
        try {
            if (!isOn) {
                WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_WORK_NAME)
                return
            }
            appPrefs.setLastBalanceReminderMonth(YearMonth.now().toString())
            val request = PeriodicWorkRequestBuilder<BalanceReminderWorker>(
                AppConfig.BALANCE_REMINDER_CHECK_HOURS, TimeUnit.HOURS,
            ).build()
            // KEEP: toggling on twice must not restart the daily clock
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork(UNIQUE_WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        } catch (error: Exception) {
            Log.e(TAG, "reminder schedule change failed: ${error.javaClass.simpleName}")
        }
    }
}
