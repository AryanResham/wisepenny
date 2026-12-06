package com.aryan.expensetracker.feature.balances

import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.money.formatRupees
import com.aryan.expensetracker.core.money.formatRupeesWithMinus
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.Locale

private val SHORT_MONTH_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM", Locale.ENGLISH)
private val SHORT_DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)

const val MISSING_FIGURES: String = "Fill both to compare"
const val CASH_HINT: String = "Count your wallet."
private const val NO_SMS_HINT: String = "No balance in your bank SMS for this month. Type it in."
private const val TYPED_HINT: String = "Typed by you"

// one result box: the design's Spent, Logged and gap lines
data class ResultText(val actual: String, val logged: String, val gapLabel: String, val gap: String)

// "Start of Dec (₹)"
fun startLabelOf(month: YearMonth): String =
    "Start of ${month.format(SHORT_MONTH_FORMATTER)} (${AppConfig.CURRENCY_SYMBOL})"

// "Right now (₹)" / "In wallet now (₹)" for the current month; "End of Nov (₹)" for a past one
fun nowLabelOf(month: YearMonth, currentMonth: YearMonth, account: Account): String {
    val symbol = AppConfig.CURRENCY_SYMBOL
    if (month.isBefore(currentMonth)) return "End of ${month.format(SHORT_MONTH_FORMATTER)} ($symbol)"
    if (account == Account.CASH) return "In wallet now ($symbol)"
    return "Right now ($symbol)"
}

// says which bank figures came from sms and from which day, so a stale balance is visible
fun bankHintOf(form: BalanceForm, zone: ZoneId): String {
    val startDate = smsDateOf(form.bankStart, zone)
    val nowDate = smsDateOf(form.bankNow, zone)
    if (startDate != null && nowDate != null) {
        return "Both filled from the balance in your bank SMS ($startDate, $nowDate)"
    }
    if (startDate != null) return "Start filled from your bank SMS of $startDate"
    if (nowDate != null) return "Right now filled from your bank SMS of $nowDate"
    if (isUserFigure(form.bankStart) || isUserFigure(form.bankNow)) return TYPED_HINT
    return NO_SMS_HINT
}

fun resultTextOf(result: AccountResult): ResultText {
    val gapLabel = when {
        result.gapPaise > 0 -> "Not logged"
        result.gapPaise < 0 -> "Over-logged"
        else -> "All matched"
    }
    return ResultText(
        actual = formatRupeesWithMinus(result.actuallySpentPaise),
        logged = formatRupees(result.loggedPaise),
        gapLabel = gapLabel,
        gap = formatRupees(result.gapPaise),
    )
}

// the route argument; anything unreadable falls back to the given month instead of crashing
fun monthFromArg(text: String?, fallback: YearMonth): YearMonth {
    if (text.isNullOrBlank()) return fallback
    return try {
        YearMonth.parse(text)
    } catch (error: DateTimeParseException) {
        fallback
    }
}

// "30 Nov" for a field filled from sms, null for any other field
private fun smsDateOf(field: BalanceField, zone: ZoneId): String? {
    val observedAt = field.observedAt ?: return null
    if (field.origin != FieldOrigin.SMS) return null
    return Instant.ofEpochMilli(observedAt).atZone(zone).format(SHORT_DATE_FORMATTER)
}

private fun isUserFigure(field: BalanceField): Boolean =
    field.origin == FieldOrigin.SAVED || field.origin == FieldOrigin.TYPED
