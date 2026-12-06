package com.aryan.expensetracker.core.db.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

// the balance a bank sms reported; fills the bank start/now figures on the balances screen (phase 6)
@Entity(
    tableName = "balance_snapshots",
    indices = [Index(value = ["messageHash"], unique = true), Index("observedAt")],
)
data class BalanceSnapshotEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val messageHash: String,       // one snapshot per sms, so a rescan inserts nothing twice
    val accountTail: String? = null,
    val balancePaise: Long,
    val observedAt: Long,
    val capturedAt: Long,
)
