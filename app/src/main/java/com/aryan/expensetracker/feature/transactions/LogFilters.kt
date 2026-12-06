package com.aryan.expensetracker.feature.transactions

import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.db.entity.TransactionEntity
import com.aryan.expensetracker.feature.common.MonthSummary
import com.aryan.expensetracker.feature.common.sumSpentPaise
import com.aryan.expensetracker.feature.common.toEpochDay
import java.time.YearMonth
import java.time.ZoneId

private const val CHIP_COUNT_SEPARATOR: String = " · "
private const val SCOPE_CASH: String = "Cash"
private const val SCOPE_BANK: String = "Bank"
private const val SCOPE_BOTH: String = "Bank + cash"

// the quick chips in design order; Cash and Bank are listed only once a cash entry exists
enum class LogFilter(val label: String) {
    ALL("All"),
    CASH("Cash"),
    BANK("Bank"),
    RECEIVED("Received"),
    UNTAGGED("Untagged"),
}

data class DayRows(val epochDay: Long, val rows: List<TransactionEntity>)

data class EmptyContext(
    val query: String,
    val monthLabel: String,
    val isDatabaseEmpty: Boolean,
    val isFilteredOut: Boolean,
)

fun filterRows(rows: List<TransactionEntity>, filter: LogFilter): List<TransactionEntity> {
    if (filter == LogFilter.ALL) return rows
    val kept = ArrayList<TransactionEntity>()
    for (row in rows) {
        if (filter == LogFilter.CASH && row.entrySource == AppConfig.ENTRY_CASH) kept.add(row)
        if (filter == LogFilter.BANK && row.entrySource == AppConfig.ENTRY_SMS) kept.add(row)
        if (filter == LogFilter.RECEIVED && row.type == AppConfig.TYPE_RECEIVED) kept.add(row)
        if (filter == LogFilter.UNTAGGED && isUntagged(row)) kept.add(row)
    }
    return kept
}

// only the calendar's current month gets a count; ~2,900 old untagged rows are history, not a to-do
fun countUntaggedThisMonth(monthRows: List<TransactionEntity>, viewedMonth: YearMonth, currentMonth: YearMonth): Int? {
    if (viewedMonth != currentMonth) return null
    var count = 0
    for (row in monthRows) {
        if (isUntagged(row)) count++
    }
    return count
}

fun chipLabel(filter: LogFilter, untaggedCount: Int?): String {
    if (filter != LogFilter.UNTAGGED) return filter.label
    if (untaggedCount == null || untaggedCount == 0) return filter.label
    return "${filter.label}$CHIP_COUNT_SEPARATOR$untaggedCount"
}

// rows arrive newest first, so equal days sit together and one pass groups them
fun groupRowsByDay(rows: List<TransactionEntity>, zone: ZoneId): List<DayRows> {
    val groups = mutableListOf<DayRows>()
    var currentDay = Long.MIN_VALUE
    var currentRows = mutableListOf<TransactionEntity>()
    for (row in rows) {
        val epochDay = toEpochDay(row.occurredAt, zone)
        if (epochDay != currentDay && currentRows.isNotEmpty()) {
            groups.add(DayRows(currentDay, currentRows))
            currentRows = mutableListOf()
        }
        currentDay = epochDay
        currentRows.add(row)
    }
    if (currentRows.isNotEmpty()) groups.add(DayRows(currentDay, currentRows))
    return groups
}

// a day's spend by the same rule as the month total: shares counted, transfers and credits not
fun daySpendPaise(rows: List<TransactionEntity>): Long = sumSpentPaise(rows)

// a transfer needs no tag, so it never counts as untagged and is never nagged about
private fun isUntagged(row: TransactionEntity): Boolean =
    row.tag == null && row.type != AppConfig.TYPE_TRANSFER

// an empty list always says why, naming what the user typed or picked
fun describeEmptyLog(context: EmptyContext): String {
    if (context.isFilteredOut) return "No transactions match these filters."
    if (context.query.isNotBlank()) return "No matches for '${context.query.trim()}'."
    if (context.isDatabaseEmpty) return "Waiting for your first message."
    return "Nothing here for ${context.monthLabel}."
}

fun visibleFilters(hasCash: Boolean): List<LogFilter> {
    if (hasCash) return LogFilter.entries
    return listOf(LogFilter.ALL, LogFilter.RECEIVED, LogFilter.UNTAGGED)
}

// a Cash or Bank chip outlives the last cash row only as All, so the list never filters by a hidden chip
fun effectiveFilter(filter: LogFilter, hasCash: Boolean): LogFilter {
    if (hasCash) return filter
    if (filter == LogFilter.CASH || filter == LogFilter.BANK) return LogFilter.ALL
    return filter
}

// the big number follows the chip: Cash chip cash only, Bank chip bank only, anything else both (HANDOFF)
fun scopedSpentPaise(summary: MonthSummary, filter: LogFilter): Long {
    if (filter == LogFilter.CASH) return summary.cashSpentPaise
    if (filter == LogFilter.BANK) return summary.bankSpentPaise
    return summary.spentPaise
}

fun scopeLabelOf(filter: LogFilter): String {
    if (filter == LogFilter.CASH) return SCOPE_CASH
    if (filter == LogFilter.BANK) return SCOPE_BANK
    return SCOPE_BOTH
}
