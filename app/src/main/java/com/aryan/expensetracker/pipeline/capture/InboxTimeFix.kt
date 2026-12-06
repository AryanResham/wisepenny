package com.aryan.expensetracker.pipeline.capture

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.util.Log
import androidx.core.content.ContextCompat
import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.db.entity.TransactionEntity
import com.aryan.expensetracker.core.prefs.AppPrefs
import com.aryan.expensetracker.core.result.AppResult
import com.aryan.expensetracker.feature.transactions.TransactionDao
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val TAG = "InboxTimeFix"

private val INBOX_URI: Uri = Uri.parse("content://sms/inbox")
private const val COLUMN_ADDRESS = "address"
private const val COLUMN_BODY = "body"
private const val COLUMN_DATE = "date"
private const val NOT_OLDER_THAN = "date >= ?"

class InboxTimeFix(
    private val context: Context,
    private val transactionDao: TransactionDao,
    private val appPrefs: AppPrefs,
) {

    // one-time: old sms rows were saved at midnight of the bank date, so give them the inbox arrival time.
    // the done flag is set only when the inbox was really read, so a launch without READ_SMS retries
    suspend fun run(): AppResult<Int> = withContext(Dispatchers.IO) { fixOldRows() }

    private suspend fun fixOldRows(): AppResult<Int> {
        if (appPrefs.isSmsTimeFixDone()) return AppResult.Success(0)
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) != PackageManager.PERMISSION_GRANTED) {
            Log.i(TAG, "time fix skipped: READ_SMS not granted")
            return AppResult.Failure("READ_SMS not granted")
        }
        return try {
            fixCandidates()
        } catch (error: Exception) {
            Log.e(TAG, "time fix failed: ${error.javaClass.simpleName}")
            AppResult.Failure("time fix failed: ${error.javaClass.simpleName}")
        }
    }

    private suspend fun fixCandidates(): AppResult<Int> {
        // Step 1: find the sms rows still sitting at midnight of their bank date
        val zone = ZoneId.of(AppConfig.BANK_TIME_ZONE)
        val candidates = transactionDao.findSmsRows().filter { isStartOfDay(it.occurredAt, zone) }
        if (candidates.isEmpty()) {
            appPrefs.setSmsTimeFixDone(true)
            Log.i(TAG, "time fix: no rows at midnight")
            return AppResult.Success(0)
        }

        // Step 2: read the arrival time of each candidate's inbox message, matched by hash
        val inboxTimes = when (val read = readInboxTimes(candidates)) {
            is AppResult.Failure -> return read
            is AppResult.Success -> read.data
        }

        // Step 3: set the time only where the inbox message exists and is from the same day
        var fixedCount = 0
        for (row in candidates) {
            val inboxAt = inboxTimes[row.messageHash] ?: continue
            val fixedAt = fixedOccurredAt(row.occurredAt, inboxAt, zone) ?: continue
            transactionDao.setOccurredAt(row.id, fixedAt)
            fixedCount++
        }
        appPrefs.setSmsTimeFixDone(true)
        Log.i(TAG, "time fix: candidates=${candidates.size} inboxMatches=${inboxTimes.size} fixed=$fixedCount")
        return AppResult.Success(fixedCount)
    }

    // message hash to arrival time for the candidates' messages; an empty inbox is a failure so the flag stays unset
    private fun readInboxTimes(candidates: List<TransactionEntity>): AppResult<Map<String, Long>> {
        val wantedHashes = candidates.map { it.messageHash }.toSet()
        val since = candidates.minOf { it.occurredAt }
        val times = HashMap<String, Long>()
        var rowsSeen = 0
        val cursor = context.contentResolver.query(
            INBOX_URI,
            arrayOf(COLUMN_ADDRESS, COLUMN_BODY, COLUMN_DATE),
            NOT_OLDER_THAN,
            arrayOf(since.toString()),
            null,
        ) ?: return AppResult.Failure("sms inbox is unavailable")

        cursor.use { rows ->
            val addressColumn = rows.getColumnIndexOrThrow(COLUMN_ADDRESS)
            val bodyColumn = rows.getColumnIndexOrThrow(COLUMN_BODY)
            val dateColumn = rows.getColumnIndexOrThrow(COLUMN_DATE)
            while (rows.moveToNext()) {
                rowsSeen++
                val sender = rows.getString(addressColumn).orEmpty()
                if (!sender.contains(AppConfig.BANK_SENDER_KEYWORD, ignoreCase = true)) continue
                val hash = hashMessage(sender, rows.getString(bodyColumn).orEmpty())
                if (hash in wantedHashes) times[hash] = rows.getLong(dateColumn)
            }
        }
        if (rowsSeen == 0) {
            Log.i(TAG, "time fix skipped: inbox is empty")
            return AppResult.Failure("sms inbox is empty")
        }
        return AppResult.Success(times)
    }
}
