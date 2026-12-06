package com.aryan.expensetracker.feature.common

import java.time.YearMonth

data class MonthSummary(
    val month: YearMonth,
    val spentPaise: Long,
    val receivedPaise: Long,
    val lastSmsAt: Long,
    val pendingCount: Int,
    val bankSpentPaise: Long = 0L,
    val cashSpentPaise: Long = 0L,
)
