package com.aryan.expensetracker.pipeline.capture

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.util.Log
import androidx.core.content.ContextCompat
import com.aryan.expensetracker.core.result.AppResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val TAG = "InboxBankCounter"

// parsed at call time, not at file load, so countSenders stays usable without an android runtime
private const val INBOX_URI_TEXT = "content://sms/inbox"
private const val COLUMN_ADDRESS = "address"

// how many inbox sms each bank sent; reads the address column only, never a body
class InboxBankCounter(private val context: Context) {

    suspend fun countByBank(): AppResult<Map<String, Int>> = withContext(Dispatchers.IO) { countFromDisk() }

    private fun countFromDisk(): AppResult<Map<String, Int>> {
        val permission = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS)
        if (permission != PackageManager.PERMISSION_GRANTED) return AppResult.Failure("READ_SMS not granted")

        val senders = ArrayList<String>()
        try {
            val inboxUri = Uri.parse(INBOX_URI_TEXT)
            val cursor = context.contentResolver.query(inboxUri, arrayOf(COLUMN_ADDRESS), null, null, null)
                ?: return AppResult.Failure("sms inbox is unavailable")
            cursor.use { rows ->
                val addressColumn = rows.getColumnIndexOrThrow(COLUMN_ADDRESS)
                while (rows.moveToNext()) senders.add(rows.getString(addressColumn).orEmpty())
            }
        } catch (error: Exception) {
            Log.e(TAG, "bank count failed after ${senders.size} rows: ${error.javaClass.simpleName}")
            return AppResult.Failure("bank count failed: ${error.javaClass.simpleName}")
        }
        return AppResult.Success(countSenders(senders))
    }
}

// bank id to message count; a sender no bank claims is skipped
fun countSenders(senders: List<String>): Map<String, Int> {
    val counts = HashMap<String, Int>()
    for (sender in senders) {
        val bank = bankOfSender(sender) ?: continue
        counts[bank.id] = (counts[bank.id] ?: 0) + 1
    }
    return counts
}
