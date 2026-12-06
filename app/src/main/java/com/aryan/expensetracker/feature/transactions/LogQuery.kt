package com.aryan.expensetracker.feature.transactions

import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.db.entity.TransactionEntity
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

// the character the search query's own wildcards are escaped with, matching the DAO's ESCAPE clause
private const val LIKE_ESCAPE = "\\"
private const val RANGE_SEPARATOR = " – "
private val DAY_MONTH_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
private val DAY_MONTH_YEAR_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)

// both ends inclusive, in the phone's calendar
data class DayRange(val from: LocalDate, val to: LocalDate)

// what the Log browses: a calendar month, or a custom range that overrides it
data class LogWindow(val month: YearMonth, val customRange: DayRange?)

// the sheet's narrowing besides the date; empty sets and nulls mean "no constraint"
data class SheetFilters(
    val type: String?,
    val tags: Set<String>,
    val includeUntagged: Boolean,
    val minPaise: Long?,
    val maxPaise: Long?,
    val methods: Set<String>,
)

val NO_SHEET_FILTERS = SheetFilters(null, emptySet(), false, null, null, emptySet())

data class WindowBounds(val fromMillis: Long, val toMillis: Long)

data class LogQueryInput(val window: LogWindow, val searchText: String, val filters: SheetFilters)

// exactly what observeLog binds, built in one pure place so the view model only unpacks it
data class LogQuery(
    val fromMillis: Long?,
    val toMillis: Long?,
    val search: String?,
    val type: String?,
    val tags: List<String>,
    val isTagFilterOff: Boolean,
    val includeUntagged: Boolean,
    val minPaise: Long?,
    val maxPaise: Long?,
    val methods: List<String>,
    val isMethodFilterOff: Boolean,
)

// half-open like observeBetween: from the first instant of the first day to the first instant after the last
fun windowBounds(window: LogWindow, zone: ZoneId): WindowBounds {
    val range = window.customRange
    if (range != null) {
        return WindowBounds(startOfDayMillis(range.from, zone), startOfDayMillis(range.to.plusDays(1), zone))
    }
    return WindowBounds(
        startOfDayMillis(window.month.atDay(1), zone),
        startOfDayMillis(window.month.plusMonths(1).atDay(1), zone),
    )
}

// a search drops a month window to hunt across all months, but a custom range was picked on purpose and stays
fun buildLogQuery(input: LogQueryInput, zone: ZoneId): LogQuery {
    val search = input.searchText.trim().ifEmpty { null }
    val keepsWindow = search == null || input.window.customRange != null
    val bounds = if (keepsWindow) windowBounds(input.window, zone) else null
    val filters = input.filters
    return LogQuery(
        fromMillis = bounds?.fromMillis,
        toMillis = bounds?.toMillis,
        search = search?.let { escapeForLike(it) },
        type = filters.type,
        tags = filters.tags.sorted(),
        isTagFilterOff = filters.tags.isEmpty() && !filters.includeUntagged,
        includeUntagged = filters.includeUntagged,
        minPaise = filters.minPaise,
        maxPaise = filters.maxPaise,
        methods = filters.methods.sorted(),
        isMethodFilterOff = filters.methods.isEmpty(),
    )
}

// LIKE reads % and _ as wildcards, so a typed one is escaped and matched as the character it is
fun escapeForLike(text: String): String = text
    .replace(LIKE_ESCAPE, LIKE_ESCAPE + LIKE_ESCAPE)
    .replace("%", LIKE_ESCAPE + "%")
    .replace("_", LIKE_ESCAPE + "_")

// the method a row is filtered by, the same rule as observeLog's CASE and the transaction screen's Paid via
fun paidViaOf(row: TransactionEntity): String? {
    if (row.type == AppConfig.TYPE_TRANSFER) return null
    if (row.entrySource == AppConfig.ENTRY_CASH) return AppConfig.METHOD_CASH
    return row.method
}

// "5 Dec 2026", "1 Dec – 5 Dec 2026", "28 Dec 2025 – 3 Jan 2026"
fun formatRangeLabel(range: DayRange): String {
    val to = range.to.format(DAY_MONTH_YEAR_FORMATTER)
    if (range.from == range.to) return to
    val fromFormatter = if (range.from.year == range.to.year) DAY_MONTH_FORMATTER else DAY_MONTH_YEAR_FORMATTER
    return "${range.from.format(fromFormatter)}$RANGE_SEPARATOR$to"
}

// lights the filter button: a custom range or any narrowing; This/Last month is just browsing
fun hasSheetFilters(filters: SheetFilters, window: LogWindow): Boolean =
    window.customRange != null || filters != NO_SHEET_FILTERS

private fun startOfDayMillis(date: LocalDate, zone: ZoneId): Long =
    date.atStartOfDay(zone).toInstant().toEpochMilli()
