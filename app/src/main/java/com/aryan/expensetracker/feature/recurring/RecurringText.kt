package com.aryan.expensetracker.feature.recurring

import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.db.entity.RecurringChargeEntity
import com.aryan.expensetracker.core.money.formatRupees
import com.aryan.expensetracker.pipeline.recurring.RescanReport
import com.aryan.expensetracker.pipeline.recurring.talliesText
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val META_SEPARATOR = " · "
private const val ARROW_TEXT = " → "
private const val CADENCE_OTHER_LABEL = "Repeats"
private const val SOURCE_NOTICE_LABEL = "Bank notice"
private const val SOURCE_PATTERN_LABEL = "Repeated payments"
private const val MONTHLY_TOTAL_PREFIX = "About "
private const val MONTHLY_TOTAL_SUFFIX = " a month"
private const val DAY_MONTH_PATTERN = "d MMM"
private const val DAY_MONTH_YEAR_PATTERN = "d MMM yyyy"

// one list row, already formatted; sortDate orders the list and is not shown
data class ChargeRowText(
    val id: Long,
    val label: String,
    val amountText: String,
    val metaLine: String,
    val priceChangeText: String?,
    val sortDate: LocalDate?,
)

data class ChargeListUi(val rows: List<ChargeRowText>, val monthlyTotalText: String?)

fun cadenceLabel(cadence: String): String = when (cadence) {
    AppConfig.CADENCE_MONTHLY -> "Monthly"
    AppConfig.CADENCE_WEEKLY -> "Weekly"
    AppConfig.CADENCE_YEARLY -> "Yearly"
    else -> CADENCE_OTHER_LABEL
}

// "₹59 → ₹139", only while the charge remembers a different earlier price
fun priceChangeText(charge: RecurringChargeEntity): String? {
    val previous = charge.previousAmountPaise ?: return null
    return formatRupees(previous) + ARROW_TEXT + formatRupees(charge.amountPaise)
}

// the first date on or after today: the stored one, or the base rolled forward by whole cadence steps
fun nextDueDate(charge: RecurringChargeEntity, today: LocalDate, zone: ZoneId): LocalDate? {
    val baseMillis = charge.nextDueAt ?: charge.lastSeenAt
    val base = Instant.ofEpochMilli(baseMillis).atZone(zone).toLocalDate()
    if (!base.isBefore(today)) return base
    if (charge.cadence == AppConfig.CADENCE_UNKNOWN) return null

    // candidates always come from the base, so 31 Jan does not drift to the 28th and stay there
    for (step in 1..AppConfig.MAX_DUE_ROLL_STEPS) {
        val candidate = rollForward(base, charge.cadence, step.toLong()) ?: return null
        if (!candidate.isBefore(today)) return candidate
    }
    return null
}

private fun rollForward(base: LocalDate, cadence: String, step: Long): LocalDate? = when (cadence) {
    AppConfig.CADENCE_MONTHLY -> base.plusMonths(step)
    AppConfig.CADENCE_WEEKLY -> base.plusWeeks(step)
    AppConfig.CADENCE_YEARLY -> base.plusYears(step)
    else -> null
}

fun metaLineOf(charge: RecurringChargeEntity, today: LocalDate, zone: ZoneId): String {
    val parts = ArrayList<String>()
    parts.add(cadenceLabel(charge.cadence))
    val next = nextDueDate(charge, today, zone)
    if (next != null) parts.add("next ${dateText(next, today)}")
    parts.add(if (charge.source == AppConfig.CHARGE_SOURCE_NOTICE) SOURCE_NOTICE_LABEL else SOURCE_PATTERN_LABEL)
    return parts.joinToString(META_SEPARATOR)
}

private fun dateText(date: LocalDate, today: LocalDate): String {
    val pattern = if (date.year == today.year) DAY_MONTH_PATTERN else DAY_MONTH_YEAR_PATTERN
    return date.format(DateTimeFormatter.ofPattern(pattern, Locale.ENGLISH))
}

// soonest first, charges with no date last, then by label so the order is stable
fun chargeListOf(charges: List<RecurringChargeEntity>, today: LocalDate, zone: ZoneId): ChargeListUi {
    val rows = charges.map { charge ->
        ChargeRowText(
            id = charge.id,
            label = charge.label,
            amountText = formatRupees(charge.amountPaise),
            metaLine = metaLineOf(charge, today, zone),
            priceChangeText = priceChangeText(charge),
            sortDate = nextDueDate(charge, today, zone),
        )
    }
    val sorted = rows.sortedWith(compareBy<ChargeRowText> { it.sortDate == null }.thenBy { it.sortDate }.thenBy { it.label })
    return ChargeListUi(sorted, monthlyTotalText(charges))
}

private fun monthlyTotalText(charges: List<RecurringChargeEntity>): String? {
    var totalPaise = 0L
    for (charge in charges) {
        if (charge.cadence == AppConfig.CADENCE_MONTHLY) totalPaise += charge.amountPaise
    }
    if (totalPaise == 0L) return null
    return MONTHLY_TOTAL_PREFIX + formatRupees(totalPaise) + MONTHLY_TOTAL_SUFFIX
}

fun rescanResultText(report: RescanReport): String =
    "Read ${report.looked} bank messages · ${report.parsed} notices understood · " + talliesText(report.tallies)
