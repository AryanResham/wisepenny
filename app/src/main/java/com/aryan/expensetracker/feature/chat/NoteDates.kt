package com.aryan.expensetracker.feature.chat

import com.aryan.expensetracker.core.config.AppConfig
import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.Month
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

// the zone and clock every chat decision reads; injected so a test can pin "today"
data class ChatClock(val zone: ZoneId, val now: () -> Long) {
    fun today(): LocalDate = dayOf(now())
    fun dayOf(epochMillis: Long): LocalDate = Instant.ofEpochMilli(epochMillis).atZone(zone).toLocalDate()

    companion object {
        val SYSTEM: ChatClock = ChatClock(ZoneId.systemDefault()) { System.currentTimeMillis() }
    }
}

// [fromMillis, untilMillis): the item's day plus or minus MATCH_WINDOW_DAYS, whole days in the phone's zone
data class MatchWindow(val fromMillis: Long, val untilMillis: Long)

// the one weekday rule every chat prompt that reads dates carries, word for word
const val WEEKDAY_RULE: String =
    "A weekday name (e.g. 'Tuesday', 'tues') means the most recent PAST occurrence of that day, never a future one; " +
        "if today is that weekday, it means today. Only ask which day when no weekday or date can be read."

// "Today is Monday, 2026-12-07."; English day names whatever the phone's language, so the model reads them
fun todayLine(today: LocalDate): String {
    val weekday = today.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
    return "Today is $weekday, $today."
}

private val MONTH_NAMES: List<String> =
    Month.entries.map { it.getDisplayName(TextStyle.FULL, Locale.ENGLISH).lowercase() }
private val DATE_SEPARATORS: CharArray = charArrayOf(' ', '/', '-', '.', ',', '\n')

fun matchWindowFor(day: LocalDate, zone: ZoneId): MatchWindow = MatchWindow(
    day.minusDays(AppConfig.MATCH_WINDOW_DAYS).atStartOfDay(zone).toInstant().toEpochMilli(),
    day.plusDays(AppConfig.MATCH_WINDOW_DAYS + 1).atStartOfDay(zone).toInstant().toEpochMilli(),
)

// [first day start, day after the last): every candidate day of a range and nothing either side
fun spanWindowOf(days: List<LocalDate>, zone: ZoneId): MatchWindow = MatchWindow(
    days.min().atStartOfDay(zone).toInstant().toEpochMilli(),
    days.max().plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli(),
)

// the note's own day keeps the moment it was sent; any other day sits at midday
fun entryMillisFor(day: LocalDate, sentAt: Long, zone: ZoneId): Long {
    if (Instant.ofEpochMilli(sentAt).atZone(zone).toLocalDate() == day) return sentAt
    return day.atTime(AppConfig.NOTE_ENTRY_HOUR, 0).atZone(zone).toInstant().toEpochMilli()
}

// a time the user named wins; without one, the note's own rule (sent moment or midday) applies
fun entryMillisAt(day: LocalDate, time: LocalTime?, sentAt: Long, zone: ZoneId): Long {
    if (time == null) return entryMillisFor(day, sentAt, zone)
    return day.atTime(time).atZone(zone).toInstant().toEpochMilli()
}

// "1st dec", "2md dec", "dec 1", "1/12", "1/12/26", "today", "yesterday"; null when any other word is present
fun parseDateOnly(text: String, today: LocalDate): LocalDate? {
    val cleaned = text.trim().lowercase()
    if (cleaned == AppConfig.DATE_WORD_TODAY) return today
    if (cleaned == AppConfig.DATE_WORD_YESTERDAY) return today.minusDays(1)
    val tokens = cleaned.split(*DATE_SEPARATORS).filter { it.isNotEmpty() }
    if (tokens.size < 2 || tokens.size > 3) return null
    var day: Int? = null
    var month: Int? = null
    var year: Int? = null
    for (token in tokens) {
        val namedMonth = monthOf(token)
        if (namedMonth != null && month == null) {
            month = namedMonth
            continue
        }
        val number = leadingNumber(token) ?: return null
        if (day == null) day = number
        else if (month == null) month = number
        else if (year == null) year = number
        else return null
    }
    return resolveDate(year, month ?: return null, day ?: return null, today)
}

// the 1-based month a word names ("dec", "sept", "december"), or null
private fun monthOf(token: String): Int? {
    if (token.length < 3) return null
    if (!token.all { it.isLetter() }) return null
    val index = MONTH_NAMES.indexOfFirst { it.startsWith(token) }
    return if (index < 0) null else index + 1
}

// "2md" gives 2, "25k" gives 25, "120" gives 120; null for no digits, too many digits or a long suffix
private fun leadingNumber(token: String): Int? {
    var digitCount = 0
    while (digitCount < token.length && token[digitCount].isDigit()) digitCount++
    if (digitCount == 0 || digitCount > AppConfig.YEAR_DIGITS) return null
    val suffix = token.substring(digitCount)
    if (suffix.length > AppConfig.MAX_ORDINAL_SUFFIX_LETTERS) return null
    if (!suffix.all { it.isLetter() }) return null
    return token.substring(0, digitCount).toInt()
}

// a missing year is this year, or last year when that date is still ahead; an impossible date is null
private fun resolveDate(year: Int?, month: Int, day: Int, today: LocalDate): LocalDate? {
    try {
        if (year != null) {
            val fullYear = if (year < 100) year + AppConfig.TWO_DIGIT_YEAR_BASE else year
            if (fullYear < AppConfig.TWO_DIGIT_YEAR_BASE) return null
            return LocalDate.of(fullYear, month, day)
        }
        val thisYear = LocalDate.of(today.year, month, day)
        return if (thisYear.isAfter(today)) LocalDate.of(today.year - 1, month, day) else thisYear
    } catch (error: DateTimeException) {
        return null
    }
}
