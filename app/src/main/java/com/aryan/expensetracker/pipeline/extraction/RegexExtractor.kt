package com.aryan.expensetracker.pipeline.extraction

import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.money.parseAmountToPaise
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.regex.Matcher
import java.util.concurrent.TimeUnit
import java.util.regex.Pattern

private const val GROUP_AMOUNT = "amount"
private const val GROUP_PAYEE = "payee"
private const val GROUP_ACCOUNT = "acct"
private const val GROUP_DATE = "date"
private const val GROUP_TIME = "time"
private const val GROUP_REFERENCE = "ref"
private const val GROUP_PLACE = "place"

private val BANK_ZONE: ZoneId = ZoneId.of(AppConfig.BANK_TIME_ZONE)
private val DATE_FORMATTERS: List<DateTimeFormatter> =
    AppConfig.BANK_DATE_FORMATS.map { DateTimeFormatter.ofPattern(it) }
private val YEAR_COMPLETING_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern(AppConfig.BANK_DATE_WITH_YEAR_FORMAT)

class RegexExtractor(private val templates: List<MessageTemplate>) {

    // first template whose match passes the sanity checks wins; a bad value is worse than a miss
    fun extract(body: String, receivedAt: Long): TransactionDraft? {
        val trimmed = body.trim()
        for (template in templates) {
            val matcher = template.pattern.matcher(trimmed)
            if (!matcher.find()) continue
            val draft = toDraft(template, matcher, receivedAt) ?: continue
            return draft
        }
        return null
    }

    // null means "treat this template as not matched", so the loop keeps trying the others
    private fun toDraft(
        template: MessageTemplate,
        matcher: Matcher,
        receivedAt: Long,
    ): TransactionDraft? {
        val amountPaise = parseAmountToPaise(groupOrNull(matcher, GROUP_AMOUNT) ?: return null)
        if (amountPaise == null || amountPaise <= 0) return null

        // the text names the payee, else a real fixed counterparty, else a placeholder that is never learned
        val textPayee = groupOrNull(matcher, GROUP_PAYEE)?.trim()
        val payee = textPayee ?: template.fixedPayee ?: template.genericPayee
        if (payee.isNullOrBlank() || payee.length > AppConfig.MAX_PAYEE_LENGTH) return null

        return TransactionDraft(
            amountPaise = amountPaise,
            direction = template.direction,
            payeeRaw = payee,
            referenceNumber = groupOrNull(matcher, GROUP_REFERENCE),
            accountTail = groupOrNull(matcher, GROUP_ACCOUNT)?.takeLast(AppConfig.ACCOUNT_TAIL_LENGTH),
            occurredAt = occurredAtOf(groupOrNull(matcher, GROUP_DATE), groupOrNull(matcher, GROUP_TIME), receivedAt),
            source = AppConfig.SOURCE_REGEX,
            templateId = template.id,
            placeFromMessage = groupOrNull(matcher, GROUP_PLACE),
            isPayeeNamed = textPayee != null || template.fixedPayee != null,
        )
    }
}

// Matcher throws for a name the pattern never declared, so the pattern text is asked first
internal fun groupOrNull(matcher: Matcher, name: String): String? {
    if (!hasGroup(matcher.pattern(), name)) return null
    return matcher.group(name)?.takeIf { it.isNotBlank() }
}

private fun hasGroup(pattern: Pattern, name: String): Boolean =
    pattern.pattern().contains("(?<$name>")

// a notice's due date: null when absent or unreadable, because "due today" would be a made-up fact
internal fun parseBankDateOrNull(text: String?, receivedAt: Long): Long? {
    if (text.isNullOrBlank()) return null
    for (formatter in DATE_FORMATTERS) {
        val parsed = parseWith(text, formatter) ?: continue
        return startOfDay(parsed)
    }
    return completeWithArrivalYear(text, receivedAt)
}

// a date with a time of day (Union) is trusted to the second when sane; a bare date keeps the day-only rule
private fun occurredAtOf(dateText: String?, timeText: String?, receivedAt: Long): Long {
    val dayStart = parseBankDateOrNull(dateText, receivedAt) ?: return receivedAt
    val time = parseTimeOrNull(timeText) ?: return chooseOccurredAt(dayStart, receivedAt)
    val day = Instant.ofEpochMilli(dayStart).atZone(BANK_ZONE).toLocalDate()
    return chooseTimedOccurredAt(day.atTime(time).atZone(BANK_ZONE).toInstant().toEpochMilli(), receivedAt)
}

// arrival is still the guard: a bank time ahead of it beyond drift, or older than the lag window, is a typo
internal fun chooseTimedOccurredAt(bankMillis: Long, receivedAt: Long): Long {
    if (bankMillis > receivedAt + AppConfig.BANK_CLOCK_SKEW_MS) return receivedAt
    if (bankMillis < receivedAt - TimeUnit.DAYS.toMillis(AppConfig.MAX_BANK_DATE_LAG_DAYS)) return receivedAt
    return bankMillis
}

// "14:32:10" and "19:40" both read; anything else is null and the day-only rule applies
private fun parseTimeOrNull(text: String?): LocalTime? {
    if (text.isNullOrBlank()) return null
    return try {
        LocalTime.parse(text)
    } catch (error: DateTimeParseException) {
        null
    }
}

// arrival time is the truth; only a bank day 1..N days before it is trusted, as that day's midnight
internal fun chooseOccurredAt(dayStartMillis: Long, receivedAt: Long): Long {
    val arrivalDay = Instant.ofEpochMilli(receivedAt).atZone(BANK_ZONE).toLocalDate()
    val bankDay = Instant.ofEpochMilli(dayStartMillis).atZone(BANK_ZONE).toLocalDate()
    if (!bankDay.isBefore(arrivalDay)) return receivedAt
    if (bankDay.isBefore(arrivalDay.minusDays(AppConfig.MAX_BANK_DATE_LAG_DAYS))) return receivedAt
    return dayStartMillis
}

// the "Amt Sent" messages write only day and month, so the arrival year finishes them
private fun completeWithArrivalYear(text: String, receivedAt: Long): Long? {
    val year = Instant.ofEpochMilli(receivedAt).atZone(BANK_ZONE).year
    val parsed = parseWith("${text.replace('/', '-')}-$year", YEAR_COMPLETING_FORMATTER)
    return if (parsed == null) null else startOfDay(parsed)
}

private fun parseWith(text: String, formatter: DateTimeFormatter): LocalDate? {
    return try {
        LocalDate.parse(text, formatter)
    } catch (error: DateTimeParseException) {
        null
    }
}

private fun startOfDay(date: LocalDate): Long =
    date.atStartOfDay(BANK_ZONE).toInstant().toEpochMilli()
