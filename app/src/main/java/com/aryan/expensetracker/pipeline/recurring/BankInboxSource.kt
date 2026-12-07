package com.aryan.expensetracker.pipeline.recurring

import android.content.Context
import android.net.Uri
import android.util.Log
import com.aryan.expensetracker.core.result.AppResult
import com.aryan.expensetracker.pipeline.capture.BankMessageFilter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val TAG = "BankInboxSource"

private val INBOX_URI: Uri = Uri.parse("content://sms/inbox")
private const val COLUMN_ADDRESS = "address"
private const val COLUMN_BODY = "body"
private const val COLUMN_DATE = "date"
private const val NEWER_THAN = "date > ?"
private const val OLDEST_FIRST = "date ASC"

// the rescan's own inbox query: bank sender only, oldest first, off the main thread; never throws
class BankInboxSource(
    private val context: Context,
    private val bankMessageFilter: BankMessageFilter,
) : InboxSource {

    override suspend fun readBankMessages(sinceMillis: Long): AppResult<List<InboxSms>> =
        withContext(Dispatchers.IO) { readFromDisk(sinceMillis) }

    private fun readFromDisk(sinceMillis: Long): AppResult<List<InboxSms>> {
        var rowsSeen = 0
        val messages = ArrayList<InboxSms>()
        try {
            val cursor = context.contentResolver.query(
                INBOX_URI,
                arrayOf(COLUMN_ADDRESS, COLUMN_BODY, COLUMN_DATE),
                NEWER_THAN,
                arrayOf(sinceMillis.toString()),
                OLDEST_FIRST,
            ) ?: return AppResult.Failure("sms inbox is unavailable")

            cursor.use { rows ->
                val addressColumn = rows.getColumnIndexOrThrow(COLUMN_ADDRESS)
                val bodyColumn = rows.getColumnIndexOrThrow(COLUMN_BODY)
                val dateColumn = rows.getColumnIndexOrThrow(COLUMN_DATE)
                while (rows.moveToNext()) {
                    rowsSeen++
                    val address = rows.getString(addressColumn).orEmpty()
                    if (!bankMessageFilter.isTrackedSender(address)) continue
                    messages.add(InboxSms(rows.getString(bodyColumn).orEmpty(), rows.getLong(dateColumn)))
                }
            }
        } catch (error: Exception) {
            Log.e(TAG, "inbox read stopped after $rowsSeen rows: ${error.javaClass.simpleName}")
            return AppResult.Failure("inbox read failed: ${error.javaClass.simpleName}")
        }

        Log.i(TAG, "inbox read looked at $rowsSeen rows, kept ${messages.size}")
        return AppResult.Success(messages)
    }
}
