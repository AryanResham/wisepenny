package com.aryan.expensetracker.core.db.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

// one row per month for the optional compare-with-balances screen; null = not filled in (phase 6)
@Entity(tableName = "month_balances")
data class MonthBalanceEntity(
    @PrimaryKey val month: String, // "2026-12"
    val bankStartPaise: Long? = null,
    val bankNowPaise: Long? = null,
    val cashStartPaise: Long? = null,
    val cashNowPaise: Long? = null,
    val updatedAt: Long,
)
