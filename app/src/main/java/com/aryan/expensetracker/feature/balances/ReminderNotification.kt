package com.aryan.expensetracker.feature.balances

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.aryan.expensetracker.MainActivity

private const val TAG = "ReminderNotification"
private const val CHANNEL_ID = "balance-reminder"
private const val CHANNEL_NAME = "Monthly balance reminder"
private const val NOTIFICATION_ID = 1501
private const val TITLE = "A new month"
private const val TEXT = "Count your cash and compare your balances."

// android 13+ needs the runtime grant; on every version the user can still switch notifications off
fun canPostNotifications(context: Context): Boolean {
    val needsGrant = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    if (needsGrant && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return false
    return NotificationManagerCompat.from(context).areNotificationsEnabled()
}

// silent when not allowed: the user said no, so there is nothing to tell them
fun postBalanceReminder(context: Context) {
    if (!canPostNotifications(context)) {
        Log.i(TAG, "reminder skipped: notifications not allowed")
        return
    }
    try {
        val manager = NotificationManagerCompat.from(context)
        manager.createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL_ID, NotificationManagerCompat.IMPORTANCE_DEFAULT)
                .setName(CHANNEL_NAME).build()
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_popup_reminder) // the manifest has no app icon; a platform drawable is always valid
            .setContentTitle(TITLE)
            .setContentText(TEXT)
            .setContentIntent(openAppIntent(context))
            .setAutoCancel(true)
            .build()
        manager.notify(NOTIFICATION_ID, notification)
    } catch (error: SecurityException) {
        Log.e(TAG, "reminder not posted: ${error.javaClass.simpleName}")
    }
}

private fun openAppIntent(context: Context): PendingIntent {
    val intent = Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    return PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
}
