package com.aryan.expensetracker.pipeline.capture

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.aryan.expensetracker.core.ExpenseTrackerApp
import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.result.AppResult
import com.aryan.expensetracker.pipeline.MessageProcessingScheduler

private const val TAG = "InboxCatchUpWorker"

// the inbox catch-up (a first backfill can be thousands of sms) as work, so a frozen background process resumes it
class InboxCatchUpWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    // Step 1: no READ_SMS means nothing to read, not a retry; Step 2: read; Step 3: fix old times; Step 4: process
    override suspend fun doWork(): Result {
        val permission = ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.READ_SMS)
        if (permission != PackageManager.PERMISSION_GRANTED) {
            Log.i(TAG, "catch-up skipped: READ_SMS not granted")
            return Result.success()
        }
        val container = (applicationContext as ExpenseTrackerApp).container
        if (!container.appPrefs.isSmsCaptureOn()) return Result.success() // off: the mark stays, so on reads it all
        val result = container.inboxReader.catchUp()
        if (result is AppResult.Failure) return Result.retry() // the reader logged it; repeats are dropped by hash
        container.inboxTimeFix.run()
        MessageProcessingScheduler.enqueue(applicationContext)
        return Result.success()
    }

    // only API 29/30 run expedited work as a foreground service; later versions never call this
    override suspend fun getForegroundInfo(): ForegroundInfo {
        val manager = NotificationManagerCompat.from(applicationContext)
        manager.createNotificationChannel(
            NotificationChannelCompat.Builder(AppConfig.CATCH_UP_CHANNEL_ID, NotificationManagerCompat.IMPORTANCE_LOW)
                .setName(AppConfig.CATCH_UP_CHANNEL_NAME).build()
        )
        val notification = NotificationCompat.Builder(applicationContext, AppConfig.CATCH_UP_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_sync) // the manifest has no app icon; a platform drawable is always valid
            .setContentTitle(AppConfig.CATCH_UP_NOTIFICATION_TITLE)
            .setOngoing(true)
            .build()
        return ForegroundInfo(AppConfig.CATCH_UP_NOTIFICATION_ID, notification)
    }
}
