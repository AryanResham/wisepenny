package com.aryan.expensetracker.pipeline

import android.content.Context
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.aryan.expensetracker.core.config.AppConfig
import java.util.concurrent.TimeUnit

private const val TAG = "MessageProcessingScheduler"
private const val UNIQUE_WORK_NAME = "message-processing"

object MessageProcessingScheduler {

    // no network constraint: the worker drains the queue and checks connectivity only when it needs it
    fun enqueue(context: Context) {
        try {
            val request = OneTimeWorkRequestBuilder<MessageProcessingWorker>()
                .setBackoffCriteria(
                    BackoffPolicy.EXPONENTIAL,
                    AppConfig.WORKER_BACKOFF_SECONDS,
                    TimeUnit.SECONDS,
                )
                .build()

            val workManager = WorkManager.getInstance(context)
            workManager.enqueueUniqueWork(UNIQUE_WORK_NAME, policyFor(workManager), request)
        } catch (error: Exception) {
            Log.e(TAG, "could not enqueue processing work: ${error.javaClass.simpleName}")
        }
    }

    // a run sitting out a retry backoff (hours after repeated failures) is replaced so new sms go now;
    // a running drain is never cancelled, a follow-up is chained instead to catch sms that landed mid-run
    // blocks on a quick WorkManager db read; every caller is already off the main thread
    private fun policyFor(workManager: WorkManager): ExistingWorkPolicy {
        val infos = workManager.getWorkInfosForUniqueWork(UNIQUE_WORK_NAME).get()
        val isRunning = infos.any { it.state == WorkInfo.State.RUNNING }
        return if (isRunning) ExistingWorkPolicy.APPEND_OR_REPLACE else ExistingWorkPolicy.REPLACE
    }

    fun cancel(context: Context) {
        try {
            WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_WORK_NAME)
        } catch (error: Exception) {
            Log.e(TAG, "could not cancel processing work: ${error.javaClass.simpleName}")
        }
    }
}
