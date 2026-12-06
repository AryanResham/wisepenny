package com.aryan.expensetracker.feature.balances

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.aryan.expensetracker.core.ExpenseTrackerApp
import com.aryan.expensetracker.core.prefs.AppPrefs
import java.time.LocalDate
import java.time.YearMonth

private const val TAG = "BalanceReminderWorker"

class BalanceReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    // a missed reminder is not worth a retry loop, so every path ends in success
    override suspend fun doWork(): Result {
        try {
            val appPrefs = (applicationContext as ExpenseTrackerApp).container.appPrefs
            remindIfDue(applicationContext, appPrefs, LocalDate.now())
        } catch (error: Exception) {
            Log.e(TAG, "reminder check failed: ${error.javaClass.simpleName}")
        }
        return Result.success()
    }
}

// the month is marked even when posting was not allowed, so a denied permission never turns into retries
private fun remindIfDue(context: Context, appPrefs: AppPrefs, today: LocalDate) {
    if (!appPrefs.isBalanceReminderOn()) return
    if (!shouldRemind(today, appPrefs.getLastBalanceReminderMonth())) return
    postBalanceReminder(context)
    appPrefs.setLastBalanceReminderMonth(YearMonth.from(today).toString())
}
