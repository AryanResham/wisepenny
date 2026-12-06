package com.aryan.expensetracker.core.db.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

// one parsed item of a LOG note, kept whole so its card redraws after a restart (phase 3)
@Entity(tableName = "chat_items", indices = [Index("messageId"), Index("transactionId")])
data class ChatItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val messageId: Long,
    val position: Int,
    val resolution: String,        // MATCHED / CASH / BANK / SKIPPED / ASKING
    val transactionId: Long? = null,
    val amountPaise: Long,
    val direction: String,         // DEBIT / CREDIT
    val description: String,
    val tag: String? = null,
    val methodHint: String? = null,
    val isApprox: Boolean = false,
    val yourSharePaise: Long? = null,
    val itemDate: String? = null,  // yyyy-MM-dd when the item overrides the note date
    val candidateIdsJson: String? = null, // "[12,15]" for an ambiguous match the user must pick from
    val previousTag: String? = null,      // what a match overwrote, so Undo works after a restart
    val previousDescription: String? = null,
    val isUndone: Boolean = false,
    val itemJson: String? = null,  // the raw ParsedItem, an escape hatch so phase 3 never migrates
)
