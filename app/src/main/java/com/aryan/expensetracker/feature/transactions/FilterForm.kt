package com.aryan.expensetracker.feature.transactions

import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.money.parseAmountToPaise
import com.aryan.expensetracker.core.result.AppResult
import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.time.format.DateTimeParseException
import java.time.format.ResolverStyle
import java.util.Locale

// case-insensitive so "1 dec 2026" is accepted; strict so 31 Feb is refused instead of becoming 28 Feb
private val FILTER_DATE_FORMATTER: DateTimeFormatter = DateTimeFormatterBuilder()
    .parseCaseInsensitive().appendPattern(AppConfig.EDIT_DATE_PATTERN).toFormatter(Locale.ENGLISH)
    .withResolverStyle(ResolverStyle.STRICT)

const val UNTAGGED_CHOICE: String = "Untagged"

enum class DateChoice(val label: String) { THIS_MONTH("This month"), LAST_MONTH("Last month"), CUSTOM("Custom") }

enum class TypeChoice(val label: String, val type: String?) {
    ALL("All", null),
    SPENT("Spent", AppConfig.TYPE_SPENT),
    RECEIVED("Received", AppConfig.TYPE_RECEIVED),
}

// everything the sheet holds as text until Apply; date null = keep the month being viewed
data class FilterForm(
    val searchText: String,
    val date: DateChoice?,
    val fromText: String,
    val toText: String,
    val type: TypeChoice,
    val tags: Set<String>,
    val includeUntagged: Boolean,
    val minText: String,
    val maxText: String,
    val methods: Set<String>,
)

// what Apply hands the view model; month null = leave the month alone, customRange set = it overrides
data class AppliedFilters(val month: YearMonth?, val customRange: DayRange?, val filters: SheetFilters, val search: String)

// seeds the sheet from what is applied now, search left empty; Custom is prefilled with the viewed month so far
fun formFromState(window: LogWindow, filters: SheetFilters, today: LocalDate): FilterForm {
    val range = window.customRange ?: prefillRange(window.month, today)
    return FilterForm(
        searchText = "",
        date = dateChoiceOf(window, today),
        fromText = range.from.format(FILTER_DATE_FORMATTER),
        toText = range.to.format(FILTER_DATE_FORMATTER),
        type = TypeChoice.entries.firstOrNull { it.type == filters.type } ?: TypeChoice.ALL,
        tags = filters.tags,
        includeUntagged = filters.includeUntagged,
        minText = filters.minPaise?.let { boundTextOf(it) }.orEmpty(),
        maxText = filters.maxPaise?.let { boundTextOf(it) }.orEmpty(),
        methods = filters.methods,
    )
}

// what Reset puts in the draft: no search, this month, everything else off
fun defaultFilterForm(today: LocalDate): FilterForm =
    formFromState(LogWindow(YearMonth.from(today), null), NO_SHEET_FILTERS, today)

// Step 1: amounts, Step 2: date, Step 3: assemble; the first problem found is returned
fun applyFilterForm(form: FilterForm, today: LocalDate): AppResult<AppliedFilters> {
    val minResult = parseBound(form.minText)
    if (minResult is AppResult.Failure) return minResult
    val maxResult = parseBound(form.maxText)
    if (maxResult is AppResult.Failure) return maxResult
    val minPaise = (minResult as AppResult.Success).data
    val maxPaise = (maxResult as AppResult.Success).data
    if (minPaise != null && maxPaise != null && minPaise > maxPaise) {
        return AppResult.Failure("Min cannot be more than Max.")
    }
    val filters = SheetFilters(form.type.type, form.tags, form.includeUntagged, minPaise, maxPaise, form.methods)
    val search = form.searchText.trim()
    val thisMonth = YearMonth.from(today)
    if (form.date == null) return AppResult.Success(AppliedFilters(null, null, filters, search))
    if (form.date == DateChoice.THIS_MONTH) return AppResult.Success(AppliedFilters(thisMonth, null, filters, search))
    if (form.date == DateChoice.LAST_MONTH) {
        return AppResult.Success(AppliedFilters(thisMonth.minusMonths(1), null, filters, search))
    }
    val rangeResult = parseRange(form.fromText, form.toText)
    if (rangeResult is AppResult.Failure) return rangeResult
    return AppResult.Success(AppliedFilters(null, (rangeResult as AppResult.Success).data, filters, search))
}

private fun dateChoiceOf(window: LogWindow, today: LocalDate): DateChoice? {
    if (window.customRange != null) return DateChoice.CUSTOM
    val thisMonth = YearMonth.from(today)
    if (window.month == thisMonth) return DateChoice.THIS_MONTH
    if (window.month == thisMonth.minusMonths(1)) return DateChoice.LAST_MONTH
    return null
}

// the 1st of the viewed month up to today, or to its last day for a past month
private fun prefillRange(month: YearMonth, today: LocalDate): DayRange {
    val lastDay = month.atEndOfMonth()
    return DayRange(month.atDay(1), if (today.isBefore(lastDay)) today else lastDay)
}

// blank = no bound; 0 = no bound too, so a typed "0" never lights the filter button
private fun parseBound(text: String): AppResult<Long?> {
    if (text.isBlank()) return AppResult.Success(null)
    val paise = parseAmountToPaise(text)
    if (paise == null || paise < 0L) return AppResult.Failure("Enter amounts like 500 or 99.50.")
    if (paise == 0L) return AppResult.Success(null)
    return AppResult.Success(paise)
}

private fun parseRange(fromText: String, toText: String): AppResult<DayRange> {
    if (fromText.isBlank() || toText.isBlank()) return AppResult.Failure("Enter both dates.")
    val from = parseFilterDate(fromText) ?: return AppResult.Failure("Use dates like 1 Dec 2026.")
    val to = parseFilterDate(toText) ?: return AppResult.Failure("Use dates like 1 Dec 2026.")
    if (from.isAfter(to)) return AppResult.Failure("From must be on or before To.")
    return AppResult.Success(DayRange(from, to))
}

private fun parseFilterDate(text: String): LocalDate? =
    try {
        LocalDate.parse(text.trim(), FILTER_DATE_FORMATTER)
    } catch (error: DateTimeParseException) {
        null
    }

// "500" or "99.5": plain digits for the field, no symbol or grouping; BigDecimal so money never meets a Double
private fun boundTextOf(paise: Long): String =
    BigDecimal(paise).movePointLeft(AppConfig.MONEY_DECIMAL_PLACES).stripTrailingZeros().toPlainString()
