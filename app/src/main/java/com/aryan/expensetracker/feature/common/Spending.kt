package com.aryan.expensetracker.feature.common

import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.db.entity.TransactionEntity

// what a row adds to "spent": the user's share when split, nothing for received money or transfers
fun spentPaiseOf(row: TransactionEntity): Long {
    if (row.type != AppConfig.TYPE_SPENT) return 0L
    return row.yourSharePaise ?: row.amountPaise
}

// received is always the full amount: a share only ever splits a spend
fun receivedPaiseOf(row: TransactionEntity): Long {
    if (row.type != AppConfig.TYPE_RECEIVED) return 0L
    return row.amountPaise
}

fun sumSpentPaise(rows: List<TransactionEntity>): Long {
    var total = 0L
    for (row in rows) total += spentPaiseOf(row)
    return total
}

fun sumReceivedPaise(rows: List<TransactionEntity>): Long {
    var total = 0L
    for (row in rows) total += receivedPaiseOf(row)
    return total
}

// bank spend is every non-cash row, sms and manual alike; the two always add up to sumSpentPaise
fun sumBankSpentPaise(rows: List<TransactionEntity>): Long {
    var total = 0L
    for (row in rows) {
        if (row.entrySource != AppConfig.ENTRY_CASH) total += spentPaiseOf(row)
    }
    return total
}

fun sumCashSpentPaise(rows: List<TransactionEntity>): Long {
    var total = 0L
    for (row in rows) {
        if (row.entrySource == AppConfig.ENTRY_CASH) total += spentPaiseOf(row)
    }
    return total
}
