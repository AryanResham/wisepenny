package com.aryan.expensetracker.pipeline

import android.util.Log
import com.aryan.expensetracker.core.db.entity.BalanceSnapshotEntity
import com.aryan.expensetracker.core.db.entity.PendingMessageEntity
import com.aryan.expensetracker.feature.balances.BalanceSnapshotDao
import com.aryan.expensetracker.pipeline.extraction.BalanceReader
import com.aryan.expensetracker.pipeline.extraction.BalanceReading

private const val TAG = "BalanceRecorder"

// the pipeline's side step for balances; it never decides what a message is
fun interface BalanceRecorder {
    suspend fun record(message: PendingMessageEntity)
}

// one row for balance_snapshots; the scan and the live pipeline build it the same way so they dedupe on the hash
fun snapshotOf(messageHash: String, reading: BalanceReading, observedAt: Long): BalanceSnapshotEntity =
    BalanceSnapshotEntity(
        messageHash = messageHash,
        accountTail = reading.accountTail,
        balancePaise = reading.balancePaise,
        observedAt = observedAt,
        capturedAt = System.currentTimeMillis(),
    )

class SnapshotBalanceRecorder(
    private val balanceReader: BalanceReader,
    private val balanceSnapshotDao: BalanceSnapshotDao,
) : BalanceRecorder {

    // a failure here is logged and swallowed, so a balance can never cost the user a transaction
    override suspend fun record(message: PendingMessageEntity) {
        try {
            val reading = balanceReader.read(message.body) ?: return
            val id = balanceSnapshotDao.insert(snapshotOf(message.messageHash, reading, message.receivedAt))
            if (id > 0) Log.i(TAG, "message ${message.id} stored balance snapshot $id")
        } catch (error: Exception) {
            Log.e(TAG, "message ${message.id} balance snapshot failed: ${error.javaClass.simpleName}")
        }
    }
}
