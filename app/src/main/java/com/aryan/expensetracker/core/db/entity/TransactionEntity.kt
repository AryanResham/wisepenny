package com.aryan.expensetracker.core.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.aryan.expensetracker.core.config.AppConfig

@Entity(
    tableName = "transactions",
    indices = [
        Index("referenceNumber"),
        Index(value = ["messageHash"], unique = true),
        Index("occurredAt"),
        Index("payeeNormalized"),
        Index("tag"),
    ],
)
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val amountPaise: Long,
    val direction: String,
    val payeeRaw: String,
    val payeeNormalized: String,
    // one of AppConfig.TAGS, or null; untagged is a normal resting state and nothing nags
    val tag: String?,
    val description: String?,
    val occurredAt: Long,
    val capturedAt: Long,
    val referenceNumber: String?,
    val accountTail: String?,
    val source: String,
    val templateId: String?,
    val placeFromMessage: String?,
    val latitude: Double?,
    val longitude: Double?,
    // kept on device so a row can be checked against what actually arrived; never logged
    val rawMessage: String,
    val messageHash: String,
    // SPENT / RECEIVED / TRANSFER: the user's view of the row; totals read this, never direction
    @ColumnInfo(defaultValue = "'SPENT'") val type: String = AppConfig.TYPE_SPENT,
    // BANK_TO_CASH / CASH_TO_BANK when type is TRANSFER, null otherwise
    val transferDirection: String? = null,
    @ColumnInfo(defaultValue = "'SMS'") val entrySource: String = AppConfig.ENTRY_SMS,
    // a bank entry the user added with no sms behind it, such as a cheque
    @ColumnInfo(defaultValue = "0") val isManual: Boolean = false,
    // one of AppConfig.PAYMENT_METHODS, or null when nothing says how it was paid
    val method: String? = null,
    @ColumnInfo(defaultValue = "0") val isApprox: Boolean = false,
    // null means the whole amount is the user's own spend
    val yourSharePaise: Long? = null,
    val chatMessageId: Long? = null,
)
