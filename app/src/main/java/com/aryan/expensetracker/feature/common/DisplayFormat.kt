package com.aryan.expensetracker.feature.common

import android.text.format.DateUtils
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.money.formatPaise
import com.aryan.expensetracker.core.money.formatPaisePlain
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val MONTH_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)
private val MONTH_NAME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM", Locale.ENGLISH)
private val DAY_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE d MMM")
private val DAY_WITH_YEAR_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE d MMM yyyy")
private val DATE_TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy, h:mm a", Locale.ENGLISH)

// english locale so the design's "PM" and "Sat" never turn into "pm" on an en-IN phone
private val TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)
private val WEEKDAY_SHORT_DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE, d MMM", Locale.ENGLISH)
private val WEEKDAY_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE", Locale.ENGLISH)
private val SHORT_DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
private val SHORT_DATE_WITH_YEAR_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)

data class DayHeaderText(val day: String, val date: String)

fun formatMonth(month: YearMonth): String = month.format(MONTH_FORMATTER)

fun formatMonthName(month: YearMonth): String = month.format(MONTH_NAME_FORMATTER)

// stored timestamps are epoch millis, so a month window is resolved in the phone's own zone
fun monthStartMillis(month: YearMonth): Long =
    month.atDay(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

fun toEpochDay(epochMillis: Long, zone: ZoneId = ZoneId.systemDefault()): Long =
    Instant.ofEpochMilli(epochMillis).atZone(zone).toLocalDate().toEpochDay()

fun formatTimeOfDay(epochMillis: Long, zone: ZoneId): String =
    Instant.ofEpochMilli(epochMillis).atZone(zone).format(TIME_FORMATTER)

// "Today · Sat, 5 Dec", "Thursday · 3 Dec"; the year appears only when it is not today's year
fun dayHeaderText(epochDay: Long, today: LocalDate): DayHeaderText {
    val date = LocalDate.ofEpochDay(epochDay)
    if (date == today) return DayHeaderText("Today", date.format(WEEKDAY_SHORT_DATE_FORMATTER))
    if (date == today.minusDays(1)) return DayHeaderText("Yesterday", date.format(WEEKDAY_SHORT_DATE_FORMATTER))
    val weekday = date.format(WEEKDAY_FORMATTER)
    if (date.year != today.year) return DayHeaderText(weekday, date.format(SHORT_DATE_WITH_YEAR_FORMATTER))
    return DayHeaderText(weekday, date.format(SHORT_DATE_FORMATTER))
}

// day headers read the way a person says them; the year appears only when it is not this one
fun formatDayHeader(epochDay: Long): String {
    val date = LocalDate.ofEpochDay(epochDay)
    val today = LocalDate.now()
    if (date == today) return "Today"
    if (date == today.minusDays(1)) return "Yesterday"
    if (date.year != today.year) return date.format(DAY_WITH_YEAR_FORMATTER)
    return date.format(DAY_FORMATTER)
}

fun formatDateTime(epochMillis: Long): String =
    Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).format(DATE_TIME_FORMATTER)

fun describeLastSeen(epochMillis: Long): String {
    if (epochMillis <= 0L) return "never"
    return DateUtils.getRelativeTimeSpanString(
        epochMillis,
        System.currentTimeMillis(),
        DateUtils.MINUTE_IN_MILLIS,
        DateUtils.FORMAT_ABBREV_RELATIVE,
    ).toString()
}

// tabular figures so the amount column scans vertically instead of wobbling from row to row
fun tabularStyle(style: TextStyle): TextStyle = style.copy(fontFeatureSettings = "tnum")

// a debit is the ordinary case and reads plain; only a credit is called out, with a sign and a colour
fun formatRowAmount(paise: Long, direction: String): String {
    if (direction == AppConfig.DIRECTION_CREDIT) return formatPaise(paise, direction)
    return formatPaisePlain(paise)
}

// colour carries exactly one meaning: direction. credits take the accent, debits stay plain text
@Composable
fun amountColor(direction: String): Color =
    if (direction == AppConfig.DIRECTION_CREDIT) MaterialTheme.colorScheme.tertiary
    else MaterialTheme.colorScheme.onSurface
