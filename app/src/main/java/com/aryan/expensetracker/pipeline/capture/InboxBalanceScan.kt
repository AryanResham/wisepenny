package com.aryan.expensetracker.pipeline.capture

import android.content.Context
import android.net.Uri
import android.util.Log
import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.result.AppResult
import com.aryan.expensetracker.feature.balances.BalanceSnapshotDao
import com.aryan.expensetracker.pipeline.extraction.BalanceReader
import com.aryan.expensetracker.pipeline.snapshotOf
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val TAG = "InboxBalanceScan"

private val INBOX_URI: Uri = Uri.parse("content://sms/inbox")
private const val COLUMN_ADDRESS = "address"
private const val COLUMN_BODY = "body"
private const val COLUMN_DATE = "date"
private const val NEWER_THAN = "date > ?"

// re-reads past bank sms for balances only; a fun interface so the view model test needs no inbox
fun interface BalanceScan {
    suspend fun scanInbox(): AppResult<BalanceScanTally>
}

class InboxBalanceScan(
    private val context: Context,
    private val balanceReader: BalanceReader,
    private val balanceSnapshotDao: BalanceSnapshotDao,
    private val bankMessageFilter: BankMessageFilter,
) : BalanceScan {

    // past balance sms were closed out as ignored, so this bypasses the queue and touches only balance_snapshots
    override suspend fun scanInbox(): AppResult<BalanceScanTally> = withContext(Dispatchers.IO) { readInbox() }

    private suspend fun readInbox(): AppResult<BalanceScanTally> {
        var tally = BalanceScanTally()
        val since = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(AppConfig.BALANCE_SCAN_DAYS.toLong())
        try {
            val cursor = context.contentResolver.query(
                INBOX_URI,
                arrayOf(COLUMN_ADDRESS, COLUMN_BODY, COLUMN_DATE),
                NEWER_THAN,
                arrayOf(since.toString()),
                null,
            ) ?: return AppResult.Failure("sms inbox is unavailable")

            cursor.use { rows ->
                val addressColumn = rows.getColumnIndexOrThrow(COLUMN_ADDRESS)
                val bodyColumn = rows.getColumnIndexOrThrow(COLUMN_BODY)
                val dateColumn = rows.getColumnIndexOrThrow(COLUMN_DATE)
                while (rows.moveToNext()) {
                    val sender = rows.getString(addressColumn).orEmpty()
                    if (!sender.contains(AppConfig.BANK_SENDER_KEYWORD, ignoreCase = true)) continue
                    val body = rows.getString(bodyColumn).orEmpty()
                    tally = addToTally(tally, checkAndStore(sender, body, rows.getLong(dateColumn)))
                }
            }
        } catch (error: Exception) {
            Log.e(TAG, "balance scan stopped after ${tally.bankMessages} bank messages: ${error.javaClass.simpleName}")
            return AppResult.Failure("balance scan failed: ${error.javaClass.simpleName}")
        }

        Log.i(
            TAG,
            "balance scan: bankMessages=${tally.bankMessages} withBalanceWord=${tally.withBalanceWord} " +
                "read=${tally.read} readWithoutBalanceWord=${tally.readWithoutBalanceWord} " +
                "droppedByCaptureFilter=${tally.droppedByCaptureFilter}",
        )
        return AppResult.Success(tally)
    }

    // the same hash as capture, so a scan and the live pipeline can never store one sms twice
    private suspend fun checkAndStore(sender: String, body: String, receivedAt: Long): ScanCheck {
        val reading = balanceReader.read(body)
        if (reading != null) balanceSnapshotDao.insert(snapshotOf(hashMessage(sender, body), reading, receivedAt))
        return ScanCheck(hasBalanceWord(body), reading != null, bankMessageFilter.looksLikeBankMessage(sender, body))
    }
}
