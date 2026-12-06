package com.aryan.expensetracker.core.db.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

// a charge that repeats, from a bank advance notice or a same-payee pattern (phase 5)
@Entity(tableName = "recurring_charges", indices = [Index("payeeNormalized")])
data class RecurringChargeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val payeeNormalized: String,   // not unique: one "GOOGLE PLAY" can carry two subscriptions
    val label: String,
    val amountPaise: Long,
    val previousAmountPaise: Long? = null, // kept on a price change, shown as "₹59 → ₹139"
    val amountChangedAt: Long? = null,
    val cadence: String,           // MONTHLY / WEEKLY / YEARLY / UNKNOWN
    val nextDueAt: Long? = null,
    val lastSeenAt: Long,          // a notice dated at or before this is ignored, so a rescan is idempotent
    val source: String,            // NOTICE / PATTERN
    val isLabelConfirmed: Boolean = false,
    val isDismissed: Boolean = false,
    val createdAt: Long,
)
