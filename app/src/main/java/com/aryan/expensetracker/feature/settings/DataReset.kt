package com.aryan.expensetracker.feature.settings

import android.content.Context
import android.util.Log
import com.aryan.expensetracker.core.db.AppDatabase
import com.aryan.expensetracker.core.prefs.AppPrefs
import com.aryan.expensetracker.core.result.AppResult
import com.aryan.expensetracker.feature.balances.BalanceReminder
import com.aryan.expensetracker.pipeline.MessageProcessingScheduler
import com.aryan.expensetracker.pipeline.capture.InboxCatchUpScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val TAG = "DataReset"

class DataReset(
    private val context: Context,
    private val database: AppDatabase,
    private val appPrefs: AppPrefs,
    private val balanceReminder: BalanceReminder,
) {

    // stop the workers, empty every table, reset prefs (theme and key kept), then read the inbox again from scratch
    suspend fun deleteEverything(): AppResult<Unit> = withContext(Dispatchers.IO) {
        // Step 1: no worker may write into the tables while they are emptied
        MessageProcessingScheduler.cancel(context)
        InboxCatchUpScheduler.cancel(context)

        // Step 2: a failed clear leaves prefs alone, so nothing is half reset
        try {
            database.clearAllTables()
        } catch (error: Exception) {
            Log.e(TAG, "clearing tables failed: ${error.javaClass.simpleName}")
            return@withContext AppResult.Failure("clear failed: ${error.javaClass.simpleName}")
        }

        // Step 3: the reminder's periodic work goes with its pref
        balanceReminder.setOn(false)

        // Step 4: prefs back to a fresh install, except the theme and the saved key
        appPrefs.clearForReset()

        // Step 5: read the whole inbox again
        InboxCatchUpScheduler.enqueueFresh(context)
        Log.i(TAG, "all data deleted, inbox re-read queued")
        AppResult.Success(Unit)
    }
}
