package com.aryan.expensetracker.pipeline.capture

import android.content.Context
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import com.aryan.expensetracker.core.config.AppConfig
import java.util.concurrent.TimeUnit

private const val TAG = "InboxCatchUpScheduler"
private const val UNIQUE_WORK_NAME = "inbox-catch-up"

// starts a full re-read of the inbox; a fun interface so the settings view models need no WorkManager in tests
fun interface InboxRestart {
    fun restart()
}

object InboxCatchUpScheduler {

    // KEEP: a catch-up already running reads to the newest sms, so a second one would add nothing
    fun enqueue(context: Context) {
        enqueueWith(context, ExistingWorkPolicy.KEEP)
    }

    // REPLACE: a re-read from scratch must not be swallowed by a catch-up that is already running
    fun enqueueFresh(context: Context) {
        enqueueWith(context, ExistingWorkPolicy.REPLACE)
    }

    fun cancel(context: Context) {
        try {
            WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_WORK_NAME)
        } catch (error: Exception) {
            Log.e(TAG, "could not cancel catch-up work: ${error.javaClass.simpleName}")
        }
    }

    // expedited so it starts at once; out of quota it still runs as plain work
    private fun enqueueWith(context: Context, policy: ExistingWorkPolicy) {
        try {
            val request = OneTimeWorkRequestBuilder<InboxCatchUpWorker>()
                .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, AppConfig.WORKER_BACKOFF_SECONDS, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(UNIQUE_WORK_NAME, policy, request)
        } catch (error: Exception) {
            Log.e(TAG, "could not enqueue catch-up work: ${error.javaClass.simpleName}")
        }
    }
}
